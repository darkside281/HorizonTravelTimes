package com.buslivetimes.app.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.buslivetimes.app.data.BusArrival
import com.buslivetimes.app.data.BusArrivalAlertManager
import com.buslivetimes.app.data.BusStatus
import com.buslivetimes.app.data.BustimesVehicle
import com.buslivetimes.app.data.MapPoint
import com.buslivetimes.app.data.RouteStop
import com.buslivetimes.app.ui.components.LivePulseDot
import com.buslivetimes.app.ui.components.RouteBadge
import com.buslivetimes.app.ui.components.StatusPill
import com.buslivetimes.app.ui.components.TransitIcons
import com.buslivetimes.app.ui.components.UpcomingStopsDialog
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
    bustimesVehicle: BustimesVehicle? = null,
    nextBusGapMinutes: Int? = null,
    onToggleDarkMode: () -> Unit,
    onToggleSave: () -> Unit,
    onToggleTrack: () -> Unit,
    onManualRefresh: () -> Unit = {},
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TransitTheme.colors
    val context = LocalContext.current
    val isDelay = arrival.status == BusStatus.SLIGHT_DELAY
    val accentColor = if (isDelay) colors.delayWarning else colors.livePositive
    var alertMinutes by remember(arrival.id) {
        mutableStateOf(
            BusArrivalAlertManager.activeAlert?.takeIf { it.arrivalId == arrival.id }?.targetMinutes
        )
    }
    var showCallingStopsPopup by remember { mutableStateOf(false) }
    var showLiveTimelinePopup by remember { mutableStateOf(false) }

    if (showLiveTimelinePopup) {
        LiveRouteTimelineDialog(
            arrival = arrival,
            onDismiss = { showLiveTimelinePopup = false }
        )
    }

    if (showCallingStopsPopup) {
        UpcomingStopsDialog(
            stop = RouteStop(
                id = arrival.stopId,
                name = arrival.stopName,
                bay = arrival.bay,
                position = MapPoint(0.5f, 0.5f),
                servingRoutes = listOf(arrival.routeId),
                isTrainStation = arrival.isTrain
            ),
            preferredDirection = arrival.direction.takeIf { it.isNotBlank() },
            destinationHint = arrival.destination.takeIf { it.isNotBlank() },
            rttServiceIdentity = arrival.vehicleId.takeIf {
                arrival.id.startsWith("rtt_") || arrival.id.startsWith("nr_")
            },
            onDismiss = { showCallingStopsPopup = false }
        )
    }
    var pendingAlertMinutes by remember { mutableStateOf<Int?>(null) }
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val mins = pendingAlertMinutes
        pendingAlertMinutes = null
        if (granted && mins != null) {
            BusArrivalAlertManager.scheduleAlert(context, arrival, mins)
            alertMinutes = mins
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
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
                    text = listOf(arrival.routeName, arrival.bay)
                        .flatMap { it.split("•") }
                        .map { it.trim() }
                        .filter { it.isNotBlank() }
                        .distinct()
                        .joinToString(" • "),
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
                    if (arrival.isDue) {
                        Text(
                            text = "DUE",
                            color = accentColor,
                            fontSize = 54.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 56.sp
                        )
                    } else {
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
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(status = arrival.status)
                    // Real Early / On-Time / Late badge from bustimes.org delaySeconds
                    val delaySec = bustimesVehicle?.delaySeconds
                    if (delaySec != null) {
                        val (delayLabel, delayColor) = when {
                            delaySec <= -60 -> "${(-delaySec / 60)}m Early" to Color(0xFF38BDF8)
                            delaySec >= 60 -> "+${delaySec / 60}m Late" to colors.delayWarning
                            else -> "On Time" to colors.livePositive
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = delayColor.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, delayColor.copy(alpha = 0.55f))
                        ) {
                            Text(
                                text = delayLabel,
                                color = delayColor,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                            )
                        }
                    }
                    // Live headway & bunching badge (only flag bunching on buses, not multi-platform trains)
                    if (nextBusGapMinutes != null && (!arrival.isTrain || nextBusGapMinutes > 0)) {
                        val isBunched = !arrival.isTrain && nextBusGapMinutes <= 2
                        val gapColor = if (isBunched) colors.delayWarning else colors.textSecondary
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (isBunched) colors.delayWarning.copy(alpha = 0.15f) else colors.cardElevated,
                            border = BorderStroke(1.dp, if (isBunched) colors.delayWarning else colors.cardBorder)
                        ) {
                            Text(
                                text = if (isBunched) "Bunched (${nextBusGapMinutes}m gap)" else "Next in ${nextBusGapMinutes}m",
                                color = gapColor,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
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
                        "Refreshing live data…"
                    } else {
                        "Updated ${lastUpdatedSecondsAgo}s ago • Auto-refresh 15s"
                    },
                    color = colors.textSecondary.copy(alpha = 0.78f),
                    fontSize = 11.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                val detailSource = when {
                    arrival.id.startsWith("nr_") -> "Rail Data"
                    arrival.id.startsWith("rtt_") -> "RTT"
                    arrival.id.startsWith("bt_") -> "bustimes"
                    arrival.id.startsWith("osm_") -> "OSM"
                    else -> "TfL"
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = colors.cardElevated,
                        border = BorderStroke(1.dp, colors.cardBorder)
                    ) {
                        Text(
                            text = "Source: $detailSource",
                            color = colors.textSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }
                    if (arrival.originName.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = colors.cardElevated,
                            border = BorderStroke(1.dp, colors.cardBorder)
                        ) {
                            Text(
                                text = "From ${arrival.originName}",
                                color = colors.textSecondary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
                if (arrival.futureDelay || arrival.futureCancellation || arrival.isReverseFormation) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (arrival.futureCancellation) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color(0x33EF4444),
                                border = BorderStroke(1.dp, Color(0x66EF4444))
                            ) {
                                Text(
                                    text = "Part-cancelled ahead",
                                    color = Color(0xFFFCA5A5),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        } else if (arrival.futureDelay) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = colors.delayWarningContainer,
                                border = BorderStroke(1.dp, colors.delayWarning.copy(alpha = 0.5f))
                            ) {
                                Text(
                                    text = "Delay ahead",
                                    color = colors.delayWarning,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                        if (arrival.isReverseFormation) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = colors.cardElevated,
                                border = BorderStroke(1.dp, colors.cardBorder)
                            ) {
                                Text(
                                    text = "Reverse order",
                                    color = colors.textSecondary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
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
                                    imageVector = if (arrival.isTrain) TransitIcons.ClockBoard else TransitIcons.Bus,
                                    contentDescription = if (arrival.isTrain) "Train location" else "Bus location",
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

        // Real vehicle & accessibility details (replaces placeholder seat occupancy bar)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = colors.cardSurface,
            border = BorderStroke(1.dp, colors.cardBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (arrival.isTrain) TransitIcons.ClockBoard else TransitIcons.Bus,
                        contentDescription = if (arrival.isTrain) "Train details" else "Vehicle details",
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = when {
                                arrival.isTrain && arrival.bay.isNotBlank() -> "${arrival.routeNumber} • ${arrival.bay}"
                                arrival.isTrain -> "${arrival.routeNumber} train service"
                                arrival.vehicleId.isNotBlank() -> "Vehicle ${arrival.vehicleId}"
                                else -> arrival.routeName
                            },
                            color = colors.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        val extraDetails = buildList {
                            bustimesVehicle?.operatorName?.takeIf { it.isNotBlank() }?.let { add(it) }
                            bustimesVehicle?.vehicleType?.takeIf { it.isNotBlank() }?.let { add(it) }
                            add(if (arrival.isLiveGps) "Live GPS feed" else "Scheduled timetable")
                        }.joinToString(" • ")
                        Text(
                            text = extraDetails,
                            color = colors.textSecondary,
                            fontSize = 11.sp
                        )
                    }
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

        Spacer(modifier = Modifier.height(12.dp))

        // Arrival alert chips ("Notify me when X min away")
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = colors.cardSurface,
            border = BorderStroke(1.dp, colors.cardBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (alertMinutes != null) "Alert set (${alertMinutes}m)" else "Notify me",
                    color = if (alertMinutes != null) accentColor else colors.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(2, 3, 5).forEach { mins ->
                        val active = alertMinutes == mins
                        val enabled = arrival.etaSeconds > mins * 45
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable(enabled = enabled || active) {
                                    if (active) {
                                        BusArrivalAlertManager.cancelAlert()
                                        alertMinutes = null
                                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        !BusArrivalAlertManager.hasNotificationPermission(context)
                                    ) {
                                        pendingAlertMinutes = mins
                                        notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        BusArrivalAlertManager.scheduleAlert(context, arrival, mins)
                                        alertMinutes = mins
                                    }
                                },
                            shape = RoundedCornerShape(999.dp),
                            color = if (active) colors.chipSelectedBg else colors.cardElevated,
                            border = BorderStroke(
                                1.dp,
                                if (active) accentColor else colors.cardBorder
                            )
                        ) {
                            Text(
                                text = if (active) "${mins}m ✓" else "${mins}m",
                                color = when {
                                    active -> accentColor
                                    enabled -> colors.textPrimary
                                    else -> colors.textSecondary.copy(alpha = 0.45f)
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Coach Formation Strip (real carriage count from Realtime Trains)
        if (arrival.isTrain && arrival.coachCount > 0) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = colors.cardSurface,
                border = BorderStroke(1.dp, colors.cardBorder)
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "TRAIN FORMATION",
                            color = colors.textSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp
                        )
                        Text(
                            text = "${arrival.coachCount} coaches",
                            color = accentColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    val coachesToDraw = arrival.coachLoadings.take(12)
                    val hasLoadingData = coachesToDraw.any { it.loadingPercent != null }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        if (coachesToDraw.isNotEmpty()) {
                            coachesToDraw.forEach { coach ->
                                val bg = when {
                                    coach.loadingPercent == null -> Color(0xFF003688)
                                    coach.loadingPercent >= 80 -> Color(0xFFDC2626)
                                    coach.loadingPercent >= 50 -> Color(0xFFD97706)
                                    else -> Color(0xFF059669)
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(24.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(bg),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (coach.isFirstClass) "${coach.number}★" else coach.number,
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }
                        } else {
                            for (c in 1..arrival.coachCount.coerceAtMost(12)) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(22.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(Color(0xFF003688)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "$c",
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                    if (hasLoadingData || coachesToDraw.any { it.isFirstClass }) {
                        Spacer(modifier = Modifier.height(6.dp))
                        val legend = buildList {
                            if (hasLoadingData) add("Green Quiet • Amber Busy • Red Full")
                            if (coachesToDraw.any { it.isFirstClass }) add("★ First Class")
                        }.joinToString("  •  ")
                        Text(
                            text = legend,
                            color = colors.textSecondary,
                            fontSize = 10.sp
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        // Live Route Timeline (Google Maps-style vertical stop list with moving vehicle icon)
        // Works for ALL TfL buses/rail AND National Rail (Rail Data Marketplace & Realtime Trains)!
        val supportsLiveTimeline = !arrival.id.startsWith("bt_")
        if (supportsLiveTimeline) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { showLiveTimelinePopup = true },
                shape = RoundedCornerShape(14.dp),
                color = colors.cardElevated,
                border = BorderStroke(1.dp, colors.cardBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (arrival.isTrain) "Live train timeline" else "Live bus timeline",
                        color = colors.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "→",
                        color = colors.livePositive,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        // View calling stops / timetable popup (works for both trains and buses)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable { showCallingStopsPopup = true },
            shape = RoundedCornerShape(14.dp),
            color = colors.chipSelectedBg,
            border = BorderStroke(1.dp, colors.chipSelectedBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (arrival.isTrain) "View calling stops" else "View upcoming stops & timetable",
                    color = colors.chipSelectedText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "→",
                    color = colors.chipSelectedText,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Primary Track CTA (glowing mint in dark mode, electric blue in light mode)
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
                    text = when {
                        isTracked -> "Tracking Live on Map"
                        arrival.isTrain -> "Track Train"
                        else -> "Track Bus"
                    },
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
