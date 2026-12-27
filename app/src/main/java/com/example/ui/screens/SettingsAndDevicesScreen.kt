package com.example.ui.screens

import android.Manifest
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.TabletMac
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Web
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.BartaNotificationHelper
import com.example.data.DevicePlatform
import com.example.data.LinkedDevice
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.ui.components.BartaAvatar
import com.example.ui.components.PairingQrCanvas
import com.example.ui.theme.JetBrainsMono
import java.util.UUID

@Composable
fun SettingsTabScreen(
    currentUserId: String,
    profile: UserProfile?,
    safetyFingerprint: String,
    linkedDevicesCount: Int,
    onSaveProfile: (name: String, about: String, phone: String, notifications: Boolean) -> Unit,
    onOpenLinkedDevices: () -> Unit,
    onSignOut: () -> Unit,
    openEditInitially: Boolean = false,
    onConsumedInitialEdit: () -> Unit = {},
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var showEditDialog by remember { mutableStateOf(false) }

    androidx.compose.runtime.LaunchedEffect(openEditInitially) {
        if (openEditInitially) {
            showEditDialog = true
            onConsumedInitialEdit()
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onSaveProfile(
                profile?.displayName ?: "Barta User",
                profile?.about.orEmpty(),
                profile?.phoneNumber.orEmpty(),
                true
            )
            Toast.makeText(context, "Message notifications enabled", Toast.LENGTH_SHORT).show()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 32.dp)
    ) {
        Text(
            text = "Settings",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)
        )

        // Profile Card
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            tonalElevation = 1.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clickable { showEditDialog = true }
                .testTag("profile_card")
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BartaAvatar(
                    name = profile?.displayName ?: "You",
                    colorHex = profile?.avatarColorHex ?: "#0B6E4F",
                    size = 62.dp,
                    showOnlineDot = true
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = profile?.displayName?.ifBlank { "Barta User" } ?: "Barta User",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = profile?.about.orEmpty().ifBlank { "Hey there! I am using Barta." },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!profile?.phoneNumber.isNullOrBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = profile?.phoneNumber.orEmpty(),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                TextButton(onClick = { showEditDialog = true }) { Text("Edit") }
            }
        }

        Spacer(Modifier.height(16.dp))

        // Shareable Barta ID & Safety Fingerprint
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Your Barta ID", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = currentUserId,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = JetBrainsMono,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(currentUserId))
                            Toast.makeText(context, "Barta ID copied", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.testTag("copy_barta_id_button")
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = "Copy Barta ID")
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("E2EE Safety Fingerprint", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = safetyFingerprint,
                            style = MaterialTheme.typography.bodyMedium,
                            fontFamily = JetBrainsMono,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        // Settings Menu Card
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenLinkedDevices() }
                        .padding(16.dp)
                        .testTag("open_linked_devices_row"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Devices, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Linked Devices", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "$linkedDevicesCount active session${if (linkedDevicesCount == 1) "" else "s"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(Icons.Filled.QrCode2, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showEditDialog = true }
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Phone, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Phone Number Discovery", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = if (profile?.phoneNumber.isNullOrBlank()) "Not linked yet • Tap to add"
                            else "Indexed privately with SHA-256 hash",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Notifications, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Message Notifications", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Live alerts for incoming encrypted chats",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = profile?.notificationsEnabled ?: true,
                        onCheckedChange = { enabled ->
                            if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                !BartaNotificationHelper.hasNotificationPermission(context)
                            ) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                onSaveProfile(
                                    profile?.displayName ?: "Barta User",
                                    profile?.about.orEmpty(),
                                    profile?.phoneNumber.orEmpty(),
                                    enabled
                                )
                            }
                        },
                        modifier = Modifier.testTag("notifications_switch")
                    )
                }
            }
        }

        Spacer(Modifier.height(20.dp))

        OutlinedButton(
            onClick = onSignOut,
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .height(50.dp)
                .testTag("sign_out_button")
        ) {
            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Sign Out")
        }
    }

    if (showEditDialog) {
        var name by remember { mutableStateOf(profile?.displayName.orEmpty()) }
        var about by remember { mutableStateOf(profile?.about.orEmpty()) }
        var phone by remember { mutableStateOf(profile?.phoneNumber.orEmpty()) }

        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            icon = { Icon(Icons.Filled.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text("Edit Profile & Phone") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { if (it.length <= 60) name = it },
                        label = { Text("Display name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("edit_name_input")
                    )
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { if (it.length <= 20) phone = it },
                        label = { Text("Phone number (+88017…)") },
                        supportingText = { Text("Stored privately; indexed by SHA-256 hash so contacts can find you.") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("edit_phone_input")
                    )
                    OutlinedTextField(
                        value = about,
                        onValueChange = { if (it.length <= 140) about = it },
                        label = { Text("About") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth().testTag("edit_about_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showEditDialog = false
                        onSaveProfile(name, about, phone, profile?.notificationsEnabled ?: true)
                    },
                    enabled = name.isNotBlank(),
                    modifier = Modifier.testTag("save_profile_button")
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun LinkedDevicesScreen(
    devicesState: UiState<List<LinkedDevice>>,
    onBack: () -> Unit,
    onLinkDevice: (name: String, platform: DevicePlatform, code: String) -> Unit,
    onRevokeDevice: (String) -> Unit,
    onDeleteDevice: (String) -> Unit,
) {
    BackHandler { onBack() }

    var showLinkDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            tonalElevation = 2.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 4.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("linked_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Text("Linked Devices", style = MaterialTheme.typography.titleLarge)
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        PairingQrCanvas(
                            code = "BARTA-LINK-ACTIVE",
                            modifier = Modifier.size(164.dp)
                        )
                        Spacer(Modifier.height(16.dp))
                        Text(
                            "Use Barta on Web, Desktop & Tablet",
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Your personal messages remain end-to-end encrypted across every linked device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(14.dp))
                        Button(
                            onClick = { showLinkDialog = true },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("link_new_device_button")
                        ) {
                            Icon(Icons.Filled.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Link a Device")
                        }
                    }
                }
            }

            item {
                Text(
                    "Device Status",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }

            when (devicesState) {
                is UiState.Loading -> item { Text("Loading devices…", style = MaterialTheme.typography.bodySmall) }
                is UiState.Error -> item { Text(devicesState.message, color = MaterialTheme.colorScheme.error) }
                is UiState.Success -> {
                    items(devicesState.data, key = { it.id }) { device ->
                        val active = device.deviceStatus == "ACTIVE"
                        val icon = when (DevicePlatform.fromRaw(device.platform)) {
                            DevicePlatform.ANDROID -> Icons.Filled.PhoneAndroid
                            DevicePlatform.WEB -> Icons.Filled.Web
                            DevicePlatform.DESKTOP -> Icons.Filled.Computer
                            DevicePlatform.TABLET -> Icons.Filled.TabletMac
                        }
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            tonalElevation = 1.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (active) MaterialTheme.colorScheme.primaryContainer
                                            else MaterialTheme.colorScheme.surfaceVariant
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        device.deviceName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        device.lastActiveLabel,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (!device.primaryDevice && device.pairingCode.isNotBlank()) {
                                        Text(
                                            "Code: ${device.pairingCode}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = JetBrainsMono,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                if (!device.primaryDevice) {
                                    if (active) {
                                        TextButton(
                                            onClick = { onRevokeDevice(device.id) },
                                            modifier = Modifier.testTag("revoke_device_${device.id}")
                                        ) {
                                            Text("Log out", color = MaterialTheme.colorScheme.error)
                                        }
                                    } else {
                                        IconButton(onClick = { onDeleteDevice(device.id) }) {
                                            Icon(Icons.Filled.Delete, contentDescription = "Remove device", tint = MaterialTheme.colorScheme.outline)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showLinkDialog) {
        val freshCode = remember {
            UUID.randomUUID().toString().replace("-", "").uppercase().take(8)
                .let { "${it.take(4)}-${it.takeLast(4)}" }
        }
        var deviceName by remember { mutableStateOf("Barta Web — Chrome") }
        var platform by remember { mutableStateOf(DevicePlatform.WEB) }

        AlertDialog(
            onDismissRequest = { showLinkDialog = false },
            title = { Text("Pair New Device") },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PairingQrCanvas(code = freshCode, modifier = Modifier.size(132.dp))
                    Text(
                        text = freshCode,
                        fontFamily = JetBrainsMono,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    OutlinedTextField(
                        value = deviceName,
                        onValueChange = { if (it.length <= 60) deviceName = it },
                        label = { Text("Device label") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("pair_device_name_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(DevicePlatform.WEB, DevicePlatform.DESKTOP, DevicePlatform.TABLET).forEach { p ->
                            FilterChip(
                                selected = platform == p,
                                onClick = { platform = p },
                                label = { Text(p.name.lowercase().replaceFirstChar { it.uppercase() }) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLinkDialog = false
                        onLinkDevice(deviceName, platform, freshCode)
                    },
                    enabled = deviceName.isNotBlank(),
                    modifier = Modifier.testTag("confirm_link_device_button")
                ) {
                    Text("Authorize")
                }
            },
            dismissButton = {
                TextButton(onClick = { showLinkDialog = false }) { Text("Cancel") }
            }
        )
    }
}
