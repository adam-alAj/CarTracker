package com.cartracker

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import java.net.HttpURLConnection
import java.net.URL
import java.text.DateFormat
import java.util.Date

/**
 * Sends the latest GPS fix every 30 s. Nothing is queued: after an outage only the
 * current position is sent. All work runs on one background thread.
 */
class TrackerService : Service(), LocationListener {

    private lateinit var thread: HandlerThread
    private lateinit var handler: Handler
    private lateinit var wakeLock: PowerManager.WakeLock
    private var last: Location? = null
    private var lastAttempt = 0L
    private var lastSuccess: Long? = null
    private var online = false
    private var started = false

    private val tick = object : Runnable {
        override fun run() {
            // A rejected secret will not fix itself, so back off.
            val delay = if (send()) INTERVAL_MS else REJECTED_INTERVAL_MS
            handler.removeCallbacks(this)
            handler.postDelayed(this, delay)
        }
    }

    // "Validated" means Android reached the internet, not merely that Wi-Fi is joined.
    private val network = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(n: Network, caps: NetworkCapabilities) {
            val now = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            if (now && !online && SystemClock.elapsedRealtime() - lastAttempt > 5_000) {
                handler.removeCallbacks(tick)
                handler.post(tick)
            }
            online = now
        }

        override fun onLost(n: Network) {
            online = false
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    @SuppressLint("MissingPermission", "WakelockTimeout")
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (started) return START_STICKY
        createChannel()
        try {
            startForeground(1, notification("Starting"), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } catch (e: RuntimeException) {
            // Permission missing or Android refused a background start.
            stopSelf()
            return START_NOT_STICKY
        }
        if (Store.credentials(this) == null || !hasFineLocation(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        started = true

        thread = HandlerThread("tracker").apply { start() }
        handler = Handler(thread.looper)
        // Keeps the 30 s cadence with the screen off. The phone is on vehicle power.
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "cartracker:tracking")
            .apply { acquire() }

        val lm = getSystemService(LocationManager::class.java)
        // GPS only: satellite positioning works without any internet connection.
        lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, GPS_INTERVAL_MS, 0f, this, thread.looper)
        getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(network, handler)
        handler.postDelayed(tick, 3_000)
        return START_STICKY
    }

    override fun onLocationChanged(location: Location) {
        last = location
    }

    // Some vendor builds still call these; the defaults are missing below Android 11.
    override fun onProviderEnabled(provider: String) {}
    override fun onProviderDisabled(provider: String) {}

    @Deprecated("Required below API 29")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}

    /** One attempt with short timeouts. Returns false only if the server rejected the credentials. */
    private fun send(): Boolean {
        val credentials = Store.credentials(this) ?: return false
        lastAttempt = SystemClock.elapsedRealtime()

        val location = last
        val fix = location?.let {
            Fix(
                it.latitude, it.longitude, it.time,
                if (it.hasSpeed()) it.speed else null,
                if (it.hasAccuracy()) it.accuracy else null,
            )
        }
        val age = location?.let { (SystemClock.elapsedRealtimeNanos() - it.elapsedRealtimeNanos) / 1_000_000 }
            ?: Long.MAX_VALUE

        val status = try {
            post(Report.json(credentials, fix, age))
        } catch (e: Exception) {
            -1
        }

        if (status in 200..299) lastSuccess = System.currentTimeMillis()
        val gps = if (age <= Report.FRESH_MILLIS) "GPS OK" else "Waiting for GPS"
        val server = when {
            status in 200..299 -> "sent"
            status == 401 || status == 403 -> "setup code rejected"
            status == -1 -> "no internet, will retry"
            else -> "server error $status"
        }
        val since = lastSuccess?.let { " · last OK " + DateFormat.getTimeInstance().format(Date(it)) } ?: ""
        getSystemService(NotificationManager::class.java).notify(1, notification("$gps · $server$since"))
        return status != 401 && status != 403
    }

    private fun post(body: String): Int {
        val conn = URL("${BuildConfig.SUPABASE_URL}/rest/v1/rpc/report_location")
            .openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 10_000
            conn.readTimeout = 10_000
            conn.doOutput = true
            conn.instanceFollowRedirects = false
            conn.setRequestProperty("apikey", BuildConfig.SUPABASE_KEY)
            conn.setRequestProperty("Content-Type", "application/json")
            val bytes = body.toByteArray()
            conn.setFixedLengthStreamingMode(bytes.size)
            conn.outputStream.use { it.write(bytes) }
            val code = conn.responseCode
            // Drain the response so the TLS connection can be reused.
            (if (code < 400) conn.inputStream else conn.errorStream)?.use { it.readBytes() }
            return code
        } catch (e: Exception) {
            conn.disconnect()
            throw e
        }
    }

    private fun createChannel() {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Tracking", NotificationManager.IMPORTANCE_LOW)
        )
    }

    private fun notification(text: String): Notification =
        Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_car)
            .setContentTitle("CarTracker")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(
                PendingIntent.getActivity(
                    this, 0, Intent(this, SetupActivity::class.java), PendingIntent.FLAG_IMMUTABLE
                )
            )
            .build()

    override fun onDestroy() {
        if (started) {
            getSystemService(LocationManager::class.java).removeUpdates(this)
            getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(network)
            thread.quitSafely()
            wakeLock.release()
        }
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "tracking"
        private const val INTERVAL_MS = 30_000L
        private const val REJECTED_INTERVAL_MS = 300_000L
        private const val GPS_INTERVAL_MS = 10_000L

        fun hasFineLocation(c: Context) =
            c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

        fun canRunFromBackground(c: Context) = hasFineLocation(c) &&
            c.checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED

        fun start(c: Context) {
            c.startForegroundService(Intent(c, TrackerService::class.java))
        }
    }
}
