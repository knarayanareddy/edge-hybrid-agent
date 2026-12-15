package com.edgehybrid.agent.decisionlab

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DecisionLabCodecTest {

    @Test
    fun `buildRequestJson emits domain context and all three question types`() {
        val jsonText = DecisionLabSchemaCodec.buildRequestJson("Everyday messages", DecisionLabPresets.questions)
        val root = Json.parseToJsonElement(jsonText).jsonObject
        assertEquals("Everyday messages", root["domain_context"]?.jsonPrimitive?.content)

        val questions = root["questions"]!!.jsonObject
        val yesNo = questions["is_spam"]!!.jsonObject
        assertEquals("yes_no", yesNo["type"]!!.jsonPrimitive.content)
        assertTrue("yes_description" in yesNo)
        assertTrue("no_description" in yesNo)

        val choice = questions["urgency"]!!.jsonObject
        assertEquals("choice", choice["type"]!!.jsonPrimitive.content)
        assertEquals(3, choice["choices"]!!.jsonArray.size)
        assertEquals("low", choice["choices"]!!.jsonArray[0].jsonObject["key"]!!.jsonPrimitive.content)

        val score = questions["quality"]!!.jsonObject
        assertEquals("score", score["type"]!!.jsonPrimitive.content)
        assertEquals(5, score["rubric"]!!.jsonArray.size)
    }

    @Test
    fun `buildRequestJson sanitizes ids and dedupes choice keys`() {
        val questions = listOf(
            DecisionQuestionSpec(
                id = "Is Spam!",
                label = "Spam?",
                type = DecisionQuestionType.CHOICE,
                prompt = "Which?",
                options = listOf(
                    DecisionOptionSpec("Yes", "first"),
                    DecisionOptionSpec("yes", "duplicate key"),
                ),
            )
        )
        val root = Json.parseToJsonElement(
            DecisionLabSchemaCodec.buildRequestJson("", questions)
        ).jsonObject
        val questionObj = root["questions"]!!.jsonObject["is_spam"]!!.jsonObject
        val keys = questionObj["choices"]!!.jsonArray.map {
            it.jsonObject["key"]!!.jsonPrimitive.content
        }
        assertEquals(listOf("yes", "yes_2"), keys)
    }

    @Test
    fun `parseResultsJson reads flat yes_no probabilities`() {
        val response = """
            {"results": {
              "is_spam": {"type": "yes_no", "answer": true,
                          "probabilities": {"yes": 0.9, "no": 0.1}, "confidence": 0.9}
            }}
        """.trimIndent()
        val parsed = DecisionLabSchemaCodec.parseResultsJson(response, DecisionLabPresets.questions)
        val result = parsed["is_spam"]!!
        assertEquals("yes", result.selectedKey)
        assertEquals("YES · 90%", result.primaryBadge)
        assertEquals(0.9f, result.probabilities.first { it.label == "yes" }.probability, 0.001f)
    }

    @Test
    fun `parseResultsJson reads nested choice winner by probability`() {
        val response = """
            {"answers": {
              "urgency": {"choice_result": {"selected_key": "",
                          "probabilities": {"low": 0.1, "normal": 0.7, "high": 0.2}}}
            }}
        """.trimIndent()
        val parsed = DecisionLabSchemaCodec.parseResultsJson(response, DecisionLabPresets.questions)
        val result = parsed["urgency"]!!
        assertEquals("normal", result.selectedKey)
        assertEquals("normal · 70%", result.primaryBadge)
        assertTrue(result.probabilities.single { it.isWinner }.label == "normal")
    }

    @Test
    fun `parseResultsJson reads score expected value and clamps to rubric range`() {
        val response = """
            {"results": {
              "quality": {"type": "score",
                          "score_result": {"expected_score": 9.5, "selected_key": "5",
                                           "confidence": 0.8,
                                           "probabilities": {"1": 0.0, "5": 0.9}}}
            }}
        """.trimIndent()
        val parsed = DecisionLabSchemaCodec.parseResultsJson(response, DecisionLabPresets.questions)
        val result = parsed["quality"]!!
        assertEquals(5f, result.expectedScore!!, 0.001f)
        assertEquals("5.0 / 5", result.primaryBadge)
    }

    @Test
    fun `parseResultsJson returns empty for blank or malformed input`() {
        assertTrue(DecisionLabSchemaCodec.parseResultsJson("", DecisionLabPresets.questions).isEmpty())
        assertTrue(DecisionLabSchemaCodec.parseResultsJson("not json", DecisionLabPresets.questions).isEmpty())
    }
}
