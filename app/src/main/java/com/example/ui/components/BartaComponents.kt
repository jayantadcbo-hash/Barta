package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalBartaColors
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

fun parseHexColor(hex: String?, fallback: Color = Color(0xFF0B6E4F)): Color {
    if (hex.isNullOrBlank()) return fallback
    return runCatching {
        Color(android.graphics.Color.parseColor(hex))
    }.getOrElse { fallback }
}

fun formatRelativeTime(timestamp: Timestamp?): String {
    if (timestamp == null) return ""
    val date = timestamp.toDate()
    val now = Calendar.getInstance()
    val target = Calendar.getInstance().apply { time = date }
    return when {
        now.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
            now.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR) ->
            SimpleDateFormat("h:mm a", Locale.getDefault()).format(date)
        now.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
            now.get(Calendar.DAY_OF_YEAR) - target.get(Calendar.DAY_OF_YEAR) == 1 -> "Yesterday"
        else -> SimpleDateFormat("MMM d", Locale.getDefault()).format(date)
    }
}

fun formatClockTime(timestamp: Timestamp?): String {
    if (timestamp == null) return ""
    return SimpleDateFormat("h:mm a", Locale.getDefault()).format(timestamp.toDate())
}

fun formatDuration(seconds: Long): String {
    val safe = seconds.coerceAtLeast(0L)
    val mins = safe / 60
    val secs = safe % 60
    return String.format(Locale.getDefault(), "%02d:%02d", mins, secs)
}

@Composable
fun BartaAvatar(
    name: String,
    colorHex: String,
    size: Dp = 50.dp,
    showOnlineDot: Boolean = false,
    isGroup: Boolean = false,
    isSelf: Boolean = false,
    hasUnseenStatus: Boolean = false,
    hasSeenStatus: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val baseColor = parseHexColor(colorHex)
    val initials = name.trim()
        .split(Regex("\\s+"))
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.first().uppercase() }
        .ifEmpty { "B" }

    val ringColor = when {
        hasUnseenStatus -> MaterialTheme.colorScheme.secondary
        hasSeenStatus -> MaterialTheme.colorScheme.outlineVariant
        else -> Color.Transparent
    }
    val ringPadding = if (hasUnseenStatus || hasSeenStatus) 3.dp else 0.dp

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (hasUnseenStatus || hasSeenStatus) {
                        Modifier
                            .border(2.5.dp, ringColor, CircleShape)
                            .padding(ringPadding)
                    } else Modifier
                )
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        listOf(
                            baseColor.copy(alpha = 0.88f),
                            baseColor
                        )
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            when {
                isSelf -> Icon(
                    imageVector = Icons.Outlined.Bookmark,
                    contentDescription = name,
                    tint = Color.White,
                    modifier = Modifier.size(size * 0.44f)
                )
                isGroup -> Icon(
                    imageVector = Icons.Filled.Group,
                    contentDescription = name,
                    tint = Color.White,
                    modifier = Modifier.size(size * 0.46f)
                )
                initials.isBlank() -> Icon(
                    imageVector = Icons.Filled.Person,
                    contentDescription = name,
                    tint = Color.White,
                    modifier = Modifier.size(size * 0.46f)
                )
                else -> Text(
                    text = initials,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = (size.value * 0.34f).sp
                )
            }
        }

        if (showOnlineDot) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size((size.value * 0.27f).dp.coerceAtLeast(11.dp))
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(LocalBartaColors.current.onlineDot)
            )
        }
    }
}

@Composable
fun EncryptionBannerPill(
    text: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(13.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

@Composable
fun ChatWallpaperCanvas(modifier: Modifier = Modifier) {
    val dotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.055f)
    val arcColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.045f)
    Canvas(modifier = modifier.fillMaxSize()) {
        val step = 34.dp.toPx()
        var y = 0f
        var row = 0
        while (y < size.height + step) {
            var x = if (row % 2 == 0) 0f else step / 2f
            while (x < size.width + step) {
                drawCircle(color = dotColor, radius = 2.dp.toPx(), center = Offset(x, y))
                if ((row + (x / step).toInt()) % 5 == 0) {
                    drawCircle(
                        color = arcColor,
                        radius = 11.dp.toPx(),
                        center = Offset(x, y),
                        style = Stroke(width = 1.dp.toPx())
                    )
                }
                x += step
            }
            y += step
            row++
        }
    }
}

@Composable
fun PairingQrCanvas(
    code: String,
    modifier: Modifier = Modifier,
) {
    val fg = MaterialTheme.colorScheme.onSurface
    val accent = MaterialTheme.colorScheme.primary
    val bg = Color.White

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = bg,
        tonalElevation = 2.dp,
        shadowElevation = 2.dp
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            val grid = 15
            val cell = size.minDimension / grid
            val hashBytes = (code.ifBlank { "BARTA-QR" } + "SEC").toByteArray()

            // Finder squares
            fun drawFinder(col: Int, row: Int) {
                val x = col * cell
                val y = row * cell
                drawRoundRect(
                    color = accent,
                    topLeft = Offset(x, y),
                    size = Size(cell * 4, cell * 4),
                    cornerRadius = CornerRadius(cell * 0.6f, cell * 0.6f),
                    style = Stroke(width = cell * 0.65f)
                )
                drawRoundRect(
                    color = accent,
                    topLeft = Offset(x + cell * 1.15f, y + cell * 1.15f),
                    size = Size(cell * 1.7f, cell * 1.7f),
                    cornerRadius = CornerRadius(cell * 0.3f, cell * 0.3f)
                )
            }

            drawFinder(0, 0)
            drawFinder(grid - 4, 0)
            drawFinder(0, grid - 4)

            for (r in 0 until grid) {
                for (c in 0 until grid) {
                    val inTopLeft = r < 5 && c < 5
                    val inTopRight = r < 5 && c >= grid - 5
                    val inBottomLeft = r >= grid - 5 && c < 5
                    if (inTopLeft || inTopRight || inBottomLeft) continue

                    val idx = (r * grid + c)
                    val seed = hashBytes[idx % hashBytes.size].toInt() and 0xFF
                    val active = ((seed + r * 7 + c * 13) % 3) != 0
                    if (active) {
                        val drawColor = if ((r + c) % 5 == 0) accent else fg
                        drawRoundRect(
                            color = drawColor,
                            topLeft = Offset(c * cell + cell * 0.1f, r * cell + cell * 0.1f),
                            size = Size(cell * 0.8f, cell * 0.8f),
                            cornerRadius = CornerRadius(cell * 0.22f, cell * 0.22f)
                        )
                    }
                }
            }
        }
    }
}
