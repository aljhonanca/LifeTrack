package com.example

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.services.SyncWorker
import org.osmdroid.config.Configuration
import java.io.File
import java.util.concurrent.TimeUnit

class LifeTrackApp : Application() {

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
        configureOsmdroid()
        schedulePeriodicSync()
    }

    private fun configureOsmdroid() {
        val osmConf = Configuration.getInstance()
        osmConf.userAgentValue = packageName
        val basePath = File(cacheDir, "osmdroid")
        if (!basePath.exists()) basePath.mkdirs()
        osmConf.osmdroidBasePath = basePath
        val tileCache = File(basePath, "tiles")
        if (!tileCache.exists()) tileCache.mkdirs()
        osmConf.osmdroidTileCache = tileCache
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            val trackingChannel = NotificationChannel(
                TRACKING_CHANNEL_ID,
                getString(R.string.tracking_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Visible indicator when LifeTrack GPS tracking is active."
                setShowBadge(false)
            }
            val alertsChannel = NotificationChannel(
                ALERTS_CHANNEL_ID,
                getString(R.string.alerts_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Saved place arrival and departure notifications."
            }
            nm.createNotificationChannel(trackingChannel)
            nm.createNotificationChannel(alertsChannel)
        }
    }

    private fun schedulePeriodicSync() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "lifetrack_periodic_sync",
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    companion object {
        const val TRACKING_CHANNEL_ID = "lifetrack_gps_tracking"
        const val ALERTS_CHANNEL_ID = "lifetrack_place_alerts"
    }
}
