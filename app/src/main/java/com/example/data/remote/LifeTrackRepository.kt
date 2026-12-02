package com.example.data.remote

import android.content.Context
import android.location.Location
import android.os.Build
import com.example.R
import com.example.data.local.LifeTrackDatabase
import com.example.data.local.LocalActivityLogEntity
import com.example.data.local.LocalCircleCacheEntity
import com.example.data.local.LocalCircleMemberCacheEntity
import com.example.data.local.LocalLocationEntity
import com.example.data.local.LocalNotificationEntity
import com.example.data.local.LocalPlaceAlertEntity
import com.example.data.local.LocalSavedPlaceEntity
import com.example.data.local.LocalWebsiteVisitEntity
import com.example.data.local.PreferencesManager
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException

class LifeTrackRepository(
    private val db: FirebaseFirestore,
    private val localDb: LifeTrackDatabase,
    private val prefs: PreferencesManager,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        localDb = LifeTrackDatabase.getInstance(context.applicationContext),
        prefs = PreferencesManager(context.applicationContext)
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun generateInviteCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return (1..6).map { chars.random() }.joinToString("")
    }

    private fun sanitizeId(raw: String): String {
        return raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120)
    }

    // ---- LOCAL OFFLINE STREAMS (ROOM) ----

    fun observeLocalLocations(userId: String): Flow<List<LocalLocationEntity>> =
        localDb.locationDao().observeLocations(userId)

    fun observeLocalNotifications(userId: String): Flow<List<LocalNotificationEntity>> =
        localDb.notificationDao().observeNotifications(userId)

    fun observeLocalWebsiteVisits(userId: String): Flow<List<LocalWebsiteVisitEntity>> =
        localDb.websiteVisitDao().observeVisits(userId)

    fun observeLocalActivityLogs(userId: String): Flow<List<LocalActivityLogEntity>> =
        localDb.activityLogDao().observeLogs(userId)

    fun observeLocalSavedPlaces(userId: String): Flow<List<LocalSavedPlaceEntity>> =
        localDb.savedPlaceDao().observeSavedPlaces(userId)

    fun observeLocalPlaceAlerts(): Flow<List<LocalPlaceAlertEntity>> =
        localDb.placeAlertDao().observeAlerts()

    fun observeCachedCircles(userId: String): Flow<List<LocalCircleCacheEntity>> =
        localDb.circleCacheDao().observeCachedCircles(userId)

    fun observeCachedCircleMembers(userId: String, circleId: String): Flow<List<LocalCircleMemberCacheEntity>> =
        localDb.circleCacheDao().observeCachedMembers(userId, circleId)

    // ---- USER PROFILE ----

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        if (uid != userId) throw IllegalStateException("User mismatch")
        val docRef = db.collection("users").document(userId)
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            UserProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(firestoreError ?: error, OperationType.GET, docRef.path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveUserProfile(
        fullName: String,
        username: String,
        email: String,
        phoneNumber: String?,
        photoUri: String?,
        shareBattery: Boolean,
        shareHistory: Boolean
    ): Result<Unit> {
        var docPath = "users/unknown"
        return try {
            val uid = requireUserId()
            val cleanName = fullName.trim().take(80).ifBlank { "LifeTrack User" }
            val cleanUsername = username.trim().replace(" ", "").lowercase().take(40)
                .ifBlank { "user_${uid.take(6)}" }.padEnd(2, '0')
            val cleanEmail = email.trim().take(120).ifBlank { "user@lifetrack.app" }
            val cleanPhone = phoneNumber?.trim()?.take(30)?.takeIf { it.isNotEmpty() }
            val cleanPhoto = photoUri?.trim()?.take(500)?.takeIf { it.isNotEmpty() }

            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            val existing = docRef.get().await()

            if (!existing.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "fullName" to cleanName,
                    "username" to cleanUsername,
                    "email" to cleanEmail,
                    "phoneNumber" to cleanPhone,
                    "photoUri" to cleanPhoto,
                    "accountStatus" to "ACTIVE",
                    "shareBattery" to shareBattery,
                    "shareHistory" to shareHistory,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            } else {
                val updates = mutableMapOf<String, Any>(
                    "fullName" to cleanName,
                    "username" to cleanUsername,
                    "email" to cleanEmail,
                    "shareBattery" to shareBattery,
                    "shareHistory" to shareHistory,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (cleanPhone != null) updates["phoneNumber"] = cleanPhone
                if (cleanPhoto != null) updates["photoUri"] = cleanPhoto
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun ensureDefaultProfileIfMissing(): Result<Unit> {
        var docPath = "users/unknown"
        return try {
            val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
            val uid = user.uid
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val displayName = user.displayName?.take(80)?.takeIf { it.isNotBlank() } ?: "LifeTrack User"
                val email = user.email?.take(120)?.takeIf { it.isNotBlank() } ?: "$uid@lifetrack.app"
                val username = (email.substringBefore("@").replace(Regex("[^a-zA-Z0-9_]"), "").take(20))
                    .ifBlank { "user_${uid.take(6)}" }
                val payload = mapOf(
                    "userId" to uid,
                    "fullName" to displayName,
                    "username" to username,
                    "email" to email,
                    "photoUri" to user.photoUrl?.toString()?.take(500),
                    "accountStatus" to "ACTIVE",
                    "shareBattery" to true,
                    "shareHistory" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    // ---- DEVICE TELEMETRY ----

    suspend fun syncDeviceStatus(
        deviceId: String,
        batteryLevel: Int,
        charging: Boolean,
        online: Boolean,
        trackingStatus: String
    ): Result<Unit> {
        var docPath = "users/unknown/devices/$deviceId"
        return try {
            val uid = requireUserId()
            val safeDevId = sanitizeId(deviceId)
            val docRef = db.collection("users").document(uid).collection("devices").document(safeDevId)
            docPath = docRef.path
            val existing = docRef.get().await()
            val deviceName = "${Build.MANUFACTURER} ${Build.MODEL}".trim().take(80).ifBlank { "Android Device" }
            val safeBattery = batteryLevel.coerceIn(0, 100)
            val connStatus = if (online) "ONLINE" else "OFFLINE"
            val nowMs = System.currentTimeMillis()
            if (!existing.exists()) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "deviceName" to deviceName,
                        "platform" to "ANDROID",
                        "batteryLevel" to safeBattery,
                        "charging" to charging,
                        "connectionStatus" to connStatus,
                        "trackingStatus" to trackingStatus,
                        "lastSeenMs" to nowMs,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "deviceName" to deviceName,
                        "batteryLevel" to safeBattery,
                        "charging" to charging,
                        "connectionStatus" to connStatus,
                        "trackingStatus" to trackingStatus,
                        "lastSeenMs" to nowMs,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    fun observeDevices(userId: String): Flow<List<DeviceRecord>> = flow {
        val uid = requireUserId()
        if (uid != userId) throw IllegalStateException("User mismatch")
        val path = "users/$uid/devices"
        emitAll(
            db.collection("users").document(uid).collection("devices")
                .snapshots()
                .map { it.toObjects(DeviceRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    // ---- GPS LOCATION RECORDING & DEDUPLICATION ----

    suspend fun recordGpsSample(
        latitude: Double,
        longitude: Double,
        address: String,
        accuracy: Float,
        speed: Float,
        batteryLevel: Int,
        charging: Boolean,
        isOnline: Boolean
    ): Boolean {
        val uid = auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: prefs.settingsFlow.first().activeUserId.takeIf { it.isNotBlank() }
            ?: return false

        val deviceId = prefs.getOrCreateDeviceId()
        val settings = prefs.settingsFlow.first()
        val nowMs = System.currentTimeMillis()

        // Duplicate prevention: skip if within 5m and within interval
        val latest = localDb.locationDao().getLatestLocation(uid)
        if (latest != null) {
            val results = FloatArray(1)
            Location.distanceBetween(latest.latitude, latest.longitude, latitude, longitude, results)
            val deltaMs = nowMs - latest.recordedAtMs
            if (results[0] < 5f && deltaMs < settings.updateIntervalSec * 1000L) {
                return false
            }
        }

        val locId = "loc_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val cleanAddress = address.take(240).ifBlank {
            String.format("%.5f, %.5f", latitude, longitude)
        }
        val locationEntity = LocalLocationEntity(
            id = locId,
            userId = uid,
            deviceId = deviceId,
            latitude = latitude,
            longitude = longitude,
            address = cleanAddress,
            accuracy = accuracy.coerceIn(0f, 10000f),
            speed = speed.coerceIn(0f, 1000f),
            recordedAtMs = nowMs,
            syncStatus = "PENDING"
        )
        localDb.locationDao().insertLocation(locationEntity)

        val logId = "act_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        localDb.activityLogDao().insertLog(
            LocalActivityLogEntity(
                id = logId,
                userId = uid,
                deviceId = deviceId,
                category = "LOCATION",
                title = "GPS Location Recorded",
                description = cleanAddress,
                timestampMs = nowMs,
                syncStatus = "PENDING"
            )
        )

        if (isOnline && auth.currentUser?.uid == uid) {
            syncPendingRecords(uid, batteryLevel, charging, true, latestLat = latitude, latestLng = longitude, latestAddr = cleanAddress, latestAcc = accuracy, latestSpeed = speed, latestTimeMs = nowMs)
        }
        return true
    }

    suspend fun logLocalActivity(
        userId: String,
        category: String,
        title: String,
        description: String,
        syncToCloud: Boolean = false
    ) {
        val deviceId = prefs.getOrCreateDeviceId()
        val logId = "act_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        localDb.activityLogDao().insertLog(
            LocalActivityLogEntity(
                id = logId,
                userId = userId,
                deviceId = deviceId,
                category = category,
                title = title.take(120),
                description = description.take(400),
                timestampMs = System.currentTimeMillis(),
                syncStatus = if (syncToCloud) "PENDING" else "LOCAL_ONLY"
            )
        )
    }

    // ---- OFFLINE -> ONLINE SYNCHRONIZATION ENGINE ----

    suspend fun syncPendingRecords(
        userId: String,
        batteryLevel: Int,
        charging: Boolean,
        isOnline: Boolean,
        latestLat: Double? = null,
        latestLng: Double? = null,
        latestAddr: String? = null,
        latestAcc: Float? = null,
        latestSpeed: Float? = null,
        latestTimeMs: Long? = null
    ): Result<Int> {
        if (!isOnline) return Result.success(0)
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        if (uid != userId) return Result.failure(IllegalStateException("User mismatch"))

        var syncedCount = 0
        val settings = prefs.settingsFlow.first()

        // 1. Sync pending locations
        val pendingLocs = localDb.locationDao().getPendingLocations(uid)
        for (loc in pendingLocs) {
            val docPath = "users/$uid/locations/${loc.id}"
            try {
                db.collection("users").document(uid)
                    .collection("locations").document(sanitizeId(loc.id))
                    .set(
                        mapOf(
                            "userId" to uid,
                            "deviceId" to sanitizeId(loc.deviceId),
                            "latitude" to loc.latitude.coerceIn(-90.0, 90.0),
                            "longitude" to loc.longitude.coerceIn(-180.0, 180.0),
                            "address" to loc.address.take(240),
                            "accuracy" to loc.accuracy.toDouble().coerceIn(0.0, 10000.0),
                            "speed" to loc.speed.toDouble().coerceIn(0.0, 1000.0),
                            "recordedAtMs" to loc.recordedAtMs,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                localDb.locationDao().updateSyncStatus(loc.id, "SYNCED")
                syncedCount++
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.CREATE, docPath)
            }
        }

        // 2. Sync pending activity logs
        val pendingLogs = localDb.activityLogDao().getPendingLogs(uid)
        for (log in pendingLogs) {
            val docPath = "users/$uid/activityLogs/${log.id}"
            try {
                db.collection("users").document(uid)
                    .collection("activityLogs").document(sanitizeId(log.id))
                    .set(
                        mapOf(
                            "userId" to uid,
                            "deviceId" to sanitizeId(log.deviceId),
                            "category" to log.category,
                            "title" to log.title.take(120).ifBlank { "Activity" },
                            "description" to log.description.take(400),
                            "timestampMs" to log.timestampMs,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                localDb.activityLogDao().updateSyncStatus(log.id, "SYNCED")
                syncedCount++
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.CREATE, docPath)
            }
        }

        // 3. Sync pending saved places
        val pendingPlaces = localDb.savedPlaceDao().getPendingPlaces(uid)
        for (place in pendingPlaces) {
            val docPath = "users/$uid/savedPlaces/${place.id}"
            try {
                val payload = mapOf(
                    "userId" to uid,
                    "placeName" to place.placeName.take(80),
                    "latitude" to place.latitude.coerceIn(-90.0, 90.0),
                    "longitude" to place.longitude.coerceIn(-180.0, 180.0),
                    "radiusMeters" to place.radiusMeters.toDouble().coerceIn(50.0, 5000.0),
                    "alertOnArrive" to place.alertOnArrive,
                    "alertOnLeave" to place.alertOnLeave,
                    "circleId" to place.circleId,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                db.collection("users").document(uid)
                    .collection("savedPlaces").document(sanitizeId(place.id))
                    .set(payload).await()
                localDb.savedPlaceDao().updateSyncStatus(place.id, "SYNCED")
                syncedCount++
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.CREATE, docPath)
            }
        }

        // 4. Push live location & status to authorized Circles
        val latestLocal = localDb.locationDao().getLatestLocation(uid)
        val lat = latestLat ?: latestLocal?.latitude
        val lng = latestLng ?: latestLocal?.longitude
        val addr = latestAddr ?: latestLocal?.address ?: ""
        val acc = latestAcc ?: latestLocal?.accuracy ?: 0f
        val spd = latestSpeed ?: latestLocal?.speed ?: 0f
        val locTime = latestTimeMs ?: latestLocal?.recordedAtMs ?: System.currentTimeMillis()

        if (lat != null && lng != null) {
            pushLiveLocationToCircles(
                uid = uid,
                lat = lat,
                lng = lng,
                address = addr,
                accuracy = acc,
                speed = spd,
                recordedAtMs = locTime,
                batteryLevel = batteryLevel,
                charging = charging,
                shareBatteryGlobal = settings.shareBattery,
                shareLocationGlobal = settings.shareLocationGlobally,
                shareHistoryGlobal = settings.shareHistory
            )
        }

        if (syncedCount > 0 || lat != null) {
            prefs.setLastSuccessfulSync(System.currentTimeMillis())
        }
        return Result.success(syncedCount)
    }

    private suspend fun pushLiveLocationToCircles(
        uid: String,
        lat: Double,
        lng: Double,
        address: String,
        accuracy: Float,
        speed: Float,
        recordedAtMs: Long,
        batteryLevel: Int,
        charging: Boolean,
        shareBatteryGlobal: Boolean,
        shareLocationGlobal: Boolean,
        shareHistoryGlobal: Boolean
    ) {
        try {
            val circlesSnap = db.collection("circles")
                .whereArrayContains("memberUids", uid)
                .get()
                .await()
            val circles = circlesSnap.toObjects(Circle::class.java)
            for (circle in circles) {
                val memberRef = db.collection("circles").document(circle.id)
                    .collection("members").document(uid)
                val memberSnap = memberRef.get().await()
                if (!memberSnap.exists()) continue
                val member = memberSnap.toObject(CircleMember::class.java) ?: continue

                val updates = mutableMapOf<String, Any>(
                    "online" to true,
                    "batteryLevel" to if (shareBatteryGlobal && member.batterySharingEnabled) batteryLevel.coerceIn(0, 100) else 0,
                    "charging" to if (shareBatteryGlobal && member.batterySharingEnabled) charging else false,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (shareLocationGlobal && member.locationSharingEnabled) {
                    updates["latitude"] = lat.coerceIn(-90.0, 90.0)
                    updates["longitude"] = lng.coerceIn(-180.0, 180.0)
                    updates["address"] = address.take(240)
                    updates["accuracy"] = accuracy.toDouble().coerceIn(0.0, 10000.0)
                    updates["speed"] = speed.toDouble().coerceIn(0.0, 1000.0)
                    updates["lastLocationAtMs"] = recordedAtMs
                }
                memberRef.update(updates).await()

                // Publish shared location history point if user opted in
                if (shareLocationGlobal && shareHistoryGlobal && member.locationSharingEnabled && member.historySharingEnabled) {
                    val sharedLocId = "sloc_${UUID.randomUUID().toString().replace("-", "").take(14)}"
                    db.collection("circles").document(circle.id)
                        .collection("sharedLocations").document(sharedLocId)
                        .set(
                            mapOf(
                                "circleId" to circle.id,
                                "userId" to uid,
                                "memberUids" to circle.memberUids,
                                "latitude" to lat.coerceIn(-90.0, 90.0),
                                "longitude" to lng.coerceIn(-180.0, 180.0),
                                "address" to address.take(240),
                                "accuracy" to accuracy.toDouble().coerceIn(0.0, 10000.0),
                                "speed" to speed.toDouble().coerceIn(0.0, 1000.0),
                                "recordedAtMs" to recordedAtMs,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "circles/*/members/$uid")
        }
    }

    // ---- SAVED PLACES & GEOFENCE ALERTS ----

    suspend fun addSavedPlace(
        placeName: String,
        latitude: Double,
        longitude: Double,
        radiusMeters: Float,
        alertOnArrive: Boolean,
        alertOnLeave: Boolean,
        circleId: String?
    ): Result<LocalSavedPlaceEntity> {
        return try {
            val uid = requireUserId()
            val cleanName = placeName.trim().take(80)
            require(cleanName.isNotEmpty()) { "Place name cannot be empty" }
            val placeId = "place_${UUID.randomUUID().toString().replace("-", "").take(14)}"
            val entity = LocalSavedPlaceEntity(
                id = placeId,
                userId = uid,
                placeName = cleanName,
                latitude = latitude.coerceIn(-90.0, 90.0),
                longitude = longitude.coerceIn(-180.0, 180.0),
                radiusMeters = radiusMeters.coerceIn(50f, 5000f),
                alertOnArrive = alertOnArrive,
                alertOnLeave = alertOnLeave,
                circleId = circleId?.takeIf { it.isNotBlank() },
                syncStatus = "PENDING"
            )
            localDb.savedPlaceDao().insertPlace(entity)
            logLocalActivity(uid, "LOCATION", "Saved Place Added", "$cleanName (${radiusMeters.toInt()}m radius)", true)

            val payload = mapOf(
                "userId" to uid,
                "placeName" to entity.placeName,
                "latitude" to entity.latitude,
                "longitude" to entity.longitude,
                "radiusMeters" to entity.radiusMeters.toDouble(),
                "alertOnArrive" to entity.alertOnArrive,
                "alertOnLeave" to entity.alertOnLeave,
                "circleId" to entity.circleId,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            try {
                db.collection("users").document(uid)
                    .collection("savedPlaces").document(placeId)
                    .set(payload).await()
                localDb.savedPlaceDao().updateSyncStatus(placeId, "SYNCED")
            } catch (_: Exception) {
                // Remains PENDING for offline-to-online sync
            }
            Result.success(entity)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteSavedPlace(placeId: String): Result<Unit> {
        var docPath = "users/unknown/savedPlaces/$placeId"
        return try {
            val uid = requireUserId()
            localDb.savedPlaceDao().deleteById(placeId, uid)
            val ref = db.collection("users").document(uid).collection("savedPlaces").document(placeId)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun recordGeofenceTransition(
        place: LocalSavedPlaceEntity,
        alertType: String // ARRIVED or LEFT
    ) {
        val uid = auth.currentUser?.uid ?: return
        val displayName = auth.currentUser?.displayName?.take(80)?.ifBlank { "Member" } ?: "Member"
        val nowMs = System.currentTimeMillis()
        val alertId = "alert_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        localDb.placeAlertDao().insertAlert(
            LocalPlaceAlertEntity(
                id = alertId,
                circleId = place.circleId ?: "personal",
                placeId = place.id,
                placeName = place.placeName,
                memberUid = uid,
                memberName = displayName,
                alertType = alertType,
                timestampMs = nowMs,
                syncStatus = "LOCAL_ONLY"
            )
        )
        logLocalActivity(
            uid,
            "LOCATION",
            if (alertType == "ARRIVED") "Arrived at ${place.placeName}" else "Left ${place.placeName}",
            "${place.placeName} geofence triggered",
            syncToCloud = true
        )
        val targetCircleId = place.circleId ?: return
        try {
            val circleSnap = db.collection("circles").document(targetCircleId).get().await()
            val circle = circleSnap.toObject(Circle::class.java) ?: return
            if (uid !in circle.memberUids) return
            db.collection("circles").document(targetCircleId)
                .collection("alerts").document(alertId)
                .set(
                    mapOf(
                        "circleId" to targetCircleId,
                        "memberUid" to uid,
                        "memberName" to displayName,
                        "placeName" to place.placeName.take(80),
                        "alertType" to alertType,
                        "memberUids" to circle.memberUids,
                        "timestampMs" to nowMs,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "circles/$targetCircleId/alerts/$alertId")
        }
    }

    // ---- LIFETRACK CIRCLES (MULTI-DEVICE REAL-TIME SHARING) ----

    fun observeCircles(userId: String): Flow<List<Circle>> = flow {
        val uid = requireUserId()
        if (uid != userId) throw IllegalStateException("User mismatch")
        val path = "circles"
        emitAll(
            db.collection(path)
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    val circles = snapshot.toObjects(
                        Circle::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    // Cache offline
                    localDb.circleCacheDao().upsertCircles(
                        circles.map {
                            LocalCircleCacheEntity(
                                circleId = it.id,
                                userId = uid,
                                circleName = it.circleName,
                                ownerId = it.ownerId,
                                ownerName = it.ownerName,
                                invitationCode = it.invitationCode,
                                memberCount = it.memberUids.size,
                                updatedAtMs = System.currentTimeMillis()
                            )
                        }
                    )
                    circles
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeCircleMembers(circleId: String): Flow<List<CircleMember>> = flow {
        val uid = requireUserId()
        val path = "circles/$circleId/members"
        emitAll(
            db.collection("circles").document(circleId).collection("members")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    val members = snapshot.toObjects(
                        CircleMember::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    localDb.circleCacheDao().upsertMembers(
                        members.map { m ->
                            LocalCircleMemberCacheEntity(
                                cacheKey = "${circleId}_${m.userId}",
                                circleId = circleId,
                                memberId = m.userId,
                                viewerUserId = uid,
                                displayName = m.displayName,
                                photoUri = m.photoUri,
                                role = m.role,
                                locationSharingEnabled = m.locationSharingEnabled,
                                historySharingEnabled = m.historySharingEnabled,
                                batterySharingEnabled = m.batterySharingEnabled,
                                batteryLevel = m.batteryLevel,
                                charging = m.charging,
                                online = m.online,
                                latitude = m.latitude,
                                longitude = m.longitude,
                                address = m.address,
                                accuracy = m.accuracy.toFloat(),
                                speed = m.speed.toFloat(),
                                lastLocationAtMs = m.lastLocationAtMs
                            )
                        }
                    )
                    members
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeCircleAlerts(circleId: String): Flow<List<CircleAlert>> = flow {
        val uid = requireUserId()
        val path = "circles/$circleId/alerts"
        emitAll(
            db.collection("circles").document(circleId).collection("alerts")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CircleAlert::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.timestampMs }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeCircleSharedLocations(circleId: String): Flow<List<CircleSharedLocation>> = flow {
        val uid = requireUserId()
        val path = "circles/$circleId/sharedLocations"
        emitAll(
            db.collection("circles").document(circleId).collection("sharedLocations")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CircleSharedLocation::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.recordedAtMs }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createCircle(
        circleName: String,
        ownerDisplayName: String,
        ownerPhotoUri: String?,
        currentLat: Double?,
        currentLng: Double?,
        currentAddress: String?
    ): Result<Circle> {
        var docPath = "circles"
        return try {
            val uid = requireUserId()
            val cleanName = circleName.trim().take(60)
            require(cleanName.length >= 2) { "Circle name must be at least 2 characters" }
            val cleanOwnerName = ownerDisplayName.trim().take(80).ifBlank { "Owner" }
            val circleId = "circle_${UUID.randomUUID().toString().replace("-", "").take(14)}"
            val code = generateInviteCode()
            val nowMs = System.currentTimeMillis()
            val memberUids = listOf(uid)

            docPath = "circles/$circleId"
            val batch = db.batch()
            val circleRef = db.collection("circles").document(circleId)
            val inviteRef = db.collection("circleInvites").document(code)
            val memberRef = circleRef.collection("members").document(uid)

            batch.set(
                circleRef,
                mapOf(
                    "circleName" to cleanName,
                    "ownerId" to uid,
                    "ownerName" to cleanOwnerName,
                    "invitationCode" to code,
                    "memberUids" to memberUids,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                inviteRef,
                mapOf(
                    "circleId" to circleId,
                    "circleName" to cleanName,
                    "ownerId" to uid,
                    "ownerName" to cleanOwnerName,
                    "memberCount" to 1,
                    "memberUids" to memberUids,
                    "memberPreviewNames" to listOf(cleanOwnerName),
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val memberPayload = mapOf(
                "circleId" to circleId,
                "userId" to uid,
                "displayName" to cleanOwnerName,
                "photoUri" to ownerPhotoUri?.take(500),
                "role" to "OWNER",
                "memberUids" to memberUids,
                "locationSharingEnabled" to true,
                "historySharingEnabled" to false,
                "batterySharingEnabled" to true,
                "batteryLevel" to 100,
                "charging" to false,
                "online" to true,
                "latitude" to (currentLat ?: 0.0).coerceIn(-90.0, 90.0),
                "longitude" to (currentLng ?: 0.0).coerceIn(-180.0, 180.0),
                "address" to (currentAddress ?: "Location pending").take(240),
                "accuracy" to 0.0,
                "speed" to 0.0,
                "lastLocationAtMs" to nowMs,
                "joinedAtMs" to nowMs,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            batch.set(memberRef, memberPayload)
            batch.commit().await()

            logLocalActivity(uid, "SHARING", "Circle Created", "$cleanName ($code)", true)

            Result.success(
                Circle(
                    id = circleId,
                    circleName = cleanName,
                    ownerId = uid,
                    ownerName = cleanOwnerName,
                    invitationCode = code,
                    memberUids = memberUids
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun previewCircleInvite(rawCode: String): Result<CircleInvite> {
        val code = rawCode.trim().uppercase()
        var docPath = "circleInvites/$code"
        return try {
            requireUserId()
            require(code.length in 4..20 && code.matches(Regex("^[A-Z0-9_\\-]+$"))) {
                "Invalid invitation code format"
            }
            val ref = db.collection("circleInvites").document(code)
            docPath = ref.path
            val snap = ref.get().await()
            if (!snap.exists()) {
                return Result.failure(IllegalStateException("Invitation code not found or expired."))
            }
            val invite = snap.toObject(
                CircleInvite::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: return Result.failure(IllegalStateException("Invalid invitation data."))
            if (!invite.active) {
                return Result.failure(IllegalStateException("This invitation code is no longer active."))
            }
            Result.success(invite)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docPath)
            Result.failure(e)
        }
    }

    suspend fun joinCircleWithInvite(
        invite: CircleInvite,
        displayName: String,
        photoUri: String?,
        currentLat: Double?,
        currentLng: Double?,
        currentAddress: String?
    ): Result<Unit> {
        val circleId = invite.circleId
        var docPath = "circles/$circleId"
        return try {
            val uid = requireUserId()
            val circleRef = db.collection("circles").document(circleId)
            val currentMembers = invite.memberUids
            if (uid in currentMembers) return Result.success(Unit)
            val updatedMembers = (currentMembers + uid).distinct()
            val cleanName = displayName.trim().take(80).ifBlank { "Member" }
            val updatedPreviewNames = (invite.memberPreviewNames + cleanName).take(25)
            val nowMs = System.currentTimeMillis()

            val batch = db.batch()
            batch.update(
                circleRef,
                mapOf(
                    "memberUids" to updatedMembers,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("circleInvites").document(invite.id),
                mapOf(
                    "memberCount" to updatedMembers.size,
                    "memberUids" to updatedMembers,
                    "memberPreviewNames" to updatedPreviewNames,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            for (existingUid in currentMembers) {
                batch.update(
                    circleRef.collection("members").document(existingUid),
                    mapOf(
                        "memberUids" to updatedMembers,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            val memberPayload = mapOf(
                "circleId" to circleId,
                "userId" to uid,
                "displayName" to cleanName,
                "photoUri" to photoUri?.take(500),
                "role" to "MEMBER",
                "memberUids" to updatedMembers,
                "locationSharingEnabled" to true,
                "historySharingEnabled" to false,
                "batterySharingEnabled" to true,
                "batteryLevel" to 100,
                "charging" to false,
                "online" to true,
                "latitude" to (currentLat ?: 0.0).coerceIn(-90.0, 90.0),
                "longitude" to (currentLng ?: 0.0).coerceIn(-180.0, 180.0),
                "address" to (currentAddress ?: "Joined circle").take(240),
                "accuracy" to 0.0,
                "speed" to 0.0,
                "lastLocationAtMs" to nowMs,
                "joinedAtMs" to nowMs,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            batch.set(circleRef.collection("members").document(uid), memberPayload)
            batch.commit().await()

            logLocalActivity(uid, "SHARING", "Joined Circle", invite.circleName, true)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateMemberSharing(
        circleId: String,
        locationSharingEnabled: Boolean,
        historySharingEnabled: Boolean,
        batterySharingEnabled: Boolean
    ): Result<Unit> {
        var docPath = "circles/$circleId/members/unknown"
        return try {
            val uid = requireUserId()
            val ref = db.collection("circles").document(circleId).collection("members").document(uid)
            docPath = ref.path
            ref.update(
                mapOf(
                    "locationSharingEnabled" to locationSharingEnabled,
                    "historySharingEnabled" to historySharingEnabled,
                    "batterySharingEnabled" to batterySharingEnabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logLocalActivity(
                uid,
                "SHARING",
                "Privacy Preferences Updated",
                "Location: $locationSharingEnabled, History: $historySharingEnabled, Battery: $batterySharingEnabled",
                true
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun leaveCircle(circle: Circle): Result<Unit> {
        var docPath = "circles/${circle.id}"
        return try {
            val uid = requireUserId()
            if (circle.ownerId == uid) {
                return Result.failure(IllegalStateException("Transfer ownership or delete the circle before leaving."))
            }
            val updatedMembers = circle.memberUids.filter { it != uid }
            val batch = db.batch()
            val circleRef = db.collection("circles").document(circle.id)
            batch.update(
                circleRef,
                mapOf(
                    "memberUids" to updatedMembers,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("circleInvites").document(circle.invitationCode),
                mapOf(
                    "memberCount" to updatedMembers.size.coerceAtLeast(1),
                    "memberUids" to updatedMembers,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            for (remainingUid in updatedMembers) {
                batch.update(
                    circleRef.collection("members").document(remainingUid),
                    mapOf(
                        "memberUids" to updatedMembers,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.delete(circleRef.collection("members").document(uid))
            batch.commit().await()
            logLocalActivity(uid, "SHARING", "Left Circle", circle.circleName, true)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun removeCircleMember(circle: Circle, targetUid: String): Result<Unit> {
        var docPath = "circles/${circle.id}"
        return try {
            val uid = requireUserId()
            if (circle.ownerId != uid) return Result.failure(IllegalStateException("Only the owner can remove members."))
            if (targetUid == uid) return Result.failure(IllegalStateException("Owner cannot remove themselves."))
            val updatedMembers = circle.memberUids.filter { it != targetUid }
            val batch = db.batch()
            val circleRef = db.collection("circles").document(circle.id)
            batch.update(
                circleRef,
                mapOf("memberUids" to updatedMembers, "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.update(
                db.collection("circleInvites").document(circle.invitationCode),
                mapOf(
                    "memberCount" to updatedMembers.size.coerceAtLeast(1),
                    "memberUids" to updatedMembers,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            for (remainingUid in updatedMembers) {
                batch.update(
                    circleRef.collection("members").document(remainingUid),
                    mapOf("memberUids" to updatedMembers, "updatedAt" to FieldValue.serverTimestamp())
                )
            }
            batch.delete(circleRef.collection("members").document(targetUid))
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun transferCircleOwnership(circle: Circle, newOwner: CircleMember): Result<Unit> {
        var docPath = "circles/${circle.id}"
        return try {
            val uid = requireUserId()
            if (circle.ownerId != uid) return Result.failure(IllegalStateException("Only the owner can transfer ownership."))
            val circleRef = db.collection("circles").document(circle.id)
            val batch = db.batch()
            batch.update(
                circleRef,
                mapOf(
                    "ownerId" to newOwner.userId,
                    "ownerName" to newOwner.displayName.take(80),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("circleInvites").document(circle.invitationCode),
                mapOf(
                    "ownerId" to newOwner.userId,
                    "ownerName" to newOwner.displayName.take(80),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                circleRef.collection("members").document(uid),
                mapOf("role" to "MEMBER", "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.update(
                circleRef.collection("members").document(newOwner.userId),
                mapOf("role" to "OWNER", "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun regenerateInviteCode(circle: Circle): Result<String> {
        var docPath = "circles/${circle.id}"
        return try {
            val uid = requireUserId()
            if (circle.ownerId != uid) return Result.failure(IllegalStateException("Only the owner can regenerate codes."))
            val newCode = generateInviteCode()
            val batch = db.batch()
            batch.update(
                db.collection("circles").document(circle.id),
                mapOf("invitationCode" to newCode, "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.delete(db.collection("circleInvites").document(circle.invitationCode))
            batch.set(
                db.collection("circleInvites").document(newCode),
                mapOf(
                    "circleId" to circle.id,
                    "circleName" to circle.circleName,
                    "ownerId" to circle.ownerId,
                    "ownerName" to circle.ownerName,
                    "memberCount" to circle.memberUids.size,
                    "memberUids" to circle.memberUids,
                    "memberPreviewNames" to listOf(circle.ownerName),
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(newCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCircle(circle: Circle): Result<Unit> {
        var docPath = "circles/${circle.id}"
        return try {
            val uid = requireUserId()
            if (circle.ownerId != uid) return Result.failure(IllegalStateException("Only the owner can delete the circle."))
            val batch = db.batch()
            val circleRef = db.collection("circles").document(circle.id)
            for (memberId in circle.memberUids) {
                batch.delete(circleRef.collection("members").document(memberId))
            }
            batch.delete(db.collection("circleInvites").document(circle.invitationCode))
            batch.delete(circleRef)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // ---- NOTIFICATION / WEBSITE / LOCAL DATA MANAGEMENT ----

    suspend fun markNotificationViewed(id: String, userId: String) {
        localDb.notificationDao().markViewed(id, userId)
    }

    suspend fun deleteNotification(id: String, userId: String) {
        localDb.notificationDao().deleteById(id, userId)
    }

    suspend fun recordWebsiteVisit(
        userId: String,
        websiteName: String,
        domain: String,
        url: String
    ) {
        val deviceId = prefs.getOrCreateDeviceId()
        val nowMs = System.currentTimeMillis()
        localDb.websiteVisitDao().insertVisit(
            LocalWebsiteVisitEntity(
                id = "web_${UUID.randomUUID().toString().replace("-", "").take(16)}",
                userId = userId,
                deviceId = deviceId,
                websiteName = websiteName.take(100).ifBlank { domain },
                domain = domain.take(100),
                url = url.take(500),
                visitedAtMs = nowMs,
                syncStatus = "LOCAL_ONLY"
            )
        )
        logLocalActivity(userId, "WEBSITE", "Website Visited", domain.ifBlank { url }, syncToCloud = false)
    }

    suspend fun clearLocalHistory(userId: String) {
        localDb.locationDao().clearForUser(userId)
        localDb.notificationDao().clearForUser(userId)
        localDb.websiteVisitDao().clearForUser(userId)
        localDb.activityLogDao().clearForUser(userId)
        localDb.placeAlertDao().clearAll()
    }

    suspend fun deleteLocationRecord(id: String, userId: String) {
        localDb.locationDao().deleteById(id, userId)
        try {
            db.collection("users").document(userId).collection("locations").document(id).delete().await()
        } catch (_: Exception) {
        }
    }

    suspend fun deleteCloudRecords(userId: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            if (uid != userId) return Result.failure(IllegalStateException("User mismatch"))
            val userDoc = db.collection("users").document(uid)
            for (sub in listOf("locations", "activityLogs", "savedPlaces", "devices")) {
                val snap = userDoc.collection(sub).get().await()
                val batch = db.batch()
                snap.documents.forEach { batch.delete(it.reference) }
                if (!snap.isEmpty) batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/$userId/*")
            Result.failure(e)
        }
    }
}
