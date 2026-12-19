package com.devqissy.mariaagent.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.math.abs

class CursorOverlayController(
    private val context: Context,
    private val onRunCommand: (String) -> Unit,
    private val onStopRequested: () -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val density = context.resources.displayMetrics.density

    private var cursorView: CursorView? = null
    private var dockView: LinearLayout? = null
    private var dockParams: WindowManager.LayoutParams? = null
    private var dockStatusDot: View? = null
    private var dockLabel: TextView? = null
    private var dockStopBtn: TextView? = null

    private var promptPanel: LinearLayout? = null
    private var promptInput: EditText? = null

    private var isRunning = false
    private var showWhenIdle = true

    fun attach(showFloatingDock: Boolean) {
        showWhenIdle = showFloatingDock
        runOnMain {
            attachCursorLayer()
            if (showWhenIdle || isRunning) {
                attachDockLayer()
            }
        }
    }

    fun setFloatingDockEnabled(enabled: Boolean) {
        showWhenIdle = enabled
        runOnMain {
            if (enabled || isRunning) {
                attachDockLayer()
            } else {
                detachPromptPanel()
                detachDockLayer()
            }
        }
    }

    fun detach() {
        runOnMain {
            detachPromptPanel()
            detachDockLayer()
            cursorView?.let { view ->
                view.hide()
                runCatching { windowManager.removeViewImmediate(view) }
            }
            cursorView = null
        }
    }

    fun showCursor(status: String = "آماده") {
        runOnMain {
            attachCursorLayer()
            val dm = context.resources.displayMetrics
            cursorView?.show(dm.widthPixels / 2f, dm.heightPixels / 2f, status)
        }
    }

    fun hideCursor() {
        runOnMain {
            cursorView?.hide()
        }
    }

    fun setAgentRunning(running: Boolean, status: String) {
        isRunning = running
        runOnMain {
            if (running) {
                detachPromptPanel()
                attachDockLayer()
            } else if (!showWhenIdle) {
                detachDockLayer()
            }
            updateDockAppearance(running, status)
            cursorView?.setLabel(status)
        }
    }

    fun setThinking(thinking: Boolean, status: String? = null) {
        runOnMain {
            cursorView?.setThinking(thinking)
            if (status != null) {
                cursorView?.setLabel(status)
                dockLabel?.text = status.take(22)
            }
        }
    }

    suspend fun moveCursorAndRipple(x: Int, y: Int, label: String) {
        suspendCancellableCoroutine { cont ->
            runOnMain {
                val view = cursorView
                if (view == null) {
                    if (cont.isActive) cont.resume(Unit)
                    return@runOnMain
                }
                view.setThinking(false)
                view.setLabel(label)
                view.animateMoveTo(x.toFloat(), y.toFloat()) {
                    view.playClickRipple(x.toFloat(), y.toFloat())
                    if (cont.isActive) cont.resume(Unit)
                }
            }
        }
    }

    suspend fun animateSwipeGesture(x1: Int, y1: Int, x2: Int, y2: Int, durationMs: Long, label: String) {
        suspendCancellableCoroutine { cont ->
            runOnMain {
                val view = cursorView
                if (view == null) {
                    if (cont.isActive) cont.resume(Unit)
                    return@runOnMain
                }
                view.setThinking(false)
                view.setLabel(label)
                view.animateMoveTo(x1.toFloat(), y1.toFloat()) {
                    view.animateSwipe(
                        x1 = x1.toFloat(),
                        y1 = y1.toFloat(),
                        x2 = x2.toFloat(),
                        y2 = y2.toFloat(),
                        durationMs = durationMs
                    ) {
                        if (cont.isActive) cont.resume(Unit)
                    }
                }
            }
        }
    }

    private fun attachCursorLayer() {
        if (cursorView != null) return
        val view = CursorView(context)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        runCatching {
            windowManager.addView(view, params)
            cursorView = view
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachDockLayer() {
        if (dockView != null) return

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(24).toFloat()
                setColor(Color.argb(235, 15, 23, 42))
                setStroke(dp(1), Color.argb(200, 56, 189, 248))
            }
            elevation = dp(6).toFloat()
        }

        val dot = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(9), dp(9)).apply {
                marginEnd = dp(8)
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.rgb(34, 197, 94))
            }
        }

        val label = TextView(context).apply {
            text = "ماریا"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }

        val stopBtn = TextView(context).apply {
            text = "توقف"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setPadding(dp(10), dp(4), dp(10), dp(4))
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = dp(8)
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(14).toFloat()
                setColor(Color.rgb(220, 38, 38))
            }
            setOnClickListener { onStopRequested() }
        }

        container.addView(dot)
        container.addView(label)
        container.addView(stopBtn)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(12)
            y = dp(90)
        }

        var downX = 0
        var downY = 0
        var touchX = 0f
        var touchY = 0f
        var dragging = false

        container.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = params.x
                    downY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    dragging = false
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > dp(4) || abs(dy) > dp(4)) {
                        dragging = true
                        params.x = downX + dx
                        params.y = downY + dy
                        runCatching { windowManager.updateViewLayout(container, params) }
                    }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    if (!dragging && !isRunning) {
                        togglePromptPanel()
                    }
                    true
                }

                else -> false
            }
        }

        runCatching {
            windowManager.addView(container, params)
            dockView = container
            dockParams = params
            dockStatusDot = dot
            dockLabel = label
            dockStopBtn = stopBtn
            updateDockAppearance(isRunning, if (isRunning) "در حال اجرا..." else "ماریا")
        }
    }

    private fun updateDockAppearance(running: Boolean, status: String) {
        val dotBg = dockStatusDot?.background as? GradientDrawable
        dotBg?.setColor(if (running) Color.rgb(56, 189, 248) else Color.rgb(34, 197, 94))
        dockLabel?.text = if (running) status.take(20) else "ماریا"
        dockStopBtn?.visibility = if (running) View.VISIBLE else View.GONE
    }

    private fun togglePromptPanel() {
        if (promptPanel != null) {
            detachPromptPanel()
            return
        }
        attachPromptPanel()
    }

    private fun attachPromptPanel() {
        if (promptPanel != null) return

        val panel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(18).toFloat()
                setColor(Color.argb(245, 15, 23, 42))
                setStroke(dp(1), Color.argb(200, 56, 189, 248))
            }
            elevation = dp(10).toFloat()
        }

        val title = TextView(context).apply {
            text = "دستور به ایجنت ماریا"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        }

        val input = EditText(context).apply {
            hint = "مثلا: تنظیمات رو باز کن..."
            setTextColor(Color.WHITE)
            setHintTextColor(Color.argb(150, 203, 213, 225))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            imeOptions = EditorInfo.IME_ACTION_GO
            maxLines = 3
            setPadding(dp(10), dp(10), dp(10), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(10)
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(10).toFloat()
                setColor(Color.argb(220, 30, 41, 59))
            }
        }

        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(10)
            }
        }

        val cancelBtn = TextView(context).apply {
            text = "بستن"
            setTextColor(Color.rgb(203, 213, 225))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(dp(14), dp(8), dp(14), dp(8))
            setOnClickListener { detachPromptPanel() }
        }

        val runBtn = TextView(context).apply {
            text = "اجرا"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(dp(18), dp(8), dp(18), dp(8))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(12).toFloat()
                setColor(Color.rgb(37, 99, 235))
            }
            setOnClickListener {
                val cmd = input.text?.toString()?.trim().orEmpty()
                if (cmd.isNotBlank()) {
                    detachPromptPanel()
                    onRunCommand(cmd)
                }
            }
        }

        row.addView(cancelBtn)
        row.addView(runBtn)
        panel.addView(title)
        panel.addView(input)
        panel.addView(row)

        val panelWidth = (context.resources.displayMetrics.widthPixels * 0.86f).toInt()
        val params = WindowManager.LayoutParams(
            panelWidth,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_DIM_BEHIND,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(120)
            dimAmount = 0.35f
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
        }

        runCatching {
            windowManager.addView(panel, params)
            promptPanel = panel
            promptInput = input
            input.requestFocus()
        }
    }

    private fun detachPromptPanel() {
        promptPanel?.let { panel ->
            runCatching { windowManager.removeViewImmediate(panel) }
        }
        promptPanel = null
        promptInput = null
    }

    private fun detachDockLayer() {
        dockView?.let { view ->
            runCatching { windowManager.removeViewImmediate(view) }
        }
        dockView = null
        dockParams = null
        dockStatusDot = null
        dockLabel = null
        dockStopBtn = null
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    private fun dp(value: Int): Int = (value * density).toInt()
}
