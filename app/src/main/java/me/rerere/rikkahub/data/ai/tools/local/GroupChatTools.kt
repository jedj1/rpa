package me.rerere.rikkahub.data.ai.tools.local

import kotlin.uuid.Uuid
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import me.rerere.ai.core.InputSchema
import me.rerere.ai.core.Tool
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.ai.tools.ToolInvocationContext
import me.rerere.rikkahub.data.agentdef.AgentDefinitionRepository
import me.rerere.rikkahub.data.home.GroupChatRepository

/**
 * Cue-style group chat roster tools. The orchestrator (the conversation's assistant) manages
 * participants with `group_add` / `group_remove` and dispatches each participant per turn
 * through the EXISTING `subagent_dispatch` tool — no parallel dispatch path is invented.
 *
 * The tools are ALWAYS registered when the assistant enables the GroupChat group (so the
 * Assistant → Local tools page shows real tool counts, not an empty group). The conversation
 * id is resolved at execute time: a call from a headless run (no conversation) returns a
 * readable error envelope instead of a roster mutation.
 */
fun groupAddTool(repository: GroupChatRepository, agentDefinitionRepository: AgentDefinitionRepository, invocationContext: ToolInvocationContext): Tool {
    return Tool(
        name = "group_add",
        description = "Add a named expert as a participant in this chat's group. Pass the expert's name (case-insensitive); unknown names are rejected with the valid list. Dispatch order follows add order.",
        parameters = {
            InputSchema.Obj(
                properties = buildJsonObject {
                    put("name", buildJsonObject {
                        put("type", "string")
                        put("description", "Name of a stored expert (case-insensitive)")
                    })
                },
                required = listOf("name")
            )
        },
        execute = { args ->
            val conversationId = invocationContext.callerConversationId?.let { id ->
                runCatching { Uuid.parse(id) }.getOrNull()
            } ?: return@Tool listOf(UIMessagePart.Text(errGroup("no_conversation", "group rosters only exist in an interactive chat")))
            val name = (args.jsonObject["name"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            if (name.isEmpty()) return@Tool listOf(UIMessagePart.Text(errGroup("empty_name", "name is required")))
            val expert = agentDefinitionRepository.byName(name)
                ?: return@Tool listOf(
                    UIMessagePart.Text(errGroup("unknown_expert", "no expert named '$name' - create one first or check the spelling"))
                )
            val roster = repository.listParticipants(conversationId)
            if (roster.any { it.expertId == expert.id }) {
                return@Tool listOf(UIMessagePart.Text(errGroup("already_member", "'$name' is already in this group")))
            }
            repository.addMember(conversationId, expert.id, roster.size)
            listOf(
                UIMessagePart.Text(
                    buildJsonObject {
                        put("ok", true)
                        put("added", expert.name)
                        put("participants", roster.size + 1)
                        put(
                            "how_it_works",
                            "From now on, each user turn: decide which participants fit, dispatch EACH with " +
                                "subagent_dispatch(agent=\"<name>\", task=the user's ask in your own words), then relay " +
                                "each participant's reply to the user as its own message prefixed \"<Name>: \". " +
                                "Coordinate disagreements; answer yourself only when no participant fits.",
                        )
                    }.toString()
                )
            )
        },
    )
}

fun groupRemoveTool(repository: GroupChatRepository, agentDefinitionRepository: AgentDefinitionRepository, invocationContext: ToolInvocationContext): Tool {
    return Tool(
        name = "group_remove",
        description = "Remove a named expert from this chat's group roster. Their past replies stay in history; they just stop receiving future dispatches.",
        parameters = {
            InputSchema.Obj(
                properties = buildJsonObject {
                    put("name", buildJsonObject {
                        put("type", "string")
                        put("description", "Name of the expert to remove (case-insensitive)")
                    })
                },
                required = listOf("name")
            )
        },
        execute = { args ->
            val conversationId = invocationContext.callerConversationId?.let { id ->
                runCatching { Uuid.parse(id) }.getOrNull()
            } ?: return@Tool listOf(UIMessagePart.Text(errGroup("no_conversation", "group rosters only exist in an interactive chat")))
            val name = (args.jsonObject["name"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            // Resolve the expert by NAME first, then match the roster row by id — the roster
            // stores expert UUIDs, so comparing the raw name against expertId never matched.
            val expert = agentDefinitionRepository.byName(name)
                ?: return@Tool listOf(UIMessagePart.Text(errGroup("unknown_expert", "no expert named '$name'")))
            val roster = repository.listParticipants(conversationId)
            val member = roster.firstOrNull { it.expertId == expert.id }
                ?: return@Tool listOf(UIMessagePart.Text(errGroup("not_a_member", "'$name' is not in this group")))
            repository.removeMember(conversationId, member.expertId)
            listOf(UIMessagePart.Text(buildJsonObject {
                put("ok", true)
                put("removed", expert.name)
                put("participants", roster.size - 1)
            }.toString()))
        },
    )
}

private fun errGroup(code: String, detail: String): String = buildJsonObject {
    put("error", code)
    put("detail", detail)
}.toString()
