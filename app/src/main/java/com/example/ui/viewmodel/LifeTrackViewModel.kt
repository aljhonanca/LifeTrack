package com.example.ui.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AccuracyPreference
import com.example.data.local.LocalActivityLogEntity
import com.example.data.local.LocalCircleCacheEntity
import com.example.data.local.LocalLocationEntity
import com.example.data.local.LocalNotificationEntity
import com.example.data.local.LocalPlaceAlertEntity
import com.example.data.local.LocalSavedPlaceEntity
import com.example.data.local.LocalWebsiteVisitEntity
import com.example.data.local.PreferencesManager
import com.example.data.local.ThemeMode
import com.example.data.local.UserSettings
import com.example.data.remote.Circle
import com.example.data.remote.CircleAlert
import com.example.data.remote.CircleInvite
import com.example.data.remote.CircleMember
import com.example.data.remote.CircleSharedLocation
import com.example.data.remote.DeviceRecord
import com.example.data.remote.LifeTrackRepository
import com.example.data.remote.UiState
import com.example.data.remote.UserProfile
import com.example.services.GeofenceManager
import com.example.services.LiveLocationState
import com.example.services.LocationTrackingService
import com.example.services.TrackingStateHolder
import com.example.services.TrackingStatus
import com.example.utils.AppUsageRecord
import com.example.utils.BatterySnapshot
import com.example.utils.DeviceStatusHelper
import com.example.utils.Formatters
import com.example.utils.PermissionStatus
import com.example.utils.PinSecurityHelper
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException

data class DeviceTelemetryState(
    val battery: BatterySnapshot = BatterySnapshot(100, false),
    val online: Boolean = true,
    val permissions: PermissionStatus = PermissionStatus(
        fineLocation = false,
        backgroundLocation = false,
        notifications = false,
        camera = false,
        usageAccess = false,
        notificationListener = false,
        gpsEnabled = true
    )
)

