package me.rerere.rikkahub.ui.hooks

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import me.rerere.asr.ASRController
import me.rerere.asr.ASRProviderSetting
import me.rerere.asr.ASRState
import me.rerere.asr.providers.DashScopeASRController
import me.rerere.asr.providers.DashScopeStreamingASRController
import me.rerere.asr.providers.MiMoASRController
import me.rerere.asr.providers.OpenAIRealtimeASRController
import me.rerere.asr.providers.StepASRController
import me.rerere.asr.providers.VolcengineASRController
import android.speech.SpeechRecognizer
import me.rerere.asr.providers.SystemSTTController
import me.rerere.asr.providers.http.AssemblyAiTransport
import me.rerere.asr.providers.http.AzureSpeechTransport
import me.rerere.asr.providers.http.CloudflareTransport
import me.rerere.asr.providers.http.DeepgramTransport
import me.rerere.asr.providers.http.ElevenLabsTransport
import me.rerere.asr.providers.http.GladiaTransport
import me.rerere.asr.providers.http.GoogleCloudSttTransport
import me.rerere.asr.providers.http.HttpASRController
import me.rerere.asr.providers.http.HttpASRTransport
import me.rerere.asr.providers.http.OpenAiCompatibleTransport
import me.rerere.asr.providers.http.RevAiTransport
import me.rerere.asr.providers.http.SixtyDbTransport
import me.rerere.asr.providers.http.SonioxTransport
import me.rerere.asr.providers.http.SpeechmaticsTransport
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.datastore.getSelectedASRProvider
import okhttp3.OkHttpClient
import org.koin.compose.koinInject

@Composable
fun rememberCustomAsrState(): CustomAsrState {
    val context = LocalContext.current
    val settingsStore = koinInject<SettingsStore>()
    val httpClient = koinInject<OkHttpClient>()
    val settings by settingsStore.settingsFlow.collectAsStateWithLifecycle()

    val asrState = remember {
        CustomAsrStateImpl(context.applicationContext, httpClient)
    }

    DisposableEffect(settings.selectedASRProviderId, settings.asrProviders) {
        asrState.updateProvider(settings.getSelectedASRProvider())
        onDispose { }
    }

    DisposableEffect(asrState) {
        onDispose {
            asrState.cleanup()
        }
    }

    return asrState
}

interface CustomAsrState {
    val state: StateFlow<ASRState>
    fun start(onTranscriptChange: (String) -> Unit)
    fun stop()
    fun cleanup()
}

