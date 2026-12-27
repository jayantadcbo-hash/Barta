package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.AddIcCall
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.CallState
import com.example.data.Contact
import com.example.data.UiState
import com.example.data.VoiceCall
import com.example.ui.components.BartaAvatar
import com.example.ui.components.EncryptionBannerPill
import com.example.ui.components.formatDuration
import com.example.ui.components.formatRelativeTime
import com.example.ui.theme.CallDeclineRed
import com.example.ui.theme.DeepHeroEmerald
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalBartaColors
import com.example.ui.theme.MidHeroEmerald
import kotlinx.coroutines.delay

@Composable
fun CallsTabScreen(
    currentUserId: String,
    callsState: UiState<List<VoiceCall>>,
    contactsState: UiState<List<Contact>>,
    onStartCall: (peerUid: String, peerName: String) -> Unit,
) {
    val context = LocalContext.current
    var showPickerDialog by remember { mutableStateOf(false) }
    var pendingPeer by remember { mutableStateOf<Pair<String, String>?>(null) }

    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val peer = pendingPeer
        pendingPeer = null
        if (granted && peer != null) onStartCall(peer.first, peer.second)
    }

    fun requestAndCall(peerUid: String, peerName: String) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            onStartCall(peerUid, peerName)
        } else {
            pendingPeer = peerUid to peerName
            micLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val contacts = (contactsState as? UiState.Success)?.data.orEmpty()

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
                    text = "Calls",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                EncryptionBannerPill("Encrypted voice")
            }

            when (callsState) {
                is UiState.Loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                is UiState.Error -> {
                    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(callsState.message, color = MaterialTheme.colorScheme.error)
                    }
                }
                is UiState.Success -> {
                    val calls = callsState.data
                    if (calls.isEmpty()) {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 32.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(78.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Filled.Call, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(36.dp))
                            }
                            Spacer(Modifier.height(18.dp))
                            Text("No voice calls yet", style = MaterialTheme.typography.titleLarge)
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "Place end-to-end encrypted voice calls with any saved Barta contact using real-time Firebase call signaling.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
                        ) {
                            items(calls, key = { it.id }) { call ->
                                val isOutgoing = call.callerId == currentUserId
                                val peerUid = if (isOutgoing) call.calleeId else call.callerId
                                val peerName = if (isOutgoing) call.calleeName else call.callerName
                                val isMissed = call.callState == CallState.DECLINED.name || call.callState == CallState.MISSED.name

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    BartaAvatar(peerName, if (isMissed) "#BE123C" else "#0B6E4F", size = 48.dp)
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = peerName,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = if (isMissed) CallDeclineRed else MaterialTheme.colorScheme.onSurface
                                        )
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = if (isOutgoing) Icons.AutoMirrored.Filled.CallMade else Icons.AutoMirrored.Filled.CallReceived,
                                                contentDescription = null,
                                                tint = if (isMissed) CallDeclineRed else MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                text = "${formatRelativeTime(call.createdAt)} • ${
                                                    if (call.durationSec > 0) formatDuration(call.durationSec)
                                                    else call.callState.lowercase().replaceFirstChar { it.uppercase() }
                                                }",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = { requestAndCall(peerUid, peerName) },
                                        modifier = Modifier.testTag("callback_button_${call.id}")
                                    ) {
                                        Icon(Icons.Filled.Call, contentDescription = "Call back", tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                            item { Spacer(Modifier.height(92.dp)) }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showPickerDialog = true },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .testTag("new_call_fab")
        ) {
            Icon(Icons.Filled.AddIcCall, contentDescription = "Start voice call")
        }
    }

    if (showPickerDialog) {
        AlertDialog(
            onDismissRequest = { showPickerDialog = false },
            title = { Text("Start Voice Call") },
            text = {
                if (contacts.isEmpty()) {
                    Text("Add a contact by phone number or Barta ID in the Chats tab first.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        contacts.forEach { contact ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        showPickerDialog = false
                                        requestAndCall(contact.contactUid, contact.displayName)
                                    }
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                BartaAvatar(contact.displayName, contact.avatarColorHex, size = 40.dp)
                                Spacer(Modifier.width(12.dp))
                                Text(contact.displayName, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                Icon(Icons.Filled.Call, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPickerDialog = false }) { Text("Close") }
            }
        )
    }
}

