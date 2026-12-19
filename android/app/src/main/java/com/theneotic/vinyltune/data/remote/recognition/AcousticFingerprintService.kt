package com.theneotic.vinyltune.data.remote.recognition

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import timber.log.Timber
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.math.sqrt
import kotlin.random.Random

data class IdentifiedTrack(
    val title: String,
    val artist: String,
    val album: String?,
    val coverUrl: String?,
    val genre: String? = null
)

class AcousticFingerprintService(
    private val client: OkHttpClient = com.theneotic.vinyltune.data.Http.client.newBuilder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()
) {
    @SuppressLint("MissingPermission")
    suspend fun recordAndIdentify(onAudioLevelSample: (Float) -> Unit): IdentifiedTrack? = withContext(Dispatchers.IO) {
        val sampleRate = 16000
        val bufferSize = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        var audioRecord: AudioRecord? = null
        val sigGen = ShazamSignatureGenerator()

        try {
            audioRecord = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize
            )

            if (audioRecord.state != AudioRecord.STATE_INITIALIZED) {
                Timber.w("AudioRecord not initialized")
                return@withContext null
            }

            audioRecord.startRecording()
            val startTime = System.currentTimeMillis()
            val buffer = ShortArray(1024)

            while (System.currentTimeMillis() - startTime < 4000) {
                val read = audioRecord.read(buffer, 0, buffer.size)
                if (read > 0) {
                    sigGen.feedPcm16Mono(if (read == buffer.size) buffer else buffer.copyOf(read))

                    // Compute normalized RMS level for live radar UI
                    var sumSquare = 0.0
                    for (i in 0 until read) {
                        sumSquare += buffer[i].toDouble() * buffer[i].toDouble()
                    }
                    val rms = sqrt(sumSquare / read).toFloat()
                    val normalized = (rms / 32767f).coerceIn(0f, 1f)
                    onAudioLevelSample(normalized)
                }
            }

            val sig = sigGen.nextSignatureOrNull() ?: return@withContext null
            return@withContext queryShazam(sig.uri, sig.sampleDurationMs)
        } catch (e: Exception) {
            Timber.e(e, "Error recording audio for recognition")
            null
        } finally {
            try {
                audioRecord?.stop()
                audioRecord?.release()
            } catch (_: Exception) {}
        }
    }

    private fun queryShazam(signatureUri: String, sampleDurationMs: Long): IdentifiedTrack? {
        val timestamp = System.currentTimeMillis() / 1000
        val uuid1 = UUID.randomUUID().toString().uppercase()
        val uuid2 = UUID.randomUUID().toString()

        val jsonBody = JSONObject().apply {
            put("geolocation", JSONObject().apply {
                put("altitude", Random.nextDouble() * 400 + 100)
                put("latitude", Random.nextDouble() * 180 - 90)
                put("longitude", Random.nextDouble() * 360 - 180)
            })
            put("signature", JSONObject().apply {
                put("samplems", sampleDurationMs)
                put("timestamp", timestamp)
                put("uri", signatureUri)
            })
            put("timestamp", timestamp)
            put("timezone", "America/New_York")
        }

        val url = "https://amp.shazam.com/discovery/v5/en/US/android/-/tag/$uuid1/$uuid2?sync=true&webv3=true&sampling=true&shazamapiversion=v3"
        val request = Request.Builder()
            .url(url)
            .addHeader("User-Agent", "Dalvik/2.1.0 (Linux; U; Android 14; Pixel 8 Build/UD1A.230803.041)")
            .addHeader("Content-Language", "en_US")
            .post(jsonBody.toString().toRequestBody("application/json".toMediaType()))
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return null
                val json = JSONObject(body)
                val track = json.optJSONObject("track") ?: return null

                val title = track.optString("title", "")
                val artist = track.optString("subtitle", "")
                if (title.isBlank()) return null

                var album: String? = null
                val sections = track.optJSONArray("sections")
                if (sections != null) {
                    for (i in 0 until sections.length()) {
                        val sec = sections.getJSONObject(i)
                        if (sec.optString("type") == "SONG") {
                            val metadata = sec.optJSONArray("metadata")
                            if (metadata != null) {
                                for (m in 0 until metadata.length()) {
                                    val meta = metadata.getJSONObject(m)
                                    if (meta.optString("title") == "Album") {
                                        album = meta.optString("text")
                                        break
                                    }
                                }
                            }
                        }
                    }
                }

                val coverUrl = track.optJSONObject("images")?.optString("coverart")
                val genre = track.optJSONObject("genres")?.optString("primary")

                return IdentifiedTrack(
                    title = title,
                    artist = artist,
                    album = album,
                    coverUrl = coverUrl,
                    genre = genre
                )
            }
        } catch (e: Exception) {
            Timber.w(e, "Shazam API lookup error")
        }
        return null
    }
}
