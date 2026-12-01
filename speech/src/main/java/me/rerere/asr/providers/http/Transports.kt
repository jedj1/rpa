package me.rerere.asr.providers.http

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

/**
 * Transports for the non-streaming ASR vendors.
 *
 * Each one is the wire format for a single vendor: build a request from a WAV segment, read
 * the text back out. They deliberately hold no state — the capture loop, segmentation and
 * transcript accumulation all live in [HttpASRController].
 */

private val JSON = "application/json".toMediaType()
private val WAV = "audio/wav".toMediaTypeOrNull()

/** Run [block] off the main thread, turning a non-2xx into an exception carrying the body. */
internal suspend fun <T> OkHttpClient.execute(request: Request, tag: String, block: (String) -> T): T =
    withContext(Dispatchers.IO) {
        newCall(request).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IOException("$tag HTTP ${resp.code}: $body")
            block(body)
        }
    }

/** Pull `choices[0].message.content` — the shape OpenAI-compatible vendors return. */
internal fun openAiStyleText(body: String): String =
    runCatching {
        JSONObject(body)
            .optJSONArray("choices")
            ?.optJSONObject(0)
            ?.optJSONObject("message")
            ?.optString("content")
            ?.trim()
            .orEmpty()
    }.getOrElse { throw IOException("Response is not valid JSON: $body") }

/** Groq, Telnyx and ElevenLabs all speak OpenAI's /audio/transcriptions. */
internal class OpenAiCompatibleTransport(
    private val http: OkHttpClient,
    private val tag: String,
    private val apiKey: String,
    private val url: String,
    private val model: String,
    private val language: String,
    private val extraHeaders: Map<String, String> = emptyMap(),
    private val multipart: Boolean = false,
    private val fileField: String = "file",
) : HttpASRTransport {
    override suspend fun transcribe(pcmWav: ByteArray): String {
        val builder = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("model", model)
            .addFormDataPart(fileField, "audio.wav", pcmWav.toRequestBody(WAV))
        if (language.isNotBlank()) builder.addFormDataPart("language", language)

        val req = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $apiKey")
            .apply { extraHeaders.forEach { (k, v) -> addHeader(k, v) } }
            .post(builder.build())
            .build()

        return openAiStyleText(http.execute(req, tag) { it })
    }
}

/**
 * Cloudflare Workers AI.
 *
 * The account id is part of the path and the model is a "@cf/..." id, so both are
 * configurable rather than baked in. Form-encoded, not multipart.
 */
internal class CloudflareTransport(
    private val http: OkHttpClient,
    private val apiKey: String,
    private val accountId: String,
    private val model: String,
) : HttpASRTransport {
    override suspend fun transcribe(pcmWav: ByteArray): String {
        val form = okhttp3.FormBody.Builder()
            .add("audio", Base64.encodeToString(pcmWav, Base64.NO_WRAP))
            .build()
        val req = Request.Builder()
            .url("https://api.cloudflare.com/client/v4/accounts/$accountId/ai/run/$model")
            .addHeader("Authorization", "Bearer $apiKey")
            .post(form)
            .build()

        return http.execute(req, "Cloudflare ASR") { body ->
            val json = runCatching { JSONObject(body) }.getOrElse {
                throw IOException("Cloudflare ASR response is not valid JSON: $body")
            }
            if (!json.optBoolean("success", true)) {
                val errors = json.optJSONArray("errors")?.toString().orEmpty()
                throw IOException("Cloudflare ASR error: $errors")
            }
            json.optJSONObject("result")?.optString("text")?.trim().orEmpty()
        }
    }
}

/**
 * 60db (Garuda STT).
 *
 * Multipart POST to /v1/transcribe; the reply carries `transcription` (plus optional
 * speaker segments, which this adapter does not consume).
 */
internal class SixtyDbTransport(
    private val http: OkHttpClient,
    private val apiKey: String,
    private val baseUrl: String,
    private val language: String,
) : HttpASRTransport {
    override suspend fun transcribe(pcmWav: ByteArray): String {
        val builder = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("file", "audio.wav", pcmWav.toRequestBody(WAV))
        if (language.isNotBlank()) builder.addFormDataPart("language", language)

        val req = Request.Builder()
            .url("${baseUrl.trimEnd('/')}/v1/transcribe")
            .addHeader("Authorization", "Bearer $apiKey")
            .post(builder.build())
            .build()

        return http.execute(req, "60db ASR") { body ->
            JSONObject(body).let { json ->
                json.optString("transcription")
                    .ifBlank { json.optString("text") }
                    .trim()
            }
        }
    }
}

