package me.rerere.ai.provider

import me.rerere.ai.core.ReasoningLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelCapabilitiesTest {
    @Test
    fun `manual capability overrides take precedence and can disable detected values`() {
        val model = Model(
            abilities = listOf(ModelAbility.TOOL, ModelAbility.REASONING),
            inputModalities = listOf(Modality.TEXT, Modality.IMAGE),
            outputModalities = listOf(Modality.TEXT, Modality.IMAGE),
        ).withCapabilityOverrides(
            toolCalling = false,
            reasoning = true,
            imageInput = false,
            imageOutput = true,
        )

        assertFalse(ModelAbility.TOOL in model.effectiveAbilities())
        assertTrue(ModelAbility.REASONING in model.effectiveAbilities())
        assertEquals(listOf(Modality.TEXT), model.effectiveInputModalities())
        assertEquals(listOf(Modality.TEXT, Modality.IMAGE), model.effectiveOutputModalities())
    }

    @Test
    fun `model override wins over provider and assistant reasoning defaults`() {
        assertEquals(
            ReasoningLevel.HIGH,
            resolveReasoningLevel(
                modelLevel = ReasoningLevel.HIGH,
                providerDefault = ReasoningLevel.LOW,
                assistantLevel = ReasoningLevel.MEDIUM,
            ),
        )
        assertEquals(
            ReasoningLevel.LOW,
            resolveReasoningLevel(
                modelLevel = null,
                providerDefault = ReasoningLevel.LOW,
                assistantLevel = ReasoningLevel.HIGH,
            ),
        )
    }

    @Test
    fun `allowed provider levels clamp unsupported model level`() {
        assertEquals(
            ReasoningLevel.HIGH,
            normalizeReasoningLevel(ReasoningLevel.MAX, listOf(ReasoningLevel.LOW, ReasoningLevel.HIGH)),
        )
        assertEquals(
            ReasoningLevel.AUTO,
            normalizeReasoningLevel(ReasoningLevel.AUTO, listOf(ReasoningLevel.LOW, ReasoningLevel.HIGH)),
        )
    }
}
