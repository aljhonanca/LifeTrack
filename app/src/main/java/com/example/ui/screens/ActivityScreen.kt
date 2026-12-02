package com.example.ui.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.LocalActivityLogEntity
import com.example.data.local.LocalNotificationEntity
import com.example.data.remote.UiState
import com.example.ui.components.DrawableIcon
import com.example.ui.components.StatusPillBadge
import com.example.ui.components.UsageBarChart
import com.example.ui.viewmodel.LifeTrackViewModel
import com.example.utils.AppUsageRecord
import com.example.utils.DeviceStatusHelper
import com.example.utils.Formatters
import com.example.utils.ReportExporter
import com.example.utils.ReportPayload
import java.util.Calendar

private enum class ActivitySubTab(val label: String) {
    TIMELINE("Timeline"),
    APP_USAGE("App Usage"),
    NOTIFICATIONS("Notifications"),
    WEBSITES("Websites"),
    REPORTS("Reports")
}

private enum class DateRangeFilter(val label: String) {
    TODAY("Today"),
    YESTERDAY("Yesterday"),
    WEEK("7 Days"),
    MONTH("30 Days"),
    ALL("All")
}

private fun startOfDayMs(daysAgo: Int): Long {
    val cal = Calendar.getInstance()
    cal.set(Calendar.HOUR_OF_DAY, 0)
    cal.set(Calendar.MINUTE, 0)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    cal.add(Calendar.DAY_OF_YEAR, -daysAgo)
    return cal.timeInMillis
}

private fun matchesDateFilter(timestampMs: Long, filter: DateRangeFilter): Boolean {
    return when (filter) {
        DateRangeFilter.TODAY -> timestampMs >= startOfDayMs(0)
        DateRangeFilter.YESTERDAY -> {
            val yStart = startOfDayMs(1)
            val tStart = startOfDayMs(0)
            timestampMs in yStart until tStart
        }
        DateRangeFilter.WEEK -> timestampMs >= System.currentTimeMillis() - 7 * 86_400_000L
        DateRangeFilter.MONTH -> timestampMs >= System.currentTimeMillis() - 30 * 86_400_000L
        DateRangeFilter.ALL -> true
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun ActivityScreen(
    viewModel: LifeTrackViewModel,
    onOpenBrowser: (String) -> Unit
) {
    var selectedTabIndex by remember { mutableIntStateOf(0) }
    val tabs = ActivitySubTab.entries

    Column(modifier = Modifier.fillMaxSize()) {
        PrimaryScrollableTabRow(
            selectedTabIndex = selectedTabIndex,
            edgePadding = 12.dp
        ) {
            tabs.forEachIndexed { index, tab ->
                Tab(
                    selected = selectedTabIndex == index,
                    onClick = { selectedTabIndex = index },
                    text = { Text(tab.label) },
                    modifier = Modifier.testTag("activity_tab_${tab.name.lowercase()}")
                )
            }
        }

        when (tabs[selectedTabIndex]) {
            ActivitySubTab.TIMELINE -> TimelineSubScreen(viewModel)
            ActivitySubTab.APP_USAGE -> AppUsageSubScreen(viewModel)
            ActivitySubTab.NOTIFICATIONS -> NotificationsSubScreen(viewModel)
            ActivitySubTab.WEBSITES -> WebsitesSubScreen(viewModel, onOpenBrowser)
            ActivitySubTab.REPORTS -> ReportsSubScreen(viewModel)
        }
    }
}

@Composable
private fun TimelineSubScreen(viewModel: LifeTrackViewModel) {
    val logs by viewModel.localActivityLogs.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    var dateFilter by remember { mutableStateOf(DateRangeFilter.WEEK) }
    var selectedCategory by remember { mutableStateOf("ALL") }
    var expandedId by remember { mutableStateOf<String?>(null) }

    val categories = listOf("ALL", "LOCATION", "APP_USAGE", "NOTIFICATION", "WEBSITE", "SHARING", "SYNC")

    val filtered = remember(logs, query, dateFilter, selectedCategory) {
        val q = query.trim().lowercase()
        logs.filter { log ->
            matchesDateFilter(log.timestampMs, dateFilter) &&
                (selectedCategory == "ALL" || log.category == selectedCategory) &&
                (q.isEmpty() || log.title.lowercase().contains(q) || log.description.lowercase().contains(q))
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Search timeline records") },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("timeline_search_input")
            )
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(DateRangeFilter.entries) { range ->
                    FilterChip(
                        selected = dateFilter == range,
                        onClick = { dateFilter = range },
                        label = { Text(range.label) }
                    )
                }
            }
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(categories) { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        label = { Text(if (cat == "ALL") "All Categories" else cat.replace('_', ' ')) }
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyActivityCard(
                    icon = Icons.Filled.History,
                    title = "No Timeline Activity Found",
                    message = "Recorded GPS fixes, authorized notifications, LifeTrack browser visits, and circle sync events appear here chronologically."
                )
            }
        } else {
            items(filtered, key = { it.id }) { log ->
                TimelineLogCard(
                    log = log,
                    expanded = expandedId == log.id,
                    onToggleExpand = { expandedId = if (expandedId == log.id) null else log.id }
                )
            }
        }
    }
}

