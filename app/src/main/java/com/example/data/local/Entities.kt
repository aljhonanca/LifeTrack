package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "local_locations")
data class LocalLocationEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val deviceId: String,
    val latitude: Double,
    val longitude: Double,
    val address: String,
    val accuracy: Float,
    val speed: Float,
    val recordedAtMs: Long,
    val syncStatus: String // PENDING, SYNCED, FAILED
)

@Entity(tableName = "local_notifications")
data class LocalNotificationEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val deviceId: String,
    val appName: String,
    val packageName: String,
    val title: String,
    val content: String,
    val receivedAtMs: Long,
    val viewed: Boolean = false,
    val syncStatus: String = "LOCAL_ONLY"
)

@Entity(tableName = "local_website_visits")
data class LocalWebsiteVisitEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val deviceId: String,
    val websiteName: String,
    val domain: String,
    val url: String,
    val visitedAtMs: Long,
    val syncStatus: String = "LOCAL_ONLY"
)

@Entity(tableName = "local_activity_logs")
data class LocalActivityLogEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val deviceId: String,
    val category: String, // LOCATION, APP_USAGE, NOTIFICATION, WEBSITE, SHARING, SYNC
    val title: String,
    val description: String,
    val timestampMs: Long,
    val syncStatus: String // LOCAL_ONLY, PENDING, SYNCED
)

@Entity(tableName = "local_saved_places")
data class LocalSavedPlaceEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val placeName: String,
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Float,
    val alertOnArrive: Boolean,
    val alertOnLeave: Boolean,
    val circleId: String?,
    val syncStatus: String // PENDING, SYNCED
)

@Entity(tableName = "local_place_alerts")
data class LocalPlaceAlertEntity(
    @PrimaryKey val id: String,
    val circleId: String,
    val placeId: String,
    val placeName: String,
    val memberUid: String,
    val memberName: String,
    val alertType: String, // ARRIVED, LEFT
    val timestampMs: Long,
    val syncStatus: String
)

@Entity(tableName = "local_circles_cache")
data class LocalCircleCacheEntity(
    @PrimaryKey val circleId: String,
    val userId: String,
    val circleName: String,
    val ownerId: String,
    val ownerName: String,
    val invitationCode: String,
    val memberCount: Int,
    val updatedAtMs: Long
)

@Entity(tableName = "local_circle_members_cache")
data class LocalCircleMemberCacheEntity(
    @PrimaryKey val cacheKey: String, // "${circleId}_${memberId}"
    val circleId: String,
    val memberId: String,
    val viewerUserId: String,
    val displayName: String,
    val photoUri: String?,
    val role: String,
    val locationSharingEnabled: Boolean,
    val historySharingEnabled: Boolean,
    val batterySharingEnabled: Boolean,
    val batteryLevel: Int,
    val charging: Boolean,
    val online: Boolean,
    val latitude: Double,
    val longitude: Double,
    val address: String,
    val accuracy: Float,
    val speed: Float,
    val lastLocationAtMs: Long
)
