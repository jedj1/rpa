package me.rerere.rikkahub.data.knowledge

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ln
import kotlin.uuid.Uuid

/**
 * RAG knowledge base — in-memory store of documents and chunks with retrieval scoring.
 *
 * Deliberately process-scoped (no Room migration, no DB version bump) for v1: documents are
 * added by the assistant via tools and consumed the same session. The store is a singleton
 * object for the same reason [me.rerere.rikkahub.data.ai.tools.ConversationInjections] is —
 * the data is advisory context, not durable user content, and a process death degrades to
 * "the knowledge base is empty", never to a crash or data corruption.
 *
 * Retrieval is two-stage:
 *  1. lexical BM25 over chunks (always available, deterministic, offline);
 *  2. optional vector re-rank when an embedding model is configured and embeddings exist
 *     (cosine similarity), blended 60/40 vector/lexical so both signals contribute.
 *
 * Pure JVM scoring in [KnowledgeScorer] — unit-tested without Android.
 */
object KnowledgeStore {

    data class KnowledgeDoc(
        val id: Uuid,
        val title: String,
        val source: String,
        val createdAtMs: Long,
        val chunkCount: Int,
    )

    data class KnowledgeChunk(
        val docId: Uuid,
        val docTitle: String,
        val index: Int,
        val text: String,
        /** Null until an embedding was computed; vector re-rank is skipped for null rows. */
        val embedding: List<Float>? = null,
    )

    private val chunks = ConcurrentHashMap<Uuid, MutableList<KnowledgeChunk>>()

    fun clear() = chunks.clear()

    fun isEmpty(): Boolean = chunks.isEmpty()

    fun docCount(): Int = chunks.size

    fun chunkCount(): Int = chunks.values.sumOf { it.size }

    fun getDoc(id: Uuid): List<KnowledgeChunk> = chunks[id].orEmpty().toList()

    fun allDocs(): List<KnowledgeDoc> =
        chunks.map { (id, list) ->
            val first = list.firstOrNull()
            KnowledgeDoc(
                id = id,
                title = first?.docTitle.orEmpty(),
                source = "",
                createdAtMs = 0L,
                chunkCount = list.size,
            )
        }.sortedBy { it.title }

    /**
     * Add a document: chunked on blank-line paragraphs (~600 chars target), BM25-indexed.
     * shortcut: chunks are indexed WITHOUT embeddings at add time — retrieval still works
     * (pure BM25); attach embeddings afterwards via [attachEmbeddings] for the vector blend.
     */
    fun addDocument(title: String, text: String): KnowledgeDoc {
        val id = Uuid.random()
        val pieces = chunkText(text)
        val list = pieces.mapIndexed { i, piece ->
            KnowledgeChunk(docId = id, docTitle = title, index = i, text = piece)
        }
        chunks[id] = list.toMutableList()
        return KnowledgeDoc(
            id = id, title = title, source = "",
            createdAtMs = System.currentTimeMillis(), chunkCount = list.size,
        )
    }

    /** Attach embeddings to an existing doc's chunks (suspend — hits the embeddings API). */
    suspend fun attachEmbeddings(
        docId: Uuid,
        embedder: suspend (List<String>) -> List<List<Float>?>?,
    ) {
        val list = chunks[docId] ?: return
        val texts = list.map { it.text }
        val vectors = runCatching { embedder(texts) }.getOrNull() ?: return
        synchronized(list) {
            vectors.forEachIndexed { i, v ->
                if (i < list.size && v != null) list[i] = list[i].copy(embedding = v)
            }
        }
    }

    /** Append to an existing document (chunk count grows); no-op for unknown doc ids. */
    fun appendToDocument(docId: Uuid, text: String) {
        val list = chunks[docId] ?: return
        val base = list.size
        synchronized(list) {
            chunkText(text).forEachIndexed { i, piece ->
                list.add(KnowledgeChunk(docId, list.firstOrNull()?.docTitle.orEmpty(), base + i, piece))
            }
        }
    }

    fun deleteDocument(docId: Uuid): Boolean = chunks.remove(docId) != null

    /**
     * Retrieve up to [topK] chunks for [query]. BM25 first; blended with cosine similarity
     * when both the query and the chunk have embeddings.
     */
    fun retrieve(
        query: String,
        topK: Int = 4,
        queryEmbedding: List<Float>? = null,
    ): List<KnowledgeChunk> {
        val all = chunks.values.flatten()
        if (all.isEmpty() || query.isBlank()) return emptyList()
        val ranked = KnowledgeScorer.rank(query, all, queryEmbedding)
        return ranked.take(topK.coerceIn(1, 12)).map { it.chunk }
    }

