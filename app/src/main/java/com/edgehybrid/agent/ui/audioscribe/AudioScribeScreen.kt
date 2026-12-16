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
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.edgehybrid.agent.agent.LocalModelCatalog
import com.edgehybrid.agent.audioscribe.AudioScribeTranscriber
import com.edgehybrid.agent.audioscribe.PcmMicRecorder
import com.edgehybrid.agent.audioscribe.TranscriptAccumulator
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Audio Scribe thin slice (Gallery parity): on-device Parakeet ASR (MediaPipe AudioTranscriber).
 * Model selection is a dropdown over [LocalModelCatalog] — the same shared catalog the
 * "Local models & features" screen uses, so a model chosen there carries over here.
 * Interim + final segments stream into the transcript. The cloud Groq Whisper path is untouched.
 */
@SuppressLint("MissingPermission")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioScribeScreen(
    transcriber: AudioScribeTranscriber,
    selectedModelPath: String? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val accumulator = remember { TranscriptAccumulator() }
    val options = LocalModelCatalog.discover(context)

    var modelPath by remember { mutableStateOf(selectedModelPath ?: AudioScribeTranscriber.DEFAULT_MODEL_PATH) }
    var expanded by remember { mutableStateOf(false) }
    var status by remember {
        mutableStateOf(
            if (selectedModelPath != null) "Model selected. Load it to begin."
            else "Load the Parakeet .litertlm model to begin."
        )
    }
    var transcript by remember { mutableStateOf("") }
    var recording by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var recordJob by remember { mutableStateOf<Job?>(null) }

    // If the shared screen changes the selected model, adopt it here.
    LaunchedEffect(selectedModelPath) {
        if (selectedModelPath != null && selectedModelPath != modelPath) {
            modelPath = selectedModelPath
            status = "Model changed to ${selectedModelPath.substringAfterLast('/')}. Load it to begin."
        }
    }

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

        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = !expanded },
        ) {
            OutlinedTextField(
                value = modelPath.substringAfterLast('/'),
                onValueChange = {},
                readOnly = true,
                label = { Text("Model on device") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                modifier = Modifier
                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    .fillMaxWidth(),
            )
            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
            ) {
                options.forEach { option ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                if (option.present) {
                                    "${option.label} · ${option.sizeMb} MB"
                                } else {
                                    "${option.label} (not downloaded)"
                                }
                            )
                        },
                        enabled = option.present,
                        onClick = {
                            modelPath = option.path
                            expanded = false
                            status = "Selected ${option.label}. Load it to begin."
                        },
                    )
                }
            }
        }

        Button(
            onClick = {
                scope.launch {
                    busy = true
                    status = "Loading ASR model…"
                    val ok = runCatching { transcriber.load(modelPath.trim()) }
                        .getOrDefault(false)
                    status = if (ok) {
                        "Model ready. Tap Record and speak."
                    } else {
                        "Load failed. Check Logcat tag AudioScribeTranscriber."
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
