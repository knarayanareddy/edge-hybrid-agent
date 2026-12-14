package com.edgehybrid.agent.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class LicenseEntry(
    val name: String,
    val license: String,
    val detail: String,
)

/** Roadmap 0.6.2 — the runtime dependencies that ship inside the APK. */
private val LICENSES = listOf(
    LicenseEntry(
        "LiteRT-LM",
        "Apache License 2.0",
        "On-device inference runtime and JNI bindings (com.google.ai.edge.litertlm).",
    ),
    LicenseEntry(
        "Google AI Edge Gallery-derived code",
        "Apache License 2.0",
        "Model catalog, resumable download and conversation patterns adapted from Gallery.",
    ),
    LicenseEntry(
        "Mika",
        "Apache License 2.0",
        "Wireless ADB pairing, shell tools and embedded display. Full LICENSE and NOTICE are bundled at assets/licenses/mika/.",
    ),
    LicenseEntry(
        "Ktor",
        "Apache License 2.0",
        "HTTP, SSE and Streamable HTTP MCP transport.",
    ),
    LicenseEntry(
        "Room",
        "Apache License 2.0",
        "Local chat, notes, lessons and memory persistence.",
    ),
    LicenseEntry(
        "Hilt / Dagger",
        "Apache License 2.0",
        "Compile-time dependency injection.",
    ),
    LicenseEntry(
        "Jetpack Compose",
        "Apache License 2.0",
        "UI toolkit and Material 3 components.",
    ),
)

/**
 * Roadmap 0.6.1 — which legal notice a model download must show.
 *
 * Gemma 4 is Apache-2.0; Gemma 3, 3n, FunctionGemma and TranslateGemma carry the
 * Gemma Terms of Use. Unknown or custom models get a neutral notice: never imply
 * permissive terms for a file we did not ship.
 */
fun modelLicenseNotice(modelName: String): String {
    // Normalize "Gemma 4 E2B", "gemma-4-e2b" and "gemma4_e2b" to one form.
    val name = modelName.trim().lowercase().replace(Regex("[^a-z0-9]"), "")
    val gemmaTerms =
        "This model is governed by the Gemma Terms of Use. Review them before downloading."
    return when {
        // Check these first: "TranslateGemma 4B" contains the substring "gemma4".
        name.contains("functiongemma") || name.contains("translategemma") -> gemmaTerms
        else -> {
            val marker = name.indexOf("gemma")
            when (if (marker >= 0) name.drop(marker + 5).take(1) else "") {
                "4" -> "Gemma 4 — Apache License 2.0"
                "3" -> gemmaTerms
                else -> "Review the model's own license and terms before downloading or importing it."
            }
        }
    }
}

@Composable
fun OpenSourceLicensesScreen(onNavigateBack: () -> Unit) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Open-source licenses",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                TextButton(onClick = onNavigateBack) { Text("Back") }
            }
            Text(
                text = "Components bundled with this app and the terms that cover them.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        items(LICENSES) { entry ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(text = entry.name, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = entry.license,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = entry.detail,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        item {
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            Text(
                text = "Model terms",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = modelLicenseNotice("Gemma 4 E2B"),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = modelLicenseNotice("FunctionGemma 270M"),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Roadmap 0.6.1 — reused by the P1 Models screen before any download starts.
 * It is intentionally not shown from Settings: there is no model manager here yet.
 */
@Composable
fun ModelLicenseNotice(modelName: String) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(text = "Before downloading $modelName", fontWeight = FontWeight.SemiBold)
            Text(
                text = modelLicenseNotice(modelName),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
