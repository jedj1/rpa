package me.rerere.rikkahub.subagent

import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import me.rerere.ai.core.InputSchema
import me.rerere.ai.core.Tool
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.agentdef.AgentDefinition
import me.rerere.rikkahub.data.agentdef.AgentDefinitionResolver

internal fun errEnv(error: String, detail: String): List<UIMessagePart> {
    val obj = buildJsonObject {
        put("error", error)
        put("detail", detail)
    }
    return listOf(UIMessagePart.Text(obj.toString()))
}

/**
 * Phase 11 — sub-agent dispatch + observation tools. They register only when the
 * assistant has the `Sub-agents` Local Tools toggle on, AND the calling conversation is
 * NOT itself headless (the engine refuses recursive dispatch — these tools are not
 * useful inside a sub-agent run).
 *
 * P2-06b — the `agent` argument now names an [AgentDefinition] in the expert library rather
 * than a DataStore-backed `SubAgentProfile`. The list is passed in fresh at tool-construction
 * time (the same way the profile list used to be), so the description below and whether `agent`
 * is offered at all always reflect what is configured right now.
 */

fun subagentDispatchTool(
    engine: SubAgentEngine,
    callerContext: me.rerere.rikkahub.data.ai.tools.ToolInvocationContext =
        me.rerere.rikkahub.data.ai.tools.ToolInvocationContext.EMPTY,
    definitions: List<AgentDefinition> = emptyList(),
): Tool {
    val enabledDefinitions = AgentDefinitionResolver.enabledDefinitions(definitions)
    val description = buildString {
        append(
            """
                Launch a sub-agent - a clean-context LLM run that returns a concise summary.
                A sub-agent gives you a dedicated context window and can use its own tools, so
                use it when the task is independent (research, lookup, multi-step work) and
                would otherwise flood your context with intermediate output.

                How to dispatch well:
                - Pass a clear, self-contained task - the sub-agent does NOT see your
                  conversation, so restate any context it needs. Pass a short label so the user
                  can recognise the running sub-agent.
                - Launch multiple sub-agents in a SINGLE message (one tool call per agent, side
                  by side) whenever the work splits independently. Do not dispatch them one at
                  a time - parallel dispatch is the whole point. For a large batch (more than
                  10) send it in chunks so completions can be observed as they land.
                - Prefer run_in_background=true (the default). Background runs return at once
                  and the result is delivered to you automatically as a system notification
                  inside this conversation's next model request - the turn does not have to
                  wait, and you see it on your very next step. Pass run_in_background=false
                  only when your next action strictly depends on the result right now.
                - Do not poll a background run with subagent_get - you will be notified when it
                  finishes. Wait for that notification instead.
                - Before dispatching, decide what evidence is enough to answer, then stop
                  there. An agent that keeps digging past what the task needs is a failure
                  even when its findings are correct.
                - For each agent state what to find and what to try to rule out. More effort
                  leads to better answers on clear problems, so state explicitly how much
                  effort is warranted. Terse instruction produces terse output - write the
                  task as a brief you would hand a colleague.

                Concurrency: each assistant has its own cap (configurable
                ${SubAgentDefaults.MIN_PER_ASSISTANT_CAP}-${SubAgentDefaults.MAX_PER_ASSISTANT_CAP}) and there is a
                global cap across all assistants (configurable up to
                ${SubAgentDefaults.MAX_GLOBAL_CONCURRENCY_CAP}). An over-cap dispatch waits for a free
                slot for up to ${SubAgentDefaults.SLOT_WAIT_TIMEOUT_MS / 1000}s and only fails if the wait
                expires, so a burst of parallel dispatches no longer loses runs past the cap.

                Approval-required: every dispatch needs explicit confirmation. Eligible for
                Always Allow if the user trusts the assistant to delegate freely.
            """.trimIndent()
        )
        appendLine()
        appendLine()
        append(
            "To let the sub-agent hear/see what the user just sent, set attach_media=true: the " +
                "newest user message's audio/video attachments are copied into the sub-agent's " +
                "first message. Images are never carried."
        )
        if (enabledDefinitions.isNotEmpty()) {
            appendLine()
            appendLine()
            append("Named experts (pass the name as `agent`):\n")
            append(enabledDefinitions.joinToString("\n") { "- ${it.name}: ${it.description}" })
        }
    }
    return Tool(
        name = "subagent_dispatch",
        description = description,
        parameters = {
            InputSchema.Obj(
                properties = buildJsonObject {
                    put("task", buildJsonObject { put("type", "string") })
                    put("label", buildJsonObject { put("type", "string") })
                    if (enabledDefinitions.isNotEmpty()) {
                        put("agent", buildJsonObject {
                            put("type", "string")
                            put(
                                "description",
                                "Name of a configured expert (case-insensitive), " +
                                    "supplying that expert's model and system prompt. Unknown " +
                                    "names fail the dispatch and the error lists the valid " +
                                    "names. model_id, if also given, wins over the expert's " +
                                    "model.",
                            )
                        })
                    }
                    put("model_id", buildJsonObject {
                        put("type", "string")
                        put(
                            "description",
                            "Model for this sub-agent: a model uuid, a provider model id, or a " +
                                "display name (case-insensitive exact match). Ambiguous or unknown " +
                                "values fail the dispatch and the error lists the valid options. " +
                                "Takes precedence over agent's model. Omit to inherit the " +
                                "expert's model (if agent is set), then the parent assistant's " +
                                "sub-agent default, then the conversation's model.",
                        )
                    })
                    put("system_prompt", buildJsonObject {
                        put("type", "string")
                        put(
                            "description",
                            "Per-run system-prompt layer, appended after the assistant's " +
                                "sub-agent default and the expert's (if `agent` is set). Use it " +
                                "for run-specific rules (output shape, constraints), not for " +
                                "restating the task.",
                        )
                    })
                    put("tools", buildJsonObject {
                        put("type", "array")
                        put("items", buildJsonObject { put("type", "string") })
                        // T-09 / (8) - described only when the assistant has the sub-agent
                        // tool-surface freeze on. With the freeze off this object stays
                        // byte-identical to the pre-T-09 one (prompt-cache safe) and the
                        // parameter is ignored exactly as it always was.
                        if (callerContext.subAgentToolSurfaceEnabled) {
                            put(
                                "description",
                                "T-09: optional allow-list of tool names for the sub-agent. " +
                                    "Omit it (or pass an empty array) to let the sub-agent " +
                                    "inherit its default headless surface. Names this " +
                                    "assistant cannot hand to a headless run - device-UI " +
                                    "tools, per-call-approval tools, and the subagent_* " +
                                    "tools - are rejected outright; names that simply do " +
                                    "not exist are ignored.",
                            )
                        }
                    })
                    // D3 — described unconditionally (the capability is not behind a feature
                    // flag, unlike T-04's include_recent_turns). Meaningful only for a caller
                    // that just received an audio/video attachment.
                    put("attach_media", buildJsonObject {
                        put("type", "boolean")
                        put(
                            "description",
                            "D3: also send the audio/video attachments of the newest user " +
                                "message in THIS conversation to the sub-agent, so an omni-capable " +
                                "sub-agent can hear/see what the user just sent. Images are never " +
                                "carried. Omit for the default (task text only).",
                        )
                    })
                    put("run_in_background", buildJsonObject {
                        put("type", "boolean")
                        put(
                            "description",
                            "Default true: the dispatch returns immediately and the run " +
                                "executes in the background; its completion reaches you as a " +
                                "system notification injected into this conversation's next " +
                                "model request (never a visible chat message, no idle wait). " +
                                "Pass false only when your very next step depends on the " +
                                "result right now - false blocks this tool call until the run " +
                                "is terminal.",
                        )
                    })
                    put("reasoning_level", buildJsonObject {
                        put("type", "string")
                        put(
                            "description",
                            "Thinking depth for this sub-agent: one of " +
                                SubAgentDefaults.VALID_REASONING_LEVELS.joinToString(", ") +
                                ". Omit to inherit the assistant's own reasoning level. Size it " +
                                "to the task: a lookup rarely needs more than low/off, deep " +
                                "research may warrant high. Ignored when the run's model does " +
                                "not support reasoning.",
                        )
                        put(
                            "enum",
                            buildJsonArray {
                                SubAgentDefaults.VALID_REASONING_LEVELS.forEach { add(it) }
                            },
                        )
                    })
                    put("no_result", buildJsonObject {
                        put("type", "boolean")
                        put(
                            "description",
                            "When true the sub-agent's final output is not returned to you " +
                                "(only status, ids and counters), and a background run that " +
                                "succeeds will NOT wake this conversation with a completion " +
                                "notice. Use for fire-and-forget work whose result you do not " +
                                "need, to keep your context small. Failures and timeouts still " +
                                "notify, so silent work never fails in silence.",
                        )
                    })
                    put("timeout_seconds", buildJsonObject {
                        put("type", "integer")
                        put(
                            "description",
                            "Wall-clock cap for the run in seconds. 0 = unlimited (run until " +
                                "the model finishes on its own); default " +
                                "${SubAgentDefaults.DEFAULT_TIMEOUT_SECONDS}, max " +
                                "${SubAgentDefaults.MAX_TIMEOUT_SECONDS}. Omit to use the default.",
                        )
                    })
                    put("max_trips", buildJsonObject {
                        put("type", "integer")
                        put(
                            "description",
                            "Hard cap on the sub-agent's tool-loop steps (model round trips " +
                                "with tool calls), default ${SubAgentDefaults.DEFAULT_MAX_TRIPS}, " +
                                "max ${SubAgentDefaults.MAX_MAX_TRIPS}. 0 = unlimited (no cap; " +
                                "the turn ends when the model finishes on its own). Size it to " +
                                "the task: a lookup needs 2-3, multi-step work needs more.",
                        )
                    })
                    put("retry_on_failure", buildJsonObject {
                        put("type", "integer")
                        put(
                            "description",
                            "How many times to retry the generation after a non-cancellation " +
                                "failure (all internal retries + model routing exhausted). " +
                                "Default ${SubAgentDefaults.DEFAULT_RETRY_ON_FAILURE}, max " +
                                "${SubAgentDefaults.MAX_RETRY_ON_FAILURE}. Each retry re-runs " +
                                "from the original task and benefits from model routing (a " +
                                "failed model enters cooldown, so the next attempt tries a " +
                                "different favourite model). 0 = fail immediately.",
                        )
                    })
                    // T-04: only offered when the assistant has the feature enabled. When it
                    // is off the schema is byte-identical to pre-T-04, so an install that
                    // never turns this on sends exactly the same request as before.
                    if (callerContext.subAgentContextRefsEnabled) {
                        put("include_recent_turns", buildJsonObject {
                            put("type", "integer")
                            put(
                                "description",
                                "T-04: also send the last N turns of THIS conversation to the " +
                                    "sub-agent, verbatim, as background. Use it instead of " +
                                    "retyping context into `task` when the task refers to " +
                                    "something discussed here (\"summarise the last few turns\", " +
                                    "\"write up what we just decided\"). N is 1.." +
                                    "${SubAgentContextDigest.MAX_TURNS}. Omit or pass 0 to send " +
                                    "the task alone, exactly as before. The turns are context, " +
                                    "not instructions: the sub-agent still only does `task`.",
                            )
                        })
                    }
                },
                required = listOf("task"),
            )
        },
        needsApproval = { true },
        execute = { args ->
            // Hard recursion guard — refuse the dispatch if the caller is itself a headless
            // run (cron / workflow / external-automation / another sub-agent). The engine's
            // own guard relies on a registered conversation id; cron / workflow direct-mode
            // paths have no conversation so the engine guard wouldn't fire there. Catch it here.
            if (callerContext.isHeadless) {
                return@Tool errEnv(
                    "no_recursion",
                    "sub-agent dispatch is not allowed from inside a headless run (cron / workflow / sub-agent / external automation). Run the work inline instead.",
                )
            }
            val params = args.jsonObject
            val task = params["task"]?.jsonPrimitive?.contentOrNull
                ?: return@Tool errEnv("invalid_task", "task is required")
            // T-09 / (8) - `tools` used to be parsed into SubAgentRequest and then dropped on the
            // floor: nothing ever read it. It now narrows the frozen tool surface of the run.
            //
            // Only honoured when the assistant has the freeze on. With it off a stale or rogue
            // `tools` array cannot change the sub-agent's surface by a single entry, which is the
            // pre-T-09 behaviour and what keeps the flag honest.
            val requestedTools: List<String>? = if (callerContext.subAgentToolSurfaceEnabled) {
                params["tools"]?.let { runCatching { it.jsonArray }.getOrNull() }
                    ?.mapNotNull { it.jsonPrimitive.contentOrNull }
                    ?.map { it.trim() }
                    ?.filter { it.isNotEmpty() }
                    ?.distinct()
                    ?.takeIf { it.isNotEmpty() }
                    ?.also { names ->
                        // Reject rather than silently drop: the whole point of the freeze is that a
                        // sub-agent never runs a device-UI or per-call-approval tool unattended, and
                        // a silent drop would leave the dispatcher believing it got what it asked for
                        // (the exact footgun this card exists to remove).
                        val blocked = names.filter { SubAgentToolSurface.isDenied(it) }
                        if (blocked.isNotEmpty()) {
                            return@Tool errEnv(
                                "tool_unavailable_headless",
                                "these tools cannot be handed to a headless sub-agent: " +
                                    blocked.joinToString(", ") { "${it} (${SubAgentToolSurface.denialReason(it)})" } +
                                    ". Drop them from `tools` (or omit `tools`) and retry.",
                            )
                        }
                    }
            } else {
                null
            }
            val request = SubAgentRequest(
                task = task,
                modelId = params["model_id"]?.jsonPrimitive?.contentOrNull,
                agentName = params["agent"]?.jsonPrimitive?.contentOrNull,
                systemPrompt = params["system_prompt"]?.jsonPrimitive?.contentOrNull,
                tools = requestedTools,
                runInBackground = params["run_in_background"]?.jsonPrimitive?.booleanOrNull ?: true,
                noResult = params["no_result"]?.jsonPrimitive?.booleanOrNull ?: false,
                // Normalised to lowercase here; the engine's validator rejects unknown values
                // outright, so a typo can never silently fall back to the assistant default.
                reasoningLevel = params["reasoning_level"]?.jsonPrimitive?.contentOrNull
                    ?.trim()?.lowercase()?.takeIf { it.isNotEmpty() },
                // D3 — opt-in, mirroring the schema above; absent means "task text only".
                attachParentMedia = params["attach_media"]?.jsonPrimitive?.booleanOrNull ?: false,
                timeoutSeconds = params["timeout_seconds"]?.jsonPrimitive?.intOrNull
                    ?: SubAgentDefaults.DEFAULT_TIMEOUT_SECONDS,
                maxTrips = params["max_trips"]?.jsonPrimitive?.intOrNull
                    ?: SubAgentDefaults.DEFAULT_MAX_TRIPS,
                retryOnFailure = params["retry_on_failure"]?.jsonPrimitive?.intOrNull
                    ?: SubAgentDefaults.DEFAULT_RETRY_ON_FAILURE,
                label = params["label"]?.jsonPrimitive?.contentOrNull,
                // T-04: read only if the feature is on, so a stale/rogue `include_recent_turns`
                // from a caller who never enabled it cannot smuggle parent history into a
                // sub-agent. `intOrNull` on a non-number yields null -> no refs -> pre-T-04
                // behaviour.
                contextRefs = params["include_recent_turns"]
                    ?.jsonPrimitive?.intOrNull
                    ?.takeIf { callerContext.subAgentContextRefsEnabled && it > 0 }
                    ?.let { SubAgentContextRefs(recentTurns = it) },
            )
            // The engine's recursion guard checks `HeadlessConversations.isHeadless(parentChatId)`
            // — if the calling conversation is itself headless (cron / sub-agent / workflow /
            // external-automation) we refuse the dispatch. ToolInvocationContext propagation
            // (added 2026-05-07 stability pass) gives us the calling conversation id at tool-
            // construction time. Empty fallback is a no-knowledge sentinel — engine treats it
            // as "not in a headless run" which is correct for the legacy registration paths
            // that don't yet wire context (one-off / test).
            val parentAssistantId = callerContext.callerAssistantId.orEmpty()
            val parentChatId: String? = callerContext.callerConversationId
            when (val res = engine.dispatch(parentAssistantId, parentChatId, request)) {
                is SubAgentEngine.DispatchResult.Reject ->
                    return@Tool errEnv(res.error, res.detail)
                is SubAgentEngine.DispatchResult.Ok ->
                    listOf(UIMessagePart.Text(encodeRun(res.run, res.budgetRemaining).toString()))
            }
        },
    )
}

