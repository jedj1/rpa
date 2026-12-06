package me.rerere.asr.providers

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import me.rerere.asr.ASRController
import me.rerere.asr.ASRProviderSetting
import me.rerere.asr.ASRState
import me.rerere.asr.ASRStatus

/**
 * ASR via the system engine (android.speech.SpeechRecognizer) - no key, no HTTP.
 * The engine does its own endpointing: it emits a final result per phrase, so finals
 * accumulate into the transcript and partials preview the phrase in flight.
 * SpeechRecognizer must be created and driven from the main thread.
 */
class SystemSTTController(
    private val context: Context,
    private val provider: ASRProviderSetting.SystemSTT,
) : ASRController {
    private val _state = MutableStateFlow(
        ASRState(isAvailable = SpeechRecognizer.isRecognitionAvailable(context))
    )
    override val state: StateFlow<ASRState> = _state.asStateFlow()

    private var recognizer: SpeechRecognizer? = null
    private var onTranscriptChange: ((String) -> Unit)? = null
    private val finished = StringBuilder()

    override fun start(onTranscriptChange: (String) -> Unit) {
        this.onTranscriptChange = onTranscriptChange
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            _state.value = _state.value.copy(
                status = ASRStatus.Error,
                errorMessage = "System speech recognition is not available",
            )
            return
        }
        finished.clear()
        _state.value = _state.value.copy(status = ASRStatus.Listening, errorMessage = null, transcript = "")
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            if (provider.language.isNotBlank()) putExtra(RecognizerIntent.EXTRA_LANGUAGE, provider.language)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        recognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
            setRecognitionListener(listener)
            startListening(intent)
        }
    }

    private fun emit(partial: String?) {
        val text = (if (finished.isNotEmpty()) finished.toString() + " " else "") + (partial ?: "")
        _state.value = _state.value.copy(transcript = text.trim())
        onTranscriptChange?.invoke(text.trim())
    }

    private val listener = object : RecognitionListener {
        override fun onResults(results: Bundle) {
            val text = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull().orEmpty().trim()
            if (text.isNotEmpty()) {
                if (finished.isNotEmpty()) finished.append(' ')
                finished.append(text)
            }
            emit(null)
        }

        override fun onPartialResults(partialResults: Bundle) {
            emit(
                partialResults.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
            )
        }

        override fun onError(error: Int) {
            // Keep the accumulated text; surface the failure without wiping what was said.
            val message = when (error) {
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                    "No speech detected"
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Missing RECORD_AUDIO permission"
                else -> "Speech recognizer error $error"
            }
            _state.value = _state.value.copy(status = ASRStatus.Error, errorMessage = message)
        }

        override fun onReadyForSpeech(params: Bundle?) {
            _state.value = _state.value.copy(status = ASRStatus.Listening)
        }

        override fun onEndOfSpeech() {
            _state.value = _state.value.copy(status = ASRStatus.Stopping)
        }

        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    override fun stop() {
        recognizer?.stopListening()
        _state.value = _state.value.copy(status = ASRStatus.Idle)
        onTranscriptChange = null
    }

    override fun dispose() {
        recognizer?.destroy()
        recognizer = null
        onTranscriptChange = null
        _state.value = _state.value.copy(status = ASRStatus.Idle)
    }
}
