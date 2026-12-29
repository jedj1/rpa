package me.rerere.rikkahub.ui.pages.chat

import me.rerere.rikkahub.R
import android.util.Log
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.first
import me.rerere.ai.ui.UIMessagePart
import me.rerere.asr.ASRController
import me.rerere.asr.ASRProviderSetting
import me.rerere.asr.LocalVadASRController
import me.rerere.asr.providers.DashScopeASRController
import me.rerere.asr.providers.VolcengineASRController
import me.rerere.asr.providers.OpenAIRealtimeASRController
import me.rerere.asr.providers.SystemSTTController
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.datastore.getSelectedASRProvider
import me.rerere.rikkahub.data.datastore.getSelectedTTSProvider
import me.rerere.rikkahub.ui.components.ai.VoiceConversationOverlay
import me.rerere.rikkahub.ui.components.ui.permission.PermissionManager
import me.rerere.rikkahub.ui.hooks.createController
import me.rerere.rikkahub.ui.components.ui.permission.PermissionRecordAudio
import me.rerere.rikkahub.ui.components.ui.permission.rememberPermissionState
import me.rerere.rikkahub.ui.context.LocalASRState
import me.rerere.rikkahub.ui.context.LocalTTSState
import me.rerere.rikkahub.ui.context.LocalToaster
import me.rerere.rikkahub.utils.extractQuotedContentAsText
import me.rerere.rikkahub.utils.removeBracketedContent
import me.rerere.rikkahub.utils.stripMarkdown
import okhttp3.OkHttpClient
import org.koin.compose.koinInject

private const val TAG = "VoiceMode"

/** Lives above adaptive drawer branches, so resizing does not recreate the voice session. */
@Composable
fun rememberVoiceModeStarter(vm: ChatVM, settings: Settings): () -> Unit {
    val context = LocalContext.current.applicationContext
    val client = koinInject<OkHttpClient>()
    val asr = LocalASRState.current
    val tts = LocalTTSState.current
    val toaster = LocalToaster.current
    val permission = rememberPermissionState(PermissionRecordAudio)
    PermissionManager(permission)
    val voice = vm.voiceSession
    val state by voice.state.collectAsStateWithLifecycle()
    val provider = settings.getSelectedASRProvider()
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(voice, lifecycleOwner, provider, settings.getSelectedTTSProvider()) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) voice.stop()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            voice.stop()
        }
    }

    val start: () -> Unit = {
        val blocked = when {
            provider == null -> context.getString(R.string.chat_page_voice_configure_asr)
            vm.currentChatModel.value == null -> context.getString(R.string.chat_page_voice_select_model)
            asr.state.value.isRecording -> context.getString(R.string.chat_page_voice_finish_dictation)
            vm.messageQueue.value.paused && vm.messageQueue.value.messages.isNotEmpty() ->
                context.getString(R.string.chat_page_voice_resume_queue)
            vm.conversation.value.currentMessages.any { message ->
                message.parts.any { it is UIMessagePart.Tool && it.isPending }
            } -> context.getString(R.string.chat_page_voice_pending_tools)
            else -> null
        }
        when {
            blocked != null -> toaster.show(message = blocked)
            !permission.allRequiredPermissionsGranted -> permission.requestPermissions()
            else -> {
                // speak is ALWAYS passed: whether TTS can speak is decided at speak-time, inside
                // the lambda, not once at start. A provider that becomes available after the
                // session has started (or a settings blip on the first frame) used to leave
                // `speak = null` for the whole session, and the session then ran without any
                // TTS while looking perfectly healthy — "STT works, TTS just doesn't".
                // Explicit label: a local lambda is not labelled by its val name, and a
                // return to the enclosing `start` would be a non-local return (illegal here).
                val speakReply: suspend (String) -> Unit = speakReply@{ reply ->
                    if (!tts.isAvailable.value) {
                        Log.w(TAG, "voice: TTS unavailable at speak-time (no provider selected)")
                        toaster.show(message = context.getString(R.string.chat_page_voice_tts_unavailable))
                        return@speakReply
                    }
                    // Barge-in: if the user tapped the orb while this reply was being spoken,
                    // stop TTS and unwind with BargeInException so the session loop drops the
                    // queued replies and re-opens the microphone immediately (Grok/Dots-style
                    // speak-over). Consume the flag so it fires once.
                    if (voice.state.value.interruptGeneration) {
                        voice.stopSpeakingFlag()
                        tts.stop()
                        throw me.rerere.rikkahub.ui.pages.chat.VoiceSessionController.BargeInException()
                    }
                    var text = reply
                    if (settings.displaySetting.ttsOnlyReadQuoted) {
                        text = text.extractQuotedContentAsText() ?: text
                    }
                    if (settings.displaySetting.ttsOnlyReadOutsideBrackets) {
                        text = text.removeBracketedContent() ?: text
                    }
                    text = text.stripMarkdown()
                    Log.d(TAG, "voice: speaking ${text.length} chars")
                    if (text.isNotBlank()) {
                        tts.speak(text)
                        // Network TTS has a synthesis gap: isSpeaking stays false until
                        // playback starts, so "already false" here would return instantly
                        // and reopen the microphone before a word was heard. Wait for
                        // speaking to BEGIN (capped, a silent synthesis failure must not
                        // wedge the session), then for it to END. playbackState.Ended is
                        // also emitted between chunks; isSpeaking stays true until the
                        // whole synthesis/playback queue finishes.
                        //
                        // If synthesis silently produces nothing (no error, isSpeaking never
                        // flips) the wait gives up, we log it and let the session keep
                        // listening instead of dying with a timeout error.
                        val began = withTimeoutOrNull(30_000) {
                            combine(tts.isSpeaking, tts.error) { speaking, error ->
                                check(error == null) { error.orEmpty() }
                                speaking
                            }.first { it }
                        }
                        if (began == null) {
                            Log.w(TAG, "voice: TTS never started speaking (silent synthesis) - continuing to listen")
                            return@speakReply
                        }
                        combine(tts.isSpeaking, tts.error) { speaking, error ->
                            check(error == null) { error.orEmpty() }
                            !speaking
                        }.first { it }
                    }
                }
                voice.start(
                    createAsr = { createVoiceAsr(context, client, checkNotNull(provider)) },
                    speak = speakReply,
                    stopSpeaking = tts::stop,
                )
            }
        }
    }

    if (state.isActive) {
        val view = LocalView.current
        DisposableEffect(view) {
            val previous = view.keepScreenOn
            view.keepScreenOn = true
            onDispose { view.keepScreenOn = previous }
        }
    }
    return start
}

