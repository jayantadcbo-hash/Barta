package com.example.data

import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class BartaRepository(
    private val db: FirebaseFirestore,
    val crypto: E2eeCryptoManager,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun <T> Flow<T>.logFirestoreErrors(uid: String, path: String, op: OperationType): Flow<T> =
        catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val toLog = firestoreError ?: (error as? Exception)
            if (toLog != null && auth.currentUser?.uid == uid) {
                handleFirestoreError(toLog, op, path)
            }
            throw error
        }

    // --- STREAMS ---

    fun observeProfile(userId: String): Flow<UserProfile?> = flow {
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snap ->
                    snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreErrors(userId, path, OperationType.GET)
        )
    }

    fun observeContacts(userId: String): Flow<List<Contact>> = flow {
        val path = "users/$userId/contacts"
        emitAll(
            db.collection("users").document(userId).collection("contacts")
                .snapshots()
                .map { snap ->
                    snap.toObjects(Contact::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.displayName.lowercase() }
                }
                .logFirestoreErrors(userId, path, OperationType.LIST)
        )
    }

    fun observeChats(userId: String): Flow<List<Chat>> = flow {
        val path = "chats"
        emitAll(
            db.collection("chats")
                .whereArrayContains("participantUids", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Chat::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(
                            compareByDescending<Chat> { it.pinnedByUids.contains(userId) }
                                .thenByDescending { it.updatedAt?.toDate()?.time ?: 0L }
                        )
                }
                .logFirestoreErrors(userId, path, OperationType.LIST)
        )
    }

    fun observeMessages(userId: String, chat: Chat, peerPublicKeyBase64: String?): Flow<List<DecryptedChatMessage>> = flow {
        val path = "chats/${chat.id}/messages"
        val secretKey = crypto.deriveConversationKey(
            chatId = chat.id,
            participantUids = chat.participantUids,
            peerPublicKeyBase64 = peerPublicKeyBase64,
            isSelfChat = chat.selfChat
        )
        emitAll(
            db.collection("chats").document(chat.id).collection("messages")
                .whereArrayContains("participantUids", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt?.toDate()?.time ?: 0L }
                        .map { msg ->
                            val type = MessageType.fromRaw(msg.messageType)
                            val decryptedBytes = if (msg.encrypted && type == MessageType.IMAGE_REF) {
                                crypto.decryptBytes(msg.ciphertext, msg.iv, secretKey)
                            } else null
                            // JPEG magic header FF D8 FF confirms ciphertext holds a real encrypted photo
                            val isRealJpeg = decryptedBytes != null &&
                                decryptedBytes.size > 3 &&
                                decryptedBytes[0] == 0xFF.toByte() &&
                                decryptedBytes[1] == 0xD8.toByte()
                            val plain = when {
                                isRealJpeg -> "Photo"
                                decryptedBytes != null -> String(decryptedBytes, Charsets.UTF_8)
                                msg.encrypted -> crypto.decrypt(msg.ciphertext, msg.iv, secretKey)
                                else -> msg.ciphertext
                            }
                            DecryptedChatMessage(
                                id = msg.id,
                                senderId = msg.senderId,
                                senderName = msg.senderName,
                                text = plain,
                                messageType = type,
                                durationSec = msg.durationSec.toInt(),
                                readByUids = msg.readByUids,
                                encrypted = msg.encrypted,
                                timestamp = msg.createdAt ?: msg.updatedAt,
                                imageBytes = if (isRealJpeg) decryptedBytes else null
                            )
                        }
                }
                .logFirestoreErrors(userId, path, OperationType.LIST)
        )
    }

    fun observeStatuses(userId: String): Flow<List<StatusUpdate>> = flow {
        val path = "statuses"
        val nowMs = System.currentTimeMillis()
        emitAll(
            db.collection("statuses")
                .whereArrayContains("viewerUids", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(StatusUpdate::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { it.expiresAtEpochMs > nowMs }
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .logFirestoreErrors(userId, path, OperationType.LIST)
        )
    }

    fun observeCalls(userId: String): Flow<List<VoiceCall>> = flow {
        val path = "calls"
        emitAll(
            db.collection("calls")
                .whereArrayContains("participantUids", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(VoiceCall::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .logFirestoreErrors(userId, path, OperationType.LIST)
        )
    }

    fun observeLinkedDevices(userId: String): Flow<List<LinkedDevice>> = flow {
        val path = "users/$userId/linked_devices"
        emitAll(
            db.collection("users").document(userId).collection("linked_devices")
                .snapshots()
                .map { snap ->
                    snap.toObjects(LinkedDevice::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(
                            compareByDescending<LinkedDevice> { it.primaryDevice }
                                .thenByDescending { it.updatedAt?.toDate()?.time ?: 0L }
                        )
                }
                .logFirestoreErrors(userId, path, OperationType.LIST)
        )
    }

    // --- PROFILE & DIRECTORY ---

    suspend fun ensureUserBootstrapped(
        displayName: String,
        email: String,
        deviceModel: String,
    ): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val safeName = displayName.trim().ifEmpty { "Barta User" }.take(60)
            val safeEmail = email.trim().take(120)
            val userRef = db.collection("users").document(uid)
            path = userRef.path
            val snap = userRef.get().await()
            val colorHex = pickAvatarColor(uid)

            if (!snap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "phoneNumber" to "",
                    "email" to safeEmail,
                    "about" to "Hey there! I am using Barta.",
                    "avatarColorHex" to colorHex,
                    "publicKeyBase64" to crypto.publicKeyBase64,
                    "safetyFingerprint" to crypto.safetyFingerprint,
                    "onlineStatus" to "ONLINE",
                    "notificationsEnabled" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                userRef.set(payload).await()
            } else {
                userRef.update(
                    mapOf(
                        "publicKeyBase64" to crypto.publicKeyBase64,
                        "safetyFingerprint" to crypto.safetyFingerprint,
                        "onlineStatus" to "ONLINE",
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }

            // Sync split non-PII public directory card
            val dirRef = db.collection("directory").document(uid)
            path = dirRef.path
            val dirSnap = dirRef.get().await()
            if (!dirSnap.exists()) {
                dirRef.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to safeName,
                        "maskedPhone" to "",
                        "about" to "Hey there! I am using Barta.",
                        "avatarColorHex" to colorHex,
                        "publicKeyBase64" to crypto.publicKeyBase64,
                        "safetyFingerprint" to crypto.safetyFingerprint,
                        "onlineStatus" to "ONLINE",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                dirRef.update(
                    mapOf(
                        "publicKeyBase64" to crypto.publicKeyBase64,
                        "safetyFingerprint" to crypto.safetyFingerprint,
                        "onlineStatus" to "ONLINE",
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }

            // Ensure current device appears under Linked Devices
            val primaryDeviceRef = db.collection("users").document(uid)
                .collection("linked_devices").document("primary_android")
            path = primaryDeviceRef.path
            if (!primaryDeviceRef.get().await().exists()) {
                primaryDeviceRef.set(
                    mapOf(
                        "userId" to uid,
                        "deviceName" to deviceModel.trim().ifEmpty { "Android Phone" }.take(60),
                        "platform" to DevicePlatform.ANDROID.name,
                        "pairingCode" to "PRIMARY",
                        "deviceStatus" to "ACTIVE",
                        "primaryDevice" to true,
                        "lastActiveLabel" to "This device • Active now",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProfile(
        currentProfile: UserProfile?,
        displayName: String,
        about: String,
        phoneNumber: String,
        notificationsEnabled: Boolean,
    ): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val safeName = displayName.trim().ifEmpty { "Barta User" }.take(60)
            val safeAbout = about.trim().take(140)
            val normalizedPhone = E2eeCryptoManager.normalizePhone(phoneNumber).take(20)
            val masked = E2eeCryptoManager.maskPhone(normalizedPhone).take(32)
            val colorHex = currentProfile?.avatarColorHex?.ifBlank { pickAvatarColor(uid) } ?: pickAvatarColor(uid)

            val userRef = db.collection("users").document(uid)
            path = userRef.path
            userRef.update(
                mapOf(
                    "displayName" to safeName,
                    "about" to safeAbout,
                    "phoneNumber" to normalizedPhone,
                    "notificationsEnabled" to notificationsEnabled,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            val dirRef = db.collection("directory").document(uid)
            path = dirRef.path
            dirRef.update(
                mapOf(
                    "displayName" to safeName,
                    "about" to safeAbout,
                    "maskedPhone" to masked,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            // Remove old phone index hash if changed
            val oldPhone = currentProfile?.phoneNumber.orEmpty()
            if (oldPhone.isNotBlank() && E2eeCryptoManager.normalizePhone(oldPhone) != normalizedPhone) {
                val oldHash = E2eeCryptoManager.hashPhone(oldPhone)
                if (oldHash.isNotBlank()) {
                    runCatching { db.collection("phone_index").document(oldHash).delete().await() }
                }
            }

            // Upsert new SHA-256 phone lookup entry (zero raw phone exposure!)
            if (normalizedPhone.length >= 6) {
                val phoneHash = E2eeCryptoManager.hashPhone(normalizedPhone)
                val indexRef = db.collection("phone_index").document(phoneHash)
                path = indexRef.path
                val exists = indexRef.get().await().exists()
                if (!exists) {
                    indexRef.set(
                        mapOf(
                            "userId" to uid,
                            "displayName" to safeName,
                            "maskedPhone" to masked,
                            "about" to safeAbout,
                            "avatarColorHex" to colorHex,
                            "publicKeyBase64" to crypto.publicKeyBase64,
                            "safetyFingerprint" to crypto.safetyFingerprint,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    ).await()
                } else {
                    indexRef.update(
                        mapOf(
                            "displayName" to safeName,
                            "maskedPhone" to masked,
                            "about" to safeAbout,
                            "publicKeyBase64" to crypto.publicKeyBase64,
                            "safetyFingerprint" to crypto.safetyFingerprint,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    ).await()
                }
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun setOnlineStatus(online: Boolean): Result<Unit> {
        var path = "users"
        return try {
            val uid = auth.currentUser?.uid ?: return Result.success(Unit)
            val statusStr = if (online) "ONLINE" else "OFFLINE"
            path = "users/$uid"
            db.collection("users").document(uid).update(
                mapOf("onlineStatus" to statusStr, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            db.collection("directory").document(uid).update(
                mapOf("onlineStatus" to statusStr, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- CONTACT DISCOVERY ---

    suspend fun findUserByPhoneOrId(rawQuery: String): Result<DirectoryEntry?> {
        val query = rawQuery.trim()
        if (query.isBlank()) return Result.success(null)
        var path = "directory"
        return try {
            val uid = requireUserId()
            val digitsOnly = query.filter { it.isDigit() }
            val looksLikePhone = digitsOnly.length >= 6 && query.all { it.isDigit() || it in "+- ()" }

            val entry: DirectoryEntry? = if (looksLikePhone) {
                val hash = E2eeCryptoManager.hashPhone(query)
                path = "phone_index/$hash"
                val snap = db.collection("phone_index").document(hash).get().await()
                if (snap.exists()) {
                    DirectoryEntry(
                        id = snap.getString("userId").orEmpty(),
                        userId = snap.getString("userId").orEmpty(),
                        displayName = snap.getString("displayName").orEmpty(),
                        maskedPhone = snap.getString("maskedPhone").orEmpty(),
                        about = snap.getString("about").orEmpty(),
                        avatarColorHex = snap.getString("avatarColorHex") ?: "#0B6E4F",
                        publicKeyBase64 = snap.getString("publicKeyBase64").orEmpty(),
                        safetyFingerprint = snap.getString("safetyFingerprint").orEmpty(),
                        onlineStatus = "ONLINE",
                    )
                } else null
            } else if (query.matches(Regex("^[a-zA-Z0-9_\\-]{1,128}$"))) {
                path = "directory/$query"
                val snap = db.collection("directory").document(query).get().await()
                snap.toObject(DirectoryEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else {
                null
            }

            if (entry != null && entry.userId == uid) {
                return Result.failure(IllegalArgumentException("That is your own Barta account. Use Note to Self instead!"))
            }
            Result.success(entry)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun addContactAndOpenChat(entry: DirectoryEntry, myDisplayName: String): Result<Chat> {
        var path = "chats"
        return try {
            val uid = requireUserId()
            val contactRef = db.collection("users").document(uid)
                .collection("contacts").document(entry.userId)
            path = contactRef.path
            val existingContact = contactRef.get().await()
            if (!existingContact.exists()) {
                contactRef.set(
                    mapOf(
                        "userId" to uid,
                        "contactUid" to entry.userId,
                        "displayName" to entry.displayName.take(60),
                        "maskedPhone" to entry.maskedPhone.take(32),
                        "about" to entry.about.take(140),
                        "avatarColorHex" to entry.avatarColorHex.ifBlank { "#0B6E4F" }.take(9),
                        "publicKeyBase64" to entry.publicKeyBase64.take(1024),
                        "safetyFingerprint" to entry.safetyFingerprint.take(128),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                contactRef.update(
                    mapOf(
                        "displayName" to entry.displayName.take(60),
                        "maskedPhone" to entry.maskedPhone.take(32),
                        "about" to entry.about.take(140),
                        "publicKeyBase64" to entry.publicKeyBase64.take(1024),
                        "safetyFingerprint" to entry.safetyFingerprint.take(128),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }

            val chatId = E2eeCryptoManager.deterministicChatId(uid, entry.userId)
            val chatRef = db.collection("chats").document(chatId)
            path = chatRef.path
            val chatSnap = chatRef.get().await()
            if (!chatSnap.exists()) {
                val participants = listOf(uid, entry.userId).sorted()
                chatRef.set(
                    mapOf(
                        "participantUids" to participants,
                        "groupChat" to false,
                        "selfChat" to false,
                        "title" to entry.displayName.take(80),
                        "peerUid" to entry.userId,
                        "peerName" to entry.displayName.take(60),
                        "avatarColorHex" to entry.avatarColorHex.ifBlank { "#0B6E4F" }.take(9),
                        "lastSenderId" to uid,
                        "lastSenderName" to myDisplayName.take(60),
                        "lastMessagePreview" to "End-to-end encrypted chat started",
                        "lastMessageType" to MessageType.SYSTEM.name,
                        "unreadCount" to 0L,
                        "mutedByUids" to emptyList<String>(),
                        "pinnedByUids" to emptyList<String>(),
                        "encryptionEnabled" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            val finalChat = chatRef.get().await()
                .toObject(Chat::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: error("Failed to load chat after creation.")
            Result.success(finalChat)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun openOrCreateSelfChat(myDisplayName: String): Result<Chat> {
        var path = "chats"
        return try {
            val uid = requireUserId()
            val chatId = "self_$uid"
            val chatRef = db.collection("chats").document(chatId)
            path = chatRef.path
            if (!chatRef.get().await().exists()) {
                chatRef.set(
                    mapOf(
                        "participantUids" to listOf(uid),
                        "groupChat" to false,
                        "selfChat" to true,
                        "title" to "Note to Self",
                        "peerUid" to uid,
                        "peerName" to myDisplayName.ifBlank { "You" }.take(60),
                        "avatarColorHex" to "#0B6E4F",
                        "lastSenderId" to uid,
                        "lastSenderName" to myDisplayName.ifBlank { "You" }.take(60),
                        "lastMessagePreview" to "Private encrypted space for your notes",
                        "lastMessageType" to MessageType.SYSTEM.name,
                        "unreadCount" to 0L,
                        "mutedByUids" to emptyList<String>(),
                        "pinnedByUids" to listOf(uid),
                        "encryptionEnabled" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            val chat = chatRef.get().await()
                .toObject(Chat::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: error("Failed to open Note to Self.")
            Result.success(chat)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun createGroupChat(title: String, members: List<Contact>, myDisplayName: String): Result<Chat> {
        var path = "chats"
        return try {
            val uid = requireUserId()
            val safeTitle = title.trim().ifEmpty { "New Group" }.take(80)
            val participantUids = (listOf(uid) + members.map { it.contactUid }).distinct().take(10)
            val chatId = "grp_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            val chatRef = db.collection("chats").document(chatId)
            path = chatRef.path
            chatRef.set(
                mapOf(
                    "participantUids" to participantUids,
                    "groupChat" to true,
                    "selfChat" to false,
                    "title" to safeTitle,
                    "peerUid" to "",
                    "peerName" to safeTitle.take(60),
                    "avatarColorHex" to pickAvatarColor(chatId),
                    "lastSenderId" to uid,
                    "lastSenderName" to myDisplayName.take(60),
                    "lastMessagePreview" to "Group created • ${participantUids.size} members",
                    "lastMessageType" to MessageType.SYSTEM.name,
                    "unreadCount" to 0L,
                    "mutedByUids" to emptyList<String>(),
                    "pinnedByUids" to emptyList<String>(),
                    "encryptionEnabled" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            val chat = chatRef.get().await()
                .toObject(Chat::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: error("Failed to create group chat.")
            Result.success(chat)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- MESSAGES (E2EE) ---

    suspend fun sendMessage(
        chat: Chat,
        plaintext: String,
        myDisplayName: String,
        peerPublicKeyBase64: String?,
        messageType: MessageType = MessageType.TEXT,
        durationSec: Int = 0,
    ): Result<Unit> {
        val text = plaintext.trim()
        if (text.isBlank()) return Result.success(Unit)
        var path = "chats/${chat.id}/messages"
        return try {
            val uid = requireUserId()
            val secretKey = crypto.deriveConversationKey(
                chatId = chat.id,
                participantUids = chat.participantUids,
                peerPublicKeyBase64 = peerPublicKeyBase64,
                isSelfChat = chat.selfChat
            )
            val encrypted = crypto.encrypt(text.take(2500), secretKey)
            val messageId = "m_${UUID.randomUUID().toString().replace("-", "").take(20)}"
            val msgRef = db.collection("chats").document(chat.id).collection("messages").document(messageId)
            path = msgRef.path

            val msgPayload = mapOf(
                "participantUids" to chat.participantUids,
                "senderId" to uid,
                "senderName" to myDisplayName.ifBlank { "Barta User" }.take(60),
                "ciphertext" to encrypted.ciphertextBase64.take(4096),
                "iv" to encrypted.ivBase64.take(64),
                "messageType" to messageType.name,
                "durationSec" to durationSec.coerceIn(0, 3600).toLong(),
                "readByUids" to listOf(uid),
                "encrypted" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            msgRef.set(msgPayload).await()

            val preview = when (messageType) {
                MessageType.VOICE -> "Voice message (${durationSec}s)"
                MessageType.IMAGE_REF -> "Photo shared"
                MessageType.CALL_EVENT -> text.take(80)
                else -> "Encrypted message"
            }

            val nextUnread = if (chat.selfChat) 0L else (chat.unreadCount + 1L).coerceAtMost(9999L)
            val chatRef = db.collection("chats").document(chat.id)
            path = chatRef.path
            chatRef.update(
                mapOf(
                    "lastSenderId" to uid,
                    "lastSenderName" to myDisplayName.ifBlank { "Barta User" }.take(60),
                    "lastMessageCiphertext" to encrypted.ciphertextBase64.take(1024),
                    "lastMessageIv" to encrypted.ivBase64.take(64),
                    "lastMessagePreview" to preview.take(200),
                    "lastMessageType" to messageType.name,
                    "unreadCount" to nextUnread,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun sendPhotoMessage(
        chat: Chat,
        jpegBytes: ByteArray,
        myDisplayName: String,
        peerPublicKeyBase64: String?,
    ): Result<Unit> {
        var path = "chats/${chat.id}/messages"
        return try {
            val uid = requireUserId()
            val secretKey = crypto.deriveConversationKey(
                chatId = chat.id,
                participantUids = chat.participantUids,
                peerPublicKeyBase64 = peerPublicKeyBase64,
                isSelfChat = chat.selfChat
            )
            val encrypted = crypto.encryptBytes(jpegBytes, secretKey)
            require(encrypted.ciphertextBase64.length <= 200_000) {
                "Compressed photo is still too large to send. Try another photo."
            }
            val messageId = "m_${UUID.randomUUID().toString().replace("-", "").take(20)}"
            val msgRef = db.collection("chats").document(chat.id).collection("messages").document(messageId)
            path = msgRef.path

            val msgPayload = mapOf(
                "participantUids" to chat.participantUids,
                "senderId" to uid,
                "senderName" to myDisplayName.ifBlank { "Barta User" }.take(60),
                "ciphertext" to encrypted.ciphertextBase64,
                "iv" to encrypted.ivBase64.take(64),
                "messageType" to MessageType.IMAGE_REF.name,
                "durationSec" to 0L,
                "readByUids" to listOf(uid),
                "encrypted" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            msgRef.set(msgPayload).await()

            val nextUnread = if (chat.selfChat) 0L else (chat.unreadCount + 1L).coerceAtMost(9999L)
            val chatRef = db.collection("chats").document(chat.id)
            path = chatRef.path
            chatRef.update(
                mapOf(
                    "lastSenderId" to uid,
                    "lastSenderName" to myDisplayName.ifBlank { "Barta User" }.take(60),
                    "lastMessagePreview" to "Photo",
                    "lastMessageType" to MessageType.IMAGE_REF.name,
                    "unreadCount" to nextUnread,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun markChatRead(chat: Chat, messages: List<DecryptedChatMessage>): Result<Unit> {
        var path = "chats/${chat.id}"
        return try {
            val uid = requireUserId()
            val unreadMsgs = messages.filter { it.senderId != uid && !it.readByUids.contains(uid) }
            unreadMsgs.forEach { msg ->
                val ref = db.collection("chats").document(chat.id).collection("messages").document(msg.id)
                path = ref.path
                val updatedReaders = (msg.readByUids + uid).distinct().take(10)
                ref.update(
                    mapOf(
                        "readByUids" to updatedReaders,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            if (chat.unreadCount > 0 && chat.lastSenderId != uid) {
                db.collection("chats").document(chat.id).update(
                    mapOf(
                        "unreadCount" to 0L,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun togglePinChat(chat: Chat): Result<Unit> {
        var path = "chats/${chat.id}"
        return try {
            val uid = requireUserId()
            val nextPinned = if (chat.pinnedByUids.contains(uid)) {
                chat.pinnedByUids - uid
            } else {
                (chat.pinnedByUids + uid).distinct().take(10)
            }
            db.collection("chats").document(chat.id).update(
                mapOf("pinnedByUids" to nextPinned, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleMuteChat(chat: Chat): Result<Unit> {
        var path = "chats/${chat.id}"
        return try {
            val uid = requireUserId()
            val nextMuted = if (chat.mutedByUids.contains(uid)) {
                chat.mutedByUids - uid
            } else {
                (chat.mutedByUids + uid).distinct().take(10)
            }
            db.collection("chats").document(chat.id).update(
                mapOf("mutedByUids" to nextMuted, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMessage(chatId: String, messageId: String): Result<Unit> {
        val path = "chats/$chatId/messages/$messageId"
        return try {
            requireUserId()
            db.collection("chats").document(chatId).collection("messages").document(messageId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- STATUS UPDATES ---

    suspend fun postStatus(
        caption: String,
        bgColorHex: String,
        mediaLabel: String,
        imageDataBase64: String,
        authorName: String,
        avatarColorHex: String,
        contactUids: List<String>,
    ): Result<Unit> {
        var path = "statuses"
        return try {
            val uid = requireUserId()
            val safeCaption = caption.trim().take(280)
            require(safeCaption.isNotEmpty() || mediaLabel.isNotBlank() || imageDataBase64.isNotBlank()) {
                "Add text or pick a photo for your status."
            }
            val statusId = "st_${UUID.randomUUID().toString().replace("-", "").take(18)}"
            val ref = db.collection("statuses").document(statusId)
            path = ref.path
            val viewers = (listOf(uid) + contactUids).distinct().take(50)
            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "authorName" to authorName.ifBlank { "Barta User" }.take(60),
                "avatarColorHex" to avatarColorHex.ifBlank { "#0B6E4F" }.take(9),
                "caption" to safeCaption,
                "bgColorHex" to bgColorHex.ifBlank { "#0B6E4F" }.take(9),
                "viewerUids" to viewers,
                "seenByUids" to listOf(uid),
                "expiresAtEpochMs" to (System.currentTimeMillis() + 86_400_000L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (mediaLabel.isNotBlank()) {
                payload["mediaLabel"] = mediaLabel.take(80)
            }
            if (imageDataBase64.isNotBlank()) {
                require(imageDataBase64.length <= 200_000) { "Status photo is too large." }
                payload["imageDataBase64"] = imageDataBase64
            }
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun markStatusSeen(status: StatusUpdate): Result<Unit> {
        val path = "statuses/${status.id}"
        return try {
            val uid = requireUserId()
            if (status.seenByUids.contains(uid)) return Result.success(Unit)
            val nextSeen = (status.seenByUids + uid).distinct().take(50)
            db.collection("statuses").document(status.id).update(
                mapOf("seenByUids" to nextSeen, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteStatus(statusId: String): Result<Unit> {
        val path = "statuses/$statusId"
        return try {
            requireUserId()
            db.collection("statuses").document(statusId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- VOICE CALLS ---

    suspend fun startVoiceCall(
        calleeUid: String,
        calleeName: String,
        callerName: String,
        peerPublicKeyBase64: String?,
    ): Result<VoiceCall> {
        var path = "calls"
        return try {
            val uid = requireUserId()
            val callId = "c_${UUID.randomUUID().toString().replace("-", "").take(18)}"
            val ref = db.collection("calls").document(callId)
            path = ref.path
            val sasCode = crypto.computePairSafetyCode(peerPublicKeyBase64).take(9)
            ref.set(
                mapOf(
                    "callerId" to uid,
                    "callerName" to callerName.ifBlank { "Barta User" }.take(60),
                    "calleeId" to calleeUid,
                    "calleeName" to calleeName.ifBlank { "Contact" }.take(60),
                    "participantUids" to listOf(uid, calleeUid),
                    "callState" to CallState.RINGING.name,
                    "mutedByCaller" to false,
                    "mutedByCallee" to false,
                    "speakerEnabled" to false,
                    "durationSec" to 0L,
                    "encryptedCallCode" to sasCode,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            val call = ref.get().await()
                .toObject(VoiceCall::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: error("Failed to initiate call.")
            Result.success(call)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateCallState(call: VoiceCall, targetState: CallState, durationSec: Long = call.durationSec): Result<Unit> {
        val path = "calls/${call.id}"
        return try {
            requireUserId()
            if (call.callState in listOf(CallState.ENDED.name, CallState.DECLINED.name, CallState.MISSED.name)) {
                return Result.success(Unit)
            }
            db.collection("calls").document(call.id).update(
                mapOf(
                    "callState" to targetState.name,
                    "durationSec" to durationSec.coerceIn(0L, 36000L),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateCallControls(call: VoiceCall, muted: Boolean? = null, speaker: Boolean? = null): Result<Unit> {
        val path = "calls/${call.id}"
        return try {
            val uid = requireUserId()
            if (call.callState in listOf(CallState.ENDED.name, CallState.DECLINED.name, CallState.MISSED.name)) {
                return Result.success(Unit)
            }
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            if (muted != null) {
                if (uid == call.callerId) updates["mutedByCaller"] = muted else updates["mutedByCallee"] = muted
            }
            if (speaker != null) updates["speakerEnabled"] = speaker
            db.collection("calls").document(call.id).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- LINKED DEVICES ---

    suspend fun linkDevice(deviceName: String, platform: DevicePlatform, pairingCode: String): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val safeName = deviceName.trim().ifEmpty { "${platform.name.lowercase().replaceFirstChar { it.uppercase() }} Session" }.take(60)
            val safeCode = pairingCode.trim().uppercase().take(16)
            val deviceId = "dev_${UUID.randomUUID().toString().replace("-", "").take(14)}"
            val ref = db.collection("users").document(uid).collection("linked_devices").document(deviceId)
            path = ref.path
            ref.set(
                mapOf(
                    "userId" to uid,
                    "deviceName" to safeName,
                    "platform" to platform.name,
                    "pairingCode" to safeCode,
                    "deviceStatus" to "ACTIVE",
                    "primaryDevice" to false,
                    "lastActiveLabel" to "Linked just now • E2EE synced",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun revokeDevice(deviceId: String): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("linked_devices").document(deviceId)
            path = ref.path
            ref.update(
                mapOf(
                    "deviceStatus" to "REVOKED",
                    "lastActiveLabel" to "Logged out",
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteDevice(deviceId: String): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("linked_devices").document(deviceId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    companion object {
        private val AVATAR_PALETTE = listOf(
            "#0B6E4F", "#0E7490", "#1D4ED8", "#6D28D9", "#B45309", "#BE123C", "#0F766E"
        )

        fun pickAvatarColor(seed: String): String {
            val idx = (seed.hashCode() and 0x7FFFFFFF) % AVATAR_PALETTE.size
            return AVATAR_PALETTE[idx]
        }
    }
}