@Composable
private fun TimelineLogCard(
    log: LocalActivityLogEntity,
    expanded: Boolean,
    onToggleExpand: () -> Unit
) {
    Card(
        onClick = onToggleExpand,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = log.category.replace('_', ' '),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                StatusPillBadge(
                    text = when (log.syncStatus) {
                        "SYNCED" -> "Cloud Synced"
                        "PENDING" -> "Queued"
                        else -> "Local Only"
                    },
                    dotColor = when (log.syncStatus) {
                        "SYNCED" -> Color(0xFF16A34A)
                        "PENDING" -> Color(0xFFD97706)
                        else -> Color(0xFF4285F4)
                    }
                )
            }
            Text(log.title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = log.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (expanded) 10 else 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = Formatters.formatDateTime(log.timestampMs),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun AppUsageSubScreen(viewModel: LifeTrackViewModel) {
    val context = LocalContext.current
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val appUsage by viewModel.appUsage.collectAsStateWithLifecycle()
    val daysBack by viewModel.appUsageDays.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }

    val filtered = remember(appUsage, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) appUsage
        else appUsage.filter { it.appName.lowercase().contains(q) || it.packageName.lowercase().contains(q) }
    }
    val totalMs = filtered.sumOf { it.totalTimeMs }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Apps, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("Owner App Usage Analytics", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        "Android reports aggregated foreground usage via UsageStatsManager only after explicit Usage Access approval. Sensitive in-app screen content is never collected.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!telemetry.permissions.usageAccess) {
                        Spacer(Modifier.height(4.dp))
                        Button(
                            onClick = { DeviceStatusHelper.openUsageAccessSettings(context) },
                            modifier = Modifier.testTag("grant_usage_access_button")
                        ) {
                            Text("Grant Usage Access")
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Total Screen Time: ${Formatters.formatDuration(totalMs)}",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            FilledTonalButton(onClick = { viewModel.refreshAppUsage(daysBack) }) {
                                Text("Refresh")
                            }
                        }
                    }
                }
            }
        }

        if (telemetry.permissions.usageAccess) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = daysBack == 1,
                            onClick = { viewModel.refreshAppUsage(1) },
                            label = { Text("Today") }
                        )
                    }
                    item {
                        FilterChip(
                            selected = daysBack == 7,
                            onClick = { viewModel.refreshAppUsage(7) },
                            label = { Text("Weekly (7d)") }
                        )
                    }
                    item {
                        FilterChip(
                            selected = daysBack == 30,
                            onClick = { viewModel.refreshAppUsage(30) },
                            label = { Text("Monthly (30d)") }
                        )
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Filter apps") },
                    leadingIcon = { Icon(Icons.Filled.Search, null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (filtered.isNotEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Top Apps Breakdown", style = MaterialTheme.typography.titleSmall)
                            UsageBarChart(
                                items = filtered.take(6).map { it.appName to (it.totalTimeMs / 60_000f).coerceAtLeast(1f) }
                            )
                        }
                    }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    EmptyActivityCard(
                        icon = Icons.Filled.Apps,
                        title = "No Usage Data Recorded Yet",
                        message = "No foreground app usage was returned for this period."
                    )
                }
            } else {
                items(filtered, key = { it.packageName }) { record ->
                    AppUsageItemRow(record)
                }
            }
        }
    }
}

