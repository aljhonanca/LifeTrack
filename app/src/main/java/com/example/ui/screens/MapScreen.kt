package com.example.ui.screens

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.remote.CircleMember
import com.example.data.remote.UiState
import com.example.ui.components.MemberAvatar
import com.example.ui.components.OsmdroidMapView
import com.example.ui.components.StatusPillBadge
import com.example.ui.viewmodel.LifeTrackViewModel
import com.example.utils.Formatters

@Composable
fun MapScreen(
    viewModel: LifeTrackViewModel,
    onOpenMemberHistory: (CircleMember) -> Unit
) {
    val liveTracking by viewModel.liveTracking.collectAsStateWithLifecycle()
    val locations by viewModel.localLocations.collectAsStateWithLifecycle()
    val savedPlaces by viewModel.localSavedPlaces.collectAsStateWithLifecycle()
    val membersState by viewModel.activeCircleMembers.collectAsStateWithLifecycle()
    val activeCircleId by viewModel.activeCircleId.collectAsStateWithLifecycle()

    val members = (membersState as? UiState.Success)?.data.orEmpty()
    val latestLoc = locations.firstOrNull()
    val defaultLat = liveTracking.latitude ?: latestLoc?.latitude ?: 14.5995
    val defaultLng = liveTracking.longitude ?: latestLoc?.longitude ?: 120.9842
    val hasFix = liveTracking.latitude != null || latestLoc != null

    var focusLat by remember { mutableStateOf<Double?>(null) }
    var focusLng by remember { mutableStateOf<Double?>(null) }
    var selectedMember by remember { mutableStateOf<CircleMember?>(null) }
    var showRouteLayer by remember { mutableStateOf(true) }
    var showPlacesLayer by remember { mutableStateOf(true) }
    var historyDaysFilter by remember { mutableIntStateOf(1) }
    var showAddPlaceDialog by remember { mutableStateOf(false) }

    val cutoffMs = System.currentTimeMillis() - historyDaysFilter * 86_400_000L
    val filteredRoute = remember(locations, historyDaysFilter) {
        locations.filter { it.recordedAtMs >= cutoffMs }
    }

    val mapCenterLat = focusLat ?: defaultLat
    val mapCenterLng = focusLng ?: defaultLng

    Box(modifier = Modifier.fillMaxSize()) {
        OsmdroidMapView(
            centerLat = mapCenterLat,
            centerLng = mapCenterLng,
            zoomLevel = if (hasFix || focusLat != null) 15.5 else 11.0,
            interactive = true,
            userLabel = "You",
            hasLiveFix = hasFix,
            circleMembers = members,
            historyPoints = if (showRouteLayer) filteredRoute else emptyList(),
            savedPlaces = if (showPlacesLayer) savedPlaces else emptyList(),
            onMemberTapped = { member ->
                selectedMember = member
                focusLat = member.latitude
                focusLng = member.longitude
            },
            modifier = Modifier.fillMaxSize()
        )

        // Top Filter & Focus Overlay
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = showRouteLayer,
                        onClick = { showRouteLayer = !showRouteLayer },
                        label = { Text("Route (${filteredRoute.size})") },
                        leadingIcon = { Icon(Icons.Filled.History, null, Modifier.size(16.dp)) }
                    )
                }
                item {
                    FilterChip(
                        selected = showPlacesLayer,
                        onClick = { showPlacesLayer = !showPlacesLayer },
                        label = { Text("Places (${savedPlaces.size})") },
                        leadingIcon = { Icon(Icons.Filled.Place, null, Modifier.size(16.dp)) }
                    )
                }
                item {
                    FilterChip(
                        selected = historyDaysFilter == 1,
                        onClick = { historyDaysFilter = 1 },
                        label = { Text("Today") }
                    )
                }
                item {
                    FilterChip(
                        selected = historyDaysFilter == 7,
                        onClick = { historyDaysFilter = 7 },
                        label = { Text("7 Days") }
                    )
                }
                item {
                    FilterChip(
                        selected = historyDaysFilter == 30,
                        onClick = { historyDaysFilter = 30 },
                        label = { Text("30 Days") }
                    )
                }
            }

            if (members.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(members, key = { it.userId }) { member ->
                        Surface(
                            onClick = {
                                selectedMember = member
                                if (member.locationSharingEnabled && (member.latitude != 0.0 || member.longitude != 0.0)) {
                                    focusLat = member.latitude
                                    focusLng = member.longitude
                                }
                            },
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                            tonalElevation = 4.dp,
                            shape = MaterialTheme.shapes.large
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                MemberAvatar(member.displayName, member.photoUri, size = 28.dp, online = member.online)
                                Spacer(Modifier.width(8.dp))
                                Text(member.displayName.substringBefore(" "), style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }

        // Bottom Saved Places / Selected Member Card + FABs
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                FloatingActionButton(
                    onClick = {
                        focusLat = null
                        focusLng = null
                        selectedMember = null
                    },
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("recenter_map_fab")
                ) {
                    Icon(Icons.Filled.MyLocation, contentDescription = "Center on my location")
                }
                Spacer(Modifier.width(10.dp))
                FloatingActionButton(
                    onClick = { showAddPlaceDialog = true },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("add_saved_place_fab")
                ) {
                    Icon(Icons.Filled.AddLocationAlt, contentDescription = "Add saved place")
                }
            }

            if (selectedMember != null) {
                val m = selectedMember!!
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            MemberAvatar(m.displayName, m.photoUri, size = 44.dp, online = m.online)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(m.displayName, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = if (m.locationSharingEnabled) m.address.ifBlank { Formatters.formatCoordinates(m.latitude, m.longitude) } else "Location sharing disabled",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            StatusPillBadge(
                                text = if (m.online) "Online" else "Offline",
                                dotColor = if (m.online) Color(0xFF16A34A) else Color(0xFF6B7280)
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Updated ${Formatters.formatDateTime(m.lastLocationAtMs)} • ±${m.accuracy.toInt()}m",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = { selectedMember = null }) { Text("Close") }
                                Button(onClick = { onOpenMemberHistory(m) }) { Text("History") }
                            }
                        }
                    }
                }
            } else if (savedPlaces.isNotEmpty() && showPlacesLayer) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 2.dp)
                ) {
                    items(savedPlaces, key = { it.id }) { place ->
                        Card(
                            onClick = {
                                focusLat = place.latitude
                                focusLng = place.longitude
                            },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.Place, null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Column {
                                    Text(place.placeName, style = MaterialTheme.typography.labelLarge)
                                    Text("${place.radiusMeters.toInt()}m radius", style = MaterialTheme.typography.labelSmall)
                                }
                                IconButton(
                                    onClick = { viewModel.deleteSavedPlace(place.id) },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Delete place", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddPlaceDialog) {
        var placeName by remember { mutableStateOf("") }
        var radius by remember { mutableFloatStateOf(150f) }
        var alertArrive by remember { mutableStateOf(true) }
        var alertLeave by remember { mutableStateOf(true) }

        AlertDialog(
            onDismissRequest = { showAddPlaceDialog = false },
            title = { Text("Add Saved Place") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Uses current map center (${Formatters.formatCoordinates(mapCenterLat, mapCenterLng)}) for geofence alerts.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = placeName,
                        onValueChange = { placeName = it },
                        label = { Text("Place Name (e.g., Home, School, Office)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Geofence Radius: ${radius.toInt()} m", style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = radius,
                        onValueChange = { radius = it },
                        valueRange = 100f..1000f
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Alert on Arrival")
                        Switch(checked = alertArrive, onCheckedChange = { alertArrive = it })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Alert on Departure")
                        Switch(checked = alertLeave, onCheckedChange = { alertLeave = it })
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.addSavedPlace(
                            name = placeName,
                            lat = mapCenterLat,
                            lng = mapCenterLng,
                            radiusMeters = radius,
                            alertOnArrive = alertArrive,
                            alertOnLeave = alertLeave,
                            circleId = activeCircleId
                        )
                        showAddPlaceDialog = false
                    },
                    enabled = placeName.trim().isNotEmpty()
                ) {
                    Text("Save Place")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showAddPlaceDialog = false }) { Text("Cancel") }
            }
        )
    }
}
