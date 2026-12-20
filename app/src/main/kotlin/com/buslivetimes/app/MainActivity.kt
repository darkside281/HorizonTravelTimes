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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.buslivetimes.app.data.AppPreferences
import com.buslivetimes.app.data.GitHubUpdateChecker
import com.buslivetimes.app.data.LocationHelper
import com.buslivetimes.app.data.MainTab
import com.buslivetimes.app.ui.TransitApp
import com.buslivetimes.app.ui.main.TransitViewModel
import com.buslivetimes.app.ui.theme.BusLiveTimesTheme

class MainActivity : ComponentActivity() {
    private val viewModel: TransitViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Clean up any leftover downloaded update APK from cache
        GitHubUpdateChecker.cleanupOldUpdateApk(this)

        // Restore persisted preferences across restarts and APK updates
        viewModel.setThemeMode(AppPreferences.getThemeMode(this))
        viewModel.setShowLiveBusesOnMap(AppPreferences.isShowLiveBusesEnabled(this))
        viewModel.setShowTrainStations(AppPreferences.isShowTrainStationsEnabled(this))
        viewModel.setShowSmsShortcut(AppPreferences.isShowSmsShortcutEnabled(this))
        viewModel.setSavedStops(AppPreferences.loadSavedStops(this))
        viewModel.setSelectedRoutesByStop(AppPreferences.loadSelectedRoutesByStop(this))
        viewModel.setNationalRailToken(AppPreferences.getNationalRailToken(this))
        viewModel.setBodsApiKey(AppPreferences.getBodsApiKey(this))
        viewModel.setRttCredentials(
            AppPreferences.getRttUsername(this),
            AppPreferences.getRttPassword(this)
        )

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
