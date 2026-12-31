package com.cartracker

import android.content.Context
import java.io.IOException

/**
 * The setup code is packed into the APK as assets/setup.txt after the build
 * (tools/embed_setup.sh), so it is never in the source repository or CI output.
 */
object Store {
    fun credentials(c: Context): Credentials? = try {
        c.assets.open("setup.txt").bufferedReader().use { Credentials.parse(it.readText()) }
    } catch (e: IOException) {
        null
    }
}
