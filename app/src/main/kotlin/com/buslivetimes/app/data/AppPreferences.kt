package com.buslivetimes.app.data

import android.content.Context
import com.buslivetimes.app.ui.theme.AppThemeMode
import org.json.JSONArray
import org.json.JSONObject

object AppPreferences {
    private const val PREFS_NAME = "bus_live_times_prefs"
    private const val KEY_DARK_MODE = "dark_mode"
    private const val KEY_THEME_MODE = "theme_mode"
    private const val KEY_SHOW_LIVE_BUSES = "show_live_buses_on_map"
    private const val KEY_SHOW_TRAIN_STATIONS = "show_train_stations"
    private const val KEY_SHOW_SMS_SHORTCUT = "show_sms_shortcut"
    private const val KEY_SHOW_LEAVE_NOW = "show_leave_now"
    private const val KEY_SHOW_CLOSURE_BADGES = "show_closure_badges"
    private const val KEY_SHOW_LIVE_SCHEDULED_BADGE = "show_live_scheduled_badge"
    private const val KEY_OFFLINE_CACHE_ENABLED = "offline_cache_enabled"
    private const val KEY_SHOW_SHELTER_INDICATOR = "show_shelter_indicator"
    private const val KEY_LARGER_ACCESSIBLE_TEXT = "larger_accessible_text"
    private const val KEY_OFFLINE_STOPS = "offline_cached_stops_json"
    private const val KEY_OFFLINE_ARRIVALS = "offline_cached_arrivals_json"
    private const val KEY_OFFLINE_CACHE_TIME = "offline_cache_timestamp_ms"
    private const val KEY_WEEKLY_UPDATE_CHECK = "weekly_update_check_enabled"
    private const val KEY_LAST_UPDATE_CHECK_MS = "last_update_check_ms"
    private const val KEY_UPDATE_AVAILABLE_TAG = "update_available_tag"
    private const val KEY_SAVED_STOPS = "saved_stops_json"
    private const val KEY_SAVED_STOP_ALIASES = "saved_stop_aliases_json"
    private const val KEY_SELECTED_ROUTES_BY_STOP = "selected_routes_by_stop_json"
    private const val KEY_NATIONAL_RAIL_TOKEN = "national_rail_ldbws_token"
    private const val KEY_NR_SERVICE_DETAILS_KEY = "nr_service_details_api_key"
    private const val KEY_BODS_API_KEY = "bods_api_key"
    private const val KEY_RTT_USERNAME = "rtt_api_username"
    private const val KEY_RTT_PASSWORD = "rtt_api_password"
    private const val KEY_NATIONAL_RAIL_ENABLED = "national_rail_enabled"
    private const val KEY_BODS_ENABLED = "bods_enabled"
    private const val KEY_RTT_ENABLED = "rtt_enabled"
    private const val KEY_SAVED_TRIPS = "saved_trips_json"
    private const val KEY_RECENT_TRIPS = "recent_trips_json"
    private const val KEY_WIDGET_STOP_ID = "widget_stop_id"

