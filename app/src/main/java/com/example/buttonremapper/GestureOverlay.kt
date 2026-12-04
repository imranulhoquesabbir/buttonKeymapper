package com.example.buttonremapper

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.Toast
import kotlin.math.abs

/**
 * Small floating volume button (a little circle).
 *  - Tap it  -> the system volume slider opens.
 *  - Drag it -> moves it anywhere; it snaps to the nearest screen edge and
 *               remembers its position.
 * Everything outside the small circle works normally.
 */
class GestureOverlay(private val svc: ButtonService) {

    companion object {
        const val SIZE_DP = 36
    }

    private val wm = svc.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var view: Bubble? = null
    private var lp: WindowManager.LayoutParams? = null
    var status: String = "not created yet"

    private fun sizePx() = (SIZE_DP * svc.resources.displayMetrics.density).toInt()

    /** (Re)create the bubble according to current settings and screen size. */
    fun refresh() {
        hide()
        if (!Prefs.bubble(svc)) { status = "OFF (switch is off)"; return }
        val dm = svc.resources.displayMetrics
        val size = sizePx()
        var x = Prefs.bubbleX(svc)
        var y = Prefs.bubbleY(svc)
        if (x < 0 || y < 0) {                       // first time: right edge, lower middle
            x = dm.widthPixels - size
            y = dm.heightPixels * 60 / 100
        }
        x = x.coerceIn(0, maxOf(0, dm.widthPixels - size))
        y = y.coerceIn(0, maxOf(0, dm.heightPixels - size))

        val p = WindowManager.LayoutParams(
            size, size,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.LEFT
            this.x = x
            this.y = y
        }
        val v = Bubble(svc, p)
        try {
            wm.addView(v, p)
            view = v
            lp = p
            status = "CREATED OK (small button, " + size + " px)"
        } catch (e: Exception) {
            status = "ERROR: " + e.javaClass.simpleName + " " + (e.message ?: "")
            Toast.makeText(svc, "Button error: " + e.javaClass.simpleName, Toast.LENGTH_LONG).show()
        }
    }

    fun hide() {
        view?.let { try { wm.removeView(it) } catch (_: Exception) { } }
        view = null
        lp = null
    }

    private inner class Bubble(c: Context, private val p: WindowManager.LayoutParams) : View(c) {
        private val slop = ViewConfiguration.get(c).scaledTouchSlop.toFloat()
        private val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x99202020.toInt() }
        private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xCCFFFFFF.toInt(); style = Paint.Style.STROKE; strokeWidth = 2f
        }
        private val icon = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xEEFFFFFF.toInt() }
        private val speaker = Path()

        private var downRawX = 0f
        private var downRawY = 0f
        private var startX = 0
        private var startY = 0
        private var dragging = false

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            val r = w / 2f
            canvas.drawCircle(r, h / 2f, r - 1f, bg)
            canvas.drawCircle(r, h / 2f, r - 2f, ring)
            // little speaker icon
            speaker.reset()
            val u = w / 36f
            speaker.moveTo(10 * u, 14 * u)
            speaker.lineTo(15 * u, 14 * u)
            speaker.lineTo(21 * u, 9 * u)
            speaker.lineTo(21 * u, 27 * u)
            speaker.lineTo(15 * u, 22 * u)
            speaker.lineTo(10 * u, 22 * u)
            speaker.close()
            canvas.drawPath(speaker, icon)
            icon.style = Paint.Style.STROKE
            icon.strokeWidth = 2f * u
            canvas.drawArc(18 * u, 12 * u, 28 * u, 24 * u, -50f, 100f, false, icon)
            icon.style = Paint.Style.FILL
        }

        override fun onTouchEvent(e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = e.rawX; downRawY = e.rawY
                    startX = p.x; startY = p.y
                    dragging = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downRawX
                    val dy = e.rawY - downRawY
                    if (!dragging && (abs(dx) > slop || abs(dy) > slop)) dragging = true
                    if (dragging) {
                        val dm = resources.displayMetrics
                        p.x = (startX + dx).toInt().coerceIn(0, maxOf(0, dm.widthPixels - p.width))
                        p.y = (startY + dy).toInt().coerceIn(0, maxOf(0, dm.heightPixels - p.height))
                        try { wm.updateViewLayout(this, p) } catch (_: Exception) { }
                    }
                }
                MotionEvent.ACTION_UP -> {
                    if (dragging) {
                        // snap to the nearest side edge and remember
                        val dm = resources.displayMetrics
                        p.x = if (p.x + p.width / 2 < dm.widthPixels / 2) 0 else dm.widthPixels - p.width
                        try { wm.updateViewLayout(this, p) } catch (_: Exception) { }
                        Prefs.setBubblePos(svc, p.x, p.y)
                    } else {
                        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                        svc.showVolumePanel()
                    }
                }
                MotionEvent.ACTION_CANCEL -> dragging = false
            }
            return true
        }
    }
}
