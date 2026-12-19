package com.devqissy.mary.agent

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.util.Log
import com.devqissy.mary.R
import com.devqissy.mary.data.SettingsStore
import com.devqissy.mary.llm.LlmClient
import com.devqissy.mary.llm.RateLimitException
import com.devqissy.mary.model.AgentAction
import com.devqissy.mary.model.AgentState
import com.devqissy.mary.model.AgentStepLog
import com.devqissy.mary.model.ScreenSnapshot
import com.devqissy.mary.service.AgentAccessibilityService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

object AgentController {

    private const val TAG = "Mary"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val llmClient = LlmClient()

    private val _state = MutableStateFlow(AgentState())
    val state: StateFlow<AgentState> = _state.asStateFlow()

    private var activeJob: Job? = null

    fun start(goal: String, context: Context, minimizeOwnApp: Boolean = false) {
        val trimmedGoal = goal.trim()
        if (trimmedGoal.isBlank()) return
        if (activeJob?.isActive == true) return

        val appCtx = context.applicationContext
        val service = AgentAccessibilityService.instance
        if (service == null) {
            _state.update {
                it.copy(
                    isRunning = false,
                    statusText = appCtx.getString(R.string.agent_err_accessibility_off),
                    lastResult = appCtx.getString(R.string.agent_err_accessibility_off_short)
                )
            }
            return
        }

        val config = SettingsStore(appCtx).load()
        if (config.apiKey.isBlank()) {
            _state.update {
                it.copy(
                    isRunning = false,
                    statusText = appCtx.getString(R.string.agent_err_no_api_key),
                    lastResult = appCtx.getString(R.string.agent_err_no_api_key_short)
                )
            }
            return
        }

        val overlay = service.overlayController

        _state.value = AgentState(
            isRunning = true,
            goal = trimmedGoal,
            statusText = appCtx.getString(R.string.agent_status_starting),
            logs = emptyList(),
            lastResult = null
        )

        activeJob = scope.launch {
            val history = mutableListOf<String>()
            val guard = ActionGuard()
            var consecutiveBlocks = 0

            overlay?.showCursor("")
            overlay?.setAgentRunning(true, "")

            try {
                if (minimizeOwnApp) {
                    delay(400L)
                }

                var currentSnapshot = service.captureScreen(includeScreenshot = config.sendScreenshot)
                var completed = false

                for (step in 1..config.maxSteps) {
                    ensureActive()

                    _state.update { it.copy(statusText = appCtx.getString(R.string.agent_status_thinking, step)) }
                    overlay?.setThinking(true)

                    val decision = requestWithRetry(appCtx, config, trimmedGoal, currentSnapshot, history)
                    ensureActive()

                    val action = decision.action
                    val actionSummary = action.describe(appCtx)
                    val thought = decision.thought.trim()
                    val logThought = thought.ifBlank { actionSummary }

                    val blockReason = guard.checkBeforeExecution(action, currentSnapshot)
                    if (blockReason != null) {
                        consecutiveBlocks++
                        Log.w(TAG, "Step $step blocked: $blockReason")
                        history += "Step $step: $blockReason"
                        appendLog(
                            step = step,
                            thought = appCtx.getString(R.string.agent_blocked_thought),
                            actionSummary = actionSummary
                        )
                        if (consecutiveBlocks >= 2) {
                            finishRun(appCtx.getString(R.string.agent_blocked_finish), overlay)
                            completed = true
                            break
                        }
                        delay(400L)
                        currentSnapshot = service.captureScreen(includeScreenshot = config.sendScreenshot)
                        continue
                    }
                    consecutiveBlocks = 0

                    Log.d(TAG, "Step $step: $actionSummary | $logThought")
                    appendLog(step, logThought, actionSummary)
                    _state.update { it.copy(statusText = logThought) }
                    overlay?.setThinking(false, thought)

                    if (action is AgentAction.Done) {
                        finishRun(action.message, overlay)
                        completed = true
                        break
                    }
                    if (action is AgentAction.Fail) {
                        finishRun(
                            appCtx.getString(R.string.agent_stopped_with_reason, action.reason),
                            overlay,
                            isError = true
                        )
                        completed = true
                        break
                    }

                    val isSubmission = guard.isSubmissionAction(action, currentSnapshot)
                    val succeeded = executeAction(action, thought, service, overlay)

                    val settledSnapshot = waitForUiSettle(
                        service = service,
                        includeScreenshot = config.sendScreenshot,
                        action = action,
                        isSubmission = isSubmission
                    )

                    val outcomeLine = guard.recordExecuted(
                        action = action,
                        before = currentSnapshot,
                        after = settledSnapshot,
                        succeeded = succeeded
                    )
                    history += "Step $step: $outcomeLine"
                    if (!succeeded && action is AgentAction.OpenApp) {
                        appendLog(
                            step = step,
                            thought = appCtx.getString(R.string.agent_app_not_found, action.appName),
                            actionSummary = appCtx.getString(R.string.agent_app_open_error),
                            isError = true
                        )
                    }

                    currentSnapshot = settledSnapshot
                }

                if (!completed) {
                    finishRun(
                        appCtx.getString(R.string.agent_max_steps_reached, config.maxSteps),
                        overlay,
                        isError = true
                    )
                }
            } catch (_: CancellationException) {
                val stoppedMsg = appCtx.getString(R.string.agent_stopped_by_user)
                _state.update {
                    it.copy(
                        isRunning = false,
                        statusText = stoppedMsg,
                        lastResult = stoppedMsg
                    )
                }
                overlay?.setAgentRunning(false, "")
                overlay?.hideCursor()
            } catch (e: Exception) {
                Log.e(TAG, "Agent run failed: ${e.message}", e)
                val msg = e.message ?: appCtx.getString(R.string.agent_unexpected_error)
                appendLog(
                    step = _state.value.logs.size + 1,
                    thought = msg,
                    actionSummary = appCtx.getString(R.string.agent_error_label),
                    isError = true
                )
                finishRun(msg, overlay, isError = true)
            }
        }
    }

