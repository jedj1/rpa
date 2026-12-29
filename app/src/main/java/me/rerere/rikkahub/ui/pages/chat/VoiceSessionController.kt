package me.rerere.rikkahub.ui.pages.chat

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import me.rerere.asr.ASRController
import me.rerere.asr.ASRStatus
import me.rerere.rikkahub.R
import me.rerere.rikkahub.service.MessageQueuePausedException
import me.rerere.ai.core.ReasoningLevel
import me.rerere.rikkahub.data.ai.limits.ConversationReasoningOverrides
import kotlin.uuid.Uuid

enum class VoicePhase { Off, Connecting, Listening, Transcribing, Speaking, Error }

data class VoiceSessionState(
    val phase: VoicePhase = VoicePhase.Off,
    val transcript: String = "",
    val error: String? = null,
    val pendingReplies: Int = 0,
    val lastReply: String? = null,
    val muted: Boolean = false,
    /** One-shot flag: set by interruptSpeaking(), consumed by the speak wrapper (barge-in). */
    val interruptGeneration: Boolean = false,
) {
    val isActive: Boolean get() = phase != VoicePhase.Off && phase != VoicePhase.Error
}

/** Capture and generation run independently. Only TTS owns an exclusive microphone pause. */
class VoiceSessionController(
    private val scope: CoroutineScope,
    private val getString: (Int) -> String,
    private val conversationId: Uuid,
    private val enqueueMessage: (String) -> Deferred<String?>,
) {
    private val mutableState = MutableStateFlow(VoiceSessionState())
    val state = mutableState.asStateFlow()
    private var job: Job? = null

    private sealed interface Event {
        data class Utterance(val text: String) : Event
        data class Reply(val text: String?) : Event
        data class Failed(val error: Exception) : Event
    }

    fun start(
        createAsr: () -> ASRController,
        speak: (suspend (String) -> Unit)?,
        stopSpeaking: () -> Unit,
    ) {
        if (job?.isCompleted == false) return
        // Thinking off for the whole voice session: a spoken conversation must not wait on
        // (or read out) reasoning tokens. Same per-conversation override SubAgentEngine uses.
        ConversationReasoningOverrides.set(conversationId, ReasoningLevel.OFF)
        mutableState.value = VoiceSessionState(VoicePhase.Connecting)
        job = scope.launch {
            try {
                stopSpeaking()
                delay(200)
                runSession(createAsr, speak)
            } catch (e: Exception) {
                if (e is CancellationException && !currentCoroutineContext().isActive) throw e
                mutableState.update {
                    it.copy(
                        phase = VoicePhase.Error,
                        error = when (e) {
                            is TimeoutCancellationException -> "Speech recognition timed out. Restart voice mode."
                            is MessageQueuePausedException -> getString(R.string.chat_page_voice_queue_paused)
                            else -> e.message ?: getString(R.string.chat_page_voice_failed)
                        },
                    )
                }
            } finally {
                stopSpeaking()
                ConversationReasoningOverrides.clear(conversationId)
            }
        }
    }

    private suspend fun runSession(
        createAsr: () -> ASRController,
        speak: (suspend (String) -> Unit)?,
    ) = coroutineScope {
        val events = Channel<Event>(Channel.UNLIMITED)
        val submitted = Channel<Deferred<String?>>(Channel.UNLIMITED)
        val replies = ArrayDeque<String>()
        var asr: ASRController? = null
        var capture: Job? = null

        // Await replies in submission order, without blocking capture. Queue removal returns null.
        launch {
            try {
                for (reply in submitted) events.send(Event.Reply(reply.await()))
            } catch (e: Exception) {
                if (e is CancellationException && !isActive) throw e
                events.send(Event.Failed(e))
            }
        }

        try {
            while (isActive) {
                // Finish any sentence already in progress before giving TTS the microphone pause.
                if (speak != null && replies.isNotEmpty() && asr?.state?.value?.voiceTurn?.itemId == null) {
                    capture?.cancelAndJoin()
                    capture = null
                    asr = null
                    mutableState.update { it.copy(phase = VoicePhase.Speaking) }
                    // Barge-in: keep a muted amplitude probe running while TTS talks. Sustained
                    // mic energy above the threshold = the user is talking over the reply.
                    // Cancel TTS (it throws CancellationException inside speak()), drop any
                    // still-queued replies, and fall straight back into listening. Scoped so a
                    // loud TV interrupts the current reply but a burst does not nuke the queue.
                    var bargeIn = false
                    try {
                        speak(replies.removeFirst())
                    } catch (e: BargeInException) {
                        bargeIn = true
                        replies.clear()
                        mutableState.update { it.copy(phase = VoicePhase.Listening) }
                    }
                    if (bargeIn) continue
                    delay(300) // Let the loudspeaker's tail decay before opening the microphone.
                    continue
                }
                if (mutableState.value.muted) {
                    // Muted: keep the mic closed. TTS may keep finishing its sentence.
                    capture?.cancelAndJoin()
                    capture = null
                    asr = null
                    delay(200)
                    continue
                }
                if (capture == null) {
                    mutableState.update { it.copy(phase = VoicePhase.Connecting, transcript = "") }
                    val recorder = createAsr()
                    asr = recorder
                    capture = launch(start = CoroutineStart.UNDISPATCHED) {
                        try {
                            events.send(Event.Utterance(listen(recorder)))
                        } catch (e: Exception) {
                            if (e is CancellationException && !isActive) throw e
                            events.send(Event.Failed(e))
                        }
                    }
                }
                when (val event = events.receive()) {
                    is Event.Utterance -> {
                        capture?.join()
                        capture = null
                        asr = null
                        if (event.text.isNotBlank()) {
                            val reply = enqueueMessage(event.text)
                            mutableState.update { it.copy(transcript = event.text, pendingReplies = it.pendingReplies + 1) }
                            submitted.send(reply)
                        }
                    }
                    is Event.Reply -> {
                        mutableState.update {
                            it.copy(pendingReplies = (it.pendingReplies - 1).coerceAtLeast(0), lastReply = event.text ?: it.lastReply)
                        }
                        event.text?.takeIf { speak != null && it.isNotBlank() }?.let { replies.addLast(it) }
                    }
                    is Event.Failed -> throw event.error
                }
            }
        } finally {
            capture?.cancel()
            // Submitted messages belong to the chat queue; leaving voice mode only detaches observers.
            submitted.close()
        }
    }

    private suspend fun listen(asr: ASRController): String {
        try {
            asr.start {}
            withTimeout(15_000) {
                asr.state.first {
                    check(it.errorMessage == null) { it.errorMessage.orEmpty() }
                    it.status != ASRStatus.Connecting
                }.also { check(it.status == ASRStatus.Listening || it.voiceTurn.isComplete) { "Unable to start speech recognition" } }
            }
            val ended = withTimeout(120_000) {
                asr.state.onEach {
                    check(it.errorMessage == null) { it.errorMessage.orEmpty() }
                    check(it.status == ASRStatus.Listening || it.voiceTurn.isComplete) { "Speech recognition disconnected" }
                    mutableState.update { current -> current.copy(phase = VoicePhase.Listening, transcript = it.transcript) }
                }.first { it.voiceTurn.speechEnded }
            }
            asr.pauseCapture()
            mutableState.update { it.copy(phase = VoicePhase.Transcribing, transcript = ended.transcript) }
            return withTimeout(15_000) {
                asr.state.first {
                    check(it.errorMessage == null) { it.errorMessage.orEmpty() }
                    check(it.voiceTurn.isComplete || it.status == ASRStatus.Listening) {
                        "Speech recognition disconnected before the final transcript was received"
                    }
                    it.voiceTurn.isComplete
                }.voiceTurn.finalText.orEmpty()
            }
        } finally {
            asr.dispose()
        }
    }

    fun stop() {
        job?.cancel()
        mutableState.value = VoiceSessionState()
    }

    /**
     * Speak-over interruption: the UI (VoiceConversationOverlay) taps the orb to interrupt the
     * current reply. The speak wrapper (VoiceMode) watches the interruptGeneration flag,
     * calls stopSpeaking() and throws [BargeInException]; a tap on a non-speaking orb is a
     * no-op.
     */
    fun interruptSpeaking() {
        if (mutableState.value.phase == VoicePhase.Speaking) {
            mutableState.update { it.copy(interruptGeneration = true) }
        }
    }

    /** Consumed by the VoiceMode speak wrapper after it observes [interruptGeneration]. */
    fun stopSpeakingFlag() {
        mutableState.update { it.copy(interruptGeneration = false) }
    }

    /** Thrown inside [start]'s speak lambda to unwind the current reply (barge-in). */
    class BargeInException : CancellationException("barge-in")

    /** Mute closes the microphone but keeps the session (and the model replies) alive. */
    fun setMuted(muted: Boolean) {
        mutableState.update { it.copy(muted = muted) }
    }
}
