package com.buslivetimes.app.ui.components

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.buslivetimes.app.data.AppPreferences
import com.buslivetimes.app.data.BusArrivalAlertManager
import com.buslivetimes.app.data.OrderedRouteStop
import com.buslivetimes.app.data.NationalRailClient
import com.buslivetimes.app.data.RealtimeTrainsClient
import com.buslivetimes.app.data.RouteStop
import com.buslivetimes.app.data.TflTransitClient
import com.buslivetimes.app.ui.screens.LiveJourneyDialog
import com.buslivetimes.app.ui.theme.TransitTheme
import java.util.Calendar

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UpcomingStopsDialog(
    stop: RouteStop,
    preferredDirection: String? = null,
    destinationHint: String? = null,
    rttServiceIdentity: String? = null,
    onDismiss: () -> Unit
) {
    val colors = TransitTheme.colors
    val context = LocalContext.current
    val routes = stop.servingRoutes.ifEmpty { listOf("229") }
    var selectedRoute by remember(stop.id, routes) { mutableStateOf(routes.first()) }
    var selectedMode by remember { mutableIntStateOf(0) } // 0 = Stops, 1 = Timetable
    var isLoading by remember { mutableStateOf(true) }
    var upcomingStops by remember { mutableStateOf<List<OrderedRouteStop>>(emptyList()) }
    var scheduleName by remember { mutableStateOf("") }
    var timetableTimes by remember { mutableStateOf<List<String>>(emptyList()) }
    var alertStopId by remember { mutableStateOf(BusArrivalAlertManager.activeStopAlert?.stopId) }
    var alertFeedback by remember { mutableStateOf<String?>(null) }
    var pendingStopForAlert by remember { mutableStateOf<OrderedRouteStop?>(null) }
    var activeJourneyTarget by remember { mutableStateOf<OrderedRouteStop?>(null) }

    val journeyDest = activeJourneyTarget
    if (journeyDest != null) {
        val destIdx = upcomingStops.indexOfFirst { it.naptanId == journeyDest.naptanId }
        val slice = if (destIdx >= 1) upcomingStops.subList(0, destIdx + 1) else upcomingStops
        LiveJourneyDialog(
            routeName = selectedRoute,
            stops = slice,
            destinationStop = journeyDest,
            onDismiss = { activeJourneyTarget = null }
        )
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val pending = pendingStopForAlert
        pendingStopForAlert = null
        if (granted && pending != null) {
            val ok = BusArrivalAlertManager.scheduleStopProximityAlert(context, pending, selectedRoute)
            if (ok) {
                alertStopId = pending.naptanId
                alertFeedback = "We'll notify you within 250 m of ${pending.name}"
            } else {
                alertFeedback = "Enable GPS location to set a stop alert."
            }
        }
    }

    LaunchedEffect(stop.id, selectedRoute, selectedMode, rttServiceIdentity) {
        isLoading = true
        if (selectedMode == 0) {
            val cachedNrStops = if (AppPreferences.isNationalRailEnabled(context)) {
                NationalRailClient.getCachedStops(rttServiceIdentity)
            } else emptyList()
            val rttStops = if (cachedNrStops.isEmpty() && !rttServiceIdentity.isNullOrBlank() && AppPreferences.isRttEnabled(context)) {
                val rttToken = AppPreferences.getRttUsername(context)
                if (rttToken.isNotBlank()) {
                    RealtimeTrainsClient.fetchServiceStops(
                        serviceIdentity = rttServiceIdentity,
                        refreshToken = rttToken,
                        fromStationName = stop.name
                    )
                } else emptyList()
            } else emptyList()
            upcomingStops = when {
                cachedNrStops.isNotEmpty() -> cachedNrStops
                rttStops.isNotEmpty() -> rttStops
                else -> TflTransitClient.fetchUpcomingStopsAfter(
                    lineId = selectedRoute,
                    stopId = stop.id,
                    preferredDirection = preferredDirection,
                    stopNameHint = stop.name,
                    destinationHint = destinationHint
                )
            }
        } else {
            val (name, times) = TflTransitClient.fetchStopTimetable(selectedRoute, stop.id)
            scheduleName = name
            timetableTimes = times
        }
        isLoading = false
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .heightIn(max = 580.dp),
            shape = RoundedCornerShape(24.dp),
            color = colors.cardSurface,
            border = BorderStroke(1.dp, colors.cardBorder),
            shadowElevation = if (colors.isDark) 0.dp else 16.dp
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${stop.name} — ${stop.bay}",
                            color = colors.textPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        val displayRoute = selectedRoute.replaceFirstChar { it.uppercase() }
                        Text(
                            text = if (selectedMode == 0) {
                                if (stop.isTrainStation || !rttServiceIdentity.isNullOrBlank()) {
                                    "Calling stops • $displayRoute"
                                } else {
                                    "Stops after this stop • Route $displayRoute"
                                }
                            } else {
                                "Today's timetable • $displayRoute"
                            },
                            color = colors.textSecondary,
                            fontSize = 12.sp
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = TransitIcons.Close,
                            contentDescription = "Close",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // Stops / Timetable mode switcher (hide Timetable on trains — National Rail has no TfL timetable)
                val isTrainView = stop.isTrainStation || !rttServiceIdentity.isNullOrBlank()
                if (!isTrainView) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.cardElevated)
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf("Stops", "Timetable").forEachIndexed { idx, label ->
                            val active = selectedMode == idx
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(if (active) colors.accentCta else colors.cardElevated)
                                    .clickable { selectedMode = idx }
                                    .padding(vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    color = if (active) colors.onAccentCta else colors.textSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.height(6.dp))
                }

                // Route switcher pills
                if (routes.size > 1) {
                    Spacer(modifier = Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(routes) { routeNum ->
                            val selected = routeNum == selectedRoute
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { selectedRoute = routeNum },
                                shape = RoundedCornerShape(999.dp),
                                color = if (selected) colors.chipSelectedBg else colors.cardElevated,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) colors.chipSelectedBorder else colors.cardBorder
                                )
                            ) {
                                Text(
                                    text = routeNum,
                                    color = if (selected) colors.chipSelectedText else colors.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = colors.cardBorder, thickness = 0.7.dp)
                Spacer(modifier = Modifier.height(10.dp))

                when {
                    isLoading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator(
                                    color = colors.livePositive,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(28.dp)
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = if (selectedMode == 0) {
                                        "Loading Route $selectedRoute stops…"
                                    } else {
                                        "Loading Route $selectedRoute timetable…"
                                    },
                                    color = colors.textSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }

                    selectedMode == 1 -> {
                        if (timetableTimes.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(160.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "No TfL timetable available for Route $selectedRoute at this stop.",
                                    color = colors.textSecondary,
                                    fontSize = 13.sp
                                )
                            }
                        } else {
                            val now = Calendar.getInstance()
                            val nowTotalMin = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
                            val nextIdx = timetableTimes.indexOfFirst { hhmm ->
                                val parts = hhmm.split(":")
                                val mins = (parts.getOrNull(0)?.toIntOrNull() ?: 0) * 60 +
                                    (parts.getOrNull(1)?.toIntOrNull() ?: 0)
                                mins >= nowTotalMin
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 380.dp)
                                    .verticalScroll(rememberScrollState())
                            ) {
                                if (scheduleName.isNotBlank()) {
                                    Text(
                                        text = scheduleName,
                                        color = colors.livePositive,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    timetableTimes.forEachIndexed { idx, timeStr ->
                                        val isNext = idx == nextIdx
                                        val isPast = nextIdx >= 0 && idx < nextIdx
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (isNext) colors.livePositive else colors.cardElevated,
                                            border = BorderStroke(
                                                0.8.dp,
                                                if (isNext) colors.livePositive else colors.cardBorder
                                            )
                                        ) {
                                            Text(
                                                text = timeStr,
                                                color = when {
                                                    isNext -> androidx.compose.ui.graphics.Color(0xFF042218)
                                                    isPast -> colors.textSecondary.copy(alpha = 0.45f)
                                                    else -> colors.textPrimary
                                                },
                                                fontSize = 12.sp,
                                                fontWeight = if (isNext) FontWeight.Bold else FontWeight.Medium,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    upcomingStops.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Could not load upcoming stops for Route $selectedRoute.",
                                color = colors.textSecondary,
                                fontSize = 13.sp
                            )
                        }
                    }

                    else -> {
                        if (alertFeedback != null || alertStopId != null) {
                            val selectedAlertStop = upcomingStops.firstOrNull { it.naptanId == alertStopId }
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp),
                                shape = RoundedCornerShape(12.dp),
                                color = colors.chipSelectedBg,
                                border = BorderStroke(1.dp, colors.chipSelectedBorder)
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                    Text(
                                        text = alertFeedback
                                            ?: selectedAlertStop?.let { "Alert active within 250 m of ${it.name}" }
                                            ?: "",
                                        color = colors.chipSelectedText,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (selectedAlertStop != null) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Surface(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable { activeJourneyTarget = selectedAlertStop },
                                            shape = RoundedCornerShape(8.dp),
                                            color = colors.livePositive
                                        ) {
                                            Text(
                                                text = "Start Live Journey →",
                                                color = androidx.compose.ui.graphics.Color(0xFF042218),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            Text(
                                text = "Tap any upcoming stop to get a 'Get off' alert when nearby",
                                color = colors.textSecondary,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(bottom = 6.dp)
                            )
                        }
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 360.dp)
                        ) {
                            itemsIndexed(upcomingStops, key = { idx, s -> "${s.naptanId}_$idx" }) { index, nextStop ->
                                val isCurrent = index == 0
                                val isLast = index == upcomingStops.lastIndex
                                val hasAlert = alertStopId == nextStop.naptanId

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            if (hasAlert) colors.chipSelectedBg.copy(alpha = 0.6f)
                                            else androidx.compose.ui.graphics.Color.Transparent
                                        )
                                        .clickable(enabled = !isCurrent) {
                                            if (hasAlert) {
                                                BusArrivalAlertManager.cancelStopProximityAlert()
                                                alertStopId = null
                                                alertFeedback = "Stop alert cancelled."
                                            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                                !BusArrivalAlertManager.hasNotificationPermission(context)
                                            ) {
                                                pendingStopForAlert = nextStop
                                                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                            } else {
                                                val ok = BusArrivalAlertManager.scheduleStopProximityAlert(
                                                    context,
                                                    nextStop,
                                                    selectedRoute
                                                )
                                                if (ok) {
                                                    alertStopId = nextStop.naptanId
                                                    alertFeedback = "We'll notify you within 250 m of ${nextStop.name}"
                                                } else {
                                                    alertFeedback = "Enable GPS location to set a stop alert."
                                                }
                                            }
                                        }
                                        .padding(horizontal = 4.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier.width(24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(if (isCurrent || isLast) 12.dp else 8.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    when {
                                                        isCurrent -> colors.livePositive
                                                        isLast -> colors.accentCta
                                                        else -> colors.textSecondary.copy(alpha = 0.55f)
                                                    }
                                                )
                                        )
                                        if (!isLast) {
                                            Box(
                                                modifier = Modifier
                                                    .width(2.dp)
                                                    .height(26.dp)
                                                    .background(colors.cardBorder)
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.width(10.dp))

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = nextStop.name,
                                            color = if (isCurrent || isLast) colors.textPrimary else colors.textSecondary,
                                            fontSize = if (isCurrent) 14.sp else 13.sp,
                                            fontWeight = if (isCurrent || isLast) FontWeight.Bold else FontWeight.Normal,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (isCurrent) {
                                            Text(
                                                text = "Selected stop",
                                                color = colors.livePositive,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        } else if (isLast) {
                                            Text(
                                                text = "Terminus",
                                                color = colors.textSecondary,
                                                fontSize = 10.sp
                                            )
                                        }
                                    }

                                    if (hasAlert) {
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = colors.livePositive
                                        ) {
                                            Text(
                                                text = "Alert ✓",
                                                color = androidx.compose.ui.graphics.Color(0xFF042218),
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                    } else if (!isCurrent) {
                                        Text(
                                            text = "+$index",
                                            color = colors.textSecondary.copy(alpha = 0.65f),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium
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
}
