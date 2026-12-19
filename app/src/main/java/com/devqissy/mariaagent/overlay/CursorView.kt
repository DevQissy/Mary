package com.devqissy.mariaagent.overlay

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.PathInterpolator
import kotlin.math.hypot

class CursorView(context: Context) : View(context) {

    private val density = context.resources.displayMetrics.density

    private var cursorX = 360f
    private var cursorY = 720f
    private var cursorVisible = false
    private var statusLabel = ""

    private var rippleProgress = -1f
    private var rippleX = 0f
    private var rippleY = 0f

    private var trailStartX = 0f
    private var trailStartY = 0f
    private var trailAlpha = 0f

    private var thinkingPhase = 0f
    private var isThinking = false

    private var moveAnimator: ValueAnimator? = null
    private var rippleAnimator: ValueAnimator? = null
    private var trailFadeAnimator: ValueAnimator? = null
    private var pulseAnimator: ValueAnimator? = null

    private val arrowPath = Path()
    private val badgeRect = RectF()

    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(70, 56, 189, 248)
        style = Paint.Style.FILL
    }

    private val pointerFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(37, 99, 235)
        style = Paint.Style.FILL
    }

    private val pointerStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 2.2f * density
        strokeJoin = Paint.Join.ROUND
    }

    private val ripplePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(56, 189, 248)
        style = Paint.Style.STROKE
        strokeWidth = 3f * density
    }

    private val trailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(56, 189, 248)
        style = Paint.Style.STROKE
        strokeWidth = 4f * density
        strokeCap = Paint.Cap.ROUND
    }

    private val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(225, 15, 23, 42)
        style = Paint.Style.FILL
    }

    private val badgeBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(180, 56, 189, 248)
        style = Paint.Style.STROKE
        strokeWidth = 1.2f * density
    }

    private val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 12f * density
    }

    fun show(initialX: Float? = null, initialY: Float? = null, label: String = "") {
        if (initialX != null) cursorX = initialX
        if (initialY != null) cursorY = initialY
        cursorVisible = true
        statusLabel = label
        invalidate()
    }

    fun hide() {
        moveAnimator?.cancel()
        rippleAnimator?.cancel()
        trailFadeAnimator?.cancel()
        setThinking(false)
        cursorVisible = false
        statusLabel = ""
        trailAlpha = 0f
        rippleProgress = -1f
        invalidate()
    }

    fun setLabel(label: String) {
        statusLabel = label
        if (cursorVisible) invalidate()
    }

    fun setThinking(thinking: Boolean) {
        if (isThinking == thinking) return
        isThinking = thinking
        pulseAnimator?.cancel()
        if (thinking) {
            pulseAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 950L
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.REVERSE
                addUpdateListener {
                    thinkingPhase = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        } else {
            thinkingPhase = 0f
            invalidate()
        }
    }

    fun animateMoveTo(targetX: Float, targetY: Float, onFinished: (() -> Unit)? = null) {
        cursorVisible = true
        moveAnimator?.cancel()

        val startX = cursorX
        val startY = cursorY
        val distance = hypot(targetX - startX, targetY - startY)
        val duration = (180f + distance * 0.22f).toLong().coerceIn(180L, 460L)

        moveAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            this.duration = duration
            interpolator = PathInterpolator(0.4f, 0f, 0.2f, 1f)
            addUpdateListener { anim ->
                val t = anim.animatedValue as Float
                cursorX = startX + (targetX - startX) * t
                cursorY = startY + (targetY - startY) * t
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    cursorX = targetX
                    cursorY = targetY
                    invalidate()
                    onFinished?.invoke()
                }
            })
            start()
        }
    }

    fun playClickRipple(x: Float = cursorX, y: Float = cursorY) {
        rippleAnimator?.cancel()
        rippleX = x
        rippleY = y
        rippleProgress = 0f
        rippleAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 420L
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                rippleProgress = it.animatedValue as Float
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    rippleProgress = -1f
                    invalidate()
                }
            })
            start()
        }
    }

    fun animateSwipe(
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        durationMs: Long,
        onFinished: (() -> Unit)? = null
    ) {
        cursorVisible = true
        moveAnimator?.cancel()
        trailFadeAnimator?.cancel()
        trailStartX = x1
        trailStartY = y1
        cursorX = x1
        cursorY = y1
        trailAlpha = 1f
        invalidate()

        moveAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = durationMs.coerceIn(180L, 1200L)
            interpolator = PathInterpolator(0.4f, 0f, 0.2f, 1f)
            addUpdateListener { anim ->
                val t = anim.animatedValue as Float
                cursorX = x1 + (x2 - x1) * t
                cursorY = y1 + (y2 - y1) * t
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    cursorX = x2
                    cursorY = y2
                    fadeOutTrail()
                    onFinished?.invoke()
                }
            })
            start()
        }
    }

    private fun fadeOutTrail() {
        trailFadeAnimator?.cancel()
        trailFadeAnimator = ValueAnimator.ofFloat(1f, 0f).apply {
            duration = 320L
            addUpdateListener {
                trailAlpha = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!cursorVisible) return

        if (trailAlpha > 0.01f) {
            trailPaint.alpha = (trailAlpha * 210).toInt()
            canvas.drawLine(trailStartX, trailStartY, cursorX, cursorY, trailPaint)
        }

        if (rippleProgress in 0f..1f) {
            val radius = (8f + 34f * rippleProgress) * density
            ripplePaint.alpha = ((1f - rippleProgress) * 230).toInt()
            canvas.drawCircle(rippleX, rippleY, radius, ripplePaint)
        }

        val haloRadius = (12f + if (isThinking) thinkingPhase * 10f else 0f) * density
        haloPaint.alpha = if (isThinking) (50 + thinkingPhase * 90).toInt() else 55
        canvas.drawCircle(cursorX + 4f * density, cursorY + 6f * density, haloRadius, haloPaint)

        drawPointerArrow(canvas, cursorX, cursorY)

        if (statusLabel.isNotBlank()) {
            drawStatusBadge(canvas)
        }
    }

    private fun drawPointerArrow(canvas: Canvas, x: Float, y: Float) {
        val s = 1.15f * density
        arrowPath.reset()
        arrowPath.moveTo(x, y)
        arrowPath.lineTo(x, y + 24f * s)
        arrowPath.lineTo(x + 6.5f * s, y + 18.5f * s)
        arrowPath.lineTo(x + 11.5f * s, y + 27.5f * s)
        arrowPath.lineTo(x + 15.5f * s, y + 25.5f * s)
        arrowPath.lineTo(x + 10.5f * s, y + 16.5f * s)
        arrowPath.lineTo(x + 18.5f * s, y + 16.5f * s)
        arrowPath.close()

        canvas.drawPath(arrowPath, pointerFillPaint)
        canvas.drawPath(arrowPath, pointerStrokePaint)
    }

    private fun drawStatusBadge(canvas: Canvas) {
        val text = if (statusLabel.length > 36) statusLabel.take(35) + "…" else statusLabel
        val padH = 10f * density
        val padV = 6f * density
        val textW = badgeTextPaint.measureText(text)
        val fm = badgeTextPaint.fontMetrics
        val textH = fm.descent - fm.ascent

        val boxW = textW + padH * 2
        val boxH = textH + padV * 2

        val preferredLeft = cursorX + 20f * density
        val left = if (preferredLeft + boxW > width - 12f * density) {
            (cursorX - boxW - 10f * density).coerceAtLeast(12f * density)
        } else {
            preferredLeft
        }
        val top = (cursorY + 24f * density).coerceAtMost(height - boxH - 16f * density)
            .coerceAtLeast(16f * density)

        badgeRect.set(left, top, left + boxW, top + boxH)
        val radius = 12f * density
        canvas.drawRoundRect(badgeRect, radius, radius, badgeBgPaint)
        canvas.drawRoundRect(badgeRect, radius, radius, badgeBorderPaint)

        val baseline = top + padV - fm.ascent
        canvas.drawText(text, left + padH, baseline, badgeTextPaint)
    }
}
