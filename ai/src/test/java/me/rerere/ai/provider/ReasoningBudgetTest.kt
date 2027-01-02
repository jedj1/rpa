package me.rerere.ai.provider

import me.rerere.ai.core.ReasoningLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReasoningBudgetTest {
    @Test
    fun `custom budget overrides preset budget and supplies the nearest effort level`() {
        val params = TextGenerationParams(
            model = Model(),
            reasoningLevel = ReasoningLevel.HIGH,
            reasoningBudgetTokens = 1_234,
        )

        assertEquals(1_234, params.effectiveReasoningBudgetTokens)
        assertEquals(ReasoningLevel.LOW, params.effectiveReasoningLevel)
    }

    @Test
    fun `small positive custom budgets stay enabled`() {
        assertEquals(ReasoningLevel.LOW, ReasoningLevel.fromCustomBudgetTokens(1))
        assertEquals(ReasoningLevel.LOW, ReasoningLevel.fromCustomBudgetTokens(500))
        assertEquals(ReasoningLevel.OFF, ReasoningLevel.fromCustomBudgetTokens(0))
    }

    @Test
    fun `zero custom budget disables reasoning and malformed negatives are ignored`() {
        val off = TextGenerationParams(model = Model(), reasoningBudgetTokens = 0)
        assertEquals(ReasoningLevel.OFF, off.effectiveReasoningLevel)
        assertEquals(0, off.effectiveReasoningBudgetTokens)

        val fallback = TextGenerationParams(
            model = Model(),
            reasoningLevel = ReasoningLevel.MEDIUM,
            reasoningBudgetTokens = -5,
        )
        assertEquals(ReasoningLevel.MEDIUM, fallback.effectiveReasoningLevel)
        assertEquals(ReasoningLevel.MEDIUM.budgetTokens, fallback.effectiveReasoningBudgetTokens)
    }

    @Test
    fun `custom budget follows model then assistant precedence`() {
        assertEquals(
            4_096,
            resolveReasoningBudgetTokens(
                modelLevel = null,
                modelBudget = null,
                providerDefault = ReasoningLevel.AUTO,
                assistantBudget = 4_096,
            )
        )
        assertEquals(
            2_048,
            resolveReasoningBudgetTokens(
                modelLevel = ReasoningLevel.LOW,
                modelBudget = 2_048,
                providerDefault = ReasoningLevel.AUTO,
                assistantBudget = 4_096,
            )
        )
        assertNull(
            resolveReasoningBudgetTokens(
                modelLevel = null,
                modelBudget = null,
                providerDefault = ReasoningLevel.LOW,
                assistantBudget = 4_096,
            )
        )
    }
}
