package com.edgehybrid.agent.ui.decisionlab

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.edgehybrid.agent.decisionlab.DecisionLabPresets
import com.edgehybrid.agent.decisionlab.DecisionLabSchemaCodec
import com.edgehybrid.agent.decisionlab.DecisionQuestionResult
import com.edgehybrid.agent.decisionlab.MediaPipeDecisionRunner
import kotlinx.coroutines.launch

/**
 * Decision Lab thin slice (Gallery parity): loads EmbeddingGemma 2 into MediaPipe's
 * DecisionMaker, evaluates free text against yes/no + choice + score preset questions, and
 * shows the calibrated probability breakdowns. PhotoCheck, DaiMo/Dino extras, and Samsung
 * AICore paths from Gallery are not ported.
 */
@Composable
fun DecisionLabScreen(runner: MediaPipeDecisionRunner) {
    val scope = rememberCoroutineScope()
    var modelPath by remember { mutableStateOf(MediaPipeDecisionRunner.DEFAULT_MODEL_PATHS.first()) }
    var status by remember { mutableStateOf("Load EmbeddingGemma 2 (.litertlm) to begin.") }
    var domainContext by remember { mutableStateOf("Everyday messages") }
    var inputText by remember {
        mutableStateOf("Hi, your parcel is held. Verify your bank card now to release it: bit.ly/example")
    }
    var enabledQuestions by remember {
        mutableStateOf(DecisionLabPresets.questions.associate { it.id to true })
    }
    var results by remember { mutableStateOf<Map<String, DecisionQuestionResult>>(emptyMap()) }
    var busy by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Decision Lab", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Text(
            "Calibrated yes/no, choice and score answers from on-device EmbeddingGemma 2 " +
                "(MediaPipe Decision API). Gallery parity, text-only thin slice.",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        OutlinedTextField(
            value = modelPath,
            onValueChange = { modelPath = it },
            label = { Text("EmbeddingGemma 2 model path") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        Button(
            onClick = {
                scope.launch {
                    busy = true
                    status = "Loading DecisionMaker…"
                    val ok = runCatching { runner.load(modelPath.trim()) }
                        .onFailure { status = "Load failed: ${it.message}" }
                        .getOrDefault(false)
                    status = if (ok) {
                        "DecisionMaker ready on ${runner.activeDelegateLabel}."
                    } else {
                        "Load failed. Check the model path (see Logcat tag MediaPipeDecisionRunner)."
                    }
                    busy = false
                }
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Load model") }

        OutlinedTextField(
            value = domainContext,
            onValueChange = { domainContext = it },
            label = { Text("Domain context") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )

        DecisionLabPresets.questions.forEach { question ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    "${question.label} (${question.type.displayLabel})",
                    fontSize = 13.sp,
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = enabledQuestions[question.id] ?: true,
                    onCheckedChange = { on ->
                        enabledQuestions = enabledQuestions + (question.id to on)
                    },
                )
            }
            results[question.id]?.let { result ->
                Text(result.primaryBadge, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                result.probabilities.forEach { bar ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(bar.label, fontSize = 11.sp, modifier = Modifier.weight(0.35f))
                        LinearProgressIndicator(
                            progress = { bar.probability.coerceIn(0f, 1f) },
                            modifier = Modifier.weight(0.5f),
                        )
                        Text(
                            "${(bar.probability * 100).toInt()}%",
                            fontSize = 11.sp,
                            modifier = Modifier.weight(0.15f),
                        )
                    }
                }
            }
        }

        OutlinedTextField(
            value = inputText,
            onValueChange = { inputText = it },
            label = { Text("Text to evaluate") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 3,
        )

        Button(
            onClick = {
                scope.launch {
                    busy = true
                    val questions = DecisionLabPresets.questions.map { spec ->
                        spec.copy(enabled = enabledQuestions[spec.id] ?: true)
                    }
                    runCatching {
                        val schemaJson = DecisionLabSchemaCodec.buildRequestJson(domainContext, questions)
                        runner.prewarm(schemaJson)
                        val raw = runner.evaluate(inputText, schemaJson)
                        results = DecisionLabSchemaCodec.parseResultsJson(raw, questions)
                        status = if (results.isEmpty()) {
                            "No results parsed from the model response."
                        } else {
                            "Evaluated on ${runner.activeDelegateLabel}."
                        }
                    }.onFailure { status = "Evaluation failed: ${it.message}" }
                    busy = false
                }
            },
            enabled = !busy && runner.loadedModelPath != null,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Evaluate") }

        OutlinedButton(
            onClick = { runner.close(); results = emptyMap(); status = "Model unloaded." },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Unload") }

        Text(status, fontSize = 12.sp)
    }
}
