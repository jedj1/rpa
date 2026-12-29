package me.rerere.rikkahub.data.ai.tools.local

import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import me.rerere.ai.core.InputSchema
import me.rerere.ai.core.Tool
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.home.ActionCardEntity
import me.rerere.rikkahub.data.home.ActionCardRepository
import me.rerere.rikkahub.data.ai.tools.ToolInvocationContext

/**
 * `create_action_card` — raises a proactive card on the Home screen (Dots/Hark-style).
 * Always-on: every assistant can raise cards, because proactivity is the point (the per-
 * assistant group approach would need a seeding migration like the pet sprite's
 * `petSpriteToolSeeded` and would silently disable cards on existing assistants).
 *
 * The tool validates + persists; the Home UI renders from the Room flow. Cards are for
 * decisions and alerts, NOT chat — the description carries that judgment rule so the model
 * doesn't spam Home.
 */
fun createActionCardTool(
    repository: ActionCardRepository,
    invocationContext: ToolInvocationContext,
): Tool {
    // Conversation cards deep-link back to the chat that raised them (callerConversationId);
    // headless watcher fires have no conversation and store null — still delivered, no link.
    val sourceConversationId = invocationContext.callerConversationId
    return Tool(
        name = "create_action_card",
        description = """
            Raise an action card on the user's Home screen: a persistent, one-tap decision or
            alert the user sees even after leaving the chat. Use ONLY for things that need the
            user's attention later - a decision to make, an urgent finding, a suggestion, or the
            output of a scheduled watch. NOT for ordinary chat replies. Keep title short
            (<=120 chars), body optional (<=2000 chars).
            Kinds: decision (needs user OK), alert (urgent finding), suggestion (nice-to-have),
            watch_result (output of a scheduled watch - use this kind from scheduled jobs).
        """.trimIndent().replace("\n", " "),
        parameters = {
            InputSchema.Obj(
                properties = buildJsonObject {
                    put("kind", buildJsonObject {
                        put("type", "string")
                        put("enum", buildJsonArray {
                            ActionCardEntity.KINDS.sorted().forEach { add(JsonPrimitive(it)) }
                        })
                        put("description", "decision | alert | suggestion | watch_result")
                    })
                    put("title", buildJsonObject {
                        put("type", "string")
                        put("description", "Short card headline, <=120 chars")
                    })
                    put("body", buildJsonObject {
                        put("type", "string")
                        put("description", "Optional detail shown on the card, <=2000 chars")
                    })
                },
                required = listOf("kind", "title")
            )
        },
        execute = { args ->
            val obj = args.jsonObject
            val kind = (obj["kind"] as? JsonPrimitive)?.contentOrNull?.trim()?.lowercase()
            val title = (obj["title"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            val body = (obj["body"] as? JsonPrimitive)?.contentOrNull.orEmpty()
            if (kind == null || kind !in ActionCardEntity.KINDS) {
                return@Tool listOf(UIMessagePart.Text(errCard("unknown_kind", "kind must be one of ${ActionCardEntity.KINDS.sorted()}")))
            }
            if (title.isEmpty()) {
                return@Tool listOf(UIMessagePart.Text(errCard("empty_title", "title is required")))
            }
            val card = repository.create(kind, title, body, sourceConversationId)
            if (card == null) {
                return@Tool listOf(
                    UIMessagePart.Text(
                        errCard(
                            "rejected",
                            "Home is full of pending cards - the user must clear some first; skip raising a card for this",
                        )
                    )
                )
            }
            listOf(
                UIMessagePart.Text(
                    buildJsonObject {
                        put("ok", true)
                        put("card_id", card.id)
                        put("shown_on_home", true)
                    }.toString()
                )
            )
        },
    )
}

private fun errCard(code: String, detail: String): String = buildJsonObject {
    put("error", code)
    put("detail", detail)
}.toString()
