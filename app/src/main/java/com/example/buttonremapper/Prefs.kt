package com.example.buttonremapper

import android.content.Context

object Prefs {
    const val NONE = 0        // normal button behaviour
    const val POWER = 1       // lock screen / wake screen
    const val SHOT = 2        // screenshot
    const val HOME = 3
    const val BACK = 4
    const val RECENTS = 5
    const val NOTIF = 6

    val labels = arrayOf(
        "Normal (change volume)",
        "Power button (lock / wake)",
        "Take screenshot",
        "Home",
        "Back",
        "Recent apps",
        "Notifications"
    )

    const val KEY_UP = "up"
    const val KEY_DOWN = "down"
    const val KEY_BOTH = "both"

    private fun sp(c: Context) = c.getSharedPreferences("remap", Context.MODE_PRIVATE)

    fun enabled(c: Context) = sp(c).getBoolean("enabled", true)
    fun setEnabled(c: Context, v: Boolean) = sp(c).edit().putBoolean("enabled", v).apply()

    fun keepAlive(c: Context) = sp(c).getBoolean("keepalive", true)
    fun setKeepAlive(c: Context, v: Boolean) = sp(c).edit().putBoolean("keepalive", v).apply()

    fun wave(c: Context) = sp(c).getBoolean("wave", true)
    fun setWave(c: Context, v: Boolean) = sp(c).edit().putBoolean("wave", v).apply()
    fun shake(c: Context) = sp(c).getBoolean("shake", true)
    fun setShake(c: Context, v: Boolean) = sp(c).edit().putBoolean("shake", v).apply()

    // 2-finger hold on the edge strip -> volume slider
    fun twoFinger(c: Context) = sp(c).getBoolean("twofinger", true)
    fun setTwoFinger(c: Context, v: Boolean) = sp(c).edit().putBoolean("twofinger", v).apply()
    fun showStrip(c: Context) = sp(c).getBoolean("showstrip", true)
    fun setShowStrip(c: Context, v: Boolean) = sp(c).edit().putBoolean("showstrip", v).apply()
    /** 0 = right edge, 1 = left edge */
    fun side(c: Context) = sp(c).getInt("side", 0)
    fun setSide(c: Context, v: Int) = sp(c).edit().putInt("side", v).apply()

    fun get(c: Context, key: String): Int {
        val def = when (key) {
            KEY_UP -> POWER
            KEY_BOTH -> SHOT
            else -> NONE
        }
        return sp(c).getInt(key, def)
    }

    fun set(c: Context, key: String, v: Int) = sp(c).edit().putInt(key, v).apply()
}
