package com.buslivetimes.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.buslivetimes.app.data.BusArrival
import com.buslivetimes.app.data.BusStatus
import com.buslivetimes.app.ui.components.LivePulseDot
import com.buslivetimes.app.ui.components.RouteBadge
import com.buslivetimes.app.ui.components.StatusPill
import com.buslivetimes.app.ui.components.TransitIcons
import com.buslivetimes.app.ui.components.formatClockArrival
import com.buslivetimes.app.ui.theme.TransitTheme

/**
 * Concept C-inspired Live Bus Detail screen with hero countdown,
 * route stop progress strip, occupancy meter, and "Track Bus" action.
 */
@Composable
fun BusDetailScreen(
    arrival: BusArrival,
    isSaved: Boolean,
    isTracked: Boolean,
    isDarkMode: Boolean,
    isRefreshing: Boolean = false,
    lastUpdatedSecondsAgo: Int = 0,
    onToggleDarkMode: () -> Unit,
    onToggleSave: () -> Unit,
    onToggleTrack: () -> Unit,
    onManualRefresh: () -> Unit = {},
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TransitTheme.colors
    val isDelay = arrival.status == BusStatus.SLIGHT_DELAY
    val accentColor = if (isDelay) colors.delayWarning else colors.livePositive

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 12.dp)
    ) {
        // Top bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
                Icon(
                    imageVector = TransitIcons.ArrowBack,
                    contentDescription = "Back",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            RouteBadge(
                routeNumber = arrival.routeNumber,
                routeColor = arrival.routeColor,
                darkBadgeBg = arrival.darkBadgeBg,
                status = arrival.status
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = arrival.destination,
                    color = colors.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${arrival.routeName} • ${arrival.bay}",
                    color = colors.textSecondary,
                    fontSize = 12.sp
                )
            }
            IconButton(onClick = onManualRefresh, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = TransitIcons.Refresh,
                    contentDescription = "Refresh live bus time",
                    tint = if (isRefreshing) accentColor else colors.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(onClick = onToggleDarkMode, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = if (isDarkMode) TransitIcons.Sun else TransitIcons.Moon,
                    contentDescription = "Toggle theme",
                    tint = if (isDarkMode) colors.delayWarning else colors.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(onClick = onToggleSave, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = if (isSaved) TransitIcons.BookmarkFilled else TransitIcons.BookmarkOutline,
                    contentDescription = "Save bus",
                    tint = if (isSaved) accentColor else colors.textSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Hero countdown card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = colors.cardSurface,
            border = BorderStroke(1.dp, colors.cardBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 26.dp, horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = "${arrival.etaMinutes}",
                        color = accentColor,
                        fontSize = 62.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 62.sp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "MIN",
                        color = accentColor,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(bottom = 10.dp)
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))
                val remMin = arrival.etaSeconds / 60
                val remSec = arrival.etaSeconds % 60
                Text(
                    text = if (arrival.etaSeconds <= 0) "Due now" else "%dm %02ds".format(remMin, remSec),
                    color = colors.textSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )

                Spacer(modifier = Modifier.height(8.dp))
                StatusPill(status = arrival.status)
                Spacer(modifier = Modifier.height(14.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    LivePulseDot(color = accentColor, sizeDp = 8)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${arrival.currentStopLabel}  •  Due ${formatClockArrival(arrival.etaSeconds)}",
                        color = colors.textSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (isRefreshing) {
                        "Refreshing live TfL data…"
                    } else {
                        "Updated ${lastUpdatedSecondsAgo}s ago • Auto-refresh 15s"
                    },
                    color = colors.textSecondary.copy(alpha = 0.78f),
                    fontSize = 11.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Horizontal stop progress strip
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = colors.cardSurface,
            border = BorderStroke(1.dp, colors.cardBorder)
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 18.dp)) {
                Text(
                    text = "LIVE ROUTE PROGRESS",
                    color = colors.textSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.9.sp
                )
                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    arrival.stopSequence.forEachIndexed { index, _ ->
                        val isPassed = index <= arrival.activeStopIndex
                        val isLast = index == arrival.stopSequence.lastIndex
                        val isCurrent = index == arrival.activeStopIndex

                        Box(
                            modifier = Modifier
                                .size(if (isCurrent) 24.dp else 12.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        isCurrent -> accentColor.copy(alpha = 0.22f)
                                        isPassed -> accentColor
                                        isLast -> accentColor
                                        else -> colors.trackBackground
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isCurrent) {
                                Icon(
                                    imageVector = TransitIcons.Bus,
                                    contentDescription = "Bus location",
                                    tint = accentColor,
                                    modifier = Modifier.size(15.dp)
                                )
                            } else if (isLast) {
                                Box(
                                    modifier = Modifier
                                        .size(5.dp)
                                        .clip(CircleShape)
                                        .background(if (colors.isDark) Color(0xFF0B0F14) else Color.White)
                                )
                            }
                        }

                        if (!isLast) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(3.dp)
                                    .background(
                                        if (index < arrival.activeStopIndex) accentColor
                                        else colors.trackBackground
                                    )
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    arrival.stopSequence.forEachIndexed { index, stopName ->
                        val isHighlighted = index == arrival.activeStopIndex || index == arrival.stopSequence.lastIndex
                        Text(
                            text = stopName,
                            color = if (isHighlighted) colors.textPrimary else colors.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = if (isHighlighted) FontWeight.SemiBold else FontWeight.Normal,
                            textAlign = when (index) {
                                0 -> TextAlign.Start
                                arrival.stopSequence.lastIndex -> TextAlign.End
                                else -> TextAlign.Center
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Segmented occupancy meter + accessibility info
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = colors.cardSurface,
            border = BorderStroke(1.dp, colors.cardBorder)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    repeat(arrival.occupancy.totalSegments) { idx ->
                        val filled = idx < arrival.occupancy.filledSegments
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(8.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    if (filled) accentColor.copy(alpha = 0.85f)
                                    else colors.trackBackground
                                )
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = TransitIcons.People,
                            contentDescription = "Occupancy",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = arrival.occupancy.label,
                            color = colors.textSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    if (arrival.isWheelchairAccessible) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = TransitIcons.Wheelchair,
                                contentDescription = "Wheelchair accessible",
                                tint = accentColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Step-free",
                                color = colors.textSecondary,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        // Primary Track Bus CTA (glowing mint in dark mode, electric blue in light mode)
        Button(
            onClick = onToggleTrack,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (isTracked) colors.cardSurface else colors.accentCta,
                contentColor = if (isTracked) accentColor else colors.onAccentCta
            ),
            border = if (isTracked) BorderStroke(1.5.dp, accentColor) else null
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isTracked) {
                    LivePulseDot(color = accentColor, sizeDp = 8)
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = if (isTracked) "Tracking Live on Map" else "Track Bus",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
