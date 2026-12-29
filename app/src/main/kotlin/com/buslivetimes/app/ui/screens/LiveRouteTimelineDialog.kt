package com.buslivetimes.app.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import android.location.Location
import com.buslivetimes.app.data.AppPreferences
import com.buslivetimes.app.data.BusArrival
import com.buslivetimes.app.data.BustimesClient
import com.buslivetimes.app.data.BustimesVehicle
import com.buslivetimes.app.data.NationalRailClient
import com.buslivetimes.app.data.OrderedRouteStop
import com.buslivetimes.app.data.RealtimeTrainsClient
import com.buslivetimes.app.data.TflTransitClient
import com.buslivetimes.app.data.VehicleLiveFix
import com.buslivetimes.app.ui.components.TransitIcons
import com.buslivetimes.app.ui.theme.TransitTheme
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun LiveRouteTimelineDialog(
    arrival: BusArrival,
    onDismiss: () -> Unit
) {
    val colors = TransitTheme.colors
    val context = LocalContext.current
    val isNationalRail = arrival.id.startsWith("nr_") || arrival.id.startsWith("rtt_")
    var isLoading by remember { mutableStateOf(true) }
    var orderedStops by remember { mutableStateOf<List<OrderedRouteStop>>(emptyList()) }
    var nrDetails by remember { mutableStateOf<NationalRailClient.ServiceTimelineDetails?>(null) }
    var liveFix by remember { mutableStateOf<VehicleLiveFix?>(null) }
    var liveGps by remember { mutableStateOf<BustimesVehicle?>(null) }
    var hidePreviousStops by remember { mutableStateOf(false) }
    var lastPollAgoSec by remember { mutableStateOf(0) }
    var activeJourneyTarget by remember { mutableStateOf<OrderedRouteStop?>(null) }

    val lineColor = remember(arrival.isTrain, arrival.routeColor) {
        if (arrival.isTrain) arrival.routeColor else Color(0xFFDC241F)
    }

    // Load full stop sequence (National Rail uses Rail Data Marketplace / RTT calling points; TfL uses Route/Sequence)
    LaunchedEffect(arrival.id, arrival.routeNumber, arrival.direction, arrival.stopId) {
        isLoading = true
        orderedStops = when {
            arrival.id.startsWith("nr_") -> {
                val token = AppPreferences.getNrServiceDetailsKey(context)
                    .ifBlank { AppPreferences.getNationalRailToken(context) }
                val details = NationalRailClient.fetchServiceTimelineDetails(
                    serviceId = arrival.vehicleId,
                    apiToken = token,
                    boardingStationName = arrival.stopName
                )
                nrDetails = details
                details.stops
            }
            arrival.id.startsWith("rtt_") -> {
                val token = AppPreferences.getRttUsername(context)
                if (token.isNotBlank() && arrival.vehicleId.isNotBlank()) {
                    RealtimeTrainsClient.fetchServiceStops(
                        serviceIdentity = arrival.vehicleId,
                        refreshToken = token,
                        fromStationName = arrival.stopName,
                        includePrevious = true
                    )
                } else emptyList()
            }
            else -> {
                val primaryDir = arrival.direction.ifBlank { "inbound" }
                val altDir = if (primaryDir.equals("inbound", ignoreCase = true)) "outbound" else "inbound"
                var seq = TflTransitClient.fetchRouteSequence(arrival.routeNumber, primaryDir)
                val foundInPrimary = seq?.orderedStops?.any {
                    it.naptanId.equals(arrival.stopId, ignoreCase = true)
                } == true
                if (!foundInPrimary) {
                    val altSeq = TflTransitClient.fetchRouteSequence(arrival.routeNumber, altDir)
                    if (altSeq?.orderedStops?.any { it.naptanId.equals(arrival.stopId, ignoreCase = true) } == true) {
                        seq = altSeq
                    }
                }
                seq?.orderedStops.orEmpty()
            }
        }
        isLoading = false
    }

    // Refresh live position every 15s (TfL + bustimes.org for buses/TfL; 1s local clock tick for National Rail)
    LaunchedEffect(arrival.id, arrival.routeNumber, arrival.vehicleId, arrival.stopId) {
        while (true) {
            if (!isNationalRail && arrival.vehicleId.isNotBlank()) {
                val fix = TflTransitClient.fetchVehicleNextStop(
                    lineId = arrival.routeNumber,
                    vehicleId = arrival.vehicleId
                )
                if (fix != null) {
                    liveFix = fix
                    lastPollAgoSec = 0
                }
            }
            if (!isNationalRail && !arrival.isTrain && arrival.vehicleId.isNotBlank()) {
                val refStop = orderedStops.firstOrNull { it.naptanId.equals(arrival.stopId, ignoreCase = true) }
                    ?: orderedStops.firstOrNull { it.latitude != 0.0 && it.longitude != 0.0 }
                if (refStop != null && refStop.latitude != 0.0 && refStop.longitude != 0.0) {
                    val cleanReg = arrival.vehicleId.replace(" ", "").uppercase(Locale.ROOT)
                    val vehicles = BustimesClient.fetchLiveVehiclesAround(
                        centerLat = refStop.latitude,
                        centerLon = refStop.longitude,
                        deltaDeg = 0.08
                    )
                    val matched = vehicles.firstOrNull {
                        it.vehicleName.replace(" ", "").uppercase(Locale.ROOT) == cleanReg
                    } ?: vehicles.firstOrNull {
                        it.lineName.equals(arrival.routeNumber, ignoreCase = true) &&
                            it.vehicleName.replace(" ", "").uppercase(Locale.ROOT).endsWith(cleanReg.takeLast(4))
                    }
                    if (matched != null) {
                        liveGps = matched
                        lastPollAgoSec = 0
                    }
                }
            }
            repeat(15) {
                delay(1000L)
                lastPollAgoSec += 1
            }
        }
    }

    // Locate the user's boarding stop and the bus's current approaching stop inside orderedStops
    val boardingIdx = remember(orderedStops, arrival.stopId, arrival.stopName) {
        if (orderedStops.isEmpty()) -1
        else {
            val byId = orderedStops.indexOfFirst { it.naptanId.equals(arrival.stopId, ignoreCase = true) }
            if (byId >= 0) byId
            else {
                val cleanName = arrival.stopName.substringBefore("(").substringBefore("—").trim()
                orderedStops.indexOfFirst { it.name.contains(cleanName, ignoreCase = true) }
            }
        }
    }

    // Match raw bustimes.org GPS to nearest stop index + distance
    val gpsStopMatch = remember(orderedStops, liveGps) {
        val gps = liveGps ?: return@remember null
        if (orderedStops.isEmpty()) return@remember null
        val d = FloatArray(1)
        var bestIdx = -1
        var bestMeters = Float.MAX_VALUE
        orderedStops.forEachIndexed { idx, s ->
            if (s.latitude != 0.0 && s.longitude != 0.0) {
                Location.distanceBetween(gps.latitude, gps.longitude, s.latitude, s.longitude, d)
                if (d[0] < bestMeters) {
                    bestMeters = d[0]
                    bestIdx = idx
                }
            }
        }
        if (bestIdx >= 0 && bestMeters <= 1200f) bestIdx to bestMeters.toInt() else null
    }

    // Parse real HH:mm timestamp from National Rail stop labels like "Dartford (15:42)" or "Woolwich (15:40 → 15:43)"
    val stopTimesMillis = remember(orderedStops, isNationalRail) {
        if (!isNationalRail) emptyList()
        else {
            val timeRegex = Regex("\\b(\\d{2}):(\\d{2})\\b")
            val nowCal = Calendar.getInstance()
            orderedStops.map { s ->
                val matches = timeRegex.findAll(s.name).toList()
                val chosen = matches.lastOrNull() // prefer estimated time after "→" if delayed
                if (chosen == null) null
                else {
                    val hh = chosen.groupValues[1].toIntOrNull() ?: return@map null
                    val mm = chosen.groupValues[2].toIntOrNull() ?: return@map null
                    val c = Calendar.getInstance().apply {
                        set(Calendar.HOUR_OF_DAY, hh)
                        set(Calendar.MINUTE, mm)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }
                    var t = c.timeInMillis
                    if (t - nowCal.timeInMillis > 12 * 3600_000L) t -= 24 * 3600_000L
                    if (nowCal.timeInMillis - t > 12 * 3600_000L) t += 24 * 3600_000L
                    t
                }
            }
        }
    }

    val liveNowMs = System.currentTimeMillis() + (if (isNationalRail) 0L else 0L)
    val busApproachingIdx = remember(orderedStops, liveFix, gpsStopMatch, boardingIdx, arrival.etaSeconds, isNationalRail, stopTimesMillis, lastPollAgoSec) {
        if (orderedStops.isEmpty()) -1
        else if (isNationalRail && stopTimesMillis.isNotEmpty()) {
            val now = System.currentTimeMillis()
            val nextIdx = stopTimesMillis.indexOfFirst { it != null && it > now }
            when {
                nextIdx >= 0 -> nextIdx
                else -> orderedStops.lastIndex
            }
        } else {
            val fix = liveFix
            val fromFix = if (fix != null) {
                val byId = orderedStops.indexOfFirst { it.naptanId.equals(fix.nextStopNaptanId, ignoreCase = true) }
                if (byId >= 0) byId
                else orderedStops.indexOfFirst {
                    it.name.contains(fix.nextStopName.substringBefore("(").trim(), ignoreCase = true)
                }
            } else -1

            when {
                gpsStopMatch != null && fromFix >= 0 -> gpsStopMatch.first.coerceAtMost(boardingIdx.takeIf { it >= 0 } ?: orderedStops.lastIndex)
                fromFix >= 0 -> fromFix
                gpsStopMatch != null -> gpsStopMatch.first
                boardingIdx >= 0 -> (boardingIdx - (arrival.etaSeconds / 110)).coerceIn(0, boardingIdx)
                else -> 0
            }
        }
    }

    val journeyDest = activeJourneyTarget
    if (journeyDest != null && orderedStops.isNotEmpty()) {
        val startIdx = if (boardingIdx >= 0) boardingIdx else 0
        val endIdx = orderedStops.indexOfFirst { it.naptanId == journeyDest.naptanId }.coerceAtLeast(startIdx)
        val slice = orderedStops.subList(startIdx, (endIdx + 1).coerceAtMost(orderedStops.size))
        LiveJourneyDialog(
            routeName = arrival.routeNumber,
            stops = slice,
            destinationStop = journeyDest,
            onDismiss = { activeJourneyTarget = null }
        )
    }

    val visibleStops = remember(orderedStops, hidePreviousStops, boardingIdx, busApproachingIdx) {
        if (!hidePreviousStops || boardingIdx <= 0) {
            orderedStops.mapIndexed { idx, s -> idx to s }
        } else {
            val minIdx = minOf(boardingIdx, busApproachingIdx.coerceAtLeast(0))
            orderedStops.mapIndexedNotNull { idx, s -> if (idx >= minIdx) idx to s else null }
        }
    }

    val listState = rememberLazyListState()
    LaunchedEffect(visibleStops.size, busApproachingIdx, boardingIdx) {
        if (visibleStops.isNotEmpty()) {
            val targetRaw = if (busApproachingIdx >= 0) busApproachingIdx else boardingIdx
            val targetPos = visibleStops.indexOfFirst { it.first >= targetRaw }.coerceAtLeast(0)
            val scrollPos = (targetPos - 2).coerceAtLeast(0)
            listState.scrollToItem(scrollPos)
        }
    }

    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.UK) }
    val nowMs = System.currentTimeMillis()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            color = colors.cardSurface
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header: [229] Queen Mary's Hospital + close button
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = lineColor
                    ) {
                        Text(
                            text = arrival.routeNumber,
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = arrival.destination,
                            color = colors.textPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val feedTag = when {
                            arrival.id.startsWith("nr_") -> "Rail Data"
                            arrival.id.startsWith("rtt_") -> "RTT"
                            liveGps != null && liveFix != null -> "TfL + GPS"
                            liveGps != null -> "GPS"
                            else -> "TfL live"
                        }
                        Text(
                            text = if (isNationalRail) {
                                "from ${arrival.stopName} • $feedTag"
                            } else {
                                "from ${arrival.stopName} • $feedTag • ${lastPollAgoSec}s ago"
                            },
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = TransitIcons.Close,
                            contentDescription = "Close",
                            tint = colors.textSecondary
                        )
                    }
                }

                // National Rail Service Details banners (delay/cancel/overdue) + live coach loading strip
                val details = nrDetails
                if (details != null) {
                    val noticeText = listOf(details.cancelReason, details.delayReason, details.overdueMessage)
                        .filter { it.isNotBlank() }
                        .joinToString("\n")
                    if (noticeText.isNotBlank()) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(10.dp),
                            color = colors.delayWarningContainer,
                            border = BorderStroke(1.dp, colors.delayWarning.copy(alpha = 0.5f))
                        ) {
                            Text(
                                text = noticeText,
                                color = colors.textPrimary,
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                    if (details.coachLoadings.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (details.isReverseFormation) {
                                        "COACHES • REVERSE ORDER"
                                    } else {
                                        "COACH FORMATION"
                                    },
                                    color = colors.textSecondary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.6.sp
                                )
                                Text(
                                    text = "${details.coachLoadings.size} coaches",
                                    color = colors.livePositive,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.height(5.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                details.coachLoadings.take(12).forEach { coach ->
                                    val bg = when {
                                        coach.loadingPercent == null -> Color(0xFF003688)
                                        coach.loadingPercent >= 80 -> Color(0xFFDC2626)
                                        coach.loadingPercent >= 50 -> Color(0xFFD97706)
                                        else -> Color(0xFF059669)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(20.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(bg),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = if (coach.isFirstClass) "${coach.number}★" else coach.number,
                                            color = Color.White,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Collapsible "Hide previous stops" / "Show previous stops" bar
                if (boardingIdx > 0) {
                    HorizontalDivider(color = colors.cardBorder, thickness = 0.8.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { hidePreviousStops = !hidePreviousStops }
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (hidePreviousStops) "⌄" else "⌃",
                            color = colors.textSecondary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = if (hidePreviousStops) "Show previous stops" else "Hide previous stops",
                            color = colors.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                HorizontalDivider(color = colors.cardBorder, thickness = 0.8.dp)

                // Body
                when {
                    isLoading -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator(color = lineColor, strokeWidth = 2.5.dp)
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "Loading live route timeline…",
                                    color = colors.textSecondary,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }

                    visibleStops.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(28.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Could not load full route stops for ${arrival.routeNumber} right now.",
                                color = colors.textSecondary,
                                fontSize = 13.sp
                            )
                        }
                    }

                    else -> {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 24.dp)
                        ) {
                            itemsIndexed(visibleStops, key = { _, (origIdx, stop) -> "${origIdx}_${stop.naptanId}" }) { listPos, (origIdx, stop) ->
                                val isBoardingStop = origIdx == boardingIdx
                                val isBusApproaching = origIdx == busApproachingIdx
                                val isPassed = busApproachingIdx >= 0 && origIdx < busApproachingIdx
                                val isAfterBoarding = boardingIdx >= 0 && origIdx > boardingIdx

                                // Estimated clock time at this stop (use parsed real time on National Rail)
                                val etaText = remember(origIdx, boardingIdx, arrival.etaSeconds, busApproachingIdx, liveFix, isNationalRail, stop.name) {
                                    if (isNationalRail) {
                                        val match = Regex("\\(([^)]+)\\)").find(stop.name)
                                        match?.groupValues?.getOrNull(1).orEmpty()
                                    } else {
                                        when {
                                            isBoardingStop && arrival.isDue -> "Due"
                                            boardingIdx >= 0 -> {
                                                val deltaStops = origIdx - boardingIdx
                                                val estSec = (arrival.etaSeconds + deltaStops * 105).coerceAtLeast(0)
                                                timeFmt.format(Date(nowMs + estSec * 1000L))
                                            }
                                            else -> ""
                                        }
                                    }
                                }
                                val displayStopName = if (isNationalRail) {
                                    stop.name.substringBefore("(").trim()
                                } else {
                                    stop.name
                                }

                                val lineBarColor = if (isPassed) {
                                    lineColor.copy(alpha = 0.35f)
                                } else {
                                    lineColor
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(64.dp)
                                        .clickable(enabled = isAfterBoarding) {
                                            activeJourneyTarget = stop
                                        }
                                        .padding(end = 18.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // Left vertical route track + moving vehicle icon positioned just above next stop
                                    Box(
                                        modifier = Modifier
                                            .width(48.dp)
                                            .fillMaxHeight(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        // Top half of track
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopCenter)
                                                .width(10.dp)
                                                .fillMaxHeight(0.5f)
                                                .background(
                                                    if (listPos == 0) Color.Transparent
                                                    else if (isPassed || isBusApproaching) lineColor.copy(alpha = 0.35f)
                                                    else lineColor
                                                )
                                        )
                                        // Bottom half of track
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomCenter)
                                                .width(10.dp)
                                                .fillMaxHeight(0.5f)
                                                .background(
                                                    if (listPos == visibleStops.lastIndex) Color.Transparent
                                                    else lineBarColor
                                                )
                                        )

                                        // Smoothly animated vehicle marker gliding toward the next stop
                                        if (isBusApproaching) {
                                            val nrProgress = if (isNationalRail && stopTimesMillis.isNotEmpty()) {
                                                val prevMs = if (origIdx > 0) stopTimesMillis.getOrNull(origIdx - 1) else null
                                                val nextMs = stopTimesMillis.getOrNull(origIdx)
                                                if (prevMs != null && nextMs != null && nextMs > prevMs) {
                                                    ((liveNowMs - prevMs).toFloat() / (nextMs - prevMs).toFloat()).coerceIn(0f, 1f)
                                                } else 0.5f
                                            } else null
                                            val liveEtaLeft = liveFix?.let { (it.timeToNextStopSeconds - lastPollAgoSec).coerceAtLeast(0) }
                                            val approachProgress = when {
                                                nrProgress != null -> nrProgress
                                                gpsStopMatch != null && liveEtaLeft != null -> {
                                                    val gpsFrac = 1f - (gpsStopMatch.second / 450f)
                                                    val timeFrac = 1f - (liveEtaLeft / 120f)
                                                    ((gpsFrac + timeFrac) / 2f).coerceIn(0f, 1f)
                                                }
                                                gpsStopMatch != null -> (1f - (gpsStopMatch.second / 450f)).coerceIn(0f, 1f)
                                                liveEtaLeft != null -> (1f - (liveEtaLeft / 120f)).coerceIn(0f, 1f)
                                                else -> 0.25f
                                            }
                                            val animatedTopOffset by animateDpAsState(
                                                targetValue = (2f + approachProgress * 30f).dp,
                                                animationSpec = tween(durationMillis = 950, easing = LinearEasing),
                                                label = "busMarkerGlide"
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopCenter)
                                                    .padding(top = animatedTopOffset)
                                                    .size(22.dp)
                                                    .clip(CircleShape)
                                                    .background(colors.cardSurface)
                                                    .border(2.dp, Color.White, CircleShape),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = TransitIcons.Bus,
                                                    contentDescription = "Live vehicle position",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                            }
                                        }

                                        // Stop dot
                                        Box(
                                            modifier = Modifier
                                                .size(if (isBoardingStop) 14.dp else 8.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    when {
                                                        isBoardingStop -> Color.White
                                                        isPassed -> Color.White.copy(alpha = 0.72f)
                                                        else -> Color.White.copy(alpha = 0.85f)
                                                    }
                                                )
                                        )
                                    }

                                    // Stop name & status line
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(start = 4.dp, end = 8.dp)
                                    ) {
                                        Text(
                                            text = displayStopName,
                                            color = when {
                                                isBoardingStop -> colors.textPrimary
                                                isPassed -> colors.textSecondary
                                                else -> colors.textPrimary.copy(alpha = 0.92f)
                                            },
                                            fontSize = if (isBoardingStop) 16.sp else 14.sp,
                                            fontWeight = if (isBoardingStop) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        val nrSub = nrDetails?.stopSubtitles?.get(stop.naptanId)
                                        val statusText = when {
                                            isNationalRail && isBusApproaching -> {
                                                val nextMs = stopTimesMillis.getOrNull(origIdx)
                                                val secsLeft = if (nextMs != null) ((nextMs - liveNowMs) / 1000L).coerceAtLeast(0L) else null
                                                when {
                                                    secsLeft != null && secsLeft <= 30L -> "Arriving now"
                                                    secsLeft != null -> "Approaching • ~${(secsLeft / 60L).coerceAtLeast(1L)} min"
                                                    else -> nrSub ?: "Next stop"
                                                }
                                            }
                                            isNationalRail && !nrSub.isNullOrBlank() -> nrSub
                                            isBusApproaching && gpsStopMatch != null -> {
                                                val distM = gpsStopMatch.second
                                                val etaHint = liveFix?.let {
                                                    if (it.timeToNextStopSeconds <= 30) "Arriving" else "~${(it.timeToNextStopSeconds / 60).coerceAtLeast(1)} min"
                                                }
                                                if (etaHint != null) "GPS • ${distM} m away • $etaHint" else "GPS • ${distM} m away"
                                            }
                                            isBusApproaching && liveFix != null -> {
                                                val secs = liveFix!!.timeToNextStopSeconds
                                                if (secs <= 30) "Arriving now"
                                                else "Approaching • ~${(secs / 60).coerceAtLeast(1)} min"
                                            }
                                            isBusApproaching -> "Approaching"
                                            isPassed -> "Departed"
                                            isBoardingStop -> "Your stop • ${arrival.etaLabel}"
                                            isAfterBoarding -> "Tap for Live Journey alert"
                                            else -> "Upcoming"
                                        }
                                        Text(
                                            text = statusText,
                                            color = when {
                                                isBusApproaching -> colors.livePositive
                                                isBoardingStop -> lineColor
                                                else -> colors.textSecondary
                                            },
                                            fontSize = 11.sp,
                                            fontWeight = if (isBusApproaching || isBoardingStop) FontWeight.SemiBold else FontWeight.Normal,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    // Arrival time on the right
                                    if (etaText.isNotBlank()) {
                                        Text(
                                            text = etaText,
                                            color = when {
                                                isBoardingStop -> colors.textPrimary
                                                isPassed -> colors.textSecondary
                                                else -> colors.textPrimary.copy(alpha = 0.85f)
                                            },
                                            fontSize = if (isBoardingStop) 16.sp else 13.sp,
                                            fontWeight = if (isBoardingStop) FontWeight.Bold else FontWeight.Medium
                                        )
                                    }
                                }

                                if (listPos < visibleStops.lastIndex) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(start = 52.dp),
                                        color = colors.cardBorder.copy(alpha = 0.6f),
                                        thickness = 0.6.dp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
