package com.devqissy.mary.llm

import com.devqissy.mary.model.AgentDecision
import com.devqissy.mary.model.ApiConfig
import com.devqissy.mary.model.ApiProvider
import com.devqissy.mary.model.ScreenSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

class RateLimitException(message: String) : Exception(message)

class LlmClient {

    suspend fun requestNextAction(
        config: ApiConfig,
        goal: String,
        snapshot: ScreenSnapshot,
        history: List<String>
    ): AgentDecision = withContext(Dispatchers.IO) {
        require(config.apiKey.isNotBlank()) { "کلید API وارد نشده است." }
        require(config.model.isNotBlank()) { "نام مدل وارد نشده است." }

        val userPrompt = buildUserPrompt(goal, snapshot, history)
        val rawText = when (config.provider) {
            ApiProvider.GEMINI -> callGemini(
                apiKey = config.apiKey,
                model = config.model,
                systemPrompt = SYSTEM_PROMPT,
                userPrompt = userPrompt,
                screenshotBase64 = if (config.sendScreenshot) snapshot.screenshotBase64 else null
            )

            ApiProvider.CLAUDE -> callClaude(
                apiKey = config.apiKey,
                model = config.model,
                systemPrompt = SYSTEM_PROMPT,
                userPrompt = userPrompt,
                screenshotBase64 = if (config.sendScreenshot) snapshot.screenshotBase64 else null
            )

            ApiProvider.OPENAI_COMPATIBLE -> callOpenAiCompatible(
                baseUrl = config.baseUrl,
                apiKey = config.apiKey,
                model = config.model,
                systemPrompt = SYSTEM_PROMPT,
                userPrompt = userPrompt,
                screenshotBase64 = if (config.sendScreenshot) snapshot.screenshotBase64 else null
            )
        }

        ActionParser.parse(
            rawResponse = rawText,
            nodes = snapshot.nodes,
            screenWidth = snapshot.screenWidth,
            screenHeight = snapshot.screenHeight
        )
    }

