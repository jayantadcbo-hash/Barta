package com.example.ui.screens

import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.StatusUpdate
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.ui.components.BartaAvatar
import com.example.ui.components.EncryptionBannerPill
import com.example.ui.components.formatRelativeTime
import com.example.ui.components.parseHexColor

private val STATUS_COLORS = listOf("#0B6E4F", "#0E7490", "#4338CA", "#9D174D", "#B45309", "#1E293B")

@Composable
fun StatusTabScreen(
    currentUserId: String,
    profile: UserProfile?,
    statusesState: UiState<List<StatusUpdate>>,
    onPostStatus: (caption: String, bgColorHex: String, mediaLabel: String, imageUri: Uri?) -> Unit,
    onMarkSeen: (StatusUpdate) -> Unit,
    onDeleteStatus: (String) -> Unit,
) {
    var showCreateSheet by remember { mutableStateOf(false) }
    var viewingStatus by remember { mutableStateOf<StatusUpdate?>(null) }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Status",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                EncryptionBannerPill("24h private updates")
            }

            when (statusesState) {
                is UiState.Loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                is UiState.Error -> {
                    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(statusesState.message, color = MaterialTheme.colorScheme.error)
                    }
                }
                is UiState.Success -> {
                    val myStatuses = statusesState.data.filter { it.userId == currentUserId }
                    val others = statusesState.data.filter { it.userId != currentUserId }
                    val unseen = others.filter { !it.seenByUids.contains(currentUserId) }
                    val viewed = others.filter { it.seenByUids.contains(currentUserId) }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        // My Status Row
                        item {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                tonalElevation = 1.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (myStatuses.isNotEmpty()) viewingStatus = myStatuses.first()
                                        else showCreateSheet = true
                                    }
                                    .testTag("my_status_card")
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box {
                                        BartaAvatar(
                                            name = profile?.displayName ?: "You",
                                            colorHex = profile?.avatarColorHex ?: "#0B6E4F",
                                            size = 54.dp,
                                            hasUnseenStatus = myStatuses.isNotEmpty()
                                        )
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .size(22.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.primary)
                                                .border(2.dp, MaterialTheme.colorScheme.surfaceContainerLowest, CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Filled.Add, contentDescription = "Add status", tint = Color.White, modifier = Modifier.size(14.dp))
                                        }
                                    }
                                    Spacer(Modifier.width(14.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("My Status", style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = if (myStatuses.isEmpty()) "Tap to share a 24-hour update"
                                            else "${myStatuses.size} active • ${formatRelativeTime(myStatuses.first().createdAt)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(14.dp))
                        }

                        if (myStatuses.isNotEmpty()) {
                            item {
                                Text(
                                    "Your Active Updates",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(vertical = 6.dp)
                                )
                            }
                            items(myStatuses, key = { it.id }) { status ->
                                StatusRowItem(
                                    status = status,
                                    isUnseen = false,
                                    isMine = true,
                                    onClick = { viewingStatus = status }
                                )
                            }
                        }

                        if (unseen.isNotEmpty()) {
                            item {
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    "Recent Updates",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 6.dp)
                                )
                            }
                            items(unseen, key = { it.id }) { status ->
                                StatusRowItem(
                                    status = status,
                                    isUnseen = true,
                                    isMine = false,
                                    onClick = {
                                        onMarkSeen(status)
                                        viewingStatus = status
                                    }
                                )
                            }
                        }

                        if (viewed.isNotEmpty()) {
                            item {
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    "Viewed Updates",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 6.dp)
                                )
                            }
                            items(viewed, key = { it.id }) { status ->
                                StatusRowItem(
                                    status = status,
                                    isUnseen = false,
                                    isMine = false,
                                    onClick = { viewingStatus = status }
                                )
                            }
                        }

                        if (others.isEmpty() && myStatuses.isEmpty()) {
                            item {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp, horizontal = 24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        "No status updates yet",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        "Status updates disappear automatically after 24 hours and are only visible to your saved contacts.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }

                        item { Spacer(Modifier.height(92.dp)) }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showCreateSheet = true },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .testTag("create_status_fab")
        ) {
            Icon(Icons.Filled.Edit, contentDescription = "Create status update")
        }
    }

    if (showCreateSheet) {
        CreateStatusBottomSheet(
            onDismiss = { showCreateSheet = false },
            onPost = { caption, bgHex, mediaLabel, imageUri ->
                showCreateSheet = false
                onPostStatus(caption, bgHex, mediaLabel, imageUri)
            }
        )
    }

    viewingStatus?.let { status ->
        StatusViewerDialog(
            status = status,
            isMine = status.userId == currentUserId,
            onDismiss = { viewingStatus = null },
            onDelete = {
                viewingStatus = null
                onDeleteStatus(status.id)
            }
        )
    }
}

