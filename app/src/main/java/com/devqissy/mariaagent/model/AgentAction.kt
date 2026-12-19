package com.devqissy.mariaagent.model

sealed interface AgentAction {
    data class Tap(val x: Int, val y: Int, val label: String = "") : AgentAction
    data class LongPress(val x: Int, val y: Int, val label: String = "") : AgentAction
    data class Swipe(
        val x1: Int,
        val y1: Int,
        val x2: Int,
        val y2: Int,
        val durationMs: Long = 350L
    ) : AgentAction
    data class Type(
        val text: String,
        val x: Int? = null,
        val y: Int? = null,
        val submit: Boolean = false
    ) : AgentAction
    data object Back : AgentAction
    data object Home : AgentAction
    data object Recents : AgentAction
    data class OpenApp(val appName: String) : AgentAction
    data class Wait(val ms: Long = 1000L) : AgentAction
    data class Done(val message: String) : AgentAction
    data class Fail(val reason: String) : AgentAction

    fun describe(): String = when (this) {
        is Tap -> if (label.isNotBlank()) "کلیک روی «$label» ($x, $y)" else "کلیک ($x, $y)"
        is LongPress -> if (label.isNotBlank()) "نگه‌داشتن روی «$label» ($x, $y)" else "نگه‌داشتن ($x, $y)"
        is Swipe -> "کشیدن از ($x1, $y1) به ($x2, $y2)"
        is Type -> "تایپ «$text»"
        Back -> "دکمه بازگشت"
        Home -> "رفتن به صفحه اصلی"
        Recents -> "برنامه‌های اخیر"
        is OpenApp -> "باز کردن «$appName»"
        is Wait -> "صبر (${ms}ms)"
        is Done -> "پایان: $message"
        is Fail -> "توقف با خطا: $reason"
    }
}

data class AgentDecision(
    val thought: String,
    val action: AgentAction
)

data class AgentStepLog(
    val step: Int,
    val thought: String,
    val actionSummary: String,
    val timestamp: Long = System.currentTimeMillis(),
    val isError: Boolean = false
)

data class AgentState(
    val isRunning: Boolean = false,
    val goal: String = "",
    val statusText: String = "آماده دریافت دستور",
    val logs: List<AgentStepLog> = emptyList(),
    val lastResult: String? = null
)
