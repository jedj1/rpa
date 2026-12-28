package me.rerere.rikkahub.data.knowledge

import java.util.concurrent.ConcurrentHashMap
import kotlin.uuid.Uuid

/**
 * Query-embedding cache + settings plumbing for the retrieval half.
 *
 * The embedding model is picked from the user's providers: the first ENABLED provider that
 * carries an EMBEDDING-type model wins (deterministic: provider order in settings, then model
 * order). When none is configured the retriever degrades to pure BM25 — retrieval must never
 * fail for lack of a paid embedding endpoint.
 *
 * Query embeddings are cached by (modelId, query) for the process lifetime; identical
 * follow-up questions cost nothing.
 */
object KnowledgeEmbedder {

    /** (modelUuid → provider) resolution result, refreshed cheaply on every use. */
    data class EmbeddingModelRef(
        val providerId: Uuid,
        val providerName: String,
        val modelId: Uuid,
        val apiModelId: String,
        val baseUrl: String,
        val apiKey: String,
    )

    private val cache = ConcurrentHashMap<String, List<Float>>()

    fun cached(modelKey: String, query: String): List<Float>? = cache["$modelKey\u0000$query"]

    fun putCached(modelKey: String, query: String, vec: List<Float>) {
        if (cache.size > 256) cache.clear()
        cache["$modelKey\u0000$query"] = vec
    }

    /** Pick the first usable embedding model, or null. Runs on every retrieve — cheap. */
    suspend fun resolveModel(settings: me.rerere.rikkahub.data.datastore.Settings): EmbeddingModelRef? {
        for (provider in settings.providers) {
            if (!provider.enabled) continue
            val model = provider.models.firstOrNull { it.type == me.rerere.ai.provider.ModelType.EMBEDDING }
                ?: continue
            if (provider is me.rerere.ai.provider.ProviderSetting.OpenAI) {
                return EmbeddingModelRef(
                    providerId = provider.id,
                    providerName = provider.name,
                    modelId = model.id,
                    apiModelId = model.modelId,
                    baseUrl = provider.baseUrl,
                    apiKey = provider.apiKey,
                )
            }
            // Only the OpenAI-compatible shape is implemented; others degrade to BM25.
            continue
        }
        return null
    }

    /** Clear on provider changes is unnecessary: entries are keyed by model uuid + query. */
    fun clearCache() = cache.clear()
}
