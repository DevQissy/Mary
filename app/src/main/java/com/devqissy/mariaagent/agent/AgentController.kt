package com.devqissy.mariaagent.agent

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.util.Log
import com.devqissy.mariaagent.data.SettingsStore
import com.devqissy.mariaagent.llm.LlmClient
import com.devqissy.mariaagent.llm.RateLimitException
import com.devqissy.mariaagent.model.AgentAction
import com.devqissy.mariaagent.model.AgentState
import com.devqissy.mariaagent.model.AgentStepLog
import com.devqissy.mariaagent.service.AgentAccessibilityService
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

    private const val TAG = "MariaAgent"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val llmClient = LlmClient()

    private val _state = MutableStateFlow(AgentState())
    val state: StateFlow<AgentState> = _state.asStateFlow()

    private var activeJob: Job? = null

    fun start(goal: String, context: Context, minimizeOwnApp: Boolean = false) {
        val trimmedGoal = goal.trim()
        if (trimmedGoal.isBlank()) return
        if (activeJob?.isActive == true) return

        val service = AgentAccessibilityService.instance
        if (service == null) {
            _state.update {
                it.copy(
                    isRunning = false,
                    statusText = "ابتدا سرویس دسترسی‌پذیری ماریا را فعال کنید.",
                    lastResult = "سرویس دسترسی‌پذیری غیرفعال است."
                )
            }
            return
        }

        val config = SettingsStore(context).load()
        if (config.apiKey.isBlank()) {
            _state.update {
                it.copy(
                    isRunning = false,
                    statusText = "کلید API در بخش تنظیمات وارد نشده است.",
                    lastResult = "کلید API تنظیم نشده است."
                )
            }
            return
        }

        val overlay = service.overlayController

        _state.value = AgentState(
            isRunning = true,
            goal = trimmedGoal,
            statusText = "شروع اجرای دستور...",
            logs = emptyList(),
            lastResult = null
        )

        activeJob = scope.launch {
            val history = mutableListOf<String>()
            overlay?.showCursor("")
            overlay?.setAgentRunning(true, "")

            try {
                if (minimizeOwnApp) {
                    delay(350L)
                }

                var completed = false
                for (step in 1..config.maxSteps) {
                    ensureActive()

                    _state.update { it.copy(statusText = "مرحله $step: خواندن صفحه...") }
                    val snapshot = service.captureScreen(includeScreenshot = config.sendScreenshot)

                    _state.update { it.copy(statusText = "مرحله $step: تصمیم‌گیری مدل...") }
                    overlay?.setThinking(true)

                    val decision = requestWithRetry(config, trimmedGoal, snapshot, history)
                    ensureActive()

                    val actionSummary = decision.action.describe()
                    val thought = decision.thought.trim()
                    val logThought = thought.ifBlank { actionSummary }
                    Log.d(TAG, "Step $step: $actionSummary | $logThought")
                    appendLog(step, logThought, actionSummary)
                    history += "Step $step: $actionSummary (thought: $logThought)"

                    _state.update { it.copy(statusText = logThought) }
                    overlay?.setThinking(false, thought)

                    when (val action = decision.action) {
                        is AgentAction.Tap -> {
                            overlay?.moveCursorAndRipple(action.x, action.y, thought)
                            service.performTap(action.x, action.y)
                            delay(850L)
                        }

                        is AgentAction.LongPress -> {
                            overlay?.moveCursorAndRipple(action.x, action.y, thought)
                            service.performLongPress(action.x, action.y)
                            delay(850L)
                        }

                        is AgentAction.Swipe -> {
                            coroutineScope {
                                val visual = async {
                                    overlay?.animateSwipeGesture(
                                        action.x1,
                                        action.y1,
                                        action.x2,
                                        action.y2,
                                        action.durationMs,
                                        thought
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
                                gesture.await()
                            }
                            delay(800L)
                        }

                        is AgentAction.Type -> {
                            if (action.x != null && action.y != null) {
                                overlay?.moveCursorAndRipple(action.x, action.y, thought)
                            }
                            val ok = service.performType(action.text, action.x, action.y, action.submit)
                            if (!ok) {
                                history += "Note: typing failed because no editable field was focused."
                            }
                            delay(750L)
                        }

                        AgentAction.Back -> {
                            service.performGlobal(AccessibilityService.GLOBAL_ACTION_BACK)
                            delay(750L)
                        }

                        AgentAction.Home -> {
                            service.performGlobal(AccessibilityService.GLOBAL_ACTION_HOME)
                            delay(850L)
                        }

                        AgentAction.Recents -> {
                            service.performGlobal(AccessibilityService.GLOBAL_ACTION_RECENTS)
                            delay(850L)
                        }

                        is AgentAction.OpenApp -> {
                            val opened = service.openApp(action.appName)
                            if (!opened) {
                                history += "Note: could not find installed app matching '${action.appName}'."
                                appendLog(
                                    step = step,
                                    thought = "برنامه «${action.appName}» پیدا نشد.",
                                    actionSummary = "خطا در باز کردن برنامه",
                                    isError = true
                                )
                            }
                            delay(1300L)
                        }

                        is AgentAction.Wait -> {
                            delay(action.ms)
                        }

                        is AgentAction.Done -> {
                            finishRun(action.message, overlay)
                            completed = true
                            break
                        }

                        is AgentAction.Fail -> {
                            finishRun("متوقف شد: ${action.reason}", overlay, isError = true)
                            completed = true
                            break
                        }
                    }
                }

                if (!completed) {
                    finishRun(
                        "به سقف ${config.maxSteps} مرحله رسید و متوقف شد.",
                        overlay,
                        isError = true
                    )
                }
            } catch (_: CancellationException) {
                _state.update {
                    it.copy(
                        isRunning = false,
                        statusText = "توسط کاربر متوقف شد.",
                        lastResult = "اجرا توسط کاربر متوقف شد."
                    )
                }
                overlay?.setAgentRunning(false, "متوقف شد")
                overlay?.hideCursor()
            } catch (e: Exception) {
                Log.e(TAG, "Agent run failed: ${e.message}", e)
                val msg = e.message ?: "خطای غیرمنتظره در اجرای ایجنت."
                appendLog(
                    step = _state.value.logs.size + 1,
                    thought = msg,
                    actionSummary = "خطا",
                    isError = true
                )
                finishRun(msg, overlay, isError = true)
            }
        }
    }

    fun stop() {
        activeJob?.cancel()
        activeJob = null
        val overlay = AgentAccessibilityService.instance?.overlayController
        overlay?.setAgentRunning(false, "متوقف شد")
        overlay?.hideCursor()
        _state.update {
            if (it.isRunning) {
                it.copy(
                    isRunning = false,
                    statusText = "متوقف شد.",
                    lastResult = "اجرا متوقف شد."
                )
            } else {
                it
            }
        }
    }

    fun clearLogs() {
        if (_state.value.isRunning) return
        _state.update { it.copy(logs = emptyList(), lastResult = null, statusText = "آماده دریافت دستور") }
    }

    private suspend fun requestWithRetry(
        config: com.devqissy.mariaagent.model.ApiConfig,
        goal: String,
        snapshot: com.devqissy.mariaagent.model.ScreenSnapshot,
        history: List<String>
    ) = try {
        llmClient.requestNextAction(config, goal, snapshot, history)
    } catch (_: RateLimitException) {
        updateStatus("محدودیت نرخ API، تلاش مجدد تا ۴ ثانیه...", AgentAccessibilityService.instance?.overlayController)
        delay(4000L)
        llmClient.requestNextAction(config, goal, snapshot, history)
    }

    private suspend fun finishRun(
        message: String,
        overlay: com.devqissy.mariaagent.overlay.CursorOverlayController?,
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
        overlay: com.devqissy.mariaagent.overlay.CursorOverlayController?,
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
