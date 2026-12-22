package uz.assistent.app.accessibility

import android.accessibilityservice.AccessibilityService
import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import uz.assistent.domain.tools.HighlightBounds
import uz.assistent.domain.tools.HighlightTone
import uz.assistent.domain.tools.OverlayHighlightPolicy

/**
 * AccessibilityService uchun TYPE_ACCESSIBILITY_OVERLAY ko'rsatkichi.
 * - SYSTEM_ALERT_WINDOW ruxsati talab qilinmaydi.
 * - Faqat ko'rsatish uchun (FLAG_NOT_TOUCHABLE | FLAG_NOT_FOCUSABLE) — STOP tugmasi
 *   va ostidagi ilova har doim erkin bosiladi.
 * - Bir vaqtda faqat bitta ko'rsatkich ko'rsatiladi va 1.5s dan keyin avtomatik yashiriladi.
 */
class OverlayHighlightController(
    private val service: AccessibilityService,
) {
    private val windowManager: WindowManager? by lazy {
        service.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
    }
    private val mainHandler = Handler(Looper.getMainLooper())
    private var overlayView: HighlightOverlayView? = null
    private var isAttached = false

    private val autoHideRunnable = Runnable { hideInternal() }

    fun show(
        bounds: HighlightBounds,
        label: String,
        tone: HighlightTone = HighlightTone.NORMAL,
    ) {
        if (!bounds.isValid) return
        val run = Runnable { showInternal(bounds, label, tone) }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            run.run()
        } else {
            mainHandler.post(run)
        }
    }

    fun hide() {
        val run = Runnable { hideInternal() }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            run.run()
        } else {
            mainHandler.post(run)
        }
    }

    fun release() {
        mainHandler.removeCallbacksAndMessages(null)
        val cleanup = Runnable {
            overlayView?.cancelAnimation()
            detachView()
            overlayView = null
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            cleanup.run()
        } else {
            mainHandler.post(cleanup)
        }
    }

    private fun showInternal(
        rawBounds: HighlightBounds,
        label: String,
        tone: HighlightTone,
    ) {
        val wm = windowManager ?: return
        val view = overlayView ?: HighlightOverlayView(service).also { overlayView = it }

        val metrics = service.resources.displayMetrics
        val padPx = (6 * metrics.density).toInt()
        val safeBounds = rawBounds.expandedAndClamped(
            paddingPx = padPx,
            screenWidth = metrics.widthPixels,
            screenHeight = metrics.heightPixels,
        )

        if (!isAttached) {
            val lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.TOP or Gravity.START
            }
            val added = runCatching {
                wm.addView(view, lp)
            }.onFailure { err ->
                Log.w(TAG, "Overlay addView skipped: ${err.javaClass.simpleName}")
            }.isSuccess
            if (!added) return
            isAttached = true
        }

        mainHandler.removeCallbacks(autoHideRunnable)
        view.updateHighlight(safeBounds, label, tone)
        mainHandler.postDelayed(autoHideRunnable, OverlayHighlightPolicy.AUTO_HIDE_MS)
    }

    private fun hideInternal() {
        mainHandler.removeCallbacks(autoHideRunnable)
        val view = overlayView ?: return
        if (!isAttached) return
        view.fadeOutAndThen { detachView() }
    }

    private fun detachView() {
        val view = overlayView ?: return
        if (!isAttached) return
        isAttached = false
        runCatching {
            windowManager?.removeViewImmediate(view)
        }.onFailure { err ->
            Log.w(TAG, "Overlay removeView skipped: ${err.javaClass.simpleName}")
        }
    }

    companion object {
        private const val TAG = "OverlayHighlight"
    }
}

private class HighlightOverlayView(context: Context) : View(context) {

    private val density = resources.displayMetrics.density
    private val rect = RectF()
    private val labelRect = RectF()

    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3.5f * density
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(230, 18, 22, 28)
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 13f * density
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    private var targetBounds: HighlightBounds? = null
    private var labelText: String = ""
    private var tone: HighlightTone = HighlightTone.NORMAL
    private var animProgress: Float = 1f
    private var activeAnimator: ValueAnimator? = null

    fun updateHighlight(bounds: HighlightBounds, label: String, tone: HighlightTone) {
        this.targetBounds = bounds
        this.labelText = label
        this.tone = tone
        applyToneColors(tone)
        startEnterAnimation()
    }

