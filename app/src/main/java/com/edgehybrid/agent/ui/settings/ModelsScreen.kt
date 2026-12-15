package com.edgehybrid.agent.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.edgehybrid.agent.agent.DeviceCapabilityProbe
import com.edgehybrid.agent.agent.LocalLiteRtEngine
import com.edgehybrid.agent.agent.LocalModelCatalog
import com.edgehybrid.agent.agent.LocalModelOption
import com.edgehybrid.agent.rag.MediaPipeTextEmbedder
import kotlinx.coroutines.launch

/**
 * P1 model manager (minimum viable). Models are picked from a dropdown built from
 * real `.litertlm` files; a real catalog, downloader and benchmark button remain open.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelsScreen(
    probe: DeviceCapabilityProbe,
    engine: LocalLiteRtEngine,
    textEmbedder: MediaPipeTextEmbedder? = null,
    onNavigateBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val profile = remember { probe.read() }
    var options by remember { mutableStateOf(LocalModelCatalog.discover(context)) }
    var expanded by remember { mutableStateOf(false) }
    var selected by remember {
        mutableStateOf(
            options.firstOrNull { it.present } ?: options.firstOrNull()
        )
    }
    var status by remember { mutableStateOf("No model loaded.") }
    var embedStatus by remember { mutableStateOf("Embedding model not loaded.") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "Local models",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            TextButton(onClick = onNavigateBack) { Text("Back") }
        }

        Text("Device: ${profile.model} · SoC ${profile.soc} · SDK ${profile.sdk}")
        Text(
            "Reported memory %.1f GB → ${profile.memoryClass}".format(profile.totalMemGb),
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            "Free storage %.1f GB · thermal ${profile.thermalStatus}".format(profile.freeStorageGb),
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        HorizontalDivider()

        ModelLicenseNotice("Gemma 4 E2B")

        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = !expanded },
        ) {
            OutlinedTextField(
                value = selected?.label ?: "No models found",
                onValueChange = {},
                readOnly = true,
                singleLine = true,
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
                            selected = option
                            expanded = false
                            status = "Selected ${option.label}."
                        },
                        contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
                    )
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    options = LocalModelCatalog.discover(context)
                    selected = options.firstOrNull { it.present } ?: options.firstOrNull()
                    status = "Found ${options.count { it.present }} model(s)."
                },
                modifier = Modifier.weight(1f),
            ) { Text("Refresh") }

            Button(
                onClick = {
                    val path = selected?.path
                    if (path == null || selected?.present != true) {
                        status = "Pick a downloaded model first."
                    } else {
                        scope.launch {
                            status = "Loading…"
                            // Gallery's Gemma 4 config uses GPU, not NPU, on this device.
                            status = runCatching { engine.load(path, preferNpu = false) }
                                .fold(
                                    onSuccess = { "Loaded ${selected?.label}" },
                                    onFailure = { "Failed: ${it.message}" },
                                )
                        }
                    }
                },
                modifier = Modifier.weight(1f),
            ) { Text("Load model") }
        }

        Button(
            onClick = { engine.unload(); status = "Unloaded." },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Unload model") }

        Text(status, fontSize = 12.sp)

        HorizontalDivider()

        Text(
            "Semantic memory (EmbeddingGemma 2)",
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Button(
            onClick = {
                scope.launch {
                    embedStatus = "Loading embedding model…"
                    // Generic file first (matches Gallery's allowlist); SM8550 build as fallback.
                    val modelPath = listOf(
                        "/data/local/tmp/embeddinggemma-2-740m.litertlm",
                        "/data/local/tmp/embeddinggemma-2-sm8550.litertlm",
                    ).firstOrNull { java.io.File(it).exists() }
                        ?: "/data/local/tmp/embeddinggemma-2-740m.litertlm"
                    val ok = textEmbedder?.initialize(modelPath) ?: false
                    embedStatus = if (ok) {
                        val sample = textEmbedder?.embed("test")?.size
                        "Embedding model ready · dimension=$sample"
                    } else {
                        "Failed to load embedding model."
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = textEmbedder != null,
        ) { Text("Load EmbeddingGemma 2") }

        Text(embedStatus, fontSize = 12.sp)
        Text(
            "Flip 'Local inference' in the developer options to route chat to this engine. " +
                "The thought channel and a benchmark button are not available in the pinned LiteRT-LM version.",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
