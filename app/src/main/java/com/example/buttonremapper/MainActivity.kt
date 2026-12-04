package com.example.buttonremapper

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView

class MainActivity : Activity() {

    private lateinit var status: TextView
    private lateinit var stripStatus: TextView
    private lateinit var updateStatus: TextView
    private var autoChecked = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (16 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        setContentView(ScrollView(this).apply { addView(root) })

        root.addView(TextView(this).apply {
            val ver = try { packageManager.getPackageInfo(packageName, 0).versionName } catch (_: Exception) { "?" }
            text = "Button Remapper v" + ver
            textSize = 24f
        })

        updateStatus = TextView(this).apply { setPadding(0, pad / 2, 0, pad / 2) }
        root.addView(Button(this).apply {
            text = "Check for update"
            setOnClickListener { checkUpdate() }
        })
        root.addView(updateStatus)

        status = TextView(this).apply { setPadding(0, pad, 0, pad) }
        root.addView(status)

        stripStatus = TextView(this).apply { setPadding(0, 0, 0, pad) }
        root.addView(stripStatus)

        root.addView(Button(this).apply {
            text = "Open Accessibility settings (turn service ON / OFF)"
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        })

        root.addView(Switch(this).apply {
            text = "Remapping enabled"
            isChecked = Prefs.enabled(this@MainActivity)
            setPadding(0, pad, 0, pad)
            setOnCheckedChangeListener { _, v -> Prefs.setEnabled(this@MainActivity, v) }
        })

        root.addView(Switch(this).apply {
            text = "Wake screen with button when screen is OFF (silent media trick, shows a notification)"
            isChecked = Prefs.keepAlive(this@MainActivity)
            setPadding(0, 0, 0, pad)
            setOnCheckedChangeListener { _, v ->
                Prefs.setKeepAlive(this@MainActivity, v)
                val i = Intent(this@MainActivity, KeepAliveService::class.java)
                if (v) {
                    if (android.os.Build.VERSION.SDK_INT >= 33) {
                        requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
                    }
                    startForegroundService(i)
                } else stopService(i)
            }
        })

        root.addView(Switch(this).apply {
            text = "Wake screen when hand waved over top / phone taken out of pocket"
            isChecked = Prefs.wave(this@MainActivity)
            setPadding(0, 0, 0, pad)
            setOnCheckedChangeListener { _, v -> Prefs.setWave(this@MainActivity, v); restartKeep() }
        })
        root.addView(Switch(this).apply {
            text = "Wake screen by shaking the phone (uses more battery)"
            isChecked = Prefs.shake(this@MainActivity)
            setPadding(0, 0, 0, pad)
            setOnCheckedChangeListener { _, v -> Prefs.setShake(this@MainActivity, v); restartKeep() }
        })

        root.addView(Switch(this).apply {
            text = "Two-finger hold opens volume slider (use the invisible strip on the screen edge)"
            isChecked = Prefs.twoFinger(this@MainActivity)
            setPadding(0, 0, 0, pad)
            setOnCheckedChangeListener { _, v ->
                Prefs.setTwoFinger(this@MainActivity, v)
                ButtonService.instance?.refreshOverlay()
            }
        })
        root.addView(Switch(this).apply {
            text = "Show the strip (blue) so you can see where it is"
            isChecked = Prefs.showStrip(this@MainActivity)
            setPadding(0, 0, 0, pad)
            setOnCheckedChangeListener { _, v ->
                Prefs.setShowStrip(this@MainActivity, v)
                ButtonService.instance?.refreshOverlay()
            }
        })
        root.addView(TextView(this).apply { text = "Strip position:" })
        root.addView(Spinner(this).apply {
            adapter = ArrayAdapter(
                this@MainActivity,
                android.R.layout.simple_spinner_dropdown_item,
                arrayOf("Right edge", "Left edge")
            )
            setSelection(Prefs.side(this@MainActivity))
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                    if (pos != Prefs.side(this@MainActivity)) {
                        Prefs.setSide(this@MainActivity, pos)
                        ButtonService.instance?.refreshOverlay()
                    }
                }
                override fun onNothingSelected(p: AdapterView<*>?) {}
            }
        })
        root.addView(TextView(this).apply {
            setPadding(0, pad / 2, 0, pad)
            text = "How: touch the strip on the screen edge and hold. 2 fingers on the strip = 0.5 s, " +
                "1 finger = 1 s. The volume slider opens and a 'Volume' message appears."
        })

        addRow(root, "Volume UP press does:", Prefs.KEY_UP)
        addRow(root, "Volume DOWN press does:", Prefs.KEY_DOWN)
        addRow(root, "Volume UP + DOWN together does:", Prefs.KEY_BOTH)

        root.addView(TextView(this).apply {
            setPadding(0, pad, 0, 0)
            text = "To restore normal buttons: switch 'Remapping enabled' off, " +
                "or turn the service off in Accessibility settings, or uninstall the app."
        })
    }

    private fun say(t: String) = runOnUiThread { updateStatus.text = t }

    /** Looks for a newer build on GitHub, downloads it and starts the install. */
    private fun checkUpdate() {
        say("Checking for update…")
        Thread {
            try {
                val info = Updater.fetchLatest()
                val mine = Updater.currentBuild(this)
                if (info == null) {
                    say("No update found on GitHub (you have build $mine).")
                } else if (info.build <= mine) {
                    say("You are up to date (build $mine).")
                } else {
                    say("New build ${info.build} found. Downloading…")
                    val apk = Updater.download(this, info.url)
                    runOnUiThread {
                        if (!packageManager.canRequestPackageInstalls()) {
                            updateStatus.text = "Allow 'Install unknown apps' for Button Remapper, " +
                                "then come back and press 'Check for update' again."
                            startActivity(
                                Intent(
                                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                    android.net.Uri.parse("package:$packageName")
                                )
                            )
                        } else {
                            updateStatus.text = "Installing build ${info.build}… confirm if Android asks."
                            try { Updater.install(this, apk) }
                            catch (e: Exception) { updateStatus.text = "Install error: ${e.message}" }
                        }
                    }
                }
            } catch (e: Exception) {
                say("Update check failed: ${e.message}")
            }
        }.start()
    }

    private fun restartKeep() {
        val i = Intent(this, KeepAliveService::class.java)
        stopService(i)
        if (Prefs.enabled(this) && Prefs.keepAlive(this)) {
            try { startForegroundService(i) } catch (_: Exception) {}
        }
    }

    private fun addRow(root: LinearLayout, title: String, key: String) {
        val pad = (12 * resources.displayMetrics.density).toInt()
        root.addView(TextView(this).apply { text = title; setPadding(0, pad, 0, 0) })
        root.addView(Spinner(this).apply {
            adapter = ArrayAdapter(
                this@MainActivity,
                android.R.layout.simple_spinner_dropdown_item,
                Prefs.labels
            )
            setSelection(Prefs.get(this@MainActivity, key))
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                    Prefs.set(this@MainActivity, key, pos)
                }
                override fun onNothingSelected(p: AdapterView<*>?) {}
            }
        })
    }

    override fun onResume() {
        super.onResume()
        if (Prefs.enabled(this) && Prefs.keepAlive(this)) {
            try { startForegroundService(Intent(this, KeepAliveService::class.java)) } catch (_: Exception) {}
        }
        if (!autoChecked) { autoChecked = true; checkUpdate() }
        ButtonService.instance?.refreshOverlay()
        stripStatus.text = "Strip: " + (ButtonService.instance?.overlayStatus()
            ?: "service NOT running (turn Button Remapper ON in Accessibility settings)")
        val list = Settings.Secure.getString(
            contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: ""
        val on = list.contains(packageName) && list.contains("ButtonService")
        status.text = if (on) "Service status: ON ✅ (starts automatically after restart)"
        else "Service status: OFF ❌ — open Accessibility settings, find 'Button Remapper' and turn it on."
    }
}
