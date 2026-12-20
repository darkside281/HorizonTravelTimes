package com.buslivetimes.app.data

import android.location.Location
import android.util.Log
import androidx.compose.ui.graphics.Color
import com.buslivetimes.app.ui.theme.RouteAmber
import com.buslivetimes.app.ui.theme.RouteBlue
import com.buslivetimes.app.ui.theme.RouteIndigo
import com.buslivetimes.app.ui.theme.RouteOrange
import com.buslivetimes.app.ui.theme.RouteTeal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.abs
import kotlin.math.roundToInt

object TflTransitClient {

    private const val TAG = "TflTransitClient"
    private val palette = listOf(RouteBlue, RouteTeal, RouteIndigo, RouteOrange, RouteAmber)
    private val routeSequenceCache = mutableMapOf<String, RouteSequenceData>()

    /**
     * Fetches and caches the direction-matched TfL Route Sequence (ordered stops + road polyline).
     */
    suspend fun fetchRouteSequence(lineId: String, direction: String): RouteSequenceData? =
        withContext(Dispatchers.IO) {
            val cleanLine = lineId.lowercase().trim()
            val cleanDir = if (direction.equals("outbound", ignoreCase = true)) "outbound" else "inbound"
            val cacheKey = "$cleanLine:$cleanDir"
            routeSequenceCache[cacheKey]?.let { return@withContext it }

            val dirsToTry = listOf(cleanDir, if (cleanDir == "inbound") "outbound" else "inbound")
            for (dir in dirsToTry) {
                val data = runCatching {
                    val body = httpGet("https://api.tfl.gov.uk/Line/$cleanLine/Route/Sequence/$dir")
                    val root = JSONObject(body)

                    // Parse ordered stops in travel sequence
                    val stopSequences = root.optJSONArray("stopPointSequences")
                    val orderedStops = mutableListOf<OrderedRouteStop>()
                    if (stopSequences != null && stopSequences.length() > 0) {
                        val firstSeq = stopSequences.optJSONObject(0)
                        val stopPts = firstSeq?.optJSONArray("stopPoint")
                        if (stopPts != null) {
                            for (i in 0 until stopPts.length()) {
                                val sp = stopPts.optJSONObject(i) ?: continue
                                val id = sp.optString("id").takeIf { it.isNotBlank() } ?: continue
                                val lat = sp.optDouble("lat", Double.NaN)
                                val lon = sp.optDouble("lon", Double.NaN)
                                if (lat.isNaN() || lon.isNaN()) continue
                                val name = sp.optString("name").ifBlank { "Stop" }
                                orderedStops.add(OrderedRouteStop(id, name, lat, lon))
                            }
                        }
                    }

                    // Parse road-following polyline
                    val lineStrings = root.optJSONArray("lineStrings")
                    val polyline = mutableListOf<GeoCoord>()
                    if (lineStrings != null && lineStrings.length() > 0) {
                        val outer = JSONArray(lineStrings.optString(0))
                        val segment = outer.optJSONArray(0)
                        if (segment != null) {
                            for (i in 0 until segment.length()) {
                                val pair = segment.optJSONArray(i) ?: continue
                                val lon = pair.optDouble(0, Double.NaN)
                                val lat = pair.optDouble(1, Double.NaN)
                                if (!lat.isNaN() && !lon.isNaN()) {
                                    polyline.add(GeoCoord(lat, lon))
                                }
                            }
                        }
                    }

                    if (polyline.size >= 2 || orderedStops.size >= 2) {
                        RouteSequenceData(
                            lineId = cleanLine,
                            direction = dir,
                            orderedStops = orderedStops,
                            polyline = polyline
                        )
                    } else null
                }.getOrNull()

                if (data != null) {
                    routeSequenceCache[cacheKey] = data
                    return@withContext data
                }
            }
            null
        }

