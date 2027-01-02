package me.rerere.rikkahub.ui.components.cursor

/**
 * Live state of the phone-use cursor (ported from MD3-Agent's CursorState).
 *
 * The cursor is a pure rendering concern: tools publish positions / presses /
 * captions into a shared [CursorSession], and any [CursorLayer] composable renders
 * them. Tokens distinguish successive aims/presses so animations only react to new
 * events, never to re-emitted identical state.
 */
data class CursorState(
    val x: Float? = null,
    val y: Float? = null,
    val caption: String? = null,
    val captionToken: Int = 0,
    val travelMs: Int? = null,
    val aimToken: Int = 0,
    val pressed: Boolean = false,
    val pressToken: Int = 0,
    val waiting: Boolean = false,
)
