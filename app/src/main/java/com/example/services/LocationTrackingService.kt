package com.example.services

import android.Manifest
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Geocoder
import android.os.Build
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.LifeTrackApp
import com.example.MainActivity
import com.example.R
import com.example.data.local.AccuracyPreference
import com.example.data.local.PreferencesManager
import com.example.data.remote.LifeTrackRepository
import com.example.utils.DeviceStatusHelper
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.Locale
import kotlin.coroutines.resume

class LocationTrackingService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var fusedClient: FusedLocationProviderClient
    private lateinit var repository: LifeTrackRepository
    private lateinit var prefs: PreferencesManager
    private var locationCallback: LocationCallback? = null

    override fun onCreate() {
        super.onCreate()
        fusedClient = LocationServices.getFusedLocationProviderClient(this)
        repository = LifeTrackRepository(applicationContext)
        prefs = PreferencesManager(applicationContext)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START, ACTION_RESUME -> {
                startForeground(NOTIFICATION_ID, buildNotification("GPS tracking active"))
                TrackingStateHolder.updateStatus(TrackingStatus.ACTIVE)
                startLocationUpdates()
            }
            ACTION_PAUSE -> {
                stopLocationUpdates()
                TrackingStateHolder.updateStatus(TrackingStatus.PAUSED)
                startForeground(NOTIFICATION_ID, buildNotification("GPS tracking paused"))
            }
            ACTION_STOP -> {
                stopLocationUpdates()
                TrackingStateHolder.updateStatus(TrackingStatus.STOPPED)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
            else -> {
                startForeground(NOTIFICATION_ID, buildNotification("GPS tracking active"))
                TrackingStateHolder.updateStatus(TrackingStatus.ACTIVE)
                startLocationUpdates()
            }
        }
        return START_STICKY
    }

    private fun startLocationUpdates() {
        val hasFine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (!hasFine && !hasCoarse) {
            TrackingStateHolder.updateStatus(TrackingStatus.STOPPED)
            stopSelf()
            return
        }

        stopLocationUpdates()

        serviceScope.launch {
            val settings = prefs.settingsFlow.first()
            val intervalMs = (settings.updateIntervalSec.coerceAtLeast(5)) * 1000L
            val priority = when {
                settings.batterySaverMode || settings.accuracyMode == AccuracyPreference.BATTERY_SAVER ->
                    Priority.PRIORITY_LOW_POWER
                settings.accuracyMode == AccuracyPreference.BALANCED ->
                    Priority.PRIORITY_BALANCED_POWER_ACCURACY
                else -> Priority.PRIORITY_HIGH_ACCURACY
            }

            val request = LocationRequest.Builder(priority, intervalMs)
                .setMinUpdateIntervalMillis((intervalMs / 2).coerceAtLeast(3000L))
                .build()

            val callback = object : LocationCallback() {
                override fun onLocationResult(result: LocationResult) {
                    val loc = result.lastLocation ?: return
                    serviceScope.launch {
                        val address = reverseGeocode(loc.latitude, loc.longitude)
                        val nowMs = System.currentTimeMillis()
                        TrackingStateHolder.updateLocation(
                            latitude = loc.latitude,
                            longitude = loc.longitude,
                            address = address,
                            accuracy = loc.accuracy,
                            speed = if (loc.hasSpeed()) loc.speed else 0f,
                            updatedAtMs = nowMs
                        )
                        val battery = DeviceStatusHelper.getBatterySnapshot(applicationContext)
                        val online = DeviceStatusHelper.isOnline(applicationContext)
                        repository.recordGpsSample(
                            latitude = loc.latitude,
                            longitude = loc.longitude,
                            address = address,
                            accuracy = loc.accuracy,
                            speed = if (loc.hasSpeed()) loc.speed else 0f,
                            batteryLevel = battery.percentage,
                            charging = battery.charging,
                            isOnline = online
                        )
                    }
                }
            }
            locationCallback = callback
            try {
                fusedClient.requestLocationUpdates(request, callback, Looper.getMainLooper())
            } catch (_: SecurityException) {
                TrackingStateHolder.updateStatus(TrackingStatus.STOPPED)
                stopSelf()
            }
        }
    }

    private fun stopLocationUpdates() {
        locationCallback?.let {
            try {
                fusedClient.removeLocationUpdates(it)
            } catch (_: Exception) {
            }
        }
        locationCallback = null
    }

    private suspend fun reverseGeocode(lat: Double, lng: Double): String {
        if (!DeviceStatusHelper.isOnline(applicationContext)) {
            return String.format(Locale.US, "%.5f, %.5f (Offline)", lat, lng)
        }
        return try {
            val geocoder = Geocoder(applicationContext, Locale.getDefault())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                suspendCancellableCoroutine { cont ->
                    geocoder.getFromLocation(lat, lng, 1) { addresses ->
                        val addr = addresses.firstOrNull()
                        val text = listOfNotNull(
                            addr?.thoroughfare ?: addr?.featureName,
                            addr?.locality ?: addr?.subAdminArea,
                            addr?.adminArea
                        ).distinct().joinToString(", ")
                        if (cont.isActive) {
                            cont.resume(text.ifBlank { String.format(Locale.US, "%.5f, %.5f", lat, lng) })
                        }
                    }
                }
            } else {
                @Suppress("DEPRECATION")
                val addr = geocoder.getFromLocation(lat, lng, 1)?.firstOrNull()
                val text = listOfNotNull(
                    addr?.thoroughfare ?: addr?.featureName,
                    addr?.locality ?: addr?.subAdminArea,
                    addr?.adminArea
                ).distinct().joinToString(", ")
                text.ifBlank { String.format(Locale.US, "%.5f, %.5f", lat, lng) }
            }
        } catch (_: Exception) {
            String.format(Locale.US, "%.5f, %.5f", lat, lng)
        }
    }

    private fun buildNotification(contentText: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, LocationTrackingService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, LifeTrackApp.TRACKING_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_lifetrack_emblem)
            .setContentTitle("LifeTrack Location Service")
            .setContentText(contentText)
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(0, "Stop", stopIntent)
            .build()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stopLocationUpdates()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.example.lifetrack.ACTION_START"
        const val ACTION_PAUSE = "com.example.lifetrack.ACTION_PAUSE"
        const val ACTION_RESUME = "com.example.lifetrack.ACTION_RESUME"
        const val ACTION_STOP = "com.example.lifetrack.ACTION_STOP"
        private const val NOTIFICATION_ID = 4102

        fun start(context: Context) {
            val intent = Intent(context, LocationTrackingService::class.java).apply { action = ACTION_START }
            ContextCompat.startForegroundService(context, intent)
        }

        fun pause(context: Context) {
            val intent = Intent(context, LocationTrackingService::class.java).apply { action = ACTION_PAUSE }
            ContextCompat.startForegroundService(context, intent)
        }

        fun resume(context: Context) {
            val intent = Intent(context, LocationTrackingService::class.java).apply { action = ACTION_RESUME }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, LocationTrackingService::class.java).apply { action = ACTION_STOP }
            context.startService(intent)
        }
    }
}