    /**
     * Fetches whole-route TfL predictions for the line and extracts the EXACT next stop
     * for the given vehicleId (smallest timeToStation across the entire route).
     */
    suspend fun fetchVehicleNextStop(lineId: String, vehicleId: String): VehicleLiveFix? =
        withContext(Dispatchers.IO) {
            if (vehicleId.isBlank()) return@withContext null
            runCatching {
                val cleanLine = lineId.lowercase().trim()
                val body = httpGet("https://api.tfl.gov.uk/Line/$cleanLine/Arrivals")
                val array = JSONArray(body)
                var best: VehicleLiveFix? = null

                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val vid = obj.optString("vehicleId")
                    if (!vid.equals(vehicleId, ignoreCase = true)) continue

                    val tts = obj.optInt("timeToStation", Int.MAX_VALUE)
                    if (tts < 0) continue
                    val naptan = obj.optString("naptanId").takeIf { it.isNotBlank() } ?: continue
                    val stationName = obj.optString("stationName").ifBlank { "Next stop" }
                    val direction = obj.optString("direction").ifBlank { "inbound" }
                    val bearingStr = obj.optString("bearing")
                    val bearing = bearingStr.toFloatOrNull()

                    if (best == null || tts < best.timeToNextStopSeconds) {
                        best = VehicleLiveFix(
                            vehicleId = vid,
                            lineId = cleanLine,
                            direction = direction,
                            nextStopNaptanId = naptan,
                            nextStopName = stationName,
                            timeToNextStopSeconds = tts,
                            bearingDegrees = bearing
                        )
                    }
                }
                best
            }.onFailure { err ->
                Log.e(TAG, "fetchVehicleNextStop failed for $lineId/$vehicleId", err)
            }.getOrNull()
        }

    /**
     * Backward-compatible polyline helper.
     */
    suspend fun fetchRoutePolyline(lineId: String): List<GeoCoord> =
        fetchRouteSequence(lineId, "inbound")?.polyline.orEmpty()

    /**
     * Finds the route sequence direction containing [stopId] and returns the stop itself
     * followed by every subsequent stop along the route to the terminus.
     */
    suspend fun fetchUpcomingStopsAfter(lineId: String, stopId: String): List<OrderedRouteStop> =
        withContext(Dispatchers.IO) {
            for (dir in listOf("inbound", "outbound")) {
                val seq = fetchRouteSequence(lineId, dir) ?: continue
                val idx = seq.orderedStops.indexOfFirst { it.naptanId == stopId }
                if (idx >= 0) {
                    return@withContext seq.orderedStops.subList(idx, seq.orderedStops.size)
                }
            }
            // Fallback: return inbound stop list if exact naptanId wasn't matched
            fetchRouteSequence(lineId, "inbound")?.orderedStops.orEmpty()
        }

    /**
     * Fetches real bus stops near the given GPS coordinates from the Transport for London Unified API.
     */
    suspend fun fetchNearbyBusStops(
        latitude: Double,
        longitude: Double,
        radiusMeters: Int = 850
    ): Result<List<RouteStop>> = withContext(Dispatchers.IO) {
        runCatching {
            val urlStr =
                "https://api.tfl.gov.uk/StopPoint?stopTypes=NaptanPublicBusCoachTram&lat=$latitude&lon=$longitude&radius=$radiusMeters&useStopPointHierarchy=false"
            val body = httpGet(urlStr)
            val root = JSONObject(body)
            val array = root.optJSONArray("stopPoints") ?: return@runCatching emptyList()
            val results = mutableListOf<RouteStop>()

            for (i in 0 until array.length()) {
                val sp = array.optJSONObject(i) ?: continue
                val naptanId = sp.optString("naptanId").takeIf { it.isNotBlank() } ?: continue
                val modesArr = sp.optJSONArray("modes")
                val hasBus = modesArr == null || (0 until modesArr.length()).any {
                    modesArr.optString(it).equals("bus", ignoreCase = true)
                }
                if (!hasBus) continue

                val lat = sp.optDouble("lat", Double.NaN)
                val lon = sp.optDouble("lon", Double.NaN)
                if (lat.isNaN() || lon.isNaN()) continue

                val commonName = sp.optString("commonName").takeIf { it.isNotBlank() } ?: "Bus Stop"
                val stopLetter = sp.optString("stopLetter").takeIf { it.isNotBlank() }
                val indicator = sp.optString("indicator").takeIf { it.isNotBlank() }
                    ?: stopLetter?.let { "Stop $it" }
                    ?: "Bus Stop"
                val icsCode = sp.optString("icsCode").takeIf { it.isNotBlank() } ?: naptanId.takeLast(5)

                val linesArr = sp.optJSONArray("lines")
                val routes = buildList {
                    if (linesArr != null) {
                        for (j in 0 until linesArr.length()) {
                            val lineName = linesArr.optJSONObject(j)?.optString("name").orEmpty()
                            if (lineName.isNotBlank() && lineName !in this) add(lineName)
                        }
                    }
                }.take(6)

                val additional = sp.optJSONArray("additionalProperties")
                var towards: String? = null
                var compassBearing: Float? = null
                val facilities = mutableListOf("Live Countdown")
                if (additional != null) {
                    for (j in 0 until additional.length()) {
                        val prop = additional.optJSONObject(j) ?: continue
                        val key = prop.optString("key")
                        val value = prop.optString("value")
                        if (key.equals("Towards", ignoreCase = true) && value.isNotBlank()) {
                            towards = "Towards $value"
                        }
                        if (key.equals("CompassPoint", ignoreCase = true) && value.isNotBlank()) {
                            if (towards == null) towards = "Heading $value"
                            compassBearing = compassPointToDegrees(value)
                        }
                        if (key.equals("Accessibility", ignoreCase = true) && value.isNotBlank()) {
                            facilities.add("Step-free")
                        }
                    }
                }
                facilities.add("TfL Live")

                val distOut = FloatArray(1)
                Location.distanceBetween(latitude, longitude, lat, lon, distOut)
                val distanceMeters = distOut[0].roundToInt().coerceAtLeast(1)

                results.add(
                    RouteStop(
                        id = naptanId,
                        name = commonName,
                        bay = indicator,
                        position = MapPoint(0.5f, 0.5f),
                        latitude = lat,
                        longitude = lon,
                        isNearby = distanceMeters <= 600,
                        stopCode = stopLetter ?: icsCode,
                        stopLetter = stopLetter,
                        bearingDegrees = compassBearing,
                        streetHint = towards ?: "TfL Bus Stop • #$icsCode",
                        distanceMeters = distanceMeters,
                        facilities = facilities.distinct(),
                        servingRoutes = routes
                    )
                )
            }

            results.sortedBy { it.distanceMeters }.take(25)
        }.onFailure { err ->
            Log.e(TAG, "fetchNearbyBusStops failed", err)
        }
    }

    /**
     * Fetches real nearby Rail / Underground / Elizabeth line / Overground / DLR stations from TfL.
     */
    suspend fun fetchNearbyTrainStations(
        latitude: Double,
        longitude: Double,
        radiusMeters: Int = 2500
    ): Result<List<RouteStop>> = withContext(Dispatchers.IO) {
        runCatching {
            val urlStr =
                "https://api.tfl.gov.uk/StopPoint?stopTypes=NaptanRailStation,NaptanMetroStation&lat=$latitude&lon=$longitude&radius=$radiusMeters&useStopPointHierarchy=false"
            val body = httpGet(urlStr)
            val root = JSONObject(body)
            val array = root.optJSONArray("stopPoints") ?: return@runCatching emptyList()
            val results = mutableListOf<RouteStop>()

            for (i in 0 until array.length()) {
                val sp = array.optJSONObject(i) ?: continue
                val naptanId = sp.optString("naptanId").takeIf { it.isNotBlank() } ?: continue
                val lat = sp.optDouble("lat", Double.NaN)
                val lon = sp.optDouble("lon", Double.NaN)
                if (lat.isNaN() || lon.isNaN()) continue

                val commonName = sp.optString("commonName").takeIf { it.isNotBlank() } ?: "Rail Station"
                val icsCode = sp.optString("icsCode").takeIf { it.isNotBlank() } ?: naptanId.takeLast(5)

                val modesArr = sp.optJSONArray("modes")
                val railModes = buildList {
                    if (modesArr != null) {
                        for (j in 0 until modesArr.length()) {
                            val mode = modesArr.optString(j)
                            if (mode != "bus" && mode.isNotBlank()) {
                                add(mode.replace("-", " ").replaceFirstChar { it.uppercase() })
                            }
                        }
                    }
                }

                val linesArr = sp.optJSONArray("lines")
                val railLines = buildList {
                    if (linesArr != null) {
                        for (j in 0 until linesArr.length()) {
                            val lineName = linesArr.optJSONObject(j)?.optString("name").orEmpty()
                            // Filter out bus numbers on interchange stations so train lines stand out
                            if (lineName.isNotBlank() && lineName.none { it.isDigit() } && lineName !in this) {
                                add(lineName)
                            }
                        }
                    }
                }.take(5)

                val distOut = FloatArray(1)
                Location.distanceBetween(latitude, longitude, lat, lon, distOut)
                val distanceMeters = distOut[0].roundToInt().coerceAtLeast(1)

                results.add(
                    RouteStop(
                        id = naptanId,
                        name = commonName.removeSuffix(" Rail Station"),
                        bay = "Station",
                        position = MapPoint(0.5f, 0.5f),
                        latitude = lat,
                        longitude = lon,
                        isNearby = distanceMeters <= 1200,
                        stopCode = icsCode,
                        stopLetter = null,
                        bearingDegrees = null,
                        streetHint = railModes.joinToString(" • ").ifBlank { "Rail Station" },
                        distanceMeters = distanceMeters,
                        facilities = (railModes + "Rail Station" + "TfL").distinct(),
                        servingRoutes = railLines.ifEmpty { listOf("Rail") },
                        isTrainStation = true
                    )
                )
            }

            results.sortedBy { it.distanceMeters }.take(12)
        }.onFailure { err ->
            Log.e(TAG, "fetchNearbyTrainStations failed", err)
        }
    }

    /**
     * Fetches real live bus countdown arrivals for a specific TfL stop (by naptanId).
     */
    suspend fun fetchLiveArrivals(stop: RouteStop): Result<List<BusArrival>> = withContext(Dispatchers.IO) {
        runCatching {
            val urlStr = "https://api.tfl.gov.uk/StopPoint/${stop.id}/Arrivals"
            val body = httpGet(urlStr)
            val array = JSONArray(body)
            val results = mutableListOf<BusArrival>()

            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val id = obj.optString("id").takeIf { it.isNotBlank() } ?: "${stop.id}_$i"
                val lineName = obj.optString("lineName").takeIf { it.isNotBlank() } ?: "?"
                val lineId = obj.optString("lineId").ifBlank { lineName }
                val destName = obj.optString("destinationName").ifBlank {
                    obj.optString("towards").ifBlank { "In service" }
                }
                val timeToStation = obj.optInt("timeToStation", 120).coerceAtLeast(0)
                val vehicleId = obj.optString("vehicleId").ifBlank { "" }
                val direction = obj.optString("direction").ifBlank { "inbound" }
                val currentLocation = obj.optString("currentLocation").ifBlank { "Live GPS • En route" }

                val seed = abs(lineName.hashCode())
                val color = if (lineName.startsWith("N", ignoreCase = true)) {
                    RouteAmber
                } else {
                    palette[seed % palette.size]
                }
                val isNight = lineName.startsWith("N", ignoreCase = true)

                results.add(
                    BusArrival(
                        id = id,
                        routeId = lineId,
                        routeNumber = lineName,
                        routeName = if (vehicleId.isNotBlank()) "Bus $vehicleId" else "Route $lineName",
                        destination = destName,
                        stopId = stop.id,
                        stopName = stop.name,
                        bay = stop.bay,
                        etaSeconds = timeToStation,
                        totalJourneySeconds = (timeToStation + 480).coerceAtLeast(600),
                        status = BusStatus.ON_TIME,
                        occupancy = OccupancyLevel.MEDIUM,
                        isWheelchairAccessible = true,
                        isLiveGps = true,
                        isNightRoute = isNight,
                        isNearby = stop.isNearby,
                        currentStopLabel = currentLocation,
                        stopsAway = ((timeToStation / 150) + 1).coerceIn(1, 8),
                        routeColor = color,
                        darkBadgeBg = if (isNight) Color(0xFF332912) else Color(0xFF103329),
                        stopSequence = listOf("Approaching", stop.name.take(12), destName.take(12)),
                        activeStopIndex = if (timeToStation < 180) 1 else 0,
                        vehicleId = vehicleId,
                        direction = direction
                    )
                )
            }

            results.sortedBy { it.etaSeconds }
        }.onFailure { err ->
            Log.e(TAG, "fetchLiveArrivals failed for ${stop.id}", err)
        }
    }

    /**
     * Fetches real TfL disruption / closure notices for a specific StopPoint.
     * Returns an empty list when the stop has no active notices.
     */
    suspend fun fetchStopDisruptions(stopId: String): List<StopNotice> = withContext(Dispatchers.IO) {
        if (stopId.isBlank() || stopId.startsWith("osm_")) return@withContext emptyList()
        runCatching {
            val urlStr = "https://api.tfl.gov.uk/StopPoint/$stopId/Disruption"
            val body = httpGet(urlStr)
            val array = JSONArray(body)
            val seen = mutableSetOf<String>()
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val desc = obj.optString("description").trim()
                    if (desc.isBlank() || !seen.add(desc)) continue
                    val type = obj.optString("type").trim()
                        .ifBlank { obj.optString("category").trim() }
                        .ifBlank { "Notice" }
                    add(StopNotice(category = type, description = desc))
                }
            }.take(3)
        }.onFailure { err ->
            Log.e(TAG, "fetchStopDisruptions failed for $stopId", err)
        }.getOrDefault(emptyList())
    }

    /**
     * Fetches live TfL service status for Tube, Elizabeth line, Overground, DLR, and Tram.
     */
    suspend fun fetchServiceStatuses(): Result<List<ServiceLineStatus>> = withContext(Dispatchers.IO) {
        runCatching {
            val urlStr = "https://api.tfl.gov.uk/Line/Mode/tube,elizabeth-line,overground,dlr,tram/Status"
            val body = httpGet(urlStr)
            val array = JSONArray(body)
            val results = mutableListOf<ServiceLineStatus>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val id = obj.optString("id")
                val name = obj.optString("name")
                val modeName = obj.optString("modeName")
                val statuses = obj.optJSONArray("lineStatuses")
                val first = statuses?.optJSONObject(0)
                val desc = first?.optString("statusSeverityDescription").orEmpty().ifBlank { "Good Service" }
                val reason = first?.optString("reason")?.takeIf { it.isNotBlank() }
                if (name.isNotBlank()) {
                    results.add(ServiceLineStatus(id, name, modeName, desc, reason))
                }
            }
            // Show disrupted lines first, then good service
            results.sortedBy { it.statusSeverityDescription.equals("Good Service", ignoreCase = true) }
        }.onFailure { err ->
            Log.e(TAG, "fetchServiceStatuses failed", err)
        }
    }

    /**
     * Searches any London stop, street, or station using TfL StopPoint/Search.
     */
    suspend fun searchStopPoints(query: String): Result<List<StopSearchSuggestion>> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = query.trim()
            if (trimmed.length < 2) return@runCatching emptyList()
            val encoded = URLEncoder.encode(trimmed, "UTF-8")
            val urlStr = "https://api.tfl.gov.uk/StopPoint/Search/$encoded?modes=bus,tube,elizabeth-line,overground,dlr,national-rail&maxResults=8"
            val body = httpGet(urlStr)
            val root = JSONObject(body)
            val matches = root.optJSONArray("matches") ?: return@runCatching emptyList()
            buildList {
                for (i in 0 until matches.length()) {
                    val m = matches.optJSONObject(i) ?: continue
                    val id = m.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val name = m.optString("name").takeIf { it.isNotBlank() } ?: continue
                    val lat = m.optDouble("lat", Double.NaN)
                    val lon = m.optDouble("lon", Double.NaN)
                    if (lat.isNaN() || lon.isNaN()) continue
                    val modesArr = m.optJSONArray("modes")
                    val modes = buildList {
                        if (modesArr != null) {
                            for (j in 0 until modesArr.length()) {
                                add(modesArr.optString(j))
                            }
                        }
                    }
                    add(StopSearchSuggestion(id, name, modes, lat, lon))
                }
            }
        }.onFailure { err ->
            Log.e(TAG, "searchStopPoints failed", err)
        }
    }

    /**
     * Plans real TfL journeys between two coordinates ("lat,lon") or StopPoint IDs.
     */
    suspend fun fetchJourneys(fromParam: String, toParam: String): Result<List<PlannedJourney>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val encFrom = URLEncoder.encode(fromParam, "UTF-8")
                val encTo = URLEncoder.encode(toParam, "UTF-8")
                val urlStr = "https://api.tfl.gov.uk/Journey/JourneyResults/$encFrom/to/$encTo"
                val body = httpGet(urlStr)
                val root = JSONObject(body)
                val journeysArr = root.optJSONArray("journeys") ?: return@runCatching emptyList()

                buildList {
                    for (i in 0 until minOf(journeysArr.length(), 4)) {
                        val j = journeysArr.optJSONObject(i) ?: continue
                        val duration = j.optInt("duration", 0)
                        val startRaw = j.optString("startDateTime")
                        val arrRaw = j.optString("arrivalDateTime")
                        val startTime = startRaw.substringAfter("T").take(5)
                        val arrivalTime = arrRaw.substringAfter("T").take(5)

                        val legsArr = j.optJSONArray("legs")
                        val legs = buildList {
                            if (legsArr != null) {
                                for (k in 0 until legsArr.length()) {
                                    val l = legsArr.optJSONObject(k) ?: continue
                                    val mode = l.optJSONObject("mode")?.optString("name").orEmpty().ifBlank { "walk" }
                                    val routeOptions = l.optJSONArray("routeOptions")
                                    val lineName = routeOptions?.optJSONObject(0)?.optString("name").orEmpty()
                                    val instruction = l.optJSONObject("instruction")?.optString("summary").orEmpty()
                                    val legDur = l.optInt("duration", 0)
                                    val depName = l.optJSONObject("departurePoint")?.optString("commonName").orEmpty()
                                    val arrName = l.optJSONObject("arrivalPoint")?.optString("commonName").orEmpty()
                                    add(JourneyLeg(mode, lineName, instruction, legDur, depName, arrName))
                                }
                            }
                        }
                        add(PlannedJourney(duration, startTime, arrivalTime, legs))
                    }
                }
            }.onFailure { err ->
                Log.e(TAG, "fetchJourneys failed", err)
            }
        }

    private fun compassPointToDegrees(compass: String): Float? = when (compass.trim().uppercase()) {
        "N" -> 0f
        "NNE" -> 22.5f
        "NE" -> 45f
        "ENE" -> 67.5f
        "E" -> 90f
        "ESE" -> 112.5f
        "SE" -> 135f
        "SSE" -> 157.5f
        "S" -> 180f
        "SSW" -> 202.5f
        "SW" -> 225f
        "WSW" -> 247.5f
        "W" -> 270f
        "WNW" -> 292.5f
        "NW" -> 315f
        "NNW" -> 337.5f
        else -> null
    }

    private fun httpGet(urlString: String): String {
        val url = URL(urlString)
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8000
            readTimeout = 10000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "BusLiveTimesAndroid/1.0")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                error("HTTP $code from $urlString")
            }
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}
