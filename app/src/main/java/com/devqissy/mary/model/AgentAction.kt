package com.devqissy.mary.model

import android.content.Context
import com.devqissy.mary.R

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

    fun describe(context: Context): String = when (this) {
        is Tap -> if (label.isNotBlank()) {
            context.getString(R.string.action_tap_label, label, x, y)
        } else {
            context.getString(R.string.action_tap_xy, x, y)
        }
        is LongPress -> if (label.isNotBlank()) {
            context.getString(R.string.action_long_press_label, label, x, y)
        } else {
            context.getString(R.string.action_long_press_xy, x, y)
        }
        is Swipe -> context.getString(R.string.action_swipe, x1, y1, x2, y2)
        is Type -> context.getString(R.string.action_type, text)
        Back -> context.getString(R.string.action_back)
        Home -> context.getString(R.string.action_home)
        Recents -> context.getString(R.string.action_recents)
        is OpenApp -> context.getString(R.string.action_open_app, appName)
        is Wait -> context.getString(R.string.action_wait, ms)
        is Done -> context.getString(R.string.action_done, message)
        is Fail -> context.getString(R.string.action_fail, reason)
    }

    fun describe(): String = when (this) {
        is Tap -> if (label.isNotBlank()) "Tap \"$label\" ($x, $y)" else "Tap ($x, $y)"
        is LongPress -> if (label.isNotBlank()) "Long-press \"$label\" ($x, $y)" else "Long-press ($x, $y)"
        is Swipe -> "Swipe ($x1, $y1) -> ($x2, $y2)"
        is Type -> "Type \"$text\""
        Back -> "Navigate Back"
        Home -> "Go to Home"
        Recents -> "Recent Apps"
        is OpenApp -> "Open \"$appName\""
        is Wait -> "Wait (${ms}ms)"
        is Done -> "Done: $message"
        is Fail -> "Failed: $reason"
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
    val statusText: String = "",
    val logs: List<AgentStepLog> = emptyList(),
    val lastResult: String? = null
)
