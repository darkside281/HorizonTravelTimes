package com.buslivetimes.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.buslivetimes.app.data.LocationHelper
import com.buslivetimes.app.data.StopSearchSuggestion
import com.buslivetimes.app.ui.components.LivePulseDot
import com.buslivetimes.app.ui.components.MapArrivalCard
import com.buslivetimes.app.ui.components.OsmTransitMapView
import com.buslivetimes.app.ui.components.TransitIcons
import com.buslivetimes.app.ui.components.UpcomingStopsDialog
import com.buslivetimes.app.ui.main.TransitUiState
import com.buslivetimes.app.ui.theme.TransitTheme
import kotlin.math.roundToInt

@Composable
fun MapExplorerScreen(
    uiState: TransitUiState,
    onSearchChange: (String) -> Unit,
    onToggleDarkMode: () -> Unit,
    onSelectStop: (String) -> Unit,
    onOpenDetail: (String) -> Unit,
    onOpenBoardView: () -> Unit,
    onToggleSaveStop: () -> Unit,
    onRequestLocation: () -> Unit,
    onManualRefresh: () -> Unit = {},
    onToggleRouteFilter: (String) -> Unit = {},
    onSelectSearchSuggestion: (StopSearchSuggestion) -> Unit = {},
    onMapCenterChanged: (Double, Double, Double) -> Unit = { _, _, _ -> },
    onSearchThisArea: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = TransitTheme.colors
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val selectedStop = uiState.selectedStop
    // 0 = Collapsed (big map ~84%), 1 = Half (~50%), 2 = Expanded (~78%)
    var sheetMode by remember { mutableStateOf(1) }
    var noticeExpanded by remember(selectedStop.id) { mutableStateOf(false) }
    var trainFilterQuery by remember(selectedStop.id) { mutableStateOf("") }
    var showUpcomingStopsPopup by remember { mutableStateOf(false) }

    if (showUpcomingStopsPopup) {
        UpcomingStopsDialog(
            stop = selectedStop,
            onDismiss = { showUpcomingStopsPopup = false }
        )
    }

    val targetFraction = when (sheetMode) {
        0 -> 0.16f
        2 -> 0.78f
        else -> 0.51f
    }
    val sheetFraction by animateFloatAsState(targetValue = targetFraction, label = "sheetFraction")

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isLandscape = maxWidth > maxHeight
        val sheetHeight = if (isLandscape) maxHeight else maxHeight * sheetFraction
        val mapCornerOverlap = if (isLandscape) 0.dp else 28.dp
        val mapWidth = if (isLandscape) maxWidth * 0.52f else maxWidth

        // Real interactive OpenStreetMap (top half in portrait, left 52% split pane in landscape)
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .width(mapWidth)
                .height(if (isLandscape) maxHeight else (maxHeight - sheetHeight + mapCornerOverlap).coerceAtLeast(0.dp))
        ) {
            OsmTransitMapView(
                stops = uiState.stops,
                selectedStopId = uiState.selectedStopId,
                userLocation = uiState.userGpsLocation,
                isDarkMode = uiState.isDarkMode,
                recenterTrigger = uiState.mapRecenterTrigger,
                cameraTarget = uiState.mapCameraTarget,
                showLiveBuses = uiState.showLiveBusesOnMap,
                showWalkingRoute = uiState.showLeaveNow,
                closedStopIds = if (uiState.showClosureBadges) uiState.closedStopIds else emptySet(),
                liveBusMarkers = uiState.liveBusMarkers,
                routePolyline = uiState.activeRoutePolyline,
                onSelectStop = { stopId ->
                    if (sheetMode == 0) sheetMode = 1
                    onSelectStop(stopId)
                },
                onMapCenterChanged = onMapCenterChanged,
                onBusMarkerTapped = onOpenDetail,
                onEmptyMapTapped = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                    sheetMode = 0
                },
                modifier = Modifier.fillMaxSize()
            )

            // Floating GPS + Nearby Stops status pill directly below the search bar
            Surface(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(start = 16.dp, top = 70.dp)
                    .clickable(onClick = onRequestLocation),
                shape = RoundedCornerShape(999.dp),
                color = colors.cardSurface.copy(alpha = 0.94f),
                border = BorderStroke(1.dp, colors.cardBorder),
                shadowElevation = if (colors.isDark) 0.dp else 3.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LivePulseDot(
                        color = when {
                            uiState.isLoadingNearbyStops -> colors.delayWarning
                            uiState.userGpsLocation != null -> Color(0xFF2563EB)
                            else -> colors.delayWarning
                        },
                        sizeDp = 7
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = when {
                            uiState.isLoadingNearbyStops -> "Finding stops near you…"
                            uiState.userGpsLocation != null && uiState.hasRealStopsLoaded -> {
                                val count = uiState.stops.size
                                "GPS ±${uiState.userGpsLocation.accuracyMeters.roundToInt()}m • $count real stops nearby"
                            }
                            uiState.userGpsLocation != null -> {
                                "GPS ±${uiState.userGpsLocation.accuracyMeters.roundToInt()}m • Loading stops…"
                            }
                            uiState.hasLocationPermission -> "Acquiring GPS…"
                            else -> "Tap to enable GPS"
                        },
                        color = colors.textPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

        }

        // Floating one-tap Full-Map toggle button — portrait only (landscape uses side-by-side split view)
        if (!isLandscape) {
        Surface(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = sheetHeight + 66.dp)
                .size(44.dp)
                .clip(CircleShape)
                .clickable { sheetMode = if (sheetMode == 0) 1 else 0 },
            shape = CircleShape,
            color = colors.cardSurface,
            border = BorderStroke(1.dp, colors.cardBorder),
            shadowElevation = if (colors.isDark) 0.dp else 6.dp
        ) {
            Box(contentAlignment = Alignment.Center) {
                val iconColor = colors.textPrimary
                val isCollapsed = sheetMode == 0
                Canvas(modifier = Modifier.size(16.dp)) {
                    val stroke = 2.dp.toPx()
                    val pad = 1.dp.toPx()
                    val w = size.width
                    val h = size.height
                    val arm = w * 0.34f
                    if (!isCollapsed) {
                        // Expand outward arrows (top-right & bottom-left)
                        drawLine(iconColor, Offset(w * 0.56f, h * 0.44f), Offset(w - pad, pad), strokeWidth = stroke, cap = StrokeCap.Round)
                        drawLine(iconColor, Offset(w - pad - arm, pad), Offset(w - pad, pad), strokeWidth = stroke, cap = StrokeCap.Round)
                        drawLine(iconColor, Offset(w - pad, pad + arm), Offset(w - pad, pad), strokeWidth = stroke, cap = StrokeCap.Round)
                        drawLine(iconColor, Offset(w * 0.44f, h * 0.56f), Offset(pad, h - pad), strokeWidth = stroke, cap = StrokeCap.Round)
                        drawLine(iconColor, Offset(pad + arm, h - pad), Offset(pad, h - pad), strokeWidth = stroke, cap = StrokeCap.Round)
                        drawLine(iconColor, Offset(pad, h - pad - arm), Offset(pad, h - pad), strokeWidth = stroke, cap = StrokeCap.Round)
                    } else {
                        // Collapse inward arrows (pointing toward centre)
                        drawLine(iconColor, Offset(w - pad, pad), Offset(w * 0.56f, h * 0.44f), strokeWidth = stroke, cap = StrokeCap.Round)
                        drawLine(iconColor, Offset(w * 0.56f, h * 0.44f - arm * 0.85f), Offset(w * 0.56f, h * 0.44f), strokeWidth = stroke, cap = StrokeCap.Round)
                        drawLine(iconColor, Offset(w * 0.56f + arm * 0.85f, h * 0.44f), Offset(w * 0.56f, h * 0.44f), strokeWidth = stroke, cap = StrokeCap.Round)
                        drawLine(iconColor, Offset(pad, h - pad), Offset(w * 0.44f, h * 0.56f), strokeWidth = stroke, cap = StrokeCap.Round)
                        drawLine(iconColor, Offset(w * 0.44f, h * 0.56f + arm * 0.85f), Offset(w * 0.44f, h * 0.56f), strokeWidth = stroke, cap = StrokeCap.Round)
                        drawLine(iconColor, Offset(w * 0.44f - arm * 0.85f, h * 0.56f), Offset(w * 0.44f, h * 0.56f), strokeWidth = stroke, cap = StrokeCap.Round)
                    }
                }
            }
        }
        }

        // Floating "Search this area" pill when user pans/zooms away from loaded stops
        if (uiState.showSearchThisArea && !uiState.isLoadingNearbyStops) {
            Surface(
                modifier = Modifier
                    .align(if (isLandscape) Alignment.BottomStart else Alignment.BottomCenter)
                    .padding(
                        start = if (isLandscape) 16.dp else 0.dp,
                        bottom = if (isLandscape) 16.dp else sheetHeight + 12.dp
                    )
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onSearchThisArea),
                shape = RoundedCornerShape(999.dp),
                color = colors.accentCta,
                shadowElevation = if (colors.isDark) 0.dp else 8.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = TransitIcons.Search,
                        contentDescription = "Search this area",
                        tint = colors.onAccentCta,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Search this area",
                        color = colors.onAccentCta,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Floating Locate Me & Refresh Nearby Stops button
        Surface(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(
                    end = if (isLandscape) (maxWidth * 0.48f) + 14.dp else 16.dp,
                    bottom = if (isLandscape) 16.dp else sheetHeight + 12.dp
                )
                .size(44.dp)
                .clip(CircleShape)
                .clickable(onClick = onRequestLocation),
            shape = CircleShape,
            color = colors.cardSurface,
            border = BorderStroke(1.dp, colors.cardBorder),
            shadowElevation = if (colors.isDark) 0.dp else 6.dp
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = TransitIcons.MyLocation,
                    contentDescription = "Center on my GPS location",
                    tint = if (uiState.userGpsLocation != null) Color(0xFF2563EB) else colors.textPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Floating translucent search bar + instant Light / Dark toggle + live TfL autocomplete dropdown (#4)
        Column(
            modifier = Modifier
                .align(if (isLandscape) Alignment.TopStart else Alignment.TopCenter)
                .width(mapWidth)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            FloatingSearchHeader(
                query = uiState.searchQuery,
                onQueryChange = onSearchChange,
                isDarkMode = uiState.isDarkMode,
                onToggleDarkMode = onToggleDarkMode
            )

            if (uiState.searchSuggestions.isNotEmpty() && uiState.searchQuery.trim().length >= 2) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = colors.cardSurface,
                    border = BorderStroke(1.dp, colors.cardBorder),
                    shadowElevation = if (colors.isDark) 0.dp else 8.dp
                ) {
                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                        uiState.searchSuggestions.take(6).forEach { suggestion ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        focusManager.clearFocus()
                                        keyboardController?.hide()
                                        onSelectSearchSuggestion(suggestion)
                                    }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = TransitIcons.Search,
                                    contentDescription = null,
                                    tint = colors.livePositive,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = suggestion.name,
                                        color = colors.textPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (suggestion.modes.isNotEmpty()) {
                                        Text(
                                            text = suggestion.modes.joinToString(" • "),
                                            color = colors.textSecondary,
                                            fontSize = 11.sp,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bottom sheet (portrait) OR right-hand side panel (landscape)
        Surface(
            modifier = Modifier
                .align(if (isLandscape) Alignment.TopEnd else Alignment.BottomCenter)
                .width(if (isLandscape) maxWidth * 0.48f else maxWidth)
                .height(sheetHeight),
            shape = if (isLandscape) {
                RoundedCornerShape(topStart = 20.dp, bottomStart = 0.dp)
            } else {
                RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
            },
            color = colors.cardSurface,
            shadowElevation = if (colors.isDark) 0.dp else 12.dp,
            border = if (colors.isDark) BorderStroke(1.dp, colors.cardBorder) else null
        ) {
            Column(modifier = Modifier.fillMaxSize().then(if (isLandscape) Modifier.statusBarsPadding() else Modifier)) {
                // Grab handle (portrait only) — tap to cycle or drag up/down to resize
                if (!isLandscape) {
                var dragAccum by remember { mutableStateOf(0f) }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            sheetMode = when (sheetMode) {
                                1 -> 2
                                2 -> 0
                                else -> 1
                            }
                        }
                        .pointerInput(Unit) {
                            detectVerticalDragGestures(
                                onDragStart = { dragAccum = 0f },
                                onVerticalDrag = { _, dragAmount ->
                                    dragAccum += dragAmount
                                },
                                onDragEnd = {
                                    when {
                                        dragAccum < -45f -> sheetMode = (sheetMode + 1).coerceAtMost(2)
                                        dragAccum > 45f -> sheetMode = (sheetMode - 1).coerceAtLeast(0)
                                    }
                                    dragAccum = 0f
                                }
                            )
                        }
                        .padding(top = 10.dp, bottom = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(40.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(colors.cardBorder)
                    )
                }
                } else {
                    Spacer(modifier = Modifier.height(8.dp))
                }

                // Horizontal quick-switcher of nearest stops sorted by live GPS distance
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 6.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(uiState.stops.take(10), key = { it.id }) { stop ->
                        val selected = stop.id == uiState.selectedStopId
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { onSelectStop(stop.id) },
                            shape = RoundedCornerShape(999.dp),
                            color = if (selected) colors.chipSelectedBg else colors.cardElevated,
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (selected) colors.chipSelectedBorder else colors.cardBorder
                            )
                        ) {
                            Text(
                                text = "${stop.name.take(16)} • ${stop.distanceMeters}m",
                                color = if (selected) colors.chipSelectedText else colors.textSecondary,
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }

                // Selected Stop header row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { showUpcomingStopsPopup = true }
                            .padding(vertical = 2.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "${selectedStop.name} — ${selectedStop.bay}",
                                color = colors.textPrimary,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (uiState.showClosureBadges && uiState.selectedStopNotices.isNotEmpty()) {
                                Spacer(modifier = Modifier.width(6.dp))
                                val badgeInfo = when {
                                    uiState.selectedStopNotices.any {
                                        it.category.contains("part closure", ignoreCase = true) ||
                                            it.description.contains("part closed", ignoreCase = true)
                                    } -> "PART CLOSED" to colors.delayWarning
                                    uiState.selectedStopNotices.any {
                                        it.category.contains("exit only", ignoreCase = true) ||
                                            it.description.contains("exit only", ignoreCase = true)
                                    } -> "EXIT ONLY" to colors.delayWarning
                                    uiState.selectedStopNotices.any {
                                        it.category.equals("Closure", ignoreCase = true) ||
                                            it.category.contains("closed", ignoreCase = true) ||
                                            it.description.contains("stop is closed", ignoreCase = true) ||
                                            it.description.contains("station is closed", ignoreCase = true)
                                    } -> "CLOSED" to Color(0xFFEF4444)
                                    else -> "ALERT" to colors.delayWarning
                                }
                                val (badgeLabel, badgeFg) = badgeInfo
                                val badgeBg = if (badgeLabel == "CLOSED") {
                                    Color(0x28EF4444)
                                } else {
                                    colors.delayWarningContainer
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(badgeBg)
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = badgeLabel,
                                        color = badgeFg,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 0.5.sp
                                    )
                                }
                            }
                        }
                        val cleanSubtitle = buildList {
                            when {
                                selectedStop.isTrainStation -> Unit
                                !selectedStop.stopLetter.isNullOrBlank() -> add("Stop ${selectedStop.stopLetter}")
                                selectedStop.bay.isNotBlank() && !selectedStop.bay.equals("Bus Stop", ignoreCase = true) -> add(selectedStop.bay)
                            }
                            if (selectedStop.streetHint.isNotBlank() && !selectedStop.streetHint.startsWith("TfL Bus Stop")) {
                                add(selectedStop.streetHint)
                            }
                            add(if (selectedStop.isTrainStation) "Tap for calling stops" else "Tap for stops")
                        }.distinct().joinToString(" • ")
                        Text(
                            text = cleanSubtitle,
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(
                        onClick = onManualRefresh,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = TransitIcons.Refresh,
                            contentDescription = "Refresh live bus times",
                            tint = if (uiState.isRefreshingArrivals) colors.livePositive else colors.textSecondary,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    IconButton(
                        onClick = onToggleSaveStop,
                        modifier = Modifier.size(40.dp)
                    ) {
                        val isSaved = uiState.isSelectedStopSaved
                        Icon(
                            imageVector = if (isSaved) TransitIcons.BookmarkFilled else TransitIcons.BookmarkOutline,
                            contentDescription = if (isSaved) "Remove saved stop" else "Save stop",
                            tint = if (isSaved) colors.livePositive else colors.textSecondary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Combined disruption / notice box (TfL + National Rail stacked neatly) — compact by default, tap to expand
                    val nrMessages = if (selectedStop.isTrainStation && uiState.arrivalsForSelectedStop.any { it.id.startsWith("nr_") }) {
                        com.buslivetimes.app.data.NationalRailClient.getStationMessages(selectedStop.name)
                    } else emptyList()
                    val tflNotices = if (uiState.showClosureBadges) uiState.selectedStopNotices else emptyList()
                    val totalNoticeCount = tflNotices.size + nrMessages.size
                    if (totalNoticeCount > 0) {
                        item(key = "stop_notices") {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { noticeExpanded = !noticeExpanded },
                                shape = RoundedCornerShape(12.dp),
                                color = colors.delayWarningContainer,
                                border = BorderStroke(1.dp, colors.delayWarning.copy(alpha = 0.7f))
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    tflNotices.forEachIndexed { idx, notice ->
                                        Column {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = notice.category.uppercase(),
                                                    color = colors.delayWarning,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    letterSpacing = 0.7.sp
                                                )
                                                if (idx == 0) {
                                                    Text(
                                                        text = if (noticeExpanded) "Less" else "More",
                                                        color = colors.delayWarning,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = notice.description,
                                                color = colors.textPrimary,
                                                fontSize = 12.sp,
                                                maxLines = if (noticeExpanded) Int.MAX_VALUE else 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (idx < tflNotices.lastIndex || nrMessages.isNotEmpty()) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(1.dp)
                                                    .background(colors.delayWarning.copy(alpha = 0.25f))
                                            )
                                        }
                                    }
                                    nrMessages.forEachIndexed { idx, msg ->
                                        Column {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "NATIONAL RAIL NOTICE",
                                                    color = colors.delayWarning,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    letterSpacing = 0.7.sp
                                                )
                                                if (tflNotices.isEmpty() && idx == 0) {
                                                    Text(
                                                        text = if (noticeExpanded) "Less" else "More",
                                                        color = colors.delayWarning,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = msg,
                                                color = colors.textPrimary,
                                                fontSize = 12.sp,
                                                maxLines = if (noticeExpanded) Int.MAX_VALUE else 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (idx < nrMessages.lastIndex) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(1.dp)
                                                    .background(colors.delayWarning.copy(alpha = 0.25f))
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Additional Stop Info Card (walk time, facilities, serving routes)
                    item(key = "stop_info_card") {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = colors.cardElevated,
                            border = BorderStroke(1.dp, colors.cardBorder)
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = TransitIcons.MyLocation,
                                        contentDescription = "Distance",
                                        tint = Color(0xFF2563EB),
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = LocationHelper.formatWalkDistance(selectedStop.distanceMeters),
                                        color = colors.textPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                }

                                if (selectedStop.servingRoutes.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        val activeFilters = uiState.selectedRoutesForCurrentStop
                                        items(selectedStop.servingRoutes.take(6)) { num ->
                                            val isSelected = activeFilters.isEmpty() || num.uppercase() in activeFilters
                                            Surface(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable { onToggleRouteFilter(num) },
                                                shape = RoundedCornerShape(8.dp),
                                                color = if (isSelected) {
                                                    if (activeFilters.isNotEmpty()) colors.accentCta else colors.chipSelectedBg
                                                } else {
                                                    colors.cardSurface
                                                },
                                                border = BorderStroke(
                                                    width = 1.dp,
                                                    color = if (isSelected) {
                                                        if (activeFilters.isNotEmpty()) colors.accentCta else colors.chipSelectedBorder.copy(alpha = 0.5f)
                                                    } else {
                                                        colors.cardBorder
                                                    }
                                                )
                                            ) {
                                                Text(
                                                    text = num,
                                                    color = if (isSelected) {
                                                        if (activeFilters.isNotEmpty()) colors.onAccentCta else colors.chipSelectedText
                                                    } else {
                                                        colors.textSecondary.copy(alpha = 0.65f)
                                                    },
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(6.dp))

                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(selectedStop.facilities) { facility ->
                                        val isShelterCue = uiState.showShelterIndicator &&
                                            (facility.equals("Shelter", ignoreCase = true) || facility.equals("Open air", ignoreCase = true))
                                        if (!uiState.showShelterIndicator &&
                                            (facility.equals("Shelter", ignoreCase = true) || facility.equals("Open air", ignoreCase = true))
                                        ) {
                                            return@items
                                        }
                                        val chipBg = when {
                                            isShelterCue && facility.equals("Shelter", ignoreCase = true) -> colors.livePositiveContainer
                                            isShelterCue && facility.equals("Open air", ignoreCase = true) -> colors.delayWarningContainer
                                            else -> colors.cardSurface
                                        }
                                        val chipFg = when {
                                            isShelterCue && facility.equals("Shelter", ignoreCase = true) -> colors.livePositive
                                            isShelterCue && facility.equals("Open air", ignoreCase = true) -> colors.delayWarning
                                            else -> colors.textSecondary
                                        }
                                        val chipLabel = when {
                                            isShelterCue && facility.equals("Shelter", ignoreCase = true) -> "Sheltered"
                                            isShelterCue && facility.equals("Open air", ignoreCase = true) -> "No shelter"
                                            else -> facility
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = chipBg,
                                            border = BorderStroke(
                                                0.5.dp,
                                                if (isShelterCue) chipFg.copy(alpha = 0.5f) else colors.cardBorder
                                            )
                                        ) {
                                            Text(
                                                text = chipLabel,
                                                color = chipFg,
                                                fontSize = 10.sp,
                                                fontWeight = if (isShelterCue) FontWeight.Bold else FontWeight.Medium,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    if (uiState.showSmsShortcut && !selectedStop.isTrainStation && selectedStop.stopCode.isNotBlank()) {
                                        item {
                                            Surface(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(999.dp))
                                                    .clickable {
                                                        val smsIntent = Intent(
                                                            Intent.ACTION_SENDTO,
                                                            Uri.parse("smsto:87287")
                                                        ).apply {
                                                            putExtra("sms_body", selectedStop.stopCode)
                                                        }
                                                        runCatching { context.startActivity(smsIntent) }
                                                    },
                                                shape = RoundedCornerShape(999.dp),
                                                color = colors.chipSelectedBg,
                                                border = BorderStroke(0.5.dp, colors.chipSelectedBorder)
                                            ) {
                                                Text(
                                                    text = "SMS 87287",
                                                    color = colors.chipSelectedText,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item(key = "stop_updated_row") {
                        val sourceLabel = remember(uiState.arrivalsForSelectedStop, uiState.isShowingOfflineCache) {
                            if (uiState.isShowingOfflineCache) return@remember null
                            val items = uiState.arrivalsForSelectedStop
                            if (items.isEmpty()) return@remember null
                            val labels = buildList {
                                if (items.any { !it.id.startsWith("nr_") && !it.id.startsWith("rtt_") && !it.id.startsWith("bt_") && !it.id.startsWith("osm_") }) add("TfL")
                                if (items.any { it.id.startsWith("nr_") }) add("Rail Data")
                                if (items.any { it.id.startsWith("rtt_") }) add("RTT")
                                if (items.any { it.id.startsWith("bt_") }) add("bustimes")
                                if (items.any { it.id.startsWith("osm_") }) add("OSM")
                            }
                            if (labels.isNotEmpty()) labels.joinToString(" • ") else null
                        }
                        if (uiState.stopsErrorMessage != null) {
                            Text(
                                text = uiState.stopsErrorMessage,
                                color = colors.delayWarning,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 2.dp)
                            )
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = when {
                                        uiState.isRefreshingArrivals -> "Refreshing live times…"
                                        uiState.isShowingOfflineCache -> "Offline • Showing cached times"
                                        else -> "Updated ${uiState.lastUpdatedSecondsAgo}s ago • Auto-refresh 30s"
                                    },
                                    color = if (uiState.isShowingOfflineCache) colors.delayWarning else colors.textSecondary,
                                    fontSize = 11.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                if (sourceLabel != null) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = colors.cardElevated,
                                        border = BorderStroke(1.dp, colors.cardBorder)
                                    ) {
                                        Text(
                                            text = sourceLabel,
                                            color = colors.textSecondary,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    val stopArrivals = uiState.arrivalsForSelectedStop
                    if (stopArrivals.isEmpty() && selectedStop.isTrainStation) {
                        item {
                            val context = LocalContext.current
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                color = colors.cardElevated,
                                border = BorderStroke(1.dp, colors.cardBorder)
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text(
                                        text = if (uiState.nationalRailToken.isBlank()) {
                                            "Add your free National Rail OpenLDBWS token in Options to show live Southeastern/Thameslink times right inside the app, or use the quick links below:"
                                        } else {
                                            "No live departures returned right now. You can check the live boards directly below:"
                                        },
                                        color = colors.textSecondary,
                                        fontSize = 12.sp
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Button(
                                        onClick = {
                                            val url = "https://tfl.gov.uk/national-rail/stop/${selectedStop.id}/"
                                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                            runCatching { context.startActivity(intent) }
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color(0xFF6366F1),
                                            contentColor = Color.White
                                        )
                                    ) {
                                        Text(
                                            text = "Open live departures on TfL",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    OutlinedButton(
                                        onClick = {
                                            val slug = selectedStop.name
                                                .lowercase()
                                                .replace(" rail station", "")
                                                .replace(" station", "")
                                                .replace(Regex("[^a-z0-9]+"), "-")
                                                .trim('-')
                                            val url = "https://www.nationalrail.co.uk/stations/$slug/"
                                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                            runCatching { context.startActivity(intent) }
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, colors.cardBorder)
                                    ) {
                                        Text(
                                            text = "Fallback: Open on National Rail",
                                            color = colors.textPrimary,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    } else if (stopArrivals.isEmpty()) {
                        item {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                color = colors.cardElevated,
                                border = BorderStroke(1.dp, colors.cardBorder)
                            ) {
                                Text(
                                    text = if (uiState.isRefreshingArrivals) {
                                        "Checking live departures for ${selectedStop.name}…"
                                    } else {
                                        "No live buses due at ${selectedStop.name} right now."
                                    },
                                    color = colors.textSecondary,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }
                    } else if (selectedStop.isTrainStation) {
                        item(key = "train_filter_bar") {
                            OutlinedTextField(
                                value = trainFilterQuery,
                                onValueChange = { trainFilterQuery = it },
                                placeholder = {
                                    Text(
                                        text = "Filter destination, platform or operator…",
                                        fontSize = 12.sp,
                                        color = colors.textSecondary,
                                        maxLines = 1
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = TransitIcons.Search,
                                        contentDescription = null,
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                trailingIcon = if (trainFilterQuery.isNotBlank()) {
                                    {
                                        Text(
                                            text = "×",
                                            color = colors.textSecondary,
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier
                                                .clickable { trainFilterQuery = "" }
                                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                } else null,
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )
                        }

                        val q = trainFilterQuery.trim()
                        val filteredTrains = if (q.isEmpty()) {
                            stopArrivals
                        } else {
                            stopArrivals.filter {
                                it.destination.contains(q, ignoreCase = true) ||
                                    it.bay.contains(q, ignoreCase = true) ||
                                    it.routeNumber.contains(q, ignoreCase = true) ||
                                    it.originName.contains(q, ignoreCase = true)
                            }
                        }

                        if (filteredTrains.isEmpty()) {
                            item(key = "train_filter_empty") {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    color = colors.cardElevated,
                                    border = BorderStroke(1.dp, colors.cardBorder)
                                ) {
                                    Text(
                                        text = "No trains matching \"$q\".",
                                        color = colors.textSecondary,
                                        fontSize = 12.sp,
                                        modifier = Modifier.padding(14.dp)
                                    )
                                }
                            }
                        }

                        // Group train departures by platform header, sorted numerically (Platform 1, 2, ... 10, 11)
                        val platformComparator = compareBy<String>(
                            { if (it.contains("TBC", ignoreCase = true) || it.contains("Live Departures", ignoreCase = true)) 1 else 0 },
                            { Regex("\\d+").find(it)?.value?.toIntOrNull() ?: 999 },
                            { it }
                        )
                        val byPlatform = filteredTrains
                            .groupBy { it.bay.ifBlank { "Station Departures" } }
                            .toSortedMap(platformComparator)

                        byPlatform.forEach { (platformHeader, platformTrains) ->
                            item(key = "plat_$platformHeader") {
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 4.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    color = colors.cardElevated,
                                    border = BorderStroke(0.6.dp, colors.cardBorder)
                                ) {
                                    Text(
                                        text = platformHeader,
                                        color = colors.textPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }
                            val grouped = platformTrains
                                .groupBy { "${it.routeNumber.uppercase()}|${it.destination.lowercase()}" }
                                .values
                                .map { list -> list.sortedBy { it.etaSeconds } }
                                .sortedBy { it.first().etaSeconds }

                            itemsIndexed(grouped, key = { idx, group -> "${platformHeader}_${group.first().id}_$idx" }) { _, group ->
                                val primary = group.first()
                                val following = group.drop(1).map { it.etaMinutes }
                                MapArrivalCard(
                                    arrival = primary,
                                    isTracked = group.any { it.id == uiState.trackedArrivalId },
                                    followingEtaMinutes = following,
                                    walkMinutes = LocationHelper.estimateWalkMinutes(selectedStop.distanceMeters),
                                    showLeaveNow = uiState.showLeaveNow,
                                    showLiveScheduledBadge = uiState.showLiveScheduledBadge,
                                    onClick = { onOpenDetail(primary.id) }
                                )
                            }
                        }
                    } else {
                        // Group arrivals by route + destination so each route reads:
                        // [229] Thamesmead  •  Due  /  then 11, 16, 26 min
                        val groupedArrivals = stopArrivals
                            .groupBy { "${it.routeNumber.uppercase()}|${it.destination.lowercase()}" }
                            .values
                            .map { list -> list.sortedBy { it.etaSeconds } }
                            .sortedBy { it.first().etaSeconds }

                        itemsIndexed(groupedArrivals, key = { idx, group -> "${group.first().id}_$idx" }) { _, group ->
                            val primary = group.first()
                            val following = group.drop(1).map { it.etaMinutes }
                            MapArrivalCard(
                                arrival = primary,
                                isTracked = group.any { it.id == uiState.trackedArrivalId },
                                followingEtaMinutes = following,
                                walkMinutes = LocationHelper.estimateWalkMinutes(selectedStop.distanceMeters),
                                showLeaveNow = uiState.showLeaveNow,
                                showLiveScheduledBadge = uiState.showLiveScheduledBadge,
                                onClick = { onOpenDetail(primary.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FloatingSearchHeader(
    query: String,
    onQueryChange: (String) -> Unit,
    isDarkMode: Boolean,
    onToggleDarkMode: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TransitTheme.colors
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(999.dp),
        color = colors.cardSurface.copy(alpha = if (colors.isDark) 0.94f else 0.96f),
        border = BorderStroke(1.dp, colors.cardBorder),
        shadowElevation = if (colors.isDark) 0.dp else 6.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = TransitIcons.Search,
                contentDescription = "Search",
                tint = colors.textSecondary,
                modifier = Modifier.size(19.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Box(modifier = Modifier.weight(1f)) {
                if (query.isEmpty()) {
                    Text(
                        text = "Where to or stop ID?",
                        color = colors.textSecondary,
                        fontSize = 15.sp
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = TextStyle(
                        color = colors.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Normal
                    ),
                    cursorBrush = SolidColor(colors.accentCta),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (query.isNotEmpty()) {
                IconButton(
                    onClick = { onQueryChange("") },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = TransitIcons.Close,
                        contentDescription = "Clear search",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Surface(
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onToggleDarkMode),
                shape = CircleShape,
                color = colors.cardElevated,
                border = BorderStroke(1.dp, colors.cardBorder)
            ) {
                Box(
                    modifier = Modifier.size(34.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isDarkMode) TransitIcons.Sun else TransitIcons.Moon,
                        contentDescription = if (isDarkMode) "Switch to Light Mode" else "Switch to Dark Mode",
                        tint = if (isDarkMode) colors.delayWarning else colors.textPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
