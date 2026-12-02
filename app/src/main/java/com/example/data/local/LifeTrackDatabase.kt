package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        LocalLocationEntity::class,
        LocalNotificationEntity::class,
        LocalWebsiteVisitEntity::class,
        LocalActivityLogEntity::class,
        LocalSavedPlaceEntity::class,
        LocalPlaceAlertEntity::class,
        LocalCircleCacheEntity::class,
        LocalCircleMemberCacheEntity::class,
    ],
    version = 1,
    exportSchema = false
)
abstract class LifeTrackDatabase : RoomDatabase() {
    abstract fun locationDao(): LocationDao
    abstract fun notificationDao(): NotificationDao
    abstract fun websiteVisitDao(): WebsiteVisitDao
    abstract fun activityLogDao(): ActivityLogDao
    abstract fun savedPlaceDao(): SavedPlaceDao
    abstract fun placeAlertDao(): PlaceAlertDao
    abstract fun circleCacheDao(): CircleCacheDao

    companion object {
        @Volatile
        private var INSTANCE: LifeTrackDatabase? = null

        fun getInstance(context: Context): LifeTrackDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    LifeTrackDatabase::class.java,
                    "lifetrack_offline.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
