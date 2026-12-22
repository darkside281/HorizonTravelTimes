package com.buslivetimes.app.ui.main

import android.location.Location
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.buslivetimes.app.data.BoardFilter
import com.buslivetimes.app.data.BodsTransitClient
import com.buslivetimes.app.data.BusArrival
import com.buslivetimes.app.data.BustimesClient
import com.buslivetimes.app.data.BustimesVehicle
import com.buslivetimes.app.data.BusRoute
import com.buslivetimes.app.data.GeoCoord
import com.buslivetimes.app.data.LiveBusMarker
import com.buslivetimes.app.data.MainTab
import com.buslivetimes.app.data.NationalRailClient
import com.buslivetimes.app.data.OverpassBusStopClient
import com.buslivetimes.app.data.RealtimeTrainsClient
import com.buslivetimes.app.data.RouteSequenceData
import com.buslivetimes.app.data.RouteStop
import com.buslivetimes.app.data.ServiceLineStatus
import com.buslivetimes.app.data.StopNotice
import com.buslivetimes.app.data.StopSearchSuggestion
import com.buslivetimes.app.data.TflTransitClient
import com.buslivetimes.app.data.TransitSampleData
import com.buslivetimes.app.data.UserGpsLocation
import com.buslivetimes.app.data.VehicleLiveFix
import com.buslivetimes.app.ui.theme.AppThemeMode
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

data class TransitUiState(
    val themeMode: AppThemeMode = AppThemeMode.HORIZON,
    val isDarkMode: Boolean = true,
    val showLiveBusesOnMap: Boolean = true,
    val showTrainStations: Boolean = true,
    val showSmsShortcut: Boolean = true,
    val showLeaveNow: Boolean = true,
    val showClosureBadges: Boolean = true,
    val showLiveScheduledBadge: Boolean = true,
    val offlineCacheEnabled: Boolean = true,
    val showShelterIndicator: Boolean = true,
    val largerAccessibleText: Boolean = false,
    val weeklyUpdateCheckEnabled: Boolean = true,
    val updateAvailableTag: String? = null,
    val isShowingOfflineCache: Boolean = false,
    val nationalRailToken: String = "",
    val bodsApiKey: String = "",
    val rttUsername: String = "",
    val rttPassword: String = "",
    val nationalRailEnabled: Boolean = true,
    val bodsEnabled: Boolean = true,
    val rttEnabled: Boolean = true,
    val selectedTab: MainTab = MainTab.MAP,
    val searchQuery: String = "",
    val selectedStopId: String = "central",
    val selectedFilter: BoardFilter = BoardFilter.ALL,
    val savedIds: Set<String> = emptySet(),
    val savedStops: List<RouteStop> = emptyList(),
    val selectedRoutesByStop: Map<String, Set<String>> = emptyMap(),
    val trackedArrivalId: String? = null,
    val detailArrivalId: String? = null,
    val stops: List<RouteStop> = TransitSampleData.stops,
    val routes: List<BusRoute> = TransitSampleData.routes,
    val arrivals: List<BusArrival> = TransitSampleData.initialArrivals(),
    val activeRoutePolyline: List<GeoCoord> = emptyList(),
    val activeRouteSequence: RouteSequenceData? = null,
    val trackedVehicleFix: VehicleLiveFix? = null,
    val trackedBustimesGps: BustimesVehicle? = null,
    val busClockSeconds: Int = 0,
    val userGpsLocation: UserGpsLocation? = null,
    val hasLocationPermission: Boolean = false,
    val isLoadingNearbyStops: Boolean = false,
    val isRefreshingArrivals: Boolean = false,
    val lastUpdatedSecondsAgo: Int = 0,
    val stopsErrorMessage: String? = null,
    val hasRealStopsLoaded: Boolean = false,
    val mapRecenterTrigger: Int = 0,
    val mapCameraTarget: GeoCoord? = null,
    val serviceStatuses: List<ServiceLineStatus> = emptyList(),
    val searchSuggestions: List<StopSearchSuggestion> = emptyList(),
    val selectedStopNotices: List<StopNotice> = emptyList(),
    val closedStopIds: Set<String> = emptySet(),
    val isRefreshingSaved: Boolean = false,
    val showSearchThisArea: Boolean = false,
    val pendingMapCenter: GeoCoord? = null
) {
    val selectedStop: RouteStop
        get() = stops.firstOrNull { it.id == selectedStopId } ?: savedStops.firstOrNull { it.id == selectedStopId } ?: stops.first()

    val isSelectedStopSaved: Boolean
        get() = savedStops.any { it.id == selectedStopId }

    val detailArrival: BusArrival?
        get() = arrivals.firstOrNull { it.id == detailArrivalId }

    val liveBusMarkers: List<LiveBusMarker>
        get() {
            if (!showLiveBusesOnMap || !hasRealStopsLoaded) return emptyList()
            val trackedId = trackedArrivalId ?: return emptyList()
            val selected = selectedStop

            // Only show the live bus marker for the specifically selected/tracked bus
            // belonging to the currently selected stop.
            val bus = arrivals.firstOrNull { it.id == trackedId && it.stopId == selected.id }
                ?: return emptyList()

            // Highest priority: EXACT real-time GPS coordinates from bustimes.org
            val exactGps = trackedBustimesGps
            if (exactGps != null && exactGps.lineName.equals(bus.routeNumber, ignoreCase = true)) {
                return listOf(
                    LiveBusMarker(
                        id = bus.id,
                        routeNumber = bus.routeNumber,
                        destination = exactGps.destination.ifBlank { bus.destination },
                        etaMinutes = bus.etaMinutes,
                        latitude = exactGps.latitude,
                        longitude = exactGps.longitude,
                        bearingDegrees = exactGps.headingDegrees ?: 0f,
                        routeColor = bus.routeColor
                    )
                )
            }

            val seq = activeRouteSequence
            val fix = trackedVehicleFix?.takeIf {
                it.vehicleId.equals(bus.vehicleId, ignoreCase = true)
            }

            // Primary: traintimes.org.uk style exact stop-to-stop bracketing along direction-matched TfL polyline
            if (seq != null && fix != null && seq.orderedStops.size >= 2) {
                val nextIdx = seq.orderedStops.indexOfFirst { it.naptanId == fix.nextStopNaptanId }
                if (nextIdx >= 0) {
                    val nextStop = seq.orderedStops[nextIdx]
                    val prevStop = seq.orderedStops.getOrNull((nextIdx - 1).coerceAtLeast(0)) ?: nextStop
                    // Typical London bus hop between consecutive stops ~70s
                    val progressToNext = (1f - (fix.timeToNextStopSeconds / 70f)).coerceIn(0.08f, 0.96f)

                    val (lat, lon, polyHeading) = if (seq.polyline.size >= 2 && nextIdx > 0) {
                        interpolateBetweenStopsOnPolyline(
                            polyline = seq.polyline,
                            fromStop = GeoCoord(prevStop.latitude, prevStop.longitude),
                            toStop = GeoCoord(nextStop.latitude, nextStop.longitude),
                            fraction = progressToNext
                        )
                    } else {
                        val lat = prevStop.latitude + (nextStop.latitude - prevStop.latitude) * progressToNext
                        val lon = prevStop.longitude + (nextStop.longitude - prevStop.longitude) * progressToNext
                        val h = bearingDegrees(
                            GeoCoord(prevStop.latitude, prevStop.longitude),
                            GeoCoord(nextStop.latitude, nextStop.longitude)
                        )
                        Triple(lat, lon, h)
                    }

                    return listOf(
                        LiveBusMarker(
                            id = bus.id,
                            routeNumber = bus.routeNumber,
                            destination = "Next: ${fix.nextStopName}",
                            etaMinutes = bus.etaMinutes,
                            latitude = lat,
                            longitude = lon,
                            bearingDegrees = fix.bearingDegrees ?: polyHeading,
                            routeColor = bus.routeColor
                        )
                    )
                }
            }

            // Fallback while /Line/{id}/Arrivals is loading
            val polyline = activeRoutePolyline
            val stopIdxOnPoly = if (polyline.size >= 2) {
                polyline.indices.minByOrNull { i ->
                    val p = polyline[i]
                    val out = FloatArray(1)
                    Location.distanceBetween(p.latitude, p.longitude, selected.latitude, selected.longitude, out)
                    out[0]
                } ?: -1
            } else -1

            val distanceBehindMeters = (bus.etaSeconds * 1.4f).coerceIn(70f, 620f)
            val (lat, lon, heading) = if (stopIdxOnPoly > 0 && polyline.size >= 2) {
                walkBackAlongPolyline(polyline, stopIdxOnPoly, distanceBehindMeters)
            } else {
                val baseBearing = selected.bearingDegrees ?: 0f
                val backBearingRad = Math.toRadians((baseBearing + 180f).toDouble())
                val dLat = (distanceBehindMeters * cos(backBearingRad)) / 111320.0
                val dLon = (distanceBehindMeters * sin(backBearingRad)) / (111320.0 * cos(Math.toRadians(selected.latitude)))
                Triple(selected.latitude + dLat, selected.longitude + dLon, baseBearing)
            }

            return listOf(
                LiveBusMarker(
                    id = bus.id,
                    routeNumber = bus.routeNumber,
                    destination = bus.destination,
                    etaMinutes = bus.etaMinutes,
                    latitude = lat,
                    longitude = lon,
                    bearingDegrees = heading,
                    routeColor = bus.routeColor
                )
            )
        }

    val selectedRoutesForCurrentStop: Set<String>
        get() = selectedRoutesByStop[selectedStopId].orEmpty()

    val arrivalsForSelectedStop: List<BusArrival>
        get() {
            val q = searchQuery.trim().lowercase()
            val routeFilter = selectedRoutesByStop[selectedStopId]
            val byStop = arrivals.filter { arrival ->
                val matchesSearchOrStop = if (q.isNotEmpty()) {
                    arrival.routeNumber.lowercase().contains(q) ||
                        arrival.destination.lowercase().contains(q) ||
                        arrival.stopName.lowercase().contains(q) ||
                        arrival.bay.lowercase().contains(q)
                } else {
                    arrival.stopId == selectedStopId
                }
                val matchesRouteFilter = routeFilter.isNullOrEmpty() ||
                    arrival.routeNumber.uppercase() in routeFilter.map { it.uppercase() }
                matchesSearchOrStop && matchesRouteFilter
            }
            return byStop.sortedWith(
                compareByDescending<BusArrival> { it.stopId == selectedStopId }
                    .thenBy { it.etaSeconds }
            )
        }

    val filteredBoardArrivals: List<BusArrival>
        get() {
            val q = searchQuery.trim().lowercase()
            return arrivals.filter { arrival ->
                val matchesQuery = q.isEmpty() ||
                    arrival.routeNumber.lowercase().contains(q) ||
                    arrival.destination.lowercase().contains(q) ||
                    arrival.stopName.lowercase().contains(q) ||
                    arrival.routeName.lowercase().contains(q)
                val matchesFilter = when (selectedFilter) {
                    BoardFilter.ALL -> true
                    BoardFilter.SAVED -> arrival.id in savedIds
                    BoardFilter.NEARBY -> arrival.isNearby
                    BoardFilter.NIGHT -> arrival.isNightRoute
                }
                matchesQuery && matchesFilter
            }.sortedBy { it.etaSeconds }
        }

    val savedArrivals: List<BusArrival>
        get() = arrivals.filter { it.id in savedIds }.sortedBy { it.etaSeconds }
}

class TransitViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(TransitUiState())
    val uiState: StateFlow<TransitUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null
    @Volatile
    private var isAppInForeground: Boolean = true
    var onPersistOfflineCache: ((stops: List<RouteStop>, arrivals: List<BusArrival>) -> Unit)? = null
    private var cachedOfflineStops: List<RouteStop> = emptyList()
    private var cachedOfflineArrivals: List<BusArrival> = emptyList()

    init {
        startLiveTicker()
        startAutoRefreshPolling()
        refreshServiceStatuses()
    }

    fun setAppForeground(inForeground: Boolean) {
        val wasInBackground = !isAppInForeground
        isAppInForeground = inForeground
        if (inForeground && wasInBackground && _uiState.value.hasRealStopsLoaded) {
            manualRefreshSelectedStop()
        }
    }

    fun refreshServiceStatuses() {
        viewModelScope.launch {
            TflTransitClient.fetchServiceStatuses().onSuccess { statuses ->
                _uiState.update { it.copy(serviceStatuses = statuses) }
            }
        }
    }

    fun refreshBoardAndStatuses() {
        manualRefreshSelectedStop()
        refreshServiceStatuses()
    }

    fun refreshAllSavedStops() {
        refreshServiceStatuses()
        val saved = _uiState.value.savedStops
        if (saved.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshingSaved = true) }
            if (_uiState.value.showClosureBadges) {
                val checkedIds = saved.map { it.id }.toSet()
                val closed = TflTransitClient.fetchClosedStopIds(saved)
                _uiState.update { state ->
                    state.copy(closedStopIds = (state.closedStopIds - checkedIds) + closed)
                }
            }
            saved.forEach { stop ->
                if (!stop.id.startsWith("osm_")) {
                    val result = TflTransitClient.fetchLiveArrivals(stop)
                    result.onSuccess { fresh ->
                        _uiState.update { state ->
                            val others = state.arrivals.filter { it.stopId != stop.id && !it.id.startsWith("a") }
                            state.copy(
                                arrivals = (others + fresh).sortedBy { it.etaSeconds },
                                lastUpdatedSecondsAgo = 0
                            )
                        }
                    }
                }
            }
            _uiState.update { it.copy(isRefreshingSaved = false) }
        }
    }

    fun selectSearchSuggestion(suggestion: StopSearchSuggestion) {
        _uiState.update {
            it.copy(
                searchQuery = "",
                searchSuggestions = emptyList(),
                selectedTab = MainTab.MAP
            )
        }
        val loc = UserGpsLocation(
            latitude = suggestion.latitude,
            longitude = suggestion.longitude,
            accuracyMeters = 15f,
            provider = "search"
        )
        updateUserLocation(loc, forceRefresh = true)
    }

    fun clearSearchSuggestions() {
        _uiState.update { it.copy(searchSuggestions = emptyList()) }
    }

    private var lastAutoSearchMs: Long = 0L

    fun onMapCenterMoved(latitude: Double, longitude: Double, zoomLevel: Double = 15.0) {
        val last = lastFetchedLocation
        val distanceMeters = if (last == null) {
            Float.MAX_VALUE
        } else {
            val distOut = FloatArray(1)
            Location.distanceBetween(last.latitude, last.longitude, latitude, longitude, distOut)
            distOut[0]
        }

        // When zoomed in to street/neighbourhood level (>= 15.0), auto-load stops smoothly
        if (zoomLevel >= 15.0) {
            val nowMs = System.currentTimeMillis()
            val canAutoFetch = distanceMeters >= 450f &&
                !_uiState.value.isLoadingNearbyStops &&
                nowMs - lastAutoSearchMs >= 1500L
            if (canAutoFetch) {
                lastAutoSearchMs = nowMs
                isExploringMapArea = true
                _uiState.update { it.copy(showSearchThisArea = false, pendingMapCenter = null) }
                fetchNearbyStops(
                    UserGpsLocation(
                        latitude = latitude,
                        longitude = longitude,
                        accuracyMeters = 20f,
                        provider = "map"
                    ),
                    recenterMap = false
                )
            } else {
                _uiState.update { it.copy(showSearchThisArea = false) }
            }
            return
        }

        // When zoomed out (< 15.0), only show the button once you've panned significantly away
        val farEnough = distanceMeters >= 650f
        _uiState.update {
            it.copy(
                showSearchThisArea = farEnough,
                pendingMapCenter = if (farEnough) GeoCoord(latitude, longitude) else null
            )
        }
    }

    fun searchStopsAtMapCenter() {
        val center = _uiState.value.pendingMapCenter ?: return
        isExploringMapArea = true
        _uiState.update { it.copy(showSearchThisArea = false) }
        val targetLoc = UserGpsLocation(
            latitude = center.latitude,
            longitude = center.longitude,
            accuracyMeters = 20f,
            provider = "map"
        )
        fetchNearbyStops(targetLoc, recenterMap = false)
    }

    private fun startLiveTicker() {
        viewModelScope.launch {
            while (true) {
                val stateSnapshot = _uiState.value
                val currentTab = stateSnapshot.selectedTab
                val hasDetailOpen = stateSnapshot.detailArrivalId != null
                val shouldTick = isAppInForeground && (hasDetailOpen || currentTab == MainTab.MAP)
                // Tick 1s when detail countdown (m:ss) is open, 5s on Map stop list (whole minutes), 2s idle check
                val stepSeconds = when {
                    !shouldTick -> 2
                    hasDetailOpen -> 1
                    else -> 5
                }
                delay(stepSeconds * 1000L)
                val freshState = _uiState.value
                val stillShouldTick = isAppInForeground && (freshState.detailArrivalId != null || freshState.selectedTab == MainTab.MAP)
                if (!stillShouldTick) continue
                _uiState.update { state ->
                    val updatedArrivals = state.arrivals.map { arrival ->
                        val nextEta = if (state.hasRealStopsLoaded) {
                            (arrival.etaSeconds - stepSeconds).coerceAtLeast(0)
                        } else if (arrival.etaSeconds <= 15) {
                            arrival.totalJourneySeconds - 120
                        } else {
                            (arrival.etaSeconds - stepSeconds).coerceAtLeast(0)
                        }
                        val nextStopIndex = when {
                            nextEta < 180 -> (arrival.stopSequence.size - 2).coerceAtLeast(0)
                            nextEta < 480 -> (arrival.stopSequence.size / 2).coerceAtLeast(0)
                            else -> 0
                        }
                        arrival.copy(
                            etaSeconds = nextEta,
                            activeStopIndex = nextStopIndex,
                            stopsAway = ((nextEta / 180) + 1).coerceIn(1, arrival.stopSequence.size.coerceAtLeast(1))
                        )
                    }
                    val updatedFix = state.trackedVehicleFix?.let { fix ->
                        fix.copy(timeToNextStopSeconds = (fix.timeToNextStopSeconds - stepSeconds).coerceAtLeast(0))
                    }
                    state.copy(
                        arrivals = updatedArrivals,
                        trackedVehicleFix = updatedFix,
                        busClockSeconds = state.busClockSeconds + stepSeconds,
                        lastUpdatedSecondsAgo = state.lastUpdatedSecondsAgo + stepSeconds
                    )
                }
            }
        }
    }

    private fun startAutoRefreshPolling() {
        viewModelScope.launch {
            while (true) {
                delay(30_000L)
                if (!isAppInForeground) continue
                val state = _uiState.value
                // Only poll stop arrivals when on Map tab or viewing a specific departure detail
                val needsPolling = state.selectedTab == MainTab.MAP || state.detailArrivalId != null || state.trackedArrivalId != null
                if (!needsPolling) continue
                if (state.hasRealStopsLoaded && !state.isRefreshingArrivals) {
                    val stopIdsToRefresh = buildSet {
                        add(state.selectedStopId)
                        state.detailArrival?.stopId?.let { add(it) }
                    }
                    stopIdsToRefresh.forEach { sid ->
                        val stop = state.stops.firstOrNull { it.id == sid }
                            ?: state.savedStops.firstOrNull { it.id == sid }
                        if (stop != null && !stop.id.startsWith("osm_")) {
                            refreshArrivalsForStop(stop)
                            if (state.showClosureBadges) refreshStopNotices(stop.id)
                        }
                    }
                    val trackedBus = state.arrivals.firstOrNull {
                        it.id == state.trackedArrivalId && it.stopId == state.selectedStopId
                    }
                    if (trackedBus != null && trackedBus.vehicleId.isNotBlank() && state.showLiveBusesOnMap) {
                        refreshTrackedVehiclePosition(trackedBus)
                    }
                }
            }
        }
    }

    fun manualRefreshSelectedStop() {
        val state = _uiState.value
        val stop = state.stops.firstOrNull { it.id == state.selectedStopId } ?: return
        if (state.hasRealStopsLoaded && !stop.id.startsWith("osm_")) {
            refreshArrivalsForStop(stop)
            refreshStopNotices(stop.id)
        } else {
            state.userGpsLocation?.let { fetchNearbyStops(it) }
        }
    }

    fun setThemeMode(mode: AppThemeMode) {
        _uiState.update {
            it.copy(
                themeMode = mode,
                isDarkMode = mode != AppThemeMode.LIGHT
            )
        }
    }

    fun setDarkMode(enabled: Boolean) {
        setThemeMode(if (enabled) AppThemeMode.OLED_DARK else AppThemeMode.LIGHT)
    }

    fun toggleDarkMode(): Boolean {
        val current = _uiState.value.themeMode
        val nextMode = if (current == AppThemeMode.LIGHT) AppThemeMode.HORIZON else AppThemeMode.LIGHT
        setThemeMode(nextMode)
        return nextMode != AppThemeMode.LIGHT
    }

    fun setShowLiveBusesOnMap(enabled: Boolean) {
        _uiState.update { it.copy(showLiveBusesOnMap = enabled) }
        if (enabled) {
            val topRoute = _uiState.value.arrivals
                .firstOrNull { it.stopId == _uiState.value.selectedStopId }?.routeId
            if (topRoute != null) loadRoutePolyline(topRoute)
        }
    }

    fun setShowTrainStations(enabled: Boolean) {
        _uiState.update { state ->
            val filtered = if (!enabled) {
                state.stops.filterNot { it.isTrainStation }
            } else {
                state.stops
            }
            state.copy(showTrainStations = enabled, stops = filtered)
        }
        if (enabled) {
            _uiState.value.userGpsLocation?.let { fetchNearbyStops(it) }
        }
    }

    fun setNationalRailEnabled(enabled: Boolean) {
        _uiState.update { it.copy(nationalRailEnabled = enabled) }
    }

    fun setBodsEnabled(enabled: Boolean) {
        _uiState.update { it.copy(bodsEnabled = enabled) }
    }

    fun setRttEnabled(enabled: Boolean) {
        _uiState.update { it.copy(rttEnabled = enabled) }
    }

    fun toggleNationalRailEnabled(): Boolean {
        val next = !_uiState.value.nationalRailEnabled
        _uiState.update { it.copy(nationalRailEnabled = next) }
        val current = _uiState.value.stops.firstOrNull { it.id == _uiState.value.selectedStopId }
        if (current != null && current.isTrainStation) refreshArrivalsForStop(current, replaceAll = true)
        return next
    }

    fun toggleBodsEnabled(): Boolean {
        val next = !_uiState.value.bodsEnabled
        _uiState.update { it.copy(bodsEnabled = next) }
        val current = _uiState.value.stops.firstOrNull { it.id == _uiState.value.selectedStopId }
        if (current != null && !current.isTrainStation) refreshArrivalsForStop(current)
        return next
    }

    fun toggleRttEnabled(): Boolean {
        val next = !_uiState.value.rttEnabled
        _uiState.update { it.copy(rttEnabled = next) }
        val current = _uiState.value.stops.firstOrNull { it.id == _uiState.value.selectedStopId }
        if (current != null && current.isTrainStation) refreshArrivalsForStop(current, replaceAll = true)
        return next
    }

    fun setNationalRailToken(token: String) {
        val clean = token.trim()
        _uiState.update { it.copy(nationalRailToken = clean) }
        val current = _uiState.value.stops.firstOrNull { it.id == _uiState.value.selectedStopId }
        if (current != null && current.isTrainStation && clean.isNotEmpty()) {
            refreshArrivalsForStop(current)
        }
    }

    fun setBodsApiKey(key: String) {
        val clean = key.trim()
        _uiState.update { it.copy(bodsApiKey = clean) }
        val current = _uiState.value.stops.firstOrNull { it.id == _uiState.value.selectedStopId }
        if (current != null && !current.isTrainStation && clean.isNotEmpty()) {
            refreshArrivalsForStop(current)
        }
    }

    fun setRttCredentials(username: String, password: String) {
        val cleanUser = username.trim()
        val cleanPass = password.trim()
        _uiState.update { it.copy(rttUsername = cleanUser, rttPassword = cleanPass) }
        val current = _uiState.value.stops.firstOrNull { it.id == _uiState.value.selectedStopId }
        if (current != null && current.isTrainStation && cleanUser.isNotEmpty()) {
            refreshArrivalsForStop(current)
        }
    }

    fun toggleShowTrainStations(): Boolean {
        val next = !_uiState.value.showTrainStations
        setShowTrainStations(next)
        return next
    }

    fun setShowSmsShortcut(enabled: Boolean) {
        _uiState.update { it.copy(showSmsShortcut = enabled) }
    }

    fun toggleShowSmsShortcut(): Boolean {
        val next = !_uiState.value.showSmsShortcut
        setShowSmsShortcut(next)
        return next
    }

    fun toggleShowLiveBusesOnMap(): Boolean {
        val next = !_uiState.value.showLiveBusesOnMap
        setShowLiveBusesOnMap(next)
        return next
    }

    fun setSavedStops(stops: List<RouteStop>) {
        _uiState.update { it.copy(savedStops = stops) }
    }

    fun setSelectedRoutesByStop(map: Map<String, Set<String>>) {
        _uiState.update { it.copy(selectedRoutesByStop = map) }
    }

    fun setShowLeaveNow(enabled: Boolean) {
        _uiState.update { it.copy(showLeaveNow = enabled) }
    }

    fun toggleShowLeaveNow(): Boolean {
        val next = !_uiState.value.showLeaveNow
        _uiState.update { it.copy(showLeaveNow = next) }
        return next
    }

    fun setShowClosureBadges(enabled: Boolean) {
        _uiState.update { it.copy(showClosureBadges = enabled) }
    }

    fun toggleShowClosureBadges(): Boolean {
        val next = !_uiState.value.showClosureBadges
        _uiState.update { it.copy(showClosureBadges = next) }
        return next
    }

    fun setShowLiveScheduledBadge(enabled: Boolean) {
        _uiState.update { it.copy(showLiveScheduledBadge = enabled) }
    }

    fun toggleShowLiveScheduledBadge(): Boolean {
        val next = !_uiState.value.showLiveScheduledBadge
        _uiState.update { it.copy(showLiveScheduledBadge = next) }
        return next
    }

    fun setOfflineCacheEnabled(enabled: Boolean) {
        _uiState.update { it.copy(offlineCacheEnabled = enabled) }
    }

    fun toggleOfflineCacheEnabled(): Boolean {
        val next = !_uiState.value.offlineCacheEnabled
        _uiState.update { it.copy(offlineCacheEnabled = next) }
        return next
    }

    fun setShowShelterIndicator(enabled: Boolean) {
        _uiState.update { it.copy(showShelterIndicator = enabled) }
    }

    fun toggleShowShelterIndicator(): Boolean {
        val next = !_uiState.value.showShelterIndicator
        _uiState.update { it.copy(showShelterIndicator = next) }
        return next
    }

    fun setLargerAccessibleText(enabled: Boolean) {
        _uiState.update { it.copy(largerAccessibleText = enabled) }
    }

    fun toggleLargerAccessibleText(): Boolean {
        val next = !_uiState.value.largerAccessibleText
        _uiState.update { it.copy(largerAccessibleText = next) }
        return next
    }

    fun setWeeklyUpdateCheckEnabled(enabled: Boolean) {
        _uiState.update { it.copy(weeklyUpdateCheckEnabled = enabled) }
    }

    fun toggleWeeklyUpdateCheckEnabled(): Boolean {
        val next = !_uiState.value.weeklyUpdateCheckEnabled
        _uiState.update { it.copy(weeklyUpdateCheckEnabled = next) }
        return next
    }

    fun setUpdateAvailableTag(tag: String?) {
        _uiState.update { it.copy(updateAvailableTag = tag?.takeIf { t -> t.isNotBlank() }) }
    }

    fun clearOfflineCacheState() {
        cachedOfflineStops = emptyList()
        cachedOfflineArrivals = emptyList()
        _uiState.update { it.copy(isShowingOfflineCache = false) }
    }

    fun restoreOfflineCache(stops: List<RouteStop>, arrivals: List<BusArrival>) {
        cachedOfflineStops = stops
        cachedOfflineArrivals = arrivals
        if (_uiState.value.offlineCacheEnabled && stops.isNotEmpty() && !_uiState.value.hasRealStopsLoaded) {
            _uiState.update { state ->
                state.copy(
                    stops = stops,
                    selectedStopId = stops.first().id,
                    arrivals = if (arrivals.isNotEmpty()) arrivals else state.arrivals,
                    hasRealStopsLoaded = true,
                    isShowingOfflineCache = true
                )
            }
        }
    }

    fun toggleRouteForSelectedStop(routeNumber: String): Map<String, Set<String>> {
        val stopId = _uiState.value.selectedStopId
        val normalized = routeNumber.trim().uppercase()
        var updatedMap: Map<String, Set<String>> = emptyMap()
        _uiState.update { state ->
            val current = state.selectedRoutesByStop[stopId].orEmpty()
            val nextSet = when {
                current.isEmpty() -> setOf(normalized)
                normalized in current -> current - normalized
                else -> current + normalized
            }
            val mutable = state.selectedRoutesByStop.toMutableMap()
            if (nextSet.isEmpty()) {
                mutable.remove(stopId)
            } else {
                mutable[stopId] = nextSet
            }
            updatedMap = mutable.toMap()
            state.copy(selectedRoutesByStop = updatedMap)
        }
        return updatedMap
    }

    fun toggleSaveStop(stop: RouteStop): List<RouteStop> {
        var updatedList: List<RouteStop> = emptyList()
        _uiState.update { state ->
            updatedList = if (state.savedStops.any { it.id == stop.id }) {
                state.savedStops.filterNot { it.id == stop.id }
            } else {
                listOf(stop) + state.savedStops
            }
            state.copy(savedStops = updatedList)
        }
        return updatedList
    }

    fun openSavedStopOnMap(stop: RouteStop) {
        _uiState.update { state ->
            val mergedStops = if (state.stops.any { it.id == stop.id }) {
                state.stops
            } else {
                listOf(stop) + state.stops
            }
            state.copy(
                stops = mergedStops,
                selectedStopId = stop.id,
                selectedTab = MainTab.MAP,
                mapCameraTarget = GeoCoord(stop.latitude, stop.longitude),
                mapRecenterTrigger = state.mapRecenterTrigger + 1
            )
        }
        if (!stop.id.startsWith("osm_")) {
            refreshArrivalsForStop(stop)
        }
    }

    fun selectTab(tab: MainTab) {
        _uiState.update { it.copy(selectedTab = tab) }
        if (tab == MainTab.SAVED) {
            refreshAllSavedStops()
        } else if (tab == MainTab.STATUS && _uiState.value.serviceStatuses.isEmpty()) {
            refreshServiceStatuses()
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        searchJob?.cancel()
        if (query.trim().length < 2) {
            _uiState.update { it.copy(searchSuggestions = emptyList()) }
            return
        }
        searchJob = viewModelScope.launch {
            delay(280L)
            val res = TflTransitClient.searchStopPoints(query)
            res.onSuccess { matches ->
                _uiState.update { it.copy(searchSuggestions = matches) }
            }
        }
    }

    fun selectStop(stopId: String) {
        _uiState.update { state ->
            val keepTracked = state.trackedArrivalId?.takeIf { id ->
                state.arrivals.any { it.id == id && it.stopId == stopId }
            }
            state.copy(
                selectedStopId = stopId,
                trackedArrivalId = keepTracked,
                activeRoutePolyline = if (keepTracked == null) emptyList() else state.activeRoutePolyline,
                activeRouteSequence = if (keepTracked == null) null else state.activeRouteSequence,
                trackedVehicleFix = if (keepTracked == null) null else state.trackedVehicleFix,
                trackedBustimesGps = if (keepTracked == null) null else state.trackedBustimesGps,
                selectedStopNotices = emptyList()
            )
        }
        val stop = _uiState.value.stops.firstOrNull { it.id == stopId } ?: return
        if (_uiState.value.hasRealStopsLoaded) {
            refreshArrivalsForStop(stop)
            if (!stop.id.startsWith("osm_")) refreshStopNotices(stop.id)
        }
    }

    private fun refreshStopNotices(stopId: String) {
        viewModelScope.launch {
            val notices = TflTransitClient.fetchStopDisruptions(stopId)
            val isClosed = notices.any {
                it.category.equals("Closure", ignoreCase = true) ||
                    it.category.contains("closed", ignoreCase = true) ||
                    it.description.contains("stop is closed", ignoreCase = true) ||
                    it.description.contains("station is closed", ignoreCase = true)
            }
            _uiState.update { state ->
                val updatedClosed = if (isClosed) {
                    state.closedStopIds + stopId
                } else {
                    state.closedStopIds - stopId
                }
                if (state.selectedStopId == stopId) {
                    state.copy(selectedStopNotices = notices, closedStopIds = updatedClosed)
                } else {
                    state.copy(closedStopIds = updatedClosed)
                }
            }
        }
    }

    fun selectFilter(filter: BoardFilter) {
        _uiState.update { it.copy(selectedFilter = filter) }
    }

    fun toggleSaved(arrivalId: String) {
        _uiState.update { state ->
            val updated = if (arrivalId in state.savedIds) {
                state.savedIds - arrivalId
            } else {
                state.savedIds + arrivalId
            }
            state.copy(savedIds = updated)
        }
    }

    fun toggleTrackBus(arrivalId: String) {
        var trackedBus: BusArrival? = null
        _uiState.update { state ->
            val next = if (state.trackedArrivalId == arrivalId) null else arrivalId
            if (next != null) {
                trackedBus = state.arrivals.firstOrNull { it.id == next }
            }
            state.copy(
                trackedArrivalId = next,
                activeRoutePolyline = if (next == null) emptyList() else state.activeRoutePolyline,
                activeRouteSequence = if (next == null) null else state.activeRouteSequence,
                trackedVehicleFix = if (next == null) null else state.trackedVehicleFix,
                trackedBustimesGps = if (next == null) null else state.trackedBustimesGps
            )
        }
        val bus = trackedBus
        if (bus != null && _uiState.value.showLiveBusesOnMap) {
            refreshTrackedVehiclePosition(bus)
        }
    }

    fun openDetail(arrivalId: String) {
        _uiState.update { it.copy(detailArrivalId = arrivalId) }
        val bus = _uiState.value.arrivals.firstOrNull { it.id == arrivalId } ?: return
        val stop = _uiState.value.stops.firstOrNull { it.id == bus.stopId }
            ?: _uiState.value.savedStops.firstOrNull { it.id == bus.stopId }
        if (stop != null && !stop.id.startsWith("osm_") && _uiState.value.lastUpdatedSecondsAgo >= 15) {
            refreshArrivalsForStop(stop)
        }
        if (bus.vehicleId.isNotBlank()) {
            refreshTrackedVehiclePosition(bus)
        }
    }

    fun closeDetail() {
        _uiState.update { it.copy(detailArrivalId = null) }
    }

    private var lastFetchedLocation: UserGpsLocation? = null
    private var lastGpsLocation: UserGpsLocation? = null
    private var isExploringMapArea: Boolean = false

    fun updateLocationPermission(granted: Boolean) {
        _uiState.update { it.copy(hasLocationPermission = granted) }
    }

    fun updateUserLocation(location: UserGpsLocation, forceRefresh: Boolean = false) {
        val isFromSearch = location.provider == "search"
        if (isFromSearch) {
            isExploringMapArea = true
        } else if (forceRefresh) {
            isExploringMapArea = false
        }

        val prevGps = lastGpsLocation
        val gpsMovedMeters = if (prevGps != null) {
            val out = FloatArray(1)
            Location.distanceBetween(prevGps.latitude, prevGps.longitude, location.latitude, location.longitude, out)
            out[0]
        } else {
            Float.MAX_VALUE
        }
        if (!isFromSearch) {
            lastGpsLocation = location
        }

        val shouldRecenter = isFromSearch || forceRefresh || prevGps == null
        val shouldFetch = forceRefresh || isFromSearch || (!isExploringMapArea && gpsMovedMeters >= 150f)

        _uiState.update { state ->
            // Recalculate live distances for all current stops relative to the user's real GPS position
            val updatedStops = if (state.hasRealStopsLoaded && !isFromSearch) {
                state.stops.map { stop ->
                    val out = FloatArray(1)
                    Location.distanceBetween(
                        location.latitude, location.longitude,
                        stop.latitude, stop.longitude,
                        out
                    )
                    val dist = out[0].toInt().coerceAtLeast(1)
                    stop.copy(distanceMeters = dist, isNearby = dist <= 600)
                }.sortedBy { it.distanceMeters }
            } else {
                state.stops
            }

            state.copy(
                userGpsLocation = if (isFromSearch) state.userGpsLocation else location,
                hasLocationPermission = true,
                stops = updatedStops,
                mapCameraTarget = when {
                    isFromSearch -> GeoCoord(location.latitude, location.longitude)
                    shouldRecenter -> null
                    else -> state.mapCameraTarget
                },
                mapRecenterTrigger = if (shouldRecenter) state.mapRecenterTrigger + 1 else state.mapRecenterTrigger
            )
        }

        if (shouldFetch) {
            fetchNearbyStops(location, recenterMap = shouldRecenter)
        }
    }

    fun requestRecenterMap() {
        isExploringMapArea = false
        _uiState.update {
            it.copy(
                mapCameraTarget = null,
                mapRecenterTrigger = it.mapRecenterTrigger + 1,
                showSearchThisArea = false
            )
        }
        _uiState.value.userGpsLocation?.let { fetchNearbyStops(it, recenterMap = true) }
    }

    private fun fetchNearbyStops(location: UserGpsLocation, recenterMap: Boolean = true) {
        if (_uiState.value.isLoadingNearbyStops) return
        lastFetchedLocation = location

        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingNearbyStops = true, stopsErrorMessage = null) }

            // 1. Primary: Real-time Transport for London (TfL) Unified API (buses + optional train stations in parallel)
            val (tflBusStops, trainStations) = coroutineScope {
                val busDeferred = async {
                    TflTransitClient.fetchNearbyBusStops(location.latitude, location.longitude)
                        .getOrNull()
                        .orEmpty()
                }
                val trainDeferred = async {
                    if (_uiState.value.showTrainStations) {
                        TflTransitClient.fetchNearbyTrainStations(location.latitude, location.longitude)
                            .getOrNull()
                            .orEmpty()
                    } else {
                        emptyList()
                    }
                }
                busDeferred.await() to trainDeferred.await()
            }
            val tflStops = (tflBusStops + trainStations).sortedBy { it.distanceMeters }

            if (tflBusStops.isNotEmpty()) {
                val nearest = tflBusStops.firstOrNull() ?: tflStops.first()
                _uiState.update { state ->
                    state.copy(
                        stops = tflStops,
                        selectedStopId = nearest.id,
                        hasRealStopsLoaded = true,
                        isLoadingNearbyStops = false,
                        isShowingOfflineCache = false,
                        stopsErrorMessage = null,
                        mapRecenterTrigger = if (recenterMap) state.mapRecenterTrigger + 1 else state.mapRecenterTrigger
                    )
                }
                if (_uiState.value.offlineCacheEnabled) {
                    cachedOfflineStops = tflStops
                    onPersistOfflineCache?.invoke(tflStops, emptyList())
                }
                // Fetch real live countdown arrivals for the nearest 3 bus stops + notices for nearest
                tflBusStops.take(3).forEachIndexed { idx, stop ->
                    refreshArrivalsForStop(stop, replaceAll = (idx == 0))
                }
                refreshStopNotices(nearest.id)
                // Batch-check all nearby stops in the background so closed stops show red rings
                // and reopened stops clear their red ring right away
                if (_uiState.value.showClosureBadges) {
                    viewModelScope.launch {
                        val checkedIds = tflStops.map { it.id }.toSet()
                        val closed = TflTransitClient.fetchClosedStopIds(tflStops)
                        _uiState.update { state ->
                            state.copy(closedStopIds = (state.closedStopIds - checkedIds) + closed)
                        }
                    }
                }
                return@launch
            }

            // 2. Fallback outside London: OpenStreetMap Overpass bus stops merged with any TfL-known rail stations
            val osmResult = OverpassBusStopClient.fetchNearbyStops(location.latitude, location.longitude)
            val osmStops = osmResult.getOrNull().orEmpty()
            val combinedOutsideStops = (osmStops + trainStations).sortedBy { it.distanceMeters }

            if (combinedOutsideStops.isNotEmpty()) {
                val generatedArrivals = if (osmStops.isNotEmpty()) {
                    OverpassBusStopClient.generateLiveArrivalsForStops(osmStops)
                } else {
                    emptyList()
                }
                val nearest = osmStops.firstOrNull() ?: combinedOutsideStops.first()
                _uiState.update { state ->
                    state.copy(
                        stops = combinedOutsideStops,
                        selectedStopId = nearest.id,
                        arrivals = generatedArrivals,
                        trackedArrivalId = null,
                        hasRealStopsLoaded = true,
                        isLoadingNearbyStops = false,
                        isShowingOfflineCache = false,
                        stopsErrorMessage = null,
                        mapRecenterTrigger = if (recenterMap) state.mapRecenterTrigger + 1 else state.mapRecenterTrigger
                    )
                }
                if (_uiState.value.offlineCacheEnabled) {
                    cachedOfflineStops = combinedOutsideStops
                    cachedOfflineArrivals = generatedArrivals
                    onPersistOfflineCache?.invoke(combinedOutsideStops, generatedArrivals)
                }
                trainStations.firstOrNull()?.let { station ->
                    refreshArrivalsForStop(station, replaceAll = false)
                }
                if (!nearest.isTrainStation) {
                    refreshArrivalsForStop(nearest, replaceAll = false)
                }
            } else if (osmResult.isFailure) {
                if (_uiState.value.offlineCacheEnabled && cachedOfflineStops.isNotEmpty()) {
                    _uiState.update { state ->
                        state.copy(
                            stops = cachedOfflineStops,
                            arrivals = if (cachedOfflineArrivals.isNotEmpty()) cachedOfflineArrivals else state.arrivals,
                            selectedStopId = cachedOfflineStops.first().id,
                            hasRealStopsLoaded = true,
                            isLoadingNearbyStops = false,
                            isShowingOfflineCache = true,
                            stopsErrorMessage = "Offline • Showing cached stops & times"
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            isLoadingNearbyStops = false,
                            stopsErrorMessage = "Unable to reach TfL/OSM stop service"
                        )
                    }
                }
            } else {
                _uiState.update {
                    it.copy(
                        isLoadingNearbyStops = false,
                        stopsErrorMessage = "No bus stops found within 1 km"
                    )
                }
            }
        }
    }

    private fun refreshArrivalsForStop(stop: RouteStop, replaceAll: Boolean = false) {
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshingArrivals = true) }

            val nrToken = if (_uiState.value.nationalRailEnabled) _uiState.value.nationalRailToken else ""
            val bodsKey = if (_uiState.value.bodsEnabled) _uiState.value.bodsApiKey else ""
            val rttUser = if (_uiState.value.rttEnabled) _uiState.value.rttUsername else ""
            val rttPass = if (_uiState.value.rttEnabled) _uiState.value.rttPassword else ""
            val result = if (stop.isTrainStation) {
                val nrTrain = if (nrToken.isNotBlank()) {
                    NationalRailClient.fetchDepartures(stop, nrToken).getOrDefault(emptyList())
                } else emptyList()
                if (nrTrain.isNotEmpty()) {
                    // Rail Data Marketplace already includes Elizabeth line, Overground & National Rail — avoid duplicates
                    Result.success(nrTrain.sortedBy { it.etaSeconds })
                } else {
                    val tflTrain = TflTransitClient.fetchLiveArrivals(stop).getOrDefault(emptyList())
                    val rttTrain = if (rttUser.isNotBlank()) {
                        RealtimeTrainsClient.fetchDepartures(stop, rttUser).getOrDefault(emptyList())
                    } else emptyList()
                    Result.success((tflTrain + rttTrain).sortedBy { it.etaSeconds })
                }
            } else {
                val tflRes = if (!stop.id.startsWith("osm_")) {
                    TflTransitClient.fetchLiveArrivals(stop)
                } else {
                    Result.success(emptyList())
                }
                if (tflRes.isSuccess && tflRes.getOrNull().orEmpty().isNotEmpty()) {
                    tflRes
                } else {
                    val bodsRes = if (bodsKey.isNotBlank()) {
                        BodsTransitClient.fetchLiveNearbyBuses(stop, bodsKey)
                    } else {
                        Result.success(emptyList())
                    }
                    if (bodsRes.isSuccess && bodsRes.getOrNull().orEmpty().isNotEmpty()) {
                        bodsRes
                    } else {
                        // Outside TfL/BODS fallback: live vehicles from bustimes.org
                        val btRes = BustimesClient.fetchLiveArrivalsForStop(stop)
                        if (btRes.isSuccess && btRes.getOrNull().orEmpty().isNotEmpty()) {
                            btRes
                        } else if (stop.id.startsWith("osm_")) {
                            Result.success(OverpassBusStopClient.generateLiveArrivalsForStops(listOf(stop)))
                        } else {
                            tflRes
                        }
                    }
                }
            }

            result.onSuccess { freshArrivals ->
                _uiState.update { state ->
                    val existingForStop = state.arrivals.filter { it.stopId == stop.id }
                    val existingHasDeparting = existingForStop.any { !it.destination.endsWith("(Terminates)") }
                    val freshAllTerminating = freshArrivals.isNotEmpty() &&
                        freshArrivals.all { it.destination.endsWith("(Terminates)") }
                    val chosenForStop = if (stop.isTrainStation && existingHasDeparting && freshAllTerminating) {
                        existingForStop
                    } else {
                        freshArrivals
                    }
                    val baseMerged = if (replaceAll) {
                        chosenForStop
                    } else {
                        val others = state.arrivals.filter { it.stopId != stop.id && !it.id.startsWith("a") }
                        (others + chosenForStop).sortedBy { it.etaSeconds }
                    }
                    // Never drop the arrival currently open in BusDetailScreen / LiveJourneyDialog
                    // when the bus passes the boarding stop — otherwise Live Journey closes mid-trip!
                    val activeDetailItem = state.detailArrivalId?.let { activeId ->
                        state.arrivals.firstOrNull { it.id == activeId }
                    }
                    val merged = if (activeDetailItem != null && baseMerged.none { it.id == activeDetailItem.id }) {
                        baseMerged + activeDetailItem
                    } else {
                        baseMerged
                    }
                    state.copy(
                        arrivals = merged,
                        trackedArrivalId = state.trackedArrivalId?.takeIf { id -> merged.any { it.id == id } },
                        detailArrivalId = state.detailArrivalId,
                        isRefreshingArrivals = false,
                        isShowingOfflineCache = false,
                        lastUpdatedSecondsAgo = 0,
                        stopsErrorMessage = null
                    )
                }
                if (_uiState.value.offlineCacheEnabled) {
                    val snapshot = _uiState.value
                    cachedOfflineStops = snapshot.stops
                    cachedOfflineArrivals = snapshot.arrivals
                    onPersistOfflineCache?.invoke(snapshot.stops, snapshot.arrivals)
                }
                val trackedBus = _uiState.value.arrivals.firstOrNull {
                    it.id == _uiState.value.trackedArrivalId && it.stopId == _uiState.value.selectedStopId
                }
                if (_uiState.value.showLiveBusesOnMap && trackedBus != null) {
                    loadRoutePolyline(trackedBus.routeId)
                }
            }.onFailure {
                _uiState.update { it.copy(isRefreshingArrivals = false) }
            }
        }
    }

    private fun refreshTrackedVehiclePosition(bus: BusArrival) {
        viewModelScope.launch {
            val stop = _uiState.value.stops.firstOrNull { it.id == bus.stopId } ?: _uiState.value.selectedStop
            val fix = TflTransitClient.fetchVehicleNextStop(bus.routeId, bus.vehicleId)
            val direction = fix?.direction ?: bus.direction.ifBlank { "inbound" }
            val seq = TflTransitClient.fetchRouteSequence(bus.routeId, direction)

            // Fetch EXACT real-time GPS from bustimes.org matched by vehicle reg (e.g. LJ62BPV)
            val liveList = BustimesClient.fetchLiveVehiclesAround(stop.latitude, stop.longitude)
            val cleanReg = bus.vehicleId.replace(" ", "").uppercase()
            val matchedGps = liveList.firstOrNull { v ->
                val vClean = v.vehicleName.replace(" ", "").uppercase()
                (cleanReg.isNotBlank() && vClean.contains(cleanReg)) ||
                    (v.lineName.equals(bus.routeNumber, ignoreCase = true) && liveList.count { it.lineName.equals(bus.routeNumber, ignoreCase = true) } == 1)
            }

            _uiState.update { state ->
                val updatedArrivals = if (matchedGps != null) {
                    val delayText = matchedGps.delaySeconds?.let { d ->
                        when {
                            d > 60 -> " • ${d / 60}m late"
                            d < -60 -> " • ${-d / 60}m early"
                            else -> " • On time"
                        }
                    }.orEmpty()
                    state.arrivals.map { item ->
                        if (item.id == bus.id) {
                            item.copy(currentStopLabel = "Exact GPS${delayText}")
                        } else item
                    }
                } else if (fix != null) {
                    state.arrivals.map { item ->
                        if (item.id == bus.id) {
                            item.copy(currentStopLabel = "Next stop: ${fix.nextStopName} (${fix.timeToNextStopSeconds}s)")
                        } else item
                    }
                } else state.arrivals

                state.copy(
                    arrivals = updatedArrivals,
                    trackedVehicleFix = fix ?: state.trackedVehicleFix,
                    trackedBustimesGps = matchedGps ?: state.trackedBustimesGps,
                    activeRouteSequence = seq ?: state.activeRouteSequence,
                    activeRoutePolyline = seq?.polyline ?: state.activeRoutePolyline
                )
            }
        }
    }

    private fun loadRoutePolyline(routeId: String) {
        viewModelScope.launch {
            val seq = TflTransitClient.fetchRouteSequence(routeId, "inbound")
            if (seq != null && seq.polyline.size >= 2) {
                _uiState.update {
                    it.copy(
                        activeRouteSequence = seq,
                        activeRoutePolyline = seq.polyline
                    )
                }
            }
        }
    }
}

