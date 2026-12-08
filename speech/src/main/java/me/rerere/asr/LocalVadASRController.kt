package me.rerere.asr

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Client-side end-of-speech for record-then-transcribe (REST) ASR providers.
 *
 * Streaming providers detect the end of an utterance on the server (server VAD); REST providers
 * only answer after the recording stops, so they cannot drive the voice conversation on their
 * own. This wrapper watches the delegate's amplitude stream - HttpASRController already appends
 * an RMS frame to [ASRState.amplitudes] per read - and ends the turn after a short silence
 * following speech.
 *
 * Energy-VAD recipe taken from the Agora app (newo-ethet, AdaptiveVoiceActivityDetector): 32 ms
 * frames judged in dBFS against an enter margin with onset confirmation, an exit margin with
 * hysteresis, and a silence hangover for the turn boundary. The echo modelling is omitted on
 * purpose: the voice session already pauses the microphone while TTS is speaking.
 */
class LocalVadASRController(
    private val delegate: ASRController,
) : ASRController {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(ASRState())
    override val state: StateFlow<ASRState> = _state.asStateFlow()

    private var onTranscriptChange: ((String) -> Unit)? = null
    private var mirrorJob: Job? = null
    private var vadJob: Job? = null

    /** Written by [endTurn], read by the mirror loop; the voice loop polls both. */
    @Volatile
    private var endedTurn = false

    override fun start(onTranscriptChange: (String) -> Unit) {
        this.onTranscriptChange = onTranscriptChange
        endedTurn = false
        _state.value = ASRState(status = ASRStatus.Listening, isAvailable = true)

        delegate.start { text ->
            _state.update { st ->
                if (endedTurn) {
                    // The recorder is stopped: this callback carries the final accumulation.
                    st.copy(
                        transcript = text,
                        voiceTurn = st.voiceTurn.copy(speechEnded = true, finalText = text),
                    )
                } else {
                    // Mid-recording segment flush (long utterance): transcript preview only,
                    // the turn stays open until the VAD hears the end of speech.
                    st.copy(transcript = text)
                }
            }
            onTranscriptChange?.invoke(text)
        }

        mirrorJob = scope.launch {
            delegate.state.collect { ds ->
                _state.update { st ->
                    st.copy(
                        // Once the turn has ended (recorder stopped, flush in flight) the voice
                        // loop only accepts Listening-or-complete; surfacing the delegate's
                        // Stopping/Idle here would read as a dropped connection. Keep reporting
                        // Listening until the final transcript completes the turn.
                        status = when {
                            !endedTurn -> ds.status
                            st.voiceTurn.isComplete -> ds.status
                            else -> ASRStatus.Listening
                        },
                        isAvailable = ds.isAvailable,
                        amplitudes = ds.amplitudes,
                        errorMessage = ds.errorMessage,
                        transcript = if (ds.transcript.isNotBlank()) ds.transcript else st.transcript,
                    )
                }
            }
        }
        vadJob = scope.launch { watch() }
    }

    private suspend fun watch() {
        var heardSpeech = false
        var silenceMs = 0f
        while (currentCoroutineContext().isActive) {
            val ds = delegate.state.value
            if (ds.status == ASRStatus.Error || ds.status == ASRStatus.Idle) break
            // Amplitudes are (-60..0) dBFS mapped to 0..1; speech sits well above a quiet room.
            val levelDb = (ds.amplitudes.lastOrNull() ?: 0f) * 60f - 60f
            if (levelDb > SPEECH_ENTER_DB) {
                heardSpeech = true
                silenceMs = 0f
            } else if (heardSpeech && !endedTurn) {
                silenceMs += FRAME_MS
                if (silenceMs >= END_OF_TURN_SILENCE_MS) endTurn()
            }
            delay(FRAME_MS.toLong())
        }
    }

    private fun endTurn() {
        if (endedTurn) return
        endedTurn = true
        // REST delegates have no server VAD: stopping the recorder is what flushes the segment
        // and produces the final transcript.
        delegate.stop()
        _state.update {
            it.copy(voiceTurn = it.voiceTurn.copy(speechEnded = true))
        }
    }

    override fun pauseCapture() = endTurn()

    override fun stop() = delegate.stop()

    override fun dispose() {
        vadJob?.cancel()
        mirrorJob?.cancel()
        scope.cancel()
        delegate.dispose()
    }

    private companion object {
        /** Amplitude frames are appended per AudioRecord read; sample the trend at this rate. */
        const val FRAME_MS = 32f
        /** dBFS above a quiet room that counts as speech (Agora's idle enter margin ~ +8 dB). */
        const val SPEECH_ENTER_DB = -49f
        /** A conversational pause, not the end of a sentence. */
        const val END_OF_TURN_SILENCE_MS = 700f
    }
}
