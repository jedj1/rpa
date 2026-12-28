package me.rerere.rikkahub.data.knowledge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KnowledgeStoreTest {

    @Test
    fun `chunking packs paragraphs to target and splits oversized`() {
        val paras = List(8) { "para ${'a' + it}".repeat(40) } // ~360 chars each
        val chunks = KnowledgeStore.chunkText(paras.joinToString("\n\n"))
        assertTrue(chunks.size in 3..8)
        assertTrue(chunks.all { it.length <= 1000 })
        // oversize paragraph hard-splits
        val big = "x".repeat(2500)
        val oversized = KnowledgeStore.chunkText(big)
        assertEquals(3, oversized.size)
        assertTrue(oversized.all { it.length <= 1000 })
    }

    @Test
    fun `bm25 ranks the matching doc first`() {
        KnowledgeStore.clear()
        val d1 = KnowledgeStore.addDocument(
            "Router API",
            "The login endpoint uses a CSRF token. Passwords are hashed with sha256.",
        )
        KnowledgeStore.addDocument(
            "Shopping list",
            "Buy eggs, tomatoes and laundry detergent at the market.",
        )
        val hits = KnowledgeStore.retrieve("csrf token login", 1)
        assertEquals(1, hits.size)
        assertEquals(d1.id, hits[0].docId)
        KnowledgeStore.clear()
    }

    @Test
    fun `delete and empty store`() {
        KnowledgeStore.clear()
        assertTrue(KnowledgeStore.isEmpty())
        val d = KnowledgeStore.addDocument("t", "some text to index here for deletion")
        assertTrue(KnowledgeStore.deleteDocument(d.id))
        assertTrue(KnowledgeStore.isEmpty())
        assertTrue(KnowledgeStore.retrieve("deletion", 4).isEmpty())
    }
}