@Composable
private fun AppUsageItemRow(record: AppUsageRecord) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DrawableIcon(
                drawable = record.icon,
                contentDescription = record.appName,
                modifier = Modifier.size(42.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(record.appName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    text = "Last used: ${Formatters.formatDateTime(record.lastUsedMs)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = Formatters.formatDuration(record.totalTimeMs),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun NotificationsSubScreen(viewModel: LifeTrackViewModel) {
    val context = LocalContext.current
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val notifications by viewModel.localNotifications.collectAsStateWithLifecycle()

    var query by remember { mutableStateOf("") }
    var selectedApp by remember { mutableStateOf("ALL") }

    val appNames = remember(notifications) {
        listOf("ALL") + notifications.map { it.appName }.distinct().sorted()
    }

    val filtered = remember(notifications, query, selectedApp) {
        val q = query.trim().lowercase()
        notifications.filter { n ->
            (selectedApp == "ALL" || n.appName == selectedApp) &&
                (q.isEmpty() || n.appName.lowercase().contains(q) || n.title.lowercase().contains(q) || n.content.lowercase().contains(q))
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Notifications, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("Authorized Notification History", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        "Stored locally on your device only. Verification codes, OTPs, and password notifications are automatically filtered out.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!telemetry.permissions.notificationListener) {
                        Spacer(Modifier.height(4.dp))
                        Button(
                            onClick = { DeviceStatusHelper.openNotificationListenerSettings(context) },
                            modifier = Modifier.testTag("grant_notification_listener_button")
                        ) {
                            Text("Enable Notification Access")
                        }
                    } else {
                        StatusPillBadge(
                            text = "Notification Listener Active (${notifications.size} saved)",
                            dotColor = Color(0xFF16A34A)
                        )
                    }
                }
            }
        }

        if (settings.excludedNotificationPackages.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Excluded Packages (Tap to Re-Enable)", style = MaterialTheme.typography.labelMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(settings.excludedNotificationPackages.toList()) { pkg ->
                            FilterChip(
                                selected = true,
                                onClick = { viewModel.toggleExcludedNotificationApp(pkg) },
                                label = { Text(pkg.substringAfterLast('.')) },
                                trailingIcon = { Icon(Icons.Filled.Delete, null, Modifier.size(14.dp)) }
                            )
                        }
                    }
                }
            }
        }

        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Search notifications") },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (appNames.size > 1) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(appNames) { app ->
                        FilterChip(
                            selected = selectedApp == app,
                            onClick = { selectedApp = app },
                            label = { Text(if (app == "ALL") "All Apps" else app) }
                        )
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyActivityCard(
                    icon = Icons.Filled.Notifications,
                    title = "No Notifications Logged Yet",
                    message = "Once Notification Listener access is granted, non-sensitive notifications appear here."
                )
            }
        } else {
            items(filtered, key = { it.id }) { notif ->
                NotificationLogCard(
                    notification = notif,
                    onMarkViewed = { viewModel.markNotificationViewed(notif.id) },
                    onExcludeApp = { viewModel.toggleExcludedNotificationApp(notif.packageName) },
                    onDelete = { viewModel.deleteNotification(notif.id) }
                )
            }
        }
    }
}

