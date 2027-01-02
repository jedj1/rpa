package me.rerere.rikkahub.ui.components.glow

import me.rerere.rikkahub.data.datastore.AssistantInvokeGlow
import me.rerere.rikkahub.data.datastore.AssistantInvokeSettings

/**
 * Parameters driving the glow shader's look (ported from MD3-Agent's GlowLook).
 */
data class GlowLook(
    val flow: Float,
    val spread: Float,
    val blobs: Float,
    val blobAmount: Float,
    val saturation: Float,
    val dots: Float,
    val thickness: Float,
) {
    companion object {
        private val ACCENT = GlowLook(flow = 0.14f, spread = 0.22f, blobs = 2f, blobAmount = 0.65f, saturation = 1f, dots = 0f, thickness = 1f)
        private val RAINBOW = GlowLook(flow = 0.2f, spread = 0.12f, blobs = 3f, blobAmount = 0.45f, saturation = 1.05f, dots = 0f, thickness = 1f)
        private const val GRID_AMOUNT = 0.7f

        fun of(glow: AssistantInvokeGlow, grid: Boolean, thickness: Float): GlowLook {
            val base = if (glow == AssistantInvokeGlow.RAINBOW) RAINBOW else ACCENT
            val sized = base.copy(thickness = thickness.coerceIn(AssistantInvokeSettings.MIN_GLOW_THICKNESS, AssistantInvokeSettings.MAX_GLOW_THICKNESS))
            return if (grid) sized.copy(dots = GRID_AMOUNT) else sized
        }
    }
}
