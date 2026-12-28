package me.rerere.rikkahub.data.model

import kotlinx.serialization.Serializable

/**
 * Character body shape for the morphing bot avatar (ported from MD3 Agent's AgentShape,
 * huecoder/MD3-Agent GPL-3.0 — combined into this AGPL-3.0 work). Maps 1:1 to
 * androidx.graphics.shapes MaterialShapes polygons via [me.rerere.rikkahub.ui.components.avatar.bot.BotPolygons].
 */
@Serializable
enum class BotShape {
    CIRCLE, HEXAGON, SQUARE, SLANTED, ARCH, FAN, ARROW, SEMI_CIRCLE, OVAL, PILL, TRIANGLE, DIAMOND, CLAM_SHELL,
    PENTAGON, GEM, SUNNY, VERY_SUNNY, COOKIE_4, COOKIE_6, COOKIE_7, COOKIE_9, COOKIE_12, GHOSTISH, CLOVER_4,
    CLOVER_8, BURST, SOFT_BURST, BOOM, SOFT_BOOM, FLOWER, PUFFY, PUFFY_DIAMOND, PIXEL_CIRCLE, PIXEL_TRIANGLE, BUN, HEART,
}

/**
 * Character body tint. THEME follows the app's Material color scheme; the rest are fixed
 * light/deep pairs adapted from MD3 Agent's ChatTint palette.
 */
@Serializable
enum class BotTint {
    THEME, RED, ORANGE, AMBER, GREEN, TEAL, CYAN, BLUE, INDIGO, PURPLE, PINK, GRAY,
}

/**
 * The living character config: a rest shape + a tint + the ordered list of shapes the
 * body morphs through while the assistant is generating. The `workingShapes` cycle is
 * the signature MD3 animation — one full turn per reply while it streams.
 *
 * Persisted inside [Avatar.Character]; see [me.rerere.rikkahub.data.model.Avatar].
 */
@Serializable
data class BotLook(
    val shape: BotShape = BotShape.CIRCLE,
    val tint: BotTint = BotTint.THEME,
    val workingShapes: List<BotShape> = DEFAULT_WORKING_SHAPES,
) {
    fun toggleWorking(shape: BotShape): BotLook {
        if (shape !in workingShapes) return copy(workingShapes = workingShapes + shape)
        if (workingShapes.size <= MIN_WORKING_SHAPES) return this
        return copy(workingShapes = workingShapes - shape)
    }

    companion object {
        const val MIN_WORKING_SHAPES = 2

        val DEFAULT_WORKING_SHAPES = listOf(
            BotShape.COOKIE_7, BotShape.COOKIE_9, BotShape.GEM, BotShape.COOKIE_12, BotShape.CLOVER_8, BotShape.COOKIE_6,
        )
    }
}