    // ---- chunking ----

    /**
     * Split on blank lines into paragraphs, then pack greedily to ~[TARGET_CHARS] with hard
     * overflow at [MAX_CHARS]. Deterministic, no regex over content, no language assumptions.
     */
    internal fun chunkText(
        text: String,
        targetChars: Int = 600,
        maxChars: Int = 1000,
    ): List<String> {
        val paragraphs = text.split(Regex("\\n\\s*\\n")).map { it.trim() }.filter { it.isNotEmpty() }
        if (paragraphs.isEmpty()) return emptyList()
        val out = mutableListOf<String>()
        var current = StringBuilder()
        for (p in paragraphs) {
            if (p.length > maxChars) {
                // Oversized paragraph: flush what we have, hard-split the paragraph.
                if (current.isNotEmpty()) { out.add(current.toString().trim()); current = StringBuilder() }
                p.chunked(maxChars).forEach { out.add(it) }
                continue
            }
            if (current.length + p.length + 2 > targetChars && current.isNotEmpty()) {
                out.add(current.toString().trim())
                current = StringBuilder()
            }
            if (current.isNotEmpty()) current.append("\n\n")
            current.append(p)
        }
        if (current.isNotEmpty()) out.add(current.toString().trim())
        return out.filter { it.isNotBlank() }
    }
}

/**
 * Pure retrieval scoring: BM25 (k1=1.4, b=0.72) with an optional cosine blend. No Android.
 */
object KnowledgeScorer {

    private const val K1 = 1.4
    private const val B = 0.72

    data class Scored(val chunk: KnowledgeStore.KnowledgeChunk, val score: Double)

    internal fun tokenize(text: String): List<String> =
        text.lowercase()
            .map { c -> if (c.isLetterOrDigit()) c else ' ' }
            .joinToString("")
            .split(' ')
            .filter { it.length > 1 }

    fun rank(
        query: String,
        chunks: List<KnowledgeStore.KnowledgeChunk>,
        queryEmbedding: List<Float>? = null,
    ): List<Scored> {
        if (chunks.isEmpty()) return emptyList()
        val docs = chunks.map { tokenize(it.text) }
        val avgLen = docs.sumOf { it.size }.toDouble() / docs.size.coerceAtLeast(1)
        val df = HashMap<String, Int>()
        docs.forEach { doc -> doc.toSet().forEach { term -> df[term] = (df[term] ?: 0) + 1 } }
        val queryTokens = tokenize(query).groupingBy { it }.eachCount()

        return chunks.mapIndexed { i, chunk ->
            val doc = docs[i]
            var bm25 = 0.0
            for ((term, qCount) in queryTokens) {
                val tf = doc.count { it == term }
                if (tf == 0) continue
                val idf = ln(1 + (chunks.size - df[term]!! + 0.5) / (df[term]!! + 0.5))
                val denom = tf + K1 * (1 - B + B * doc.size / avgLen.coerceAtLeast(1.0))
                bm25 += idf * (tf * (K1 + 1)) / denom * qCount
            }
            var score = bm25
            // 60/40 vector/lexical blend when BOTH the query and the chunk carry embeddings.
            // Cosine in [-1,1] is mapped to [0,6] so a strong match (~1.0) is worth about as
            // much as a heavy BM25 hit; chunks without an embedding keep the lexical half.
            val emb = chunk.embedding
            if (emb != null && queryEmbedding != null) {
                val sim = cosine(queryEmbedding, emb)
                score = score * 0.4 + (sim + 1.0) / 2.0 * 6.0
            }
            Scored(chunk, score)
        }.sortedByDescending { it.score }
    }

    /** Cosine similarity; empty/length-mismatched vectors score 0. */
    internal fun cosine(a: List<Float>, b: List<Float>): Double {
        if (a.size != b.size || a.isEmpty()) return 0.0
        var dot = 0.0; var na = 0.0; var nb = 0.0
        for (i in a.indices) { dot += a[i] * b[i]; na += a[i] * a[i]; nb += b[i] * b[i] }
        if (na == 0.0 || nb == 0.0) return 0.0
        return dot / kotlin.math.sqrt(na * nb)
    }
}
