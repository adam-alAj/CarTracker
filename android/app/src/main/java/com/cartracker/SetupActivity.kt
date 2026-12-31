package com.cartracker

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.InputType
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** One-time provisioning screen. The tracker itself has no UI. */
class SetupActivity : Activity() {

    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (20 * resources.displayMetrics.density).toInt()
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad * 3, pad, pad)
        }
        val code = EditText(this).apply {
            hint = "Paste setup code"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        status = TextView(this)

        column.addView(code)
        column.addView(button("1. Save code") {
            if (Credentials.parse(code.text.toString()) == null) {
                toast("That is not a valid setup code")
            } else {
                Store.save(this, code.text.toString())
                code.text.clear()
                refresh()
            }
        })
        column.addView(button("2. Allow location and notifications") {
            val wanted = mutableListOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION,
            )
            if (Build.VERSION.SDK_INT >= 33) wanted += Manifest.permission.POST_NOTIFICATIONS
            requestPermissions(wanted.toTypedArray(), 1)
        })
        column.addView(button("3. Allow location all the time") {
            if (!TrackerService.hasFineLocation(this)) toast("Do step 2 first")
            else requestPermissions(arrayOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION), 2)
        })
        column.addView(button("4. Turn off battery optimisation") { ignoreBatteryOptimisation() })
        column.addView(button("5. Start tracking") {
            if (Store.credentials(this) == null || !TrackerService.hasFineLocation(this)) {
                toast("Do steps 1 and 2 first")
            } else {
                TrackerService.start(this)
                toast("Tracking started")
            }
        })
        column.addView(status)
        setContentView(ScrollView(this).apply { addView(column) })
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) =
        refresh()

    private fun refresh() {
        fun mark(ok: Boolean) = if (ok) "✓" else "✗"
        val power = getSystemService(PowerManager::class.java)
        status.text = listOf(
            "${mark(Store.credentials(this) != null)} Setup code saved",
            "${mark(TrackerService.hasFineLocation(this))} Precise location",
            "${mark(TrackerService.canRunFromBackground(this))} Location all the time (needed after reboot)",
            "${mark(power.isIgnoringBatteryOptimizations(packageName))} Battery optimisation off",
            "",
            "Also enable Autostart for CarTracker in the Xiaomi settings.",
        ).joinToString("\n")
    }

    @SuppressLint("BatteryLife") // Sideloaded single-purpose tracker.
    private fun ignoreBatteryOptimisation() {
        startActivity(
            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))
        )
    }

    private fun button(label: String, action: () -> Unit): View = Button(this).apply {
        text = label
        isAllCaps = false
        setOnClickListener { action() }
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()
}
