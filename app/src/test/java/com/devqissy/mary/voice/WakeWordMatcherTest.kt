package com.devqissy.mary.voice

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WakeWordMatcherTest {

    @Test
    fun matchesPersianWakeWordInPartialAndFinalJson() {
        assertTrue(WakeWordMatcher.matchesHypothesisJson("""{"partial":"هی مری"}""", "هی مری"))
        assertTrue(WakeWordMatcher.matchesHypothesisJson("""{"text":"سلام مری"}""", "هی مری"))
        assertTrue(WakeWordMatcher.matchesHypothesisJson("""{"partial":"مری"}""", "هی مری"))
        assertTrue(WakeWordMatcher.matchesHypothesisJson("""{"partial":"هي مري"}""", "هی مری"))
    }

    @Test
    fun ignoresUnknownAndUnrelatedText() {
        assertFalse(WakeWordMatcher.matchesHypothesisJson("""{"partial":"[unk]"}""", "هی مری"))
        assertFalse(WakeWordMatcher.matchesHypothesisJson("""{"text":""}""", "هی مری"))
        assertFalse(WakeWordMatcher.matchesHypothesisJson("""{"text":"امروز هوا خوب است"}""", "هی مری"))
    }

    @Test
    fun buildsGrammarWithUnkFallback() {
        val grammar = WakeWordMatcher.buildGrammarJson("دستیار")
        assertTrue(grammar.contains("دستیار"))
        assertTrue(grammar.contains("[unk]"))
    }
}
