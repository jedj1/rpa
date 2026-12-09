package me.rerere.rikkahub.service

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
import me.rerere.rikkahub.RouteActivity

/**
 * Default-assistant entry point (the Gemini/Gemini-styles slot in the system picker).
 *
 * There is deliberately no UI of our own in the session: the system wakes it on the
 * assistant gesture, and the session immediately hands over to RouteActivity with
 * [RouteActivity.EXTRA_START_VOICE_MODE], which opens a fresh conversation in voice mode.
 * Mic permission follows the normal in-app flow (requested on first use).
 */
class VoiceAssistantService : VoiceInteractionService()

class VoiceAssistantSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession = VoiceAssistantSession(this)
}

private class VoiceAssistantSession(context: Context) : VoiceInteractionSession(context) {
    override fun onShow(args: Bundle?, showSessionId: String) {
        context.startActivity(
            Intent(context, RouteActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                putExtra(RouteActivity.EXTRA_START_VOICE_MODE, true)
            }
        )
        // Our real UI lives in the app; the session window is only the wake trigger.
        hide()
    }
}
