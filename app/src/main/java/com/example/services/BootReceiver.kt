package com.example.services

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.local.PreferencesManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = PreferencesManager(context.applicationContext)
                val settings = prefs.settingsFlow.first()
                if (settings.autoStartOnBoot && settings.backgroundTracking) {
                    LocationTrackingService.start(context.applicationContext)
                }
            } catch (_: Exception) {
                // Respect OS restrictions if FGS start from boot is disallowed
            } finally {
                pendingResult.finish()
            }
        }
    }
}
