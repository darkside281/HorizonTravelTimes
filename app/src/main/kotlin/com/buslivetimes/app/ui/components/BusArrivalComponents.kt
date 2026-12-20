package com.buslivetimes.app.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.buslivetimes.app.data.BusArrival
import com.buslivetimes.app.data.BusStatus
import com.buslivetimes.app.ui.theme.TransitTheme
import java.util.Calendar
import java.util.Locale

@Composable
fun LivePulseDot(
    color: Color,
    modifier: Modifier = Modifier,
    sizeDp: Int = 8
) {
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(900),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )
    Box(
        modifier = modifier
            .size(sizeDp.dp)
            .alpha(pulseAlpha)
            .clip(CircleShape)
            .background(color)
    )
}

@Composable
fun RouteBadge(
    routeNumber: String,
    routeColor: Color,
    darkBadgeBg: Color,
    status: BusStatus,
    modifier: Modifier = Modifier,
    pillShape: Boolean = false
) {
    val labelLower = routeNumber.lowercase()
    val backgroundColor = when {
        status == BusStatus.SLIGHT_DELAY -> Color(0xFFD97706)
        labelLower.contains("elizabeth") -> Color(0xFF6950A1)
        labelLower.contains("southeastern") -> Color(0xFF003688)
        labelLower.contains("thameslink") -> Color(0xFFEC4899)
        labelLower.contains("southern") -> Color(0xFF00782A)
        labelLower.contains("bakerloo") -> Color(0xFFB36305)
        labelLower.contains("central") -> Color(0xFFE32017)
        labelLower.contains("circle") -> Color(0xFFFFD300)
        labelLower.contains("district") -> Color(0xFF00782A)
        labelLower.contains("hammersmith") -> Color(0xFFF3A9BB)
        labelLower.contains("jubilee") -> Color(0xFFA0A5A9)
        labelLower.contains("metropolitan") -> Color(0xFF9B0056)
        labelLower.contains("northern") -> Color(0xFF1F2937)
        labelLower.contains("piccadilly") -> Color(0xFF003688)
        labelLower.contains("victoria") -> Color(0xFF0098D4)
        labelLower.contains("waterloo") -> Color(0xFF95CDBA)
        labelLower.contains("overground") -> Color(0xFFEF7B10)
        labelLower.contains("dlr") -> Color(0xFF00A4A7)
        labelLower.contains("tram") -> Color(0xFF84B817)
        else -> Color(0xFFDC241F) // Official London Bus Red
    }
    val textColor = when {
        labelLower.contains("circle") || labelLower.contains("hammersmith") || labelLower.contains("waterloo") ->
            Color(0xFF111827)
        else -> Color.White
    }
    val shape = RoundedCornerShape(8.dp)

    Box(
        modifier = modifier
            .height(34.dp)
            .clip(shape)
            .background(backgroundColor)
            .padding(horizontal = if (routeNumber.length <= 4) 11.dp else 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = routeNumber,
            color = textColor,
            fontSize = if (routeNumber.length <= 4) 15.sp else 13.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.2.sp
        )
    }
}

@Composable
fun StatusPill(
    status: BusStatus,
    modifier: Modifier = Modifier
) {
    val colors = TransitTheme.colors
    val isDelay = status == BusStatus.SLIGHT_DELAY
    val bg = if (isDelay) colors.delayWarningContainer else colors.livePositiveContainer
    val fg = if (isDelay) colors.delayWarning else colors.livePositive

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = status.label,
            color = fg,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.6.sp
        )
    }
}

/**
 * Concept A-inspired arrival card used inside the Map Explorer bottom sheet.
 * Includes crowding badge, accessibility icon, live dot, and dual ETA + clock time.
 */
