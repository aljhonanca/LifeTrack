package com.example.services

import android.Manifest
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.LifeTrackApp
import com.example.MainActivity
import com.example.R
import com.example.data.local.LifeTrackDatabase
import com.example.data.local.LocalSavedPlaceEntity
import com.example.data.remote.LifeTrackRepository
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingEvent
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

object GeofenceManager {

    private fun pendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, GeofenceBroadcastReceiver::class.java)
        return PendingIntent.getBroadcast(
            context,
            901,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )
    }

    fun registerPlace(context: Context, place: LocalSavedPlaceEntity) {
        val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (!hasFine) return

        var transitions = 0
        if (place.alertOnArrive) transitions = transitions or Geofence.GEOFENCE_TRANSITION_ENTER
        if (place.alertOnLeave) transitions = transitions or Geofence.GEOFENCE_TRANSITION_EXIT
        if (transitions == 0) return

        val geofence = Geofence.Builder()
            .setRequestId(place.id)
            .setCircularRegion(place.latitude, place.longitude, place.radiusMeters.coerceIn(50f, 5000f))
            .setExpirationDuration(Geofence.NEVER_EXPIRE)
            .setTransitionTypes(transitions)
            .build()

        val request = GeofencingRequest.Builder()
            .setInitialTrigger(GeofencingRequest.INITIAL_TRIGGER_ENTER)
            .addGeofence(geofence)
            .build()

        try {
            LocationServices.getGeofencingClient(context)
                .addGeofences(request, pendingIntent(context))
        } catch (_: SecurityException) {
        }
    }

    fun unregisterPlace(context: Context, placeId: String) {
        try {
            LocationServices.getGeofencingClient(context).removeGeofences(listOf(placeId))
        } catch (_: Exception) {
        }
    }
}

class GeofenceBroadcastReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val event = GeofencingEvent.fromIntent(intent) ?: return
        if (event.hasError()) return

        // Avoid alerts from unreliable GPS readings
        val loc = event.triggeringLocation
        if (loc != null && loc.accuracy > 150f) return

        val transitionType = when (event.geofenceTransition) {
            Geofence.GEOFENCE_TRANSITION_ENTER -> "ARRIVED"
            Geofence.GEOFENCE_TRANSITION_EXIT -> "LEFT"
            else -> return
        }
        val triggeredIds = event.triggeringGeofences?.map { it.requestId }.orEmpty()
        if (triggeredIds.isEmpty()) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val uid = Firebase.auth.currentUser?.uid ?: return@launch
                val db = LifeTrackDatabase.getInstance(context)
                val repo = LifeTrackRepository(context)
                val places = db.savedPlaceDao().getSavedPlacesOnce(uid)
                for (place in places.filter { it.id in triggeredIds }) {
                    repo.recordGeofenceTransition(place, transitionType)
                    showLocalAlertNotification(context, place.placeName, transitionType)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun showLocalAlertNotification(context: Context, placeName: String, transitionType: String) {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val title = if (transitionType == "ARRIVED") "Arrived at $placeName" else "Left $placeName"
        val openIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(context, LifeTrackApp.ALERTS_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_lifetrack_emblem)
            .setContentTitle("LifeTrack Place Alert")
            .setContentText(title)
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .build()
        NotificationManagerCompat.from(context).notify(placeName.hashCode(), notif)
    }
}
