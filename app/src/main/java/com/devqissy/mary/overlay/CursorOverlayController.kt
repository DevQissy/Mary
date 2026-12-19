package com.devqissy.mary.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.core.content.ContextCompat
import com.devqissy.mary.R
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

class CursorOverlayController(
    private val context: Context,
    private val onPromptRequested: () -> Unit,
    private val onStopRequested: () -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val density = context.resources.displayMetrics.density

    private var cursorView: CursorView? = null

    private var idleOverlay: FrameLayout? = null
    private var idleParams: WindowManager.LayoutParams? = null

    private var dismissOverlay: FrameLayout? = null
    private var dismissCircle: FrameLayout? = null
    private var dismissCircleBg: GradientDrawable? = null
    private var dismissHovered = false

    private var stopHitView: View? = null
    private var stopHitParams: WindowManager.LayoutParams? = null

    private var isRunning = false
    private var isVoiceListening = false
    private var showWhenIdle = true
    private var dismissedUntilSummoned = false
    private var onVoiceCancel: (() -> Unit)? = null

    private var anchorX = dp(90)
    private var anchorY = dp(200)
    private var pendingHoldTask: Runnable? = null

    fun attach(showFloatingCursor: Boolean) {
        showWhenIdle = showFloatingCursor
        dismissedUntilSummoned = false
        runOnMain {
            attachActiveCursorLayer()
            if (showWhenIdle && !isRunning) {
                attachIdleCursor()
            }
        }
    }

    fun setFloatingDockEnabled(enabled: Boolean) {
        showWhenIdle = enabled
        if (enabled) {
            dismissedUntilSummoned = false
        }
        runOnMain {
            if (isRunning || isVoiceListening) return@runOnMain
            if (enabled) {
                attachIdleCursor()
            } else {
                detachDismissZone()
                detachIdleCursor()
            }
        }
    }

    fun detach() {
        runOnMain {
            cancelPendingHold()
            detachDismissZone()
            detachStopHitTarget()
            detachIdleCursor()
            cursorView?.let { view ->
                view.hide()
                runCatching { windowManager.removeViewImmediate(view) }
            }
            cursorView = null
        }
    }

    fun showVoiceListening(onCancel: () -> Unit) {
        dismissedUntilSummoned = false
        onVoiceCancel = onCancel
        isVoiceListening = true
        runOnMain {
            detachDismissZone()
            attachActiveCursorLayer()
            val (tipX, tipY) = currentIdleTipCoordinates()
            detachIdleCursor()
            cursorView?.show(tipX, tipY, "", running = false)
            cursorView?.setVoiceListening(true)
            cursorView?.post {
                if (isVoiceListening) {
                    syncCapsuleHitTarget(onTap = { onVoiceCancel?.invoke() })
                }
            }
        }
    }

    fun updateVoiceRms(rmsDb: Float) {
        if (!isVoiceListening) return
        runOnMain {
            cursorView?.updateVoiceLevel(rmsDb)
        }
    }

    fun hideVoiceListening(keepActiveForAgent: Boolean = false) {
        isVoiceListening = false
        onVoiceCancel = null
        runOnMain {
            detachStopHitTarget()
            cursorView?.setVoiceListening(false)
            if (!keepActiveForAgent && !isRunning) {
                cursorView?.let { view ->
                    updateAnchorFromTip(view.cursorX, view.cursorY)
                    view.hide()
                }
                if (showWhenIdle && !dismissedUntilSummoned) {
                    attachIdleCursor()
                }
            }
        }
    }

    fun showCursor(status: String = "") {
        dismissedUntilSummoned = false
        isVoiceListening = false
        onVoiceCancel = null
        runOnMain {
            detachDismissZone()
            attachActiveCursorLayer()
            val view = cursorView
            if (view != null && idleOverlay == null && view.cursorX > 0f && view.cursorY > 0f) {
                view.setVoiceListening(false)
                view.show(view.cursorX, view.cursorY, status, running = true)
            } else {
                val (tipX, tipY) = currentIdleTipCoordinates()
                detachIdleCursor()
                view?.setVoiceListening(false)
                view?.show(tipX, tipY, status, running = true)
            }
        }
    }

    fun hideCursor() {
        runOnMain {
            detachStopHitTarget()
            cursorView?.let { view ->
                updateAnchorFromTip(view.cursorX, view.cursorY)
                view.hide()
            }
            if (showWhenIdle && !isRunning && !dismissedUntilSummoned) {
                attachIdleCursor()
            }
        }
    }

    fun setAgentRunning(running: Boolean, status: String) {
        isRunning = running
        runOnMain {
            if (running) {
                detachDismissZone()
                detachIdleCursor()
                cursorView?.setLabel(status, running = true)
            } else {
                detachStopHitTarget()
                cursorView?.setLabel(status, running = false)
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
                    if (isRunning) syncCapsuleHitTarget(onTap = onStopRequested)
                }
            } else if (!isRunning && !isVoiceListening) {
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

        val cursorSize = dp(CursorView.CURSOR_SIZE_DP.toInt())
        val touchPad = dp(8)

        val container = FrameLayout(context).apply {
            setPadding(touchPad, touchPad, touchPad, touchPad)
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

        container.addView(shadowView)
        container.addView(iconView)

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
        var heldForDismiss = false

        container.setOnTouchListener { view, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = params.x
                    downY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    dragging = false
                    heldForDismiss = false
                    cancelPendingHold()
                    val task = Runnable {
                        if (!isRunning && !isVoiceListening) {
                            heldForDismiss = true
                            showDismissZone()
                        }
                    }
                    pendingHoldTask = task
                    mainHandler.postDelayed(task, 220L)
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (!dragging && (abs(dx) > dp(5) || abs(dy) > dp(5))) {
                        dragging = true
                        cancelPendingHold()
                        showDismissZone()
                    }
                    if (dragging) {
                        params.x = downX + dx
                        params.y = downY + dy
                        anchorX = params.x
                        anchorY = params.y
                        runCatching { windowManager.updateViewLayout(container, params) }
                        updateDismissHover(event.rawX, event.rawY, view)
                    }
                    true
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    cancelPendingHold()
                    val shouldDismiss = event.action == MotionEvent.ACTION_UP && dragging && dismissHovered
                    detachDismissZone()
                    if (shouldDismiss) {
                        dismissedUntilSummoned = true
                        detachIdleCursor()
                    } else if (event.action == MotionEvent.ACTION_UP && !dragging && !heldForDismiss && !isRunning) {
                        onPromptRequested()
                    }
                    true
                }

                else -> false
            }
        }

        runCatching {
            windowManager.addView(container, params)
            idleOverlay = container
            idleParams = params
        }
    }

    private fun showDismissZone() {
        if (dismissOverlay != null) return
        dismissHovered = false

        val circleSize = dp(58)
        val circleBg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.argb(225, 15, 23, 42))
        }

        val circle = FrameLayout(context).apply {
            layoutParams = FrameLayout.LayoutParams(circleSize, circleSize, Gravity.CENTER)
            background = circleBg
            scaleX = 0.72f
            scaleY = 0.72f
            alpha = 0f
        }

        val closeIcon = ImageView(context).apply {
            setImageResource(R.drawable.ic_close)
            setColorFilter(Color.WHITE)
            layoutParams = FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER)
        }
        circle.addView(closeIcon)

        val wrapper = FrameLayout(context).apply {
            layoutParams = FrameLayout.LayoutParams(dp(84), dp(84))
            clipChildren = false
            clipToPadding = false
        }
        wrapper.addView(circle)

        val params = WindowManager.LayoutParams(
            dp(84),
            dp(84),
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = dp(48)
        }

        runCatching {
            windowManager.addView(wrapper, params)
            dismissOverlay = wrapper
            dismissCircle = circle
            dismissCircleBg = circleBg
            circle.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(160L)
                .start()
        }
    }

    private fun updateDismissHover(rawX: Float, rawY: Float, hapticSource: View) {
        val target = dismissCircle ?: return
        val loc = IntArray(2)
        target.getLocationOnScreen(loc)
        if (target.width == 0 || target.height == 0) return

        val centerX = loc[0] + target.width / 2f
        val centerY = loc[1] + target.height / 2f
        val hovered = hypot(rawX - centerX, rawY - centerY) <= dp(70)
        if (hovered == dismissHovered) return

        dismissHovered = hovered
        if (hovered) {
            hapticSource.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            dismissCircleBg?.setColor(Color.argb(240, 220, 38, 38))
            target.animate().scaleX(1.18f).scaleY(1.18f).setDuration(120L).start()
        } else {
            dismissCircleBg?.setColor(Color.argb(225, 15, 23, 42))
            target.animate().scaleX(1f).scaleY(1f).setDuration(120L).start()
        }
    }

    private fun detachDismissZone() {
        dismissHovered = false
        dismissOverlay?.let { view ->
            runCatching { windowManager.removeViewImmediate(view) }
        }
        dismissOverlay = null
        dismissCircle = null
        dismissCircleBg = null
    }

    private fun detachIdleCursor() {
        idleOverlay?.let { view ->
            runCatching { windowManager.removeViewImmediate(view) }
        }
        idleOverlay = null
        idleParams = null
    }

    private fun syncCapsuleHitTarget(onTap: () -> Unit) {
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
            existing.setOnClickListener { onTap() }
            existingParams.x = hitX
            existingParams.y = hitY
            existingParams.width = hitW
            existingParams.height = hitH
            runCatching { windowManager.updateViewLayout(existing, existingParams) }
            return
        }

        val hitTarget = View(context).apply {
            setBackgroundColor(Color.TRANSPARENT)
            setOnClickListener { onTap() }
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
        val cursorSize = dp(CursorView.CURSOR_SIZE_DP.toInt())
        val touchPad = dp(8)
        val params = idleParams
        if (params != null) {
            val tipX = params.x + touchPad + cursorSize * CursorView.TIP_FRACTION_X
            val tipY = params.y + touchPad + cursorSize * CursorView.TIP_FRACTION_Y
            return tipX to tipY
        }
        val dm = context.resources.displayMetrics
        return (anchorX + touchPad + cursorSize * CursorView.TIP_FRACTION_X)
            .coerceIn(dp(24).toFloat(), dm.widthPixels - dp(24).toFloat()) to
            (anchorY + touchPad + cursorSize * CursorView.TIP_FRACTION_Y)
                .coerceIn(dp(48).toFloat(), dm.heightPixels - dp(40).toFloat())
    }

    private fun updateAnchorFromTip(tipX: Float, tipY: Float) {
        val dm = context.resources.displayMetrics
        val cursorSize = dp(CursorView.CURSOR_SIZE_DP.toInt())
        val touchPad = dp(8)
        anchorX = (tipX - touchPad - cursorSize * CursorView.TIP_FRACTION_X)
            .roundToInt()
            .coerceIn(dp(4), (dm.widthPixels - cursorSize - touchPad * 2).coerceAtLeast(dp(4)))
        anchorY = (tipY - touchPad - cursorSize * CursorView.TIP_FRACTION_Y)
            .roundToInt()
            .coerceIn(dp(32), (dm.heightPixels - cursorSize - touchPad * 2).coerceAtLeast(dp(32)))
    }

    private fun cancelPendingHold() {
        pendingHoldTask?.let { mainHandler.removeCallbacks(it) }
        pendingHoldTask = null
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