    suspend fun testConnection(config: ApiConfig): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(config.apiKey.isNotBlank()) { "کلید API خالی است." }
            require(config.model.isNotBlank()) { "نام مدل خالی است." }
            val prompt = "Reply with JSON: {\"status\":\"ok\"}"
            val reply = when (config.provider) {
                ApiProvider.GEMINI -> callGemini(
                    apiKey = config.apiKey,
                    model = config.model,
                    systemPrompt = "You are a helpful assistant.",
                    userPrompt = prompt,
                    screenshotBase64 = null
                )

                ApiProvider.CLAUDE -> callClaude(
                    apiKey = config.apiKey,
                    model = config.model,
                    systemPrompt = "You are a helpful assistant.",
                    userPrompt = prompt,
                    screenshotBase64 = null
                )

                ApiProvider.OPENAI_COMPATIBLE -> callOpenAiCompatible(
                    baseUrl = config.baseUrl,
                    apiKey = config.apiKey,
                    model = config.model,
                    systemPrompt = "You are a helpful assistant.",
                    userPrompt = prompt,
                    screenshotBase64 = null
                )
            }
            "اتصال برقرار شد (${config.model}): ${reply.take(80)}"
        }
    }

    private fun buildUserPrompt(
        goal: String,
        snapshot: ScreenSnapshot,
        history: List<String>
    ): String = buildString {
        appendLine("User goal: $goal")
        appendLine()
        appendLine(snapshot.toPromptSummary())
        if (history.isNotEmpty()) {
            appendLine("Previous steps and verified outcomes:")
            history.takeLast(12).forEach { appendLine("- $it") }
            appendLine()
        }
        appendLine("Review the previous step outcomes carefully before deciding. Choose the single best next action and return ONLY valid JSON.")
    }

    private fun callGemini(
        apiKey: String,
        model: String,
        systemPrompt: String,
        userPrompt: String,
        screenshotBase64: String?
    ): String {
        val cleanModel = model.trim().removePrefix("models/")
        val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/$cleanModel:generateContent"

        val userParts = JSONArray().apply {
            put(JSONObject().put("text", userPrompt))
            if (!screenshotBase64.isNullOrBlank()) {
                put(
                    JSONObject().put(
                        "inlineData",
                        JSONObject()
                            .put("mimeType", "image/jpeg")
                            .put("data", screenshotBase64)
                    )
                )
            }
        }

        val body = JSONObject()
            .put(
                "systemInstruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
            )
            .put(
                "contents",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("parts", userParts)
                )
            )
            .put(
                "generationConfig",
                JSONObject()
                    .put("temperature", 0.2)
                    .put("responseMimeType", "application/json")
            )

        val response = postJson(
            url = endpoint,
            headers = mapOf("x-goog-api-key" to apiKey.trim()),
            body = body.toString()
        )

        val root = JSONObject(response)
        val candidates = root.optJSONArray("candidates")
            ?: throw IllegalStateException("پاسخ Gemini خالی بود.")
        val first = candidates.optJSONObject(0)
            ?: throw IllegalStateException("هیچ خروجی از Gemini دریافت نشد.")
        val parts = first.optJSONObject("content")?.optJSONArray("parts")
            ?: throw IllegalStateException("محتوای پاسخ Gemini قابل خواندن نیست.")

        val combined = buildString {
            for (i in 0 until parts.length()) {
                val partText = parts.optJSONObject(i)?.optString("text", "").orEmpty()
                if (partText.isNotEmpty()) append(partText)
            }
        }
        return combined.ifBlank { throw IllegalStateException("متن پاسخ Gemini خالی است.") }
    }

    private fun callClaude(
        apiKey: String,
        model: String,
        systemPrompt: String,
        userPrompt: String,
        screenshotBase64: String?
    ): String {
        val endpoint = "https://api.anthropic.com/v1/messages"

        val userContent: Any = if (!screenshotBase64.isNullOrBlank()) {
            JSONArray()
                .put(
                    JSONObject()
                        .put("type", "image")
                        .put(
                            "source",
                            JSONObject()
                                .put("type", "base64")
                                .put("media_type", "image/jpeg")
                                .put("data", screenshotBase64)
                        )
                )
                .put(JSONObject().put("type", "text").put("text", userPrompt))
        } else {
            userPrompt
        }

        val body = JSONObject()
            .put("model", model.trim())
            .put("max_tokens", 1024)
            .put("temperature", 0.2)
            .put("system", systemPrompt)
            .put(
                "messages",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("content", userContent)
                )
            )

        val response = postJson(
            url = endpoint,
            headers = mapOf(
                "x-api-key" to apiKey.trim(),
                "anthropic-version" to "2023-06-01"
            ),
            body = body.toString()
        )

        val root = JSONObject(response)
        val content = root.optJSONArray("content")
            ?: throw IllegalStateException("Claude response content was empty.")
        val combined = buildString {
            for (i in 0 until content.length()) {
                val block = content.optJSONObject(i) ?: continue
                if (block.optString("type") == "text") {
                    append(block.optString("text", ""))
                }
            }
        }
        return combined.ifBlank { throw IllegalStateException("Claude returned empty text.") }
    }

    private fun callOpenAiCompatible(
        baseUrl: String,
        apiKey: String,
        model: String,
        systemPrompt: String,
        userPrompt: String,
        screenshotBase64: String?
    ): String {
        val normalizedBase = baseUrl.trim().trimEnd('/')
        require(normalizedBase.startsWith("http://") || normalizedBase.startsWith("https://")) {
            "آدرس Base URL معتبر نیست."
        }
        val endpoint = if (normalizedBase.endsWith("/chat/completions")) {
            normalizedBase
        } else {
            "$normalizedBase/chat/completions"
        }

        val userContent: Any = if (!screenshotBase64.isNullOrBlank()) {
            JSONArray()
                .put(JSONObject().put("type", "text").put("text", userPrompt))
                .put(
                    JSONObject()
                        .put("type", "image_url")
                        .put(
                            "image_url",
                            JSONObject().put("url", "data:image/jpeg;base64,$screenshotBase64")
                        )
                )
        } else {
            userPrompt
        }

        val messages = JSONArray()
            .put(JSONObject().put("role", "system").put("content", systemPrompt))
            .put(JSONObject().put("role", "user").put("content", userContent))

        val body = JSONObject()
            .put("model", model.trim())
            .put("temperature", 0.2)
            .put("messages", messages)

        val response = postJson(
            url = endpoint,
            headers = mapOf(
                "Authorization" to "Bearer ${apiKey.trim()}",
                "HTTP-Referer" to "https://mary.local",
                "X-Title" to "Mary"
            ),
            body = body.toString()
        )

        val root = JSONObject(response)
        val choices = root.optJSONArray("choices")
            ?: throw IllegalStateException("پاسخ API فاقد choices بود.")
        val content = choices.optJSONObject(0)
            ?.optJSONObject("message")
            ?.optString("content", "")
            .orEmpty()
        return content.ifBlank { throw IllegalStateException("متن پاسخ مدل خالی است.") }
    }

    private fun postJson(url: String, headers: Map<String, String>, body: String): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 45_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }

        try {
            conn.outputStream.use { out ->
                out.write(body.toByteArray(Charsets.UTF_8))
            }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.use { input ->
                BufferedReader(InputStreamReader(input, Charsets.UTF_8)).readText()
            }.orEmpty()

            if (code == 429) {
                throw RateLimitException("محدودیت نرخ درخواست API (429): ${extractErrorMessage(text)}")
            }
            if (code !in 200..299) {
                throw IllegalStateException("خطای API (کد $code): ${extractErrorMessage(text)}")
            }
            return text
        } finally {
            conn.disconnect()
        }
    }

    private fun extractErrorMessage(errorBody: String): String {
        if (errorBody.isBlank()) return "پاسخ خطا خالی بود."
        return runCatching {
            val obj = JSONObject(errorBody)
            obj.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
                ?: obj.optString("message").takeIf { it.isNotBlank() }
                ?: errorBody.take(180)
        }.getOrElse { errorBody.take(180) }
    }

    companion object {
        private val SYSTEM_PROMPT = """
            You are Mary, an Android UI automation agent that controls a phone step by step using a visible on-screen pointer cursor.
            At each step you receive the user's goal, the active app package, screen size, a numbered list of visible UI elements with their center coordinates @(x,y) and bounds, and recent actions.
            Respond with ONLY a single JSON object (no markdown, no extra text).

            Supported actions:
            - {"thought":"...", "action":"tap", "x":540, "y":1200, "node":3, "label":"Search"}
            - {"thought":"...", "action":"long_press", "x":540, "y":1200, "label":"Item"}
            - {"thought":"...", "action":"swipe", "x1":540, "y1":1600, "x2":540, "y2":500, "duration_ms":350}
            - {"thought":"...", "action":"type", "text":"hello", "x":540, "y":220, "submit":true}
            - {"thought":"...", "action":"open_app", "app":"Settings"}
            - {"thought":"...", "action":"back"}
            - {"thought":"...", "action":"home"}
            - {"thought":"...", "action":"recents"}
            - {"thought":"...", "action":"wait", "ms":1200}
            - {"thought":"...", "action":"done", "message":"Short summary of what was accomplished"}
            - {"thought":"...", "action":"fail", "reason":"Why the task cannot be completed"}

            Rules:
            1. Write "thought" and "message"/"reason" in the same language as the user's goal (usually Persian).
            2. Prefer "open_app" when you need to launch a specific app instead of hunting through the launcher.
            3. For "tap" or "type", use the exact center @(x,y) of the target UI element (and optionally its "node" number).
            4. If the target isn't visible in a list, use "swipe" to scroll down (higher y1 to lower y2) or up.
            5. NEVER repeat side-effect actions (posting a comment, sending a message, liking/toggling) once they have already been executed:
               - Check "Previous steps and verified outcomes" first!
               - After typing text and tapping Post/Send (or submitting), if the input field becomes (EMPTY) / shows its placeholder hint again, that CONFIRMS the comment or message was sent — NEVER type or send it a second time!
               - If the screen shows "Posting...", "Sending...", or "در حال ارسال", use "wait" instead of tapping Send/Post again.
               - When a visible Post/Send/ارسال button exists on screen, use "type" with "submit":false first, then "tap" that Post/Send button once on the next step (do not submit twice).
               - Check [selected]/[checked] flags or descriptions like "Liked"/"Unlike" before tapping a toggle/like button so you don't undo an already completed action.
            6. Do not repeat the exact same failing action more than twice; try a different path or return "fail".
            7. As soon as all parts of the user's goal are accomplished, immediately return "done".
        """.trimIndent()
    }
}
