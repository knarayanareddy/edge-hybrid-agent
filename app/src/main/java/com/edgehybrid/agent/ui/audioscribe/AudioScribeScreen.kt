package com.edgehybrid.agent.ui.audioscribe

import android.Manifest
import android.annotation.SuppressLint
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.edgehybrid.agent.audioscribe.AudioScribeTranscriber
import com.edgehybrid.agent.audioscribe.PcmMicRecorder
import com.edgehybrid.agent.audioscribe.TranscriptAccumulator
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Audio Scribe thin slice (Gallery parity): on-device Parakeet transcription via MediaPipe's
 * AudioTranscriber task — the same engine behind Gallery's "Ask Audio" / hold-to-dictate.
 * Interim + final segments stream into the transcript. The existing cloud Groq Whisper path
 * used by meeting transcription is untouched.
 */
// MissingPermission: startRecording() re-checks RECORD_AUDIO at runtime and the collect
// runs inside a try/catch that surfaces SecurityException as a status message; lint cannot
// follow the check across the launcher callback, hence the targeted suppression.
@SuppressLint("MissingPermission")
@Composable
fun AudioScribeScreen(transcriber: AudioScribeTranscriber) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val accumulator = remember { TranscriptAccumulator() }

    var modelPath by remember { mutableStateOf(AudioScribeTranscriber.DEFAULT_MODEL_PATH) }
    var status by remember { mutableStateOf("Load the Parakeet .litertlm model to begin.") }
    var transcript by remember { mutableStateOf("") }
    var recording by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var recordJob by remember { mutableStateOf<Job?>(null) }

    fun stopRecording() {
        recordJob?.cancel()
        recordJob = null
        recording = false
        scope.launch {
            runCatching { transcriber.finishStream() }
                .onSuccess { segments -> transcript = accumulator.apply(segments) }
                .onFailure { status = "Finish failed: ${it.message}" }
        }
    }

    fun startRecording() {
        // Guarded here (not only at call sites) so recording can never start unpermitted.
        if (!PcmMicRecorder.hasRecordPermission(context)) {
            status = "Microphone permission needed. Tap Record to grant it."
            return
        }
        accumulator.reset()
        transcript = ""
        recording = true
        status = "Listening… speak now."
        recordJob = scope.launch {
            try {
                PcmMicRecorder.chunks().collect { samples ->
                    val segments = transcriber.transcribe(samples)
                    transcript = accumulator.apply(segments)
                }
            } catch (e: Exception) {
                status = "Recording failed: ${e.message}"
                recording = false
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startRecording()
        else status = "Microphone permission denied. Grant it in system settings."
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Audio Scribe", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Text(
            "On-device Parakeet ASR (MediaPipe AudioTranscriber). Everything stays on this " +
                "device; no audio leaves the phone.",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        OutlinedTextField(
            value = modelPath,
            onValueChange = { modelPath = it },
            label = { Text("Parakeet model path (.litertlm)") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        Button(
            onClick = {
                scope.launch {
                    busy = true
                    status = "Loading Parakeet…"
                    val ok = runCatching { transcriber.load(modelPath.trim()) }
                        .getOrDefault(false)
                    status = if (ok) {
                        "Model ready. Tap Record and speak."
                    } else {
                        "Load failed. Check the model path (Logcat tag AudioScribeTranscriber)."
                    }
                    busy = false
                }
            },
            enabled = !busy && !recording,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Load model") }

        if (recording) {
            Button(
                onClick = { stopRecording() },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Stop") }
        } else {
            Button(
                onClick = {
                    if (PcmMicRecorder.hasRecordPermission(context)) startRecording()
                    else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                },
                enabled = transcriber.isReady,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Record") }
        }

        OutlinedButton(
            onClick = {
                transcriber.close()
                accumulator.reset()
                transcript = ""
                status = "Model unloaded."
            },
            enabled = !recording,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Unload") }

        Text(status, fontSize = 12.sp)
        Text("Transcript", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Text(
            text = transcript.ifBlank { "Your transcript will appear here." },
            fontSize = 14.sp,
        )
    }
}
