package com.buslivetimes.app.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.buslivetimes.app.data.AppPreferences
import com.buslivetimes.app.data.LocationHelper
import com.buslivetimes.app.data.RouteStop
import com.buslivetimes.app.ui.components.LivePulseDot
import com.buslivetimes.app.ui.components.TransitIcons
import com.buslivetimes.app.ui.main.TransitUiState
import com.buslivetimes.app.ui.theme.TransitTheme
import com.buslivetimes.app.widget.HorizonStopWidgetProvider

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedStopsScreen(
    uiState: TransitUiState,
    onOpenStopOnMap: (RouteStop) -> Unit,
    onRemoveSavedStop: (RouteStop) -> Unit,
    onRefreshAllSaved: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = TransitTheme.colors
    val context = LocalContext.current
    val savedStops = uiState.savedStops
    var pinnedWidgetId by remember { mutableStateOf(AppPreferences.getWidgetStopId(context)) }
    var stopAliases by remember { mutableStateOf(AppPreferences.getSavedStopAliases(context)) }
    var renamingStop by remember { mutableStateOf<RouteStop?>(null) }

    renamingStop?.let { target ->
        var draftName by remember(target.id) { mutableStateOf(stopAliases[target.id].orEmpty()) }
        AlertDialog(
            onDismissRequest = { renamingStop = null },
            containerColor = colors.cardSurface,
            title = {
                Text(
                    text = "Custom name",
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column {
                    Text(
                        text = "${target.name} — ${target.bay}",
                        color = colors.textSecondary,
                        fontSize = 12.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = draftName,
                        onValueChange = { draftName = it },
                        placeholder = { Text("e.g. Home, Work, School run", fontSize = 13.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (stopAliases.containsKey(target.id)) {
                        TextButton(
                            onClick = {
                                AppPreferences.setSavedStopAlias(context, target.id, "")
                                stopAliases = AppPreferences.getSavedStopAliases(context)
                                renamingStop = null
                            }
                        ) {
                            Text("Reset", color = colors.delayWarning)
                        }
                    }
                    TextButton(onClick = { renamingStop = null }) {
                        Text("Cancel", color = colors.textSecondary)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        AppPreferences.setSavedStopAlias(context, target.id, draftName)
                        stopAliases = AppPreferences.getSavedStopAliases(context)
                        renamingStop = null
                    }
                ) {
                    Text("Save", color = colors.livePositive, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Saved Stops",
                    color = colors.textPrimary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LivePulseDot(color = colors.livePositive, sizeDp = 7)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (uiState.isRefreshingSaved) {
                            "Refreshing all saved stops…"
                        } else {
                            "${savedStops.size} saved stop${if (savedStops.size == 1) "" else "s"} • Pull to refresh"
                        },
                        color = colors.textSecondary,
                        fontSize = 12.sp
                    )
                }
            }

            if (savedStops.isNotEmpty()) {
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(onClick = onRefreshAllSaved),
                    shape = RoundedCornerShape(999.dp),
                    color = colors.chipSelectedBg,
                    border = BorderStroke(1.dp, colors.chipSelectedBorder.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = TransitIcons.Refresh,
                            contentDescription = "Refresh all saved stops",
                            tint = colors.chipSelectedText,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "Refresh All",
                            color = colors.chipSelectedText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        PullToRefreshBox(
            isRefreshing = uiState.isRefreshingSaved,
            onRefresh = onRefreshAllSaved,
            modifier = Modifier.fillMaxSize()
        ) {
            if (savedStops.isEmpty()) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    item {
                        Icon(
                            imageVector = TransitIcons.BookmarkOutline,
                            contentDescription = "No saved stops",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(40.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "No saved bus stops yet",
                            color = colors.textPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Tap the bookmark icon on any stop in the Map tab to save it here.",
                            color = colors.textSecondary,
                            fontSize = 13.sp
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(savedStops, key = { it.id }) { stop ->
                        val stopArrivals = uiState.arrivals
                            .filter { it.stopId == stop.id }
                            .sortedBy { it.etaSeconds }
                            .take(3)
                        val nextBus = stopArrivals.firstOrNull()
                        val isStopClosed = uiState.showClosureBadges && stop.id in uiState.closedStopIds
                        val lineDisruptions = if (uiState.showClosureBadges) {
                            uiState.serviceStatuses.filter { status ->
                                !status.statusSeverityDescription.equals("Good Service", ignoreCase = true) &&
                                    stop.servingRoutes.any { route ->
                                        val r = route.trim()
                                        r.length >= 2 && (
                                            status.name.equals(r, ignoreCase = true) ||
                                                status.id.equals(r, ignoreCase = true) ||
                                                (r.length >= 4 && status.name.contains(r, ignoreCase = true))
                                            )
                                    }
                            }.take(2)
                        } else {
                            emptyList()
                        }

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenStopOnMap(stop) },
                            shape = RoundedCornerShape(16.dp),
                            color = colors.cardSurface,
                            border = BorderStroke(1.dp, colors.cardBorder)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(
                                                when {
                                                    stop.isTrainStation -> Color(0xFF6366F1)
                                                    colors.isDark -> Color(0xFF103329)
                                                    else -> Color(0xFFDC2626)
                                                }
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = if (stop.isTrainStation) "T" else (stop.stopLetter ?: "B"),
                                            color = if (colors.isDark && !stop.isTrainStation) colors.livePositive else Color.White,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        val customName = stopAliases[stop.id]
                                        Text(
                                            text = customName ?: "${stop.name} — ${stop.bay}",
                                            color = colors.textPrimary,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (customName != null) {
                                            Text(
                                                text = "${stop.name} — ${stop.bay}",
                                                color = colors.textSecondary,
                                                fontSize = 11.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = if (nextBus != null) {
                                                "Next: ${nextBus.routeNumber} in ${nextBus.etaMinutes} min • ${nextBus.destination}"
                                            } else {
                                                stop.streetHint
                                            },
                                            color = if (nextBus != null) colors.livePositive else colors.textSecondary,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Surface(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .clickable { renamingStop = stop },
                                        shape = RoundedCornerShape(999.dp),
                                        color = colors.cardElevated,
                                        border = BorderStroke(1.dp, colors.cardBorder)
                                    ) {
                                        Text(
                                            text = "Rename",
                                            color = colors.textSecondary,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(5.dp))
                                    val isPinnedWidget = (pinnedWidgetId ?: savedStops.firstOrNull()?.id) == stop.id
                                    Surface(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .clickable {
                                                pinnedWidgetId = stop.id
                                                AppPreferences.setWidgetStopId(context, stop.id)
                                                HorizonStopWidgetProvider.triggerRefresh(context)
                                            },
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (isPinnedWidget) colors.chipSelectedBg else colors.cardElevated,
                                        border = BorderStroke(
                                            1.dp,
                                            if (isPinnedWidget) colors.chipSelectedBorder else colors.cardBorder
                                        )
                                    ) {
                                        Text(
                                            text = if (isPinnedWidget) "Widget ✓" else "Widget",
                                            color = if (isPinnedWidget) colors.chipSelectedText else colors.textSecondary,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(4.dp))
                                    IconButton(
                                        onClick = { onRemoveSavedStop(stop) },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(
                                            imageVector = TransitIcons.BookmarkFilled,
                                            contentDescription = "Remove saved stop",
                                            tint = colors.livePositive,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                if (isStopClosed || lineDisruptions.isNotEmpty()) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(bottom = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        if (isStopClosed) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(Color(0x28EF4444))
                                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                            ) {
                                                Text(
                                                    text = "STOP CLOSED",
                                                    color = Color(0xFFEF4444),
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    letterSpacing = 0.5.sp
                                                )
                                            }
                                        }
                                        lineDisruptions.forEach { disruption ->
                                            val isSevere = disruption.statusSeverityDescription.contains("severe", ignoreCase = true) ||
                                                disruption.statusSeverityDescription.contains("suspend", ignoreCase = true) ||
                                                disruption.statusSeverityDescription.contains("closed", ignoreCase = true)
                                            val bg = if (isSevere) Color(0x28EF4444) else colors.delayWarningContainer
                                            val fg = if (isSevere) Color(0xFFEF4444) else colors.delayWarning
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(bg)
                                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                            ) {
                                                Text(
                                                    text = "${disruption.name}: ${disruption.statusSeverityDescription}",
                                                    color = fg,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }

                                if (stopArrivals.isNotEmpty()) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(colors.cardElevated)
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        stopArrivals.forEach { bus ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(bus.routeColor)
                                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                                ) {
                                                    Text(
                                                        text = bus.routeNumber,
                                                        color = Color.White,
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                    text = bus.destination,
                                                    color = colors.textPrimary,
                                                    fontSize = 12.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Text(
                                                    text = bus.etaLabel,
                                                    color = colors.livePositive,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(colors.cardElevated)
                                            .padding(horizontal = 10.dp, vertical = 8.dp)
                                    ) {
                                        Text(
                                            text = if (uiState.isRefreshingSaved) {
                                                "Checking live TfL departures…"
                                            } else {
                                                "No live buses due right now • Updated ${uiState.lastUpdatedSecondsAgo}s ago"
                                            },
                                            color = colors.textSecondary,
                                            fontSize = 12.sp
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = LocationHelper.formatWalkDistance(stop.distanceMeters),
                                        color = colors.textSecondary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        stop.servingRoutes.take(4).forEach { num ->
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(colors.chipSelectedBg)
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    text = num,
                                                    color = colors.chipSelectedText,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item { Spacer(modifier = Modifier.height(16.dp)) }
                }
            }
        }
    }
}