    fun stop(context: Context? = null) {
        activeJob?.cancel()
        activeJob = null
        val overlay = AgentAccessibilityService.instance?.overlayController
        overlay?.setAgentRunning(false, "")
        overlay?.hideCursor()
        val stoppedText = context?.getString(R.string.agent_stopped) ?: "Stopped."
        _state.update {
            if (it.isRunning) {
                it.copy(
                    isRunning = false,
                    statusText = stoppedText,
                    lastResult = stoppedText
                )
            } else {
                it
            }
        }
    }

    fun clearLogs(context: Context? = null) {
        if (_state.value.isRunning) return
        val readyText = context?.getString(R.string.agent_status_ready) ?: ""
        _state.update { it.copy(logs = emptyList(), lastResult = null, statusText = readyText) }
    }

    private suspend fun executeAction(
        action: AgentAction,
        caption: String,
        service: AgentAccessibilityService,
        overlay: com.devqissy.mary.overlay.CursorOverlayController?
    ): Boolean = when (action) {
        is AgentAction.Tap -> {
            overlay?.moveCursorAndRipple(action.x, action.y, caption)
            service.performTap(action.x, action.y)
        }

        is AgentAction.LongPress -> {
            overlay?.moveCursorAndRipple(action.x, action.y, caption)
            service.performLongPress(action.x, action.y)
        }

        is AgentAction.Swipe -> {
            var ok = false
            coroutineScope {
                val visual = async {
                    overlay?.animateSwipeGesture(
                        action.x1,
                        action.y1,
                        action.x2,
                        action.y2,
                        action.durationMs,
                        caption
                    )
                }
                val gesture = async {
                    delay(220L)
                    service.performSwipe(
                        action.x1,
                        action.y1,
                        action.x2,
                        action.y2,
                        action.durationMs
                    )
                }
                visual.await()
                ok = gesture.await()
            }
            ok
        }

        is AgentAction.Type -> {
            if (action.x != null && action.y != null) {
                overlay?.moveCursorAndRipple(action.x, action.y, caption)
            }
            service.performType(action.text, action.x, action.y, action.submit)
        }

        AgentAction.Back -> service.performGlobal(AccessibilityService.GLOBAL_ACTION_BACK)
        AgentAction.Home -> service.performGlobal(AccessibilityService.GLOBAL_ACTION_HOME)
        AgentAction.Recents -> service.performGlobal(AccessibilityService.GLOBAL_ACTION_RECENTS)
        is AgentAction.OpenApp -> service.openApp(action.appName)
        is AgentAction.Wait -> {
            delay(action.ms)
            true
        }

        is AgentAction.Done, is AgentAction.Fail -> true
    }

    private suspend fun waitForUiSettle(
        service: AgentAccessibilityService,
        includeScreenshot: Boolean,
        action: AgentAction,
        isSubmission: Boolean
    ): ScreenSnapshot {
        val initialDelay = when {
            isSubmission -> 1600L
            action is AgentAction.OpenApp -> 1500L
            action is AgentAction.Wait -> 200L
            action is AgentAction.Type -> 850L
            else -> 1000L
        }
        delay(initialDelay)

        var snapshot = service.captureScreen(includeScreenshot = includeScreenshot)
        if (isSubmission && snapshot.hasPendingSubmissionIndicator()) {
            delay(1300L)
            snapshot = service.captureScreen(includeScreenshot = includeScreenshot)
        }
        return snapshot
    }

    private suspend fun requestWithRetry(
        context: Context,
        config: com.devqissy.mary.model.ApiConfig,
        goal: String,
        snapshot: ScreenSnapshot,
        history: List<String>
    ) = try {
        llmClient.requestNextAction(config, goal, snapshot, history)
    } catch (_: RateLimitException) {
        updateStatus(
            context.getString(R.string.agent_rate_limit_retry),
            AgentAccessibilityService.instance?.overlayController
        )
        delay(4000L)
        llmClient.requestNextAction(config, goal, snapshot, history)
    }

    private suspend fun finishRun(
        message: String,
        overlay: com.devqissy.mary.overlay.CursorOverlayController?,
        isError: Boolean = false
    ) {
        _state.update {
            it.copy(
                isRunning = false,
                statusText = message,
                lastResult = message
            )
        }
        overlay?.setThinking(false, message)
        overlay?.setAgentRunning(false, message)
        delay(if (isError) 3000L else 1800L)
        overlay?.setThinking(false, "")
        delay(200L)
        overlay?.hideCursor()
    }

    private fun updateStatus(
        status: String,
        overlay: com.devqissy.mary.overlay.CursorOverlayController?,
        thinking: Boolean = false
    ) {
        _state.update { it.copy(statusText = status) }
        overlay?.setThinking(thinking, status)
    }

    private fun appendLog(step: Int, thought: String, actionSummary: String, isError: Boolean = false) {
        val entry = AgentStepLog(
            step = step,
            thought = thought,
            actionSummary = actionSummary,
            isError = isError
        )
        _state.update { it.copy(logs = it.logs + entry) }
    }
}