private class CustomAsrStateImpl(
    private val context: Context,
    private val httpClient: OkHttpClient
) : CustomAsrState {
    private var controller: ASRController? = null
    private val idleState = MutableStateFlow(ASRState())

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val audioFocusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )
        .setAcceptsDelayedFocusGain(false)
        .build()

    override val state: StateFlow<ASRState>
        get() = controller?.state ?: idleState

    fun updateProvider(provider: ASRProviderSetting?) {
        controller?.dispose()
        controller = provider?.let { createController(it) }
        if (controller == null) {
            idleState.value = ASRState()
        }
    }

    override fun start(onTranscriptChange: (String) -> Unit) {
        val result = audioManager.requestAudioFocus(audioFocusRequest)
        if (result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            controller?.start(onTranscriptChange)
        }
    }

    override fun stop() {
        controller?.stop()
        audioManager.abandonAudioFocusRequest(audioFocusRequest)
    }

    override fun cleanup() {
        controller?.dispose()
        controller = null
        audioManager.abandonAudioFocusRequest(audioFocusRequest)
    }

    private fun createController(provider: ASRProviderSetting): ASRController? {
        return when (provider) {
            is ASRProviderSetting.OpenAIRealtime -> {
                if (provider.apiKey.isBlank()) return null
                OpenAIRealtimeASRController(context, httpClient, provider)
            }

            is ASRProviderSetting.DashScope -> {
                if (provider.apiKey.isBlank()) return null
                DashScopeASRController(context, httpClient, provider)
            }

            is ASRProviderSetting.Volcengine -> {
                if (provider.apiKey.isBlank()) return null
                VolcengineASRController(context, httpClient, provider)
            }

            is ASRProviderSetting.MiMo -> {
                if (provider.apiKey.isBlank()) return null
                MiMoASRController(context, httpClient, provider)
            }

            is ASRProviderSetting.Step -> {
                if (provider.apiKey.isBlank()) return null
                StepASRController(context, httpClient, provider)
            }

            is ASRProviderSetting.DashScopeStreaming -> {
                if (provider.apiKey.isBlank()) return null
                DashScopeStreamingASRController(context, httpClient, provider)
            }

            // ── Non-streaming HTTP providers ─────────────────────────────────────
            // These share HttpASRController (capture + segmentation + accumulation);
            // only the wire format differs, so each branch just builds its transport.
            is ASRProviderSetting.SystemSTT -> {
                // No credentials: availability is decided by the system engine.
                if (!SpeechRecognizer.isRecognitionAvailable(context)) return null
                SystemSTTController(context, provider)
            }

            is ASRProviderSetting.Cloudflare -> {
                if (provider.apiKey.isBlank() || provider.accountId.isBlank()) return null
                httpController(provider.sampleRate, provider.segmentDurationSec, "CloudflareASR") {
                    CloudflareTransport(httpClient, provider.apiKey, provider.accountId, provider.model)
                }
            }

            is ASRProviderSetting.SixtyDb -> {
                if (provider.apiKey.isBlank()) return null
                httpController(provider.sampleRate, provider.segmentDurationSec, "60dbASR") {
                    SixtyDbTransport(httpClient, provider.apiKey, provider.baseUrl, provider.language)
                }
            }

            is ASRProviderSetting.Groq -> {
                if (provider.apiKey.isBlank()) return null
                httpController(provider.sampleRate, provider.segmentDurationSec, "GroqASR") {
                    OpenAiCompatibleTransport(
                        http = httpClient,
                        tag = "GroqASR",
                        apiKey = provider.apiKey,
                        url = "${provider.baseUrl.trimEnd('/')}/audio/transcriptions",
                        model = provider.model,
                        language = provider.language,
                    )
                }
            }

            is ASRProviderSetting.Deepgram -> {
                if (provider.apiKey.isBlank()) return null
                httpController(provider.sampleRate, provider.segmentDurationSec, "DeepgramASR") {
                    DeepgramTransport(httpClient, provider.apiKey, provider.model, provider.language)
                }
            }

            is ASRProviderSetting.AssemblyAi -> {
                if (provider.apiKey.isBlank()) return null
                httpController(provider.sampleRate, provider.segmentDurationSec, "AssemblyAiASR") {
                    AssemblyAiTransport(httpClient, provider.apiKey, provider.baseUrl, provider.language)
                }
            }

            is ASRProviderSetting.Gladia -> {
                if (provider.apiKey.isBlank()) return null
                httpController(provider.sampleRate, provider.segmentDurationSec, "GladiaASR") {
                    GladiaTransport(httpClient, provider.apiKey, provider.baseUrl, provider.language)
                }
            }

            is ASRProviderSetting.Speechmatics -> {
                if (provider.apiKey.isBlank()) return null
                httpController(provider.sampleRate, provider.segmentDurationSec, "SpeechmaticsASR") {
                    SpeechmaticsTransport(
                        http = httpClient,
                        apiKey = provider.apiKey,
                        baseUrl = provider.baseUrl,
                        language = provider.language,
                        operatingPoint = provider.operatingPoint,
                    )
                }
            }

            is ASRProviderSetting.Soniox -> {
                if (provider.apiKey.isBlank()) return null
                httpController(provider.sampleRate, provider.segmentDurationSec, "SonioxASR") {
                    SonioxTransport(httpClient, provider.apiKey, provider.baseUrl, provider.language)
                }
            }

            is ASRProviderSetting.RevAi -> {
                if (provider.apiKey.isBlank()) return null
                httpController(provider.sampleRate, provider.segmentDurationSec, "RevAiASR") {
                    RevAiTransport(httpClient, provider.apiKey, provider.baseUrl, provider.language)
                }
            }

            is ASRProviderSetting.Telnyx -> {
                if (provider.apiKey.isBlank()) return null
                httpController(provider.sampleRate, provider.segmentDurationSec, "TelnyxASR") {
                    OpenAiCompatibleTransport(
                        http = httpClient,
                        tag = "TelnyxASR",
                        apiKey = provider.apiKey,
                        url = "${provider.baseUrl.trimEnd('/')}/v2/ai/audio/transcriptions",
                        model = provider.model,
                        language = provider.language,
                    )
                }
            }

            is ASRProviderSetting.GoogleCloudStt -> {
                if (provider.apiKey.isBlank()) return null
                httpController(provider.sampleRate, provider.segmentDurationSec, "GoogleSttASR") {
                    GoogleCloudSttTransport(
                        http = httpClient,
                        apiKey = provider.apiKey,
                        language = provider.language,
                        model = provider.model,
                        sampleRate = provider.sampleRate,
                    )
                }
            }

            is ASRProviderSetting.AzureSpeech -> {
                if (provider.apiKey.isBlank() || provider.region.isBlank()) return null
                httpController(provider.sampleRate, provider.segmentDurationSec, "AzureSpeechASR") {
                    AzureSpeechTransport(
                        http = httpClient,
                        apiKey = provider.apiKey,
                        region = provider.region,
                        language = provider.language,
                        profanity = provider.profanity,
                        sampleRate = provider.sampleRate,
                    )
                }
            }

            is ASRProviderSetting.ElevenLabsAsr -> {
                if (provider.apiKey.isBlank()) return null
                httpController(provider.sampleRate, provider.segmentDurationSec, "ElevenLabsASR") {
                    ElevenLabsTransport(
                        http = httpClient,
                        apiKey = provider.apiKey,
                        model = provider.model,
                        language = provider.language,
                    )
                }
            }
        }
    }

    /**
     * Builds the shared segmented-HTTP controller.
     *
     * [transport] is a lambda so the transport is only constructed once the provider has
     * passed its credential check, matching the early-return style of the branches above.
     */
    private fun httpController(
        sampleRate: Int,
        segmentDurationSec: Int,
        tag: String,
        transport: () -> HttpASRTransport,
    ): ASRController = HttpASRController(
        context = context,
        httpClient = httpClient,
        sampleRate = sampleRate,
        segmentDurationSec = segmentDurationSec,
        maxSegmentBytes = HttpASRController.DEFAULT_MAX_SEGMENT_BYTES,
        tag = tag,
        transport = transport(),
    )
}
