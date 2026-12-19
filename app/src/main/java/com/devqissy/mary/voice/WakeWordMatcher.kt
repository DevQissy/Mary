package com.devqissy.mary.voice

import org.json.JSONArray
import org.json.JSONObject

object WakeWordMatcher {

    fun normalize(text: String): String {
        return text
            .replace('ي', 'ی')
            .replace('ك', 'ک')
            .replace('\u200c', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()
            .lowercase()
    }

    fun targetPhrases(configuredPhrase: String): List<String> {
        val base = normalize(configuredPhrase).ifBlank { "هی مری" }
        val phrases = linkedSetOf(base)

        if (base.contains("مری")) {
            phrases += "هی مری"
            phrases += "مری"
            phrases += "سلام مری"
            phrases += "ماری"
            phrases += "هی ماری"
        }
        return phrases.toList()
    }

    fun buildGrammarJson(configuredPhrase: String): String {
        val arr = JSONArray()
        targetPhrases(configuredPhrase).forEach { arr.put(it) }
        arr.put("[unk]")
        return arr.toString()
    }

    fun matchesHypothesisJson(hypothesisJson: String?, configuredPhrase: String): Boolean {
        if (hypothesisJson.isNullOrBlank()) return false
        val spoken = runCatching {
            val obj = JSONObject(hypothesisJson)
            obj.optString("partial", "").ifBlank { obj.optString("text", "") }
        }.getOrDefault("")
        return matchesText(spoken, configuredPhrase)
    }

    fun matchesText(spokenText: String, configuredPhrase: String): Boolean {
        val normalized = normalize(spokenText)
        if (normalized.isBlank() || normalized == "[unk]") return false
        val targets = targetPhrases(configuredPhrase)
        return targets.any { target ->
            normalized == target ||
                normalized.endsWith(" $target") ||
                normalized.startsWith("$target ") ||
                normalized.contains(" $target ")
        }
    }
}
