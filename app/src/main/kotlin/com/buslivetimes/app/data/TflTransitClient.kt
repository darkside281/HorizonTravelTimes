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
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.roundToInt

object TflTransitClient {

    private const val TAG = "TflTransitClient"
    private val palette = listOf(RouteBlue, RouteTeal, RouteIndigo, RouteOrange, RouteAmber)
    private val routeSequenceCache = mutableMapOf<String, RouteSequenceData>()
    private val timetableCache = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, Pair<String, List<String>>>>()
    private val disruptionCache = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, List<StopNotice>>>()
    private val closedStopsCache = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, Set<String>>>()
    private const val DISRUPTION_TTL_MS = 3 * 60_000L
    private const val TIMETABLE_TTL_MS = 15 * 60_000L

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
     * Searches ALL branches in TfL's Route/Sequence (important for branching rail lines
     * like the Elizabeth line, Northern line, District line, etc.) to find the branch
     * actually containing [stopId], then returns [stopId] followed by every stop to the terminus.
     */
    suspend fun fetchUpcomingStopsAfter(
        lineId: String,
        stopId: String,
        preferredDirection: String? = null,
        stopNameHint: String? = null,
        destinationHint: String? = null
    ): List<OrderedRouteStop> =
        withContext(Dispatchers.IO) {
            val cleanLine = lineId.lowercase().trim()
            val cleanHint = stopNameHint
                ?.substringBefore("(")
                ?.trim()
                ?.removeSuffix("Rail Station")
                ?.removeSuffix("Underground Station")
                ?.trim()
                .orEmpty()
            val cleanDest = destinationHint
                ?.substringBefore("(")
                ?.trim()
                ?.removeSuffix("Rail Station")
                ?.removeSuffix("Underground Station")
                ?.trim()
                .orEmpty()
            fun namesMatch(stopNameClean: String, destClean: String): Boolean {
                if (destClean.isBlank() || stopNameClean.isBlank()) return false
                return stopNameClean.equals(destClean, ignoreCase = true) ||
                    stopNameClean.contains(destClean, ignoreCase = true) ||
                    destClean.contains(stopNameClean, ignoreCase = true)
            }

            val directions = when (preferredDirection?.lowercase()) {
                "outbound" -> listOf("outbound", "inbound")
                else -> listOf("inbound", "outbound")
            }

            fun cleanStopName(raw: String): String =
                raw.substringBefore("(")
                    .trim()
                    .removeSuffix("Rail Station")
                    .removeSuffix("Underground Station")
                    .trim()

            var fallbackResult: List<OrderedRouteStop>? = null

            for (dir in directions) {
                val urlStr = "https://api.tfl.gov.uk/Line/$cleanLine/Route/Sequence/$dir"
                val branches = runCatching {
                    val body = httpGet(urlStr)
                    val root = JSONObject(body)
                    val sequences = root.optJSONArray("stopPointSequences") ?: return@runCatching emptyList()
                    buildList {
                        for (b in 0 until sequences.length()) {
                            val seq = sequences.optJSONObject(b) ?: continue
                            val spArr = seq.optJSONArray("stopPoint") ?: continue
                            val stops = buildList {
                                for (i in 0 until spArr.length()) {
                                    val sp = spArr.optJSONObject(i) ?: continue
                                    val id = sp.optString("id").takeIf { it.isNotBlank() } ?: continue
                                    val parentId = sp.optString("topMostParentId")
                                    val name = sp.optString("name").ifBlank { "Stop" }
                                    val lat = sp.optDouble("lat", Double.NaN)
                                    val lon = sp.optDouble("lon", Double.NaN)
                                    add(
                                        Triple(
                                            OrderedRouteStop(id, name, if (lat.isNaN()) 0.0 else lat, if (lon.isNaN()) 0.0 else lon),
                                            parentId,
                                            cleanStopName(name)
                                        )
                                    )
                                }
                            }
                            if (stops.isNotEmpty()) add(stops)
                        }
                    }
                }.getOrDefault(emptyList())

                var bestSlice: MutableList<OrderedRouteStop>? = null
                var bestHasDestination = false
                for (branch in branches) {
                    val idxExact = branch.indexOfFirst {
                        it.first.naptanId == stopId || (it.second.isNotBlank() && it.second == stopId)
                    }
                    val idxByName = if (idxExact < 0 && cleanHint.isNotBlank()) {
                        branch.indexOfFirst { it.third.equals(cleanHint, ignoreCase = true) }
                    } else -1
                    val idx = if (idxExact >= 0) idxExact else idxByName
                    if (idx >= 0) {
                        val slice = branch.subList(idx, branch.size).map { it.first }
                        val hasDest = namesMatch(cleanStopName(slice.lastOrNull()?.name.orEmpty()), cleanDest) ||
                            slice.any { namesMatch(cleanStopName(it.name), cleanDest) }
                        if (bestSlice == null ||
                            (hasDest && !bestHasDestination) ||
                            (hasDest == bestHasDestination && slice.size > bestSlice.size)
                        ) {
                            bestHasDestination = hasDest
                            bestSlice = slice.toMutableList()
                        }
                    }
                }

                if (bestSlice != null && bestSlice.size >= 2) {
                    // Chain connecting branches (e.g. Elizabeth line Abbey Wood -> Whitechapel -> Reading/Heathrow)
                    val seenNames = bestSlice.map { cleanStopName(it.name).lowercase() }.toMutableSet()
                    repeat(3) {
                        val currentLast = bestSlice.last()
                        val lastCleanName = cleanStopName(currentLast.name)
                        if (cleanDest.isNotBlank() && namesMatch(lastCleanName, cleanDest)) {
                            return@withContext bestSlice
                        }

                        // Find branches continuing after currentLast
                        var bestNext: List<OrderedRouteStop>? = null
                        var bestHasDest = false
                        for (branch in branches) {
                            val jIdx = branch.indexOfFirst {
                                it.first.naptanId == currentLast.naptanId ||
                                    it.third.equals(lastCleanName, ignoreCase = true)
                            }
                            if (jIdx >= 0 && jIdx < branch.lastIndex) {
                                val cont = branch.subList(jIdx + 1, branch.size)
                                    .filter { cleanStopName(it.first.name).lowercase() !in seenNames }
                                if (cont.isEmpty()) continue
                                val hasDest = cont.any { namesMatch(cleanStopName(it.first.name), cleanDest) }
                                if (bestNext == null ||
                                    (hasDest && !bestHasDest) ||
                                    (hasDest == bestHasDest && cont.size > bestNext.size)
                                ) {
                                    bestHasDest = hasDest
                                    val trimmedCont = if (hasDest) {
                                        val destIdx = cont.indexOfFirst { namesMatch(cleanStopName(it.first.name), cleanDest) }
                                        cont.subList(0, destIdx + 1).map { it.first }
                                    } else {
                                        cont.map { it.first }
                                    }
                                    bestNext = trimmedCont
                                }
                            }
                        }

                        if (bestNext.isNullOrEmpty()) return@repeat
                        bestNext.forEach { stop ->
                            seenNames.add(cleanStopName(stop.name).lowercase())
                            bestSlice.add(stop)
                        }
                    }
                    val reachesDest = cleanDest.isBlank() ||
                        bestSlice.any { namesMatch(cleanStopName(it.name), cleanDest) }
                    if (reachesDest) {
                        return@withContext bestSlice
                    } else if (fallbackResult == null) {
                        fallbackResult = bestSlice
                    }
                }
            }

            val isNationalRailLine = cleanLine in setOf(
                "southeastern", "southern", "thameslink", "gatwick express", "great northern", "south western railway"
            )
            if (isNationalRailLine && cleanDest.isNotBlank()) emptyList() else (fallbackResult ?: emptyList())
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
                "https://api.tfl.gov.uk/StopPoint?stopTypes=NaptanPublicBusCoachTram,NaptanBusCoachStation&lat=$latitude&lon=$longitude&radius=$radiusMeters&useStopPointHierarchy=false"
            val body = httpGet(urlStr)
            val root = JSONObject(body)
            val array = root.optJSONArray("stopPoints") ?: return@runCatching emptyList()
            val results = mutableListOf<RouteStop>()
            val seenIds = mutableSetOf<String>()

            fun addStopObject(sp: JSONObject) {
                val naptanId = sp.optString("naptanId").takeIf { it.isNotBlank() } ?: return
                if (!seenIds.add(naptanId)) return

                val modesArr = sp.optJSONArray("modes")
                // Note: TfL returns modes:[] for bus stops just outside Greater London (e.g. Bluewater/Kent)
                val hasBus = modesArr == null || modesArr.length() == 0 || (0 until modesArr.length()).any {
                    modesArr.optString(it).equals("bus", ignoreCase = true)
                }
                if (!hasBus) return

                val lat = sp.optDouble("lat", Double.NaN)
                val lon = sp.optDouble("lon", Double.NaN)
                // Ignore invalid or Null-Island (0,0) coordinates that TfL sometimes returns on inline children
                if (lat.isNaN() || lon.isNaN() || (lat == 0.0 && lon == 0.0)) return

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

            for (i in 0 until array.length()) {
                val sp = array.optJSONObject(i) ?: continue
                val stopType = sp.optString("stopType")
                if (stopType.equals("NaptanBusCoachStation", ignoreCase = true)) {
                    // Always fetch full /StopPoint/{id} so each bay gets real lat/lon (inline children can be 0,0)
                    val stationId = sp.optString("naptanId")
                    val stationJson = runCatching { JSONObject(httpGet("https://api.tfl.gov.uk/StopPoint/$stationId")) }.getOrNull()
                    val fetchedChildren = stationJson?.optJSONArray("children")
                    if (fetchedChildren != null && fetchedChildren.length() > 0) {
                        for (c in 0 until fetchedChildren.length()) {
                            fetchedChildren.optJSONObject(c)?.let { addStopObject(it) }
                        }
                    } else {
                        val inlineChildren = sp.optJSONArray("children")
                        if (inlineChildren != null && inlineChildren.length() > 0) {
                            for (c in 0 until inlineChildren.length()) {
                                inlineChildren.optJSONObject(c)?.let { addStopObject(it) }
                            }
                        } else {
                            addStopObject(sp)
                        }
                    }
                } else {
                    addStopObject(sp)
                }
            }

            results.sortedBy { it.distanceMeters }.take(35)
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
        radiusMeters: Int = 1500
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

            // Merge co-located train station pins (e.g. HUBABW + 910GABWDXR at Abbey Wood)
            // Preferring real NaPTAN IDs (non-HUB) because HUB IDs often return empty Arrivals.
            val merged = mutableListOf<RouteStop>()
            for (candidate in results.sortedWith(compareBy<RouteStop> { it.id.startsWith("HUB", ignoreCase = true) }.thenBy { it.distanceMeters })) {
                val existingIdx = merged.indexOfFirst { existing ->
                    val dOut = FloatArray(1)
                    Location.distanceBetween(existing.latitude, existing.longitude, candidate.latitude, candidate.longitude, dOut)
                    val sameName = existing.name.substringBefore("(").trim()
                        .equals(candidate.name.substringBefore("(").trim(), ignoreCase = true)
                    dOut[0] <= 120f || sameName
                }
                if (existingIdx < 0) {
                    merged.add(candidate)
                } else {
                    val existing = merged[existingIdx]
                    merged[existingIdx] = existing.copy(
                        servingRoutes = (existing.servingRoutes + candidate.servingRoutes).distinct().take(6),
                        facilities = (existing.facilities + candidate.facilities).distinct(),
                        distanceMeters = minOf(existing.distanceMeters, candidate.distanceMeters)
                    )
                }
            }
            merged.sortedBy { it.distanceMeters }.take(12)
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
                val rawDestName = obj.optString("destinationName").ifBlank {
                    obj.optString("towards").ifBlank { "In service" }
                }
                val cleanStopShort = stop.name.substringBefore("(").trim().removeSuffix("Rail Station").trim()
                val cleanDestShort = rawDestName.substringBefore("(").trim().removeSuffix("Rail Station").trim()
                val destName = if (cleanDestShort.equals(cleanStopShort, ignoreCase = true) && cleanStopShort.isNotBlank()) {
                    "$rawDestName (Terminates)"
                } else {
                    rawDestName
                }
                val rawTts = obj.optInt("timeToStation", 120).coerceAtLeast(0)
                val expectedIso = obj.optString("expectedArrival")
                val timeToStation = computeSecondsUntilIsoUtc(expectedIso) ?: rawTts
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

                val isTrainArrival = stop.isTrainStation ||
                    obj.optString("modeName").lowercase() in setOf(
                        "tube", "elizabeth-line", "overground", "dlr", "national-rail", "tram"
                    )
                val platformName = obj.optString("platformName").trim()
                val displayRouteName = when {
                    isTrainArrival && platformName.isNotBlank() -> platformName
                    isTrainArrival -> "$lineName service"
                    vehicleId.isNotBlank() -> "Bus $vehicleId"
                    else -> "Route $lineName"
                }

                results.add(
                    BusArrival(
                        id = id,
                        routeId = lineId,
                        routeNumber = lineName,
                        routeName = displayRouteName,
                        destination = destName,
                        stopId = stop.id,
                        stopName = stop.name,
                        bay = if (isTrainArrival && platformName.isNotBlank()) platformName else stop.bay,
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
                        stopSequence = listOf(
                            "Approaching",
                            stop.name.substringBefore("(").trim().removeSuffix("Rail Station").trim(),
                            destName.substringBefore("(").trim().removeSuffix("Rail Station").trim()
                        ),
                        activeStopIndex = if (timeToStation < 180) 1 else 0,
                        vehicleId = vehicleId,
                        direction = direction,
                        isTrain = isTrainArrival
                    )
                )
            }

            val sorted = results.sortedBy { it.etaSeconds }
            // At terminus stations (e.g. Abbey Wood), TfL alternates between terminating trains
            // ("Abbey Wood") and departing trains ("Hayes & Harlington", "Reading"). Prefer
            // departing trains whenever they exist so the board shows where you can actually go.
            val departingOnly = if (stop.isTrainStation) {
                sorted.filterNot { it.destination.endsWith("(Terminates)") }
            } else {
                sorted
            }
            if (departingOnly.isNotEmpty()) departingOnly else sorted
        }.onFailure { err ->
            Log.e(TAG, "fetchLiveArrivals failed for ${stop.id}", err)
        }
    }

    /**
     * Fetches today's scheduled departure times ("HH:mm") for [lineId] at [stopId]
     * from TfL's free Timetable endpoint.
     */
    suspend fun fetchStopTimetable(lineId: String, stopId: String): Pair<String, List<String>> =
        withContext(Dispatchers.IO) {
            if (stopId.isBlank() || stopId.startsWith("osm_")) return@withContext "" to emptyList()
            val cleanLine = lineId.lowercase().trim()
            val cacheKey = "$cleanLine:$stopId"
            val nowMs = System.currentTimeMillis()
            timetableCache[cacheKey]?.let { (ts, cached) ->
                if (nowMs - ts < TIMETABLE_TTL_MS) return@withContext cached
            }
            runCatching {
                val urlStr = "https://api.tfl.gov.uk/Line/$cleanLine/Timetable/$stopId"
                val body = httpGet(urlStr)
                val root = JSONObject(body)
                val routes = root.optJSONObject("timetable")?.optJSONArray("routes")
                    ?: return@runCatching "" to emptyList()
                val schedules = routes.optJSONObject(0)?.optJSONArray("schedules")
                    ?: return@runCatching "" to emptyList()
                if (schedules.length() == 0) return@runCatching "" to emptyList()

                val dayOfWeek = Calendar.getInstance().get(Calendar.DAY_OF_WEEK)
                val targetKey = when (dayOfWeek) {
                    Calendar.SUNDAY -> "sunday"
                    Calendar.SATURDAY -> "saturday"
                    Calendar.FRIDAY -> "friday"
                    else -> "mon"
                }

                var chosenSchedule = schedules.optJSONObject(0)
                for (i in 0 until schedules.length()) {
                    val s = schedules.optJSONObject(i) ?: continue
                    val name = s.optString("name").lowercase()
                    if (name.contains(targetKey)) {
                        chosenSchedule = s
                        break
                    }
                }

                val scheduleName = chosenSchedule?.optString("name").orEmpty().ifBlank { "Today" }
                val known = chosenSchedule?.optJSONArray("knownJourneys")
                    ?: return@runCatching scheduleName to emptyList()

                val times = buildList {
                    for (i in 0 until known.length()) {
                        val j = known.optJSONObject(i) ?: continue
                        val h = j.optString("hour").toIntOrNull() ?: continue
                        val m = j.optString("minute").toIntOrNull() ?: continue
                        add("%02d:%02d".format(h % 24, m))
                    }
                }
                val result = scheduleName to times
                if (times.isNotEmpty()) timetableCache[cacheKey] = System.currentTimeMillis() to result
                result
            }.onFailure { err ->
                Log.e(TAG, "fetchStopTimetable failed for $lineId/$stopId", err)
            }.getOrDefault(timetableCache[cacheKey]?.second ?: ("" to emptyList()))
        }

    /**
     * Fetches real TfL disruption / closure notices for a specific StopPoint.
     * Returns an empty list when the stop has no active notices.
     */
    suspend fun fetchStopDisruptions(stopId: String): List<StopNotice> = withContext(Dispatchers.IO) {
        if (stopId.isBlank() || stopId.startsWith("osm_")) return@withContext emptyList()
        val nowMs = System.currentTimeMillis()
        disruptionCache[stopId]?.let { (ts, cached) ->
            if (nowMs - ts < DISRUPTION_TTL_MS) return@withContext cached
        }
        runCatching {
            val urlStr = "https://api.tfl.gov.uk/StopPoint/$stopId/Disruption"
            val body = httpGet(urlStr)
            val array = JSONArray(body)
            val seen = mutableSetOf<String>()
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val rawDesc = obj.optString("description")
                    val desc = rawDesc
                        .replace("\\r\\n", " ")
                        .replace("\\n", " ")
                        .replace("\\r", " ")
                        .replace("\r\n", " ")
                        .replace("\n", " ")
                        .replace("\r", " ")
                        .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), " ")
                        .replace(Regex("\\s+"), " ")
                        .trim()
                    if (desc.isBlank() || !seen.add(desc)) continue
                    val type = obj.optString("type").trim()
                        .ifBlank { obj.optString("category").trim() }
                        .ifBlank { "Notice" }
                    add(StopNotice(category = type, description = desc))
                }
            }.take(3).also { list ->
                disruptionCache[stopId] = System.currentTimeMillis() to list
            }
        }.onFailure { err ->
            Log.e(TAG, "fetchStopDisruptions failed for $stopId", err)
        }.getOrDefault(disruptionCache[stopId]?.second ?: emptyList())
    }

    /**
     * Batch-checks TfL StopPoint disruptions for multiple nearby stops so closed stops
     * can be ringed in red on the map before the user taps them.
     */
    suspend fun fetchClosedStopIds(stops: List<RouteStop>): Set<String> = withContext(Dispatchers.IO) {
        val tflStops = stops.filter { it.id.isNotBlank() && !it.id.startsWith("osm_") }
        if (tflStops.isEmpty()) return@withContext emptySet()
        val cacheKey = tflStops.map { it.id }.sorted().joinToString(",")
        val nowMs = System.currentTimeMillis()
        closedStopsCache[cacheKey]?.let { (ts, cached) ->
            if (nowMs - ts < DISRUPTION_TTL_MS) return@withContext cached
        }
        val idSet = tflStops.map { it.id }.toSet()
        val closedIds = mutableSetOf<String>()
        tflStops.map { it.id }.chunked(15).forEach { chunk ->
            runCatching {
                val idsParam = chunk.joinToString(",")
                val urlStr = "https://api.tfl.gov.uk/StopPoint/$idsParam/Disruption"
                val body = httpGet(urlStr)
                val array = JSONArray(body)
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val type = obj.optString("type").trim()
                        .ifBlank { obj.optString("category").trim() }
                    val desc = obj.optString("description")
                    val isClosed = type.equals("Closure", ignoreCase = true) ||
                        type.contains("closed", ignoreCase = true) ||
                        desc.contains("stop is closed", ignoreCase = true) ||
                        desc.contains("station is closed", ignoreCase = true)
                    if (!isClosed) continue
                    val atco = obj.optString("atcoCode").trim()
                    val stationAtco = obj.optString("stationAtcoCode").trim()
                    if (atco in idSet) closedIds.add(atco)
                    if (stationAtco in idSet) closedIds.add(stationAtco)
                }
            }.onFailure { err ->
                Log.w(TAG, "fetchClosedStopIds batch failed", err)
            }
        }
        if (closedIds.isNotEmpty()) {
            closedStopsCache[cacheKey] = System.currentTimeMillis() to closedIds
        } else if (!closedStopsCache.containsKey(cacheKey)) {
            closedStopsCache[cacheKey] = System.currentTimeMillis() to emptySet()
        }
        closedIds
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

    private fun encodePathSegment(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    /**
     * Searches any London stop, street, or station using TfL StopPoint/Search.
     */
    suspend fun searchStopPoints(query: String): Result<List<StopSearchSuggestion>> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = query.trim()
            if (trimmed.length < 2) return@runCatching emptyList()

            fun queryTfl(q: String): List<StopSearchSuggestion> = runCatching {
                val encoded = encodePathSegment(q)
                val urlStr = "https://api.tfl.gov.uk/StopPoint/Search/$encoded?modes=bus,tube,elizabeth-line,overground,dlr,national-rail&maxResults=8"
                val body = httpGet(urlStr)
                val root = JSONObject(body)
                val matches = root.optJSONArray("matches")
                buildList {
                    if (matches != null) {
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
                }
            }.getOrDefault(emptyList())

            var tflMatches = queryTfl(trimmed)

            // TfL StopPoint/Search often misses queries ending in "station" or "stop"
            if (tflMatches.size < 2) {
                val stripped = trimmed
                    .replace(Regex("\\b(underground|rail|train|bus)?\\s*(station|stop)\\b", RegexOption.IGNORE_CASE), "")
                    .trim()
                if (stripped.length >= 2 && !stripped.equals(trimmed, ignoreCase = true)) {
                    tflMatches = (tflMatches + queryTfl(stripped)).distinctBy { it.id }
                }
            }

            // Fallback / supplement with OpenStreetMap Nominatim for typos (e.g. "victora station"),
            // places, landmarks & postcodes (e.g. London Aquarium)
            val placeMatches = if (tflMatches.size < 4) {
                searchPlacesNominatim(trimmed)
            } else {
                emptyList()
            }

            (tflMatches + placeMatches)
                .distinctBy { it.name.lowercase() }
                .take(8)
        }.onFailure { err ->
            Log.e(TAG, "searchStopPoints failed", err)
        }
    }

    private fun searchPlacesNominatim(query: String): List<StopSearchSuggestion> {
        return runCatching {
            val encoded = encodePathSegment(query)
            val urlStr = "https://nominatim.openstreetmap.org/search?format=json&countrycodes=gb&limit=5&q=$encoded"
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6000
                readTimeout = 8000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "HorizonTravelTimesAndroid/1.7 (personal app)")
            }
            try {
                if (conn.responseCode !in 200..299) return emptyList()
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val arr = JSONArray(body)
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val lat = obj.optString("lat").toDoubleOrNull() ?: continue
                        val lon = obj.optString("lon").toDoubleOrNull() ?: continue
                        val display = obj.optString("display_name")
                            .split(",")
                            .take(2)
                            .joinToString(", ") { it.trim() }
                            .takeIf { it.isNotBlank() } ?: continue
                        add(
                            StopSearchSuggestion(
                                id = "place_${obj.optString("place_id")}",
                                name = display,
                                modes = listOf("place"),
                                latitude = lat,
                                longitude = lon
                            )
                        )
                    }
                }
            } finally {
                conn.disconnect()
            }
        }.getOrDefault(emptyList())
    }

    /**
     * Plans real TfL journeys between two coordinates ("lat,lon") or StopPoint IDs.
     */
    suspend fun fetchJourneys(
        fromParam: String,
        toParam: String,
        stepFreeOnly: Boolean = false,
        timeIs: String? = null,
        timeHHmm: String? = null,
        modeOverride: String? = null
    ): Result<List<PlannedJourney>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val encFrom = encodePathSegment(fromParam)
                val encTo = encodePathSegment(toParam)
                val queryParams = buildList {
                    if (stepFreeOnly) add("accessibilityPreference=stepFreeToVehicle")
                    if (!modeOverride.isNullOrBlank()) add("mode=${URLEncoder.encode(modeOverride, "UTF-8")}")
                    if (!timeIs.isNullOrBlank() && !timeHHmm.isNullOrBlank()) {
                        add("timeIs=${URLEncoder.encode(timeIs, "UTF-8")}")
                        add("time=${URLEncoder.encode(timeHHmm, "UTF-8")}")
                    }
                }
                val qs = if (queryParams.isEmpty()) "" else "?${queryParams.joinToString("&")}"
                val urlStr = "https://api.tfl.gov.uk/Journey/JourneyResults/$encFrom/to/$encTo$qs"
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
                        val farePence = j.optJSONObject("fare")?.optInt("totalCost", -1) ?: -1
                        val farePounds = if (farePence > 0) farePence / 100.0 else null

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
                                    val depObj = l.optJSONObject("departurePoint")
                                    val arrObj = l.optJSONObject("arrivalPoint")
                                    val depName = depObj?.optString("commonName").orEmpty()
                                    val arrName = arrObj?.optString("commonName").orEmpty()
                                    val depLetter = depObj?.optString("stopLetter").orEmpty()
                                        .ifBlank { depObj?.optString("platformName").orEmpty().take(3) }
                                    val arrLetter = arrObj?.optString("stopLetter").orEmpty()
                                        .ifBlank { arrObj?.optString("platformName").orEmpty().take(3) }
                                    val legDepTime = l.optString("departureTime").substringAfter("T", "").take(5)
                                    val legArrTime = l.optString("arrivalTime").substringAfter("T", "").take(5)
                                    val pathStopsArr = l.optJSONObject("path")?.optJSONArray("stopPoints")
                                    val intermediateStops = buildList {
                                        if (pathStopsArr != null) {
                                            for (s in 0 until pathStopsArr.length()) {
                                                val sName = pathStopsArr.optJSONObject(s)?.optString("name").orEmpty()
                                                if (sName.isNotBlank() && sName != depName && sName != arrName) {
                                                    add(sName)
                                                }
                                            }
                                        }
                                    }
                                    add(
                                        JourneyLeg(
                                            modeName = mode,
                                            lineName = lineName,
                                            instruction = instruction,
                                            durationMinutes = legDur,
                                            departureName = depName,
                                            arrivalName = arrName,
                                            departureTime = legDepTime,
                                            arrivalTime = legArrTime,
                                            departureStopLetter = depLetter,
                                            arrivalStopLetter = arrLetter,
                                            intermediateStops = intermediateStops
                                        )
                                    )
                                }
                            }
                        }
                        val firstTransitStop = legs.firstOrNull { !it.modeName.equals("walking", ignoreCase = true) }
                            ?.departureName
                            .orEmpty()
                        add(
                            PlannedJourney(
                                durationMinutes = duration,
                                startTime = startTime,
                                arrivalTime = arrivalTime,
                                legs = legs,
                                farePounds = farePounds,
                                firstDepartureStop = firstTransitStop
                            )
                        )
                    }
                }
            }.onFailure { err ->
                Log.e(TAG, "fetchJourneys failed", err)
            }
        }

    /**
     * Fetches a Citymapper-style grouped journey comparison in parallel:
     * Suggested (all modes), Bus Only, Tube/Rail, Step-free, plus Walk & Cycle times.
     */
    suspend fun fetchGroupedJourneys(
        fromParam: String,
        toParam: String,
        stepFreeOnly: Boolean = false,
        timeIs: String? = null,
        timeHHmm: String? = null
    ): Result<GroupedJourneyPlan> = withContext(Dispatchers.IO) {
        runCatching {
            val suggestedRes = fetchJourneys(fromParam, toParam, stepFreeOnly, timeIs, timeHHmm)
            val busOnlyRes = fetchJourneys(fromParam, toParam, stepFreeOnly, timeIs, timeHHmm, modeOverride = "bus")
            val railRes = fetchJourneys(
                fromParam,
                toParam,
                stepFreeOnly,
                timeIs,
                timeHHmm,
                modeOverride = "tube,overground,dlr,elizabeth-line,national-rail"
            )
            val stepFreeRes = if (stepFreeOnly) {
                suggestedRes
            } else {
                fetchJourneys(fromParam, toParam, stepFreeOnly = true, timeIs = timeIs, timeHHmm = timeHHmm)
            }
            val walkRes = fetchJourneys(fromParam, toParam, modeOverride = "walking")
            val cycleRes = fetchJourneys(fromParam, toParam, modeOverride = "cycle")

            GroupedJourneyPlan(
                suggested = suggestedRes.getOrDefault(emptyList()),
                busOnly = busOnlyRes.getOrDefault(emptyList()),
                railOnly = railRes.getOrDefault(emptyList()),
                stepFree = stepFreeRes.getOrDefault(emptyList()),
                walkMinutes = walkRes.getOrDefault(emptyList()).firstOrNull()?.durationMinutes,
                cycleMinutes = cycleRes.getOrDefault(emptyList()).firstOrNull()?.durationMinutes
            )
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

    private fun computeSecondsUntilIsoUtc(iso: String): Int? {
        if (iso.isBlank()) return null
        return runCatching {
            val trimmed = iso.substringBefore(".").substringBefore("Z")
            val fmt = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", java.util.Locale.UK).apply {
                timeZone = java.util.TimeZone.getTimeZone("UTC")
            }
            val targetMs = fmt.parse(trimmed)?.time ?: return null
            val diffSec = ((targetMs - System.currentTimeMillis()) / 1000L).toInt()
            if (diffSec < -120 || diffSec > 7200) return null
            diffSec.coerceAtLeast(0)
        }.getOrNull()
    }

    private fun httpGet(urlString: String): String {
        val url = URL(urlString)
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8000
            readTimeout = 15000
            useCaches = false
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Cache-Control", "no-cache")
            setRequestProperty("Pragma", "no-cache")
            setRequestProperty("User-Agent", "HorizonTravelTimesAndroid/1.7")
        }
        try {
            val code = conn.responseCode
            if (code == 429) {
                error("TfL is busy right now (rate limit) — retrying shortly")
            }
            if (code !in 200..299) {
                error("HTTP $code from $urlString")
            }
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}
