package com.devqissy.mary.agent

import com.devqissy.mary.model.AgentAction
import com.devqissy.mary.model.ScreenSnapshot
import com.devqissy.mary.model.UiNode
import kotlin.math.abs

class ActionGuard {

    private val completedTypes = mutableListOf<String>()
    private var hasPendingTypedText = false
    private var lastTypedText: String? = null
    private var lastSubmissionCount = 0
    private var lastTapX: Int? = null
    private var lastTapY: Int? = null
    private var lastScreenFingerprint: String? = null
    private var identicalTapCount = 0

    fun isSubmissionAction(action: AgentAction, snapshot: ScreenSnapshot): Boolean {
        return when (action) {
            is AgentAction.Type -> action.submit
            is AgentAction.Tap -> {
                val label = action.label.lowercase()
                val node = findNodeAt(snapshot, action.x, action.y)
                val nodeText = "${node?.text.orEmpty()} ${node?.contentDesc.orEmpty()} ${node?.resourceId.orEmpty()}".lowercase()
                val combined = "$label $nodeText"
                SUBMISSION_KEYWORDS.any { combined.contains(it) }
            }
            else -> false
        }
    }

    fun checkBeforeExecution(action: AgentAction, snapshot: ScreenSnapshot): String? {
        when (action) {
            is AgentAction.Type -> {
                val normalized = action.text.trim()
                if (normalized.isNotEmpty() && normalized in completedTypes) {
                    return "BLOCKED DUPLICATE: You already typed '$normalized' in an earlier step" +
                        if (lastSubmissionCount > 0) {
                            " and already submitted it. Do NOT post or send duplicate comments/messages. Check if the task is already finished and return 'done'."
                        } else {
                            ". Do NOT type the same text again; inspect the screen and either submit once or return 'done'."
                        }
                }
            }

            is AgentAction.Tap -> {
                val isSubmit = isSubmissionAction(action, snapshot)
                if (isSubmit && lastSubmissionCount > 0 && !hasPendingTypedText) {
                    return "BLOCKED DUPLICATE: You already submitted/sent the text in an earlier step and no new text was typed since. Do NOT click Send/Post again; wait if still posting or return 'done'."
                }

                val fp = snapshot.fingerprint()
                val sameSpot = lastTapX != null && lastTapY != null &&
                    abs(action.x - lastTapX!!) <= 36 && abs(action.y - lastTapY!!) <= 36
                if (sameSpot && fp == lastScreenFingerprint && identicalTapCount >= 2) {
                    return "BLOCKED LOOP: Tapping (${action.x}, ${action.y}) did not change the screen after repeated tries. Try a different element, scroll, or finish."
                }
            }

            else -> Unit
        }
        return null
    }

    fun recordExecuted(
        action: AgentAction,
        before: ScreenSnapshot,
        after: ScreenSnapshot,
        succeeded: Boolean
    ): String {
        val transition = describeTransition(before, after, action)

        when (action) {
            is AgentAction.Type -> {
                val normalized = action.text.trim()
                if (succeeded && normalized.isNotEmpty()) {
                    completedTypes += normalized
                    lastTypedText = normalized
                    if (action.submit) {
                        hasPendingTypedText = false
                        lastSubmissionCount++
                    } else {
                        hasPendingTypedText = true
                    }
                }
                resetTapRepeat()
            }

            is AgentAction.Tap -> {
                val isSubmit = isSubmissionAction(action, before)
                if (succeeded && isSubmit && hasPendingTypedText) {
                    hasPendingTypedText = false
                    lastSubmissionCount++
                }
                val beforeFp = before.fingerprint()
                val sameSpot = lastTapX != null && lastTapY != null &&
                    abs(action.x - lastTapX!!) <= 36 && abs(action.y - lastTapY!!) <= 36
                if (sameSpot && beforeFp == lastScreenFingerprint) {
                    identicalTapCount++
                } else {
                    identicalTapCount = 1
                }
                lastTapX = action.x
                lastTapY = action.y
                lastScreenFingerprint = beforeFp
            }

            else -> resetTapRepeat()
        }

        val outcome = if (succeeded) "OK" else "FAILED"
        val details = formatActionForHistory(action, before)
        return "$details -> $outcome ($transition)"
    }

