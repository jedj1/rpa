package me.rerere.rikkahub.service

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import me.rerere.rikkahub.ui.components.cursor.CursorState

/**
 * Shared live state of the agent's on-screen cursor, published by the screen-automation
 * tools (tap / swipe / scroll / global_action) and rendered by [AgentOverlay]'s cursor
 * window while a turn drives the UI. Ported from MD3-Agent's PhoneUseSession cursor half.
 *
 * Tokens make animations react only to new events: every publish bumps the matching
 * token, and the renderer keys its animation on the token, never on re-emitted state.
 */
object AgentCursorSession {
    private val state = MutableStateFlow(CursorState())

    val cursor: StateFlow<CursorState> = state.asStateFlow()

    /** Target the cursor at a point; [travelMs] null = spring, else animated move. */
    fun aim(x: Float, y: Float, travelMs: Int? = null) {
        state.update { it.copy(x = x, y = y, travelMs = travelMs, aimToken = it.aimToken + 1) }
    }

    fun press() {
        state.update { it.copy(pressed = true, pressToken = it.pressToken + 1) }
    }

    fun release() {
        state.update { it.copy(pressed = false) }
    }

    fun say(caption: String?) {
        state.update {
            if (caption == null) it.copy(caption = null) else it.copy(caption = caption, captionToken = it.captionToken + 1)
        }
    }

    fun waiting(isWaiting: Boolean) {
        state.update { it.copy(waiting = isWaiting) }
    }

    fun reset() {
        state.value = CursorState()
    }
}
