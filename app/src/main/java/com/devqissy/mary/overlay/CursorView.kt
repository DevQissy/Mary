package com.devqissy.mary.overlay

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.view.animation.PathInterpolator
import androidx.core.content.ContextCompat
import com.devqissy.mary.R
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

class CursorView(context: Context) : View(context) {

    private val density = context.resources.displayMetrics.density

    private val cursorDrawable: Drawable? = ContextCompat
        .getDrawable(context, R.drawable.cursor_icon_android_vector)
        ?.mutate()

    private val shadowDrawable: Drawable? = ContextCompat
        .getDrawable(context, R.drawable.cursor_icon_android_vector)
        ?.constantState
        ?.newDrawable()
        ?.mutate()
        ?.apply {
            colorFilter = PorterDuffColorFilter(Color.argb(175, 15, 23, 42), PorterDuff.Mode.SRC_IN)
        }

    var cursorX: Float = 360f
        private set
    var cursorY: Float = 720f
        private set

    private var cursorVisible = false
    private var statusLabel = ""
    private var renderedLabel = ""
    private var capsuleAlpha = 0f
    private var showStopIndicator = false
    private var isVoiceListening = false
    private var voiceWavePhase = 0f
    private var voiceLevel = 0.55f

    private var rippleProgress = -1f
    private var rippleX = 0f
    private var rippleY = 0f

    private var trailStartX = 0f
    private var trailStartY = 0f
    private var trailAlpha = 0f

    private var isThinking = false

    private var moveAnimator: ValueAnimator? = null
    private var rippleAnimator: ValueAnimator? = null
    private var trailFadeAnimator: ValueAnimator? = null
    private var capsuleFadeAnimator: ValueAnimator? = null
    private var voiceWaveAnimator: ValueAnimator? = null

    private val capsuleRect = RectF()
    private val lastCapsuleBounds = RectF()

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