/**
 * P2-06b — one listing tool for both halves of the sub-agent feature: the live RUNS (what this
 * tool has always returned) and the stored EXPERTS (`AgentDefinition`, what used to be listed
 * only as free text in `subagent_dispatch`'s description).
 *
 * `kind` is offered — and honoured — only when at least one expert exists. An install with no
 * experts therefore sends a `subagent_list` schema byte-for-byte identical to the pre-P2-06b
 * one, which is the whole point of the roster decision: no new tool, no schema churn for
 * installs that never touch the feature. When experts do exist, `runs` (the default) is still
 * exactly the old output, `experts` lists the library, and `all` returns both.
 */
fun subagentListTool(
    registry: SubAgentRegistry,
    definitions: List<AgentDefinition> = emptyList(),
): Tool {
    // Gate on ALL definitions (not just the enabled ones): an all-disabled library still has
    // something worth showing, and a library that exists must never silently fall back to the
    // pre-P2-06b schema.
    val offersDefinitions = definitions.isNotEmpty()
    return Tool(
        name = "subagent_list",
        description = buildString {
            append(
                """
                    List sub-agent runs visible to this assistant. Set active_only=true to omit
                    terminal runs. Read-only.
                """.trimIndent().replace("\n", " ")
            )
            if (offersDefinitions) {
                append(" ")
                append(
                    "Pass kind=\"experts\" to list the configured experts instead (their names, " +
                        "ids and properties) — read this before calling subagent_update or " +
                        "subagent_delete so you can pass the right expert. kind=\"all\" returns both."
                )
            }
        },
        parameters = {
            InputSchema.Obj(
                properties = buildJsonObject {
                    put("active_only", buildJsonObject { put("type", "boolean") })
                    if (offersDefinitions) {
                        put("kind", buildJsonObject {
                            put("type", "string")
                            put(
                                "description",
                                "Which collection to list: \"runs\" (default, live sub-agent runs), " +
                                    "\"experts\" (the stored expert definitions), or \"all\".",
                            )
                        })
                    }
                },
                required = emptyList(),
            )
        },
        execute = { args ->
            val params = args.jsonObject
            val activeOnly = params["active_only"]?.jsonPrimitive?.booleanOrNull ?: false
            // With no library configured `kind` is not even described, so a stale value is
            // ignored rather than honoured — the same rule T-04/T-09 apply to their gated
            // parameters. Default is "runs", i.e. the pre-P2-06b behaviour.
            val kind = if (offersDefinitions) {
                params["kind"]?.jsonPrimitive?.contentOrNull?.trim()?.lowercase() ?: KIND_RUNS
            } else {
                KIND_RUNS
            }
            if (kind != KIND_RUNS && kind != KIND_EXPERTS && kind != KIND_ALL) {
                return@Tool errEnv(
                    "invalid_kind",
                    "kind must be one of \"$KIND_RUNS\", \"$KIND_EXPERTS\" or \"$KIND_ALL\"; got \"$kind\"",
                )
            }
            val runsJson = if (kind != KIND_EXPERTS) encodeRuns(registry.list(activeOnly)) else null
            val expertsJson = if (kind != KIND_RUNS) encodeDefinitions(definitions) else null
            listOf(UIMessagePart.Text(buildJsonObject {
                if (runsJson != null) put("runs", runsJson)
                if (expertsJson != null) put("experts", expertsJson)
            }.toString()))
        },
    )
}