@Composable
fun MapArrivalCard(
    arrival: BusArrival,
    isTracked: Boolean,
    followingEtaMinutes: List<Int> = emptyList(),
    walkMinutes: Int? = null,
    showLeaveNow: Boolean = false,
    showLiveScheduledBadge: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TransitTheme.colors
    val accentColor = if (arrival.status == BusStatus.SLIGHT_DELAY) {
        colors.delayWarning
    } else {
        colors.livePositive
    }
    val borderColor = if (isTracked) accentColor else colors.cardBorder
    val leaveInMinutes = if (showLeaveNow && walkMinutes != null) {
        arrival.etaMinutes - walkMinutes
    } else {
        null
    }
    val leaveText = when {
        leaveInMinutes == null -> null
        leaveInMinutes >= 2 -> "Leave in ${leaveInMinutes}m"
        leaveInMinutes in 0..1 -> "Leave now"
        else -> "Likely missed"
    }
    val liveLabel = if (arrival.isLiveGps) "LIVE" else "SCHED"
    val accessibilitySummary = buildString {
        append("${arrival.routeName} to ${arrival.destination}, ")
        append(if (arrival.isDue) "due now" else "in ${arrival.etaMinutes} minutes")
        if (showLiveScheduledBadge) append(if (arrival.isLiveGps) ", live" else ", scheduled")
        if (leaveText != null) append(", $leaveText")
        if (followingEtaMinutes.isNotEmpty()) {
            append(", then ${followingEtaMinutes.take(3).joinToString(", ")} minutes")
        }
        if (arrival.isWheelchairAccessible) append(", wheelchair accessible")
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = accessibilitySummary
            }
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = colors.cardSurface,
        border = BorderStroke(if (isTracked) 1.5.dp else 1.dp, borderColor),
        shadowElevation = if (colors.isDark) 0.dp else 2.dp
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RouteBadge(
                    routeNumber = arrival.routeNumber,
                    routeColor = arrival.routeColor,
                    darkBadgeBg = arrival.darkBadgeBg,
                    status = arrival.status,
                    pillShape = true
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = arrival.destination,
                        color = colors.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = colors.cardElevated,
                            border = BorderStroke(0.5.dp, colors.cardBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (arrival.isTrain) TransitIcons.ClockBoard else TransitIcons.Bus,
                                    contentDescription = arrival.routeName,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = when {
                                        arrival.isTrain && arrival.bay.startsWith("Platform") -> arrival.bay
                                        arrival.isTrain -> arrival.routeName
                                        arrival.vehicleId.isNotBlank() -> arrival.vehicleId
                                        else -> arrival.routeName
                                    },
                                    color = colors.textSecondary,
                                    fontSize = 10.sp
                                )
                            }
                        }
                        if (showLiveScheduledBadge) {
                            Spacer(modifier = Modifier.width(6.dp))
                            val liveBg = if (arrival.isLiveGps) {
                                colors.livePositiveContainer
                            } else {
                                colors.delayWarningContainer
                            }
                            val liveFg = if (arrival.isLiveGps) {
                                colors.livePositive
                            } else {
                                colors.delayWarning
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(liveBg)
                                    .padding(horizontal = 5.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = liveLabel,
                                    color = liveFg,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.4.sp
                                )
                            }
                        }
                        if (isTracked) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "• Tracking",
                                color = accentColor,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    if (leaveText != null && leaveInMinutes != null) {
                        Spacer(modifier = Modifier.height(4.dp))
                        val leaveBg = when {
                            leaveInMinutes >= 2 -> colors.cardElevated
                            leaveInMinutes in 0..1 -> colors.delayWarningContainer
                            else -> Color(0x28EF4444)
                        }
                        val leaveFg = when {
                            leaveInMinutes >= 2 -> colors.livePositive
                            leaveInMinutes in 0..1 -> colors.delayWarning
                            else -> Color(0xFFEF4444)
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(leaveBg)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = leaveText,
                                color = leaveFg,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (arrival.isLiveGps) {
                            LivePulseDot(color = accentColor, sizeDp = 7)
                            Spacer(modifier = Modifier.width(5.dp))
                        }
                        Text(
                            text = arrival.etaLabel,
                            color = if (arrival.isDue || colors.isDark) accentColor else colors.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (followingEtaMinutes.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "then ${followingEtaMinutes.take(3).joinToString(", ")} min",
                            color = colors.textSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    } else {
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = formatClockArrival(arrival.etaSeconds),
                                color = colors.textSecondary,
                                fontSize = 11.sp
                            )
                            if (arrival.isWheelchairAccessible) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = TransitIcons.Wheelchair,
                                    contentDescription = "Wheelchair accessible",
                                    tint = if (colors.isDark) colors.textSecondary else arrival.routeColor,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Concept C-inspired live departure board card with tabular countdowns,
 * horizontal proximity progress bar, and bookmark toggle.
 */
@Composable
fun DepartureBoardCard(
    arrival: BusArrival,
    isSaved: Boolean,
    isTracked: Boolean,
    onToggleSave: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TransitTheme.colors
    val isDelay = arrival.status == BusStatus.SLIGHT_DELAY
    val accentColor = if (isDelay) colors.delayWarning else colors.livePositive

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = colors.cardSurface,
        border = BorderStroke(if (isTracked) 1.5.dp else 1.dp, if (isTracked) accentColor else colors.cardBorder),
        shadowElevation = if (colors.isDark) 0.dp else 1.dp
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RouteBadge(
                    routeNumber = arrival.routeNumber,
                    routeColor = arrival.routeColor,
                    darkBadgeBg = arrival.darkBadgeBg,
                    status = arrival.status
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = arrival.destination,
                        color = colors.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${arrival.bay} • ${if (arrival.isLiveGps) "Live GPS" else "Scheduled"} • ${arrival.stopsAway} stop${if (arrival.stopsAway == 1) "" else "s"} away",
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onToggleSave,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = if (isSaved) TransitIcons.BookmarkFilled else TransitIcons.BookmarkOutline,
                        contentDescription = if (isSaved) "Remove bookmark" else "Save bus",
                        tint = if (isSaved) accentColor else colors.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Column(horizontalAlignment = Alignment.End) {
                    if (arrival.isDue) {
                        Text(
                            text = "DUE",
                            color = accentColor,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp
                        )
                    } else {
                        Text(
                            text = "${arrival.etaMinutes}",
                            color = accentColor,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 24.sp
                        )
                        Text(
                            text = "MIN",
                            color = accentColor,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(6.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(colors.trackBackground)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(arrival.progressFraction)
                            .height(6.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(accentColor)
                    )
                    if (isTracked) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(arrival.progressFraction)
                                .height(6.dp),
                            contentAlignment = Alignment.CenterEnd
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(accentColor)
                            )
                        }
                    }
                }
                StatusPill(status = arrival.status)
            }
        }
    }
}

fun formatClockArrival(etaSeconds: Int): String {
    val cal = Calendar.getInstance()
    cal.add(Calendar.SECOND, etaSeconds.coerceAtLeast(0))
    val hour = cal.get(Calendar.HOUR_OF_DAY)
    val minute = cal.get(Calendar.MINUTE)
    return String.format(Locale.getDefault(), "%02d:%02d", hour, minute)
}