private fun interpolateBetweenStopsOnPolyline(
    polyline: List<GeoCoord>,
    fromStop: GeoCoord,
    toStop: GeoCoord,
    fraction: Float
): Triple<Double, Double, Float> {
    val startIdx = nearestPolylineIndex(polyline, fromStop)
    val endIdx = nearestPolylineIndex(polyline, toStop)
    if (startIdx == endIdx) {
        val lat = fromStop.latitude + (toStop.latitude - fromStop.latitude) * fraction
        val lon = fromStop.longitude + (toStop.longitude - fromStop.longitude) * fraction
        return Triple(lat, lon, bearingDegrees(fromStop, toStop))
    }

    val low = minOf(startIdx, endIdx)
    val high = maxOf(startIdx, endIdx)
    val slice = if (startIdx <= endIdx) {
        polyline.subList(low, high + 1)
    } else {
        polyline.subList(low, high + 1).asReversed()
    }

    var totalLen = 0f
    val segLengths = FloatArray(slice.size - 1)
    val out = FloatArray(1)
    for (i in 0 until slice.lastIndex) {
        Location.distanceBetween(
            slice[i].latitude, slice[i].longitude,
            slice[i + 1].latitude, slice[i + 1].longitude,
            out
        )
        segLengths[i] = out[0]
        totalLen += out[0]
    }

    if (totalLen <= 0.1f) {
        return Triple(toStop.latitude, toStop.longitude, bearingDegrees(fromStop, toStop))
    }

    var targetDist = totalLen * fraction.coerceIn(0f, 1f)
    for (i in segLengths.indices) {
        val seg = segLengths[i].coerceAtLeast(0.1f)
        if (targetDist <= seg || i == segLengths.lastIndex) {
            val localT = (targetDist / seg).coerceIn(0f, 1f).toDouble()
            val a = slice[i]
            val b = slice[i + 1]
            val lat = a.latitude + (b.latitude - a.latitude) * localT
            val lon = a.longitude + (b.longitude - a.longitude) * localT
            return Triple(lat, lon, bearingDegrees(a, b))
        }
        targetDist -= seg
    }

    return Triple(toStop.latitude, toStop.longitude, bearingDegrees(fromStop, toStop))
}

