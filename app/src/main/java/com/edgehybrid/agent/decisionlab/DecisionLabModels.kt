package com.edgehybrid.agent.decisionlab

import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/**
 * Gallery Decision Lab data model + schema codec, ported from Google AI Edge Gallery
 * (`customtasks/decisionlab/DecisionLabModels.kt`, Apache-2.0).
 *
 * The wire format is MediaPipe tasks-decision's JSON schema. This port uses
 * kotlinx.serialization instead of org.json so the codec is unit-testable on the JVM.
 */

/** Supported Decision API question primitives (`yes_no`, `choice`, `score`). */
enum class DecisionQuestionType(val wireType: String, val displayLabel: String) {
    YES_NO(wireType = "yes_no", displayLabel = "Yes / No"),
    CHOICE(wireType = "choice", displayLabel = "Choice"),
    SCORE(wireType = "score", displayLabel = "Score (1-5)");

    companion object {
        fun fromWireType(wire: String): DecisionQuestionType =
            entries.firstOrNull { it.wireType == wire } ?: CHOICE
    }
}

/** A single prototype anchor `(key, description)` used by `choice` or `score` questions. */
data class DecisionOptionSpec(val key: String, val description: String, val label: String = "") {
    val displayLabel: String
        get() = label.ifBlank { description.ifBlank { key } }
}

/** A single Decision API question evaluated in the multi-question schema pass. */
data class DecisionQuestionSpec(
    val id: String,
    val label: String,
    val type: DecisionQuestionType,
    val prompt: String,
    val options: List<DecisionOptionSpec> = emptyList(),
    val enabled: Boolean = true,
    val normalizePrior: Boolean? = null,
    val positiveDescription: String = "",
    val negativeDescription: String = "",
)

/** A single bar in a calibrated probability breakdown. */
data class DecisionProbabilityBar(val label: String, val probability: Float, val isWinner: Boolean)

/** Calibrated evaluation output for one [DecisionQuestionSpec]. */
data class DecisionQuestionResult(
    val questionId: String,
    val type: DecisionQuestionType,
    val selectedKey: String,
    val primaryBadge: String,
    val expectedScore: Float? = null,
    val confidence: Float,
    val probabilities: List<DecisionProbabilityBar>,
)

/** Preset questions for the thin-slice screen: one of each primitive. */
object DecisionLabPresets {
    val questions: List<DecisionQuestionSpec> = listOf(
        DecisionQuestionSpec(
            id = "is_spam",
            label = "Is it spam?",
            type = DecisionQuestionType.YES_NO,
            prompt = "Is this message spam or unwanted?",
            positiveDescription = "Unsolicited promotional or fraudulent message",
            negativeDescription = "A genuine personal or business message",
        ),
        DecisionQuestionSpec(
            id = "urgency",
            label = "Urgency",
            type = DecisionQuestionType.CHOICE,
            prompt = "How urgent is this?",
            options = listOf(
                DecisionOptionSpec("low", "No action needed this week"),
                DecisionOptionSpec("normal", "Needs a reply within a few days"),
                DecisionOptionSpec("high", "Needs action today"),
            ),
        ),
        DecisionQuestionSpec(
            id = "quality",
            label = "Quality (1-5)",
            type = DecisionQuestionType.SCORE,
            prompt = "Rate the writing quality",
            options = (1..5).map { level ->
                DecisionOptionSpec(
                    key = level.toString(),
                    description = when (level) {
                        1 -> "Very poor: unclear and error-filled"
                        5 -> "Excellent: clear, correct, well structured"
                        else -> "Quality level $level"
                    },
                )
            },
        ),
    )
}

/** Safe JSON schema builder and parser (no string interpolation into JSON). */
object DecisionLabSchemaCodec {
    const val MAX_DOMAIN_CONTEXT_CHARS = 300
    const val MAX_INPUT_TEXT_CHARS = 2000
    const val MAX_QUESTIONS = 10
    const val MAX_PROMPT_CHARS = 160
    const val MAX_OPTION_KEY_CHARS = 32
    const val MAX_OPTION_DESC_CHARS = 160
    const val MAX_OPTIONS_PER_QUESTION = 8
    const val MAX_CHOICE_OPTIONS = 26
    const val MAX_SCORE_LEVELS = 10

