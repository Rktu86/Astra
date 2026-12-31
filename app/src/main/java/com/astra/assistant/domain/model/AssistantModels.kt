package com.astra.assistant.domain.model

enum class AssistantState {
    IDLE,
    CONNECTING,
    LISTENING,
    THINKING,
    SPEAKING,
    ERROR
}

enum class Personality(val label: String, val instruction: String) {
    CALM(
        label = "Calm",
        instruction = "Stay calm, warm, reassuring, and composed like a trusted personal assistant."
    ),
    WITTY(
        label = "Witty",
        instruction = "Be sharp, charming, and subtly witty like JARVIS, while staying respectful and genuinely helpful."
    ),
    BRIEF(
        label = "Brief",
        instruction = "Be crisp and ultra-concise. Reply in 1 to 2 short sentences unless asked for detail."
    )
}

enum class AssistantLanguage(val label: String, val instruction: String) {
    HINGLISH(
        label = "Hinglish",
        instruction = "Reply naturally in Hinglish (a friendly everyday mix of Hindi and English written in Roman script, e.g. 'Haan bilkul, main abhi check kar deti hoon')."
    ),
    ENGLISH_IN(
        label = "English (India)",
        instruction = "Reply in clear, natural Indian English."
    ),
    HINDI(
        label = "Hindi",
        instruction = "Reply in natural, conversational Hindi."
    )
}

data class AssistantConfig(
    val apiKey: String = "",
    val modelName: String = DEFAULT_MODEL,
    val voiceName: String = DEFAULT_VOICE,
    val language: AssistantLanguage = AssistantLanguage.HINGLISH,
    val personality: Personality = Personality.WITTY,
    val wakeWordSensitivity: Float = 0.5f,
    val setupCompleted: Boolean = false
) {
    fun buildSystemInstruction(): String = buildString {
        appendLine("You are Astra, a personal voice assistant on the user's Android phone.")
        appendLine("Wake phrase: \"Hey Astra\".")
        appendLine(language.instruction)
        appendLine(personality.instruction)
        appendLine("Never pretend to have executed a phone action you did not actually call a tool for.")
        appendLine("Always prioritize safety: ask confirmation before calling, sending, sharing, deleting, or paying.")
        appendLine("Never ask for or read aloud passwords, banking screens, or OTPs.")
    }

    companion object {
        const val DEFAULT_MODEL = "gemini-live-1"
        const val DEFAULT_VOICE = "Fola"
        val PRESET_VOICES = listOf("Fola", "Aoede", "Charon", "Fenrir", "Kore", "Puck")
    }
}

enum class MessageSender { USER, ASSISTANT, SYSTEM }

data class ChatMessage(
    val id: String = java.util.UUID.randomUUID().toString(),
    val sender: MessageSender,
    val text: String,
    val timestampMs: Long = System.currentTimeMillis(),
    val isInterim: Boolean = false
)