private fun nearestPolylineIndex(polyline: List<GeoCoord>, target: GeoCoord): Int {
    val out = FloatArray(1)
    var bestIdx = 0
    var bestDist = Float.MAX_VALUE
    for (i in polyline.indices) {
        val p = polyline[i]
        Location.distanceBetween(p.latitude, p.longitude, target.latitude, target.longitude, out)
        if (out[0] < bestDist) {
            bestDist = out[0]
            bestIdx = i
        }
    }
    return bestIdx
}

private fun walkBackAlongPolyline(
    polyline: List<GeoCoord>,
    startIndex: Int,
    distanceMeters: Float
): Triple<Double, Double, Float> {
    var remaining = distanceMeters
    var idx = startIndex.coerceIn(1, polyline.lastIndex)
    val segOut = FloatArray(1)

    while (idx > 0 && remaining > 0f) {
        val curr = polyline[idx]
        val prev = polyline[idx - 1]
        Location.distanceBetween(prev.latitude, prev.longitude, curr.latitude, curr.longitude, segOut)
        val segLen = segOut[0].coerceAtLeast(0.1f)
        if (remaining <= segLen) {
            val t = (remaining / segLen).toDouble()
            val lat = curr.latitude + (prev.latitude - curr.latitude) * t
            val lon = curr.longitude + (prev.longitude - curr.longitude) * t
            val bearing = bearingDegrees(prev, curr)
            return Triple(lat, lon, bearing)
        }
        remaining -= segLen
        idx -= 1
    }

    val first = polyline.first()
    val next = polyline.getOrElse(1) { first }
    return Triple(first.latitude, first.longitude, bearingDegrees(first, next))
}

private fun bearingDegrees(from: GeoCoord, to: GeoCoord): Float {
    val lat1 = Math.toRadians(from.latitude)
    val lat2 = Math.toRadians(to.latitude)
    val dLon = Math.toRadians(to.longitude - from.longitude)
    val y = sin(dLon) * cos(lat2)
    val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
    return ((Math.toDegrees(atan2(y, x)) + 360.0) % 360.0).toFloat()
}
