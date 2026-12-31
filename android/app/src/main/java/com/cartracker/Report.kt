package com.cartracker

import java.time.Instant
import java.util.Locale
import java.util.UUID

/** Plain Kotlin (no Android imports) so it can be unit tested on the JVM. */
data class Credentials(val deviceId: String, val secret: String) {
    companion object {
        /** Setup code format: "<device uuid>.<secret>". */
        fun parse(code: String): Credentials? {
            val parts = code.trim().split('.', limit = 2)
            if (parts.size != 2) return null
            val (id, secret) = parts
            if (runCatching { UUID.fromString(id).toString() }.getOrNull() != id.lowercase(Locale.ROOT)) return null
            if (!secret.matches(Regex("[A-Za-z0-9_-]{32,128}"))) return null
            return Credentials(id.lowercase(Locale.ROOT), secret)
        }
    }
}

data class Fix(
    val latitude: Double,
    val longitude: Double,
    val timeMillis: Long,
    val speed: Float?,
    val accuracy: Float?,
)

object Report {
    /** A fix older than this means GPS is currently unavailable. */
    const val FRESH_MILLIS = 45_000L

    /** JSON body for the report_location RPC. All inputs are validated or numeric, so no escaping is needed. */
    fun json(c: Credentials, fix: Fix?, fixAgeMillis: Long): String {
        val gpsOk = fix != null && fixAgeMillis <= FRESH_MILLIS
        val b = StringBuilder()
        b.append("{\"p_device_id\":\"").append(c.deviceId)
            .append("\",\"p_secret\":\"").append(c.secret)
            .append("\",\"p_gps_ok\":").append(gpsOk)
        if (fix != null && fix.latitude in -90.0..90.0 && fix.longitude in -180.0..180.0) {
            b.append(",\"p_latitude\":").append(fix.latitude)
                .append(",\"p_longitude\":").append(fix.longitude)
                .append(",\"p_recorded_at\":\"").append(Instant.ofEpochMilli(fix.timeMillis)).append('"')
            fix.speed?.takeIf { it in 0f..150f }?.let { b.append(",\"p_speed\":").append(it) }
            fix.accuracy?.takeIf { it in 0f..100_000f }?.let { b.append(",\"p_accuracy\":").append(it) }
        }
        return b.append('}').toString()
    }
}
