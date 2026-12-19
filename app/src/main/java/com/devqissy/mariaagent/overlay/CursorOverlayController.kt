package com.devqissy.mariaagent.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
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
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.devqissy.mariaagent.R
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.roundToInt

class CursorOverlayController(
    private val context: Context,
    private val onRunCommand: (String) -> Unit,
    private val onVoiceRequested: () -> Unit,
    private val onStopRequested: () -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val density = context.resources.displayMetrics.density

    private var cursorView: CursorView? = null

    private var idleOverlay: LinearLayout? = null
    private var idleParams: WindowManager.LayoutParams? = null
    private var idleCapsuleText: TextView? = null
    private var idleDot: View? = null

    private var stopHitView: View? = null
    private var stopHitParams: WindowManager.LayoutParams? = null

    private var promptPanel: LinearLayout? = null
    private var promptInput: EditText? = null

    private var isRunning = false
    private var showWhenIdle = true

    private var anchorX = dp(90)
    private var anchorY = dp(180)

    private var pendingLongPress: Runnable? = null

    fun attach(showFloatingCursor: Boolean) {
        showWhenIdle = showFloatingCursor
        runOnMain {
            attachActiveCursorLayer()
            if (showWhenIdle && !isRunning) {
                attachIdleCursor()
            }
        }
    }

    fun setFloatingDockEnabled(enabled: Boolean) {
        showWhenIdle = enabled
        runOnMain {
            if (isRunning) return@runOnMain
            if (enabled) {
                attachIdleCursor()
            } else {
                detachPromptPanel()
                detachIdleCursor()
            }
        }
    }

    fun detach() {
        runOnMain {
            cancelPendingLongPress()
            detachPromptPanel()
            detachStopHitTarget()
            detachIdleCursor()
            cursorView?.let { view ->
                view.hide()
                runCatching { windowManager.removeViewImmediate(view) }
            }
            cursorView = null
        }
    }

    fun showCursor(status: String = "آماده") {
        runOnMain {
            attachActiveCursorLayer()
            val (tipX, tipY) = currentIdleTipCoordinates()
            detachPromptPanel()
            detachIdleCursor()
            cursorView?.show(tipX, tipY, status, running = true)
        }
    }

    fun hideCursor() {
        runOnMain {
            detachStopHitTarget()
            cursorView?.let { view ->
                updateAnchorFromTip(view.cursorX, view.cursorY)
                view.hide()
            }
            if (showWhenIdle && !isRunning) {
                attachIdleCursor()
            }
        }
    }

    fun setAgentRunning(running: Boolean, status: String) {
        isRunning = running
        runOnMain {
            if (running) {
                detachPromptPanel()
                detachIdleCursor()
                cursorView?.setLabel(status, running = true)
            } else {
                detachStopHitTarget()
                cursorView?.setLabel(status, running = false)
                idleCapsuleText?.text = "ماریا"
            }
        }
    }

    fun setThinking(thinking: Boolean, status: String? = null) {
        runOnMain {
            cursorView?.setThinking(thinking)
            if (status != null) {
                cursorView?.setLabel(status, running = isRunning)
            }
            if (isRunning && thinking) {
                cursorView?.post {
                    if (isRunning) syncStopHitTargetToCapsule()
                }
            } else if (!isRunning) {
                detachStopHitTarget()
            }
        }
    }

    suspend fun moveCursorAndRipple(x: Int, y: Int, label: String) {
        suspendCancellableCoroutine { cont ->
            runOnMain {
                detachStopHitTarget()
                val view = cursorView
                if (view == null) {
                    if (cont.isActive) cont.resume(Unit)
                    return@runOnMain
                }
                view.setThinking(false)
                view.setLabel(label, running = true)
                view.animateMoveTo(x.toFloat(), y.toFloat()) {
                    view.playClickRipple(x.toFloat(), y.toFloat())
                    if (cont.isActive) cont.resume(Unit)
                }
            }
        }
    }

    suspend fun animateSwipeGesture(
        x1: Int,
        y1: Int,
        x2: Int,
        y2: Int,
        durationMs: Long,
        label: String
    ) {
        suspendCancellableCoroutine { cont ->
            runOnMain {
                detachStopHitTarget()
                val view = cursorView
                if (view == null) {
                    if (cont.isActive) cont.resume(Unit)
                    return@runOnMain
                }
                view.setThinking(false)
                view.setLabel(label, running = true)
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

    private fun attachActiveCursorLayer() {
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
    private fun attachIdleCursor() {
        if (idleOverlay != null) return

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            clipChildren = false
            clipToPadding = false
        }

        val capsule = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(9), dp(4), dp(9), dp(4))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(99).toFloat()
                setColor(Color.argb(232, 15, 23, 42))
                setStroke(dp(1), Color.argb(195, 56, 189, 248))
            }
            elevation = dp(4).toFloat()
        }

        val dot = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(7), dp(7)).apply {
                marginEnd = dp(5)
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.rgb(34, 197, 94))
            }
        }

        val label = TextView(context).apply {
            text = "ماریا"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }

        capsule.addView(dot)
        capsule.addView(label)

        val cursorSize = dp(CursorView.CURSOR_SIZE_DP.toInt())
        val cursorFrame = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(cursorSize + dp(4), cursorSize + dp(4)).apply {
                topMargin = dp(4)
            }
        }

        val shadowView = ImageView(context).apply {
            setImageDrawable(
                ContextCompat.getDrawable(context, R.drawable.cursor_icon_android_vector)
                    ?.constantState
                    ?.newDrawable()
                    ?.mutate()
                    ?.apply {
                        colorFilter = PorterDuffColorFilter(
                            Color.argb(175, 15, 23, 42),
                            PorterDuff.Mode.SRC_IN
                        )
                    }
            )
            layoutParams = FrameLayout.LayoutParams(cursorSize, cursorSize).apply {
                leftMargin = dp(2)
                topMargin = dp(2)
            }
        }

        val iconView = ImageView(context).apply {
            setImageResource(R.drawable.cursor_icon_android_vector)
            layoutParams = FrameLayout.LayoutParams(cursorSize, cursorSize)
        }

        cursorFrame.addView(shadowView)
        cursorFrame.addView(iconView)

        root.addView(capsule)
        root.addView(cursorFrame)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = anchorX
            y = anchorY
        }

        var downX = 0
        var downY = 0
        var touchX = 0f
        var touchY = 0f
        var dragging = false
        var longPressed = false

        root.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = params.x
                    downY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    dragging = false
                    longPressed = false
                    cancelPendingLongPress()
                    val task = Runnable {
                        if (!dragging && !isRunning) {
                            longPressed = true
                            detachPromptPanel()
                            onVoiceRequested()
                        }
                    }
                    pendingLongPress = task
                    mainHandler.postDelayed(task, 480L)
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > dp(5) || abs(dy) > dp(5)) {
                        dragging = true
                        cancelPendingLongPress()
                        params.x = downX + dx
                        params.y = downY + dy
                        anchorX = params.x
                        anchorY = params.y
                        runCatching { windowManager.updateViewLayout(root, params) }
                    }
                    true
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    cancelPendingLongPress()
                    if (event.action == MotionEvent.ACTION_UP && !dragging && !longPressed && !isRunning) {
                        togglePromptPanel()
                    }
                    true
                }

                else -> false
            }
        }

        runCatching {
            windowManager.addView(root, params)
            idleOverlay = root
            idleParams = params
            idleCapsuleText = label
            idleDot = dot
        }
    }

    private fun detachIdleCursor() {
        idleOverlay?.let { view ->
            runCatching { windowManager.removeViewImmediate(view) }
        }
        idleOverlay = null
        idleParams = null
        idleCapsuleText = null
        idleDot = null
    }

    private fun syncStopHitTargetToCapsule() {
        val view = cursorView ?: return
        val rect = view.getCapsuleBounds()
        if (rect.isEmpty) {
            detachStopHitTarget()
            return
        }

        val hitW = rect.width().roundToInt().coerceAtLeast(dp(64))
        val hitH = rect.height().roundToInt().coerceAtLeast(dp(32))
        val hitX = rect.left.roundToInt()
        val hitY = rect.top.roundToInt()

        val existing = stopHitView
        val existingParams = stopHitParams
        if (existing != null && existingParams != null) {
            existingParams.x = hitX
            existingParams.y = hitY
            existingParams.width = hitW
            existingParams.height = hitH
            runCatching { windowManager.updateViewLayout(existing, existingParams) }
            return
        }

        val hitTarget = View(context).apply {
            setBackgroundColor(Color.TRANSPARENT)
            setOnClickListener { onStopRequested() }
        }
        val params = WindowManager.LayoutParams(
            hitW,
            hitH,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = hitX
            y = hitY
        }

        runCatching {
            windowManager.addView(hitTarget, params)
            stopHitView = hitTarget
            stopHitParams = params
        }
    }

    private fun detachStopHitTarget() {
        stopHitView?.let { view ->
            runCatching { windowManager.removeViewImmediate(view) }
        }
        stopHitView = null
        stopHitParams = null
    }

    private fun currentIdleTipCoordinates(): Pair<Float, Float> {
        val overlay = idleOverlay
        val params = idleParams
        if (overlay != null && params != null && overlay.width > 0 && overlay.height > 0) {
            val cursorSize = dp(CursorView.CURSOR_SIZE_DP.toInt())
            val tipX = params.x + overlay.width / 2f - cursorSize * (0.5f - CursorView.TIP_FRACTION_X)
            val tipY = params.y + overlay.height - cursorSize * (1f - CursorView.TIP_FRACTION_Y)
            return tipX to tipY
        }
        val dm = context.resources.displayMetrics
        return (anchorX + dp(28)).toFloat().coerceIn(dp(24).toFloat(), dm.widthPixels - dp(24).toFloat()) to
            (anchorY + dp(40)).toFloat().coerceIn(dp(60).toFloat(), dm.heightPixels - dp(40).toFloat())
    }

    private fun updateAnchorFromTip(tipX: Float, tipY: Float) {
        val dm = context.resources.displayMetrics
        anchorX = (tipX - dp(28)).roundToInt().coerceIn(dp(8), (dm.widthPixels - dp(72)).coerceAtLeast(dp(8)))
        anchorY = (tipY - dp(38)).roundToInt().coerceIn(dp(36), (dm.heightPixels - dp(96)).coerceAtLeast(dp(36)))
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
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(20).toFloat()
                setColor(Color.argb(245, 15, 23, 42))
                setStroke(dp(1), Color.argb(200, 56, 189, 248))
            }
            elevation = dp(10).toFloat()
        }

        val inputRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val input = EditText(context).apply {
            hint = "دستور را بنویسید یا دکمه صوتی را بزنید..."
            setTextColor(Color.WHITE)
            setHintTextColor(Color.argb(150, 203, 213, 225))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            imeOptions = EditorInfo.IME_ACTION_GO
            maxLines = 3
            setPadding(dp(10), dp(9), dp(10), dp(9))
            layoutParams = LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                1f
            )
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(14).toFloat()
                setColor(Color.argb(220, 30, 41, 59))
            }
        }

        val micBtn = ImageView(context).apply {
            setImageResource(R.drawable.ic_mic)
            setColorFilter(Color.WHITE)
            setPadding(dp(9), dp(9), dp(9), dp(9))
            layoutParams = LinearLayout.LayoutParams(dp(40), dp(40)).apply {
                marginStart = dp(8)
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.rgb(37, 99, 235))
            }
            setOnClickListener {
                detachPromptPanel()
                onVoiceRequested()
            }
        }

        inputRow.addView(input)
        inputRow.addView(micBtn)

        val actionRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(8)
            }
        }

        val cancelBtn = TextView(context).apply {
            text = "بستن"
            setTextColor(Color.rgb(203, 213, 225))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setPadding(dp(12), dp(6), dp(12), dp(6))
            setOnClickListener { detachPromptPanel() }
        }

        val runBtn = TextView(context).apply {
            text = "اجرا"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setPadding(dp(16), dp(6), dp(16), dp(6))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(99).toFloat()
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

        actionRow.addView(cancelBtn)
        actionRow.addView(runBtn)
        panel.addView(inputRow)
        panel.addView(actionRow)

        val dm = context.resources.displayMetrics
        val panelWidth = (dm.widthPixels * 0.86f).toInt()
        val desiredY = (anchorY - dp(120)).coerceIn(dp(48), (dm.heightPixels / 2))

        val params = WindowManager.LayoutParams(
            panelWidth,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_DIM_BEHIND,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = desiredY
            dimAmount = 0.28f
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

    private fun cancelPendingLongPress() {
        pendingLongPress?.let { mainHandler.removeCallbacks(it) }
        pendingLongPress = null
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
