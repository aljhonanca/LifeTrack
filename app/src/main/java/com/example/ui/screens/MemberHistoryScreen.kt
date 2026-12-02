package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.LocalLocationEntity
import com.example.data.remote.CircleMember
import com.example.data.remote.UiState
import com.example.ui.components.MemberAvatar
import com.example.ui.components.OsmdroidMapView
import com.example.ui.components.StatusPillBadge
import com.example.ui.viewmodel.LifeTrackViewModel
import com.example.utils.Formatters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemberHistoryScreen(
    member: CircleMember,
    viewModel: LifeTrackViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val sharedState by viewModel.activeCircleSharedLocations.collectAsStateWithLifecycle()
    val alertsState by viewModel.activeCircleAlerts.collectAsStateWithLifecycle()
    var daysFilter by remember { mutableIntStateOf(7) }

    val cutoffMs = System.currentTimeMillis() - daysFilter * 86_400_000L
    val memberHistory = remember(sharedState, member.userId, daysFilter) {
        val list = (sharedState as? UiState.Success)?.data.orEmpty()
        list.filter { it.userId == member.userId && it.recordedAtMs >= cutoffMs }
            .map {
                LocalLocationEntity(
                    id = it.id,
                    userId = it.userId,
                    deviceId = "",
                    latitude = it.latitude,
                    longitude = it.longitude,
                    address = it.address,
                    accuracy = it.accuracy.toFloat(),
                    speed = it.speed.toFloat(),
                    recordedAtMs = it.recordedAtMs,
                    syncStatus = "SYNCED"
                )
            }
    }
    val memberAlerts = remember(alertsState, member.userId) {
        (alertsState as? UiState.Success)?.data.orEmpty()
            .filter { it.memberUid == member.userId }
    }
    val estimatedDistance = remember(memberHistory) {
        Formatters.computeTotalDistanceMeters(memberHistory)
    }

    val centerLat = memberHistory.firstOrNull()?.latitude ?: member.latitude.takeIf { it != 0.0 } ?: 14.5995
    val centerLng = memberHistory.firstOrNull()?.longitude ?: member.longitude.takeIf { it != 0.0 } ?: 120.9842

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("${member.displayName} History") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        MemberAvatar(member.displayName, member.photoUri, size = 48.dp, online = member.online)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(member.displayName, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = if (member.historySharingEnabled) "Sharing historical GPS routes"
                                else "History sharing disabled — showing last known location only",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusPillBadge(
                            text = if (member.online) "Online" else "Offline",
                            dotColor = if (member.online) Color(0xFF16A34A) else Color(0xFF6B7280)
                        )
                    }
                }
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(selected = daysFilter == 1, onClick = { daysFilter = 1 }, label = { Text("Today") })
                    }
                    item {
                        FilterChip(selected = daysFilter == 7, onClick = { daysFilter = 7 }, label = { Text("Last 7 Days") })
                    }
                    item {
                        FilterChip(selected = daysFilter == 30, onClick = { daysFilter = 30 }, label = { Text("Last 30 Days") })
                    }
                }
            }

            item {
                OsmdroidMapView(
                    centerLat = centerLat,
                    centerLng = centerLng,
                    zoomLevel = 14.5,
                    interactive = true,
                    userLabel = member.displayName,
                    hasLiveFix = member.locationSharingEnabled && (centerLat != 0.0 || centerLng != 0.0),
                    circleMembers = listOf(member),
                    historyPoints = memberHistory,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .clip(RoundedCornerShape(16.dp))
                )
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("Estimated Distance", style = MaterialTheme.typography.labelSmall)
                            Text(Formatters.formatDistanceMeters(estimatedDistance), style = MaterialTheme.typography.titleLarge)
                        }
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("Recorded Samples", style = MaterialTheme.typography.labelSmall)
                            Text("${memberHistory.size}", style = MaterialTheme.typography.titleLarge)
                        }
                    }
                }
            }

            if (memberAlerts.isNotEmpty()) {
                item { Text("Arrival & Departure Records", style = MaterialTheme.typography.titleMedium) }
                items(memberAlerts.take(10), key = { it.id }) { alert ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "${Formatters.formatDateTime(alert.timestampMs)} • ${alert.alertType} ${alert.placeName}",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }

            item { Text("Recorded Locations", style = MaterialTheme.typography.titleMedium) }

            if (memberHistory.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = if (member.locationSharingEnabled) "Last Known Location: ${member.address.ifBlank { Formatters.formatCoordinates(member.latitude, member.longitude) }}"
                                else "Location sharing is disabled by this member.",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = "Updated: ${Formatters.formatDateTime(member.lastLocationAtMs)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(memberHistory, key = { it.id }) { loc ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.LocationOn, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(loc.address, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${Formatters.formatDateTime(loc.recordedAtMs)} • ±${loc.accuracy.toInt()}m",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
