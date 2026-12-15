package com.edgehybrid.agent.audioscribe

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

/**
 * Microphone capture producing normalized float chunks ([AudioScribeTranscriber.CHUNK_SAMPLES]
 * samples each at 16 kHz mono), ready for the AudioTranscriber task.
 *
 * Uses PCM_16BIT capture converted to [-1, 1] floats: universally supported, unlike PCM_FLOAT.
 */
object PcmMicRecorder {

    fun hasRecordPermission(context: android.content.Context): Boolean =
        androidx.core.content.ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.RECORD_AUDIO,
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED

    /**
     * Emits chunks until the collector cancels (screen leaves / Stop pressed).
     * Callers must hold RECORD_AUDIO first (the Audio Scribe screen requests it and checks
     * [hasRecordPermission] before collecting).
     */
    @androidx.annotation.RequiresPermission(android.Manifest.permission.RECORD_AUDIO)
    fun chunks(): Flow<FloatArray> = flow {
        val sampleRate = AudioScribeTranscriber.SAMPLE_RATE_HZ
        val minBuffer = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        val bufferSize = maxOf(minBuffer, AudioScribeTranscriber.CHUNK_SAMPLES * 2)
        val recorder = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            bufferSize,
        )
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            throw IllegalStateException("AudioRecord failed to initialize.")
        }
        try {
            recorder.startRecording()
            val shorts = ShortArray(AudioScribeTranscriber.CHUNK_SAMPLES)
            while (true) {
                var read = 0
                while (read < shorts.size) {
                    val n = recorder.read(shorts, read, shorts.size - read)
                    if (n <= 0) break
                    read += n
                }
                if (read <= 0) break
                emit(FloatArray(read) { i -> shorts[i].toFloat() / 32768f })
            }
        } finally {
            runCatching { recorder.stop() }
            recorder.release()
        }
    }.flowOn(Dispatchers.IO)
}