@Composable
fun ActiveVoiceCallOverlay(
    call: VoiceCall,
    currentUserId: String,
    onAnswer: () -> Unit,
    onEnd: (durationSec: Long, decline: Boolean) -> Unit,
    onToggleMute: (Boolean) -> Unit,
    onToggleSpeaker: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    BackHandler { onDismiss() }

    val isCaller = call.callerId == currentUserId
    val peerName = if (isCaller) call.calleeName else call.callerName
    val isMuted = if (isCaller) call.mutedByCaller else call.mutedByCallee
    val state = CallState.fromRaw(call.callState)
    var elapsedSec by remember(call.id) { mutableLongStateOf(call.durationSec) }

    LaunchedEffect(state, call.id) {
        if (state == CallState.CONNECTED) {
            while (true) {
                delay(1000L)
                elapsedSec++
            }
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "call_pulse")
    val ringScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.28f,
        animationSpec = infiniteRepeatable(tween(1200), RepeatMode.Reverse),
        label = "ring_scale"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(DeepHeroEmerald, MidHeroEmerald, Color(0xFF04261B))))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp)
    ) {
        // Top E2EE badge
        Surface(
            color = Color.White.copy(alpha = 0.12f),
            shape = RoundedCornerShape(50),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.Lock, contentDescription = null, tint = Color(0xFF6EE7B7), modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "End-to-end encrypted • ",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White
                )
                Text(
                    text = call.encryptedCallCode,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = JetBrainsMono,
                    color = Color(0xFF6EE7B7)
                )
            }
        }

        // Center Caller Info
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(148.dp)
                        .scale(if (state == CallState.RINGING) ringScale else 1.08f)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.1f))
                )
                BartaAvatar(name = peerName, colorHex = "#0B6E4F", size = 116.dp)
            }
            Spacer(Modifier.height(26.dp))
            Text(
                text = peerName,
                style = MaterialTheme.typography.displaySmall,
                color = Color.White,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = when (state) {
                    CallState.RINGING -> if (isCaller) "Ringing…" else "Incoming voice call…"
                    CallState.CONNECTED -> formatDuration(elapsedSec)
                    else -> state.name.lowercase().replaceFirstChar { it.uppercase() }
                },
                style = MaterialTheme.typography.titleMedium,
                color = Color.White.copy(alpha = 0.85f)
            )
        }

        // Bottom Controls
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(bottom = 24.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (state == CallState.RINGING && !isCaller) {
                Surface(
                    shape = CircleShape,
                    color = LocalBartaColors.current.callEnd,
                    modifier = Modifier.size(68.dp)
                ) {
                    IconButton(onClick = { onEnd(0L, true) }, modifier = Modifier.testTag("decline_call_button")) {
                        Icon(Icons.Filled.CallEnd, contentDescription = "Decline call", tint = Color.White, modifier = Modifier.size(30.dp))
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = Color(0xFF10B981),
                    modifier = Modifier.size(68.dp)
                ) {
                    IconButton(onClick = onAnswer, modifier = Modifier.testTag("answer_call_button")) {
                        Icon(Icons.Filled.Call, contentDescription = "Answer call", tint = Color.White, modifier = Modifier.size(30.dp))
                    }
                }
            } else {
                Surface(
                    shape = CircleShape,
                    color = if (isMuted) Color.White else Color.White.copy(alpha = 0.16f),
                    modifier = Modifier.size(58.dp)
                ) {
                    IconButton(onClick = { onToggleMute(!isMuted) }, modifier = Modifier.testTag("mute_call_button")) {
                        Icon(
                            imageVector = if (isMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                            contentDescription = "Mute",
                            tint = if (isMuted) DeepHeroEmerald else Color.White
                        )
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = LocalBartaColors.current.callEnd,
                    modifier = Modifier.size(68.dp)
                ) {
                    IconButton(onClick = { onEnd(elapsedSec, false) }, modifier = Modifier.testTag("end_call_button")) {
                        Icon(Icons.Filled.CallEnd, contentDescription = "End call", tint = Color.White, modifier = Modifier.size(30.dp))
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = if (call.speakerEnabled) Color.White else Color.White.copy(alpha = 0.16f),
                    modifier = Modifier.size(58.dp)
                ) {
                    IconButton(onClick = { onToggleSpeaker(!call.speakerEnabled) }, modifier = Modifier.testTag("speaker_call_button")) {
                        Icon(
                            imageVector = Icons.Filled.VolumeUp,
                            contentDescription = "Speaker",
                            tint = if (call.speakerEnabled) DeepHeroEmerald else Color.White
                        )
                    }
                }
            }
        }
    }
}
