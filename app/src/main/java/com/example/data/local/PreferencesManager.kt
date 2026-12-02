package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "lifetrack_prefs")

enum class AccuracyPreference(val label: String) {
    HIGH("High Accuracy (GPS)"),
    BALANCED("Balanced Power"),
    BATTERY_SAVER("Battery Saver")
}

enum class ThemeMode(val label: String) {
    SYSTEM("System Default"),
    LIGHT("Light Mode"),
    DARK("Dark Mode")
}

data class UserSettings(
    val deviceId: String = "",
    val updateIntervalSec: Int = 15,
    val accuracyMode: AccuracyPreference = AccuracyPreference.HIGH,
    val batterySaverMode: Boolean = false,
    val backgroundTracking: Boolean = false,
    val autoStartOnBoot: Boolean = false,
    val browserHistoryEnabled: Boolean = true,
    val excludedNotificationPackages: Set<String> = emptySet(),
    val shareBattery: Boolean = true,
    val shareHistory: Boolean = false,
    val shareLocationGlobally: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val biometricLockEnabled: Boolean = false,
    val pinHash: String = "",
    val pinSalt: String = "",
    val lastSuccessfulSyncMs: Long = 0L,
    val activeUserId: String = ""
)

class PreferencesManager(private val context: Context) {

    private object Keys {
        val DEVICE_ID = stringPreferencesKey("device_id")
        val UPDATE_INTERVAL_SEC = intPreferencesKey("update_interval_sec")
        val ACCURACY_MODE = stringPreferencesKey("accuracy_mode")
        val BATTERY_SAVER = booleanPreferencesKey("battery_saver")
        val BACKGROUND_TRACKING = booleanPreferencesKey("background_tracking")
        val AUTO_START_BOOT = booleanPreferencesKey("auto_start_boot")
        val BROWSER_HISTORY_ENABLED = booleanPreferencesKey("browser_history_enabled")
        val EXCLUDED_NOTIF_PACKAGES = stringSetPreferencesKey("excluded_notif_packages")
        val SHARE_BATTERY = booleanPreferencesKey("share_battery")
        val SHARE_HISTORY = booleanPreferencesKey("share_history")
        val SHARE_LOCATION_GLOBALLY = booleanPreferencesKey("share_location_globally")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val BIOMETRIC_LOCK = booleanPreferencesKey("biometric_lock")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val PIN_SALT = stringPreferencesKey("pin_salt")
        val LAST_SYNC_MS = longPreferencesKey("last_sync_ms")
        val ACTIVE_USER_ID = stringPreferencesKey("active_user_id")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        val accRaw = prefs[Keys.ACCURACY_MODE] ?: AccuracyPreference.HIGH.name
        val themeRaw = prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name
        UserSettings(
            deviceId = prefs[Keys.DEVICE_ID] ?: "",
            updateIntervalSec = prefs[Keys.UPDATE_INTERVAL_SEC] ?: 15,
            accuracyMode = enumValues<AccuracyPreference>().firstOrNull { it.name == accRaw }
                ?: AccuracyPreference.HIGH,
            batterySaverMode = prefs[Keys.BATTERY_SAVER] ?: false,
            backgroundTracking = prefs[Keys.BACKGROUND_TRACKING] ?: false,
            autoStartOnBoot = prefs[Keys.AUTO_START_BOOT] ?: false,
            browserHistoryEnabled = prefs[Keys.BROWSER_HISTORY_ENABLED] ?: true,
            excludedNotificationPackages = prefs[Keys.EXCLUDED_NOTIF_PACKAGES] ?: emptySet(),
            shareBattery = prefs[Keys.SHARE_BATTERY] ?: true,
            shareHistory = prefs[Keys.SHARE_HISTORY] ?: false,
            shareLocationGlobally = prefs[Keys.SHARE_LOCATION_GLOBALLY] ?: true,
            themeMode = enumValues<ThemeMode>().firstOrNull { it.name == themeRaw } ?: ThemeMode.SYSTEM,
            biometricLockEnabled = prefs[Keys.BIOMETRIC_LOCK] ?: false,
            pinHash = prefs[Keys.PIN_HASH] ?: "",
            pinSalt = prefs[Keys.PIN_SALT] ?: "",
            lastSuccessfulSyncMs = prefs[Keys.LAST_SYNC_MS] ?: 0L,
            activeUserId = prefs[Keys.ACTIVE_USER_ID] ?: ""
        )
    }

    suspend fun getOrCreateDeviceId(): String {
        val current = context.dataStore.data.first()[Keys.DEVICE_ID]
        if (!current.isNullOrBlank()) return current
        val created = "dev_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        context.dataStore.edit { it[Keys.DEVICE_ID] = created }
        return created
    }

    suspend fun setActiveUserId(uid: String) {
        context.dataStore.edit { it[Keys.ACTIVE_USER_ID] = uid }
    }

    suspend fun updateTrackingConfig(
        intervalSec: Int? = null,
        accuracyMode: AccuracyPreference? = null,
        batterySaver: Boolean? = null,
        backgroundTracking: Boolean? = null,
        autoStartOnBoot: Boolean? = null
    ) {
        context.dataStore.edit { prefs ->
            intervalSec?.let { prefs[Keys.UPDATE_INTERVAL_SEC] = it }
            accuracyMode?.let { prefs[Keys.ACCURACY_MODE] = it.name }
            batterySaver?.let { prefs[Keys.BATTERY_SAVER] = it }
            backgroundTracking?.let { prefs[Keys.BACKGROUND_TRACKING] = it }
            autoStartOnBoot?.let { prefs[Keys.AUTO_START_BOOT] = it }
        }
    }

    suspend fun updatePrivacyConfig(
        browserHistoryEnabled: Boolean? = null,
        shareBattery: Boolean? = null,
        shareHistory: Boolean? = null,
        shareLocationGlobally: Boolean? = null,
        biometricLockEnabled: Boolean? = null,
        themeMode: ThemeMode? = null
    ) {
        context.dataStore.edit { prefs ->
            browserHistoryEnabled?.let { prefs[Keys.BROWSER_HISTORY_ENABLED] = it }
            shareBattery?.let { prefs[Keys.SHARE_BATTERY] = it }
            shareHistory?.let { prefs[Keys.SHARE_HISTORY] = it }
            shareLocationGlobally?.let { prefs[Keys.SHARE_LOCATION_GLOBALLY] = it }
            biometricLockEnabled?.let { prefs[Keys.BIOMETRIC_LOCK] = it }
            themeMode?.let { prefs[Keys.THEME_MODE] = it.name }
        }
    }

    suspend fun toggleExcludedPackage(packageName: String) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.EXCLUDED_NOTIF_PACKAGES] ?: emptySet()
            prefs[Keys.EXCLUDED_NOTIF_PACKAGES] = if (packageName in current) {
                current - packageName
            } else {
                current + packageName
            }
        }
    }

    suspend fun setPin(hash: String, salt: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.PIN_HASH] = hash
            prefs[Keys.PIN_SALT] = salt
        }
    }

    suspend fun clearPin() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.PIN_HASH)
            prefs.remove(Keys.PIN_SALT)
        }
    }

    suspend fun setLastSuccessfulSync(timestampMs: Long) {
        context.dataStore.edit { it[Keys.LAST_SYNC_MS] = timestampMs }
    }
}
