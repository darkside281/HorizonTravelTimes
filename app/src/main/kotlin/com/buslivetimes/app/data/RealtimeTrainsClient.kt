package com.buslivetimes.app.data

import android.util.Log
import androidx.compose.ui.graphics.Color
import com.buslivetimes.app.ui.theme.RouteIndigo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * Optional live UK National Rail client using the Realtime Trains Next-Generation API
 * (https://data.rtt.io). Powered by Realtime Trains (https://www.realtimetrains.co.uk/).
 *
 * Users supply their own personal API refresh token from https://api-portal.rtt.io/
 * (stored ONLY locally in SharedPreferences — never embedded in source or commits).
 */
object RealtimeTrainsClient {

    private const val TAG = "RealtimeTrainsClient"
    private const val BASE_URL = "https://data.rtt.io"

    private var cachedRefreshToken: String? = null
    private var cachedAccessToken: String? = null
    private var cachedAccessExpiresMs: Long = 0L

    private fun getAccessToken(refreshToken: String): String {
        val nowMs = System.currentTimeMillis()
        if (cachedRefreshToken == refreshToken &&
            !cachedAccessToken.isNullOrBlank() &&
            nowMs < cachedAccessExpiresMs - 60_000L
        ) {
            return cachedAccessToken!!
        }

        val conn = (URL("$BASE_URL/api/get_access_token").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8000
            readTimeout = 10000
            useCaches = false
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Authorization", "Bearer $refreshToken")
            setRequestProperty("User-Agent", "HorizonTravelTimesAndroid/1.9")
        }

        val body = try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                error("RTT access token HTTP $code: ${text.take(120)}")
            }
            text
        } finally {
            conn.disconnect()
        }

        val root = JSONObject(body)
        val token = root.optString("token").takeIf { it.isNotBlank() }
            ?: error("RTT access token missing from response")
        val validUntilMs = parseIsoToMillis(root.optString("validUntil")) ?: (nowMs + 10 * 60_000L)

        cachedRefreshToken = refreshToken
        cachedAccessToken = token
        cachedAccessExpiresMs = validUntilMs
        return token
    }

    suspend fun fetchDepartures(
        stop: RouteStop,
        refreshToken: String,
        limit: Int = 12
    ): Result<List<BusArrival>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanRefresh = refreshToken.trim()
            if (cleanRefresh.isEmpty()) error("No Realtime Trains API token configured")

            val crs = NationalRailClient.resolveCrsCode(stop.name)
                ?: error("Unknown CRS code for ${stop.name}")

            val accessToken = getAccessToken(cleanRefresh)

            val urlStr = "$BASE_URL/gb-nr/location?code=$crs&timeWindow=90"
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 10000
                useCaches = false
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Authorization", "Bearer $accessToken")
                setRequestProperty("User-Agent", "HorizonTravelTimesAndroid/1.9")
            }

            val code = conn.responseCode
            if (code == 204) {
                conn.disconnect()
                return@runCatching emptyList()
            }
            val body = try {
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (code !in 200..299) {
                    if (code == 401 || code == 403) cachedAccessToken = null
                    error("RTT location HTTP $code: ${text.take(120)}")
                }
                text
            } finally {
                conn.disconnect()
            }

            val root = JSONObject(body)
            val services = root.optJSONArray("services") ?: return@runCatching emptyList()
            val nowMs = System.currentTimeMillis()
            val results = mutableListOf<BusArrival>()

            for (i in 0 until services.length()) {
                if (results.size >= limit) break
                val svc = services.optJSONObject(i) ?: continue
                val temporal = svc.optJSONObject("temporalData") ?: continue
                val departure = temporal.optJSONObject("departure") ?: continue
                val meta = svc.optJSONObject("locationMetadata")
                val schedMeta = svc.optJSONObject("scheduleMetadata")

                val displayAs = temporal.optString("displayAs")
                val isCancelled = displayAs.contains("CANCELLED", ignoreCase = true) ||
                    departure.optBoolean("isCancelled", false)

                val plannedIso = departure.optString("scheduleAdvertised").takeIf { it.isNotBlank() && it != "null" }
                    ?: departure.optString("scheduleInternal").takeIf { it.isNotBlank() && it != "null" }
                    ?: extractIsoTime(departure.optJSONObject("schedule"))
                    ?: extractIsoTime(departure.optJSONObject("planned"))
                val realIso = departure.optString("realtimeActual").takeIf { it.isNotBlank() && it != "null" }
                    ?: departure.optString("realtimeForecast").takeIf { it.isNotBlank() && it != "null" }
                    ?: extractIsoTime(departure.optJSONObject("realtime"))
                    ?: plannedIso

                val realMs = realIso?.let { parseIsoToMillis(it) } ?: continue
                val etaSeconds = ((realMs - nowMs) / 1000L).toInt()
                if (etaSeconds < -60) continue

                val plannedMs = plannedIso?.let { parseIsoToMillis(it) } ?: realMs
                val isDelayed = (realMs - plannedMs) >= 60_000L

                val destArr = svc.optJSONArray("destination")
                val destObj = destArr?.optJSONObject(0)
                val destName = destObj?.optJSONObject("location")?.optString("description")
                    ?.takeIf { it.isNotBlank() }
                    ?: destObj?.optJSONObject("location")?.optString("name")
                    ?.takeIf { it.isNotBlank() }
                    ?: destObj?.optString("description")
                    ?.takeIf { it.isNotBlank() }
                    ?: "In service"

                val platformObj = meta?.optJSONObject("platform")
                val platformVal = platformObj?.optString("actual")
                    ?.takeIf { it.isNotBlank() && it != "null" }
                    ?: platformObj?.optString("forecast")
                        ?.takeIf { it.isNotBlank() && it != "null" }
                    ?: platformObj?.optString("planned")
                        ?.takeIf { it.isNotBlank() && it != "null" }
                    ?: ""
                val platformLabel = if (platformVal.isNotBlank()) "Platform $platformVal" else "Live Departures"
                val numVehicles = meta?.optInt("numberOfVehicles", 0) ?: 0

                val operatorRaw = schedMeta?.optJSONObject("operator")?.optString("name")
                    ?.takeIf { it.isNotBlank() }
                    ?: schedMeta?.optString("operator")
                    ?.takeIf { it.isNotBlank() && !it.startsWith("{") }
                    ?: "National Rail"
                val displayOperator = when {
                    operatorRaw.contains("Southeastern", ignoreCase = true) -> "Southeastern"
                    operatorRaw.contains("Thameslink", ignoreCase = true) -> "Thameslink"
                    operatorRaw.contains("Southern", ignoreCase = true) -> "Southern"
                    operatorRaw.contains("Elizabeth", ignoreCase = true) -> "Elizabeth line"
                    else -> operatorRaw.take(14)
                }

                val serviceId = schedMeta?.optString("uniqueIdentity")?.ifBlank { null }
                    ?: schedMeta?.optString("serviceUid")?.ifBlank { null }
                    ?: schedMeta?.optString("identity")?.ifBlank { null }
                    ?: "${crs}_$i"
                val clockHint = plannedIso?.substringAfter("T", "")?.take(5).orEmpty()
                val coachHint = if (numVehicles > 0) "$numVehicles coaches" else ""
                val routeNameText = when {
                    isCancelled -> "Cancelled"
                    platformVal.isNotBlank() && coachHint.isNotBlank() -> "$platformLabel • $coachHint"
                    platformVal.isNotBlank() -> platformLabel
                    coachHint.isNotBlank() -> coachHint
                    else -> displayOperator
                }

                results.add(
                    BusArrival(
                        id = "rtt_${serviceId}_$clockHint",
                        routeId = operatorRaw.lowercase(Locale.ROOT),
                        routeNumber = displayOperator,
                        routeName = routeNameText,
                        destination = destName,
                        stopId = stop.id,
                        stopName = stop.name,
                        bay = platformLabel,
                        etaSeconds = etaSeconds.coerceAtLeast(0),
                        totalJourneySeconds = (etaSeconds + 600).coerceAtLeast(900),
                        status = if (isDelayed || isCancelled) BusStatus.SLIGHT_DELAY else BusStatus.ON_TIME,
                        occupancy = OccupancyLevel.MEDIUM,
                        isWheelchairAccessible = true,
                        isLiveGps = true,
                        isNightRoute = false,
                        isNearby = stop.isNearby,
                        currentStopLabel = if (isCancelled) "Cancelled" else "Scheduled $clockHint • Realtime Trains",
                        stopsAway = 1,
                        routeColor = RouteIndigo,
                        darkBadgeBg = Color(0xFF1E2245),
                        stopSequence = listOf("Approaching", stop.name.substringBefore("(").trim(), destName.substringBefore("(").trim()),
                        activeStopIndex = if (etaSeconds <= 180) 1 else 0,
                        vehicleId = serviceId,
                        direction = "",
                        isTrain = true,
                        coachCount = numVehicles
                    )
                )
            }

            results.sortedBy { it.etaSeconds }
        }.onFailure { err ->
            Log.e(TAG, "fetchDepartures failed for ${stop.name}", err)
        }
    }

    /**
     * Fetches real calling stops for a specific National Rail service from data.rtt.io/gb-nr/service.
     */
    suspend fun fetchServiceStops(
        serviceIdentity: String,
        refreshToken: String,
        fromStationName: String? = null,
        includePrevious: Boolean = false
    ): List<OrderedRouteStop> = withContext(Dispatchers.IO) {
        if (serviceIdentity.isBlank() || refreshToken.isBlank()) return@withContext emptyList()
        runCatching {
            val accessToken = getAccessToken(refreshToken.trim())
            val today = SimpleDateFormat("yyyy-MM-dd", Locale.UK).format(java.util.Date())
            val encodedId = java.net.URLEncoder.encode(serviceIdentity, "UTF-8")
            val candidateUrls = buildList {
                if (serviceIdentity.contains(":")) {
                    val parts = serviceIdentity.split(":")
                    add("$BASE_URL/gb-nr/service?uniqueIdentity=$encodedId")
                    if (parts.size >= 3 && parts[1].isNotBlank() && parts[2].isNotBlank()) {
                        val encPartId = java.net.URLEncoder.encode(parts[1], "UTF-8")
                        val encDate = java.net.URLEncoder.encode(parts[2], "UTF-8")
                        add("$BASE_URL/gb-nr/service?identity=$encPartId&departureDate=$encDate")
                    }
                } else {
                    add("$BASE_URL/gb-nr/service?identity=$encodedId&departureDate=$today")
                    add("$BASE_URL/gb-nr/service?uniqueIdentity=$encodedId")
                }
            }

            var root: JSONObject? = null
            for (urlStr in candidateUrls) {
                val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 8000
                    readTimeout = 10000
                    useCaches = false
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("Authorization", "Bearer $accessToken")
                    setRequestProperty("User-Agent", "HorizonTravelTimesAndroid/1.9")
                }
                val code = conn.responseCode
                val body = try {
                    val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                    stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                } finally {
                    conn.disconnect()
                }
                if (code in 200..299 && body.isNotBlank()) {
                    val parsed = JSONObject(body)
                    val locs = parsed.optJSONArray("locations")
                        ?: parsed.optJSONObject("service")?.optJSONArray("locations")
                    if (locs != null && locs.length() > 0) {
                        root = parsed
                        break
                    }
                } else {
                    Log.w(TAG, "fetchServiceStops HTTP $code for $urlStr: ${body.take(120)}")
                }
            }

            val locations = root?.optJSONArray("locations")
                ?: root?.optJSONObject("service")?.optJSONArray("locations")
                ?: return@runCatching emptyList()
            val allStops = buildList {
                for (i in 0 until locations.length()) {
                    val locObj = locations.optJSONObject(i) ?: continue
                    val temporal = locObj.optJSONObject("temporalData")
                    val callType = temporal?.optString("scheduledCallType").orEmpty()
                    if (callType.equals("PASS", ignoreCase = true)) continue
                    val desc = locObj.optJSONObject("location")?.optString("description")
                        ?.takeIf { it.isNotBlank() } ?: continue
                    val depTime = temporal?.optJSONObject("departure")
                        ?.optString("realtimeForecast")?.substringAfter("T", "")?.take(5)
                        ?.takeIf { it.isNotBlank() }
                        ?: temporal?.optJSONObject("departure")
                            ?.optString("scheduleAdvertised")?.substringAfter("T", "")?.take(5)
                            ?.takeIf { it.isNotBlank() }
                        ?: temporal?.optJSONObject("arrival")
                            ?.optString("scheduleAdvertised")?.substringAfter("T", "")?.take(5)
                        .orEmpty()
                    val displayName = if (depTime.isNotBlank()) "$desc ($depTime)" else desc
                    val lat = locObj.optJSONObject("location")?.optDouble("latitude", 0.0) ?: 0.0
                    val lon = locObj.optJSONObject("location")?.optDouble("longitude", 0.0) ?: 0.0
                    add(OrderedRouteStop("rtt_loc_$i", displayName, lat, lon))
                }
            }
            if (includePrevious) {
                allStops
            } else {
                val cleanFrom = fromStationName?.substringBefore("(")?.trim()?.removeSuffix("Rail Station")?.trim().orEmpty()
                val startIdx = if (cleanFrom.isNotBlank()) {
                    allStops.indexOfFirst { it.name.contains(cleanFrom, ignoreCase = true) }
                } else -1
                if (startIdx >= 0) allStops.subList(startIdx, allStops.size) else allStops
            }
        }.onFailure { err ->
            Log.e(TAG, "fetchServiceStops failed for $serviceIdentity", err)
        }.getOrDefault(emptyList())
    }

    private fun extractIsoTime(obj: JSONObject?): String? {
        if (obj == null) return null
        return obj.optString("publicTime").takeIf { it.isNotBlank() && it != "null" }
            ?: obj.optString("workingTime").takeIf { it.isNotBlank() && it != "null" }
            ?: obj.optString("time").takeIf { it.isNotBlank() && it != "null" }
            ?: obj.optString("value").takeIf { it.isNotBlank() && it != "null" }
    }

    private fun parseIsoToMillis(iso: String): Long? {
        if (iso.isBlank()) return null
        return runCatching {
            val normalized = iso.substringBefore(".")
                .replace("Z", "")
                .substringBefore("+")
            val isUtc = iso.endsWith("Z")
            val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.UK).apply {
                timeZone = if (isUtc) TimeZone.getTimeZone("UTC") else TimeZone.getTimeZone("Europe/London")
            }
            fmt.parse(normalized)?.time
        }.getOrNull()
    }
}
