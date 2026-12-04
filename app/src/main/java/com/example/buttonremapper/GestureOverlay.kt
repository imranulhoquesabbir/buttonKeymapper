package com.example.buttonremapper

import android.content.Context
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import kotlin.math.hypot

/**
 * Invisible touch strip on the left/right screen edge.
 *
 * Android does not let an app watch touches over other apps, so we place a thin
 * transparent window on one edge. Because this window is NOT "split touch", once a
 * finger lands on it, every further finger (even far away on the screen) is also
 * delivered to it. So the gesture is:
 *     1 finger on the edge strip + 1 more finger ANYWHERE (or both on the strip)
 *     -> hold ~0.5 s -> system volume slider opens.
 * All other touches (outside the strip) go to apps normally.
 */
class GestureOverlay(private val svc: ButtonService) {

    companion object {
        const val HOLD_MS = 500L
        const val STRIP_WIDTH_DP = 28
        const val STRIP_HEIGHT_PERCENT = 40   // % of screen height
        const val STRIP_TOP_PERCENT = 40      // starts this % down from the top
    }

    private val wm = svc.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var view: TouchView? = null

    /** (Re)create the strip according to current settings and screen size. */
    fun refresh() {
        hide()
        if (!Prefs.twoFinger(svc)) return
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
        try {
            wm.addView(v, lp)
            view = v
        } catch (_: Exception) { }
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
                svc.showVolumePanel()
            }
        }

        fun cancelHold() {
            armed = false
            handler.removeCallbacks(hold)
        }

        override fun onTouchEvent(e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { fired = false; cancelHold() }
                MotionEvent.ACTION_POINTER_DOWN -> {
                    if (e.pointerCount == 2) {
                        for (i in 0..1) { sx[i] = e.getX(i); sy[i] = e.getY(i) }
                        fired = false
                        armed = true
                        handler.removeCallbacks(hold)
                        handler.postDelayed(hold, HOLD_MS)
                    } else {
                        cancelHold()
                    }
                }
                MotionEvent.ACTION_MOVE -> {
                    if (armed && !fired && e.pointerCount >= 2) {
                        for (i in 0..1) {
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