    fun isDarkModeEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_DARK_MODE, false)
    }

    fun setDarkModeEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_DARK_MODE, enabled)
            .putString(KEY_THEME_MODE, if (enabled) AppThemeMode.OLED_DARK.id else AppThemeMode.LIGHT.id)
            .apply()
    }

    fun getThemeMode(context: Context): AppThemeMode {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_THEME_MODE, null)
        return AppThemeMode.fromId(saved)
    }

    fun setThemeMode(context: Context, mode: AppThemeMode) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_THEME_MODE, mode.id)
            .putBoolean(KEY_DARK_MODE, mode != AppThemeMode.LIGHT)
            .apply()
    }

    fun isShowLiveBusesEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_SHOW_LIVE_BUSES, true)
    }

    fun setShowLiveBusesEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SHOW_LIVE_BUSES, enabled)
            .apply()
    }

    fun isShowTrainStationsEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_SHOW_TRAIN_STATIONS, true)
    }

    fun setShowTrainStationsEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SHOW_TRAIN_STATIONS, enabled)
            .apply()
    }

    fun isShowSmsShortcutEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_SHOW_SMS_SHORTCUT, true)
    }

    fun setShowSmsShortcutEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SHOW_SMS_SHORTCUT, enabled)
            .apply()
    }

    fun isShowLeaveNowEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_SHOW_LEAVE_NOW, true)
    }

    fun setShowLeaveNowEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SHOW_LEAVE_NOW, enabled)
            .apply()
    }

    fun isShowClosureBadgesEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_SHOW_CLOSURE_BADGES, true)
    }

    fun setShowClosureBadgesEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SHOW_CLOSURE_BADGES, enabled)
            .apply()
    }

    fun isShowLiveScheduledBadgeEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_SHOW_LIVE_SCHEDULED_BADGE, true)
    }

    fun setShowLiveScheduledBadgeEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SHOW_LIVE_SCHEDULED_BADGE, enabled)
            .apply()
    }

    fun isOfflineCacheEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_OFFLINE_CACHE_ENABLED, true)
    }

    fun setOfflineCacheEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_OFFLINE_CACHE_ENABLED, enabled)
            .apply()
    }

    fun isShowShelterIndicatorEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_SHOW_SHELTER_INDICATOR, true)
    }

    fun setShowShelterIndicatorEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SHOW_SHELTER_INDICATOR, enabled)
            .apply()
    }

    fun isLargerAccessibleTextEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_LARGER_ACCESSIBLE_TEXT, false)
    }

    fun setLargerAccessibleTextEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_LARGER_ACCESSIBLE_TEXT, enabled)
            .apply()
    }

    fun isWeeklyUpdateCheckEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_WEEKLY_UPDATE_CHECK, true)
    }

    fun setWeeklyUpdateCheckEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_WEEKLY_UPDATE_CHECK, enabled)
            .apply()
    }

    fun getLastUpdateCheckMs(context: Context): Long {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getLong(KEY_LAST_UPDATE_CHECK_MS, 0L)
    }

    fun setLastUpdateCheckMs(context: Context, timeMs: Long) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_LAST_UPDATE_CHECK_MS, timeMs)
            .apply()
    }

    fun getUpdateAvailableTag(context: Context): String? {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_UPDATE_AVAILABLE_TAG, null)
            ?.takeIf { it.isNotBlank() }
    }

    fun setUpdateAvailableTag(context: Context, tag: String?) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_UPDATE_AVAILABLE_TAG, tag?.trim().orEmpty())
            .apply()
    }

    fun clearOfflineCache(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_OFFLINE_STOPS)
            .remove(KEY_OFFLINE_ARRIVALS)
            .remove(KEY_OFFLINE_CACHE_TIME)
            .apply()
    }

    /**
     * Exports all user settings, saved stops, trips, route filters, and API keys to JSON
     * (excluding transient offline cache) so users can back up and restore across reinstalls.
     */
    fun exportBackupJson(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val root = JSONObject().apply {
            put("app", "HorizonTravelTimes")
            put("backupVersion", 1)
            put("exportedAtMs", System.currentTimeMillis())
            put(KEY_THEME_MODE, prefs.getString(KEY_THEME_MODE, AppThemeMode.HORIZON.id))
            put(KEY_DARK_MODE, prefs.getBoolean(KEY_DARK_MODE, true))
            put(KEY_SHOW_LIVE_BUSES, prefs.getBoolean(KEY_SHOW_LIVE_BUSES, true))
            put(KEY_SHOW_TRAIN_STATIONS, prefs.getBoolean(KEY_SHOW_TRAIN_STATIONS, true))
            put(KEY_SHOW_SMS_SHORTCUT, prefs.getBoolean(KEY_SHOW_SMS_SHORTCUT, true))
            put(KEY_SHOW_LEAVE_NOW, prefs.getBoolean(KEY_SHOW_LEAVE_NOW, true))
            put(KEY_SHOW_CLOSURE_BADGES, prefs.getBoolean(KEY_SHOW_CLOSURE_BADGES, true))
            put(KEY_SHOW_LIVE_SCHEDULED_BADGE, prefs.getBoolean(KEY_SHOW_LIVE_SCHEDULED_BADGE, true))
            put(KEY_OFFLINE_CACHE_ENABLED, prefs.getBoolean(KEY_OFFLINE_CACHE_ENABLED, true))
            put(KEY_SHOW_SHELTER_INDICATOR, prefs.getBoolean(KEY_SHOW_SHELTER_INDICATOR, true))
            put(KEY_LARGER_ACCESSIBLE_TEXT, prefs.getBoolean(KEY_LARGER_ACCESSIBLE_TEXT, false))
            put(KEY_WEEKLY_UPDATE_CHECK, prefs.getBoolean(KEY_WEEKLY_UPDATE_CHECK, true))
            put(KEY_SAVED_STOPS, prefs.getString(KEY_SAVED_STOPS, "[]"))
            put(KEY_SELECTED_ROUTES_BY_STOP, prefs.getString(KEY_SELECTED_ROUTES_BY_STOP, "{}"))
            put(KEY_SAVED_TRIPS, prefs.getString(KEY_SAVED_TRIPS, "[]"))
            put(KEY_RECENT_TRIPS, prefs.getString(KEY_RECENT_TRIPS, "[]"))
            put(KEY_WIDGET_STOP_ID, prefs.getString(KEY_WIDGET_STOP_ID, ""))
            put(KEY_NATIONAL_RAIL_TOKEN, prefs.getString(KEY_NATIONAL_RAIL_TOKEN, ""))
            put(KEY_BODS_API_KEY, prefs.getString(KEY_BODS_API_KEY, ""))
            put(KEY_RTT_USERNAME, prefs.getString(KEY_RTT_USERNAME, ""))
            put(KEY_RTT_PASSWORD, prefs.getString(KEY_RTT_PASSWORD, ""))
        }
        return root.toString(2)
    }

    /**
     * Restores settings, saved stops, trips, route filters, and API keys from a JSON backup.
     * Returns the number of restored entries.
     */
    fun importBackupJson(context: Context, json: String): Result<Int> = runCatching {
        val root = JSONObject(json)
        val editor = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
        var restoredCount = 0

        val boolKeys = listOf(
            KEY_DARK_MODE,
            KEY_SHOW_LIVE_BUSES,
            KEY_SHOW_TRAIN_STATIONS,
            KEY_SHOW_SMS_SHORTCUT,
            KEY_SHOW_LEAVE_NOW,
            KEY_SHOW_CLOSURE_BADGES,
            KEY_SHOW_LIVE_SCHEDULED_BADGE,
            KEY_OFFLINE_CACHE_ENABLED,
            KEY_SHOW_SHELTER_INDICATOR,
            KEY_LARGER_ACCESSIBLE_TEXT,
            KEY_WEEKLY_UPDATE_CHECK
        )
        boolKeys.forEach { key ->
            if (root.has(key)) {
                editor.putBoolean(key, root.optBoolean(key))
                restoredCount++
            }
        }

        val stringKeys = listOf(
            KEY_THEME_MODE,
            KEY_SAVED_STOPS,
            KEY_SELECTED_ROUTES_BY_STOP,
            KEY_SAVED_TRIPS,
            KEY_RECENT_TRIPS,
            KEY_WIDGET_STOP_ID,
            KEY_NATIONAL_RAIL_TOKEN,
            KEY_BODS_API_KEY,
            KEY_RTT_USERNAME,
            KEY_RTT_PASSWORD
        )
        stringKeys.forEach { key ->
            if (root.has(key)) {
                editor.putString(key, root.optString(key))
                restoredCount++
            }
        }

        editor.apply()
        restoredCount
    }

    fun saveOfflineStopsCache(context: Context, stops: List<RouteStop>) {
        val arr = JSONArray()
        stops.take(30).forEach { stop ->
            arr.put(
                JSONObject().apply {
                    put("id", stop.id)
                    put("name", stop.name)
                    put("bay", stop.bay)
                    put("latitude", stop.latitude)
                    put("longitude", stop.longitude)
                    put("isNearby", stop.isNearby)
                    put("stopCode", stop.stopCode)
                    put("stopLetter", stop.stopLetter.orEmpty())
                    if (stop.bearingDegrees != null) put("bearingDegrees", stop.bearingDegrees.toDouble())
                    put("streetHint", stop.streetHint)
                    put("distanceMeters", stop.distanceMeters)
                    put("servingRoutes", JSONArray(stop.servingRoutes))
                    put("facilities", JSONArray(stop.facilities))
                    put("isTrainStation", stop.isTrainStation)
                }
            )
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_OFFLINE_STOPS, arr.toString())
            .putLong(KEY_OFFLINE_CACHE_TIME, System.currentTimeMillis())
            .apply()
    }

    fun loadOfflineStopsCache(context: Context): List<RouteStop> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_OFFLINE_STOPS, null) ?: return emptyList()
        return parseStopsJsonArray(raw)
    }

    fun saveOfflineArrivalsCache(context: Context, arrivals: List<BusArrival>) {
        val arr = JSONArray()
        arrivals.take(60).forEach { a ->
            arr.put(
                JSONObject().apply {
                    put("id", a.id)
                    put("routeId", a.routeId)
                    put("routeNumber", a.routeNumber)
                    put("routeName", a.routeName)
                    put("destination", a.destination)
                    put("stopId", a.stopId)
                    put("stopName", a.stopName)
                    put("bay", a.bay)
                    put("etaSeconds", a.etaSeconds)
                    put("totalJourneySeconds", a.totalJourneySeconds)
                    put("status", a.status.name)
                    put("occupancy", a.occupancy.name)
                    put("isWheelchairAccessible", a.isWheelchairAccessible)
                    put("isLiveGps", false)
                    put("isNightRoute", a.isNightRoute)
                    put("isNearby", a.isNearby)
                    put("currentStopLabel", a.currentStopLabel)
                    put("stopsAway", a.stopsAway)
                    put("vehicleId", a.vehicleId)
                    put("direction", a.direction)
                    put("isTrain", a.isTrain)
                    put("coachCount", a.coachCount)
                }
            )
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_OFFLINE_ARRIVALS, arr.toString())
            .putLong(KEY_OFFLINE_CACHE_TIME, System.currentTimeMillis())
            .apply()
    }

    fun loadOfflineArrivalsCache(context: Context): List<BusArrival> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_OFFLINE_ARRIVALS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val status = runCatching {
                        BusStatus.valueOf(obj.optString("status", BusStatus.ON_TIME.name))
                    }.getOrDefault(BusStatus.ON_TIME)
                    val occupancy = runCatching {
                        OccupancyLevel.valueOf(obj.optString("occupancy", OccupancyLevel.MEDIUM.name))
                    }.getOrDefault(OccupancyLevel.MEDIUM)
                    add(
                        BusArrival(
                            id = obj.optString("id"),
                            routeId = obj.optString("routeId"),
                            routeNumber = obj.optString("routeNumber"),
                            routeName = obj.optString("routeName"),
                            destination = obj.optString("destination"),
                            stopId = obj.optString("stopId"),
                            stopName = obj.optString("stopName"),
                            bay = obj.optString("bay"),
                            etaSeconds = obj.optInt("etaSeconds"),
                            totalJourneySeconds = obj.optInt("totalJourneySeconds", 600),
                            status = status,
                            occupancy = occupancy,
                            isWheelchairAccessible = obj.optBoolean("isWheelchairAccessible", true),
                            isLiveGps = false,
                            isNightRoute = obj.optBoolean("isNightRoute", false),
                            isNearby = obj.optBoolean("isNearby", true),
                            currentStopLabel = obj.optString("currentStopLabel"),
                            stopsAway = obj.optInt("stopsAway", 1),
                            routeColor = androidx.compose.ui.graphics.Color(0xFFDC241F),
                            darkBadgeBg = androidx.compose.ui.graphics.Color(0xFF1E293B),
                            stopSequence = emptyList(),
                            activeStopIndex = 0,
                            vehicleId = obj.optString("vehicleId"),
                            direction = obj.optString("direction"),
                            isTrain = obj.optBoolean("isTrain", false),
                            coachCount = obj.optInt("coachCount", 0)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun parseStopsJsonArray(raw: String): List<RouteStop> {
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val routesArr = obj.optJSONArray("servingRoutes")
                    val routes = buildList {
                        if (routesArr != null) {
                            for (j in 0 until routesArr.length()) {
                                add(routesArr.optString(j))
                            }
                        }
                    }
                    val facArr = obj.optJSONArray("facilities")
                    val facilities = buildList {
                        if (facArr != null) {
                            for (j in 0 until facArr.length()) {
                                add(facArr.optString(j))
                            }
                        }
                    }
                    add(
                        RouteStop(
                            id = obj.optString("id"),
                            name = obj.optString("name"),
                            bay = obj.optString("bay"),
                            position = MapPoint(0.5f, 0.5f),
                            latitude = obj.optDouble("latitude"),
                            longitude = obj.optDouble("longitude"),
                            isNearby = obj.optBoolean("isNearby"),
                            stopCode = obj.optString("stopCode"),
                            stopLetter = obj.optString("stopLetter").takeIf { it.isNotBlank() },
                            bearingDegrees = if (obj.has("bearingDegrees")) obj.optDouble("bearingDegrees").toFloat() else null,
                            streetHint = obj.optString("streetHint"),
                            distanceMeters = obj.optInt("distanceMeters"),
                            facilities = facilities.ifEmpty { listOf("TfL Live") },
                            servingRoutes = routes,
                            isTrainStation = obj.optBoolean("isTrainStation", false)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun loadSavedStops(context: Context): List<RouteStop> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_SAVED_STOPS, null) ?: return emptyList()
        return parseStopsJsonArray(raw)
    }

    fun saveStops(context: Context, stops: List<RouteStop>) {
        val arr = JSONArray()
        stops.forEach { stop ->
            val obj = JSONObject().apply {
                put("id", stop.id)
                put("name", stop.name)
                put("bay", stop.bay)
                put("latitude", stop.latitude)
                put("longitude", stop.longitude)
                put("isNearby", stop.isNearby)
                put("stopCode", stop.stopCode)
                put("stopLetter", stop.stopLetter.orEmpty())
                if (stop.bearingDegrees != null) put("bearingDegrees", stop.bearingDegrees.toDouble())
                put("streetHint", stop.streetHint)
                put("distanceMeters", stop.distanceMeters)
                put("servingRoutes", JSONArray(stop.servingRoutes))
                put("facilities", JSONArray(stop.facilities))
                put("isTrainStation", stop.isTrainStation)
            }
            arr.put(obj)
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SAVED_STOPS, arr.toString())
            .apply()
    }

    fun loadSelectedRoutesByStop(context: Context): Map<String, Set<String>> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_SELECTED_ROUTES_BY_STOP, null) ?: return emptyMap()
        return runCatching {
            val root = JSONObject(raw)
            val result = mutableMapOf<String, Set<String>>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val stopId = keys.next()
                val arr = root.optJSONArray(stopId) ?: continue
                val set = mutableSetOf<String>()
                for (i in 0 until arr.length()) {
                    val value = arr.optString(i)
                    if (value.isNotBlank()) set.add(value)
                }
                if (set.isNotEmpty()) result[stopId] = set
            }
            result
        }.getOrDefault(emptyMap())
    }

    fun saveSelectedRoutesByStop(context: Context, map: Map<String, Set<String>>) {
        val root = JSONObject()
        map.forEach { (stopId, routes) ->
            if (routes.isNotEmpty()) {
                root.put(stopId, JSONArray(routes.toList()))
            }
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SELECTED_ROUTES_BY_STOP, root.toString())
            .apply()
    }

    fun isNationalRailEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_NATIONAL_RAIL_ENABLED, true)
    }

    fun setNationalRailEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_NATIONAL_RAIL_ENABLED, enabled)
            .apply()
    }

    fun isBodsEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_BODS_ENABLED, true)
    }

    fun setBodsEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_BODS_ENABLED, enabled)
            .apply()
    }

    fun isRttEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_RTT_ENABLED, true)
    }

    fun setRttEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_RTT_ENABLED, enabled)
            .apply()
    }

    fun getNrServiceDetailsKey(context: Context): String {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_NR_SERVICE_DETAILS_KEY, "")
            .orEmpty()
    }

    fun setNrServiceDetailsKey(context: Context, key: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_NR_SERVICE_DETAILS_KEY, key.trim())
            .apply()
    }

    fun getNationalRailToken(context: Context): String {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_NATIONAL_RAIL_TOKEN, "")
            .orEmpty()
    }

    fun setNationalRailToken(context: Context, token: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_NATIONAL_RAIL_TOKEN, token.trim())
            .apply()
    }

    fun getBodsApiKey(context: Context): String {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_BODS_API_KEY, "")
            .orEmpty()
    }

    fun setBodsApiKey(context: Context, key: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_BODS_API_KEY, key.trim())
            .apply()
    }

    fun getRttUsername(context: Context): String {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_RTT_USERNAME, "")
            .orEmpty()
    }

    fun setRttUsername(context: Context, username: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_RTT_USERNAME, username.trim())
            .apply()
    }

    fun getRttPassword(context: Context): String {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_RTT_PASSWORD, "")
            .orEmpty()
    }

    fun setRttPassword(context: Context, password: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_RTT_PASSWORD, password.trim())
            .apply()
    }

    fun getWidgetStopId(context: Context): String? {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_WIDGET_STOP_ID, null)
            ?.takeIf { it.isNotBlank() }
    }

    fun setWidgetStopId(context: Context, stopId: String?) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_WIDGET_STOP_ID, stopId?.trim().orEmpty())
            .apply()
    }

    fun loadSavedTrips(context: Context): List<SavedTrip> {
        return loadTripList(context, KEY_SAVED_TRIPS)
    }

    fun saveTrips(context: Context, trips: List<SavedTrip>) {
        saveTripList(context, KEY_SAVED_TRIPS, trips)
    }

    fun loadRecentTrips(context: Context): List<SavedTrip> {
        return loadTripList(context, KEY_RECENT_TRIPS)
    }

    fun saveRecentTrips(context: Context, trips: List<SavedTrip>) {
        saveTripList(context, KEY_RECENT_TRIPS, trips.take(6))
    }

    private fun loadTripList(context: Context, key: String): List<SavedTrip> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(key, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val toName = obj.optString("toName")
                    val toParam = obj.optString("toParam")
                    if (toName.isBlank() || toParam.isBlank()) continue
                    add(
                        SavedTrip(
                            id = obj.optString("id").ifBlank { "${obj.optString("fromName")}->$toName" },
                            fromName = obj.optString("fromName").ifBlank { "My GPS" },
                            fromParam = obj.optString("fromParam"),
                            useGpsFrom = obj.optBoolean("useGpsFrom", false),
                            toName = toName,
                            toParam = toParam
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun getSavedStopAliases(context: Context): Map<String, String> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_SAVED_STOP_ALIASES, null) ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            buildMap {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = obj.optString(k).trim()
                    if (k.isNotBlank() && v.isNotBlank()) put(k, v)
                }
            }
        }.getOrDefault(emptyMap())
    }

    fun setSavedStopAlias(context: Context, stopId: String, alias: String) {
        val current = getSavedStopAliases(context).toMutableMap()
        val clean = alias.trim()
        if (clean.isEmpty()) current.remove(stopId) else current[stopId] = clean
        val obj = JSONObject().apply {
            current.forEach { (k, v) -> put(k, v) }
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SAVED_STOP_ALIASES, obj.toString())
            .apply()
    }

    fun saveTripList(context: Context, key: String, trips: List<SavedTrip>) {
        val arr = JSONArray()
        trips.forEach { trip ->
            arr.put(
                JSONObject().apply {
                    put("id", trip.id)
                    put("fromName", trip.fromName)
                    put("fromParam", trip.fromParam)
                    put("useGpsFrom", trip.useGpsFrom)
                    put("toName", trip.toName)
                    put("toParam", trip.toParam)
                }
            )
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(key, arr.toString())
            .apply()
    }
}

data class SavedTrip(
    val id: String,
    val fromName: String,
    val fromParam: String,
    val useGpsFrom: Boolean,
    val toName: String,
    val toParam: String
) {
    val label: String
        get() = "$fromName → $toName"
}
