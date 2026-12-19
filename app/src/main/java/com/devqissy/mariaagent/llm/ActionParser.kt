package com.devqissy.mariaagent.llm

import com.devqissy.mariaagent.model.AgentAction
import com.devqissy.mariaagent.model.AgentDecision
import com.devqissy.mariaagent.model.UiNode
import org.json.JSONObject

object ActionParser {

    fun parse(rawResponse: String, nodes: List<UiNode> = emptyList(), screenWidth: Int = 0, screenHeight: Int = 0): AgentDecision {
        val jsonText = extractJsonObject(rawResponse)
            ?: throw IllegalArgumentException("مدل خروجی JSON معتبر برنگرداند.")

        val obj = JSONObject(jsonText)
        val thought = obj.optString("thought", "").trim()
        val actionType = obj.optString("action", "").trim().lowercase()

        val nodeLookup = nodes.associateBy { it.index }
        val referencedNode = readOptionalInt(obj, "node", "index")?.let { nodeLookup[it] }

        fun readX(): Int? {
            val raw = readOptionalInt(obj, "x") ?: referencedNode?.centerX ?: return null
            return if (screenWidth > 0) raw.coerceIn(0, screenWidth) else raw
        }

        fun readY(): Int? {
            val raw = readOptionalInt(obj, "y") ?: referencedNode?.centerY ?: return null
            return if (screenHeight > 0) raw.coerceIn(0, screenHeight) else raw
        }

        val label = obj.optString("label", "").trim().ifBlank {
            referencedNode?.text?.ifBlank { referencedNode.contentDesc } ?: ""
        }

        val action: AgentAction = when (actionType) {
            "tap", "click" -> {
                val x = readX() ?: throw IllegalArgumentException("مختصات x برای tap مشخص نشده است.")
                val y = readY() ?: throw IllegalArgumentException("مختصات y برای tap مشخص نشده است.")
                AgentAction.Tap(x = x, y = y, label = label)
            }

            "long_press", "longpress", "hold" -> {
                val x = readX() ?: throw IllegalArgumentException("مختصات x برای long_press مشخص نشده است.")
                val y = readY() ?: throw IllegalArgumentException("مختصات y برای long_press مشخص نشده است.")
                AgentAction.LongPress(x = x, y = y, label = label)
            }

            "swipe", "scroll" -> {
                val x1 = readOptionalInt(obj, "x1", "x")
                    ?: (if (screenWidth > 0) screenWidth / 2 else 500)
                val y1 = readOptionalInt(obj, "y1", "y")
                    ?: (if (screenHeight > 0) (screenHeight * 3) / 4 else 1400)
                val x2 = readOptionalInt(obj, "x2")
                    ?: x1
                val y2 = readOptionalInt(obj, "y2")
                    ?: (if (screenHeight > 0) screenHeight / 4 else 400)
                val duration = obj.optLong("duration_ms", 350L).coerceIn(100L, 2000L)
                AgentAction.Swipe(
                    x1 = if (screenWidth > 0) x1.coerceIn(0, screenWidth) else x1,
                    y1 = if (screenHeight > 0) y1.coerceIn(0, screenHeight) else y1,
                    x2 = if (screenWidth > 0) x2.coerceIn(0, screenWidth) else x2,
                    y2 = if (screenHeight > 0) y2.coerceIn(0, screenHeight) else y2,
                    durationMs = duration
                )
            }

            "type", "input", "text" -> {
                val text = obj.optString("text", "")
                val submit = obj.optBoolean("submit", false)
                AgentAction.Type(text = text, x = readX(), y = readY(), submit = submit)
            }

            "back" -> AgentAction.Back
            "home" -> AgentAction.Home
            "recents", "recent" -> AgentAction.Recents

            "open_app", "launch" -> {
                val app = obj.optString("app", "").ifBlank { obj.optString("package", "") }.trim()
                if (app.isBlank()) throw IllegalArgumentException("نام اپلیکیشن برای open_app مشخص نشده است.")
                AgentAction.OpenApp(appName = app)
            }

            "wait", "sleep" -> {
                val ms = obj.optLong("ms", 1000L).coerceIn(200L, 5000L)
                AgentAction.Wait(ms = ms)
            }

            "done", "finish", "complete" -> {
                val msg = obj.optString("message", "").ifBlank { thought.ifBlank { "انجام شد." } }
                AgentAction.Done(message = msg)
            }

            "fail", "error" -> {
                val reason = obj.optString("reason", "").ifBlank {
                    obj.optString("message", "").ifBlank { thought.ifBlank { "عملیات قابل انجام نبود." } }
                }
                AgentAction.Fail(reason = reason)
            }

            else -> throw IllegalArgumentException("اکشن ناشناخته از مدل: '$actionType'")
        }

        return AgentDecision(thought = thought, action = action)
    }

    internal fun extractJsonObject(raw: String): String? {
        val cleaned = raw.trim()
        val start = cleaned.indexOf('{')
        if (start == -1) return null

        var depth = 0
        var inString = false
        var escape = false
        for (i in start until cleaned.length) {
            val c = cleaned[i]
            if (escape) {
                escape = false
                continue
            }
            if (c == '\\' && inString) {
                escape = true
                continue
            }
            if (c == '"') {
                inString = !inString
                continue
            }
            if (!inString) {
                if (c == '{') depth++
                else if (c == '}') {
                    depth--
                    if (depth == 0) {
                        return cleaned.substring(start, i + 1)
                    }
                }
            }
        }
        return null
    }

    private fun readOptionalInt(obj: JSONObject, vararg keys: String): Int? {
        for (key in keys) {
            if (!obj.has(key) || obj.isNull(key)) continue
            val value = obj.opt(key)
            when (value) {
                is Number -> return value.toInt()
                is String -> value.trim().toDoubleOrNull()?.let { return it.toInt() }
            }
        }
        return null
    }
}
