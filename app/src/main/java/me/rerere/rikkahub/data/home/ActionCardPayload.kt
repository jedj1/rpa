package me.rerere.rikkahub.data.home

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Curated, validated action metadata extracted from [ActionCardEntity.payloadJson].
 * Only safe `http://` / `https://` URLs are exposed; arbitrary intents/schemes are dropped.
 */
data class ActionCardPayload(
    val metric: String? = null,
    val url: String? = null,
    val prompt: String? = null,
    val actionLabel: String? = null,
)

object ActionCardPayloadParser {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun parse(raw: String?): ActionCardPayload {
        if (raw.isNullOrBlank()) return ActionCardPayload()
        return runCatching {
            val obj = json.parseToJsonElement(raw).jsonObject
            val metric = obj["metric"]?.jsonPrimitive?.content?.trim()?.takeIf { it.isNotEmpty() }?.take(32)
            val rawUrl = obj["url"]?.jsonPrimitive?.content?.trim()
            val safeUrl = rawUrl?.takeIf {
                it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true)
            }
            val prompt = obj["prompt"]?.jsonPrimitive?.content?.trim()?.takeIf { it.isNotEmpty() }?.take(500)
            val actionLabel = obj["action_label"]?.jsonPrimitive?.content?.trim()?.takeIf { it.isNotEmpty() }?.take(28)
            ActionCardPayload(
                metric = metric,
                url = safeUrl,
                prompt = prompt,
                actionLabel = actionLabel,
            )
        }.getOrDefault(ActionCardPayload())
    }
}
