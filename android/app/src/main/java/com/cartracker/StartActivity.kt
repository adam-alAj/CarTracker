package com.cartracker

import android.app.Activity
import android.os.Bundle
import android.util.Log

/** Invisible entry point: starts tracking and closes at once. There is no UI. */
class StartActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        when {
            Store.credentials(this) == null -> Log.w(TrackerService.TAG, "No setup code in this APK")
            !TrackerService.hasFineLocation(this) -> Log.w(TrackerService.TAG, "Location permission not granted")
            else -> TrackerService.start(this)
        }
        finish()
    }
}
