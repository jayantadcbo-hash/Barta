package com.example.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.Chat
import com.example.data.Contact
import com.example.data.DirectoryEntry
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.ui.components.BartaAvatar
import com.example.ui.components.EncryptionBannerPill
import com.example.ui.components.formatRelativeTime
import com.example.ui.theme.LocalBartaColors

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ChatsTabScreen(
    currentUserId: String,
    profile: UserProfile?,
    chatsState: UiState<List<Chat>>,
    contactsState: UiState<List<Contact>>,
    searchQuery: String,
    lookupResult: UiState<DirectoryEntry?>,
    onSearchChange: (String) -> Unit,
    onOpenChat: (Chat) -> Unit,
    onOpenNoteToSelf: () -> Unit,
    onLookupContact: (String) -> Unit,
    onClearLookup: () -> Unit,
    onAddContactAndChat: (DirectoryEntry) -> Unit,
    onCreateGroup: (String, List<Contact>) -> Unit,
    onTogglePin: (Chat) -> Unit,
    onToggleMute: (Chat) -> Unit,
    onOpenLinkedDevices: () -> Unit,
    onOpenProfileSetup: () -> Unit,
) {
    var activeFilter by remember { mutableStateOf("All") }
    var showNewChatSheet by remember { mutableStateOf(false) }
    var showGroupDialog by remember { mutableStateOf(false) }
    var searchExpanded by remember { mutableStateOf(false) }

    val contacts = (contactsState as? UiState.Success)?.data.orEmpty()

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Barta",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { searchExpanded = !searchExpanded },
                        modifier = Modifier.testTag("search_toggle_button")
                    ) {
                        Icon(
                            imageVector = if (searchExpanded) Icons.Filled.Close else Icons.Filled.Search,
                            contentDescription = "Search chats"
                        )
                    }
                    IconButton(
                        onClick = onOpenLinkedDevices,
                        modifier = Modifier.testTag("linked_devices_header_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Devices,
                            contentDescription = "Linked devices"
                        )
                    }
                }
            }

            if (searchExpanded) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    placeholder = { Text("Search chats…") },
                    singleLine = true,
                    shape = RoundedCornerShape(28.dp),
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchChange("") }) {
                                Icon(Icons.Filled.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .testTag("chat_search_input")
                )
            }

            // Filter chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("All", "Unread", "Groups").forEach { filter ->
                    FilterChip(
                        selected = activeFilter == filter,
                        onClick = { activeFilter = filter },
                        label = { Text(filter) },
                        modifier = Modifier.testTag("filter_chip_${filter.lowercase()}")
                    )
                }
            }

            // Phone link nudge banner if phone number not linked yet
            if (profile != null && profile.phoneNumber.isBlank()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .clickable { onOpenProfileSetup() }
                        .testTag("link_phone_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.Phone, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Link your phone number",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "Let friends find you securely via SHA-256 phone lookup",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                        }
                    }
                }
            }

            when (chatsState) {
                is UiState.Loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                is UiState.Error -> {
                    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(chatsState.message, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
                    }
                }
                is UiState.Success -> {
                    val filtered = chatsState.data.filter { chat ->
                        val matchesQuery = searchQuery.isBlank() ||
                            chat.title.contains(searchQuery, ignoreCase = true) ||
                            chat.peerName.contains(searchQuery, ignoreCase = true)
                        val matchesFilter = when (activeFilter) {
                            "Unread" -> chat.unreadCount > 0L && chat.lastSenderId != currentUserId
                            "Groups" -> chat.groupChat
                            else -> true
                        }
                        matchesQuery && matchesFilter
                    }

                    if (filtered.isEmpty()) {
                        EmptyChatsState(
                            onNoteToSelf = onOpenNoteToSelf,
                            onAddContact = { showNewChatSheet = true }
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 96.dp)
                        ) {
                            items(filtered, key = { it.id }) { chat ->
                                var menuOpen by remember { mutableStateOf(false) }
                                Box {
                                    ChatRowItem(
                                        chat = chat,
                                        currentUserId = currentUserId,
                                        onClick = { onOpenChat(chat) },
                                        onLongClick = { menuOpen = true }
                                    )
                                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                        DropdownMenuItem(
                                            text = { Text(if (chat.pinnedByUids.contains(currentUserId)) "Unpin chat" else "Pin chat") },
                                            onClick = { menuOpen = false; onTogglePin(chat) }
                                        )
                                        DropdownMenuItem(
                                            text = { Text(if (chat.mutedByUids.contains(currentUserId)) "Unmute notifications" else "Mute notifications") },
                                            onClick = { menuOpen = false; onToggleMute(chat) }
                                        )
                                    }
                                }
                                HorizontalDivider(
                                    modifier = Modifier.padding(start = 82.dp, end = 16.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                )
                            }

                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 22.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    EncryptionBannerPill("Your personal messages are end-to-end encrypted")
                                }
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = {
                onClearLookup()
                showNewChatSheet = true
            },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .testTag("new_chat_fab")
        ) {
            Icon(Icons.Filled.AddComment, contentDescription = "Start new chat")
        }
    }

    if (showNewChatSheet) {
        NewChatBottomSheet(
            lookupResult = lookupResult,
            contacts = contacts,
            onDismiss = {
                showNewChatSheet = false
                onClearLookup()
            },
            onLookup = onLookupContact,
            onSelectEntry = { entry ->
                showNewChatSheet = false
                onAddContactAndChat(entry)
            },
            onNoteToSelf = {
                showNewChatSheet = false
                onOpenNoteToSelf()
            },
            onOpenNewGroup = {
                showNewChatSheet = false
                showGroupDialog = true
            }
        )
    }

    if (showGroupDialog) {
        CreateGroupDialog(
            contacts = contacts,
            onDismiss = { showGroupDialog = false },
            onCreate = { title, selected ->
                showGroupDialog = false
                onCreateGroup(title, selected)
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatRowItem(
    chat: Chat,
    currentUserId: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val isPinned = chat.pinnedByUids.contains(currentUserId)
    val isMuted = chat.mutedByUids.contains(currentUserId)
    val hasUnread = chat.unreadCount > 0L && chat.lastSenderId != currentUserId
    val displayTitle = when {
        chat.selfChat -> "Note to Self (You)"
        else -> chat.title.ifBlank { chat.peerName.ifBlank { "Chat" } }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("chat_item_${chat.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BartaAvatar(
            name = displayTitle,
            colorHex = chat.avatarColorHex,
            size = 52.dp,
            isGroup = chat.groupChat,
            isSelf = chat.selfChat,
            showOnlineDot = !chat.groupChat && !chat.selfChat
        )
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = displayTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = formatRelativeTime(chat.updatedAt ?: chat.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (hasUnread) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (chat.lastSenderId == currentUserId && chat.lastMessageType != "SYSTEM") {
                    Icon(
                        imageVector = Icons.Filled.DoneAll,
                        contentDescription = null,
                        tint = LocalBartaColors.current.readReceipt,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                } else if (chat.encryptionEnabled && chat.lastMessageType == "TEXT") {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    text = chat.lastMessagePreview.ifBlank { "Tap to chat" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (isMuted) {
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Filled.VolumeOff,
                        contentDescription = "Muted",
                        tint = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.size(16.dp)
                    )
                }
                if (isPinned) {
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Filled.PushPin,
                        contentDescription = "Pinned",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(15.dp)
                    )
                }
                if (hasUnread) {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.secondary),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = chat.unreadCount.coerceAtMost(99L).toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyChatsState(
    onNoteToSelf: () -> Unit,
    onAddContact: () -> Unit,
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_empty_chats_1798348352840)
    } else null

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AsyncImage(
            model = R.drawable.img_empty_chats_1798348352840,
            contentDescription = "No chats yet",
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(170.dp)
                .clip(RoundedCornerShape(32.dp))
        )
        Spacer(Modifier.height(20.dp))
        Text(
            text = "Start a private conversation",
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Find a friend by their phone number or Barta ID, or open your encrypted Note to Self right away.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = onAddContact,
            shape = RoundedCornerShape(50),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("empty_find_contact_button")
        ) {
            Icon(Icons.Filled.PersonSearch, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Find by phone or ID")
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = onNoteToSelf,
            shape = RoundedCornerShape(50),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("empty_note_to_self_button")
        ) {
            Icon(Icons.Filled.Bookmark, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Open Note to Self")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewChatBottomSheet(
    lookupResult: UiState<DirectoryEntry?>,
    contacts: List<Contact>,
    onDismiss: () -> Unit,
    onLookup: (String) -> Unit,
    onSelectEntry: (DirectoryEntry) -> Unit,
    onNoteToSelf: () -> Unit,
    onOpenNewGroup: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Text("New Chat", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Phone (+880…) or Barta ID") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("lookup_phone_input")
                )
                Button(
                    onClick = { onLookup(query) },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .height(56.dp)
                        .testTag("lookup_search_button")
                ) {
                    Icon(Icons.Filled.Search, contentDescription = "Search")
                }
            }

            Spacer(Modifier.height(12.dp))

            when (lookupResult) {
                is UiState.Loading -> {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("Searching private directory…", style = MaterialTheme.typography.bodySmall)
                    }
                }
                is UiState.Error -> {
                    Text(
                        text = lookupResult.message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(vertical = 6.dp)
                    )
                }
                is UiState.Success -> {
                    val found = lookupResult.data
                    if (found != null) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectEntry(found) }
                                .padding(vertical = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                BartaAvatar(found.displayName, found.avatarColorHex, size = 44.dp)
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(found.displayName, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        found.maskedPhone.ifBlank { found.about.ifBlank { "Verified Barta user" } },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text("Chat", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    } else if (query.isNotBlank()) {
                        Text(
                            "No user matched yet. Ensure they linked their phone number in Barta Settings.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            HorizontalDivider()
            Spacer(Modifier.height(6.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onNoteToSelf() }
                    .padding(vertical = 12.dp, horizontal = 4.dp)
                    .testTag("sheet_note_to_self"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.size(42.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Bookmark, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text("Note to Self", style = MaterialTheme.typography.titleSmall)
                    Text("Encrypted personal notes & voice memos", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onOpenNewGroup() }
                    .padding(vertical = 12.dp, horizontal = 4.dp)
                    .testTag("sheet_new_group"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.size(42.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.GroupAdd, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text("New Group", style = MaterialTheme.typography.titleSmall)
                    Text("Up to 10 encrypted group members", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            if (contacts.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Text("Saved Contacts", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                contacts.take(5).forEach { contact ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                onSelectEntry(
                                    DirectoryEntry(
                                        id = contact.contactUid,
                                        userId = contact.contactUid,
                                        displayName = contact.displayName,
                                        maskedPhone = contact.maskedPhone,
                                        about = contact.about,
                                        avatarColorHex = contact.avatarColorHex,
                                        publicKeyBase64 = contact.publicKeyBase64,
                                        safetyFingerprint = contact.safetyFingerprint,
                                    )
                                )
                            }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BartaAvatar(contact.displayName, contact.avatarColorHex, size = 40.dp)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(contact.displayName, style = MaterialTheme.typography.titleSmall)
                            Text(contact.maskedPhone.ifBlank { contact.about }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CreateGroupDialog(
    contacts: List<Contact>,
    onDismiss: () -> Unit,
    onCreate: (String, List<Contact>) -> Unit,
) {
    var title by remember { mutableStateOf("") }
    val selectedIds = remember { mutableStateListOf<String>() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Encrypted Group") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Group name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (contacts.isEmpty()) {
                    Text(
                        "You can create the group now or add friends first via phone number lookup.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    contacts.forEach { contact ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (selectedIds.contains(contact.contactUid)) selectedIds.remove(contact.contactUid)
                                    else selectedIds.add(contact.contactUid)
                                }
                                .padding(vertical = 4.dp)
                        ) {
                            Checkbox(
                                checked = selectedIds.contains(contact.contactUid),
                                onCheckedChange = { checked ->
                                    if (checked) selectedIds.add(contact.contactUid) else selectedIds.remove(contact.contactUid)
                                }
                            )
                            Text(contact.displayName, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(title, contacts.filter { selectedIds.contains(it.contactUid) }) },
                enabled = title.isNotBlank()
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
