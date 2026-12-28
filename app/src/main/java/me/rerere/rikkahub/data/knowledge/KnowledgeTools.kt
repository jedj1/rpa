package me.rerere.rikkahub.data.knowledge

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put
import me.rerere.ai.core.InputSchema
import me.rerere.ai.core.Tool
import me.rerere.ai.ui.UIMessagePart
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * The assistant-facing knowledge/RAG surface: knowledge_add / knowledge_list /
 * knowledge_delete / knowledge_search.
 *
 * Everything is read-only-or-additive to the user's device (the store lives in process
 * memory), so none of these need approval. knowledge_search is the retrieval call used both
 * by the model mid-turn and by ChatService's automatic context injection.
 */
object KnowledgeTools {

    private fun text(payload: kotlinx.serialization.json.JsonObject): List<UIMessagePart> =
        listOf(UIMessagePart.Text(payload.toString()))

    private fun err(code: String, detail: String): List<UIMessagePart> = text(
        buildJsonObject {
            put("error", code)
            put("detail", detail)
        }
    )

    fun addTool(): Tool = Tool(
        name = "knowledge_add",
        description = (
            "Add a document to the conversation's knowledge base for retrieval (RAG). Pass a " +
                "short title and the full text; it is chunked and indexed immediately. Use for " +
                "material worth querying this session: fetched docs, transcripts, notes, " +
                "scraped pages. Later turns retrieve the RELEVANT chunks instead of the model " +
                "re-reading everything."
            ),
        parameters = {
            InputSchema.Obj(
                properties = buildJsonObject {
                    put("title", buildJsonObject {
                        put("type", "string")
                        put("description", "Short document title, e.g. 'ZLT router API notes'.")
                    })
                    put("text", buildJsonObject {
                        put("type", "string")
                        put("description", "Full document text to index.")
                    })
                },
                required = listOf("title", "text"),
            )
        },
        execute = { args ->
            val a = args as? JsonObject ?: JsonObject(emptyMap())
            val title = a["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val body = a["text"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (title.isEmpty() || body.isBlank()) {
                return@Tool err("invalid_args", "title and text are required")
            }
            if (body.length > 200_000) {
                return@Tool err("too_large", "text exceeds 200k characters; split it into multiple documents")
            }
            val doc = KnowledgeStore.addDocument(title, body)
            // Optional vector upgrade: when an embedding model is configured, embed the
            // chunks right away; failure keeps the doc BM25-only.
            runCatching {
                val settings = KnowledgeRetrieverGateway.settingsProvider?.invoke()
                val ref = settings?.let { KnowledgeEmbedder.resolveModel(it) }
                if (ref != null) {
                    KnowledgeStore.attachEmbeddings(doc.id) { texts ->
                        EmbeddingHttpClient.embed(ref, texts)
                    }
                }
            }
            text(buildJsonObject {
                put("ok", true)
                put("doc_id", doc.id.toString())
                put("title", doc.title)
                put("chunks", doc.chunkCount)
                put("detail", "indexed; ask via knowledge_search or just ask questions — relevant chunks are retrieved automatically")
            })
        },
    )

    fun listTool(): Tool = Tool(
        name = "knowledge_list",
        description = "List the documents currently in the knowledge base with their chunk counts. Read-only.",
        parameters = { null },
        execute = { _ ->
            val docs = KnowledgeStore.allDocs()
            text(buildJsonObject {
                put("ok", true)
                put("doc_count", docs.size)
                put("chunk_count", KnowledgeStore.chunkCount())
                putJsonArray("documents") {
                    docs.forEach { d ->
                        add(buildJsonObject {
                            put("doc_id", d.id.toString())
                            put("title", d.title)
                            put("chunks", d.chunkCount)
                        })
                    }
                }
            })
        },
    )

    fun deleteTool(): Tool = Tool(
        name = "knowledge_delete",
        description = "Delete one document (by doc_id from knowledge_list) or the whole knowledge base (all=true). Read-only from the user's perspective.",
        parameters = {
            InputSchema.Obj(
                properties = buildJsonObject {
                    put("doc_id", buildJsonObject {
                        put("type", "string")
                        put("description", "Document id from knowledge_list. Omit when all=true.")
                    })
                    put("all", buildJsonObject {
                        put("type", "boolean")
                        put("description", "true = wipe the knowledge base.")
                    })
                },
            )
        },
        execute = { args ->
            val a = args as? JsonObject ?: JsonObject(emptyMap())
            val all = a["all"]?.jsonPrimitive?.contentOrNull == "true"
            val docId = a["doc_id"]?.jsonPrimitive?.contentOrNull
            when {
                all -> {
                    val n = KnowledgeStore.chunkCount()
                    KnowledgeStore.clear()
                    text(buildJsonObject { put("ok", true); put("deleted_chunks", n) })
                }
                docId != null -> {
                    val uuid = runCatching { kotlin.uuid.Uuid.parse(docId) }.getOrNull()
                        ?: return@Tool err("invalid_doc_id", "doc_id must be a uuid")
                    val ok = KnowledgeStore.deleteDocument(uuid)
                    if (ok) text(buildJsonObject { put("ok", true) })
                    else err("unknown_doc_id", "no document with id $docId")
                }
                else -> err("invalid_args", "pass doc_id or all=true")
            }
        },
    )

