package me.rerere.rikkahub.service

import android.content.Intent
import android.speech.RecognitionService

/**
 * No-op RecognitionService required by the voice-interaction metadata parser: the
 * assistant picker treats a VoiceInteractionService whose
 * `<voice-interaction-service>` XML lacks `android:recognitionService` as invalid and
 * hides it from "Digital assistant app". Actual speech recognition happens in-app via
 * the ASR providers, never through this system hook, so listening here is a no-op.
 */
class VoiceAssistantRecognitionService : RecognitionService() {
    // All three members are abstract on RecognitionService; all are no-ops because
    // recognition happens in-app via the ASR providers, never through this system hook.
    override fun onStartListening(recognizerIntent: Intent?, listener: Callback?) = Unit

    override fun onCancel(listener: Callback?) = Unit

    override fun onStopListening(listener: Callback?) = Unit
}
