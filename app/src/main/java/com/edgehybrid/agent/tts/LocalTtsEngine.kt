package com.edgehybrid.agent.tts

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import com.google.mediapipe.tasks.audio.texttospeech.SynthesisOptions
import com.google.mediapipe.tasks.audio.texttospeech.TextToSpeech
import com.google.mediapipe.tasks.audio.texttospeech.TextToSpeechOptions
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * On-device neural TTS backed by MediaPipe `TextToSpeech` (Gallery's Kokoro / PocketTTS /
 * Phonon engines). PCM chunks are played through an [AudioTrack] at 24 kHz mono — no cloud
 * call, no system voice pack required. Model lives in `/data/local/tmp` like the other slices.
 */
@Singleton
class LocalTtsEngine @Inject constructor(
    @ApplicationContext private val context: Context,
) : AutoCloseable {

    private val mutex = Mutex()

    @Volatile
    private var tts: TextToSpeech? = null

    @Volatile
    private var track: AudioTrack? = null

    @Volatile
    var loadedModelPath: String? = null
        private set

    /** Voice IDs reported by the loaded model; empty until [load] succeeds. */
    @Volatile
    var voiceIds: List<String> = emptyList()
        private set

    val isReady: Boolean get() = tts != null

    /**
     * Loads a TTS `.litertlm` at [modelPath], trying GPU then CPU (PocketTTS/Phonon are
     * CPU-only and fall back automatically). Returns true on success.
     */
    suspend fun load(modelPath: String): Boolean = withContext(Dispatchers.Default) {
        mutex.withLock {
            releaseLocked()
            val cacheDir = File(context.cacheDir, CACHE_DIRECTORY_NAME).apply { mkdirs() }
            for (delegate in listOf(Delegate.GPU, Delegate.CPU)) {
                try {
                    val options = TextToSpeechOptions(
                        baseOptions = BaseOptions.builder()
                            .setModelAssetPath(modelPath)
                            .setDelegate(delegate)
                            .build(),
                        defaultVoiceId = null,
                        defaultLocale = DEFAULT_LOCALE,
                        cacheDirectory = cacheDir.absolutePath,
                    )
                    val instance = TextToSpeech.create(options)
                    voiceIds = runCatching {
                        instance.listVoices().map { it.voiceId }.filter { it.isNotEmpty() }
                    }.getOrDefault(emptyList())
                    tts = instance
                    loadedModelPath = modelPath
                    Log.i(TAG, "TextToSpeech initialized on $delegate at $modelPath (${voiceIds.size} voices)")
                    return@withLock true
                } catch (e: Exception) {
                    Log.w(TAG, "TextToSpeech init failed on $delegate", e)
                }
            }
            false
        }
    }

    /**
     * Synthesizes [text] and streams PCM to the speaker. [voiceId] must be one of [voiceIds]
     * (null uses the model default). Returns true if playback completed, false on error.
     */
    suspend fun speak(text: String, voiceId: String? = null, locale: String = DEFAULT_LOCALE): Boolean =
        withContext(Dispatchers.IO) {
            val engine = tts ?: return@withContext false
            val player = buildTrack()
            track = player
            player.play()
            var wroteAny = false
            var succeeded = true
            try {
                engine.synthesizeStream(
                    text,
                    SynthesisOptions(voiceId = voiceId, locale = locale),
                ).catch { e ->
                    Log.e(TAG, "Synthesis failed", e)
                    succeeded = false
                }.collect { chunk ->
                    val pcm = floatToPcm16(chunk.samples)
                    if (pcm.isNotEmpty()) {
                        wroteAny = true
                        writeAll(player, pcm)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Speech playback failed", e)
                succeeded = false
            } finally {
                // Let the hardware drain the buffered frames before releasing.
                if (wroteAny) {
                    val frames = wroteFrames / BYTES_PER_FRAME
                    val drainMs = (frames * 1000L / SAMPLE_RATE_HZ) + DRAIN_PADDING_MS
                    try {
                        Thread.sleep(drainMs.coerceAtMost(MAX_DRAIN_MS))
                    } catch (_: InterruptedException) {
                        Thread.currentThread().interrupt()
                    }
                }
                releaseTrackLocked()
            }
            succeeded && wroteAny
        }

    /** Stops any in-flight synthesis and playback. */
    fun stop() {
        try {
            tts?.cancel()
        } catch (e: Exception) {
            Log.w(TAG, "cancel failed", e)
        }
        releaseTrackLocked()
    }

    override fun close() {
        stop()
        // close() is non-suspend; lifecycle teardown is single-threaded from the caller.
        releaseLocked()
    }

    private var wroteFrames: Int = 0

    private fun writeAll(player: AudioTrack, pcm: ByteArray) {
        var offset = 0
        while (offset < pcm.size) {
            val written = player.write(pcm, offset, pcm.size - offset)
            if (written <= 0) break
            offset += written
            wroteFrames += written / BYTES_PER_FRAME
        }
    }

    private fun buildTrack(): AudioTrack {
        val minBuffer = AudioTrack.getMinBufferSize(
            SAMPLE_RATE_HZ,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(MIN_BUFFER_BYTES)
        wroteFrames = 0
        return AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE_HZ)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(minBuffer)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
    }

    private fun releaseTrackLocked() {
        try {
            track?.stop()
        } catch (_: Exception) {
        }
        try {
            track?.release()
        } catch (_: Exception) {
        }
        track = null
    }

    private fun releaseLocked() {
        releaseTrackLocked()
        try {
            tts?.close()
        } catch (e: Exception) {
            Log.w(TAG, "close failed", e)
        }
        tts = null
        loadedModelPath = null
        voiceIds = emptyList()
    }

    companion object {
        private const val TAG = "LocalTtsEngine"
        private const val CACHE_DIRECTORY_NAME = "tts_cache"
        private const val DEFAULT_LOCALE = "en-US"
        private const val SAMPLE_RATE_HZ = 24_000
        private const val BYTES_PER_FRAME = 2 // mono PCM16
        private const val MIN_BUFFER_BYTES = 16 * 1024
        private const val DRAIN_PADDING_MS = 250L
        private const val MAX_DRAIN_MS = 20_000L

        /** MediaPipe emits float PCM in [-1, 1]; convert to little-endian PCM16. */
        fun floatToPcm16(samples: FloatArray): ByteArray {
            val buffer = ByteBuffer.allocate(samples.size * Short.SIZE_BYTES)
                .order(ByteOrder.LITTLE_ENDIAN)
            for (sample in samples) {
                buffer.putShort((sample.coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort())
            }
            return buffer.array()
        }
    }
}