    private val json = Json { ignoreUnknownKeys = true }

    /** Builds the canonical MediaPipe `DecisionMaker` JSON schema. */
    fun buildRequestJson(domainContext: String, questions: List<DecisionQuestionSpec>): String {
        val root = buildJsonObject {
            val trimmedDomain = domainContext.trim().take(MAX_DOMAIN_CONTEXT_CHARS)
            if (trimmedDomain.isNotEmpty()) put("domain_context", trimmedDomain)

            put("questions", buildJsonObject {
                for (q in questions.filter { it.enabled }.take(MAX_QUESTIONS)) {
                    put(sanitizeIdentifier(q.id), buildJsonObject {
                        put("type", q.type.wireType)
                        put("prompt", q.prompt.trim().take(MAX_PROMPT_CHARS))
                        q.normalizePrior?.let { put("normalize_prior", it) }
                        when (q.type) {
                            DecisionQuestionType.YES_NO -> {
                                val yesDesc =
                                    (if (q.options.size >= 2) q.options[0].description else q.positiveDescription)
                                        .trim().take(MAX_OPTION_DESC_CHARS)
                                val noDesc =
                                    (if (q.options.size >= 2) q.options[1].description else q.negativeDescription)
                                        .trim().take(MAX_OPTION_DESC_CHARS)
                                if (yesDesc.isNotEmpty()) put("yes_description", yesDesc)
                                if (noDesc.isNotEmpty()) put("no_description", noDesc)
                            }
                            DecisionQuestionType.CHOICE -> {
                                put("choices", buildJsonArray {
                                    val seenKeys = mutableSetOf<String>()
                                    q.options.take(MAX_CHOICE_OPTIONS).forEachIndexed { index, opt ->
                                        add(buildJsonObject {
                                            put("key", uniqueOptionKey(opt.key, index, seenKeys))
                                            put("description", opt.description.trim().take(MAX_OPTION_DESC_CHARS))
                                        })
                                    }
                                })
                            }
                            DecisionQuestionType.SCORE -> {
                                put("rubric", buildJsonArray {
                                    q.options.take(MAX_SCORE_LEVELS).forEach { opt ->
                                        add(buildJsonObject {
                                            put("key", opt.key.trim().take(MAX_OPTION_KEY_CHARS))
                                            put("description", opt.description.trim().take(MAX_OPTION_DESC_CHARS))
                                        })
                                    }
                                })
                            }
                        }
                    })
                }
            })
        }
        return json.encodeToString(JsonElement.serializer(), root)
    }

    /**
     * Parses the calibrated response against [questions]. Supports both the flat wire format
     * (`{"results": {"q": {...}}}`) and the nested variant (`{"answers": {"q": {"yes_no_result": {...}}}}`).
     */
    fun parseResultsJson(
        responseJson: String,
        questions: List<DecisionQuestionSpec>,
    ): Map<String, DecisionQuestionResult> {
        if (responseJson.isBlank()) return emptyMap()
        val root = runCatching { json.parseToJsonElement(responseJson).jsonObject }.getOrNull()
            ?: return emptyMap()
        val container = root["results"] as? JsonObject
            ?: root["answers"] as? JsonObject
            ?: root

        val parsed = LinkedHashMap<String, DecisionQuestionResult>()
        for (q in questions) {
            if (!q.enabled) continue
            val rObj = container[sanitizeIdentifier(q.id)] as? JsonObject
                ?: container[q.id] as? JsonObject
                ?: continue
            parseSingleQuestionResult(q, rObj)?.let { parsed[q.id] = it }
        }
        return parsed
    }

