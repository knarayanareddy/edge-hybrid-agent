package com.edgehybrid.agent.learning.xr

/**
 * Prompt/lesson core for the XR Language Teacher thin slice.
 *
 * Gallery's XR Language Teacher is a full camera+ASR/TTS+games experience; this port keeps its
 * pedagogical core — a persona system prompt that grounds "this/that" in the photo, teaches in
 * the learn language, and explains in the native language — behind a still-photo picker.
 * Live camera preview, speech loops, and vocab games are intentionally not ported.
 */

/** A selectable language: BCP-47 [code] plus display [name] in English and in-language. */
data class LessonLanguage(val code: String, val name: String, val nativeName: String) {
    override fun toString(): String = name
}

object LessonLanguages {
    val all: List<LessonLanguage> = listOf(
        LessonLanguage("en", "English", "English"),
        LessonLanguage("es", "Spanish", "Español"),
        LessonLanguage("fr", "French", "Français"),
        LessonLanguage("de", "German", "Deutsch"),
        LessonLanguage("it", "Italian", "Italiano"),
        LessonLanguage("pt", "Portuguese", "Português"),
        LessonLanguage("ja", "Japanese", "日本語"),
        LessonLanguage("ko", "Korean", "한국어"),
        LessonLanguage("zh", "Chinese (Simplified)", "中文"),
        LessonLanguage("hi", "Hindi", "हिन्दी"),
        LessonLanguage("ar", "Arabic", "العربية"),
        LessonLanguage("nl", "Dutch", "Nederlands"),
    )

    fun byCode(code: String): LessonLanguage =
        all.firstOrNull { it.code == code } ?: all.first()
}

/** The language pair for a lesson: explain in [native], teach in [learn]. */
data class TeacherLanguages(val native: LessonLanguage, val learn: LessonLanguage) {
    init {
        require(native.code != learn.code) { "Native and learn languages must differ." }
    }
}

/** Builds the system/user prompts for one photo-grounded lesson turn. */
object XrLessonPrompt {

    fun buildSystemPrompt(languages: TeacherLanguages, goal: String = ""): String = buildString {
        appendLine(
            "You are a friendly ${languages.learn.name} teacher helping a student who speaks " +
                "${languages.native.name}. Teach ${languages.learn.name}; explain in " +
                "${languages.native.name}."
        )
        appendLine(
            "Keep replies short (2-4 sentences). When the student refers to \"this\" or \"that\" " +
                "and a photo is attached, identify the main object in the photo and teach the " +
                "exact ${languages.learn.name} sentence for it, then explain its meaning in " +
                "${languages.native.name}. If asked what text in the photo says, read it and " +
                "explain it in ${languages.native.name}."
        )
        appendLine(
            "Format: first give the ${languages.learn.name} phrase, then a brief " +
                "${languages.native.name} explanation in parentheses."
        )
        val trimmedGoal = goal.trim()
        if (trimmedGoal.isNotEmpty()) {
            append("Lesson goal: $trimmedGoal")
        }
    }.trim()

    fun buildUserPrompt(question: String, hasPhoto: Boolean): String {
        val trimmed = question.trim()
        val grounded = if (hasPhoto) {
            "Look at the attached photo. "
        } else {
            "No photo is attached. "
        }
        return if (trimmed.isEmpty()) {
            grounded + "Pick the most prominent object and teach me how to say it."
        } else {
            grounded + trimmed
        }
    }

    /** Default starter questions shown as chips in the UI. */
    val starterQuestions: List<String> = listOf(
        "How do I say this?",
        "What is this called?",
        "Teach me a sentence about this.",
    )
}