    fun searchTool(): Tool = Tool(
        name = "knowledge_search",
        description = (
            "Search the knowledge base and return the most relevant chunks (hybrid BM25 + " +
                "vector ranking when an embedding model is configured). Use for questions the " +
                "indexed documents answer; the top hits carry their document title."
            ),
        parameters = {
            InputSchema.Obj(
                properties = buildJsonObject {
                    put("query", buildJsonObject {
                        put("type", "string")
                        put("description", "What to look for, phrased naturally.")
                    })
                    put("top_k", buildJsonObject {
                        put("type", "integer")
                        put("description", "Max chunks to return (default 4, max 12).")
                    })
                },
                required = listOf("query"),
            )
        },
        execute = { args ->
            val a = args as? JsonObject ?: JsonObject(emptyMap())
            val query = a["query"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (query.isEmpty()) return@Tool err("invalid_args", "query is required")
            val topK = (a["top_k"]?.jsonPrimitive?.intOrNull ?: 4).coerceIn(1, 12)
            val results = KnowledgeRetrieverGateway.retrieve(query, topK)
            text(buildJsonObject {
                put("ok", true)
                put("query", query)
                put("result_count", results.size)
                putJsonArray("chunks") {
                    results.forEach { c ->
                        add(buildJsonObject {
                            put("doc_title", c.docTitle)
                            put("chunk_index", c.index)
                            put("text", c.text)
                        })
                    }
                }
            })
        },
    )
}

/**
 * Indirection between the tools and [KnowledgeStore.retrieve] + [KnowledgeEmbedder]: resolves
 * the embedding model, computes/caches the query embedding, and degrades to pure BM25 on any
 * failure. Kept separate so tests can call KnowledgeStore.retrieve directly without settings.
 */
object KnowledgeRetrieverGateway {

    /**
     * Installed by DI (AppModule): resolves the current Settings without a hard dependency
     * from this module on a Koin singleton. Null/unavailable → pure BM25 retrieval.
     */
    @Volatile
    var settingsProvider: (suspend () -> me.rerere.rikkahub.data.datastore.Settings?)? = null

    suspend fun retrieve(query: String, topK: Int): List<KnowledgeStore.KnowledgeChunk> {
        val settings = runCatching { settingsProvider?.invoke() }.getOrNull()
        return retrieve(query, topK, settings)
    }

    suspend fun retrieve(
        query: String,
        topK: Int,
        settings: me.rerere.rikkahub.data.datastore.Settings?,
    ): List<KnowledgeStore.KnowledgeChunk> {
        val ref = settings?.let { runCatching { KnowledgeEmbedder.resolveModel(it) }.getOrNull() }
        var queryEmbedding: List<Float>? = null
        if (ref != null) {
            queryEmbedding = KnowledgeEmbedder.cached(ref.apiModelId, query)
                ?: EmbeddingHttpClient.embed(ref, listOf(query))?.firstOrNull()?.also {
                    KnowledgeEmbedder.putCached(ref.apiModelId, query, it)
                }
        }
        return KnowledgeStore.retrieve(query, topK, queryEmbedding)
    }
}

/**
 * Minimal OpenAI-compatible /embeddings client. One-shot POST per call; a 429/5xx is NOT
 * retried (retrieval is advisory — degrade to BM25 instead of stalling the turn).
 */
object EmbeddingHttpClient {

    fun embed(ref: KnowledgeEmbedder.EmbeddingModelRef, inputs: List<String>): List<List<Float>?>? {
        return runCatching {
            val client = okhttp3.OkHttpClient.Builder()
                .connectTimeout(java.time.Duration.ofSeconds(15))
                .readTimeout(java.time.Duration.ofSeconds(60))
                .build()
            val payload = buildJsonObject {
                put("model", ref.apiModelId)
                put("input", buildJsonArray { inputs.forEach { add(it) } })
            }.toString()
            val req = okhttp3.Request.Builder()
                .url(ref.baseUrl.trimEnd('/') + "/embeddings")
                .header("Authorization", "Bearer ${ref.apiKey}")
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string() ?: return null
                val obj = kotlinx.serialization.json.Json.parseToJsonElement(body).jsonObject
                val arr = obj["data"]?.jsonArray ?: return null
                arr.map { entry ->
                    entry.jsonObject["embedding"]?.jsonArray
                        ?.map { (it.jsonPrimitive.doubleOrNull ?: 0.0).toFloat() }
                }
            }
        }.getOrNull()
    }
}
