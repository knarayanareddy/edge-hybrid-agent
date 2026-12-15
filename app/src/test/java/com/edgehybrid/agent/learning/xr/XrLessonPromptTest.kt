package com.edgehybrid.agent.learning.xr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class XrLessonPromptTest {

    private val languages = TeacherLanguages(
        native = LessonLanguages.byCode("en"),
        learn = LessonLanguages.byCode("es"),
    )

    @Test
    fun `system prompt names both languages and photo grounding`() {
        val prompt = XrLessonPrompt.buildSystemPrompt(languages, goal = "ordering food")
        assertTrue(prompt.contains("Spanish"))
        assertTrue(prompt.contains("English"))
        assertTrue(prompt.contains("ordering food"))
        assertTrue(prompt.contains("\"this\""))
    }

    @Test
    fun `user prompt differs with and without photo`() {
        assertTrue(XrLessonPrompt.buildUserPrompt("How do I say this?", hasPhoto = true)
            .startsWith("Look at the attached photo."))
        assertTrue(XrLessonPrompt.buildUserPrompt("How do I say this?", hasPhoto = false)
            .startsWith("No photo is attached."))
    }

    @Test
    fun `empty question falls back to naming the main object`() {
        val prompt = XrLessonPrompt.buildUserPrompt("  ", hasPhoto = true)
        assertTrue(prompt.contains("most prominent object"))
    }

    @Test
    fun `same native and learn language is rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            TeacherLanguages(LessonLanguages.byCode("en"), LessonLanguages.byCode("en"))
        }
    }

    @Test
    fun `unknown language code falls back to English`() {
        assertEquals("en", LessonLanguages.byCode("xx").code)
    }
}
