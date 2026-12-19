package com.devqissy.mary.data

import android.content.Context
import com.devqissy.mary.model.ApiConfig
import com.devqissy.mary.model.ApiProvider

class SettingsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): ApiConfig {
        val providerName = prefs.getString(KEY_PROVIDER, ApiProvider.GEMINI.name)
        val provider = runCatching { ApiProvider.valueOf(providerName ?: "") }
            .getOrDefault(ApiProvider.GEMINI)
        return ApiConfig(
            provider = provider,
            apiKey = prefs.getString(KEY_API_KEY, "") ?: "",
            model = prefs.getString(KEY_MODEL, "gemini-2.5-flash") ?: "gemini-2.5-flash",
            baseUrl = prefs.getString(KEY_BASE_URL, "https://openrouter.ai/api/v1")
                ?: "https://openrouter.ai/api/v1",
            sendScreenshot = prefs.getBoolean(KEY_SEND_SCREENSHOT, false),
            maxSteps = prefs.getInt(KEY_MAX_STEPS, 15).coerceIn(5, 30),
            showFloatingButton = prefs.getBoolean(KEY_FLOATING_BUTTON, true),
            wakeWordEnabled = prefs.getBoolean(KEY_WAKE_WORD_ENABLED, false),
            picovoiceAccessKey = prefs.getString(KEY_PICOVOICE_ACCESS_KEY, "") ?: "",
            wakeWordBuiltIn = prefs.getString(KEY_WAKE_WORD_BUILTIN, "JARVIS") ?: "JARVIS",
            wakeWordCustomPath = prefs.getString(KEY_WAKE_WORD_CUSTOM_PATH, "") ?: "",
            wakeWordCustomName = prefs.getString(KEY_WAKE_WORD_CUSTOM_NAME, "") ?: "",
            wakeWordSensitivity = prefs.getFloat(KEY_WAKE_WORD_SENSITIVITY, 0.65f).coerceIn(0.3f, 0.95f)
        )
    }

    fun save(config: ApiConfig) {
        prefs.edit()
            .putString(KEY_PROVIDER, config.provider.name)
            .putString(KEY_API_KEY, config.apiKey.trim())
            .putString(KEY_MODEL, config.model.trim())
            .putString(KEY_BASE_URL, config.baseUrl.trim())
            .putBoolean(KEY_SEND_SCREENSHOT, config.sendScreenshot)
            .putInt(KEY_MAX_STEPS, config.maxSteps.coerceIn(5, 30))
            .putBoolean(KEY_FLOATING_BUTTON, config.showFloatingButton)
            .putBoolean(KEY_WAKE_WORD_ENABLED, config.wakeWordEnabled)
            .putString(KEY_PICOVOICE_ACCESS_KEY, config.picovoiceAccessKey.trim())
            .putString(KEY_WAKE_WORD_BUILTIN, config.wakeWordBuiltIn)
            .putString(KEY_WAKE_WORD_CUSTOM_PATH, config.wakeWordCustomPath.trim())
            .putString(KEY_WAKE_WORD_CUSTOM_NAME, config.wakeWordCustomName.trim())
            .putFloat(KEY_WAKE_WORD_SENSITIVITY, config.wakeWordSensitivity.coerceIn(0.3f, 0.95f))
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "mary_settings"
        private const val KEY_PROVIDER = "provider"
        private const val KEY_API_KEY = "api_key"
        private const val KEY_MODEL = "model"
        private const val KEY_BASE_URL = "base_url"
        private const val KEY_SEND_SCREENSHOT = "send_screenshot"
        private const val KEY_MAX_STEPS = "max_steps"
        private const val KEY_FLOATING_BUTTON = "show_floating_button"
        private const val KEY_WAKE_WORD_ENABLED = "wake_word_enabled"
        private const val KEY_PICOVOICE_ACCESS_KEY = "picovoice_access_key"
        private const val KEY_WAKE_WORD_BUILTIN = "wake_word_builtin"
        private const val KEY_WAKE_WORD_CUSTOM_PATH = "wake_word_custom_path"
        private const val KEY_WAKE_WORD_CUSTOM_NAME = "wake_word_custom_name"
        private const val KEY_WAKE_WORD_SENSITIVITY = "wake_word_sensitivity"
    }
}
