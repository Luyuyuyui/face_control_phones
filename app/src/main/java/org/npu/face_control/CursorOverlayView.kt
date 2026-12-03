package org.npu.face_control

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Build
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.WindowManager

/** Visual-only overlay. The arrow's tip is the exact screen touch coordinate. */
class CursorOverlayView(context: Context) : View(context) {
    private val density = resources.displayMetrics.density
    private val screenLocation = IntArray(2)
    private var pointerX = Float.NaN
    private var pointerY = Float.NaN
    private var clickTarget: Rect? = null
    private var longClickTarget: Rect? = null
    private var clickedAt = -1L
    private var clickedX = 0f
    private var clickedY = 0f

    private val arrow = Path().apply {
        moveTo(0f, 0f)
        lineTo(26f, 15f)
        quadTo(28f, 16.3f, 25.7f, 17f)
        lineTo(17.7f, 19.2f)
        lineTo(22f, 26.8f)
        quadTo(23f, 28.7f, 21.1f, 29.8f)
        lineTo(18.4f, 31.4f)
        quadTo(16.6f, 32.5f, 15.5f, 30.7f)
        lineTo(11.2f, 23.2f)
        lineTo(6f, 28.7f)
        quadTo(4.2f, 30.6f, 3.6f, 28.1f)
        close()
    }
    private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(91, 48, 38)
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeWidth = 2f
    }
    private val halo = Paint(outline).apply {
        color = Color.rgb(255, 248, 239)
        strokeWidth = 4.5f
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(255, 193, 153) }
    private val eye = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = outline.color }
    private val cheek = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(213, 120, 106) }
    private val focusStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
    }
    private val focusFill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pulseHalo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4f * density
    }
    private val pulseStroke = Paint(pulseHalo).apply { strokeWidth = 2f * density }

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun updateTarget(x: Float, y: Float) {
        if (!x.isFinite() || !y.isFinite() || (x == pointerX && y == pointerY)) return
        pointerX = x
        pointerY = y
        invalidate()
    }

    fun updateHitTest(click: Rect?, longClick: Rect?) {
        if (clickTarget == click && longClickTarget == longClick) return
        clickTarget = click
        longClickTarget = longClick
        invalidate()
    }

    fun showClickFeedback(x: Float, y: Float) {
        clickedX = x
        clickedY = y
        clickedAt = SystemClock.uptimeMillis()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!pointerX.isFinite() || !pointerY.isFinite()) return

        // Keep the pointer aligned when a device offsets the overlay around system bars.
        getLocationOnScreen(screenLocation)
        val x = pointerX - screenLocation[0]
        val y = pointerY - screenLocation[1]
        canvas.save()
        canvas.translate(-screenLocation[0].toFloat(), -screenLocation[1].toFloat())
        drawTarget(canvas, longClickTarget, Color.rgb(147, 63, 40), Color.argb(26, 255, 179, 141))
        drawTarget(canvas, clickTarget, Color.rgb(64, 96, 56), Color.argb(24, 187, 216, 154))
        val elapsed = SystemClock.uptimeMillis() - clickedAt
        val pulsing = clickedAt >= 0L && elapsed < CLICK_FEEDBACK_MS
        if (pulsing) {
            val progress = elapsed.toFloat() / CLICK_FEEDBACK_MS
            val radius = (5f + 15f * progress) * density
            val alpha = ((1f - progress) * 230f).toInt()
            pulseHalo.color = Color.argb(alpha, 255, 248, 239)
            pulseStroke.color = Color.argb(alpha, 153, 64, 38)
            canvas.drawCircle(clickedX, clickedY, radius, pulseHalo)
            canvas.drawCircle(clickedX, clickedY, radius, pulseStroke)
            postInvalidateOnAnimation()
        }
        canvas.restore()

        canvas.save()
        canvas.translate(x, y)
        // Keep the pointer visible along the right and bottom edges without moving its tip.
        val scaleX = if (x + 32f * density > width && x >= 32f * density) -density else density
        val scaleY = if (y + 36f * density > height && y >= 36f * density) -density else density
        val pressed = pulsing && elapsed < 125L
        val pressScale = if (pressed) .88f + .12f * (elapsed / 125f) else 1f
        canvas.scale(scaleX * pressScale, scaleY * pressScale)
        fill.color = if (pressed) Color.rgb(255, 163, 120) else Color.rgb(255, 193, 153)
        canvas.drawPath(arrow, halo)
        canvas.drawPath(arrow, fill)
        canvas.drawPath(arrow, outline)
        if (pressed) {
            canvas.drawOval(7.2f, 12.9f, 10.2f, 14f, eye)
            canvas.drawOval(11.7f, 14.8f, 14.7f, 15.9f, eye)
        } else {
            canvas.drawCircle(8.7f, 13.4f, 1.15f, eye)
            canvas.drawCircle(13.2f, 15.3f, 1.15f, eye)
        }
        canvas.drawOval(6.6f, 16.1f, 9.8f, 17.7f, cheek)
        canvas.restore()
    }

    private fun drawTarget(canvas: Canvas, target: Rect?, strokeColor: Int, fillColor: Int) {
        if (target == null || !target.contains(pointerX.toInt(), pointerY.toInt())) return
        focusStroke.color = strokeColor
        focusFill.color = fillColor
        val radius = 8f * density
        val left = target.left.toFloat()
        val top = target.top.toFloat()
        val right = target.right.toFloat()
        val bottom = target.bottom.toFloat()
        canvas.drawRoundRect(left, top, right, bottom, radius, radius, focusFill)
        canvas.drawRoundRect(left, top, right, bottom, radius, radius, focusStroke)
    }

    fun removeFromWindow() {
        if (!isAttachedToWindow) return
        val manager = context.getSystemService(WindowManager::class.java)
        manager.removeView(this)
    }

    companion object {
        private const val CLICK_FEEDBACK_MS = 240L

        fun createAndAttach(service: AccessibilityService): CursorOverlayView {
            val view = CursorOverlayView(service)
            val params = WindowManager.LayoutParams().apply {
                type = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
                flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) setFitInsetsTypes(0)
                format = PixelFormat.TRANSLUCENT
                width = WindowManager.LayoutParams.MATCH_PARENT
                height = WindowManager.LayoutParams.MATCH_PARENT
                gravity = Gravity.TOP or Gravity.START
            }
            service.getSystemService(WindowManager::class.java).addView(view, params)
            return view
        }
    }
}
