package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.DonutLarge
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.DonutLarge
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.signOutUser
import com.example.data.BartaNotificationHelper
import com.example.data.BartaRepository
import com.example.data.E2eeCryptoManager
import com.example.data.UiState
import com.example.ui.BartaViewModel
import com.example.ui.screens.ActiveVoiceCallOverlay
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CallsTabScreen
import com.example.ui.screens.ChatDetailScreen
import com.example.ui.screens.ChatsTabScreen
import com.example.ui.screens.LinkedDevicesScreen
import com.example.ui.screens.SettingsTabScreen
import com.example.ui.screens.StatusTabScreen
import com.example.ui.theme.BartaTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        BartaNotificationHelper.ensureChannels(this)
        setContent {
            BartaTheme {
                BartaAppRoot()
            }
        }
    }
}

private enum class BartaTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    CHATS("Chats", Icons.Filled.ChatBubble, Icons.Outlined.ChatBubbleOutline),
    STATUS("Status", Icons.Filled.DonutLarge, Icons.Outlined.DonutLarge),
    CALLS("Calls", Icons.Filled.Call, Icons.Outlined.Call),
    SETTINGS("Settings", Icons.Filled.Settings, Icons.Outlined.Settings),
}

@Composable
private fun BartaAppRoot() {
    var currentUser by remember { mutableStateOf<FirebaseUser?>(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose {
            Firebase.auth.removeAuthStateListener(listener)
        }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            BartaAuthenticatedShell(
                currentUserId = user.uid,
                displayName = user.displayName.orEmpty(),
                email = user.email.orEmpty()
            )
        }
    }
}

@Composable
private fun BartaAuthenticatedShell(
    currentUserId: String,
    displayName: String,
    email: String,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: BartaViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                val crypto = E2eeCryptoManager(app, currentUserId)
                val repo = BartaRepository(db = db, crypto = crypto)
                BartaViewModel(
                    repository = repo,
                    currentUserId = currentUserId,
                    initialDisplayName = displayName,
                    initialEmail = email,
                    appContext = app.applicationContext
                )
            }
        }
    )

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val contactsState by viewModel.contactsState.collectAsStateWithLifecycle()
    val chatsState by viewModel.chatsState.collectAsStateWithLifecycle()
    val statusesState by viewModel.statusesState.collectAsStateWithLifecycle()
    val callsState by viewModel.callsState.collectAsStateWithLifecycle()
    val linkedDevicesState by viewModel.linkedDevicesState.collectAsStateWithLifecycle()
    val activeChat by viewModel.activeChat.collectAsStateWithLifecycle()
    val messagesState by viewModel.messagesState.collectAsStateWithLifecycle()
    val activeCall by viewModel.activeCall.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val lookupResult by viewModel.lookupResult.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        viewModel.toastMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    var currentTab by remember { mutableStateOf(BartaTab.CHATS) }
    var showingLinkedDevices by remember { mutableStateOf(false) }
    var openProfileEdit by remember { mutableStateOf(false) }

    val profile = (profileState as? UiState.Success)?.data
    val activeDeviceCount = ((linkedDevicesState as? UiState.Success)?.data.orEmpty())
        .count { it.deviceStatus == "ACTIVE" }

    // Full-screen Active Call Overlay takes top precedence
    val liveCall = activeCall
    if (liveCall != null) {
        ActiveVoiceCallOverlay(
            call = liveCall,
            currentUserId = currentUserId,
            onAnswer = { viewModel.answerCall(liveCall) },
            onEnd = { duration, decline -> viewModel.endCall(liveCall, duration, decline) },
            onToggleMute = { muted -> viewModel.toggleCallMute(liveCall, muted) },
            onToggleSpeaker = { speaker -> viewModel.toggleCallSpeaker(liveCall, speaker) },
            onDismiss = { viewModel.dismissCallOverlay() }
        )
        return
    }

    // Secondary Full-Screen Linked Devices
    if (showingLinkedDevices) {
        LinkedDevicesScreen(
            devicesState = linkedDevicesState,
            onBack = { showingLinkedDevices = false },
            onLinkDevice = { name, platform, code -> viewModel.linkDevice(name, platform, code) },
            onRevokeDevice = { id -> viewModel.revokeDevice(id) },
            onDeleteDevice = { id -> viewModel.deleteDevice(id) }
        )
        return
    }

    // Secondary Full-Screen Chat Detail
    val openedChat = activeChat
    if (openedChat != null) {
        ChatDetailScreen(
            chat = openedChat,
            currentUserId = currentUserId,
            messagesState = messagesState,
            safetyCode = if (openedChat.selfChat) {
                viewModel.repository.crypto.safetyFingerprint
            } else {
                viewModel.peerSafetyCode(openedChat.peerUid)
            },
            onBack = { viewModel.closeChat() },
            onSendText = { viewModel.sendTextMessage(it) },
            onSendVoiceNote = { viewModel.sendVoiceNote(it) },
            onSendPhotoUri = { viewModel.sendPhotoUri(it) },
            onDeleteMessage = { viewModel.deleteMessage(it) },
            onStartVoiceCall = { viewModel.startVoiceCall(openedChat.peerUid, openedChat.peerName.ifBlank { openedChat.title }) }
        )
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        BartaTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) }
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        BartaTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) }
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    Crossfade(targetState = currentTab, label = "tab_crossfade") { tab ->
                        when (tab) {
                            BartaTab.CHATS -> ChatsTabScreen(
                                currentUserId = currentUserId,
                                profile = profile,
                                chatsState = chatsState,
                                contactsState = contactsState,
                                searchQuery = searchQuery,
                                lookupResult = lookupResult,
                                onSearchChange = viewModel::setSearchQuery,
                                onOpenChat = viewModel::openChat,
                                onOpenNoteToSelf = { viewModel.openNoteToSelf() },
                                onLookupContact = viewModel::lookupContact,
                                onClearLookup = viewModel::clearLookup,
                                onAddContactAndChat = { entry -> viewModel.addContactAndChat(entry) },
                                onCreateGroup = { title, members -> viewModel.createGroup(title, members) },
                                onTogglePin = viewModel::togglePin,
                                onToggleMute = viewModel::toggleMute,
                                onOpenLinkedDevices = { showingLinkedDevices = true },
                                onOpenProfileSetup = {
                                    openProfileEdit = true
                                    currentTab = BartaTab.SETTINGS
                                }
                            )
                            BartaTab.STATUS -> StatusTabScreen(
                                currentUserId = currentUserId,
                                profile = profile,
                                statusesState = statusesState,
                                onPostStatus = viewModel::postStatus,
                                onMarkSeen = viewModel::markStatusSeen,
                                onDeleteStatus = viewModel::deleteStatus
                            )
                            BartaTab.CALLS -> CallsTabScreen(
                                currentUserId = currentUserId,
                                callsState = callsState,
                                contactsState = contactsState,
                                onStartCall = viewModel::startVoiceCall
                            )
                            BartaTab.SETTINGS -> SettingsTabScreen(
                                currentUserId = currentUserId,
                                profile = profile,
                                safetyFingerprint = viewModel.repository.crypto.safetyFingerprint,
                                linkedDevicesCount = activeDeviceCount,
                                onSaveProfile = viewModel::saveProfile,
                                onOpenLinkedDevices = { showingLinkedDevices = true },
                                onSignOut = {
                                    signOutUser(credentialManager, scope)
                                },
                                openEditInitially = openProfileEdit,
                                onConsumedInitialEdit = { openProfileEdit = false }
                            )
                        }
                    }
                }
            }
        }
    }
}
