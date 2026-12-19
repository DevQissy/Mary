package com.devqissy.mary.model

enum class ApiProvider(val title: String) {
    GEMINI("Google Gemini"),
    CLAUDE("Anthropic Claude"),
    OPENAI_COMPATIBLE("OpenAI-Compatible")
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
    val wakeWordPhrase: String = "هی مری"
) {
    val activeWakeWordLabel: String
        get() = wakeWordPhrase.trim().ifBlank { "هی مری" }

    companion object {
        val wakeWordSuggestions = listOf(
            "هی مری",
            "مری",
            "سلام مری",
            "دستیار"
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
                label = "Groq Llama 3.3",
                provider = ApiProvider.OPENAI_COMPATIBLE,
                model = "llama-3.3-70b-versatile",
                baseUrl = "https://api.groq.com/openai/v1"
            ),
            ApiPreset(
                label = "OpenRouter Free",
                provider = ApiProvider.OPENAI_COMPATIBLE,
                model = "meta-llama/llama-3.3-70b-instruct:free",
                baseUrl = "https://openrouter.ai/api/v1"
            ),
            ApiPreset(
                label = "DeepSeek Chat",
                provider = ApiProvider.OPENAI_COMPATIBLE,
                model = "deepseek-chat",
                baseUrl = "https://api.deepseek.com/v1"
            ),
            ApiPreset(
                label = "Grok 3 Mini (xAI)",
                provider = ApiProvider.OPENAI_COMPATIBLE,
                model = "grok-3-mini",
                baseUrl = "https://api.x.ai/v1"
            ),
            ApiPreset(
                label = "Claude Sonnet",
                provider = ApiProvider.CLAUDE,
                model = "claude-sonnet-4-5",
                baseUrl = ""
            )
        )
    }
}
