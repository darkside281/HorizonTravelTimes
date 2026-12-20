package com.buslivetimes.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.buslivetimes.app.data.BoardFilter
import com.buslivetimes.app.ui.components.DepartureBoardCard
import com.buslivetimes.app.ui.components.LivePulseDot
import com.buslivetimes.app.ui.components.TransitIcons
import com.buslivetimes.app.ui.main.TransitUiState
import com.buslivetimes.app.ui.theme.TransitTheme

/**
 * Concept C-inspired live departure board focused on bus times.
 * Supports both Light and OLED Dark modes.
 */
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

            Spacer(modifier = Modifier.height(12.dp))

            FloatingSearchHeader(
                query = uiState.searchQuery,
                onQueryChange = onSearchChange,
                isDarkMode = uiState.isDarkMode,
                onToggleDarkMode = onToggleDarkMode
            )

            if (!savedOnlyMode) {
                Spacer(modifier = Modifier.height(12.dp))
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

        if (arrivals.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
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
                        "Try clearing your search or choosing another filter chip."
                    },
                    color = colors.textSecondary,
                    fontSize = 13.sp
                )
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
