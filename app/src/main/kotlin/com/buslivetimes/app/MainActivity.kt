package com.buslivetimes.app

import android.Manifest
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.buslivetimes.app.data.AppPreferences
import com.buslivetimes.app.data.GitHubUpdateChecker
import com.buslivetimes.app.data.LocationHelper
import com.buslivetimes.app.data.MainTab
import com.buslivetimes.app.data.NationalRailClient
import com.buslivetimes.app.ui.TransitApp
import com.buslivetimes.app.ui.main.TransitViewModel
import com.buslivetimes.app.ui.theme.BusLiveTimesTheme

class MainActivity : ComponentActivity() {
    private val viewModel: TransitViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Clean up any leftover downloaded update APK from cache
        GitHubUpdateChecker.cleanupOldUpdateApk(this)
        NationalRailClient.init(this)

        // Restore persisted preferences across restarts and APK updates
        viewModel.setThemeMode(AppPreferences.getThemeMode(this))
        viewModel.setShowLiveBusesOnMap(AppPreferences.isShowLiveBusesEnabled(this))
        viewModel.setShowTrainStations(AppPreferences.isShowTrainStationsEnabled(this))
        viewModel.setShowSmsShortcut(AppPreferences.isShowSmsShortcutEnabled(this))
        viewModel.setShowLeaveNow(AppPreferences.isShowLeaveNowEnabled(this))
        viewModel.setShowClosureBadges(AppPreferences.isShowClosureBadgesEnabled(this))
        viewModel.setShowLiveScheduledBadge(AppPreferences.isShowLiveScheduledBadgeEnabled(this))
        val offlineEnabled = AppPreferences.isOfflineCacheEnabled(this)
        viewModel.setOfflineCacheEnabled(offlineEnabled)
        viewModel.setShowShelterIndicator(AppPreferences.isShowShelterIndicatorEnabled(this))
        viewModel.setLargerAccessibleText(AppPreferences.isLargerAccessibleTextEnabled(this))
        val weeklyCheckEnabled = AppPreferences.isWeeklyUpdateCheckEnabled(this)
        viewModel.setWeeklyUpdateCheckEnabled(weeklyCheckEnabled)
        viewModel.setUpdateAvailableTag(AppPreferences.getUpdateAvailableTag(this))
        viewModel.onPersistOfflineCache = { stops, arrivals ->
            if (AppPreferences.isOfflineCacheEnabled(this)) {
                if (stops.isNotEmpty()) AppPreferences.saveOfflineStopsCache(this, stops)
                if (arrivals.isNotEmpty()) AppPreferences.saveOfflineArrivalsCache(this, arrivals)
            }
        }
        if (offlineEnabled) {
            viewModel.restoreOfflineCache(
                AppPreferences.loadOfflineStopsCache(this),
                AppPreferences.loadOfflineArrivalsCache(this)
            )
        }
        viewModel.setSavedStops(AppPreferences.loadSavedStops(this))
        viewModel.setSelectedRoutesByStop(AppPreferences.loadSelectedRoutesByStop(this))
        viewModel.setNationalRailToken(AppPreferences.getNationalRailToken(this))
        viewModel.setBodsApiKey(AppPreferences.getBodsApiKey(this))
        viewModel.setRttCredentials(
            AppPreferences.getRttUsername(this),
            AppPreferences.getRttPassword(this)
        )
        viewModel.setNationalRailEnabled(AppPreferences.isNationalRailEnabled(this))
        viewModel.setBodsEnabled(AppPreferences.isBodsEnabled(this))
        viewModel.setRttEnabled(AppPreferences.isRttEnabled(this))

        enableEdgeToEdge()
        setContent {
            val context = LocalContext.current
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            val permissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestMultiplePermissions()
            ) { permissions ->
                val granted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                    permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
                viewModel.updateLocationPermission(granted)
                if (granted) {
                    LocationHelper.getLastKnownLocation(context)?.let(viewModel::updateUserLocation)
                }
            }

