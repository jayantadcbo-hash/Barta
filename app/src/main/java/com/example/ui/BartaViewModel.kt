package com.example.ui

import android.content.Context
import android.net.Uri
import android.os.Build
import android.util.Base64
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.BartaNotificationHelper
import com.example.data.BartaRepository
import com.example.data.CallState
import com.example.data.Chat
import com.example.data.Contact
import com.example.data.DecryptedChatMessage
import com.example.data.DevicePlatform
import com.example.data.DirectoryEntry
import com.example.data.E2eeCryptoManager
import com.example.data.LinkedDevice
import com.example.data.MessageType
import com.example.data.StatusUpdate
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.VoiceCall
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class BartaViewModel(
    val repository: BartaRepository,
    val currentUserId: String,
    initialDisplayName: String,
    initialEmail: String,
    private val appContext: Context,
) : ViewModel() {

    private val _toastMessage = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val toastMessage: SharedFlow<String> = _toastMessage.asSharedFlow()

    private val _activeChat = MutableStateFlow<Chat?>(null)
    val activeChat: StateFlow<Chat?> = _activeChat.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _lookupResult = MutableStateFlow<UiState<DirectoryEntry?>>(UiState.Success(null))
    val lookupResult: StateFlow<UiState<DirectoryEntry?>> = _lookupResult.asStateFlow()

    private val _selectedCallId = MutableStateFlow<String?>(null)

    private var lastNotifiedMessageKey: String? = null
    private var lastNotifiedCallId: String? = null
    private var seededInitialChats = false
    private var seededInitialCalls = false

    val myDisplayName: String
        get() = (profileState.value as? UiState.Success)?.data?.displayName?.ifBlank { fallbackName }
            ?: fallbackName

    private val fallbackName: String = initialDisplayName.ifBlank { "Barta User" }

    val profileState: StateFlow<UiState<UserProfile?>> = repository.observeProfile(currentUserId)
        .toUiState("Failed to load profile")

    val contactsState: StateFlow<UiState<List<Contact>>> = repository.observeContacts(currentUserId)
        .toUiState("Failed to load contacts")

    val chatsState: StateFlow<UiState<List<Chat>>> = repository.observeChats(currentUserId)
        .onEach { chats ->
            maybeNotifyIncomingChat(chats)
            val currentOpen = _activeChat.value
            if (currentOpen != null) {
                chats.firstOrNull { it.id == currentOpen.id }?.let { _activeChat.value = it }
            }
        }
        .toUiState("Failed to load chats")

    val statusesState: StateFlow<UiState<List<StatusUpdate>>> = repository.observeStatuses(currentUserId)
        .toUiState("Failed to load status updates")

    val callsState: StateFlow<UiState<List<VoiceCall>>> = repository.observeCalls(currentUserId)
        .onEach { calls -> maybeNotifyIncomingCall(calls) }
        .toUiState("Failed to load call history")

    val linkedDevicesState: StateFlow<UiState<List<LinkedDevice>>> = repository.observeLinkedDevices(currentUserId)
        .toUiState("Failed to load linked devices")

    val activeCall: StateFlow<VoiceCall?> = combine(callsState, _selectedCallId) { state, selectedId ->
        val calls = (state as? UiState.Success)?.data.orEmpty()
        val live = calls.firstOrNull {
            it.callState == CallState.RINGING.name || it.callState == CallState.CONNECTED.name
        }
        when {
            selectedId != null -> calls.firstOrNull { it.id == selectedId }
            else -> live
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    val messagesState: StateFlow<UiState<List<DecryptedChatMessage>>> = combine(
        _activeChat,
        contactsState
    ) { chat, contactsUi ->
        val contacts = (contactsUi as? UiState.Success)?.data.orEmpty()
        val peerKey = chat?.peerUid?.let { peerId ->
            contacts.firstOrNull { it.contactUid == peerId }?.publicKeyBase64
        }
        chat to peerKey
    }.flatMapLatest { (chat, peerKey) ->
        if (chat == null) {
            flowOf<UiState<List<DecryptedChatMessage>>>(UiState.Success(emptyList()))
        } else {
            repository.observeMessages(currentUserId, chat, peerKey)
                .onEach { msgs ->
                    val hasUnread = msgs.any { it.senderId != currentUserId && !it.readByUids.contains(currentUserId) }
                    if (hasUnread) {
                        repository.markChatRead(chat, msgs)
                    }
                }
                .map<List<DecryptedChatMessage>, UiState<List<DecryptedChatMessage>>> { UiState.Success(it) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val root = firestoreError ?: error
                    Log.w(TAG, "Message stream error", root)
                    emit(UiState.Error(root.message ?: "Failed to load messages"))
                }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    init {
        viewModelScope.launch {
            val deviceLabel = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}"
            repository.ensureUserBootstrapped(
                displayName = initialDisplayName,
                email = initialEmail,
                deviceModel = deviceLabel
            ).onFailure {
                _toastMessage.tryEmit("Sync notice: ${it.localizedMessage ?: "Check connection"}")
            }
        }
    }

    private fun <T> Flow<T>.toUiState(fallbackError: String): StateFlow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, fallbackError, root)
                emit(UiState.Error(root.message ?: fallbackError))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    private fun maybeNotifyIncomingChat(chats: List<Chat>) {
        if (!seededInitialChats) {
            seededInitialChats = true
            chats.firstOrNull()?.let {
                lastNotifiedMessageKey = "${it.id}:${it.updatedAt?.seconds ?: 0L}:${it.unreadCount}"
            }
            return
        }
        val profile = (profileState.value as? UiState.Success)?.data
        if (profile?.notificationsEnabled == false) return
        val topIncoming = chats.firstOrNull {
            it.lastSenderId != currentUserId &&
                it.unreadCount > 0L &&
                !it.mutedByUids.contains(currentUserId) &&
                _activeChat.value?.id != it.id
        } ?: return
        val key = "${topIncoming.id}:${topIncoming.updatedAt?.seconds ?: 0L}:${topIncoming.unreadCount}"
        if (key != lastNotifiedMessageKey) {
            lastNotifiedMessageKey = key
            BartaNotificationHelper.showMessageNotification(
                context = appContext,
                notificationId = topIncoming.id.hashCode(),
                senderName = topIncoming.lastSenderName.ifBlank { topIncoming.title },
                messagePreview = topIncoming.lastMessagePreview.ifBlank { "New encrypted message" }
            )
        }
    }

    private fun maybeNotifyIncomingCall(calls: List<VoiceCall>) {
        if (!seededInitialCalls) {
            seededInitialCalls = true
            calls.firstOrNull { it.callState == CallState.RINGING.name && it.calleeId == currentUserId }
                ?.let { lastNotifiedCallId = it.id }
            return
        }
        val incoming = calls.firstOrNull {
            it.callState == CallState.RINGING.name && it.calleeId == currentUserId
        } ?: return
        if (incoming.id != lastNotifiedCallId) {
            lastNotifiedCallId = incoming.id
            BartaNotificationHelper.showIncomingCallNotification(
                context = appContext,
                notificationId = incoming.id.hashCode(),
                callerName = incoming.callerName,
                securityCode = incoming.encryptedCallCode
            )
        }
    }

    // --- UI ACTIONS ---

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun openChat(chat: Chat) {
        _activeChat.value = chat
    }

    fun closeChat() {
        _activeChat.value = null
    }

    fun clearLookup() {
        _lookupResult.value = UiState.Success(null)
    }

    fun lookupContact(query: String) {
        if (query.isBlank()) {
            _lookupResult.value = UiState.Error("Enter a phone number or Barta ID.")
            return
        }
        _lookupResult.value = UiState.Loading
        viewModelScope.launch {
            repository.findUserByPhoneOrId(query)
                .onSuccess { entry -> _lookupResult.value = UiState.Success(entry) }
                .onFailure { err -> _lookupResult.value = UiState.Error(err.message ?: "Lookup failed.") }
        }
    }

    fun addContactAndChat(entry: DirectoryEntry, onOpened: (Chat) -> Unit = {}) {
        viewModelScope.launch {
            repository.addContactAndOpenChat(entry, myDisplayName)
                .onSuccess { chat ->
                    _activeChat.value = chat
                    _lookupResult.value = UiState.Success(null)
                    onOpened(chat)
                }
                .onFailure { err -> _toastMessage.tryEmit(err.message ?: "Could not add contact.") }
        }
    }

    fun openNoteToSelf(onOpened: (Chat) -> Unit = {}) {
        viewModelScope.launch {
            repository.openOrCreateSelfChat(myDisplayName)
                .onSuccess { chat ->
                    _activeChat.value = chat
                    onOpened(chat)
                }
                .onFailure { err -> _toastMessage.tryEmit(err.message ?: "Could not open Note to Self.") }
        }
    }

    fun createGroup(title: String, members: List<Contact>, onOpened: (Chat) -> Unit = {}) {
        viewModelScope.launch {
            repository.createGroupChat(title, members, myDisplayName)
                .onSuccess { chat ->
                    _activeChat.value = chat
                    onOpened(chat)
                }
                .onFailure { err -> _toastMessage.tryEmit(err.message ?: "Could not create group.") }
        }
    }

    fun sendTextMessage(text: String) {
        val chat = _activeChat.value ?: return
        val contacts = (contactsState.value as? UiState.Success)?.data.orEmpty()
        val peerKey = contacts.firstOrNull { it.contactUid == chat.peerUid }?.publicKeyBase64
        viewModelScope.launch {
            repository.sendMessage(chat, text, myDisplayName, peerKey, MessageType.TEXT)
                .onFailure { err -> _toastMessage.tryEmit(err.message ?: "Message failed to send.") }
        }
    }

    fun sendVoiceNote(durationSec: Int) {
        val chat = _activeChat.value ?: return
        val contacts = (contactsState.value as? UiState.Success)?.data.orEmpty()
        val peerKey = contacts.firstOrNull { it.contactUid == chat.peerUid }?.publicKeyBase64
        viewModelScope.launch {
            repository.sendMessage(
                chat = chat,
                plaintext = "Voice note (${durationSec}s)",
                myDisplayName = myDisplayName,
                peerPublicKeyBase64 = peerKey,
                messageType = MessageType.VOICE,
                durationSec = durationSec
            ).onFailure { err -> _toastMessage.tryEmit(err.message ?: "Voice note failed.") }
        }
    }

    fun sendPhotoUri(uri: Uri) {
        val chat = _activeChat.value ?: return
        val contacts = (contactsState.value as? UiState.Success)?.data.orEmpty()
        val peerKey = contacts.firstOrNull { it.contactUid == chat.peerUid }?.publicKeyBase64
        viewModelScope.launch {
            _toastMessage.tryEmit("Encrypting and sending photo…")
            val jpegBytes = withContext(Dispatchers.IO) {
                E2eeCryptoManager.compressUriToJpeg(appContext, uri)
            }
            if (jpegBytes == null) {
                _toastMessage.tryEmit("Could not read or compress that photo.")
                return@launch
            }
            repository.sendPhotoMessage(chat, jpegBytes, myDisplayName, peerKey)
                .onFailure { err -> _toastMessage.tryEmit(err.message ?: "Photo failed to send.") }
        }
    }

    fun deleteMessage(messageId: String) {
        val chatId = _activeChat.value?.id ?: return
        viewModelScope.launch {
            repository.deleteMessage(chatId, messageId)
                .onFailure { err -> _toastMessage.tryEmit(err.message ?: "Could not delete message.") }
        }
    }

    fun togglePin(chat: Chat) {
        viewModelScope.launch { repository.togglePinChat(chat) }
    }

    fun toggleMute(chat: Chat) {
        viewModelScope.launch { repository.toggleMuteChat(chat) }
    }

    fun postStatus(caption: String, bgColorHex: String, mediaLabel: String = "", imageUri: Uri? = null) {
        val profile = (profileState.value as? UiState.Success)?.data
        val contacts = (contactsState.value as? UiState.Success)?.data.orEmpty()
        viewModelScope.launch {
            val imageB64 = if (imageUri != null) {
                val bytes = withContext(Dispatchers.IO) {
                    E2eeCryptoManager.compressUriToJpeg(appContext, imageUri, maxDimension = 600, maxBytes = 120_000)
                }
                if (bytes == null) {
                    _toastMessage.tryEmit("Could not compress selected photo.")
                    return@launch
                }
                Base64.encodeToString(bytes, Base64.NO_WRAP)
            } else ""

            repository.postStatus(
                caption = caption,
                bgColorHex = bgColorHex,
                mediaLabel = mediaLabel,
                imageDataBase64 = imageB64,
                authorName = myDisplayName,
                avatarColorHex = profile?.avatarColorHex ?: "#0B6E4F",
                contactUids = contacts.map { it.contactUid }
            ).onSuccess {
                _toastMessage.tryEmit("Status shared for 24 hours")
            }.onFailure { err ->
                _toastMessage.tryEmit(err.message ?: "Could not post status.")
            }
        }
    }

    fun markStatusSeen(status: StatusUpdate) {
        viewModelScope.launch { repository.markStatusSeen(status) }
    }

    fun deleteStatus(statusId: String) {
        viewModelScope.launch {
            repository.deleteStatus(statusId)
                .onSuccess { _toastMessage.tryEmit("Status deleted") }
        }
    }

    fun startVoiceCall(peerUid: String, peerName: String) {
        if (peerUid == currentUserId || peerUid.isBlank()) {
            _toastMessage.tryEmit("Add a contact by phone number or Barta ID to place a voice call.")
            return
        }
        val contacts = (contactsState.value as? UiState.Success)?.data.orEmpty()
        val peerKey = contacts.firstOrNull { it.contactUid == peerUid }?.publicKeyBase64
        viewModelScope.launch {
            repository.startVoiceCall(peerUid, peerName, myDisplayName, peerKey)
                .onSuccess { call -> _selectedCallId.value = call.id }
                .onFailure { err -> _toastMessage.tryEmit(err.message ?: "Could not start voice call.") }
        }
    }

    fun answerCall(call: VoiceCall) {
        _selectedCallId.value = call.id
        viewModelScope.launch { repository.updateCallState(call, CallState.CONNECTED, 0L) }
    }

    fun endCall(call: VoiceCall, durationSec: Long, decline: Boolean = false) {
        viewModelScope.launch {
            val target = if (decline) CallState.DECLINED else CallState.ENDED
            repository.updateCallState(call, target, durationSec)
            _selectedCallId.value = null
        }
    }

    fun dismissCallOverlay() {
        _selectedCallId.value = null
    }

    fun toggleCallMute(call: VoiceCall, muted: Boolean) {
        viewModelScope.launch { repository.updateCallControls(call, muted = muted) }
    }

    fun toggleCallSpeaker(call: VoiceCall, speaker: Boolean) {
        viewModelScope.launch { repository.updateCallControls(call, speaker = speaker) }
    }

    fun linkDevice(deviceName: String, platform: DevicePlatform, pairingCode: String) {
        viewModelScope.launch {
            repository.linkDevice(deviceName, platform, pairingCode)
                .onSuccess { _toastMessage.tryEmit("Device linked securely") }
                .onFailure { err -> _toastMessage.tryEmit(err.message ?: "Could not link device.") }
        }
    }

    fun revokeDevice(deviceId: String) {
        viewModelScope.launch {
            repository.revokeDevice(deviceId)
                .onSuccess { _toastMessage.tryEmit("Device logged out") }
                .onFailure { err -> _toastMessage.tryEmit(err.message ?: "Could not log out device.") }
        }
    }

    fun deleteDevice(deviceId: String) {
        viewModelScope.launch { repository.deleteDevice(deviceId) }
    }

    fun saveProfile(displayName: String, about: String, phoneNumber: String, notificationsEnabled: Boolean) {
        val current = (profileState.value as? UiState.Success)?.data
        viewModelScope.launch {
            repository.updateProfile(current, displayName, about, phoneNumber, notificationsEnabled)
                .onSuccess { _toastMessage.tryEmit("Profile saved") }
                .onFailure { err -> _toastMessage.tryEmit(err.message ?: "Failed to save profile.") }
        }
    }

    fun peerSafetyCode(peerUid: String): String {
        val contacts = (contactsState.value as? UiState.Success)?.data.orEmpty()
        val peerKey = contacts.firstOrNull { it.contactUid == peerUid }?.publicKeyBase64
        return repository.crypto.computePairSafetyCode(peerKey)
    }

    companion object {
        private const val TAG = "BartaVM"
        private const val STOP_TIMEOUT_MS = 5000L
    }
}
