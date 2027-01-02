package me.rerere.ai.provider

/**
 * Effective capability values after applying optional user overrides.
 * Null means "use detected/provider metadata"; non-null is an explicit user choice.
 */
fun Model.effectiveAbilities(): List<ModelAbility> {
    val current = abilities.toMutableSet()
    manualToolCalling?.let { if (it) current.add(ModelAbility.TOOL) else current.remove(ModelAbility.TOOL) }
    manualReasoning?.let { if (it) current.add(ModelAbility.REASONING) else current.remove(ModelAbility.REASONING) }
    return listOf(ModelAbility.TOOL, ModelAbility.REASONING).filter { it in current }
}

fun Model.effectiveInputModalities(): List<Modality> =
    manualImageInput?.let { enabled ->
        if (enabled) (inputModalities + Modality.IMAGE).distinct()
        else inputModalities.filter { it != Modality.IMAGE }
    } ?: inputModalities

fun Model.effectiveOutputModalities(): List<Modality> =
    manualImageOutput?.let { enabled ->
        if (enabled) (outputModalities + Modality.IMAGE).distinct()
        else outputModalities.filter { it != Modality.IMAGE }
    } ?: outputModalities

fun Model.withCapabilityOverrides(
    toolCalling: Boolean? = manualToolCalling,
    reasoning: Boolean? = manualReasoning,
    imageInput: Boolean? = manualImageInput,
    imageOutput: Boolean? = manualImageOutput,
): Model {
    val nextAbilities = abilities.toMutableSet().apply {
        toolCalling?.let { if (it) add(ModelAbility.TOOL) else remove(ModelAbility.TOOL) }
        reasoning?.let { if (it) add(ModelAbility.REASONING) else remove(ModelAbility.REASONING) }
    }
    val nextInput = imageInput?.let { enabled ->
        if (enabled) (inputModalities + Modality.IMAGE).distinct()
        else inputModalities.filter { it != Modality.IMAGE }
    } ?: inputModalities
    val nextOutput = imageOutput?.let { enabled ->
        if (enabled) (outputModalities + Modality.IMAGE).distinct()
        else outputModalities.filter { it != Modality.IMAGE }
    } ?: outputModalities
    return copy(
        abilities = nextAbilities.toList(),
        inputModalities = nextInput,
        outputModalities = nextOutput,
        manualToolCalling = toolCalling,
        manualReasoning = reasoning,
        manualImageInput = imageInput,
        manualImageOutput = imageOutput,
    )
}

fun resolveReasoningLevel(
    modelLevel: me.rerere.ai.core.ReasoningLevel?,
    providerDefault: me.rerere.ai.core.ReasoningLevel,
    assistantLevel: me.rerere.ai.core.ReasoningLevel,
): me.rerere.ai.core.ReasoningLevel =
    modelLevel ?: providerDefault.takeIf { it != me.rerere.ai.core.ReasoningLevel.AUTO } ?: assistantLevel

fun resolveReasoningBudgetTokens(
    modelLevel: me.rerere.ai.core.ReasoningLevel?,
    modelBudget: Int?,
    providerDefault: me.rerere.ai.core.ReasoningLevel,
    assistantBudget: Int?,
): Int? = when {
    modelLevel != null -> modelBudget?.takeIf { it >= 0 }
    providerDefault != me.rerere.ai.core.ReasoningLevel.AUTO -> null
    else -> assistantBudget?.takeIf { it >= 0 }
}

fun normalizeReasoningLevel(
    level: me.rerere.ai.core.ReasoningLevel,
    allowed: List<me.rerere.ai.core.ReasoningLevel>,
): me.rerere.ai.core.ReasoningLevel {
    if (allowed.isEmpty() || level == me.rerere.ai.core.ReasoningLevel.AUTO) return level
    if (level in allowed) return level
    return allowed.maxByOrNull { it.budgetTokens } ?: me.rerere.ai.core.ReasoningLevel.AUTO
}
