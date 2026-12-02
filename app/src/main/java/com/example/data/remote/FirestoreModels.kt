package com.example.data.remote

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fullName: String = "",
    val username: String = "",
    val email: String = "",
    val phoneNumber: String? = null,
    val photoUri: String? = null,
    val accountStatus: String = "ACTIVE",
    val shareBattery: Boolean = true,
    val shareHistory: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DeviceRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val deviceName: String = "",
    val platform: String = "ANDROID",
    val batteryLevel: Int = 100,
    val charging: Boolean = false,
    val connectionStatus: String = "ONLINE",
    val trackingStatus: String = "STOPPED",
    val lastSeenMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudLocationRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val deviceId: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val address: String = "",
    val accuracy: Double = 0.0,
    val speed: Double = 0.0,
    val recordedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudActivityLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val deviceId: String = "",
    val category: String = "LOCATION",
    val title: String = "",
    val description: String = "",
    val timestampMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudSavedPlace(
    @DocumentId val id: String = "",
    val userId: String = "",
    val placeName: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val radiusMeters: Double = 150.0,
    val alertOnArrive: Boolean = true,
    val alertOnLeave: Boolean = true,
    val circleId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CircleInvite(
    @DocumentId val id: String = "",
    val circleId: String = "",
    val circleName: String = "",
    val ownerId: String = "",
    val ownerName: String = "",
    val memberCount: Int = 1,
    val memberUids: List<String> = emptyList(),
    val memberPreviewNames: List<String> = emptyList(),
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Circle(
    @DocumentId val id: String = "",
    val circleName: String = "",
    val ownerId: String = "",
    val ownerName: String = "",
    val invitationCode: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CircleMember(
    @DocumentId val id: String = "",
    val circleId: String = "",
    val userId: String = "",
    val displayName: String = "",
    val photoUri: String? = null,
    val role: String = "MEMBER",
    val memberUids: List<String> = emptyList(),
    val locationSharingEnabled: Boolean = true,
    val historySharingEnabled: Boolean = false,
    val batterySharingEnabled: Boolean = true,
    val batteryLevel: Int = 100,
    val charging: Boolean = false,
    val online: Boolean = true,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val address: String = "",
    val accuracy: Double = 0.0,
    val speed: Double = 0.0,
    val lastLocationAtMs: Long = 0L,
    val joinedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CircleAlert(
    @DocumentId val id: String = "",
    val circleId: String = "",
    val memberUid: String = "",
    val memberName: String = "",
    val placeName: String = "",
    val alertType: String = "ARRIVED",
    val memberUids: List<String> = emptyList(),
    val timestampMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CircleSharedLocation(
    @DocumentId val id: String = "",
    val circleId: String = "",
    val userId: String = "",
    val memberUids: List<String> = emptyList(),
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val address: String = "",
    val accuracy: Double = 0.0,
    val speed: Double = 0.0,
    val recordedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