private const val KIND_RUNS = "runs"
private const val KIND_EXPERTS = "experts"
private const val KIND_ALL = "all"

private fun encodeDefinitions(definitions: List<AgentDefinition>) = buildJsonArray {
    definitions.forEach { add(encodeDefinition(it)) }
}

fun subagentGetTool(registry: SubAgentRegistry): Tool = Tool(
    name = "subagent_get",
    description = "Fetch the full run record for a sub-agent by id. Read-only.".trimIndent(),
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("id", buildJsonObject { put("type", "string") })
            },
            required = listOf("id"),
        )
    },
    execute = { args ->
        val id = args.jsonObject["id"]?.jsonPrimitive?.contentOrNull
            ?: return@Tool errEnv("invalid_id", "id is required")
        val run = registry.get(id)
            ?: return@Tool errEnv("unknown_id", "no sub-agent run with id $id")
        listOf(UIMessagePart.Text(encodeRun(run).toString()))
    },
)

/**
 * Parent → agent mid-run message. The dispatcher sends new information / course corrections to
 * a RUNNING sub-agent; the note lands in the child's request-only injection queue and is seen
 * on the child's next model request.
 */
fun subagentSendTool(registry: SubAgentRegistry): Tool = Tool(
    name = "subagent_send",
    description = (
        "Send a mid-run message to a RUNNING sub-agent: new information discovered since the " +
            "dispatch, a course correction, narrowed scope, or a question it should answer in " +
            "its final summary. The note reaches the agent on its next model request without " +
            "interrupting the run. Fails with not_a_sub_agent / already_finished for ids that " +
            "are not live runs. Read-only from the user's perspective — no approval."
        ),
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("id", buildJsonObject {
                    put("type", "string")
                    put("description", "The sub-agent run id (from subagent_dispatch / subagent_list).")
                })
                put("message", buildJsonObject {
                    put("type", "string")
                    put("description", "Short note for the agent: what changed and what to do with it.")
                })
            },
            required = listOf("id", "message"),
        )
    },
    execute = { args ->
        val id = args.jsonObject["id"]?.jsonPrimitive?.contentOrNull
            ?: return@Tool errEnv("invalid_id", "id is required")
        val message = args.jsonObject["message"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (message.isEmpty()) return@Tool errEnv("invalid_message", "message is required")
        // The child conversation id is resolved through the engine's registration map; the
        // registry alone does not carry it.
        val convId = me.rerere.rikkahub.subagent.SubAgentComm.childConversationId(id, registry)
            ?: return@Tool errEnv("not_a_sub_agent", "no live sub-agent conversation for run $id")
        when (val r = me.rerere.rikkahub.subagent.SubAgentComm.sendToChild(convId, message, registry)) {
            is me.rerere.rikkahub.subagent.SubAgentComm.SendResult.Queued ->
                listOf(UIMessagePart.Text(buildJsonObject {
                    put("ok", true)
                    put("id", id)
                    put("detail", "queued; the agent sees it on its next model request")
                }.toString()))
            is me.rerere.rikkahub.subagent.SubAgentComm.SendResult.Finished ->
                errEnv("already_finished", "run $id is ${r.status.name}; cannot send mid-run messages")
            is me.rerere.rikkahub.subagent.SubAgentComm.SendResult.BadId,
            is me.rerere.rikkahub.subagent.SubAgentComm.SendResult.NotASubAgent,
            -> errEnv("not_a_sub_agent", "no live sub-agent conversation for run $id")
        }
    },
)