    private fun parseSingleQuestionResult(
        spec: DecisionQuestionSpec,
        rObj: JsonObject,
    ): DecisionQuestionResult? = when (spec.type) {
        DecisionQuestionType.YES_NO -> {
            val inner = rObj["yes_no_result"] as? JsonObject ?: rObj
            val isYes = when {
                inner["answer"] is JsonPrimitive ->
                    (inner["answer"] as JsonPrimitive).booleanOrNull ?: false
                else -> inner.stringField("selected_key").equals("yes", ignoreCase = true)
            }
            val probsObj = inner["probabilities"] as? JsonObject
            val pYes: Float
            val pNo: Float
            if (probsObj != null) {
                pYes = probsObj.doubleField("yes", if (isYes) 1.0 else 0.0).toFloat().coerceIn(0f, 1f)
                pNo = probsObj.doubleField("no", (1.0 - pYes).toDouble()).toFloat().coerceIn(0f, 1f)
            } else {
                val rawProb = inner.doubleField("probability", 0.5).toFloat().coerceIn(0f, 1f)
                pYes = if (isYes) rawProb else 1f - rawProb
                pNo = 1f - pYes
            }
            val winnerProb = if (isYes) pYes else pNo
            val conf = inner.doubleField("confidence", winnerProb.toDouble()).toFloat().coerceIn(0f, 1f)
            val label = if (isYes) "YES" else "NO"
            DecisionQuestionResult(
                questionId = spec.id,
                type = DecisionQuestionType.YES_NO,
                selectedKey = if (isYes) "yes" else "no",
                primaryBadge = "$label · ${(winnerProb * 100f).roundToInt()}%",
                expectedScore = null,
                confidence = conf,
                probabilities = listOf(
                    DecisionProbabilityBar("yes", pYes, isYes),
                    DecisionProbabilityBar("no", pNo, !isYes),
                ),
            )
        }

        DecisionQuestionType.CHOICE -> {
            val inner = rObj["choice_result"] as? JsonObject ?: rObj
            val probsObj = inner["probabilities"] as? JsonObject
            val rawSelected = inner.stringField("selected_key")
            var bestKey = rawSelected
            var bestProb = -1f
            val bars = mutableListOf<DecisionProbabilityBar>()

            if (probsObj != null) {
                val orderedKeys = if (spec.options.isNotEmpty()) {
                    val seenKeys = mutableSetOf<String>()
                    spec.options.take(MAX_CHOICE_OPTIONS).mapIndexed { index, opt ->
                        uniqueOptionKey(opt.key, index, seenKeys)
                    }
                } else {
                    probsObj.keys.toList()
                }
                for (k in orderedKeys) {
                    val p = probsObj.doubleField(k, 0.0).toFloat().coerceIn(0f, 1f)
                    if (p > bestProb) {
                        bestProb = p
                        if (rawSelected.isEmpty()) bestKey = k
                    }
                }
                if (bestKey.isEmpty() && orderedKeys.isNotEmpty()) bestKey = orderedKeys.first()
                bars += orderedKeys.map { k ->
                    val p = probsObj.doubleField(k, 0.0).toFloat().coerceIn(0f, 1f)
                    DecisionProbabilityBar(k, p, k == bestKey)
                }
            } else {
                val fallbackProb = inner.doubleField("probability", 1.0).toFloat().coerceIn(0f, 1f)
                bestProb = fallbackProb
                if (bestKey.isNotEmpty()) {
                    bars += DecisionProbabilityBar(bestKey, fallbackProb, isWinner = true)
                }
            }

            val winnerBar = bars.firstOrNull { it.isWinner } ?: bars.maxByOrNull { it.probability }
            val winnerProb = (winnerBar?.probability ?: bestProb.coerceAtLeast(0f)).coerceIn(0f, 1f)
            val conf = inner.doubleField("confidence", winnerProb.toDouble()).toFloat().coerceIn(0f, 1f)
            DecisionQuestionResult(
                questionId = spec.id,
                type = DecisionQuestionType.CHOICE,
                selectedKey = bestKey,
                primaryBadge = "$bestKey · ${(winnerProb * 100f).roundToInt()}%",
                expectedScore = null,
                confidence = conf,
                probabilities = bars,
            )
        }

        DecisionQuestionType.SCORE -> {
            val inner = rObj["score_result"] as? JsonObject ?: rObj
            val numericLevels = spec.options.mapNotNull { it.key.trim().toFloatOrNull() }
            val minScore = numericLevels.minOrNull() ?: 1f
            val maxScore = numericLevels.maxOrNull()?.takeIf { it > minScore }
                ?: if (spec.options.isNotEmpty()) spec.options.size.coerceAtLeast(2).toFloat() else 5f
            val expected = inner.doubleField("expected_score", ((minScore + maxScore) / 2f).toDouble())
                .toFloat().coerceIn(minScore, maxScore)
            val selectedKey = inner.stringField("selected_key").ifEmpty {
                inner.intField("best_level", expected.roundToInt()).toString()
            }
            val conf = inner.doubleField("confidence", 0.5).toFloat().coerceIn(0f, 1f)
            val bars = mutableListOf<DecisionProbabilityBar>()
            val probsObj = inner["probabilities"] as? JsonObject
            val probsArr = inner["probabilities"] as? JsonArray
            when {
                probsObj != null -> {
                    val keys = if (spec.options.isNotEmpty()) {
                        spec.options.map { it.key.trim() }
                    } else {
                        listOf("1", "2", "3", "4", "5")
                    }
                    bars += keys.map { k ->
                        DecisionProbabilityBar(
                            k,
                            probsObj.doubleField(k, 0.0).toFloat().coerceIn(0f, 1f),
                            k == selectedKey,
                        )
                    }
                }
                probsArr != null -> {
                    probsArr.forEachIndexed { i, el ->
                        val levelKey = spec.options.getOrNull(i)?.key?.trim().orEmpty()
                            .ifEmpty { (i + 1).toString() }
                        val p = ((el as? JsonPrimitive)?.doubleOrNull ?: 0.0).toFloat().coerceIn(0f, 1f)
                        bars += DecisionProbabilityBar(levelKey, p, levelKey == selectedKey)
                    }
                }
            }
            DecisionQuestionResult(
                questionId = spec.id,
                type = DecisionQuestionType.SCORE,
                selectedKey = selectedKey,
                primaryBadge = String.format(Locale.US, "%.1f / %.0f", expected, maxScore),
                expectedScore = expected,
                confidence = conf,
                probabilities = bars,
            )
        }
    }

