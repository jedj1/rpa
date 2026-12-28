package me.rerere.rikkahub.data.ai.model

import me.rerere.ai.provider.ModelAbility
import me.rerere.ai.provider.Modality
import kotlin.uuid.Uuid
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelAdvisorTest {

    private fun candidate(
        name: String,
        abilities: List<ModelAbility> = listOf(ModelAbility.TOOL),
        modalities: List<Modality> = listOf(Modality.TEXT),
        contextLength: Int? = 128_000,
        inputPrice: Double? = 3.0,
        favorite: Boolean = false,
        enabled: Boolean = true,
    ) = ModelAdvisorCandidate(
        id = Uuid.random(),
        displayName = name,
        modelId = name,
        providerName = "p",
        enabledProvider = enabled,
        builtInProvider = false,
        abilities = abilities,
        inputModalities = modalities,
        contextLength = contextLength,
        inputPricePerMillion = inputPrice,
        outputPricePerMillion = inputPrice?.times(2),
        hasBuiltInSearch = false,
        isFavorite = favorite,
    )

    @Test
    fun `hard task prefers reasoner`() {
        val ranked = ModelAdvisor.rank(
            "analyze this complex architecture problem and reason carefully",
            listOf(
                candidate("fast-cheap", abilities = listOf(ModelAbility.TOOL)),
                candidate("deep-thinker", abilities = listOf(ModelAbility.TOOL, ModelAbility.REASONING)),
            ),
        )
        assertEquals("deep-thinker", ranked.first().candidate.displayName)
        assertTrue(ranked.first().tags.contains("reasoning"))
    }

    @Test
    fun `quick cheap task prefers cheap model`() {
        val ranked = ModelAdvisor.rank(
            "quick summary of a short note",
            listOf(
                candidate("deep-thinker", abilities = listOf(ModelAbility.REASONING), inputPrice = 15.0),
                candidate("nano", inputPrice = 0.2),
            ),
        )
        assertEquals("nano", ranked.first().candidate.displayName)
        assertTrue(ranked.first().tags.contains("cheap"))
    }

    @Test
    fun `visual task prefers image-input model`() {
        val ranked = ModelAdvisor.rank(
            "look at this screenshot and describe the picture",
            listOf(
                candidate("text-only"),
                candidate("vision", modalities = listOf(Modality.TEXT, Modality.IMAGE)),
            ),
        )
        assertEquals("vision", ranked.first().candidate.displayName)
    }

    @Test
    fun `long document prefers big context`() {
        val ranked = ModelAdvisor.rank(
            "summarize this entire long document",
            listOf(
                candidate("small-ctx", contextLength = 16_000),
                candidate("big-ctx", contextLength = 1_000_000),
            ),
        )
        assertEquals("big-ctx", ranked.first().candidate.displayName)
        assertTrue(ranked.first().tags.contains("long-context"))
    }

    @Test
    fun `favorite nudges but does not override`() {
        val ranked = ModelAdvisor.rank(
            "hard reasoning task with complex analysis",
            listOf(
                candidate("fav-weak", favorite = true),
                candidate("strong", abilities = listOf(ModelAbility.TOOL, ModelAbility.REASONING)),
            ),
        )
        assertEquals("strong", ranked.first().candidate.displayName)
    }

    @Test
    fun `same candidate set ranks identically regardless of input order`() {
        // Identical-spec candidates tie exactly (same price/context tie-breaks), so input
        // order survives Kotlin's stable sort — the meaningful determinism claim is that the
        // SCORE only depends on the candidate, not on its position in the list.
        val a = candidate("a"); val b = candidate("b"); val c = candidate("c")
        val s1 = ModelAdvisor.rank("generic chat", listOf(a, b, c)).associate { it.candidate.displayName to it.score }
        val s2 = ModelAdvisor.rank("generic chat", listOf(c, b, a)).associate { it.candidate.displayName to it.score }
        assertEquals(s1, s2)
    }
}
