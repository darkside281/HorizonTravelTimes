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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.buslivetimes.app.data.BoardFilter
import com.buslivetimes.app.data.ServiceLineStatus
import com.buslivetimes.app.ui.components.DepartureBoardCard
import com.buslivetimes.app.ui.components.LivePulseDot
import com.buslivetimes.app.ui.components.TransitIcons
import com.buslivetimes.app.ui.main.TransitUiState
import com.buslivetimes.app.ui.theme.TransitTheme

/**
 * Concept C-inspired live departure board with TfL Service Status badges
 * and pull-to-refresh. Supports both Light and OLED Dark modes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveBoardScreen(
    uiState: TransitUiState,
    savedOnlyMode: Boolean,
    onSearchChange: (String) -> Unit,
    onToggleDarkMode: () -> Unit,
    onSelectFilter: (BoardFilter) -> Unit,
    onToggleSave: (String) -> Unit,
    onOpenDetail: (String) -> Unit,
    onManualRefresh: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = TransitTheme.colors
    val arrivals = if (savedOnlyMode) uiState.savedArrivals else uiState.filteredBoardArrivals
    var expandedStatus by remember { mutableStateOf<ServiceLineStatus?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        // Header + Search + Dark mode switch
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = if (savedOnlyMode) "Saved Bus Times" else "Live Departures",
                        color = colors.textPrimary,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LivePulseDot(color = colors.livePositive, sizeDp = 7)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (uiState.isRefreshingArrivals) {
                                "Refreshing live TfL times…"
                            } else {
                                "${arrivals.size} bus${if (arrivals.size == 1) "" else "es"} • Updated ${uiState.lastUpdatedSecondsAgo}s ago"
                            },
                            color = colors.textSecondary,
                            fontSize = 12.sp
                        )
                    }
                }
                IconButton(onClick = onManualRefresh) {
                    Icon(
                        imageVector = TransitIcons.Refresh,
                        contentDescription = "Refresh live departures",
                        tint = if (uiState.isRefreshingArrivals) colors.livePositive else colors.textSecondary
                    )
                }
            }

            // Live TfL Service Status Strip (#1)
            if (!savedOnlyMode && uiState.serviceStatuses.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(uiState.serviceStatuses.take(10), key = { it.id }) { line ->
                        val isGood = line.statusSeverityDescription.equals("Good Service", ignoreCase = true)
                        val dotColor = when {
                            isGood -> colors.livePositive
                            line.statusSeverityDescription.contains("Severe", ignoreCase = true) -> Color(0xFFEF4444)
                            else -> colors.delayWarning
                        }
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable {
                                    expandedStatus = if (expandedStatus?.id == line.id) null else line
                                },
                            shape = RoundedCornerShape(999.dp),
                            color = colors.cardSurface,
                            border = BorderStroke(1.dp, if (isGood) colors.cardBorder else dotColor.copy(alpha = 0.7f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(dotColor)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "${line.name}: ${if (isGood) "Good" else line.statusSeverityDescription}",
                                    color = if (isGood) colors.textPrimary else dotColor,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                expandedStatus?.let { status ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { expandedStatus = null },
                        shape = RoundedCornerShape(12.dp),
                        color = colors.cardElevated,
                        border = BorderStroke(1.dp, colors.cardBorder)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = "${status.name} — ${status.statusSeverityDescription}",
                                color = colors.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            if (!status.reason.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = status.reason,
                                    color = colors.textSecondary,
                                    fontSize = 11.sp,
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            FloatingSearchHeader(
                query = uiState.searchQuery,
                onQueryChange = onSearchChange,
                isDarkMode = uiState.isDarkMode,
                onToggleDarkMode = onToggleDarkMode
            )

            if (!savedOnlyMode) {
                Spacer(modifier = Modifier.height(10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(BoardFilter.entries) { filter ->
                        val selected = uiState.selectedFilter == filter
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { onSelectFilter(filter) },
                            shape = RoundedCornerShape(999.dp),
                            color = if (selected) colors.chipSelectedBg else colors.cardSurface,
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (selected) colors.chipSelectedBorder else colors.cardBorder
                            )
                        ) {
                            Text(
                                text = filter.label,
                                color = if (selected) colors.chipSelectedText else colors.textSecondary,
                                fontSize = 13.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }
        }

        // Pull-to-refresh wrapping departure feed (#3)
        PullToRefreshBox(
            isRefreshing = uiState.isRefreshingArrivals,
            onRefresh = onManualRefresh,
            modifier = Modifier.fillMaxSize()
        ) {
            if (arrivals.isEmpty()) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    item {
                        Text(
                            text = if (savedOnlyMode) "No saved buses yet" else "No matching buses",
                            color = colors.textPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (savedOnlyMode) {
                                "Tap the bookmark icon on any departure card to pin it here."
                            } else {
                                "Pull down to refresh or try clearing your search filter."
                            },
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
                    items(arrivals, key = { it.id }) { arrival ->
                        DepartureBoardCard(
                            arrival = arrival,
                            isSaved = arrival.id in uiState.savedIds,
                            isTracked = arrival.id == uiState.trackedArrivalId,
                            onToggleSave = { onToggleSave(arrival.id) },
                            onClick = { onOpenDetail(arrival.id) }
                        )
                    }
                    item { Spacer(modifier = Modifier.height(12.dp)) }
                }
            }
        }
    }
}
