package com.cartracker

import android.content.Context

/** Credentials live in app-private storage; backups are disabled in the manifest. */
object Store {
    private fun prefs(c: Context) = c.getSharedPreferences("cartracker", Context.MODE_PRIVATE)

    fun credentials(c: Context): Credentials? =
        prefs(c).getString("code", null)?.let(Credentials::parse)

    fun save(c: Context, code: String) {
        prefs(c).edit().putString("code", code.trim()).apply()
    }
}
