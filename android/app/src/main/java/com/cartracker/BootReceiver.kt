package com.cartracker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) return
        // Android 14+ only allows a location service to start from here with "Allow all the time".
        if (Store.credentials(context) != null && TrackerService.canRunFromBackground(context)) {
            TrackerService.start(context)
        }
    }
}