    private fun describeTransition(
        before: ScreenSnapshot,
        after: ScreenSnapshot,
        action: AgentAction
    ): String {
        if (before.packageName != after.packageName && after.packageName.isNotBlank()) {
            return "switched to ${after.packageName}"
        }

        val typed = lastTypedText ?: (action as? AgentAction.Type)?.text?.trim()
        val wasSubmission = isSubmissionAction(action, before)

        if (wasSubmission) {
            val hadNonEmptyEditable = before.nodes.any { it.editable && !it.showingHint && it.text.isNotBlank() }
            val nowAllEditablesEmpty = after.nodes.filter { it.editable }.let { editables ->
                editables.isNotEmpty() && editables.all { it.showingHint || it.text.isBlank() }
            }
            val postedTextVisible = !typed.isNullOrBlank() && after.nodes.any {
                !it.editable && it.text.contains(typed, ignoreCase = true)
            }
            if (postedTextVisible) {
                return "submitted text '$typed' is now visible on screen — CONFIRMED SENT"
            }
            if (hadNonEmptyEditable && nowAllEditablesEmpty) {
                return "input field cleared after submit — CONFIRMED SENT, do NOT send again"
            }
            if (after.hasPendingSubmissionIndicator()) {
                return "submission in progress (Posting/Sending indicator visible)"
            }
        }

        if (action is AgentAction.Tap) {
            val beforeNode = findNodeAt(before, action.x, action.y)
            val afterNode = findNodeAt(after, action.x, action.y)
            if (beforeNode != null && afterNode != null) {
                if (!beforeNode.selected && afterNode.selected) return "element became selected"
                if (beforeNode.selected && !afterNode.selected) return "element became unselected"
                if (!beforeNode.checked && afterNode.checked) return "element became checked"
                if (beforeNode.contentDesc != afterNode.contentDesc && afterNode.contentDesc.isNotBlank()) {
                    return "element desc changed to '${afterNode.contentDesc}'"
                }
            }
        }

        return if (before.fingerprint() == after.fingerprint()) {
            "screen unchanged"
        } else {
            "screen updated"
        }
    }

    private fun formatActionForHistory(action: AgentAction, snapshot: ScreenSnapshot): String = when (action) {
        is AgentAction.Tap -> {
            val target = action.label.ifBlank {
                findNodeAt(snapshot, action.x, action.y)?.let { it.text.ifBlank { it.contentDesc } }.orEmpty()
            }
            if (target.isNotBlank()) "TAP \"$target\" (${action.x},${action.y})" else "TAP (${action.x},${action.y})"
        }
        is AgentAction.LongPress -> "LONG_PRESS (${action.x},${action.y})"
        is AgentAction.Swipe -> "SWIPE (${action.x1},${action.y1})->(${action.x2},${action.y2})"
        is AgentAction.Type -> "TYPE \"${action.text}\" submit=${action.submit}"
        AgentAction.Back -> "BACK"
        AgentAction.Home -> "HOME"
        AgentAction.Recents -> "RECENTS"
        is AgentAction.OpenApp -> "OPEN_APP \"${action.appName}\""
        is AgentAction.Wait -> "WAIT ${action.ms}ms"
        is AgentAction.Done -> "DONE \"${action.message}\""
        is AgentAction.Fail -> "FAIL \"${action.reason}\""
    }

    private fun findNodeAt(snapshot: ScreenSnapshot, x: Int, y: Int): UiNode? {
        return snapshot.nodes
            .filter { x in it.left..it.right && y in it.top..it.bottom }
            .minByOrNull { (it.right - it.left).toLong() * (it.bottom - it.top).toLong() }
    }

    private fun resetTapRepeat() {
        lastTapX = null
        lastTapY = null
        lastScreenFingerprint = null
        identicalTapCount = 0
    }

    companion object {
        private val SUBMISSION_KEYWORDS = listOf(
            "post", "send", "submit", "publish", "reply", "comment_post", "send_button",
            "ارسال", "ثبت", "انتشار", "پست کردن"
        )
    }
}
