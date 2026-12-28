package me.rerere.rikkahub.data.model

import kotlinx.serialization.Serializable

@Serializable
sealed class Avatar {
    @Serializable
    data object Dummy : Avatar()

    @Serializable
    data class Emoji(val content: String) : Avatar()

    @Serializable
    data class Image(val url: String) : Avatar()

    /**
     * The living bot character (ported from MD3 Agent's Look feature): a polygon body
     * with eyes that morphs through [BotLook.workingShapes] while the assistant generates
     * and settles back to the rest shape when idle. Rendered by
     * [me.rerere.rikkahub.ui.components.avatar.bot.BotAvatar]; every UIAvatar surface
     * draws it, only the chat-reply call site animates it.
     */
    @Serializable
    data class Character(val look: BotLook = BotLook()) : Avatar()
}
