package com.edgehybrid.agent.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.edgehybrid.agent.agent.LocalModelCatalog
import com.edgehybrid.agent.agent.LocalModelOption
import com.edgehybrid.agent.flags.FeatureFlag
import com.edgehybrid.agent.flags.FeatureFlags
import com.edgehybrid.agent.flags.ModelSelectionStore
import com.edgehybrid.agent.flags.SharedPreferencesFlagStore

/**
 * Unified "Gallery parity" surface: all feature flags behind one toggle screen plus
 * shared model dropdowns (LLM, ASR, embedding). Every `.litertlm` discovered by
 * [LocalModelCatalog.discover] is offered; picking one persists it so all features
 * consume the same selection. Flags write through to SharedPreferences on toggle.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeaturesAndModelsScreen() {
    val appContext = LocalContext.current
    val flagStore = remember(appContext) { SharedPreferencesFlagStore(appContext) }
    val featureFlags = remember(appContext) { FeatureFlags(flagStore) }
    val modelStore = remember(appContext) { ModelSelectionStore(flagStore) }
    val options = LocalModelCatalog.discover(appContext)

    var status by remember { mutableStateOf("Pick models below; toggle features to enable.") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Local models & features", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text(
            "Shared model dropdowns feed all local features. Toggle each flag to enable " +
                "its slice (Gallery Lab tab).",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        HorizontalDivider()

        // ── Shared local-model dropdowns ──────────────────────────────────────
        Text("Model selection (shared across features)", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)

        ModelDropdown(
            label = "LLM / vision model",
            options = options.filter { it.isLlm },
            currentPath = modelStore.llmModelPath,
            onSelect = { path ->
                modelStore.llmModelPath = path
                status = "LLM model: ${path.substringAfterLast('/')}"
            },
        )

        ModelDropdown(
            label = "ASR / STT model (Audio Scribe)",
            options = options.filter { it.isAsr },
            currentPath = modelStore.asrModelPath,
            onSelect = { path ->
                modelStore.asrModelPath = path
                status = "ASR model: ${path.substringAfterLast('/')}"
            },
        )

        ModelDropdown(
            label = "Embedding model (Decision Lab / Video Moment Finder)",
            options = options.filter { it.isEmbedding },
            currentPath = modelStore.embeddingModelPath,
            onSelect = { path ->
                modelStore.embeddingModelPath = path
                status = "Embedding model: ${path.substringAfterLast('/')}"
            },
        )

        ModelDropdown(
            label = "TTS model (Local TTS)",
            options = options.filter { it.isTts },
            currentPath = modelStore.ttsModelPath,
            onSelect = { path ->
                modelStore.ttsModelPath = path
                status = "TTS model: ${path.substringAfterLast('/')}"
            },
        )

        Text(status, fontSize = 12.sp)

        HorizontalDivider()

        // ── Feature flags ─────────────────────────────────────────────────────
        Text("Feature flags", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Text(
            "Gallery parity slices. Each is OFF by default; toggle to enable its slice.",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        val flagStates = featureFlags.snapshot()

        FeatureFlag.entries.forEach { flag ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${flag.label}  ·  ${flag.phase}",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = flag.description,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = flagStates[flag] ?: false,
                    onCheckedChange = { featureFlags.setEnabled(flag, it) },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModelDropdown(
    label: String,
    options: List<LocalModelOption>,
    currentPath: String?,
    onSelect: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    var selectedLabel by remember {
        mutableStateOf(
            options.firstOrNull { it.path == currentPath }?.label
                ?: currentPath?.substringAfterLast('/')
                ?: "None selected"
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = !expanded },
        ) {
            OutlinedTextField(
                value = selectedLabel,
                onValueChange = {},
                readOnly = true,
                label = { Text(label) },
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
                            selectedLabel = option.label
                            expanded = false
                            onSelect(option.path)
                        },
                    )
                }
            }
        }
    }
}

private val LocalModelOption.isAsr: Boolean
    get() = path.contains("parakeet", ignoreCase = true) || path.contains("whisper", ignoreCase = true)

private val LocalModelOption.isEmbedding: Boolean
    get() = path.contains("embedding", ignoreCase = true)

private val LocalModelOption.isTts: Boolean
    get() = path.contains("kokoro", ignoreCase = true) ||
        path.contains("pocket_tts", ignoreCase = true) ||
        path.contains("phonon", ignoreCase = true) ||
        path.contains("tts", ignoreCase = true)

private val LocalModelOption.isLlm: Boolean
    get() = !isAsr && !isEmbedding && !isTts