@Composable
private fun StatusRowItem(
    status: StatusUpdate,
    isUnseen: Boolean,
    isMine: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BartaAvatar(
            name = status.authorName,
            colorHex = status.bgColorHex,
            size = 48.dp,
            hasUnseenStatus = isUnseen,
            hasSeenStatus = !isUnseen
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (isMine) status.caption.ifBlank { "Photo status" } else status.authorName,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1
            )
            Text(
                text = buildString {
                    append(formatRelativeTime(status.createdAt))
                    if (isMine) append(" • ${(status.seenByUids.size - 1).coerceAtLeast(0)} views")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreateStatusBottomSheet(
    onDismiss: () -> Unit,
    onPost: (String, String, String, Uri?) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var caption by remember { mutableStateOf("") }
    var selectedHex by remember { mutableStateOf(STATUS_COLORS.first()) }
    var mediaLabel by remember { mutableStateOf("") }
    var pickedUri by remember { mutableStateOf<Uri?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            pickedUri = uri
            mediaLabel = "Photo selected"
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Share 24h Status", style = MaterialTheme.typography.titleLarge)

            Surface(
                shape = RoundedCornerShape(22.dp),
                color = parseHexColor(selectedHex),
                modifier = Modifier.fillMaxWidth().height(160.dp)
            ) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    if (pickedUri != null) {
                        AsyncImage(
                            model = pickedUri,
                            contentDescription = "Selected status photo preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        if (caption.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.35f))
                                    .padding(16.dp),
                                contentAlignment = Alignment.BottomCenter
                            ) {
                                Text(
                                    text = caption,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    } else {
                        Text(
                            text = caption.ifBlank { "What's on your mind?" },
                            style = MaterialTheme.typography.headlineSmall,
                            color = Color.White,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(18.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                STATUS_COLORS.forEach { hex ->
                    val selected = hex == selectedHex
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(parseHexColor(hex))
                            .border(
                                width = if (selected) 3.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.onSurface else Color.White.copy(alpha = 0.5f),
                                shape = CircleShape
                            )
                            .clickable { selectedHex = hex }
                    )
                }
            }

            OutlinedTextField(
                value = caption,
                onValueChange = { if (it.length <= 280) caption = it },
                placeholder = { Text("Type a status caption…") },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().testTag("status_caption_input")
            )

            OutlinedButton(
                onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                shape = RoundedCornerShape(50),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (pickedUri == null) "Pick a photo" else "Change selected photo")
            }

            Button(
                onClick = { onPost(caption, selectedHex, mediaLabel, pickedUri) },
                enabled = caption.isNotBlank() || pickedUri != null,
                shape = RoundedCornerShape(50),
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("post_status_button")
            ) {
                Text("Post Status")
            }
        }
    }
}

@Composable
private fun StatusViewerDialog(
    status: StatusUpdate,
    isMine: Boolean,
    onDismiss: () -> Unit,
    onDelete: () -> Unit,
) {
    BackHandler { onDismiss() }
    val progress = remember { Animatable(0f) }

    LaunchedEffect(status.id) {
        progress.animateTo(1f, animationSpec = tween(durationMillis = 6000, easing = LinearEasing))
        onDismiss()
    }

    val baseColor = parseHexColor(status.bgColorHex)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(baseColor.copy(alpha = 0.9f), baseColor, Color.Black.copy(alpha = 0.85f))))
                .statusBarsPadding()
                .padding(16.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                LinearProgressIndicator(
                    progress = { progress.value },
                    color = Color.White,
                    trackColor = Color.White.copy(alpha = 0.3f),
                    modifier = Modifier.fillMaxWidth().height(3.dp).clip(CircleShape)
                )
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BartaAvatar(status.authorName, status.avatarColorHex, size = 40.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(status.authorName, color = Color.White, style = MaterialTheme.typography.titleSmall)
                        Text(formatRelativeTime(status.createdAt), color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.labelSmall)
                    }
                    if (isMine) {
                        IconButton(onClick = onDelete) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete status", tint = Color.White)
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Close status", tint = Color.White)
                    }
                }
            }

            val statusBitmap = remember(status.id, status.imageDataBase64) {
                if (status.imageDataBase64.isNotBlank()) {
                    runCatching {
                        val bytes = Base64.decode(status.imageDataBase64, Base64.NO_WRAP)
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                    }.getOrNull()
                } else null
            }

            Column(
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (statusBitmap != null) {
                    Image(
                        bitmap = statusBitmap,
                        contentDescription = "Status photo",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(340.dp)
                            .clip(RoundedCornerShape(20.dp))
                    )
                    Spacer(Modifier.height(16.dp))
                } else if (status.mediaLabel.isNotBlank()) {
                    Surface(
                        color = Color.White.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.padding(bottom = 14.dp)
                    ) {
                        Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Image, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(status.mediaLabel, color = Color.White, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
                if (status.caption.isNotBlank()) {
                    Text(
                        text = status.caption,
                        style = if (statusBitmap != null) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (isMine) {
                Row(
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 28.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Visibility, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "${(status.seenByUids.size - 1).coerceAtLeast(0)} views",
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}