/**
 * Deepgram.
 *
 * One-shot /v1/listen with the audio inline as base64; `punctuate` and `utterances` are
 * off by default because this adapter only needs the plain transcript.
 */
internal class DeepgramTransport(
    private val http: OkHttpClient,
    private val apiKey: String,
    private val model: String,
    private val language: String,
) : HttpASRTransport {
    override suspend fun transcribe(pcmWav: ByteArray): String {
        val params = buildString {
            append("model=").append(model)
            append("&punctuate=true")
            if (language.isNotBlank()) append("&language=").append(language)
        }
        val body = JSONObject().put("audio", Base64.encodeToString(pcmWav, Base64.NO_WRAP))
        val req = Request.Builder()
            .url("https://api.deepgram.com/v1/listen?$params")
            .addHeader("Authorization", "Token $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(body.toString().toRequestBody(JSON))
            .build()

        return http.execute(req, "Deepgram ASR") { resp ->
            // Shape: results.channels[0].alternatives[0].transcript
            JSONObject(resp)
                .optJSONObject("results")
                ?.optJSONArray("channels")
                ?.optJSONObject(0)
                ?.optJSONArray("alternatives")
                ?.optJSONObject(0)
                ?.optString("transcript")
                ?.trim()
                .orEmpty()
        }
    }
}

/**
 * AssemblyAI.
 *
 * Three calls per segment: upload the bytes, create a transcript from the returned URL,
 * then poll until it is completed. Slow, but it is the only shape AssemblyAI offers.
 */
internal class AssemblyAiTransport(
    private val http: OkHttpClient,
    private val apiKey: String,
    private val baseUrl: String,
    private val language: String,
) : HttpASRTransport {
    override suspend fun transcribe(pcmWav: ByteArray): String {
        val root = baseUrl.trimEnd('/')

        val uploadReq = Request.Builder()
            .url("$root/v2/upload")
            .addHeader("Authorization", apiKey)
            .post(pcmWav.toRequestBody("application/octet-stream".toMediaType()))
            .build()
        val uploadUrl = http.execute(uploadReq, "AssemblyAI upload") { body ->
            JSONObject(body).optString("upload_url")
        }
        if (uploadUrl.isBlank()) throw IOException("AssemblyAI upload returned no upload_url")

        val createBody = JSONObject().put("audio_url", uploadUrl).apply {
            if (language.isNotBlank()) put("language_code", language)
        }
        val createReq = Request.Builder()
            .url("$root/v2/transcript")
            .addHeader("Authorization", apiKey)
            .post(createBody.toString().toRequestBody(JSON))
            .build()
        val id = http.execute(createReq, "AssemblyAI create") { body ->
            JSONObject(body).optString("id")
        }
        if (id.isBlank()) throw IOException("AssemblyAI create returned no transcript id")

        repeat(ASSEMBLYAI_MAX_POLLS) { attempt ->
            val pollReq = Request.Builder()
                .url("$root/v2/transcript/$id")
                .addHeader("Authorization", apiKey)
                .get()
                .build()
            val text = http.execute(pollReq, "AssemblyAI poll") { body ->
                val json = JSONObject(body)
                when (json.optString("status")) {
                    "completed" -> json.optString("text").trim()
                    "error" -> throw IOException("AssemblyAI error: ${json.optString("error")}")
                    else -> null
                }
            }
            if (text != null) return text
            delay(ASSEMBLYAI_POLL_MS * (attempt + 1))
        }
        throw IOException("AssemblyAI transcription timed out")
    }

    private companion object {
        const val ASSEMBLYAI_MAX_POLLS = 20
        const val ASSEMBLYAI_POLL_MS = 500L
    }
}

/**
 * Google Cloud Speech-to-Text.
 *
 * The API key travels in the query string (the documented path for public clients), and
 * the segment is inlined as base64 `audio.content`.
 */
internal class GoogleCloudSttTransport(
    private val http: OkHttpClient,
    private val apiKey: String,
    private val language: String,
    private val model: String,
) : HttpASRTransport {
    override suspend fun transcribe(pcmWav: ByteArray): String {
        val encoding = JSONObject().put("encoding", "LINEAR16")
            .put("sampleRateHertz", 16000)
            .put("languageCode", language.ifBlank { "en-US" })
        if (model.isNotBlank()) encoding.put("model", model)

        val audio = JSONObject().put("content", Base64.encodeToString(pcmWav, Base64.NO_WRAP))
        val body = JSONObject().put("audio", audio).put("config", encoding)

        val req = Request.Builder()
            .url(
                "https://speech.googleapis.com/v1/speech:recognize?key=$apiKey"
            )
            .post(body.toString().toRequestBody(JSON))
            .build()

        return http.execute(req, "Google STT") { resp ->
            val results = JSONObject(resp).optJSONArray("results") ?: JSONArray()
            val sb = StringBuilder()
            for (i in 0 until results.length()) {
                val alternatives = results.optJSONObject(i)?.optJSONArray("alternatives")
                val text = alternatives?.optJSONObject(0)?.optString("transcript").orEmpty()
                if (sb.isNotEmpty() && text.isNotEmpty()) sb.append(' ')
                sb.append(text)
            }
            sb.toString().trim()
        }
    }
}

/**
 * Microsoft Azure Speech.
 *
 * `Ocp-Apim-Subscription-Key` header auth, `definition` JSON body, text at
 * `NBest[0].display`. The region is part of the host, so it is configurable.
 */
internal class AzureSpeechTransport(
    private val http: OkHttpClient,
    private val apiKey: String,
    private val region: String,
    private val language: String,
    private val profanity: String,
) : HttpASRTransport {
    override suspend fun transcribe(pcmWav: ByteArray): String {
        val definition = JSONObject()
            .put("format", "detailed")
            .put("profanity", profanity)
            .put(
                "localLanguages",
                JSONArray().put(JSONObject().put("language", language.ifBlank { "en-US" }))
            )

        val body = JSONObject().put("audio", Base64.encodeToString(pcmWav, Base64.NO_WRAP))
            .put("definition", definition)

        val req = Request.Builder()
            .url("https://$region.stt.speech.microsoft.com/speech/recognition/conversation/cognitiveservices/v1")
            .addHeader("Ocp-Apim-Subscription-Key", apiKey)
            .addHeader("Content-Type", "application/json")
            .addHeader("Accept", "application/json")
            .post(body.toString().toRequestBody(JSON))
            .build()

        return http.execute(req, "Azure Speech") { resp ->
            val nBest = JSONObject(resp).optJSONArray("NBest") ?: JSONArray()
            nBest.optJSONObject(0)?.optString("display")?.trim().orEmpty()
        }
    }
}

/**
 * ElevenLabs speech-to-text.
 *
 * Multipart, `Authorization: xi-api-key`, model id like "scribe_v1". Timestamps and
 * diarization are left off; only the plain text is read back.
 */
internal class ElevenLabsTransport(
    private val http: OkHttpClient,
    private val apiKey: String,
    private val model: String,
    private val language: String,
) : HttpASRTransport {
    override suspend fun transcribe(pcmWav: ByteArray): String {
        val builder = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("file", "audio.wav", pcmWav.toRequestBody(WAV))
            .addFormDataPart("model_id", model)
        if (language.isNotBlank()) builder.addFormDataPart("language_code", language)

        val req = Request.Builder()
            .url("https://api.elevenlabs.io/v1/speech-to-text")
            .addHeader("xi-api-key", apiKey)
            .post(builder.build())
            .build()

        return http.execute(req, "ElevenLabs ASR") { body ->
            JSONObject(body).optString("text").trim()
        }
    }
}

/**
 * Soniox async transcription.
 *
 * Two steps: upload the file, then create a transcription against the returned id and
 * poll until `completed`. `text` arrives as a single string on the finished job.
 */
internal class SonioxTransport(
    private val http: OkHttpClient,
    private val apiKey: String,
    private val baseUrl: String,
    private val language: String,
) : HttpASRTransport {
    override suspend fun transcribe(pcmWav: ByteArray): String {
        val root = baseUrl.trimEnd('/')

        val uploadReq = Request.Builder()
            .url("$root/v1/files")
            .addHeader("Authorization", "Bearer $apiKey")
            .post(pcmWav.toRequestBody("application/octet-stream".toMediaType()))
            .build()
        val fileId = http.execute(uploadReq, "Soniox upload") { body ->
            JSONObject(body).optString("id")
        }
        if (fileId.isBlank()) throw IOException("Soniox upload returned no file id")

        val create = JSONObject().put("file_id", fileId).apply {
            if (language.isNotBlank()) put("language_hints", JSONArray().put(language))
        }
        val createReq = Request.Builder()
            .url("$root/v1/transcriptions")
            .addHeader("Authorization", "Bearer $apiKey")
            .post(create.toString().toRequestBody(JSON))
            .build()
        val id = http.execute(createReq, "Soniox create") { body ->
            JSONObject(body).optString("id")
        }
        if (id.isBlank()) throw IOException("Soniox create returned no transcription id")

        repeat(SONIOX_MAX_POLLS) { attempt ->
            val pollReq = Request.Builder()
                .url("$root/v1/transcriptions/$id")
                .addHeader("Authorization", "Bearer $apiKey")
                .get()
                .build()
            val text = http.execute(pollReq, "Soniox poll") { body ->
                val json = JSONObject(body)
                when (json.optString("status")) {
                    "completed" -> json.optString("text").trim()
                    "error" -> throw IOException("Soniox error: ${json.optString("error_message")}")
                    else -> null
                }
            }
            if (text != null) return text
            delay(SONIOX_POLL_MS * (attempt + 1))
        }
        throw IOException("Soniox transcription timed out")
    }

    private companion object {
        const val SONIOX_MAX_POLLS = 20
        const val SONIOX_POLL_MS = 500L
    }
}

/**
 * Rev AI.
 *
 * Async job: submit the media, poll the job, then read the transcript as plain text
 * (`?source=transcript` avoids parsing the JSON shape).
 */
internal class RevAiTransport(
    private val http: OkHttpClient,
    private val apiKey: String,
    private val baseUrl: String,
    private val language: String,
) : HttpASRTransport {
    override suspend fun transcribe(pcmWav: ByteArray): String {
        val root = baseUrl.trimEnd('/')

        val submit = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("media", "audio.wav", pcmWav.toRequestBody(WAV))
            .addFormDataPart("language", language.ifBlank { "en" })
            .build()
        val submitReq = Request.Builder()
            .url("$root/v1/transcriptions")
            .addHeader("Authorization", "Bearer $apiKey")
            .post(submit)
            .build()
        val id = http.execute(submitReq, "Rev AI submit") { body ->
            JSONObject(body).optString("id")
        }
        if (id.isBlank()) throw IOException("Rev AI submit returned no job id")

        repeat(REV_MAX_POLLS) { attempt ->
            val statusReq = Request.Builder()
                .url("$root/v1/transcriptions/$id")
                .addHeader("Authorization", "Bearer $apiKey")
                .get()
                .build()
            val status = http.execute(statusReq, "Rev AI status") { body ->
                JSONObject(body).optString("status")
            }
            when (status) {
                "transcribed" -> {
                    val textReq = Request.Builder()
                        .url("$root/v1/transcriptions/$id?source=transcript")
                        .addHeader("Authorization", "Bearer $apiKey")
                        .get()
                        .build()
                    return http.execute(textReq, "Rev AI text") { it.trim() }
                }
                "failed" -> throw IOException("Rev AI job $id failed")
                else -> delay(REV_POLL_MS * (attempt + 1))
            }
        }
        throw IOException("Rev AI transcription timed out")
    }

    private companion object {
        const val REV_MAX_POLLS = 20
        const val REV_POLL_MS = 500L
    }
}

/**
 * Speechmatics batch.
 *
 * multipart with a `config` JSON part plus the data file; the job is then polled and the
 * text read from `results[].alternatives[0].content` joined in order.
 */
internal class SpeechmaticsTransport(
    private val http: OkHttpClient,
    private val apiKey: String,
    private val baseUrl: String,
    private val language: String,
    private val operatingPoint: String,
) : HttpASRTransport {
    override suspend fun transcribe(pcmWav: ByteArray): String {
        val root = baseUrl.trimEnd('/')
        val config = JSONObject()
            .put(
                "type",
                "transcription"
            )
            .put(
                "transcription_config",
                JSONObject()
                    .put("language", language.ifBlank { "en" })
                    .put("operating_point", operatingPoint)
            )

        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("config", config.toString())
            .addFormDataPart("data_file", "audio.wav", pcmWav.toRequestBody(WAV))
            .build()

        val submitReq = Request.Builder()
            .url("$root/v2/jobs")
            .addHeader("Authorization", "Bearer $apiKey")
            .post(body)
            .build()
        val id = http.execute(submitReq, "Speechmatics submit") { json ->
            JSONObject(json).optString("id")
        }
        if (id.isBlank()) throw IOException("Speechmatics submit returned no job id")

        repeat(SPEECHMATICS_MAX_POLLS) { attempt ->
            val pollReq = Request.Builder()
                .url("$root/v2/jobs/$id")
                .addHeader("Authorization", "Bearer $apiKey")
                .get()
                .build()
            val text = http.execute(pollReq, "Speechmatics poll") { json ->
                val obj = JSONObject(json)
                when (obj.optString("status")) {
                    "done" -> {
                        val results = obj.optJSONArray("results") ?: JSONArray()
                        val sb = StringBuilder()
                        for (i in 0 until results.length()) {
                            val alts = results.optJSONObject(i)?.optJSONArray("alternatives")
                            val content = alts?.optJSONObject(0)?.optString("content").orEmpty()
                            if (sb.isNotEmpty() && content.isNotEmpty()) sb.append(' ')
                            sb.append(content)
                        }
                        sb.toString().trim()
                    }
                    "failed" -> throw IOException("Speechmatics job $id failed")
                    else -> null
                }
            }
            if (text != null) return text
            delay(SPEECHMATICS_POLL_MS * (attempt + 1))
        }
        throw IOException("Speechmatics transcription timed out")
    }

    private companion object {
        const val SPEECHMATICS_MAX_POLLS = 20
        const val SPEECHMATICS_POLL_MS = 500L
    }
}

/**
 * Gladia pre-recorded.
 *
 * Gladia v2 only accepts a URL, so the segment is uploaded first to get a short-lived
 * audio_url, then a job is created against it and polled.
 */
internal class GladiaTransport(
    private val http: OkHttpClient,
    private val apiKey: String,
    private val baseUrl: String,
    private val language: String,
) : HttpASRTransport {
    override suspend fun transcribe(pcmWav: ByteArray): String {
        val root = baseUrl.trimEnd('/')

        val uploadBody = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("file", "audio.wav", pcmWav.toRequestBody(WAV))
            .build()
        val uploadReq = Request.Builder()
            .url("$root/v2/upload")
            .addHeader("x-gladia-key", apiKey)
            .post(uploadBody)
            .build()
        val audioUrl = http.execute(uploadReq, "Gladia upload") { body ->
            JSONObject(body).optString("audio_url")
        }
        if (audioUrl.isBlank()) throw IOException("Gladia upload returned no audio_url")

        val create = JSONObject().put("audio_url", audioUrl).apply {
            if (language.isNotBlank()) {
                put("detect_language", false)
                put("language", language)
            }
        }
        val createReq = Request.Builder()
            .url("$root/v2/pre-recorded")
            .addHeader("x-gladia-key", apiKey)
            .post(create.toString().toRequestBody(JSON))
            .build()
        val id = http.execute(createReq, "Gladia create") { body ->
            JSONObject(body).optString("id")
        }
        if (id.isBlank()) throw IOException("Gladia create returned no job id")

        repeat(GLADIA_MAX_POLLS) { attempt ->
            val pollReq = Request.Builder()
                .url("$root/v2/pre-recorded/$id")
                .addHeader("x-gladia-key", apiKey)
                .get()
                .build()
            val text = http.execute(pollReq, "Gladia poll") { body ->
                val json = JSONObject(body)
                when (json.optString("status")) {
                    "done" -> json.optString("transcription")
                        .ifBlank { json.optString("text") }
                        .trim()
                    "error" -> throw IOException("Gladia error: ${json.optString("error_message")}")
                    else -> null
                }
            }
            if (text != null) return text
            delay(GLADIA_POLL_MS * (attempt + 1))
        }
        throw IOException("Gladia transcription timed out")
    }

    private companion object {
        const val GLADIA_MAX_POLLS = 20
        const val GLADIA_POLL_MS = 500L
    }
}
