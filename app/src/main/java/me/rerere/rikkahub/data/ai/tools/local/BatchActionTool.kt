package me.rerere.rikkahub.data.ai.tools.local

import android.content.Context
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import me.rerere.ai.core.InputSchema
import me.rerere.ai.core.Tool
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.ai.AgentTurnTracker
import me.rerere.rikkahub.data.ai.tools.ToolInvocationContext

/** Steps per run_actions call; deep enough for a screen flow, shallow enough to stay observable. */
internal const val BATCH_MAX_STEPS = 12

/**
 * Screen-automation primitives safe to chain in one call. Every entry already executes through
 * the same per-tool path (envelopes, logs) as a direct call, so batching changes round trips,
 * not privilege.
 */
internal val BATCH_ALLOWED_TOOLS = setOf(
    "tap", "long_press", "swipe", "read_window_tree", "find_node",
    "click_node", "set_text", "scroll", "global_action", "wake_screen",
)

internal data class BatchStep(val tool: String, val args: JsonObject)

internal sealed interface BatchParseResult {
    data class Ok(val steps: List<BatchStep>) : BatchParseResult
    data class Err(val message: String) : BatchParseResult
}

/** Pure validation so the execute loop stays trivial; unit-tested. */
internal fun parseBatchActions(input: JsonElement): BatchParseResult {
    val arr = (input as? JsonObject)?.get("actions") as? kotlinx.serialization.json.JsonArray
        ?: return BatchParseResult.Err("actions must be a JSON array of step objects")
    if (arr.isEmpty()) return BatchParseResult.Err("actions is empty")
    if (arr.size > BATCH_MAX_STEPS) {
        return BatchParseResult.Err("at most $BATCH_MAX_STEPS steps per run_actions call")
    }
    val steps = mutableListOf<BatchStep>()
    arr.forEachIndexed { i, el ->
        val obj = el as? JsonObject ?: return BatchParseResult.Err("actions[$i] must be an object")
        val name = obj["tool"]?.jsonPrimitive?.contentOrNull
            ?: return BatchParseResult.Err("actions[$i].tool is required")
        if (name !in BATCH_ALLOWED_TOOLS) {
            return BatchParseResult.Err(
                "actions[$i].tool '$name' is not batchable; allowed: $BATCH_ALLOWED_TOOLS"
            )
        }
        steps.add(BatchStep(name, obj))
    }
    return BatchParseResult.Ok(steps)
}

/**
 * Chains existing screen tools into one model round trip. Steps run in order and the run stops
 * at the first failed step: later gestures would land on the wrong UI anyway.
 */
fun runActionsTool(
    context: Context,
    invocationContext: ToolInvocationContext = ToolInvocationContext.EMPTY,
    streamer: InteractiveToolStreamer = InteractiveToolStreamer.NoOp,
): Tool = Tool(
    name = "run_actions",
    description = """
        Execute up to 12 screen-automation steps in ONE call and get one combined observation.
        actions: array of step objects, each {"tool": name, ...same args as calling that tool
        directly}. Batchable tools: tap, long_press, swipe, read_window_tree, find_node,
        click_node, set_text, scroll, global_action, wake_screen. Steps run in order and the run
        stops at the first step that fails (error or success=false); remaining steps are reported
        as skipped. Use this for predictable sequences (tap X, type Y, tap Z) instead of spending
        one round trip per tap; mix in read_window_tree/find_node steps to observe state mid-run.
    """.trimIndent().replace("\n", " "),
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("actions", buildJsonObject {
                    put("type", "array")
                    put("items", buildJsonObject {
                        put("type", "object")
                        put("properties", buildJsonObject {
                            put("tool", buildJsonObject {
                                put("type", "string")
                                put("description", "One of: $BATCH_ALLOWED_TOOLS")
                            })
                        })
                        put("required", buildJsonArray { add("tool") })
                    })
                    put("description", "Ordered steps to execute")
                })
            },
            required = listOf("actions"),
        )
    },
    execute = { input ->
        AgentTurnTracker.recordAutomationAction()
        val parsed = parseBatchActions(input)
        if (parsed is BatchParseResult.Err) {
            return@Tool listOf(
                UIMessagePart.Text(
                    buildJsonObject { put("error", parsed.message) }.toString()
                )
            )
        }
        val steps = (parsed as BatchParseResult.Ok).steps
        val toolMap = mapOf(
            "tap" to tapTool(invocationContext, streamer),
            "long_press" to longPressTool(invocationContext, streamer),
            "swipe" to swipeTool(invocationContext, streamer),
            "read_window_tree" to readWindowTreeTool(invocationContext, streamer),
            "find_node" to findNodeTool(invocationContext, streamer),
            "click_node" to clickNodeTool(invocationContext, streamer),
            "set_text" to setTextTool(invocationContext, streamer),
            "scroll" to scrollTool(invocationContext, streamer),
            "global_action" to globalActionTool(invocationContext, streamer),
            "wake_screen" to wakeScreenTool(context),
        )
        var failed = false
        val results = buildJsonArray {
            steps.forEachIndexed { idx, step ->
                if (failed) {
                    add(buildJsonObject { put("tool", step.tool); put("skipped", true) })
                    return@forEachIndexed
                }
                val out = runCatching { toolMap.getValue(step.tool).execute(step.args) }
                    .getOrElse {
                        listOf(
                            UIMessagePart.Text(
                                buildJsonObject {
                                    put("error", it.message ?: it.javaClass.simpleName)
                                }.toString()
                            )
                        )
                    }
                val payload = out.filterIsInstance<UIMessagePart.Text>()
                    .mapNotNull { part -> runCatching { Json.parseToJsonElement(part.text) }.getOrNull() }
                    .lastOrNull() ?: JsonNull
                val stepOk = payload !is JsonObject ||
                    (payload["error"] == null && payload["success"]?.jsonPrimitive?.booleanOrNull != false)
                if (!stepOk) failed = true
                add(buildJsonObject {
                    put("tool", step.tool)
                    put("ok", stepOk)
                    put("result", payload)
                })
            }
        }
        listOf(UIMessagePart.Text(results.toString()))
    },
)
