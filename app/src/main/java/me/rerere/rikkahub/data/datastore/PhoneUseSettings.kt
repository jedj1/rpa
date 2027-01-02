package me.rerere.rikkahub.data.datastore

import kotlinx.serialization.Serializable

/**
 * Phone-use cursor settings (forked from MD3-Agent's PhoneUseSettings).
 *
 * This is deliberately the CURSOR-ONLY slice of MD3's phone-use feature — cursor size,
 * shape, agent placement, caption and motion trail, plus the tap sound — without the
 * accessibility-window driving shell (touch guard, keep-awake, dimming, chat panel,
 * python control). The cursor renders through the existing AgentOverlay
 * (TYPE_APPLICATION_OVERLAY), so no accessibility window is involved.
 *
 * Persisted inside [DisplaySetting] (JSON blob under `display_setting`).
 */
@Serializable
data class PhoneUseSettings(
    /** Whether the cursor overlay shows while the agent automates the screen. */
    val overlay: Boolean = true,
    val cursorSize: Float = DEFAULT_CURSOR_SIZE,
    val cursorShape: CursorShape = CursorShape.BIBATA_MODERN,
    val cursorCaption: Boolean = true,
    val cursorTrail: Boolean = false,
    val agentPlacement: AgentPlacement = AgentPlacement.BESIDE_CURSOR,
    val tapSound: TapSound = TapSound.SOFT_A,
    val soundVolume: Float = DEFAULT_SOUND_VOLUME,
) {
    companion object {
        const val MIN_CURSOR_SIZE = 0.7f
        const val MAX_CURSOR_SIZE = 1.8f
        const val DEFAULT_CURSOR_SIZE = 1f
        const val DEFAULT_SOUND_VOLUME = 0.6f
    }
}

@Serializable
enum class CursorShape { BIBATA_MODERN, BIBATA_ORIGINAL, ROUNDED }

@Serializable
enum class AgentPlacement { BESIDE_CURSOR, ON_CURSOR, HIDDEN }

@Serializable
enum class TapSound { OFF, SOFT_A, SOFT_B, MOUSE }
