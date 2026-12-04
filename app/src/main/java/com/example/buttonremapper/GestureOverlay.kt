package com.example.buttonremapper

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.Toast
import kotlin.math.hypot

/**
 * Touch strip on the left/right screen edge (blue when "Show strip" is on).
 *
 * Android does not let an app watch touches over other apps, so we place a thin
 * window on one edge. Ways to open the volume slider:
 *   - 2 fingers on the strip (or 1 on the strip + 1 anywhere, on phones that allow it),
 *     hold ~0.5 s
 *   - 1 finger on the strip, hold ~1 s
 * All touches outside the strip go to apps normally.
 */
class GestureOverlay(private val svc: ButtonService) {

    companion object {
        const val HOLD_MS = 500L          // two fingers
        const val SINGLE_HOLD_MS = 1000L  // one finger
        const val STRIP_WIDTH_DP = 48
        const val STRIP_HEIGHT_PERCENT = 40   // % of screen height
        const val STRIP_TOP_PERCENT = 40      // starts this % down from the top
    }

    private val wm = svc.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var view: TouchView? = null
    var status: String = "not created yet"

    /** (Re)create the strip according to current settings and screen size. */
    fun refresh() {
        hide()
        if (!Prefs.twoFinger(svc)) { status = "OFF (switch is off)"; return }
        val dm = svc.resources.displayMetrics
        val lp = WindowManager.LayoutParams(
            (STRIP_WIDTH_DP * dm.density).toInt(),
            dm.heightPixels * STRIP_HEIGHT_PERCENT / 100,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or (if (Prefs.side(svc) == 0) Gravity.RIGHT else Gravity.LEFT)
            x = 0
            y = dm.heightPixels * STRIP_TOP_PERCENT / 100
        }
        val v = TouchView(svc)
        if (Prefs.showStrip(svc)) v.setBackgroundColor(Color.argb(70, 0, 120, 255))
        try {
            wm.addView(v, lp)
            view = v
            status = "CREATED OK (" + lp.width + "x" + lp.height + " px)"
        } catch (e: Exception) {
            status = "ERROR: " + e.javaClass.simpleName + " " + (e.message ?: "")
            Toast.makeText(svc, "Strip error: " + e.javaClass.simpleName, Toast.LENGTH_LONG).show()
        }
    }

    fun hide() {
        view?.let {
            it.cancelHold()
            try { wm.removeView(it) } catch (_: Exception) { }
        }
        view = null
    }

    private inner class TouchView(c: Context) : View(c) {
        private val handler = Handler(Looper.getMainLooper())
        private val slop = ViewConfiguration.get(c).scaledTouchSlop * 2f
        private val sx = FloatArray(2)
        private val sy = FloatArray(2)
        private var armed = false
        private var fired = false

        private val hold = Runnable {
            if (armed && !fired) {
                fired = true
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                Toast.makeText(svc, "Volume", Toast.LENGTH_SHORT).show()
                svc.showVolumePanel()
            }
        }

        fun cancelHold() {
            armed = false
            handler.removeCallbacks(hold)
        }

        private fun arm(ms: Long) {
            armed = true
            handler.removeCallbacks(hold)
            handler.postDelayed(hold, ms)
        }

        override fun onTouchEvent(e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    fired = false
                    sx[0] = e.getX(0); sy[0] = e.getY(0)
                    arm(SINGLE_HOLD_MS)
                }
                MotionEvent.ACTION_POINTER_DOWN -> {
                    if (e.pointerCount == 2) {
                        for (i in 0..1) { sx[i] = e.getX(i); sy[i] = e.getY(i) }
                        if (!fired) arm(HOLD_MS)
                    } else {
                        cancelHold()
                    }
                }
                MotionEvent.ACTION_MOVE -> {
                    if (armed && !fired) {
                        for (i in 0 until minOf(e.pointerCount, 2)) {
                            if (hypot(e.getX(i) - sx[i], e.getY(i) - sy[i]) > slop) {
                                cancelHold()
                                break
                            }
                        }
                    }
                }
                MotionEvent.ACTION_POINTER_UP,
                MotionEvent.ACTION_UP,
                MotionEvent.ACTION_CANCEL -> cancelHold()
            }
            return true
        }
    }
}
