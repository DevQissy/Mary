package com.devqissy.mary.model

enum class ApiProvider(val title: String) {
    GEMINI("Google Gemini (رایگان)"),
    OPENAI_COMPATIBLE("OpenAI-Compatible (Groq / OpenRouter)")
}

data class ApiPreset(
    val label: String,
    val provider: ApiProvider,
    val model: String,
    val baseUrl: String
)

data class ApiConfig(
    val provider: ApiProvider = ApiProvider.GEMINI,
    val apiKey: String = "",
    val model: String = "gemini-2.5-flash",
    val baseUrl: String = "https://openrouter.ai/api/v1",
    val sendScreenshot: Boolean = false,
    val maxSteps: Int = 15,
    val showFloatingButton: Boolean = true,
    val wakeWordEnabled: Boolean = false,
    val picovoiceAccessKey: String = "",
    val wakeWordBuiltIn: String = "JARVIS",
    val wakeWordCustomPath: String = "",
    val wakeWordCustomName: String = "",
    val wakeWordSensitivity: Float = 0.65f
) {
    val activeWakeWordLabel: String
        get() = if (wakeWordCustomPath.isNotBlank() && wakeWordCustomName.isNotBlank()) {
            wakeWordCustomName.removeSuffix(".ppn")
        } else {
            builtInWakeWords.firstOrNull { it.first == wakeWordBuiltIn }?.second ?: wakeWordBuiltIn
        }

    companion object {
        val builtInWakeWords = listOf(
            "JARVIS" to "Jarvis",
            "HEY_SIRI" to "Hey Siri",
            "COMPUTER" to "Computer",
            "ALEXA" to "Alexa",
            "PORCUPINE" to "Porcupine",
            "PICOVOICE" to "Picovoice"
        )

        val presets = listOf(
            ApiPreset(
                label = "Gemini 2.5 Flash",
                provider = ApiProvider.GEMINI,
                model = "gemini-2.5-flash",
                baseUrl = ""
            ),
            ApiPreset(
                label = "Gemini 2.5 Flash Lite",
                provider = ApiProvider.GEMINI,
                model = "gemini-2.5-flash-lite",
                baseUrl = ""
            ),
            ApiPreset(
                label = "Groq Llama 3.3 70B",
                provider = ApiProvider.OPENAI_COMPATIBLE,
                model = "llama-3.3-70b-versatile",
                baseUrl = "https://api.groq.com/openai/v1"
            ),
            ApiPreset(
                label = "OpenRouter Free",
                provider = ApiProvider.OPENAI_COMPATIBLE,
                model = "meta-llama/llama-3.3-70b-instruct:free",
                baseUrl = "https://openrouter.ai/api/v1"
            )
        )
    }
}
