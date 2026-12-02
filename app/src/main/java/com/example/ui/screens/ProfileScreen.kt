package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.AccuracyPreference
import com.example.data.local.ThemeMode
import com.example.data.remote.AuthHelper
import com.example.data.remote.UiState
import com.example.ui.components.MemberAvatar
import com.example.ui.components.StatusPillBadge
import com.example.ui.viewmodel.LifeTrackViewModel
import com.example.utils.DeviceStatusHelper
import com.example.utils.Formatters
import com.example.utils.PinSecurityHelper
import com.example.utils.ReportExporter
import com.example.utils.ReportPayload

@Composable
fun ProfileScreen(viewModel: LifeTrackViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    val profileState by viewModel.userProfile.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val circlesState by viewModel.circlesState.collectAsStateWithLifecycle()
    val devicesState by viewModel.cloudDevices.collectAsStateWithLifecycle()
    val locations by viewModel.localLocations.collectAsStateWithLifecycle()
    val appUsage by viewModel.appUsage.collectAsStateWithLifecycle()
    val notifications by viewModel.localNotifications.collectAsStateWithLifecycle()
    val websites by viewModel.localWebsites.collectAsStateWithLifecycle()
    val activityLogs by viewModel.localActivityLogs.collectAsStateWithLifecycle()
    val totalDistanceMeters by viewModel.totalDistanceMeters.collectAsStateWithLifecycle()

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshDeviceStatus()
        viewModel.refreshAppUsage()
    }

    val profile = (profileState as? UiState.Success)?.data
    val circles = (circlesState as? UiState.Success)?.data.orEmpty()
    val devices = (devicesState as? UiState.Success)?.data.orEmpty()
    val biometricSupported = remember(context) { PinSecurityHelper.isBiometricAvailable(context) }

    var showEditProfileDialog by remember { mutableStateOf(false) }
    var showPinDialog by remember { mutableStateOf(false) }
    var showClearLocalDialog by remember { mutableStateOf(false) }
    var showDeleteCloudDialog by remember { mutableStateOf(false) }
    var showPrivacyPolicyDialog by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null && profile != null) {
            viewModel.saveProfile(
                fullName = profile.fullName,
                username = profile.username,
                email = profile.email,
                phoneNumber = profile.phoneNumber,
                photoUri = uri.toString(),
                shareBattery = profile.shareBattery,
                shareHistory = profile.shareHistory
            )
        }
    }

    val singlePermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshDeviceStatus()
    }

    val bgLocationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshDeviceStatus()
        viewModel.updateTrackingConfig(backgroundTracking = granted)
        if (!granted) {
            viewModel.showMessage("Allow 'All the time' location access in Settings for background tracking.")
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Account Profile Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        MemberAvatar(
                            displayName = profile?.fullName ?: "User",
                            photoUri = profile?.photoUri,
                            size = 64.dp,
                            online = telemetry.online
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(profile?.fullName?.ifBlank { "LifeTrack Member" } ?: "Loading...", style = MaterialTheme.typography.titleLarge)
                            Text(
                                text = "@${profile?.username?.ifBlank { "member" } ?: "member"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = profile?.email ?: "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val joinedMs = profile?.createdAt?.toDate()?.time ?: 0L
                            if (joinedMs > 0L) {
                                Text(
                                    text = "Joined ${Formatters.formatDate(joinedMs)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        IconButton(onClick = { showEditProfileDialog = true }, modifier = Modifier.testTag("edit_profile_button")) {
                            Icon(Icons.Filled.Edit, contentDescription = "Edit profile")
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.PhotoCamera, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Avatar")
                        }
                        OutlinedButton(
                            onClick = { showEditProfileDialog = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Edit, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Edit Info")
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        StatusPillBadge("${circles.size} Circles", MaterialTheme.colorScheme.primary)
                        StatusPillBadge("${devices.size.coerceAtLeast(1)} Devices", MaterialTheme.colorScheme.tertiary)
                    }
                }
            }
        }

        // Connected Devices Section
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.PhoneAndroid, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("Connected Devices", style = MaterialTheme.typography.titleMedium)
                    }
                    if (devices.isEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.BatteryChargingFull, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "${Build.MODEL} • ${telemetry.battery.percentage}% • ${if (telemetry.online) "Online" else "Offline"}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    } else {
                        devices.forEach { dev ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(dev.deviceName, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "Battery ${dev.batteryLevel}% • Tracking: ${dev.trackingStatus} • ${Formatters.formatDateTime(dev.lastSeenMs)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                val isOnline = dev.connectionStatus.equals("ONLINE", ignoreCase = true)
                                StatusPillBadge(
                                    text = if (isOnline) "Online" else "Offline",
                                    dotColor = if (isOnline) Color(0xFF16A34A) else Color(0xFF6B7280)
                                )
                            }
                        }
                    }
                }
            }
        }

        // GPS Tracking Configuration
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("GPS Tracking Configuration", style = MaterialTheme.typography.titleMedium)
                    Text("Update Interval", style = MaterialTheme.typography.labelMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(listOf(5, 15, 30, 60)) { sec ->
                            FilterChip(
                                selected = settings.updateIntervalSec == sec,
                                onClick = { viewModel.updateTrackingConfig(intervalSec = sec) },
                                label = { Text("${sec}s") }
                            )
                        }
                    }

                    Text("Accuracy Preference", style = MaterialTheme.typography.labelMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(AccuracyPreference.entries) { mode ->
                            FilterChip(
                                selected = settings.accuracyMode == mode,
                                onClick = { viewModel.updateTrackingConfig(accuracyMode = mode) },
                                label = { Text(mode.label) }
                            )
                        }
                    }

                    SettingToggleRow(
                        title = "Battery Saver Mode",
                        subtitle = "Reduces GPS frequency when battery preservation is needed",
                        checked = settings.batterySaverMode,
                        onCheckedChange = { viewModel.updateTrackingConfig(batterySaver = it) }
                    )
                    SettingToggleRow(
                        title = "Background Location Tracking",
                        subtitle = if (telemetry.permissions.backgroundLocation) "Authorized for background updates" else "Tap to grant background permission",
                        checked = settings.backgroundTracking && telemetry.permissions.backgroundLocation,
                        onCheckedChange = { enabled ->
                            if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !telemetry.permissions.backgroundLocation) {
                                if (!telemetry.permissions.fineLocation) {
                                    singlePermLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                                } else {
                                    bgLocationLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                                }
                            } else {
                                viewModel.updateTrackingConfig(backgroundTracking = enabled)
                            }
                        }
                    )
                    SettingToggleRow(
                        title = "Auto-Start Tracking on Boot",
                        subtitle = "Resumes location tracking after device restart when permitted by OS",
                        checked = settings.autoStartOnBoot,
                        onCheckedChange = { viewModel.updateTrackingConfig(autoStartOnBoot = it) }
                    )
                }
            }
        }

        // Circle & Privacy Preferences
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Security, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("Circle & Privacy Controls", style = MaterialTheme.typography.titleMedium)
                    }
                    SettingToggleRow(
                        title = "Share Live Location Globally",
                        subtitle = "Allows active LifeTrack circles to receive GPS updates",
                        checked = settings.shareLocationGlobally,
                        onCheckedChange = { viewModel.updatePrivacyConfig(shareLocationGlobally = it) }
                    )
                    SettingToggleRow(
                        title = "Share Battery Status",
                        subtitle = "Shows your battery percentage to authorized circle members",
                        checked = settings.shareBattery,
                        onCheckedChange = { viewModel.updatePrivacyConfig(shareBattery = it) }
                    )
                    SettingToggleRow(
                        title = "Share Location History",
                        subtitle = "Allows circle members to inspect your historical travel route",
                        checked = settings.shareHistory,
                        onCheckedChange = { viewModel.updatePrivacyConfig(shareHistory = it) }
                    )
                }
            }
        }

        // Transparent Permissions Hub
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.PrivacyTip, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("Permissions Hub", style = MaterialTheme.typography.titleMedium)
                    }
                    PermissionActionRow("Fine GPS Location", telemetry.permissions.fineLocation) {
                        singlePermLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        PermissionActionRow("Background Location", telemetry.permissions.backgroundLocation) {
                            if (!telemetry.permissions.fineLocation) {
                                singlePermLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                            } else {
                                bgLocationLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                            }
                        }
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        PermissionActionRow("Post Notifications", telemetry.permissions.notifications) {
                            singlePermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                    PermissionActionRow("Camera (QR Scanner)", telemetry.permissions.camera) {
                        singlePermLauncher.launch(Manifest.permission.CAMERA)
                    }
                    PermissionActionRow("Usage Access (App Screen Time)", telemetry.permissions.usageAccess) {
                        DeviceStatusHelper.openUsageAccessSettings(context)
                    }
                    PermissionActionRow("Notification Listener", telemetry.permissions.notificationListener) {
                        DeviceStatusHelper.openNotificationListenerSettings(context)
                    }
                    PermissionActionRow("Device Location / GPS", telemetry.permissions.gpsEnabled) {
                        DeviceStatusHelper.openLocationSettings(context)
                    }
                }
            }
        }

        // Security, Biometrics & PIN + Theme
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Lock, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("Security & Appearance", style = MaterialTheme.typography.titleMedium)
                    }
                    SettingToggleRow(
                        title = "Biometric App Lock",
                        subtitle = if (biometricSupported) "Require fingerprint/face authentication on launch" else "Biometric hardware not enrolled on this device",
                        checked = settings.biometricLockEnabled,
                        enabled = biometricSupported,
                        onCheckedChange = { viewModel.updatePrivacyConfig(biometricLockEnabled = it) }
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { showPinDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("manage_pin_button")
                        ) {
                            Icon(Icons.Filled.Fingerprint, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (settings.pinHash.isBlank()) "Set 4-Digit PIN" else "Change PIN")
                        }
                        if (settings.pinHash.isNotBlank()) {
                            OutlinedButton(
                                onClick = { viewModel.clearAppPin() },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Remove PIN")
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Palette, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(6.dp))
                        Text("App Theme", style = MaterialTheme.typography.labelMedium)
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(ThemeMode.entries) { mode ->
                            FilterChip(
                                selected = settings.themeMode == mode,
                                onClick = { viewModel.updatePrivacyConfig(themeMode = mode) },
                                label = { Text(mode.label) }
                            )
                        }
                    }
                }
            }
        }

        // Data Management & Sign Out
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Data Management & Account", style = MaterialTheme.typography.titleMedium)

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { viewModel.syncNow() },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Sync, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Sync Now")
                        }
                        OutlinedButton(
                            onClick = {
                                try {
                                    val payload = ReportPayload(
                                        dateRangeLabel = "All Personal Data",
                                        includeLocations = true,
                                        includeAppUsage = true,
                                        includeNotifications = true,
                                        includeWebsites = true,
                                        includeCircles = true,
                                        locations = locations,
                                        appUsage = appUsage,
                                        notifications = notifications,
                                        websites = websites,
                                        activityLogs = activityLogs,
                                        circleMemberCount = circles.sumOf { it.memberUids.size },
                                        totalDistanceMeters = totalDistanceMeters
                                    )
                                    ReportExporter.exportCsvAndShare(context, payload)
                                } catch (e: Exception) {
                                    viewModel.showMessage(e.message ?: "Export failed")
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Share, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Export Data")
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { showClearLocalDialog = true },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.DeleteForever, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Clear Local")
                        }
                        OutlinedButton(
                            onClick = { showDeleteCloudDialog = true },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.CloudOff, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Delete Cloud")
                        }
                    }

                    OutlinedButton(
                        onClick = { showPrivacyPolicyDialog = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.PrivacyTip, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Privacy Policy & OS Disclosures")
                    }

                    Button(
                        onClick = {
                            AuthHelper.signOut(
                                credentialManager = credentialManager,
                                scope = scope
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ExitToApp, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Sign Out")
                    }
                }
            }
        }
    }

    if (showEditProfileDialog && profile != null) {
        var fullName by remember(profile) { mutableStateOf(profile.fullName) }
        var username by remember(profile) { mutableStateOf(profile.username) }
        var phone by remember(profile) { mutableStateOf(profile.phoneNumber.orEmpty()) }

        AlertDialog(
            onDismissRequest = { showEditProfileDialog = false },
            title = { Text("Edit Profile") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = fullName,
                        onValueChange = { fullName = it },
                        label = { Text("Full Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text("Username") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text("Optional Phone Number") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveProfile(
                            fullName = fullName,
                            username = username,
                            email = profile.email,
                            phoneNumber = phone.ifBlank { null },
                            photoUri = profile.photoUri,
                            shareBattery = profile.shareBattery,
                            shareHistory = profile.shareHistory
                        )
                        showEditProfileDialog = false
                    },
                    enabled = fullName.trim().isNotEmpty()
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showEditProfileDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showPinDialog) {
        var pinInput by remember { mutableStateOf("") }
        var pinConfirm by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            title = { Text("Set 4-Digit App PIN") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { if (it.length <= 4 && it.all { ch -> ch.isDigit() }) pinInput = it },
                        label = { Text("Enter 4-digit PIN") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = pinConfirm,
                        onValueChange = { if (it.length <= 4 && it.all { ch -> ch.isDigit() }) pinConfirm = it },
                        label = { Text("Confirm 4-digit PIN") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.setAppPin(pinInput)
                        showPinDialog = false
                    },
                    enabled = pinInput.length == 4 && pinInput == pinConfirm
                ) {
                    Text("Enable PIN")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showPinDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showClearLocalDialog) {
        AlertDialog(
            onDismissRequest = { showClearLocalDialog = false },
            title = { Text("Clear Local History?") },
            text = { Text("This deletes locally cached GPS points, notifications, website visits, and activity logs from this phone.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearLocalHistory()
                        showClearLocalDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Clear Local") }
            },
            dismissButton = {
                OutlinedButton(onClick = { showClearLocalDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showDeleteCloudDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteCloudDialog = false },
            title = { Text("Delete Cloud History?") },
            text = { Text("This permanently deletes your personal cloud location records and cloud activity logs from Firestore.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteCloudRecords()
                        showDeleteCloudDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete Cloud") }
            },
            dismissButton = {
                OutlinedButton(onClick = { showDeleteCloudDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showPrivacyPolicyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyPolicyDialog = false },
            title = { Text("Privacy Policy & OS Disclosures") },
            text = {
                Text(
                    "• GPS tracking runs only with your explicit consent via a visible foreground notification.\n" +
                        "• LifeTrack Circle shares coordinates only with circles you join or create; you may pause sharing at any time.\n" +
                        "• App usage reports aggregated foreground time via Android UsageStatsManager after Usage Access permission is granted.\n" +
                        "• Notification history stores non-sensitive alerts locally after Notification Listener consent, automatically filtering OTPs and passwords.\n" +
                        "• Website history only logs pages opened inside the integrated LifeTrack Browser when recording is enabled.",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                TextButton(onClick = { showPrivacyPolicyDialog = false }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

@Composable
private fun PermissionActionRow(
    label: String,
    granted: Boolean,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            StatusPillBadge(
                text = if (granted) "Authorized" else "Action Needed",
                dotColor = if (granted) Color(0xFF16A34A) else Color(0xFFD97706)
            )
        }
        if (!granted) {
            OutlinedButton(onClick = onAction) { Text("Configure") }
        }
    }
}