    private val capsuleBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(15, 23, 42)
        style = Paint.Style.FILL
    }

    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val waveBarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(56, 189, 248)
        style = Paint.Style.FILL
    }

    private val capsuleTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 11.5f * density
    }

    fun show(
        initialX: Float? = null,
        initialY: Float? = null,
        label: String = "",
        running: Boolean = true
    ) {
        if (initialX != null) cursorX = initialX
        if (initialY != null) cursorY = initialY
        cursorVisible = true
        showStopIndicator = running
        setLabel(label, running)
        invalidate()
    }

    fun hide() {
        moveAnimator?.cancel()
        rippleAnimator?.cancel()
        trailFadeAnimator?.cancel()
        capsuleFadeAnimator?.cancel()
        setVoiceListening(false)
        setThinking(false)
        cursorVisible = false
        statusLabel = ""
        renderedLabel = ""
        capsuleAlpha = 0f
        showStopIndicator = false
        trailAlpha = 0f
        rippleProgress = -1f
        lastCapsuleBounds.setEmpty()
        invalidate()
    }

    fun setVoiceListening(listening: Boolean) {
        if (isVoiceListening == listening) return
        isVoiceListening = listening
        voiceWaveAnimator?.cancel()
        if (listening) {
            cursorVisible = true
            statusLabel = ""
            renderedLabel = ""
            voiceLevel = 0.55f
            animateCapsuleAlpha(1f)
            voiceWaveAnimator = ValueAnimator.ofFloat(0f, (2.0 * PI).toFloat()).apply {
                duration = 950L
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.RESTART
                interpolator = LinearInterpolator()
                addUpdateListener {
                    voiceWavePhase = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        } else {
            voiceWavePhase = 0f
            if (statusLabel.isBlank()) {
                animateCapsuleAlpha(0f)
            }
            invalidate()
        }
    }

    fun updateVoiceLevel(rmsDb: Float) {
        if (!isVoiceListening) return
        val normalized = ((rmsDb + 2f) / 12f).coerceIn(0.35f, 1f)
        voiceLevel = voiceLevel * 0.65f + normalized * 0.35f
    }

    fun setLabel(label: String, running: Boolean = showStopIndicator) {
        val trimmed = label.trim()
        statusLabel = trimmed
        showStopIndicator = running
        if (trimmed.isNotEmpty()) {
            if (isVoiceListening) setVoiceListening(false)
            renderedLabel = trimmed
            animateCapsuleAlpha(1f)
        } else if (!isVoiceListening) {
            animateCapsuleAlpha(0f)
        }
        if (cursorVisible) invalidate()
    }

    fun getCapsuleBounds(): RectF = if (capsuleAlpha > 0.05f && (isVoiceListening || statusLabel.isNotBlank())) {
        RectF(lastCapsuleBounds)
    } else {
        RectF()
    }

    fun setThinking(thinking: Boolean) {
        if (isThinking == thinking) return
        isThinking = thinking
        invalidate()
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

    private fun animateCapsuleAlpha(target: Float) {
        if (capsuleAlpha == target && capsuleFadeAnimator?.isRunning != true) return
        capsuleFadeAnimator?.cancel()
        capsuleFadeAnimator = ValueAnimator.ofFloat(capsuleAlpha, target).apply {
            duration = 170L
            addUpdateListener {
                capsuleAlpha = it.animatedValue as Float
                if (capsuleAlpha <= 0.01f && statusLabel.isBlank() && !isVoiceListening) {
                    renderedLabel = ""
                    lastCapsuleBounds.setEmpty()
                }
                invalidate()
            }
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

        when {
            capsuleAlpha > 0.01f && isVoiceListening -> drawVoiceCapsule(canvas)
            capsuleAlpha > 0.01f && renderedLabel.isNotBlank() -> drawTopCapsule(canvas)
            else -> lastCapsuleBounds.setEmpty()
        }

        drawVectorCursor(canvas, cursorX, cursorY)
    }

    private fun drawVectorCursor(canvas: Canvas, tipX: Float, tipY: Float) {
        val sizePx = (CURSOR_SIZE_DP * density).roundToInt()
        val left = (tipX - sizePx * TIP_FRACTION_X).roundToInt()
        val top = (tipY - sizePx * TIP_FRACTION_Y).roundToInt()

        val shadowShiftX = (1.5f * density).roundToInt()
        val shadowShiftY = (2f * density).roundToInt()
        shadowDrawable?.let { d ->
            d.setBounds(
                left + shadowShiftX,
                top + shadowShiftY,
                left + sizePx + shadowShiftX,
                top + sizePx + shadowShiftY
            )
            d.draw(canvas)
        }

        cursorDrawable?.let { d ->
            d.setBounds(left, top, left + sizePx, top + sizePx)
            d.draw(canvas)
        }
    }

    private fun drawVoiceCapsule(canvas: Canvas) {
        val boxW = 108f * density
        val boxH = 28f * density
        val padH = 10f * density
        val dotRadius = 3.5f * density
        val dotGap = 7f * density

        val margin = 10f * density
        val maxLeft = (width - boxW - margin).coerceAtLeast(margin)
        val left = (cursorX - boxW / 2f).coerceIn(margin, maxLeft)
        val top = (cursorY - boxH - 8f * density).coerceAtLeast(16f * density)

        capsuleRect.set(left, top, left + boxW, top + boxH)
        lastCapsuleBounds.set(capsuleRect)

        val radius = boxH / 2f
        capsuleBgPaint.alpha = (232 * capsuleAlpha).roundToInt()
        canvas.drawRoundRect(capsuleRect, radius, radius, capsuleBgPaint)

        dotPaint.color = Color.rgb(239, 68, 68)
        dotPaint.alpha = (255 * capsuleAlpha).roundToInt()
        val dotCx = left + padH + dotRadius
        val dotCy = top + boxH / 2f
        canvas.drawCircle(dotCx, dotCy, dotRadius, dotPaint)

        val waveStart = dotCx + dotRadius + dotGap
        val waveEnd = left + boxW - padH
        val waveWidth = (waveEnd - waveStart).coerceAtLeast(24f * density)
        val barCount = 11
        val slotW = waveWidth / barCount
        val barW = (slotW * 0.5f).coerceAtLeast(2.2f * density)
        val barR = barW / 2f
        val maxBarH = boxH - 10f * density

        for (i in 0 until barCount) {
            val pos = i.toFloat() / (barCount - 1)
            val envelope = sin(pos * PI).toFloat().coerceAtLeast(0.32f)
            val w1 = sin(voiceWavePhase + i * 0.72f).toFloat()
            val w2 = sin(voiceWavePhase * 1.6f - i * 0.48f).toFloat()
            val amp = ((w1 * 0.6f + w2 * 0.4f) + 1f) / 2f
            val h = (maxBarH * (0.24f + 0.76f * amp * envelope * voiceLevel)).coerceIn(barW, maxBarH)

            val bx = waveStart + i * slotW + (slotW - barW) / 2f
            val by = dotCy - h / 2f
            waveBarPaint.alpha = ((150 + 105 * amp) * capsuleAlpha).roundToInt()
            canvas.drawRoundRect(bx, by, bx + barW, by + h, barR, barR, waveBarPaint)
        }
    }

    private fun drawTopCapsule(canvas: Canvas) {
        val trimmed = if (renderedLabel.length > 36) renderedLabel.take(35) + "…" else renderedLabel
        val padH = 12f * density
        val padV = 5.5f * density

        val textW = capsuleTextPaint.measureText(trimmed)
        val fm = capsuleTextPaint.fontMetrics
        val textH = fm.descent - fm.ascent

        val boxW = textW + padH * 2
        val boxH = textH + padV * 2

        val margin = 10f * density
        val maxLeft = (width - boxW - margin).coerceAtLeast(margin)
        val left = (cursorX - boxW / 2f).coerceIn(margin, maxLeft)
        val top = (cursorY - boxH - 8f * density).coerceAtLeast(16f * density)

        capsuleRect.set(left, top, left + boxW, top + boxH)
        lastCapsuleBounds.set(capsuleRect)

        val radius = boxH / 2f
        capsuleBgPaint.alpha = (232 * capsuleAlpha).roundToInt()
        canvas.drawRoundRect(capsuleRect, radius, radius, capsuleBgPaint)

        capsuleTextPaint.color = when {
            showStopIndicator -> Color.rgb(248, 113, 113)
            isThinking -> Color.rgb(56, 189, 248)
            else -> Color.rgb(74, 222, 128)
        }
        capsuleTextPaint.alpha = (255 * capsuleAlpha).roundToInt()
        val baseline = top + padV - fm.ascent
        canvas.drawText(trimmed, left + padH, baseline, capsuleTextPaint)
    }

    companion object {
        const val CURSOR_SIZE_DP = 32f
        const val TIP_FRACTION_X = 2.6f / 24f
        const val TIP_FRACTION_Y = 3.2f / 24f
    }
}
