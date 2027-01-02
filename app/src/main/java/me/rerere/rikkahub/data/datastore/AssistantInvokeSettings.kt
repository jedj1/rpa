package me.rerere.rikkahub.data.datastore

import kotlinx.serialization.Serializable

/**
 * Digital-assistant invocation look (ported from MD3-Agent's AssistantSettings).
 *
 * Controls how the assistant wake surface presents itself: the panel/compact layout,
 * the agent orb, and the edge glow that plays when the assistant opens. Persisted
 * inside [DisplaySetting] (JSON blob under `display_setting`), so adding fields here
 * needs no new top-level preference key.
 */
@Serializable
data class AssistantInvokeSettings(
    val layout: AssistantInvokeLayout = AssistantInvokeLayout.PANEL,
    val showOrb: Boolean = true,
    val glow: AssistantInvokeGlow = AssistantInvokeGlow.ACCENT,
    val glowGrid: Boolean = false,
    val glowThickness: Float = DEFAULT_GLOW_THICKNESS,
    val glowSeconds: Float = DEFAULT_GLOW_SECONDS,
) {
    companion object {
        const val MIN_GLOW_THICKNESS = 0.3f
        const val MAX_GLOW_THICKNESS = 1.5f
        const val DEFAULT_GLOW_THICKNESS = 0.75f
        const val MIN_GLOW_SECONDS = 1f
        const val MAX_GLOW_SECONDS = 6f
        const val DEFAULT_GLOW_SECONDS = 2.4f
    }
}

@Serializable
enum class AssistantInvokeLayout { PANEL, COMPACT }

@Serializable
enum class AssistantInvokeGlow { OFF, ACCENT, RAINBOW }
