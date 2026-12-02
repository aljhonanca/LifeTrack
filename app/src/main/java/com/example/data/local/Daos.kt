package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface LocationDao {
    @Query("SELECT * FROM local_locations WHERE userId = :userId ORDER BY recordedAtMs DESC")
    fun observeLocations(userId: String): Flow<List<LocalLocationEntity>>

    @Query("SELECT * FROM local_locations WHERE userId = :userId ORDER BY recordedAtMs DESC LIMIT 1")
    suspend fun getLatestLocation(userId: String): LocalLocationEntity?

    @Query("SELECT * FROM local_locations WHERE userId = :userId AND syncStatus = 'PENDING' ORDER BY recordedAtMs ASC")
    suspend fun getPendingLocations(userId: String): List<LocalLocationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLocation(entity: LocalLocationEntity)

    @Query("UPDATE local_locations SET syncStatus = :status WHERE id = :id")
    suspend fun updateSyncStatus(id: String, status: String)

    @Query("DELETE FROM local_locations WHERE id = :id AND userId = :userId")
    suspend fun deleteById(id: String, userId: String)

    @Query("DELETE FROM local_locations WHERE userId = :userId")
    suspend fun clearForUser(userId: String)
}

@Dao
interface NotificationDao {
    @Query("SELECT * FROM local_notifications WHERE userId = :userId ORDER BY receivedAtMs DESC")
    fun observeNotifications(userId: String): Flow<List<LocalNotificationEntity>>

    @Query(
        "SELECT COUNT(*) FROM local_notifications WHERE userId = :userId AND packageName = :packageName AND title = :title AND content = :content AND receivedAtMs >= :sinceMs"
    )
    suspend fun countRecentDuplicate(
        userId: String,
        packageName: String,
        title: String,
        content: String,
        sinceMs: Long
    ): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNotification(entity: LocalNotificationEntity)

    @Query("UPDATE local_notifications SET viewed = 1 WHERE id = :id AND userId = :userId")
    suspend fun markViewed(id: String, userId: String)

    @Query("UPDATE local_notifications SET viewed = 1 WHERE userId = :userId")
    suspend fun markAllViewed(userId: String)

    @Query("DELETE FROM local_notifications WHERE id = :id AND userId = :userId")
    suspend fun deleteById(id: String, userId: String)

    @Query("DELETE FROM local_notifications WHERE userId = :userId")
    suspend fun clearForUser(userId: String)
}

@Dao
interface WebsiteVisitDao {
    @Query("SELECT * FROM local_website_visits WHERE userId = :userId ORDER BY visitedAtMs DESC")
    fun observeVisits(userId: String): Flow<List<LocalWebsiteVisitEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVisit(entity: LocalWebsiteVisitEntity)

    @Query("DELETE FROM local_website_visits WHERE id = :id AND userId = :userId")
    suspend fun deleteById(id: String, userId: String)

    @Query("DELETE FROM local_website_visits WHERE userId = :userId")
    suspend fun clearForUser(userId: String)
}

@Dao
interface ActivityLogDao {
    @Query("SELECT * FROM local_activity_logs WHERE userId = :userId ORDER BY timestampMs DESC")
    fun observeLogs(userId: String): Flow<List<LocalActivityLogEntity>>

    @Query("SELECT * FROM local_activity_logs WHERE userId = :userId AND syncStatus = 'PENDING' ORDER BY timestampMs ASC")
    suspend fun getPendingLogs(userId: String): List<LocalActivityLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(entity: LocalActivityLogEntity)

    @Query("UPDATE local_activity_logs SET syncStatus = :status WHERE id = :id")
    suspend fun updateSyncStatus(id: String, status: String)

    @Query("DELETE FROM local_activity_logs WHERE id = :id AND userId = :userId")
    suspend fun deleteById(id: String, userId: String)

    @Query("DELETE FROM local_activity_logs WHERE userId = :userId")
    suspend fun clearForUser(userId: String)
}

@Dao
interface SavedPlaceDao {
    @Query("SELECT * FROM local_saved_places WHERE userId = :userId ORDER BY placeName ASC")
    fun observeSavedPlaces(userId: String): Flow<List<LocalSavedPlaceEntity>>

    @Query("SELECT * FROM local_saved_places WHERE userId = :userId")
    suspend fun getSavedPlacesOnce(userId: String): List<LocalSavedPlaceEntity>

    @Query("SELECT * FROM local_saved_places WHERE userId = :userId AND syncStatus = 'PENDING'")
    suspend fun getPendingPlaces(userId: String): List<LocalSavedPlaceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlace(entity: LocalSavedPlaceEntity)

    @Query("UPDATE local_saved_places SET syncStatus = :status WHERE id = :id")
    suspend fun updateSyncStatus(id: String, status: String)

    @Query("DELETE FROM local_saved_places WHERE id = :id AND userId = :userId")
    suspend fun deleteById(id: String, userId: String)

    @Query("DELETE FROM local_saved_places WHERE userId = :userId")
    suspend fun clearForUser(userId: String)
}

@Dao
interface PlaceAlertDao {
    @Query("SELECT * FROM local_place_alerts ORDER BY timestampMs DESC LIMIT 100")
    fun observeAlerts(): Flow<List<LocalPlaceAlertEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAlert(entity: LocalPlaceAlertEntity)

    @Query("DELETE FROM local_place_alerts")
    suspend fun clearAll()
}

@Dao
interface CircleCacheDao {
    @Query("SELECT * FROM local_circles_cache WHERE userId = :userId ORDER BY updatedAtMs DESC")
    fun observeCachedCircles(userId: String): Flow<List<LocalCircleCacheEntity>>

    @Query("SELECT * FROM local_circle_members_cache WHERE viewerUserId = :userId AND circleId = :circleId")
    fun observeCachedMembers(userId: String, circleId: String): Flow<List<LocalCircleMemberCacheEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCircles(circles: List<LocalCircleCacheEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMembers(members: List<LocalCircleMemberCacheEntity>)

    @Query("DELETE FROM local_circles_cache WHERE userId = :userId")
    suspend fun clearCirclesForUser(userId: String)

    @Query("DELETE FROM local_circle_members_cache WHERE viewerUserId = :userId AND circleId = :circleId")
    suspend fun clearMembersForCircle(userId: String, circleId: String)
}