    private fun JsonObject.stringField(key: String): String =
        (this[key] as? JsonPrimitive)?.contentOrNull ?: ""

    private fun JsonObject.doubleField(key: String, default: Double): Double =
        (this[key] as? JsonPrimitive)?.doubleOrNull ?: default

    private fun JsonObject.intField(key: String, default: Int): Int =
        (this[key] as? JsonPrimitive)?.intOrNull ?: default

    /** Sanitized choice option key capped at [MAX_OPTION_KEY_CHARS] and unique within [seenKeys]. */
    fun uniqueOptionKey(rawKey: String, index: Int, seenKeys: MutableSet<String>): String {
        val base = sanitizeIdentifier(rawKey).take(MAX_OPTION_KEY_CHARS)
        if (seenKeys.add(base)) return base
        var suffixIndex = index + 1
        while (true) {
            val suffix = "_$suffixIndex"
            val prefixLen = (MAX_OPTION_KEY_CHARS - suffix.length).coerceAtLeast(1)
            val candidate = "${base.take(prefixLen)}$suffix"
            if (seenKeys.add(candidate)) return candidate
            suffixIndex++
        }
    }

    /** Normalizes user-provided keys into snake_case identifiers. */
    fun sanitizeIdentifier(raw: String): String {
        val cleaned = raw.trim().lowercase(Locale.US)
            .replace(Regex("[^a-z0-9_]+"), "_").trim('_')
        return cleaned.ifEmpty { "item" }
    }
}

private val JsonPrimitive.contentOrNull: String?
    get() = if (isString) content else null