            // Check existing permission on launch & start live GPS updates when permitted
            LaunchedEffect(Unit) {
                val granted = LocationHelper.hasLocationPermission(context)
                viewModel.updateLocationPermission(granted)
                if (granted) {
                    LocationHelper.getLastKnownLocation(context)?.let(viewModel::updateUserLocation)
                } else {
                    permissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        )
                    )
                }

                // Quiet optional weekly background check for a newer GitHub release
                if (AppPreferences.isWeeklyUpdateCheckEnabled(context)) {
                    val lastCheck = AppPreferences.getLastUpdateCheckMs(context)
                    val sevenDaysMs = 7L * 24 * 60 * 60 * 1000
                    val now = System.currentTimeMillis()
                    if (now - lastCheck >= sevenDaysMs) {
                        val currentVersion = GitHubUpdateChecker.getCurrentVersionName(context)
                        GitHubUpdateChecker.checkLatestRelease().onSuccess { release ->
                            AppPreferences.setLastUpdateCheckMs(context, now)
                            val tag = if (GitHubUpdateChecker.isNewerVersion(release.versionClean, currentVersion)) {
                                release.tagName
                            } else null
                            AppPreferences.setUpdateAvailableTag(context, tag)
                            viewModel.setUpdateAvailableTag(tag)
                        }
                    }
                }
            }

            val lifecycleOwner = LocalLifecycleOwner.current
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_START -> viewModel.setAppForeground(true)
                        Lifecycle.Event.ON_STOP -> viewModel.setAppForeground(false)
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            // Battery optimisation: only run GPS updates while on the Map tab & app is visible
            DisposableEffect(uiState.hasLocationPermission, uiState.selectedTab, lifecycleOwner) {
                var stopUpdates: () -> Unit = {}
                val shouldRunGps = uiState.hasLocationPermission && uiState.selectedTab == MainTab.MAP
                val gpsObserver = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_START -> if (shouldRunGps) {
                            stopUpdates()
                            stopUpdates = LocationHelper.startLocationUpdates(context, viewModel::updateUserLocation)
                        }
                        Lifecycle.Event.ON_STOP -> {
                            stopUpdates()
                            stopUpdates = {}
                        }
                        else -> Unit
                    }
                }
                if (shouldRunGps && lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                    stopUpdates = LocationHelper.startLocationUpdates(context, viewModel::updateUserLocation)
                }
                lifecycleOwner.lifecycle.addObserver(gpsObserver)
                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(gpsObserver)
                    stopUpdates()
                }
            }

            LaunchedEffect(uiState.isDarkMode) {
                enableEdgeToEdge(
                    statusBarStyle = if (uiState.isDarkMode) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (uiState.isDarkMode) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    }
                )
            }

            val baseDensity = LocalDensity.current
            val effectiveDensity = if (uiState.largerAccessibleText) {
                Density(density = baseDensity.density, fontScale = baseDensity.fontScale * 1.15f)
            } else {
                baseDensity
            }
            CompositionLocalProvider(LocalDensity provides effectiveDensity) {
            BusLiveTimesTheme(themeMode = uiState.themeMode, darkTheme = uiState.isDarkMode) {
                TransitApp(
                    uiState = uiState,
                    onSelectTab = viewModel::selectTab,
                    onSearchChange = viewModel::updateSearchQuery,
                    onToggleDarkMode = {
                        viewModel.toggleDarkMode()
                        AppPreferences.setThemeMode(context, viewModel.uiState.value.themeMode)
                    },
                    onSelectStop = viewModel::selectStop,
                    onSelectFilter = viewModel::selectFilter,
                    onToggleSave = viewModel::toggleSaved,
                    onToggleTrack = viewModel::toggleTrackBus,
                    onOpenDetail = viewModel::openDetail,
                    onCloseDetail = viewModel::closeDetail,
                    onRequestLocation = {
                        if (LocationHelper.hasLocationPermission(context)) {
                            viewModel.updateLocationPermission(true)
                            val loc = LocationHelper.getLastKnownLocation(context)
                            if (loc != null) {
                                viewModel.updateUserLocation(loc, forceRefresh = true)
                            } else {
                                viewModel.requestRecenterMap()
                            }
                        } else {
                            permissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        }
                    },
                    onManualRefresh = viewModel::manualRefreshSelectedStop,
                    onToggleSaveStop = { stop ->
                        val updated = viewModel.toggleSaveStop(stop)
                        AppPreferences.saveStops(context, updated)
                    },
                    onOpenSavedStopOnMap = viewModel::openSavedStopOnMap,
                    onToggleShowLiveBuses = {
                        val enabled = viewModel.toggleShowLiveBusesOnMap()
                        AppPreferences.setShowLiveBusesEnabled(context, enabled)
                    },
                    onToggleShowTrainStations = {
                        val enabled = viewModel.toggleShowTrainStations()
                        AppPreferences.setShowTrainStationsEnabled(context, enabled)
                    },
                    onToggleShowSmsShortcut = {
                        val enabled = viewModel.toggleShowSmsShortcut()
                        AppPreferences.setShowSmsShortcutEnabled(context, enabled)
                    },
                    onToggleShowLeaveNow = {
                        val enabled = viewModel.toggleShowLeaveNow()
                        AppPreferences.setShowLeaveNowEnabled(context, enabled)
                    },
                    onToggleShowClosureBadges = {
                        val enabled = viewModel.toggleShowClosureBadges()
                        AppPreferences.setShowClosureBadgesEnabled(context, enabled)
                    },
                    onToggleShowLiveScheduledBadge = {
                        val enabled = viewModel.toggleShowLiveScheduledBadge()
                        AppPreferences.setShowLiveScheduledBadgeEnabled(context, enabled)
                    },
                    onToggleOfflineCacheEnabled = {
                        val enabled = viewModel.toggleOfflineCacheEnabled()
                        AppPreferences.setOfflineCacheEnabled(context, enabled)
                    },
                    onToggleShowShelterIndicator = {
                        val enabled = viewModel.toggleShowShelterIndicator()
                        AppPreferences.setShowShelterIndicatorEnabled(context, enabled)
                    },
                    onToggleLargerAccessibleText = {
                        val enabled = viewModel.toggleLargerAccessibleText()
                        AppPreferences.setLargerAccessibleTextEnabled(context, enabled)
                    },
                    onToggleWeeklyUpdateCheck = {
                        val enabled = viewModel.toggleWeeklyUpdateCheckEnabled()
                        AppPreferences.setWeeklyUpdateCheckEnabled(context, enabled)
                    },
                    onClearOfflineCache = {
                        AppPreferences.clearOfflineCache(context)
                        viewModel.clearOfflineCacheState()
                    },
                    onBackupRestored = {
                        viewModel.setThemeMode(AppPreferences.getThemeMode(context))
                        viewModel.setShowLiveBusesOnMap(AppPreferences.isShowLiveBusesEnabled(context))
                        viewModel.setShowTrainStations(AppPreferences.isShowTrainStationsEnabled(context))
                        viewModel.setShowSmsShortcut(AppPreferences.isShowSmsShortcutEnabled(context))
                        viewModel.setShowLeaveNow(AppPreferences.isShowLeaveNowEnabled(context))
                        viewModel.setShowClosureBadges(AppPreferences.isShowClosureBadgesEnabled(context))
                        viewModel.setShowLiveScheduledBadge(AppPreferences.isShowLiveScheduledBadgeEnabled(context))
                        viewModel.setOfflineCacheEnabled(AppPreferences.isOfflineCacheEnabled(context))
                        viewModel.setShowShelterIndicator(AppPreferences.isShowShelterIndicatorEnabled(context))
                        viewModel.setLargerAccessibleText(AppPreferences.isLargerAccessibleTextEnabled(context))
                        viewModel.setWeeklyUpdateCheckEnabled(AppPreferences.isWeeklyUpdateCheckEnabled(context))
                        viewModel.setSavedStops(AppPreferences.loadSavedStops(context))
                        viewModel.setSelectedRoutesByStop(AppPreferences.loadSelectedRoutesByStop(context))
                        viewModel.setNationalRailToken(AppPreferences.getNationalRailToken(context))
                        viewModel.setBodsApiKey(AppPreferences.getBodsApiKey(context))
                        viewModel.setRttCredentials(
                            AppPreferences.getRttUsername(context),
                            AppPreferences.getRttPassword(context)
                        )
                    },
                    onUpdateBadgeChanged = { tag ->
                        AppPreferences.setUpdateAvailableTag(context, tag)
                        AppPreferences.setLastUpdateCheckMs(context, System.currentTimeMillis())
                        viewModel.setUpdateAvailableTag(tag)
                    },
                    onToggleRouteFilter = { routeNum ->
                        val updated = viewModel.toggleRouteForSelectedStop(routeNum)
                        AppPreferences.saveSelectedRoutesByStop(context, updated)
                    },
                    onSaveNationalRailToken = { token ->
                        viewModel.setNationalRailToken(token)
                        AppPreferences.setNationalRailToken(context, token)
                    },
                    onSaveBodsApiKey = { key ->
                        viewModel.setBodsApiKey(key)
                        AppPreferences.setBodsApiKey(context, key)
                    },
                    onSaveRttCredentials = { user, pass ->
                        viewModel.setRttCredentials(user, pass)
                        AppPreferences.setRttUsername(context, user)
                        AppPreferences.setRttPassword(context, pass)
                    },
                    onToggleNationalRailEnabled = {
                        val next = viewModel.toggleNationalRailEnabled()
                        AppPreferences.setNationalRailEnabled(context, next)
                    },
                    onToggleBodsEnabled = {
                        val next = viewModel.toggleBodsEnabled()
                        AppPreferences.setBodsEnabled(context, next)
                    },
                    onToggleRttEnabled = {
                        val next = viewModel.toggleRttEnabled()
                        AppPreferences.setRttEnabled(context, next)
                    },
                    onSelectSearchSuggestion = viewModel::selectSearchSuggestion,
                    onRefreshBoardAndStatuses = viewModel::refreshBoardAndStatuses,
                    onRefreshAllSaved = viewModel::refreshAllSavedStops,
                    onMapCenterChanged = viewModel::onMapCenterMoved,
                    onSearchThisArea = viewModel::searchStopsAtMapCenter,
                    onSelectThemeMode = { mode ->
                        viewModel.setThemeMode(mode)
                        AppPreferences.setThemeMode(context, mode)
                    }
                )
            }
            }
        }
    }
}
