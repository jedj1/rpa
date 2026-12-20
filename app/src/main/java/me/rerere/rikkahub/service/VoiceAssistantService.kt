package me.rerere.rikkahub.service

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSessionService
import android.service.voice.VoiceInteractionSession
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.ui.pages.quickchat.QuickChatActivity
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * Default-assistant entry point (the Gemini/Gemini-styles slot in the system picker).
 *
 * There is deliberately no UI of our own in the session: the system wakes it on the
 * assistant gesture, and the session immediately hands over to [QuickChatActivity] — the
 * half-screen chat panel that floats over whatever app the user is in. The panel opens plain
 * (chat input ready, no voice mode); the full voice conversation is one tap inside the panel.
 * Mic permission follows the normal in-app flow (requested on first use).
 */
class VoiceAssistantService : VoiceInteractionService()

class VoiceAssistantSessionService : VoiceInteractionSessionService(), KoinComponent {
    private val settingsStore: SettingsStore by inject()

    override fun onNewSession(args: Bundle?): VoiceInteractionSession =
        VoiceAssistantSession(this, settingsStore)
}

private class VoiceAssistantSession(
    private val appContext: Context,
    private val settingsStore: SettingsStore,
) : VoiceInteractionSession(appContext) {
    override fun onShow(args: Bundle?, showSessionId: Int) {
        // Read the in-app assistant config (Digital Assistant page). DataStore is cached in memory
        // once the app has run; a cold read is bounded so the wake gesture never hangs on it.
        val settings = runBlocking {
            withTimeoutOrNull(2_000) { settingsStore.settingsFlow.first() }
        }
        val disabled = settings?.displaySetting?.assistantEnabled == false
        if (disabled) {
            // Configured off in the app: acknowledge the wake and do nothing else.
            hide()
            return
        }
        appContext.startActivity(
            Intent(appContext, QuickChatActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION
                )
            }
        )
        // Our real UI lives in the panel activity; the session window is only the wake trigger.
        hide()
    }
}
