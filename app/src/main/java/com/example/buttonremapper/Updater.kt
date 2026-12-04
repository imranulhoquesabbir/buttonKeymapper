package com.example.buttonremapper

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.widget.Toast
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Checks GitHub Releases for a newer build, downloads it and starts the install. */
object Updater {
    const val REPO = "imranulhoquesabbir/buttonKeymapper"
    const val ACTION = "com.example.buttonremapper.INSTALL_RESULT"

    class Info(val build: Int, val url: String)

    /** Build number of the installed app (= GitHub Actions run number). */
    fun currentBuild(c: Context): Int =
        c.packageManager.getPackageInfo(c.packageName, 0).longVersionCode.toInt()

    private fun open(url: String): HttpURLConnection {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 15000
        conn.readTimeout = 30000
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("User-Agent", "ButtonRemapper-Updater")
        return conn
    }

    /** Call from a background thread. Returns null if there is no release yet.
     *  Uses the plain github.com redirect (not the API), so there is no rate limit. */
    fun fetchLatest(): Info? {
        val conn = URL("https://github.com/$REPO/releases/latest").openConnection() as HttpURLConnection
        conn.connectTimeout = 15000
        conn.readTimeout = 30000
        conn.instanceFollowRedirects = false
        conn.setRequestProperty("User-Agent", "ButtonRemapper-Updater")
        val code = conn.responseCode
        val loc = conn.getHeaderField("Location") ?: ""
        conn.disconnect()
        if (code !in 300..399) {
            if (code == 404) return null
            throw Exception("GitHub error $code")
        }
        val marker = "/releases/tag/"
        if (!loc.contains(marker)) return null
        val tag = loc.substringAfter(marker).substringBefore("?").trim('/')
        val build = tag.removePrefix("build-").toIntOrNull() ?: return null
        return Info(build, "https://github.com/$REPO/releases/download/$tag/app-debug.apk")
    }

    /** Call from a background thread. */
    fun download(c: Context, url: String): File {
        val f = File(c.cacheDir, "update.apk")
        val conn = open(url)
        conn.setRequestProperty("Accept", "application/octet-stream")
        if (conn.responseCode != 200) throw Exception("Download error ${conn.responseCode}")
        conn.inputStream.use { inp -> f.outputStream().use { out -> inp.copyTo(out) } }
        return f
    }

    /** Hands the APK to Android's installer. */
    fun install(c: Context, apk: File) {
        val pi = c.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(c.packageName)
        if (Build.VERSION.SDK_INT >= 31) {
            // Android 12+: update without a confirm dialog when allowed
            params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = pi.createSession(params)
        pi.openSession(id).use { s ->
            apk.inputStream().use { inp ->
                s.openWrite("app", 0, apk.length()).use { out ->
                    inp.copyTo(out)
                    s.fsync(out)
                }
            }
            val intent = Intent(c, InstallReceiver::class.java).setAction(ACTION)
            val pend = PendingIntent.getBroadcast(
                c, id, intent,
                PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            s.commit(pend.intentSender)
        }
    }
}

class InstallReceiver : BroadcastReceiver() {
    @Suppress("DEPRECATION")
    override fun onReceive(c: Context, i: Intent) {
        when (i.getIntExtra(PackageInstaller.EXTRA_STATUS, -1)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = i.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                if (confirm != null) {
                    confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    try { c.startActivity(confirm) } catch (_: Exception) { }
                }
            }
            PackageInstaller.STATUS_SUCCESS -> { }
            else -> {
                val msg = i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "unknown error"
                Toast.makeText(c, "Update failed: $msg", Toast.LENGTH_LONG).show()
            }
        }
    }
}