    fun fadeOutAndThen(onEnd: () -> Unit) {
        cancelAnimation()
        if (visibility != VISIBLE || alpha <= 0.05f) {
            onEnd()
            return
        }
        val animator = ValueAnimator.ofFloat(alpha, 0f).apply {
            duration = EXIT_ANIM_MS
            interpolator = DecelerateInterpolator()
            addUpdateListener { va ->
                alpha = va.animatedValue as Float
            }
            addListener(object : AnimatorListenerAdapter() {
                private var cancelled = false
                override fun onAnimationCancel(animation: Animator) {
                    cancelled = true
                }
                override fun onAnimationEnd(animation: Animator) {
                    if (!cancelled) onEnd()
                }
            })
        }
        activeAnimator = animator
        animator.start()
    }

    fun cancelAnimation() {
        activeAnimator?.cancel()
        activeAnimator = null
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility != VISIBLE) {
            cancelAnimation()
        }
    }

    override fun onDetachedFromWindow() {
        cancelAnimation()
        super.onDetachedFromWindow()
    }

    private fun applyToneColors(tone: HighlightTone) {
        when (tone) {
            HighlightTone.NORMAL -> {
                strokePaint.color = Color.rgb(14, 165, 233)
                fillPaint.color = Color.argb(38, 14, 165, 233)
                badgePaint.color = Color.argb(232, 15, 23, 42)
            }
            HighlightTone.DANGEROUS -> {
                strokePaint.color = Color.rgb(220, 38, 38)
                fillPaint.color = Color.argb(46, 220, 38, 38)
                badgePaint.color = Color.argb(238, 127, 29, 29)
            }
        }
    }

    private fun startEnterAnimation() {
        cancelAnimation()
        alpha = 0f
        animProgress = 0.85f
        val animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = ENTER_ANIM_MS
            interpolator = DecelerateInterpolator()
            addUpdateListener { va ->
                val p = va.animatedValue as Float
                alpha = p
                animProgress = 0.88f + 0.12f * p
                invalidate()
            }
        }
        activeAnimator = animator
        animator.start()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val b = targetBounds ?: return
        if (!b.isValid) return

        val cx = b.centerX.toFloat()
        val cy = b.centerY.toFloat()
        val halfW = (b.width / 2f) * animProgress
        val halfH = (b.height / 2f) * animProgress

        if (b.preferCircle) {
            val radius = maxOf(halfW, halfH)
            canvas.drawCircle(cx, cy, radius, fillPaint)
            canvas.drawCircle(cx, cy, radius, strokePaint)
        } else {
            val corner = 14f * density
            rect.set(cx - halfW, cy - halfH, cx + halfW, cy + halfH)
            canvas.drawRoundRect(rect, corner, corner, fillPaint)
            canvas.drawRoundRect(rect, corner, corner, strokePaint)
        }

        if (labelText.isBlank()) return
        val hPad = 12f * density
        val vPad = 6f * density
        val gap = 8f * density
        val textW = textPaint.measureText(labelText)
        val fm = textPaint.fontMetrics
        val textH = fm.descent - fm.ascent
        val pillW = textW + hPad * 2f
        val pillH = textH + vPad * 2f

        val maxLeft = (width - pillW - 8f * density).coerceAtLeast(8f * density)
        val pillLeft = (cx - pillW / 2f).coerceIn(8f * density, maxLeft)
        val placeAbove = b.shouldPlaceLabelAbove(height, (pillH + gap + 8f * density).toInt())
        val pillTop = if (placeAbove) {
            (b.top - gap - pillH).coerceAtLeast(8f * density)
        } else {
            (b.bottom + gap).coerceAtMost((height - pillH - 8f * density).coerceAtLeast(8f * density))
        }

        labelRect.set(pillLeft, pillTop, pillLeft + pillW, pillTop + pillH)
        canvas.drawRoundRect(labelRect, pillH / 2f, pillH / 2f, badgePaint)
        val baseline = pillTop + vPad - fm.ascent
        canvas.drawText(labelText, pillLeft + hPad, baseline, textPaint)
    }

    companion object {
        private const val ENTER_ANIM_MS = 160L
        private const val EXIT_ANIM_MS = 120L
    }
}