/**
 * Agent → parent mid-run note. Inside a sub-agent run, send an interim finding to the
 * dispatcher's conversation: something that changes the parent's instructions is worth saying
 * NOW, not only in the final summary.
 */
fun subagentNotifyParentTool(
    callerContext: me.rerere.rikkahub.data.ai.tools.ToolInvocationContext,
): Tool = Tool(
    name = "notify_parent",
    description = (
        "Send a mid-run note to the conversation that dispatched you (only meaningful inside a " +
            "sub-agent run). Use it when a finding CHANGES what the dispatcher should do: the " +
            "premise is wrong, a blocking risk appeared, or instructions conflict with the " +
            "evidence. The note arrives on the dispatcher's next model request without ending " +
            "your run — keep working afterwards, and still deliver the final summary. Do not " +
            "use it for progress chatter."
        ),
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("message", buildJsonObject {
                    put("type", "string")
                    put("description", "The finding + what the dispatcher should do with it.")
                })
            },
            required = listOf("message"),
        )
    },
    execute = { args ->
        val message = args.jsonObject["message"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (message.isEmpty()) return@Tool errEnv("invalid_message", "message is required")
        // Inside a sub-agent run, callerConversationId is THIS run's conversation; the parent
        // is resolved through the engine's registration (child conv → run → parentChatId).
        // Called outside a run (parent conversation itself), there is no registration and the
        // tool degrades to a structured no_parent envelope instead of misdelivering.
        val myConvId = callerContext.callerConversationId
            ?: return@Tool errEnv("no_parent", "notify_parent is only meaningful inside a sub-agent run")
        val parentChatId = me.rerere.rikkahub.subagent.SubAgentComm.parentChatIdForChild(myConvId)
        if (parentChatId == null) {
            return@Tool errEnv("no_parent", "notify_parent is only meaningful inside a sub-agent run")
        }
        val ok = me.rerere.rikkahub.subagent.SubAgentComm.pushToParent(parentChatId, message)
        if (ok) {
            listOf(UIMessagePart.Text(buildJsonObject {
                put("ok", true)
                put("detail", "queued; the dispatcher sees it on its next model request")
            }.toString()))
        } else {
            errEnv("no_parent", "dispatcher conversation could not be resolved")
        }
    },
)

fun subagentCancelTool(registry: SubAgentRegistry): Tool = Tool(
    name = "subagent_cancel",
    description = """
        Cancel a running sub-agent by id. Marks the run CANCELLED; safe to call on
        already-terminal runs (returns ok=false). Read-only from the user's perspective
        — no approval required.
    """.trimIndent().replace("\n", " "),
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("id", buildJsonObject { put("type", "string") })
            },
            required = listOf("id"),
        )
    },
    execute = { args ->
        val id = args.jsonObject["id"]?.jsonPrimitive?.contentOrNull
            ?: return@Tool errEnv("invalid_id", "id is required")
        val cancelled = registry.requestCancel(id)
        if (cancelled) {
            registry.update(id) { it.copy(status = SubAgentStatus.CANCELLED, finishedAtMs = System.currentTimeMillis()) }
        }
        listOf(UIMessagePart.Text(buildJsonObject {
            put("ok", cancelled)
            put("id", id)
        }.toString()))
    },
)
