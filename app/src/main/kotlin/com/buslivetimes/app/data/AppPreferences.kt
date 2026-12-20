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
    private const val KEY_SAVED_STOPS = "saved_stops_json"
    private const val KEY_SELECTED_ROUTES_BY_STOP = "selected_routes_by_stop_json"
    private const val KEY_NATIONAL_RAIL_TOKEN = "national_rail_ldbws_token"
    private const val KEY_BODS_API_KEY = "bods_api_key"
    private const val KEY_RTT_USERNAME = "rtt_api_username"
    private const val KEY_RTT_PASSWORD = "rtt_api_password"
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

    fun loadSavedStops(context: Context): List<RouteStop> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_SAVED_STOPS, null) ?: return emptyList()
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

    private fun saveTripList(context: Context, key: String, trips: List<SavedTrip>) {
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