private fun createVoiceAsr(context: Context, client: OkHttpClient, provider: ASRProviderSetting): ASRController {
    val delegate = when (provider) {
        is ASRProviderSetting.OpenAIRealtime -> {
            check(provider.apiKey.isNotBlank()) { context.getString(R.string.chat_page_voice_configure_key) }
            OpenAIRealtimeASRController(context, client, provider)
        }
        is ASRProviderSetting.DashScope -> {
            check(provider.apiKey.isNotBlank()) { context.getString(R.string.chat_page_voice_configure_key) }
            DashScopeASRController(context, client, provider)
        }
        is ASRProviderSetting.Volcengine -> {
            check(provider.apiKey.isNotBlank()) { context.getString(R.string.chat_page_voice_configure_key) }
            VolcengineASRController(context, client, provider)
        }
        else -> {
            // SystemSTT endpoints on the engine side (a results callback ends the turn) and
            // emits no amplitude stream, so LocalVadASRController would wait forever and time
            // out. Everything else is a record-then-transcribe (REST) provider with no server
            // endpointing: wrap it so client-side VAD can end the turn.
            if (provider is ASRProviderSetting.SystemSTT) {
                SystemSTTController(context, provider)
            } else {
                val base = createController(context, client, provider)
                    ?: error(context.getString(R.string.chat_page_voice_configure_asr))
                LocalVadASRController(base)
            }
        }
    }
    val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
        .setAudioAttributes(AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build())
        .build()
    return object : ASRController by delegate {
        override fun start(onTranscriptChange: (String) -> Unit) {
            check(audioManager.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                "Unable to acquire audio focus for the microphone. Try again later."
            }
            delegate.start(onTranscriptChange)
        }

        override fun dispose() {
            try { delegate.dispose() } finally { audioManager.abandonAudioFocusRequest(focus) }
        }
    }
}
