package com.example.utils

import android.location.Location
import com.example.data.local.LocalLocationEntity
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Formatters {
    private val timeFormat = SimpleDateFormat("h:mm a", Locale.getDefault())
    private val dateFormat = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
    private val dateTimeFormat = SimpleDateFormat("MMM d, h:mm a", Locale.getDefault())
    private val dayKeyFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())

    fun formatTime(ms: Long): String = if (ms <= 0L) "—" else timeFormat.format(Date(ms))
    fun formatDate(ms: Long): String = if (ms <= 0L) "—" else dateFormat.format(Date(ms))
    fun formatDateTime(ms: Long): String = if (ms <= 0L) "Never" else dateTimeFormat.format(Date(ms))
    fun formatDayKey(ms: Long): String = dayKeyFormat.format(Date(ms))

    fun formatDuration(durationMs: Long): String {
        val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        return when {
            hours > 0 -> "${hours}h ${minutes}m"
            minutes > 0 -> "${minutes}m"
            else -> "${totalSeconds}s"
        }
    }

    fun formatDistanceMeters(meters: Float): String {
        return if (meters >= 1000f) {
            String.format(Locale.US, "%.2f km", meters / 1000f)
        } else {
            String.format(Locale.US, "%.0f m", meters)
        }
    }

    fun formatCoordinates(lat: Double, lng: Double): String {
        return String.format(Locale.US, "%.5f, %.5f", lat, lng)
    }

    fun computeTotalDistanceMeters(locations: List<LocalLocationEntity>): Float {
        if (locations.size < 2) return 0f
        val sorted = locations.sortedBy { it.recordedAtMs }
        var total = 0f
        val results = FloatArray(1)
        for (i in 1 until sorted.size) {
            val prev = sorted[i - 1]
            val curr = sorted[i]
            if (prev.accuracy <= 100f && curr.accuracy <= 100f) {
                Location.distanceBetween(prev.latitude, prev.longitude, curr.latitude, curr.longitude, results)
                if (results[0] >= 5f && results[0] <= 50_000f) {
                    total += results[0]
                }
            }
        }
        return total
    }

    fun computeDistanceBetween(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Float {
        val results = FloatArray(1)
        Location.distanceBetween(lat1, lng1, lat2, lng2, results)
        return results[0]
    }

    fun extractDomain(url: String): String {
        return try {
            val host = URI(url).host ?: return url
            host.removePrefix("www.").lowercase(Locale.US)
        } catch (_: Exception) {
            url
        }
    }
}
