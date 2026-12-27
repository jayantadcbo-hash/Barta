package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val phoneNumber: String = "",
    val email: String = "",
    val about: String = "Hey there! I am using Barta.",
    val avatarColorHex: String = "#0B6E4F",
    val publicKeyBase64: String = "",
    val safetyFingerprint: String = "",
    val onlineStatus: String = "ONLINE",
    val notificationsEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class DirectoryEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val maskedPhone: String = "",
    val about: String = "",
    val avatarColorHex: String = "#0B6E4F",
    val publicKeyBase64: String = "",
    val safetyFingerprint: String = "",
    val onlineStatus: String = "ONLINE",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Contact(
    @DocumentId val id: String = "",
    val userId: String = "",
    val contactUid: String = "",
    val displayName: String = "",
    val maskedPhone: String = "",
    val about: String = "",
    val avatarColorHex: String = "#0B6E4F",
    val publicKeyBase64: String = "",
    val safetyFingerprint: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

enum class MessageType {
    TEXT, VOICE, IMAGE_REF, CALL_EVENT, SYSTEM;

    companion object {
        fun fromRaw(raw: String): MessageType =
            entries.firstOrNull { it.name == raw } ?: TEXT
    }
}

@Keep
@IgnoreExtraProperties
data class Chat(
    @DocumentId val id: String = "",
    val participantUids: List<String> = emptyList(),
    val groupChat: Boolean = false,
    val selfChat: Boolean = false,
    val title: String = "",
    val peerUid: String = "",
    val peerName: String = "",
    val avatarColorHex: String = "#0B6E4F",
    val lastSenderId: String = "",
    val lastSenderName: String = "",
    val lastMessageCiphertext: String = "",
    val lastMessageIv: String = "",
    val lastMessagePreview: String = "",
    val lastMessageType: String = MessageType.TEXT.name,
    val unreadCount: Long = 0L,
    val mutedByUids: List<String> = emptyList(),
    val pinnedByUids: List<String> = emptyList(),
    val encryptionEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val participantUids: List<String> = emptyList(),
    val senderId: String = "",
    val senderName: String = "",
    val ciphertext: String = "",
    val iv: String = "",
    val messageType: String = MessageType.TEXT.name,
    val durationSec: Long = 0L,
    val readByUids: List<String> = emptyList(),
    val encrypted: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

data class DecryptedChatMessage(
    val id: String,
    val senderId: String,
    val senderName: String,
    val text: String,
    val messageType: MessageType,
    val durationSec: Int,
    val readByUids: List<String>,
    val encrypted: Boolean,
    val timestamp: Timestamp?,
    val imageBytes: ByteArray? = null,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DecryptedChatMessage) return false
        return id == other.id &&
            senderId == other.senderId &&
            text == other.text &&
            messageType == other.messageType &&
            readByUids == other.readByUids &&
            timestamp == other.timestamp &&
            ((imageBytes == null && other.imageBytes == null) ||
                (imageBytes != null && other.imageBytes != null && imageBytes.contentEquals(other.imageBytes)))
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + text.hashCode()
        result = 31 * result + readByUids.hashCode()
        result = 31 * result + (imageBytes?.contentHashCode() ?: 0)
        return result
    }
}

@Keep
@IgnoreExtraProperties
data class StatusUpdate(
    @DocumentId val id: String = "",
    val userId: String = "",
    val authorName: String = "",
    val avatarColorHex: String = "#0B6E4F",
    val caption: String = "",
    val bgColorHex: String = "#0B6E4F",
    val mediaLabel: String = "",
    val imageDataBase64: String = "",
    val viewerUids: List<String> = emptyList(),
    val seenByUids: List<String> = emptyList(),
    val expiresAtEpochMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

enum class CallState {
    RINGING, CONNECTED, ENDED, DECLINED, MISSED;

    companion object {
        fun fromRaw(raw: String): CallState =
            entries.firstOrNull { it.name == raw } ?: ENDED
    }
}

@Keep
@IgnoreExtraProperties
data class VoiceCall(
    @DocumentId val id: String = "",
    val callerId: String = "",
    val callerName: String = "",
    val calleeId: String = "",
    val calleeName: String = "",
    val participantUids: List<String> = emptyList(),
    val callState: String = CallState.RINGING.name,
    val mutedByCaller: Boolean = false,
    val mutedByCallee: Boolean = false,
    val speakerEnabled: Boolean = false,
    val durationSec: Long = 0L,
    val encryptedCallCode: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

enum class DevicePlatform {
    ANDROID, WEB, DESKTOP, TABLET;

    companion object {
        fun fromRaw(raw: String): DevicePlatform =
            entries.firstOrNull { it.name == raw } ?: WEB
    }
}

@Keep
@IgnoreExtraProperties
data class LinkedDevice(
    @DocumentId val id: String = "",
    val userId: String = "",
    val deviceName: String = "",
    val platform: String = DevicePlatform.ANDROID.name,
    val pairingCode: String = "",
    val deviceStatus: String = "ACTIVE",
    val primaryDevice: Boolean = false,
    val lastActiveLabel: String = "Active now",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)
