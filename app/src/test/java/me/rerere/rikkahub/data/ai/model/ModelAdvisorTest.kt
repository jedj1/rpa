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
    fun `deterministic ordering`() {
        val cs = listOf(candidate("a"), candidate("b"), candidate("c"))
        val r1 = ModelAdvisor.rank("generic chat", cs)
        val r2 = ModelAdvisor.rank("generic chat", cs.reversed())
        assertEquals(r1.map { it.candidate.displayName }, r2.map { it.candidate.displayName })
    }
}
