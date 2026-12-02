package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.remote.CircleMember
import com.example.data.remote.UiState
import com.example.services.TrackingStatus
import com.example.ui.components.MemberAvatar
import com.example.ui.components.MetricTileCard
import com.example.ui.components.OsmdroidMapView
import com.example.ui.components.StatusPillBadge
import com.example.ui.viewmodel.LifeTrackViewModel
import com.example.utils.Formatters

@Composable
fun HomeScreen(
    viewModel: LifeTrackViewModel,
    onNavigateToMap: () -> Unit,
    onNavigateToCircle: () -> Unit,
    onNavigateToActivity: () -> Unit
) {
    val profileState by viewModel.userProfile.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val liveTracking by viewModel.liveTracking.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val locations by viewModel.localLocations.collectAsStateWithLifecycle()
    val notifications by viewModel.localNotifications.collectAsStateWithLifecycle()
    val websites by viewModel.localWebsites.collectAsStateWithLifecycle()
    val activityLogs by viewModel.localActivityLogs.collectAsStateWithLifecycle()
    val appUsage by viewModel.appUsage.collectAsStateWithLifecycle()
    val membersState by viewModel.activeCircleMembers.collectAsStateWithLifecycle()
    val pendingSync by viewModel.pendingSyncCount.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val totalDistanceMeters by viewModel.totalDistanceMeters.collectAsStateWithLifecycle()

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        viewModel.refreshDeviceStatus()
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            viewModel.startTracking()
        } else {
            viewModel.showMessage("Location permission is required to record GPS coordinates.")
        }
    }

    val profile = (profileState as? UiState.Success)?.data
    val displayName = profile?.fullName?.ifBlank { "Explorer" } ?: "Explorer"
    val members = (membersState as? UiState.Success)?.data.orEmpty()
    val latestLoc = locations.firstOrNull()
    val currentLat = liveTracking.latitude ?: latestLoc?.latitude ?: 14.5995
    val currentLng = liveTracking.longitude ?: latestLoc?.longitude ?: 120.9842
    val hasFix = liveTracking.latitude != null || latestLoc != null
    val currentAddress = liveTracking.address.ifBlank {
        latestLoc?.address ?: "Tap Start Tracking to record GPS"
    }
    val lastUpdatedMs = liveTracking.updatedAtMs.takeIf { it > 0L } ?: latestLoc?.recordedAtMs ?: 0L
    val accuracy = liveTracking.accuracy.takeIf { it > 0f } ?: latestLoc?.accuracy ?: 0f
    val totalAppUsageMs = appUsage.sumOf { it.totalTimeMs }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Welcome Header & Online/Sync Bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Welcome back,",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.headlineMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatusPillBadge(
                        text = if (telemetry.online) "Online" else "Offline",
                        dotColor = if (telemetry.online) Color(0xFF16A34A) else Color(0xFF6B7280)
                    )
                    IconButton(
                        onClick = { viewModel.syncNow() },
                        enabled = !isSyncing,
                        modifier = Modifier.testTag("sync_now_button")
                    ) {
                        if (isSyncing) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Sync,
                                contentDescription = "Sync records",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }

        // Live GPS Location + Interactive Mini-Map + Tracking Controls
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPillBadge(
                            text = liveTracking.status.label,
                            dotColor = when (liveTracking.status) {
                                TrackingStatus.ACTIVE -> Color(0xFF16A34A)
                                TrackingStatus.PAUSED -> Color(0xFFD97706)
                                TrackingStatus.STOPPED -> Color(0xFF6B7280)
                            },
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        if (hasFix) {
                            Text(
                                text = "±${accuracy.toInt()}m • ${Formatters.formatTime(lastUpdatedMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp)
                            .clip(RoundedCornerShape(16.dp))
                    ) {
                        OsmdroidMapView(
                            centerLat = currentLat,
                            centerLng = currentLng,
                            zoomLevel = if (hasFix) 15.5 else 11.0,
                            interactive = false,
                            userLabel = displayName,
                            hasLiveFix = hasFix,
                            circleMembers = members,
                            modifier = Modifier.fillMaxSize()
                        )
                        FilledTonalButton(
                            onClick = onNavigateToMap,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(8.dp)
                                .testTag("expand_map_button")
                        ) {
                            Icon(Icons.Filled.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Open Map", style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    Text(
                        text = currentAddress,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (hasFix) {
                        Text(
                            text = Formatters.formatCoordinates(currentLat, currentLng),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        when (liveTracking.status) {
                            TrackingStatus.STOPPED -> {
                                Button(
                                    onClick = {
                                        if (telemetry.permissions.fineLocation) {
                                            viewModel.startTracking()
                                        } else {
                                            val perms = buildList {
                                                add(Manifest.permission.ACCESS_FINE_LOCATION)
                                                add(Manifest.permission.ACCESS_COARSE_LOCATION)
                                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                                    add(Manifest.permission.POST_NOTIFICATIONS)
                                                }
                                            }.toTypedArray()
                                            locationPermissionLauncher.launch(perms)
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("start_tracking_button")
                                ) {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Start Tracking")
                                }
                            }
                            TrackingStatus.ACTIVE -> {
                                OutlinedButton(
                                    onClick = { viewModel.pauseTracking() },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("pause_tracking_button")
                                ) {
                                    Icon(Icons.Filled.Pause, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Pause")
                                }
                                Button(
                                    onClick = { viewModel.stopTracking() },
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("stop_tracking_button")
                                ) {
                                    Icon(Icons.Filled.Stop, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Stop")
                                }
                            }
                            TrackingStatus.PAUSED -> {
                                Button(
                                    onClick = { viewModel.resumeTracking() },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("resume_tracking_button")
                                ) {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Resume")
                                }
                                OutlinedButton(
                                    onClick = { viewModel.stopTracking() },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("stop_tracking_button")
                                ) {
                                    Icon(Icons.Filled.Stop, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Stop")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Sync & Device Status Card
        item {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                ),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = if (telemetry.battery.charging) Icons.Filled.BatteryChargingFull else Icons.Filled.BatteryStd,
                            contentDescription = "Battery",
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Device ${telemetry.battery.percentage}% • GPS ${if (telemetry.permissions.gpsEnabled) "On" else "Off"}",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = if (pendingSync > 0) "$pendingSync queued offline • Last sync: ${Formatters.formatDateTime(settings.lastSuccessfulSyncMs)}"
                                else "Last sync: ${Formatters.formatDateTime(settings.lastSuccessfulSyncMs)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (pendingSync > 0) {
                        FilledTonalButton(onClick = { viewModel.syncNow() }) {
                            Text("Sync ($pendingSync)")
                        }
                    }
                }
            }
        }

        // Activity Summary Grid (100% Real Recorded Data)
        item {
            Text("Activity Overview", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    MetricTileCard(
                        title = "Distance",
                        value = Formatters.formatDistanceMeters(totalDistanceMeters),
                        subtitle = "Valid GPS samples",
                        icon = Icons.Filled.Route,
                        onClick = onNavigateToMap,
                        modifier = Modifier.weight(1f)
                    )
                    MetricTileCard(
                        title = "Locations",
                        value = locations.size.toString(),
                        subtitle = "Recorded points",
                        icon = Icons.Filled.GpsFixed,
                        onClick = onNavigateToMap,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    MetricTileCard(
                        title = "App Usage",
                        value = if (telemetry.permissions.usageAccess) Formatters.formatDuration(totalAppUsageMs) else "Authorize",
                        subtitle = if (telemetry.permissions.usageAccess) "${appUsage.size} apps tracked" else "Usage access off",
                        icon = Icons.Filled.Apps,
                        onClick = onNavigateToActivity,
                        modifier = Modifier.weight(1f)
                    )
                    MetricTileCard(
                        title = "Notifications",
                        value = notifications.size.toString(),
                        subtitle = if (telemetry.permissions.notificationListener) "Listener active" else "Grant access",
                        icon = Icons.Filled.Notifications,
                        onClick = onNavigateToActivity,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    MetricTileCard(
                        title = "Websites",
                        value = websites.size.toString(),
                        subtitle = "LifeTrack browser",
                        icon = Icons.Filled.Language,
                        onClick = onNavigateToActivity,
                        modifier = Modifier.weight(1f)
                    )
                    MetricTileCard(
                        title = "Circle Members",
                        value = members.size.toString(),
                        subtitle = "${members.count { it.online }} online now",
                        icon = Icons.Filled.Groups,
                        onClick = onNavigateToCircle,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Circle Members Preview
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("LifeTrack Circle", style = MaterialTheme.typography.titleLarge)
                OutlinedButton(onClick = onNavigateToCircle) {
                    Text("Manage")
                }
            }
            Spacer(Modifier.height(8.dp))
            if (members.isEmpty()) {
                Card(
                    onClick = onNavigateToCircle,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Groups, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("No Circle Members Yet", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Create a LifeTrack Circle or join with an invitation code.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(members, key = { it.userId }) { member ->
                        CirclePreviewChip(member = member, onClick = onNavigateToCircle)
                    }
                }
            }
        }

        // Recent Activity Timeline
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Recent Activity", style = MaterialTheme.typography.titleLarge)
                OutlinedButton(onClick = onNavigateToActivity) {
                    Text("View All")
                }
            }
        }

        if (activityLogs.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.History, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            "No activity recorded yet. Start GPS tracking or authorize monitoring in Activity.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(activityLogs.take(6), key = { it.id }) { log ->
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${Formatters.formatTime(log.timestampMs)} • ${log.title}",
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = log.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        StatusPillBadge(
                            text = if (log.syncStatus == "SYNCED") "Synced" else "Local",
                            dotColor = if (log.syncStatus == "SYNCED") Color(0xFF16A34A) else Color(0xFF4285F4)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CirclePreviewChip(member: CircleMember, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.width(160.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MemberAvatar(
                    displayName = member.displayName,
                    photoUri = member.photoUri,
                    size = 38.dp,
                    online = member.online
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = member.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (member.batterySharingEnabled) "${member.batteryLevel}%" else "Private",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (member.locationSharingEnabled) member.address.ifBlank { "Location shared" } else "Sharing paused",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