@Composable
private fun NotificationLogCard(
    notification: LocalNotificationEntity,
    onMarkViewed: () -> Unit,
    onExcludeApp: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (notification.viewed) {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (notification.viewed) 0.dp else 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    StatusPillBadge(
                        text = notification.appName,
                        dotColor = MaterialTheme.colorScheme.primary,
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = Formatters.formatDateTime(notification.receivedAtMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row {
                    if (!notification.viewed) {
                        IconButton(onClick = onMarkViewed, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = "Mark viewed", modifier = Modifier.size(18.dp))
                        }
                    }
                    IconButton(onClick = onExcludeApp, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Filled.Block, contentDescription = "Exclude app notifications", modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete notification", modifier = Modifier.size(18.dp))
                    }
                }
            }
            Text(
                text = notification.title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
            )
            Text(
                text = notification.content.ifBlank { "No message preview text provided by ${notification.appName}." },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun WebsitesSubScreen(
    viewModel: LifeTrackViewModel,
    onOpenBrowser: (String) -> Unit
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val visits by viewModel.localWebsites.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    var selectedDomain by remember { mutableStateOf("ALL") }

    val topDomains = remember(visits) {
        visits.groupingBy { it.domain }.eachCount().entries.sortedByDescending { it.value }.take(5)
    }

    val filtered = remember(visits, query, selectedDomain) {
        val q = query.trim().lowercase()
        visits.filter { v ->
            (selectedDomain == "ALL" || v.domain == selectedDomain) &&
                (q.isEmpty() || v.websiteName.lowercase().contains(q) || v.domain.lowercase().contains(q) || v.url.lowercase().contains(q))
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Language, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("LifeTrack Browser Integration", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        "Android isolates third-party browser histories for privacy. Website visits opened inside the built-in LifeTrack Browser are logged transparently below when recording is enabled.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Record Browser Visits", style = MaterialTheme.typography.titleSmall)
                        Switch(
                            checked = settings.browserHistoryEnabled,
                            onCheckedChange = { viewModel.updatePrivacyConfig(browserHistoryEnabled = it) }
                        )
                    }
                    Button(
                        onClick = { onOpenBrowser("https://duckduckgo.com") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("open_lifetrack_browser_button")
                    ) {
                        Icon(Icons.Filled.OpenInBrowser, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Open LifeTrack Browser")
                    }
                }
            }
        }

        if (topDomains.isNotEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Most Visited Domains", style = MaterialTheme.typography.titleSmall)
                        topDomains.forEach { (domain, count) ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(domain, style = MaterialTheme.typography.bodySmall)
                                Text("$count visits", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }

        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Search website history") },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (topDomains.isNotEmpty()) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = selectedDomain == "ALL",
                            onClick = { selectedDomain = "ALL" },
                            label = { Text("All Domains") }
                        )
                    }
                    items(topDomains.map { it.key }) { domain ->
                        FilterChip(
                            selected = selectedDomain == domain,
                            onClick = { selectedDomain = domain },
                            label = { Text(domain) }
                        )
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyActivityCard(
                    icon = Icons.Filled.Language,
                    title = "No Website Visits Recorded",
                    message = "Open the integrated LifeTrack Browser to visit websites with recording turned on."
                )
            }
        } else {
            items(filtered, key = { it.id }) { visit ->
                Surface(
                    onClick = { onOpenBrowser(visit.url) },
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Language, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(visit.websiteName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(visit.domain, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                            Text(
                                "${Formatters.formatDateTime(visit.visitedAtMs)} • ${visit.url}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportsSubScreen(viewModel: LifeTrackViewModel) {
    val context = LocalContext.current
    val locations by viewModel.localLocations.collectAsStateWithLifecycle()
    val appUsage by viewModel.appUsage.collectAsStateWithLifecycle()
    val notifications by viewModel.localNotifications.collectAsStateWithLifecycle()
    val websites by viewModel.localWebsites.collectAsStateWithLifecycle()
    val activityLogs by viewModel.localActivityLogs.collectAsStateWithLifecycle()
    val membersState by viewModel.activeCircleMembers.collectAsStateWithLifecycle()

    var range by remember { mutableStateOf(DateRangeFilter.WEEK) }
    var includeLocations by remember { mutableStateOf(true) }
    var includeAppUsage by remember { mutableStateOf(true) }
    var includeNotifications by remember { mutableStateOf(true) }
    var includeWebsites by remember { mutableStateOf(true) }
    var includeCircles by remember { mutableStateOf(true) }

    val filteredLocations = remember(locations, range) {
        locations.filter { matchesDateFilter(it.recordedAtMs, range) }
    }
    val filteredNotifications = remember(notifications, range) {
        notifications.filter { matchesDateFilter(it.receivedAtMs, range) }
    }
    val filteredWebsites = remember(websites, range) {
        websites.filter { matchesDateFilter(it.visitedAtMs, range) }
    }
    val filteredLogs = remember(activityLogs, range) {
        activityLogs.filter { matchesDateFilter(it.timestampMs, range) }
    }
    val memberCount = (membersState as? UiState.Success)?.data?.size ?: 0
    val distanceMeters = remember(filteredLocations) {
        Formatters.computeTotalDistanceMeters(filteredLocations)
    }

    fun buildPayload() = ReportPayload(
        dateRangeLabel = range.label,
        includeLocations = includeLocations,
        includeAppUsage = includeAppUsage,
        includeNotifications = includeNotifications,
        includeWebsites = includeWebsites,
        includeCircles = includeCircles,
        locations = filteredLocations,
        appUsage = appUsage,
        notifications = filteredNotifications,
        websites = filteredWebsites,
        activityLogs = filteredLogs,
        circleMemberCount = memberCount,
        totalDistanceMeters = distanceMeters
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Assessment, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("Reports & Analytics Export", style = MaterialTheme.typography.titleMedium)
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(DateRangeFilter.entries) { r ->
                            FilterChip(
                                selected = range == r,
                                onClick = { range = r },
                                label = { Text(r.label) }
                            )
                        }
                    }
                    Text("Include Categories", style = MaterialTheme.typography.labelMedium)
                    CategoryCheckboxRow("GPS Locations (${filteredLocations.size})", includeLocations) { includeLocations = it }
                    CategoryCheckboxRow("App Usage (${appUsage.size})", includeAppUsage) { includeAppUsage = it }
                    CategoryCheckboxRow("Notifications (${filteredNotifications.size})", includeNotifications) { includeNotifications = it }
                    CategoryCheckboxRow("Websites (${filteredWebsites.size})", includeWebsites) { includeWebsites = it }
                    CategoryCheckboxRow("Circle Summary ($memberCount members)", includeCircles) { includeCircles = it }
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Report Summary (${range.label})", style = MaterialTheme.typography.titleSmall)
                    Text("Estimated Distance: ${Formatters.formatDistanceMeters(distanceMeters)}", style = MaterialTheme.typography.bodyMedium)
                    Text("Total Activity Records: ${filteredLogs.size}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (appUsage.isNotEmpty() && includeAppUsage) {
                        Spacer(Modifier.height(6.dp))
                        UsageBarChart(
                            items = appUsage.take(5).map { it.appName to (it.totalTimeMs / 60_000f).coerceAtLeast(1f) }
                        )
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            try {
                                ReportExporter.exportPdfAndShare(context, buildPayload())
                            } catch (e: Exception) {
                                viewModel.showMessage(e.message ?: "Failed to export PDF")
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("export_pdf_button")
                    ) {
                        Icon(Icons.Filled.PictureAsPdf, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Export PDF")
                    }
                    OutlinedButton(
                        onClick = {
                            try {
                                ReportExporter.exportCsvAndShare(context, buildPayload())
                            } catch (e: Exception) {
                                viewModel.showMessage(e.message ?: "Failed to export CSV")
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("export_csv_button")
                    ) {
                        Icon(Icons.Filled.Share, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Export CSV")
                    }
                }
                FilledTonalButton(
                    onClick = {
                        try {
                            ReportExporter.printReport(context, buildPayload())
                        } catch (e: Exception) {
                            viewModel.showMessage(e.message ?: "Print failed")
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("print_report_button")
                ) {
                    Icon(Icons.Filled.Print, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Print Report")
                }
            }
        }
    }
}

@Composable
private fun CategoryCheckboxRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun EmptyActivityCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    message: String
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
