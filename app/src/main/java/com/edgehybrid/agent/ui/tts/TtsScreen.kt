package com.edgehybrid.agent.ui.tts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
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
import com.edgehybrid.agent.agent.LocalModelCatalog
import com.edgehybrid.agent.tts.LocalTtsEngine
import kotlinx.coroutines.launch

/**
 * Local TTS thin slice (Gallery parity): on-device neural speech via MediaPipe TextToSpeech.
 * Pick a `.litertlm` TTS model, load it, choose a voice, type text, and speak — all on-device.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TtsScreen(
    engine: LocalTtsEngine,
    selectedModelPath: String? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val options = LocalModelCatalog.discover(context).filter {
        it.path.contains("kokoro", true) || it.path.contains("pocket_tts", true) ||
            it.path.contains("phonon", true) || it.path.contains("tts", true)
    }

    var modelPath by remember { mutableStateOf(selectedModelPath ?: options.firstOrNull { it.present }?.path ?: "") }
    var modelLabel by remember { mutableStateOf(options.firstOrNull { it.present }?.label ?: "None") }
    var modelExpanded by remember { mutableStateOf(false) }

    var text by remember { mutableStateOf("Hello! This speech is generated entirely on your device.") }
    var voice by remember { mutableStateOf<String?>(null) }
    var voiceExpanded by remember { mutableStateOf(false) }
    var locale by remember { mutableStateOf("en-US") }
    var status by remember { mutableStateOf("Load a Kokoro / PocketTTS / Phonon .litertlm model to begin.") }
    var busy by remember { mutableStateOf(false) }
    var speaking by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Local TTS", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Text(
            "Gallery on-device neural speech (MediaPipe TextToSpeech). Kokoro 82M, " +
                "PocketTTS 100M and Phonon 31M run locally — no cloud, no system voice pack.",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        // ── Model dropdown ──────────────────────────────────────────────────
        ExposedDropdownMenuBox(
            expanded = modelExpanded,
            onExpandedChange = { modelExpanded = !modelExpanded },
        ) {
            OutlinedTextField(
                value = modelLabel,
                onValueChange = {},
                readOnly = true,
                label = { Text("TTS model") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = modelExpanded) },
                modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
            )
            ExposedDropdownMenu(
                expanded = modelExpanded,
                onDismissRequest = { modelExpanded = false },
            ) {
                options.forEach { option ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                if (option.present) "${option.label} · ${option.sizeMb} MB"
                                else "${option.label} (not downloaded)"
                            )
                        },
                        enabled = option.present,
                        onClick = {
                            modelPath = option.path
                            modelLabel = option.label
                            modelExpanded = false
                            status = "Selected ${option.label}. Load it to begin."
                        },
                    )
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    scope.launch {
                        busy = true
                        status = "Loading TTS model…"
                        val ok = runCatching { engine.load(modelPath.trim()) }.getOrDefault(false)
                        voice = null
                        status = if (ok) {
                            "Model ready (${engine.voiceIds.size} voices). Type text and tap Speak."
                        } else {
                            "Load failed. Check Logcat tag LocalTtsEngine."
                        }
                        busy = false
                    }
                },
                enabled = !busy && !speaking && modelPath.isNotBlank(),
                modifier = Modifier.weight(1f),
            ) { Text("Load model") }

            OutlinedButton(
                onClick = {
                    engine.close()
                    voice = null
                    status = "Model unloaded."
                },
                enabled = !busy && !speaking,
                modifier = Modifier.weight(1f),
            ) { Text("Unload") }
        }

        // ── Voice dropdown ──────────────────────────────────────────────────
        if (engine.voiceIds.isNotEmpty()) {
            Text("Voice", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            ExposedDropdownMenuBox(
                expanded = voiceExpanded,
                onExpandedChange = { voiceExpanded = !voiceExpanded },
            ) {
                OutlinedTextField(
                    value = voice ?: "Default voice",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Voice") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = voiceExpanded) },
                    modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
                )
                ExposedDropdownMenu(
                    expanded = voiceExpanded,
                    onDismissRequest = { voiceExpanded = false },
                ) {
                    listOf(null to "Default voice").plus(engine.voiceIds.map { it to it })
                        .forEach { (id, label) ->
                            DropdownMenuItem(
                                text = { Text(label) },
                                onClick = {
                                    voice = id
                                    voiceExpanded = false
                                },
                            )
                        }
                }
            }
        }

        OutlinedTextField(
            value = locale,
            onValueChange = { locale = it },
            label = { Text("Locale (BCP-47)") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )

        HorizontalDivider()

        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            label = { Text("Text to speak") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 3,
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    scope.launch {
                        speaking = true
                        status = "Speaking…"
                        val ok = runCatching { engine.speak(text, voice, locale.trim()) }
                            .getOrDefault(false)
                        status = if (ok) "Done (on-device)." else "Speech failed — see Logcat."
                        speaking = false
                    }
                },
                enabled = engine.isReady && text.isNotBlank() && !speaking && !busy,
                modifier = Modifier.weight(1f),
            ) { Text(if (speaking) "Speaking…" else "Speak") }

            OutlinedButton(
                onClick = { engine.stop(); speaking = false; status = "Stopped." },
                enabled = speaking,
                modifier = Modifier.weight(1f),
            ) { Text("Stop") }
        }

        Text(status, fontSize = 12.sp)
    }
}
