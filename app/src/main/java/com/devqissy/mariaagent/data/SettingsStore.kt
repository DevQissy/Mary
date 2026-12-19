package com.devqissy.mariaagent.data

import android.content.Context
import com.devqissy.mariaagent.model.ApiConfig
import com.devqissy.mariaagent.model.ApiProvider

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
            showFloatingButton = prefs.getBoolean(KEY_FLOATING_BUTTON, true)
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
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "maria_agent_settings"
        private const val KEY_PROVIDER = "provider"
        private const val KEY_API_KEY = "api_key"
        private const val KEY_MODEL = "model"
        private const val KEY_BASE_URL = "base_url"
        private const val KEY_SEND_SCREENSHOT = "send_screenshot"
        private const val KEY_MAX_STEPS = "max_steps"
        private const val KEY_FLOATING_BUTTON = "show_floating_button"
    }
}
