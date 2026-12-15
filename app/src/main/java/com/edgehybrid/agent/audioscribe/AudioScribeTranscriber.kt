package com.edgehybrid.agent.audioscribe

import android.content.Context
import android.util.Log
import com.google.mediapipe.tasks.audio.audiotranscriber.AudioTranscriber
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** One ASR segment (final or interim), decoupled from the native result type for testing. */
data class TranscriptSegment(val text: String, val isFinal: Boolean)

/**
 * Accumulates ASR segments into final + interim transcripts. Ported from Gallery's
 * `SpeechProcessorAsrHelper.handleTranscriptionResult` segment logic (Apache-2.0).
 */
class TranscriptAccumulator {
    var finalTranscript: String = ""
        private set
    var interimTranscript: String = ""
        private set

    val combinedTranscript: String
        get() = listOf(finalTranscript, interimTranscript).filter { it.isNotBlank() }.joinToString(" ")

    fun apply(segments: List<TranscriptSegment>, includeInterim: Boolean = true): String {
        val newFinal = mutableListOf<String>()
        for (segment in segments) {
            val trimmed = segment.text.trim()
            if (trimmed.isEmpty()) continue
            when {
                segment.isFinal -> {
                    newFinal += trimmed
                    interimTranscript = ""
                }
                includeInterim -> interimTranscript = trimmed
            }
        }
        if (newFinal.isNotEmpty()) {
            finalTranscript = buildString {
                if (finalTranscript.isNotEmpty()) {
                    append(finalTranscript)
                    append(' ')
                }
                append(newFinal.joinToString(" "))
            }
        }
        if (!includeInterim) interimTranscript = ""
        return if (includeInterim) combinedTranscript else finalTranscript
    }

    fun reset() {
        finalTranscript = ""
        interimTranscript = ""
    }
}

/** Abstraction over MediaPipe's [AudioTranscriber] for lifecycle decoupling and testing. */
interface AudioTranscribing : AutoCloseable {
    fun transcribe(audioSamples: FloatArray, endOfStream: Boolean = false): List<TranscriptSegment>
    fun finishStream(): List<TranscriptSegment>
    fun prewarm()
}

private class MediaPipeAudioTranscriberAdapter(
    private val transcriber: AudioTranscriber,
) : AudioTranscribing {
    override fun transcribe(audioSamples: FloatArray, endOfStream: Boolean): List<TranscriptSegment> =
        transcriber.transcribe(audioSamples, endOfStream).toTranscriptSegments()

    override fun finishStream(): List<TranscriptSegment> =
        transcriber.finishStream().toTranscriptSegments()

    override fun prewarm() = transcriber.prewarm()

    override fun close() = transcriber.close()
}

// MediaPipe's AudioTranscriberResult exposes segments() with transcript()/isFinal accessors.
private fun com.google.mediapipe.tasks.audio.audiotranscriber.AudioTranscriberResult.toTranscriptSegments():
    List<TranscriptSegment> =
        segments().map { segment ->
            TranscriptSegment(text = segment.transcript().trim(), isFinal = segment.isFinal)
        }.filter { it.text.isNotEmpty() }

/**
 * On-device ASR backed by MediaPipe's AudioTranscriber task (Gallery's "Audio Scribe" engine:
 * Parakeet TDT 0.6B). Options mirror Gallery's `SpeechProcessorAsrService.instantiateTranscriber`:
 * 16 kHz, interim results on, architecture AUTO, cache dir under the app cache.
 */
@Singleton
class AudioScribeTranscriber @Inject constructor(
    @ApplicationContext private val context: Context,
) : AutoCloseable {

    private val mutex = Mutex()

    @Volatile
    private var transcriber: AudioTranscribing? = null

    @Volatile
    var loadedModelPath: String? = null
        private set

    val isReady: Boolean get() = transcriber != null

    /**
     * Loads the Parakeet `.litertlm` at [modelPath], trying GPU then CPU.
     * Returns true on success; the delegate used is logged.
     */
    suspend fun load(modelPath: String): Boolean = withContext(Dispatchers.Default) {
        mutex.withLock {
            transcriber?.close()
            transcriber = null
            loadedModelPath = null
            val cacheDir = File(context.cacheDir, CACHE_DIRECTORY_NAME).apply { mkdirs() }
            for (delegate in listOf(Delegate.GPU, Delegate.CPU)) {
                try {
                    val baseOptions = BaseOptions.builder()
                        .setModelAssetPath(modelPath)
                        .setDelegate(delegate)
                        .build()
                    val options = AudioTranscriber.AudioTranscriberOptions.builder()
                        .setBaseOptions(baseOptions)
                        .setSampleRateHz(SAMPLE_RATE_HZ)
                        .setEnableInterimResults(true)
                        .setModelArchitecture(AudioTranscriber.ModelArchitecture.AUTO)
                        .setCacheDir(cacheDir.absolutePath)
                        .build()
                    val instance = MediaPipeAudioTranscriberAdapter(
                        AudioTranscriber.createFromOptions(context.applicationContext, options)
                    )
                    // Warm up so the first recording starts quickly (Gallery does the same).
                    runCatching {
                        instance.prewarm()
                        instance.transcribe(FloatArray(CHUNK_SAMPLES), endOfStream = false)
                        instance.finishStream()
                        instance.prewarm()
                    }
                    transcriber = instance
                    loadedModelPath = modelPath
                    Log.i(TAG, "AudioTranscriber initialized on $delegate at $modelPath")
                    return@withLock true
                } catch (e: Exception) {
                    Log.w(TAG, "AudioTranscriber init failed on $delegate", e)
                }
            }
            false
        }
    }

    suspend fun transcribe(samples: FloatArray, endOfStream: Boolean = false): List<TranscriptSegment> =
        withContext(Dispatchers.Default) {
            mutex.withLock {
                val engine = transcriber ?: throw IllegalStateException("AudioScribe model not loaded.")
                engine.transcribe(samples, endOfStream)
            }
        }

    suspend fun finishStream(): List<TranscriptSegment> = withContext(Dispatchers.Default) {
        mutex.withLock {
            val engine = transcriber ?: throw IllegalStateException("AudioScribe model not loaded.")
            engine.finishStream()
        }
    }

    override fun close() {
        transcriber?.close()
        transcriber = null
        loadedModelPath = null
    }

    companion object {
        private const val TAG = "AudioScribeTranscriber"
        const val SAMPLE_RATE_HZ = 16_000

        /** 100 ms of 16 kHz audio per chunk, matching Gallery's `CHUNK_SAMPLES`. */
        const val CHUNK_SAMPLES = 1600
        const val CACHE_DIRECTORY_NAME = "audio_transcriber_cache"

        /** Default Parakeet model path (sideloaded like the other /data/local/tmp models). */
        const val DEFAULT_MODEL_PATH = "/data/local/tmp/parakeet-tdt-0.6b-v3.litertlm"
    }
}
