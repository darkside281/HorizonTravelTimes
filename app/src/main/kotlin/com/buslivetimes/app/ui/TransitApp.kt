package com.buslivetimes.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.buslivetimes.app.data.MainTab
import com.buslivetimes.app.data.RouteStop
import com.buslivetimes.app.data.StopSearchSuggestion
import com.buslivetimes.app.ui.components.TransitIcons
import com.buslivetimes.app.ui.main.TransitUiState
import com.buslivetimes.app.ui.screens.BusDetailScreen
import com.buslivetimes.app.ui.screens.JourneyPlannerScreen
import com.buslivetimes.app.ui.screens.LiveStatusScreen
import com.buslivetimes.app.ui.screens.MapExplorerScreen
import com.buslivetimes.app.ui.screens.OptionsScreen
import com.buslivetimes.app.ui.screens.SavedStopsScreen
import com.buslivetimes.app.ui.theme.AppThemeMode
import com.buslivetimes.app.ui.theme.BusLiveTimesTheme
import com.buslivetimes.app.ui.theme.TransitTheme

@Composable
fun TransitApp(
    uiState: TransitUiState,
    onSelectTab: (MainTab) -> Unit,
    onSearchChange: (String) -> Unit,
    onToggleDarkMode: () -> Unit,
    onSelectStop: (String) -> Unit,
    onSelectFilter: (com.buslivetimes.app.data.BoardFilter) -> Unit,
    onToggleSave: (String) -> Unit,
    onToggleTrack: (String) -> Unit,
    onOpenDetail: (String) -> Unit,
    onCloseDetail: () -> Unit,
    onRequestLocation: () -> Unit = {},
    onManualRefresh: () -> Unit = {},
    onToggleSaveStop: (RouteStop) -> Unit = {},
    onOpenSavedStopOnMap: (RouteStop) -> Unit = {},
    onToggleShowLiveBuses: () -> Unit = {},
    onToggleShowTrainStations: () -> Unit = {},
    onToggleShowSmsShortcut: () -> Unit = {},
    onToggleShowLeaveNow: () -> Unit = {},
    onToggleShowClosureBadges: () -> Unit = {},
    onToggleShowLiveScheduledBadge: () -> Unit = {},
    onToggleOfflineCacheEnabled: () -> Unit = {},
    onToggleShowShelterIndicator: () -> Unit = {},
    onToggleLargerAccessibleText: () -> Unit = {},
    onToggleWeeklyUpdateCheck: () -> Unit = {},
    onClearOfflineCache: () -> Unit = {},
    onBackupRestored: () -> Unit = {},
    onUpdateBadgeChanged: (String?) -> Unit = {},
    onToggleRouteFilter: (String) -> Unit = {},
    onSaveNationalRailToken: (String) -> Unit = {},
    onSaveBodsApiKey: (String) -> Unit = {},
    onSaveRttCredentials: (String, String) -> Unit = { _, _ -> },
    onToggleNationalRailEnabled: () -> Unit = {},
    onToggleBodsEnabled: () -> Unit = {},
    onToggleRttEnabled: () -> Unit = {},
    onSelectSearchSuggestion: (StopSearchSuggestion) -> Unit = {},
    onRefreshBoardAndStatuses: () -> Unit = {},
    onRefreshAllSaved: () -> Unit = {},
    onMapCenterChanged: (Double, Double, Double) -> Unit = { _, _, _ -> },
    onSearchThisArea: () -> Unit = {},
    onSelectThemeMode: (AppThemeMode) -> Unit = {}
) {
    val detail = uiState.detailArrival

    // Intercept hardware/gesture Back so users return to the previous screen instead of exiting.
    BackHandler(enabled = detail != null || uiState.selectedTab != MainTab.MAP) {
        if (detail != null) {
            onCloseDetail()
        } else {
            onSelectTab(MainTab.MAP)
        }
    }

    AnimatedContent(
        targetState = detail,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        contentKey = { it?.id },
        label = "detailTransition"
    ) { activeDetail ->
        if (activeDetail != null) {
            val nextSameRoute = uiState.arrivals
                .filter {
                    it.stopId == activeDetail.stopId &&
                        it.routeNumber.equals(activeDetail.routeNumber, ignoreCase = true) &&
                        it.id != activeDetail.id &&
                        it.etaSeconds > activeDetail.etaSeconds
                }
                .minByOrNull { it.etaSeconds }
            val headwayGapMinutes = nextSameRoute?.let {
                ((it.etaSeconds - activeDetail.etaSeconds) / 60).coerceAtLeast(0)
            }
            val matchingBustimes = uiState.trackedBustimesGps?.takeIf { gps ->
                activeDetail.vehicleId.isNotBlank() &&
                    gps.vehicleName.equals(activeDetail.vehicleId, ignoreCase = true)
            }
            BusDetailScreen(
                arrival = activeDetail,
                isSaved = activeDetail.id in uiState.savedIds,
                isTracked = activeDetail.id == uiState.trackedArrivalId,
                isDarkMode = uiState.isDarkMode,
                isRefreshing = uiState.isRefreshingArrivals,
                lastUpdatedSecondsAgo = uiState.lastUpdatedSecondsAgo,
                bustimesVehicle = matchingBustimes,
                nextBusGapMinutes = headwayGapMinutes,
                onToggleDarkMode = onToggleDarkMode,
                onToggleSave = { onToggleSave(activeDetail.id) },
                onToggleTrack = { onToggleTrack(activeDetail.id) },
                onManualRefresh = onManualRefresh,
                onBack = onCloseDetail
            )
        } else {
            Scaffold(
                containerColor = TransitTheme.colors.cardSurface,
                bottomBar = {
                    TransitBottomBar(
                        selectedTab = uiState.selectedTab,
                        hasUpdateBadge = uiState.updateAvailableTag != null,
                        onSelectTab = onSelectTab
                    )
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = innerPadding.calculateBottomPadding())
                ) {
                    when (uiState.selectedTab) {
                        MainTab.MAP -> MapExplorerScreen(
                            uiState = uiState,
                            onSearchChange = onSearchChange,
                            onToggleDarkMode = onToggleDarkMode,
                            onSelectStop = onSelectStop,
                            onOpenDetail = onOpenDetail,
                            onOpenBoardView = { onSelectTab(MainTab.SAVED) },
                            onToggleSaveStop = {
                                onToggleSaveStop(uiState.selectedStop)
                            },
                            onRequestLocation = onRequestLocation,
                            onManualRefresh = onManualRefresh,
                            onToggleRouteFilter = onToggleRouteFilter,
                            onSelectSearchSuggestion = onSelectSearchSuggestion,
                            onMapCenterChanged = onMapCenterChanged,
                            onSearchThisArea = onSearchThisArea
                        )

                        MainTab.PLAN -> JourneyPlannerScreen(
                            uiState = uiState
                        )

                        MainTab.STATUS -> LiveStatusScreen(
                            uiState = uiState,
                            onRefresh = onRefreshBoardAndStatuses
                        )

                        MainTab.SAVED -> SavedStopsScreen(
                            uiState = uiState,
                            onOpenStopOnMap = onOpenSavedStopOnMap,
                            onRemoveSavedStop = onToggleSaveStop,
                            onRefreshAllSaved = onRefreshAllSaved
                        )

                        MainTab.OPTIONS -> OptionsScreen(
                            uiState = uiState,
                            onToggleDarkMode = onToggleDarkMode,
                            onSelectThemeMode = onSelectThemeMode,
                            onToggleShowLiveBuses = onToggleShowLiveBuses,
                            onToggleShowTrainStations = onToggleShowTrainStations,
                            onToggleShowSmsShortcut = onToggleShowSmsShortcut,
                            onToggleShowLeaveNow = onToggleShowLeaveNow,
                            onToggleShowClosureBadges = onToggleShowClosureBadges,
                            onToggleShowLiveScheduledBadge = onToggleShowLiveScheduledBadge,
                            onToggleOfflineCacheEnabled = onToggleOfflineCacheEnabled,
                            onToggleShowShelterIndicator = onToggleShowShelterIndicator,
                            onToggleLargerAccessibleText = onToggleLargerAccessibleText,
                            onToggleWeeklyUpdateCheck = onToggleWeeklyUpdateCheck,
                            onClearOfflineCache = onClearOfflineCache,
                            onBackupRestored = onBackupRestored,
                            onUpdateBadgeChanged = onUpdateBadgeChanged,
                            onSaveNationalRailToken = onSaveNationalRailToken,
                            onSaveBodsApiKey = onSaveBodsApiKey,
                            onSaveRttCredentials = onSaveRttCredentials,
                            onToggleNationalRailEnabled = onToggleNationalRailEnabled,
                            onToggleBodsEnabled = onToggleBodsEnabled,
                            onToggleRttEnabled = onToggleRttEnabled
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TransitBottomBar(
    selectedTab: MainTab,
    hasUpdateBadge: Boolean = false,
    onSelectTab: (MainTab) -> Unit
) {
    val colors = TransitTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = colors.cardSurface,
        border = BorderStroke(0.5.dp, colors.cardBorder),
        shadowElevation = if (colors.isDark) 0.dp else 8.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            MainTab.entries.forEach { tab ->
                val selected = tab == selectedTab
                val icon = when (tab) {
                    MainTab.MAP -> TransitIcons.Map
                    MainTab.PLAN -> TransitIcons.RoutePlan
                    MainTab.STATUS -> TransitIcons.Refresh
                    MainTab.SAVED -> if (selected) TransitIcons.BookmarkFilled else TransitIcons.BookmarkOutline
                    MainTab.OPTIONS -> TransitIcons.Menu
                }
                val tint = if (selected) colors.chipSelectedText else colors.textSecondary

                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSelectTab(tab) }
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(
                                if (selected) colors.chipSelectedBg else androidx.compose.ui.graphics.Color.Transparent
                            )
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = tab.label,
                            tint = tint,
                            modifier = Modifier.size(21.dp)
                        )
                        if (tab == MainTab.OPTIONS && hasUpdateBadge) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(7.dp)
                                    .clip(androidx.compose.foundation.shape.CircleShape)
                                    .background(colors.livePositive)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = tab.label,
                        color = tint,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Preview(name = "Map Explorer Light", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
fun MapExplorerLightPreview() {
    BusLiveTimesTheme(darkTheme = false) {
        TransitApp(
            uiState = TransitUiState(isDarkMode = false, selectedTab = MainTab.MAP),
            onSelectTab = {}, onSearchChange = {}, onToggleDarkMode = {},
            onSelectStop = {}, onSelectFilter = {}, onToggleSave = {},
            onToggleTrack = {}, onOpenDetail = {}, onCloseDetail = {}
        )
    }
}

@Preview(name = "Map Explorer OLED Dark", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
fun MapExplorerDarkPreview() {
    BusLiveTimesTheme(darkTheme = true) {
        TransitApp(
            uiState = TransitUiState(isDarkMode = true, selectedTab = MainTab.MAP),
            onSelectTab = {}, onSearchChange = {}, onToggleDarkMode = {},
            onSelectStop = {}, onSelectFilter = {}, onToggleSave = {},
            onToggleTrack = {}, onOpenDetail = {}, onCloseDetail = {}
        )
    }
}

@Preview(name = "Live Board OLED Dark", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
fun LiveBoardDarkPreview() {
    BusLiveTimesTheme(darkTheme = true) {
        TransitApp(
            uiState = TransitUiState(isDarkMode = true, selectedTab = MainTab.STATUS),
            onSelectTab = {}, onSearchChange = {}, onToggleDarkMode = {},
            onSelectStop = {}, onSelectFilter = {}, onToggleSave = {},
            onToggleTrack = {}, onOpenDetail = {}, onCloseDetail = {}
        )
    }
}

@Preview(name = "Bus Detail OLED Dark", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
fun BusDetailDarkPreview() {
    BusLiveTimesTheme(darkTheme = true) {
        TransitApp(
            uiState = TransitUiState(isDarkMode = true, detailArrivalId = "a1"),
            onSelectTab = {}, onSearchChange = {}, onToggleDarkMode = {},
            onSelectStop = {}, onSelectFilter = {}, onToggleSave = {},
            onToggleTrack = {}, onOpenDetail = {}, onCloseDetail = {}
        )
    }
}