@OptIn(ExperimentalCoroutinesApi::class)
class LifeTrackViewModel(
    private val repository: LifeTrackRepository,
    private val prefs: PreferencesManager,
    val currentUserId: String,
    private val appContext: Context
) : ViewModel() {

    private companion object {
        const val TAG = "LifeTrackVM"
        const val STOP_TIMEOUT_MS = 5000L
    }

    private fun <T> Flow<T>.toUiStateFlow(): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Stream error", root)
                emit(UiState.Error(root.message ?: "Failed to load data"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )

    val settings: StateFlow<UserSettings> = prefs.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UserSettings())

    val liveTracking: StateFlow<LiveLocationState> = TrackingStateHolder.state

    val userProfile: StateFlow<UiState<UserProfile?>> =
        repository.observeUserProfile(currentUserId).toUiStateFlow()

    val cloudDevices: StateFlow<UiState<List<DeviceRecord>>> =
        repository.observeDevices(currentUserId).toUiStateFlow()

    val localLocations: StateFlow<List<LocalLocationEntity>> =
        repository.observeLocalLocations(currentUserId)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val localNotifications: StateFlow<List<LocalNotificationEntity>> =
        repository.observeLocalNotifications(currentUserId)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val localWebsites: StateFlow<List<LocalWebsiteVisitEntity>> =
        repository.observeLocalWebsiteVisits(currentUserId)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val localActivityLogs: StateFlow<List<LocalActivityLogEntity>> =
        repository.observeLocalActivityLogs(currentUserId)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val localSavedPlaces: StateFlow<List<LocalSavedPlaceEntity>> =
        repository.observeLocalSavedPlaces(currentUserId)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val localPlaceAlerts: StateFlow<List<LocalPlaceAlertEntity>> =
        repository.observeLocalPlaceAlerts()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val cachedCircles: StateFlow<List<LocalCircleCacheEntity>> =
        repository.observeCachedCircles(currentUserId)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val circlesState: StateFlow<UiState<List<Circle>>> =
        repository.observeCircles(currentUserId).toUiStateFlow()

    private val _selectedCircleId = MutableStateFlow<String?>(null)
    val selectedCircleId: StateFlow<String?> = _selectedCircleId.asStateFlow()

    val activeCircleId: StateFlow<String?> = combine(circlesState, _selectedCircleId) { state, selected ->
        val list = (state as? UiState.Success)?.data.orEmpty()
        when {
            selected != null && list.any { it.id == selected } -> selected
            list.isNotEmpty() -> list.first().id
            else -> null
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    val activeCircleMembers: StateFlow<UiState<List<CircleMember>>> = activeCircleId
        .flatMapLatest { cid ->
            if (cid.isNullOrBlank()) flowOf(emptyList())
            else repository.observeCircleMembers(cid)
        }
        .toUiStateFlow()

    val activeCircleAlerts: StateFlow<UiState<List<CircleAlert>>> = activeCircleId
        .flatMapLatest { cid ->
            if (cid.isNullOrBlank()) flowOf(emptyList())
            else repository.observeCircleAlerts(cid)
        }
        .toUiStateFlow()

    val activeCircleSharedLocations: StateFlow<UiState<List<CircleSharedLocation>>> = activeCircleId
        .flatMapLatest { cid ->
            if (cid.isNullOrBlank()) flowOf(emptyList())
            else repository.observeCircleSharedLocations(cid)
        }
        .toUiStateFlow()

    private val _telemetry = MutableStateFlow(DeviceTelemetryState())
    val telemetry: StateFlow<DeviceTelemetryState> = _telemetry.asStateFlow()

    private val _appUsage = MutableStateFlow<List<AppUsageRecord>>(emptyList())
    val appUsage: StateFlow<List<AppUsageRecord>> = _appUsage.asStateFlow()

    private val _appUsageDays = MutableStateFlow(1)
    val appUsageDays: StateFlow<Int> = _appUsageDays.asStateFlow()

    private val _invitePreview = MutableStateFlow<CircleInvite?>(null)
    val invitePreview: StateFlow<CircleInvite?> = _invitePreview.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    val pendingSyncCount: StateFlow<Int> = combine(localLocations, localActivityLogs, localSavedPlaces) { locs, logs, places ->
        locs.count { it.syncStatus == "PENDING" } +
            logs.count { it.syncStatus == "PENDING" } +
            places.count { it.syncStatus == "PENDING" }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), 0)

    val totalDistanceMeters: StateFlow<Float> = localLocations
        .map { Formatters.computeTotalDistanceMeters(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), 0f)

    init {
        viewModelScope.launch {
            prefs.setActiveUserId(currentUserId)
            prefs.getOrCreateDeviceId()
            repository.ensureDefaultProfileIfMissing()
            refreshDeviceStatus()
            refreshAppUsage()
        }
        viewModelScope.launch {
            DeviceStatusHelper.observeOnlineStatus(appContext).collect { online ->
                refreshDeviceStatus(onlineOverride = online)
                if (online) {
                    syncNow(silent = true)
                }
            }
        }
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun selectCircle(circleId: String) {
        _selectedCircleId.value = circleId
    }

    fun refreshDeviceStatus(onlineOverride: Boolean? = null) {
        val battery = DeviceStatusHelper.getBatterySnapshot(appContext)
        val online = onlineOverride ?: DeviceStatusHelper.isOnline(appContext)
        val perms = DeviceStatusHelper.getPermissionStatus(appContext)
        _telemetry.value = DeviceTelemetryState(
            battery = battery,
            online = online,
            permissions = perms
        )
        viewModelScope.launch {
            val deviceId = prefs.getOrCreateDeviceId()
            if (online) {
                repository.syncDeviceStatus(
                    deviceId = deviceId,
                    batteryLevel = battery.percentage,
                    charging = battery.charging,
                    online = true,
                    trackingStatus = when (liveTracking.value.status) {
                        TrackingStatus.ACTIVE -> "ACTIVE"
                        TrackingStatus.PAUSED -> "PAUSED"
                        TrackingStatus.STOPPED -> "STOPPED"
                    }
                )
            }
        }
    }

    fun refreshAppUsage(daysBack: Int = _appUsageDays.value) {
        _appUsageDays.value = daysBack
        viewModelScope.launch(Dispatchers.IO) {
            val list = DeviceStatusHelper.queryAppUsage(appContext, daysBack)
            _appUsage.value = list
        }
    }

    // ---- TRACKING CONTROLS ----

    fun startTracking() {
        LocationTrackingService.start(appContext)
        refreshDeviceStatus()
        showMessage("GPS tracking started")
    }

    fun pauseTracking() {
        LocationTrackingService.pause(appContext)
        refreshDeviceStatus()
        showMessage("GPS tracking paused")
    }

    fun resumeTracking() {
        LocationTrackingService.resume(appContext)
        refreshDeviceStatus()
        showMessage("GPS tracking resumed")
    }

    fun stopTracking() {
        LocationTrackingService.stop(appContext)
        refreshDeviceStatus()
        showMessage("GPS tracking stopped")
    }

    // ---- SYNC ----

    fun syncNow(silent: Boolean = false) {
        viewModelScope.launch {
            val online = DeviceStatusHelper.isOnline(appContext)
            if (!online) {
                if (!silent) showMessage("Offline: records are safely queued locally.")
                return@launch
            }
            _isSyncing.value = true
            val battery = DeviceStatusHelper.getBatterySnapshot(appContext)
            val res = withContext(Dispatchers.IO) {
                repository.syncPendingRecords(
                    userId = currentUserId,
                    batteryLevel = battery.percentage,
                    charging = battery.charging,
                    isOnline = true
                )
            }
            _isSyncing.value = false
            if (!silent) {
                res.onSuccess { count ->
                    showMessage(if (count > 0) "Synced $count local records to cloud." else "Everything is up to date.")
                }.onFailure { err ->
                    showMessage(err.message ?: "Sync failed; will retry when online.")
                }
            }
        }
    }

    // ---- PROFILE ----

    fun saveProfile(
        fullName: String,
        username: String,
        email: String,
        phoneNumber: String?,
        photoUri: String?,
        shareBattery: Boolean,
        shareHistory: Boolean
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            prefs.updatePrivacyConfig(shareBattery = shareBattery, shareHistory = shareHistory)
            val res = repository.saveUserProfile(
                fullName = fullName,
                username = username,
                email = email,
                phoneNumber = phoneNumber,
                photoUri = photoUri,
                shareBattery = shareBattery,
                shareHistory = shareHistory
            )
            _isBusy.value = false
            res.onSuccess { showMessage("Profile saved") }
                .onFailure { showMessage(it.message ?: "Failed to save profile") }
        }
    }

    // ---- CIRCLES ----

    fun createCircle(circleName: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val profile = (userProfile.value as? UiState.Success)?.data
            val loc = liveTracking.value
            val res = repository.createCircle(
                circleName = circleName,
                ownerDisplayName = profile?.fullName?.ifBlank { "Owner" } ?: "Owner",
                ownerPhotoUri = profile?.photoUri,
                currentLat = loc.latitude,
                currentLng = loc.longitude,
                currentAddress = loc.address
            )
            _isBusy.value = false
            res.onSuccess { created ->
                _selectedCircleId.value = created.id
                showMessage("Created ${created.circleName} (Code: ${created.invitationCode})")
            }.onFailure {
                showMessage(it.message ?: "Could not create circle")
            }
        }
    }

    fun lookupInviteCode(code: String) {
        viewModelScope.launch {
            _isBusy.value = true
            _invitePreview.value = null
            val res = repository.previewCircleInvite(code)
            _isBusy.value = false
            res.onSuccess { invite ->
                _invitePreview.value = invite
            }.onFailure {
                showMessage(it.message ?: "Invitation code not found")
            }
        }
    }

    fun clearInvitePreview() {
        _invitePreview.value = null
    }

    fun confirmJoinCircle(invite: CircleInvite) {
        viewModelScope.launch {
            _isBusy.value = true
            val profile = (userProfile.value as? UiState.Success)?.data
            val loc = liveTracking.value
            val res = repository.joinCircleWithInvite(
                invite = invite,
                displayName = profile?.fullName?.ifBlank { "Member" } ?: "Member",
                photoUri = profile?.photoUri,
                currentLat = loc.latitude,
                currentLng = loc.longitude,
                currentAddress = loc.address
            )
            _isBusy.value = false
            res.onSuccess {
                _invitePreview.value = null
                _selectedCircleId.value = invite.circleId
                showMessage("Joined ${invite.circleName}")
            }.onFailure {
                showMessage(it.message ?: "Failed to join circle")
            }
        }
    }

    fun updateCircleSharing(
        circleId: String,
        locationSharing: Boolean,
        historySharing: Boolean,
        batterySharing: Boolean
    ) {
        viewModelScope.launch {
            val res = repository.updateMemberSharing(circleId, locationSharing, historySharing, batterySharing)
            res.onSuccess { showMessage("Circle privacy updated") }
                .onFailure { showMessage(it.message ?: "Could not update sharing settings") }
        }
    }

    fun leaveCircle(circle: Circle) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.leaveCircle(circle)
            _isBusy.value = false
            res.onSuccess {
                if (_selectedCircleId.value == circle.id) _selectedCircleId.value = null
                showMessage("Left ${circle.circleName}")
            }.onFailure {
                showMessage(it.message ?: "Could not leave circle")
            }
        }
    }

    fun removeMember(circle: Circle, targetUid: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.removeCircleMember(circle, targetUid)
            _isBusy.value = false
            res.onSuccess { showMessage("Member removed") }
                .onFailure { showMessage(it.message ?: "Could not remove member") }
        }
    }

    fun transferOwnership(circle: Circle, newOwner: CircleMember) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.transferCircleOwnership(circle, newOwner)
            _isBusy.value = false
            res.onSuccess { showMessage("Ownership transferred to ${newOwner.displayName}") }
                .onFailure { showMessage(it.message ?: "Could not transfer ownership") }
        }
    }

    fun regenerateInvite(circle: Circle) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.regenerateInviteCode(circle)
            _isBusy.value = false
            res.onSuccess { code -> showMessage("New invitation code: $code") }
                .onFailure { showMessage(it.message ?: "Could not regenerate code") }
        }
    }

    fun deleteCircle(circle: Circle) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.deleteCircle(circle)
            _isBusy.value = false
            res.onSuccess {
                if (_selectedCircleId.value == circle.id) _selectedCircleId.value = null
                showMessage("Circle deleted")
            }.onFailure { showMessage(it.message ?: "Could not delete circle") }
        }
    }

    // ---- SAVED PLACES & GEOFENCING ----

    fun addSavedPlace(
        name: String,
        lat: Double,
        lng: Double,
        radiusMeters: Float,
        alertOnArrive: Boolean,
        alertOnLeave: Boolean,
        circleId: String?
    ) {
        viewModelScope.launch {
            val res = repository.addSavedPlace(name, lat, lng, radiusMeters, alertOnArrive, alertOnLeave, circleId)
            res.onSuccess { entity ->
                GeofenceManager.registerPlace(appContext, entity)
                showMessage("Saved place '${entity.placeName}' added")
            }.onFailure {
                showMessage(it.message ?: "Failed to add saved place")
            }
        }
    }

    fun deleteSavedPlace(placeId: String) {
        viewModelScope.launch {
            GeofenceManager.unregisterPlace(appContext, placeId)
            repository.deleteSavedPlace(placeId)
            showMessage("Saved place removed")
        }
    }

    // ---- NOTIFICATIONS, WEBSITES, DATA MANAGEMENT ----

    fun markNotificationViewed(id: String) {
        viewModelScope.launch { repository.markNotificationViewed(id, currentUserId) }
    }

    fun deleteNotification(id: String) {
        viewModelScope.launch { repository.deleteNotification(id, currentUserId) }
    }

    fun toggleExcludedNotificationApp(packageName: String) {
        viewModelScope.launch {
            prefs.toggleExcludedPackage(packageName)
            showMessage("Updated notification exclusion list")
        }
    }

    fun recordWebsiteVisit(title: String, url: String) {
        viewModelScope.launch {
            if (!settings.value.browserHistoryEnabled) return@launch
            val domain = Formatters.extractDomain(url)
            repository.recordWebsiteVisit(currentUserId, title, domain, url)
        }
    }

    fun deleteLocationRecord(id: String) {
        viewModelScope.launch { repository.deleteLocationRecord(id, currentUserId) }
    }

    fun clearLocalHistory() {
        viewModelScope.launch {
            repository.clearLocalHistory(currentUserId)
            showMessage("Local activity & location history cleared")
        }
    }

    fun deleteCloudRecords() {
        viewModelScope.launch {
            val res = repository.deleteCloudRecords(currentUserId)
            res.onSuccess { showMessage("Cloud personal history deleted") }
                .onFailure { showMessage(it.message ?: "Failed to delete cloud records") }
        }
    }

    // ---- SETTINGS & SECURITY ----

    fun updateTrackingConfig(
        intervalSec: Int? = null,
        accuracyMode: AccuracyPreference? = null,
        batterySaver: Boolean? = null,
        backgroundTracking: Boolean? = null,
        autoStartOnBoot: Boolean? = null
    ) {
        viewModelScope.launch {
            prefs.updateTrackingConfig(intervalSec, accuracyMode, batterySaver, backgroundTracking, autoStartOnBoot)
            if (liveTracking.value.status == TrackingStatus.ACTIVE) {
                LocationTrackingService.start(appContext)
            }
        }
    }

    fun updatePrivacyConfig(
        browserHistoryEnabled: Boolean? = null,
        shareBattery: Boolean? = null,
        shareHistory: Boolean? = null,
        shareLocationGlobally: Boolean? = null,
        biometricLockEnabled: Boolean? = null,
        themeMode: ThemeMode? = null
    ) {
        viewModelScope.launch {
            prefs.updatePrivacyConfig(
                browserHistoryEnabled = browserHistoryEnabled,
                shareBattery = shareBattery,
                shareHistory = shareHistory,
                shareLocationGlobally = shareLocationGlobally,
                biometricLockEnabled = biometricLockEnabled,
                themeMode = themeMode
            )
            if (shareBattery != null || shareHistory != null) {
                val prof = (userProfile.value as? UiState.Success)?.data
                if (prof != null) {
                    repository.saveUserProfile(
                        fullName = prof.fullName,
                        username = prof.username,
                        email = prof.email,
                        phoneNumber = prof.phoneNumber,
                        photoUri = prof.photoUri,
                        shareBattery = shareBattery ?: prof.shareBattery,
                        shareHistory = shareHistory ?: prof.shareHistory
                    )
                }
            }
        }
    }

    fun setAppPin(pin: String) {
        viewModelScope.launch {
            val salt = PinSecurityHelper.generateSalt()
            val hash = PinSecurityHelper.hashPin(pin, salt)
            prefs.setPin(hash, salt)
            showMessage("4-digit PIN protection enabled")
        }
    }

    fun clearAppPin() {
        viewModelScope.launch {
            prefs.clearPin()
            showMessage("PIN protection disabled")
        }
    }
}
