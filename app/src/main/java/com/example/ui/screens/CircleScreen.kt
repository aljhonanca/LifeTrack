package com.example.ui.screens

import android.Manifest
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.remote.Circle
import com.example.data.remote.CircleMember
import com.example.data.remote.UiState
import com.example.ui.components.MemberAvatar
import com.example.ui.components.StatusPillBadge
import com.example.ui.viewmodel.LifeTrackViewModel
import com.example.utils.Formatters
import com.example.utils.QrCodeAnalyzer
import com.example.utils.QrCodeUtils
import java.util.concurrent.Executors

@Composable
fun CircleScreen(
    viewModel: LifeTrackViewModel,
    pendingDeepLinkCode: String?,
    onClearDeepLinkCode: () -> Unit,
    onOpenMemberHistory: (CircleMember) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    val circlesState by viewModel.circlesState.collectAsStateWithLifecycle()
    val cachedCircles by viewModel.cachedCircles.collectAsStateWithLifecycle()
    val activeCircleId by viewModel.activeCircleId.collectAsStateWithLifecycle()
    val membersState by viewModel.activeCircleMembers.collectAsStateWithLifecycle()
    val alertsState by viewModel.activeCircleAlerts.collectAsStateWithLifecycle()
    val invitePreview by viewModel.invitePreview.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()

    val circles = (circlesState as? UiState.Success)?.data.orEmpty()
    val activeCircle = circles.firstOrNull { it.id == activeCircleId }
    val members = (membersState as? UiState.Success)?.data.orEmpty()
    val alerts = (alertsState as? UiState.Success)?.data.orEmpty()
    val myMember = members.firstOrNull { it.userId == viewModel.currentUserId }

    var showCreateDialog by remember { mutableStateOf(false) }
    var showJoinDialog by remember { mutableStateOf(false) }
    var showQrShareDialog by remember { mutableStateOf(false) }
    var showQrScanner by remember { mutableStateOf(false) }
    var joinCodeInput by remember { mutableStateOf("") }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            showQrScanner = true
        } else {
            viewModel.showMessage("Camera permission is needed to scan QR invitations.")
        }
    }

    LaunchedEffect(pendingDeepLinkCode) {
        if (!pendingDeepLinkCode.isNullOrBlank()) {
            joinCodeInput = pendingDeepLinkCode
            showJoinDialog = true
            viewModel.lookupInviteCode(pendingDeepLinkCode)
            onClearDeepLinkCode()
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Banner + Quick Create/Join Row
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = MaterialTheme.shapes.large,
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Image(
                        painter = painterResource(id = R.drawable.img_circle_banner),
                        contentDescription = "LifeTrack Circle network illustration",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp)
                            .clip(RoundedCornerShape(16.dp))
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("LifeTrack Circle", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "Connect phones in private circles with explicit sharing permissions.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { showCreateDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("create_circle_button")
                        ) {
                            Icon(Icons.Filled.Add, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Create Circle")
                        }
                        OutlinedButton(
                            onClick = { showJoinDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("join_circle_button")
                        ) {
                            Icon(Icons.Filled.GroupAdd, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Join Circle")
                        }
                    }
                }
            }
        }

        // Circle Switcher
        if (circles.isNotEmpty()) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(circles, key = { it.id }) { circle ->
                        FilterChip(
                            selected = circle.id == activeCircleId,
                            onClick = { viewModel.selectCircle(circle.id) },
                            label = { Text("${circle.circleName} (${circle.memberUids.size})") }
                        )
                    }
                }
            }
        } else if (!telemetry.online && cachedCircles.isNotEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Offline Circle Cache", style = MaterialTheme.typography.titleSmall)
                        cachedCircles.forEach { c ->
                            Text("• ${c.circleName} (${c.memberCount} members) — Code: ${c.invitationCode}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }

        // Active Circle Details & Invite Card
        if (activeCircle != null) {
            item {
                val isOwner = activeCircle.ownerId == viewModel.currentUserId
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    ),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(activeCircle.circleName, style = MaterialTheme.typography.titleLarge)
                                Text(
                                    "Owner: ${activeCircle.ownerName} • ${activeCircle.memberUids.size} members",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { showQrShareDialog = true },
                                modifier = Modifier.testTag("show_circle_qr_button")
                            ) {
                                Icon(Icons.Filled.QrCode2, contentDescription = "Show QR invitation")
                            }
                        }

                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("Invite Code", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        text = activeCircle.invitationCode,
                                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Row {
                                    IconButton(onClick = {
                                        clipboard.setText(AnnotatedString(activeCircle.invitationCode))
                                        viewModel.showMessage("Copied invite code ${activeCircle.invitationCode}")
                                    }) {
                                        Icon(Icons.Filled.ContentCopy, contentDescription = "Copy invite code")
                                    }
                                    IconButton(onClick = {
                                        val shareText = "Join my LifeTrack Circle '${activeCircle.circleName}'!\nCode: ${activeCircle.invitationCode}\nLink: lifetrack://join?code=${activeCircle.invitationCode}"
                                        val send = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, shareText)
                                        }
                                        context.startActivity(Intent.createChooser(send, "Share LifeTrack Invitation"))
                                    }) {
                                        Icon(Icons.Filled.Share, contentDescription = "Share invite link")
                                    }
                                    if (isOwner) {
                                        IconButton(onClick = { viewModel.regenerateInvite(activeCircle) }) {
                                            Icon(Icons.Filled.Refresh, contentDescription = "Regenerate code")
                                        }
                                    }
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (isOwner) {
                                OutlinedButton(
                                    onClick = { viewModel.deleteCircle(activeCircle) },
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                                ) {
                                    Icon(Icons.Filled.Delete, null, Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Delete Circle")
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { viewModel.leaveCircle(activeCircle) },
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                                ) {
                                    Icon(Icons.Filled.ExitToApp, null, Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Leave Circle")
                                }
                            }
                        }
                    }
                }
            }

            // My Sharing Permissions for This Circle
            if (myMember != null) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("My Privacy in ${activeCircle.circleName}", style = MaterialTheme.typography.titleSmall)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Share Live Location", style = MaterialTheme.typography.bodyMedium)
                                Switch(
                                    checked = myMember.locationSharingEnabled,
                                    onCheckedChange = {
                                        viewModel.updateCircleSharing(
                                            activeCircle.id,
                                            it,
                                            myMember.historySharingEnabled,
                                            myMember.batterySharingEnabled
                                        )
                                    },
                                    modifier = Modifier.testTag("circle_location_sharing_switch")
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Share Location History", style = MaterialTheme.typography.bodyMedium)
                                Switch(
                                    checked = myMember.historySharingEnabled,
                                    onCheckedChange = {
                                        viewModel.updateCircleSharing(
                                            activeCircle.id,
                                            myMember.locationSharingEnabled,
                                            it,
                                            myMember.batterySharingEnabled
                                        )
                                    }
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Share Battery Level", style = MaterialTheme.typography.bodyMedium)
                                Switch(
                                    checked = myMember.batterySharingEnabled,
                                    onCheckedChange = {
                                        viewModel.updateCircleSharing(
                                            activeCircle.id,
                                            myMember.locationSharingEnabled,
                                            myMember.historySharingEnabled,
                                            it
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Circle Members List
            item {
                Text("Members (${members.size})", style = MaterialTheme.typography.titleLarge)
            }

            items(members, key = { it.userId }) { member ->
                CircleMemberCard(
                    member = member,
                    isSelf = member.userId == viewModel.currentUserId,
                    viewerIsOwner = activeCircle.ownerId == viewModel.currentUserId,
                    onViewHistory = { onOpenMemberHistory(member) },
                    onRemoveMember = { viewModel.removeMember(activeCircle, member.userId) },
                    onTransferOwnership = { viewModel.transferOwnership(activeCircle, member) }
                )
            }

            // Circle Place Alerts Feed
            item {
                Text("Recent Place Alerts", style = MaterialTheme.typography.titleLarge)
            }
            if (alerts.isEmpty()) {
                item {
                    Text(
                        "No arrival or departure alerts recorded in this circle yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(alerts.take(10), key = { it.id }) { alert ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.NotificationsActive, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "${alert.memberName} ${if (alert.alertType == "ARRIVED") "arrived at" else "left"} ${alert.placeName}",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    Formatters.formatDateTime(alert.timestampMs),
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

    // Create Circle Dialog
    if (showCreateDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("Create LifeTrack Circle") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Circle Name (e.g., Family, Friends, Work)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_circle_name_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.createCircle(name)
                        showCreateDialog = false
                    },
                    enabled = name.trim().length >= 2,
                    modifier = Modifier.testTag("confirm_create_circle_button")
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showCreateDialog = false }) { Text("Cancel") }
            }
        )
    }

    // Join Circle Dialog with Pre-Join Preview Confirmation
    if (showJoinDialog) {
        AlertDialog(
            onDismissRequest = {
                showJoinDialog = false
                viewModel.clearInvitePreview()
            },
            title = { Text("Join LifeTrack Circle") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = joinCodeInput,
                        onValueChange = { joinCodeInput = it.uppercase() },
                        label = { Text("Invitation Code or Link") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("join_circle_code_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                val code = QrCodeUtils.extractInviteCode(joinCodeInput)
                                viewModel.lookupInviteCode(code)
                            },
                            enabled = joinCodeInput.trim().length >= 4,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Preview Circle")
                        }
                        OutlinedButton(
                            onClick = {
                                if (telemetry.permissions.camera) {
                                    showQrScanner = true
                                } else {
                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.QrCodeScanner, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Scan QR")
                        }
                    }

                    if (invitePreview != null) {
                        val preview = invitePreview!!
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(preview.circleName, style = MaterialTheme.typography.titleMedium)
                                Text("Owner: ${preview.ownerName}", style = MaterialTheme.typography.bodySmall)
                                Text("Members (${preview.memberCount}): ${preview.memberPreviewNames.joinToString(", ")}", style = MaterialTheme.typography.bodySmall)
                                Text(
                                    "Confirm to join and choose what you share.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (invitePreview != null) {
                    Button(
                        onClick = {
                            viewModel.confirmJoinCircle(invitePreview!!)
                            showJoinDialog = false
                            joinCodeInput = ""
                        },
                        modifier = Modifier.testTag("confirm_join_circle_button")
                    ) {
                        Text("Confirm & Join")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showJoinDialog = false
                    viewModel.clearInvitePreview()
                }) { Text("Close") }
            }
        )
    }

    // QR Code Share Dialog
    if (showQrShareDialog && activeCircle != null) {
        val qrContent = "lifetrack://join?code=${activeCircle.invitationCode}"
        val bitmap = remember(qrContent) { QrCodeUtils.generateQrBitmap(qrContent, 512) }
        AlertDialog(
            onDismissRequest = { showQrShareDialog = false },
            title = { Text("Invite to ${activeCircle.circleName}") },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = "Circle QR Code",
                            modifier = Modifier
                                .size(220.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.White)
                                .padding(8.dp)
                        )
                    }
                    Text(
                        "Code: ${activeCircle.invitationCode}",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        "Ask another phone running LifeTrack to scan this QR code or enter the code.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(onClick = { showQrShareDialog = false }) { Text("Done") }
            }
        )
    }

    // CameraX QR Code Scanner Dialog
    if (showQrScanner) {
        QrScannerDialog(
            onQrScanned = { raw ->
                val code = QrCodeUtils.extractInviteCode(raw)
                joinCodeInput = code
                showQrScanner = false
                viewModel.lookupInviteCode(code)
            },
            onDismiss = { showQrScanner = false }
        )
    }
}

@Composable
private fun CircleMemberCard(
    member: CircleMember,
    isSelf: Boolean,
    viewerIsOwner: Boolean,
    onViewHistory: () -> Unit,
    onRemoveMember: () -> Unit,
    onTransferOwnership: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Card(
        onClick = onViewHistory,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MemberAvatar(
                displayName = member.displayName,
                photoUri = member.photoUri,
                size = 48.dp,
                online = member.online
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (isSelf) "${member.displayName} (You)" else member.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (member.role == "OWNER") {
                        StatusPillBadge(
                            text = "Owner",
                            dotColor = MaterialTheme.colorScheme.primary,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
                Text(
                    text = if (member.locationSharingEnabled) member.address.ifBlank { "Location shared" } else "Location sharing paused",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (member.online) "Online • ${Formatters.formatTime(member.lastLocationAtMs)}" else "Offline • Last: ${Formatters.formatDateTime(member.lastLocationAtMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (member.batterySharingEnabled) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.BatteryStd, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                            Text("${member.batteryLevel}%", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            IconButton(onClick = onViewHistory) {
                Icon(Icons.Filled.History, contentDescription = "View location history")
            }

            if (viewerIsOwner && !isSelf) {
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "Member actions")
                    }
                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                        DropdownMenuItem(
                            text = { Text("Transfer Ownership") },
                            leadingIcon = { Icon(Icons.Filled.SwapHoriz, null) },
                            onClick = {
                                menuExpanded = false
                                onTransferOwnership()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Remove Member") },
                            leadingIcon = { Icon(Icons.Filled.Delete, null) },
                            onClick = {
                                menuExpanded = false
                                onRemoveMember()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QrScannerDialog(
    onQrScanned: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val executor = remember { Executors.newSingleThreadExecutor() }

    DisposableEffect(Unit) {
        onDispose { executor.shutdown() }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Scan Circle QR Code") },
        text = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(280.dp)
                    .clip(RoundedCornerShape(16.dp))
            ) {
                AndroidView(
                    factory = { ctx ->
                        val previewView = PreviewView(ctx)
                        val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                        cameraProviderFuture.addListener({
                            try {
                                val provider = cameraProviderFuture.get()
                                val preview = Preview.Builder().build().also {
                                    it.surfaceProvider = previewView.surfaceProvider
                                }
                                val analysis = ImageAnalysis.Builder()
                                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                    .build()
                                    .also {
                                        it.setAnalyzer(executor, QrCodeAnalyzer(onQrScanned))
                                    }
                                provider.unbindAll()
                                provider.bindToLifecycle(
                                    lifecycleOwner,
                                    CameraSelector.DEFAULT_BACK_CAMERA,
                                    preview,
                                    analysis
                                )
                            } catch (_: Exception) {
                            }
                        }, ContextCompat.getMainExecutor(ctx))
                        previewView
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        },
        confirmButton = {
            OutlinedButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
