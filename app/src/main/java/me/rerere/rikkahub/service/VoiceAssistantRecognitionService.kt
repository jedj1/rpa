package me.rerere.rikkahub.service

import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionService

/**
 * No-op RecognitionService required by the voice-interaction metadata parser: the
 * assistant picker treats a VoiceInteractionService whose
 * `<voice-interaction-service>` XML lacks `android:recognitionService` as invalid and
 * hides it from "Digital assistant app". Actual speech recognition happens in-app via
 * the ASR providers, never through this system hook, so listening here is a no-op.
 */
class VoiceAssistantRecognitionService : RecognitionService() {
    override fun onStartListening(recognizerIntent: Intent?, listener: Callback?) {
        // Not supported: recognition lives inside the app's voice session.
    }

    override fun onCancel(listener: Callback?) = Unit

    override fun onStopListening(listener: Callback?) = Unit

    override fun onCreateSessionStateContext(sessionContext: Bundle?): Bundle? = null
}
