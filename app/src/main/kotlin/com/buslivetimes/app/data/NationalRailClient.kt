package com.buslivetimes.app.data

import android.content.Context
import android.util.Log
import androidx.compose.ui.graphics.Color
import com.buslivetimes.app.ui.theme.RouteIndigo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Live UK National Rail client powered by Rail Data Marketplace (OpenLDBWS REST/JSON):
 * https://api1.raildata.org.uk/1010-live-departure-board-dep1_2/LDBWS/api/20220120/GetDepBoardWithDetails/{crs}
 *
 * Users supply their own Consumer key in Options -> DATA & API KEYS (stored locally only).
 */
object NationalRailClient {

    private const val TAG = "NationalRailClient"
    private const val RDM_ENDPOINT =
        "https://api1.raildata.org.uk/1010-live-departure-board-dep1_2/LDBWS/api/20220120/GetDepBoardWithDetails"
    private const val RDM_FALLBACK_ENDPOINT =
        "https://api1.raildata.org.uk/1010-live-departure-board-dep1_2/LDBWS/api/20220120/GetDepartureBoard"

    private val cachedStopsByServiceId = ConcurrentHashMap<String, List<OrderedRouteStop>>()
    private val cachedMessagesByCrs = ConcurrentHashMap<String, List<String>>()

    private const val RDM_SERVICE_DETAILS_ENDPOINT =
        "https://api1.raildata.org.uk/1010-service-details1_2/LDBWS/api/20220120/GetServiceDetails"

    fun getCachedStops(serviceId: String?): List<OrderedRouteStop> {
        if (serviceId.isNullOrBlank()) return emptyList()
        return cachedStopsByServiceId[serviceId].orEmpty()
    }

    /**
     * Fetches full service details (previous + subsequent calling points with actual/forecast times)
     * from Rail Data Marketplace GetServiceDetails/{serviceId} for the live vertical train timeline.
     */
    data class ServiceTimelineDetails(
        val stops: List<OrderedRouteStop>,
        val stopSubtitles: Map<String, String> = emptyMap(),
        val delayReason: String = "",
        val cancelReason: String = "",
        val overdueMessage: String = "",
        val isReverseFormation: Boolean = false,
        val coachLoadings: List<CoachInfo> = emptyList()
    )

    suspend fun fetchServiceTimelineDetails(
        serviceId: String,
        apiToken: String,
        boardingStationName: String? = null
    ): ServiceTimelineDetails = withContext(Dispatchers.IO) {
        if (serviceId.isBlank()) return@withContext ServiceTimelineDetails(emptyList())
        val token = apiToken.trim()
        if (token.isEmpty()) return@withContext ServiceTimelineDetails(getCachedStops(serviceId))
        runCatching {
            val encodedId = java.net.URLEncoder.encode(serviceId, "UTF-8")
            val conn = (URL("$RDM_SERVICE_DETAILS_ENDPOINT/$encodedId").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 10000
                useCaches = false
                setRequestProperty("Accept", "application/json")
                setRequestProperty("x-apikey", token)
                setRequestProperty("User-Agent", "HorizonTravelTimesAndroid/2.0")
            }
            val body = try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    Log.w(TAG, "GetServiceDetails HTTP $code for $serviceId")
                    return@runCatching ServiceTimelineDetails(getCachedStops(serviceId))
                }
                conn.inputStream.bufferedReader().use { it.readText() }
            } finally {
                conn.disconnect()
            }

            val root = JSONObject(body)
            val result = mutableListOf<OrderedRouteStop>()
            val subtitles = mutableMapOf<String, String>()

            val delayReason = root.optString("delayReason")
                .takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }.orEmpty()
            val cancelReason = root.optString("cancelReason")
                .takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }.orEmpty()
            val overdueMessage = root.optString("overdueMessage")
                .takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }.orEmpty()
            val isReverse = root.optBoolean("isReverseFormation", false)

            val coachesArr = root.optJSONObject("formation")?.optJSONArray("coaches")
            val coachLoadings = buildList {
                if (coachesArr != null) {
                    for (c in 0 until coachesArr.length()) {
                        val cObj = coachesArr.optJSONObject(c) ?: continue
                        val num = cObj.optString("number").ifBlank { "${c + 1}" }
                        val isFirst = cObj.optString("coachClass").equals("First", ignoreCase = true)
                        val loading = if (cObj.optBoolean("loadingSpecified", false)) {
                            cObj.optInt("loading", -1).takeIf { it in 0..100 }
                        } else null
                        add(CoachInfo(number = num, isFirstClass = isFirst, loadingPercent = loading))
                    }
                }
            }

            fun appendCallingPoints(array: org.json.JSONArray?, prefix: String, isPrevious: Boolean) {
                if (array == null) return
                for (g in 0 until array.length()) {
                    val cpList = array.optJSONObject(g)?.optJSONArray("callingPoint") ?: continue
                    for (j in 0 until cpList.length()) {
                        val cp = cpList.optJSONObject(j) ?: continue
                        val name = cp.optString("locationName").trim().takeIf { it.isNotBlank() } ?: continue
                        val st = cp.optString("st").trim()
                        val et = cp.optString("et").trim()
                        val at = cp.optString("at").trim()
                        val length = cp.optInt("length", 0)
                        val detachFront = cp.optBoolean("detachFront", false)
                        val cpDelay = cp.optString("delayReason")
                            .takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }.orEmpty()
                        val cancelled = cp.optBoolean("isCancelled", false) || et.equals("Cancelled", ignoreCase = true)
                        val timeStr = when {
                            cancelled -> "Cancelled"
                            at.matches(Regex("\\d{2}:\\d{2}")) -> at
                            et.matches(Regex("\\d{2}:\\d{2}")) -> et
                            st.matches(Regex("\\d{2}:\\d{2}")) -> st
                            et.isNotBlank() && !et.equals("On time", ignoreCase = true) -> "$st • $et"
                            st.isNotBlank() -> st
                            else -> ""
                        }
                        val stopId = "${prefix}_${serviceId}_${g}_$j"
                        val label = if (timeStr.isNotBlank()) "$name ($timeStr)" else name
                        result.add(OrderedRouteStop(stopId, label, 0.0, 0.0))

                        val metaParts = buildList {
                            when {
                                cancelled -> add("Cancelled")
                                at.matches(Regex("\\d{2}:\\d{2}")) -> add("Departed $at")
                                at.equals("On time", ignoreCase = true) -> add("Departed on time")
                                isPrevious -> add("Departed")
                                et.matches(Regex("\\d{2}:\\d{2}")) && et != st -> add("Exp $et (was $st)")
                                et.equals("Delayed", ignoreCase = true) -> add("Delayed")
                                et.equals("On time", ignoreCase = true) -> add("On time")
                            }
                            if (detachFront) add("Split here")
                            if (length > 0 && !isPrevious) add("$length coaches")
                            if (cpDelay.isNotBlank() && cpDelay != delayReason) add(cpDelay)
                        }
                        if (metaParts.isNotEmpty()) {
                            subtitles[stopId] = metaParts.joinToString(" • ")
                        }
                    }
                }
            }

            // 1. Previous stops (already departed!)
            appendCallingPoints(root.optJSONArray("previousCallingPoints"), "nr_prev", isPrevious = true)

            // 2. Current / boarding station
            val currentName = root.optString("locationName").trim().ifBlank { boardingStationName.orEmpty() }
            if (currentName.isNotBlank()) {
                val std = root.optString("std").trim()
                val etd = root.optString("etd").trim()
                val atd = root.optString("atd").trim()
                val curTime = when {
                    atd.matches(Regex("\\d{2}:\\d{2}")) -> atd
                    etd.matches(Regex("\\d{2}:\\d{2}")) -> etd
                    std.matches(Regex("\\d{2}:\\d{2}")) -> std
                    else -> ""
                }
                val curId = "nr_cur_$serviceId"
                val label = if (curTime.isNotBlank()) "$currentName ($curTime)" else currentName
                result.add(OrderedRouteStop(curId, label, 0.0, 0.0))
                val curSub = when {
                    atd.matches(Regex("\\d{2}:\\d{2}")) -> "Departed $atd"
                    etd.matches(Regex("\\d{2}:\\d{2}")) && etd != std -> "Your stop • Exp $etd (was $std)"
                    etd.equals("On time", ignoreCase = true) -> "Your stop • On time"
                    else -> "Your stop"
                }
                subtitles[curId] = curSub
            }

            // 3. Subsequent stops (upcoming!)
            appendCallingPoints(root.optJSONArray("subsequentCallingPoints"), "nr_next", isPrevious = false)

            ServiceTimelineDetails(
                stops = if (result.isNotEmpty()) result else getCachedStops(serviceId),
                stopSubtitles = subtitles,
                delayReason = delayReason,
                cancelReason = cancelReason,
                overdueMessage = overdueMessage,
                isReverseFormation = isReverse,
                coachLoadings = coachLoadings
            )
        }.onFailure { err ->
            Log.w(TAG, "fetchServiceTimelineDetails failed for $serviceId", err)
        }.getOrDefault(ServiceTimelineDetails(getCachedStops(serviceId)))
    }

    fun getStationMessages(stationName: String?): List<String> {
        if (stationName.isNullOrBlank()) return emptyList()
        val crs = resolveCrsCode(stationName) ?: return emptyList()
        return cachedMessagesByCrs[crs].orEmpty()
    }

    /**
     * Common Greater London / SE London National Rail CRS code mapping.
     */
    private val crsByStationName = mapOf(
        // South East London & Kent (Southeastern / Thameslink)
        "nunhead" to "NHD",
        "peckham rye" to "PMR",
        "queens road peckham" to "QRP",
        "queen's road peckham" to "QRP",
        "denmark hill" to "DMK",
        "east dulwich" to "EDW",
        "north dulwich" to "NDL",
        "herne hill" to "HNH",
        "tulse hill" to "TUH",
        "loughborough junction" to "LGJ",
        "brixton" to "BRX",
        "elephant & castle" to "EPH",
        "elephant and castle" to "EPH",
        "brockley" to "BCY",
        "honor oak park" to "HPA",
        "forest hill" to "FOH",
        "sydenham" to "SYD",
        "penge east" to "PNE",
        "penge west" to "PNW",
        "crofton park" to "CFT",
        "catford" to "CTF",
        "catford bridge" to "CFB",
        "bellingham" to "BGM",
        "beckenham hill" to "BEC",
        "beckenham junction" to "BKJ",
        "ravensbourne" to "RVB",
        "shortlands" to "SRT",
        "bromley south" to "BMS",
        "bromley north" to "BMN",
        "bickley" to "BKL",
        "chislehurst" to "CIT",
        "petts wood" to "PET",
        "orpington" to "ORP",
        "new cross" to "NWX",
        "new cross gate" to "NXG",
        "st johns" to "SAJ",
        "ladywell" to "LAD",
        "hither green" to "HGR",
        "lee" to "LEE",
        "mottingham" to "MTG",
        "new eltham" to "NEH",
        "grove park" to "GRP",
        "elmstead woods" to "ESD",
        "sundridge park" to "SUP",
        "barnehurst" to "BNH",
        "bexleyheath" to "BXH",
        "erith" to "ERH",
        "slade green" to "SGR",
        "abbey wood" to "ABW",
        "dartford" to "DFD",
        "crayford" to "CRY",
        "bexley" to "BXY",
        "sidcup" to "SID",
        "albany park" to "AYP",
        "falconwood" to "FCN",
        "welling" to "WLI",
        "eltham" to "ELW",
        "woolwich arsenal" to "WWA",
        "woolwich dockyard" to "WWD",
        "plumstead" to "PLU",
        "belvedere" to "BVD",
        "charlton" to "CTN",
        "blackheath" to "BKH",
        "lewisham" to "LEW",
        "greenwich" to "GNW",
        "maze hill" to "MZH",
        "westcombe park" to "WCB",
        "deptford" to "DEP",
        "kidbrooke" to "KDB",
        "greenhithe" to "GNH",
        "gravesend" to "GRV",
        "stone crossing" to "SCG",
        "swanscombe" to "SWM",
        "ebbsfleet" to "EBD",
        "ebbsfleet international" to "EBD",
        "sevenoaks" to "SEV",
        "swanley" to "SAY",
        "tunbridge wells" to "TBW",
        "tonbridge" to "TON",
        "rochester" to "RTR",
        "chatham" to "CTM",
        "gillingham" to "GLM",
        // Central London Terminals & Major Interchanges
        "london bridge" to "LBG",
        "london charing cross" to "CHX",
        "charing cross" to "CHX",
        "london cannon street" to "CST",
        "cannon street" to "CST",
        "waterloo east" to "WAE",
        "london victoria" to "VIC",
        "victoria" to "VIC",
        "london waterloo" to "WAT",
        "waterloo" to "WAT",
        "london blackfriars" to "BFR",
        "blackfriars" to "BFR",
        "city thameslink" to "CTK",
        "farringdon" to "ZFD",
        "st pancras" to "STP",
        "st pancras international" to "STP",
        "london st pancras" to "STP",
        "london st pancras international" to "STP",
        "kings cross" to "KGX",
        "king's cross" to "KGX",
        "london kings cross" to "KGX",
        "london king's cross" to "KGX",
        "euston" to "EUS",
        "london euston" to "EUS",
        "paddington" to "PAD",
        "london paddington" to "PAD",
        "marylebone" to "MYB",
        "london marylebone" to "MYB",
        "liverpool street" to "LST",
        "london liverpool street" to "LST",
        "fenchurch street" to "FST",
        "london fenchurch street" to "FST",
        "moorgate" to "MOG",
        "vauxhall" to "VXH",
        "clapham junction" to "CLJ",
        "clapham high street" to "CLP",
        "wandsworth road" to "WWR",
        "battersea park" to "BAK",
        "queenstown road" to "QRB",
        "east croydon" to "ECR",
        "west croydon" to "WCY",
        "norwood junction" to "NWD",
        "crystal palace" to "CYP",
        "stratford" to "SRA",
        "stratford international" to "SFA",
        "finsbury park" to "FPK",
        "highbury & islington" to "HHY",
        "canada water" to "CNW",
        "surrey quays" to "SQE",
        "whitechapel" to "ZLW",
        "shoreditch high street" to "SDC",
        "dalston junction" to "DLJ",
        "hackney downs" to "HAC",
        "tottenham hale" to "TOM",
        "wimbledon" to "WIM",
        "richmond" to "RMD",
        "putney" to "PUT",
        "balham" to "BAL",
        "streatham" to "STE",
        "streatham hill" to "SRH",
        "streatham common" to "SRC"
    )

    @Volatile
    private var loadedAssetCrs: Map<String, String> = emptyMap()

    /**
     * Loads the bundled 2,610-station UK National Rail CRS lookup table from assets.
     */
    fun init(context: Context) {
        if (loadedAssetCrs.isNotEmpty()) return
        runCatching {
            val raw = context.assets.open("uk_stations_crs.json").bufferedReader().use { it.readText() }
            val json = JSONObject(raw)
            val map = HashMap<String, String>(json.length())
            val keys = json.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = json.optString(k)
                if (k.isNotBlank() && v.length == 3) {
                    map[k] = v
                }
            }
            loadedAssetCrs = map
        }.onFailure { err ->
            Log.w(TAG, "Failed to load uk_stations_crs.json asset", err)
        }
    }

    fun resolveCrsCode(stationName: String): String? {
        val cleaned = stationName
            .lowercase(Locale.ROOT)
            .replace(" rail station", "")
            .replace(" underground station", "")
            .replace(" overground station", "")
            .replace(" station", "")
            .replace(" (london)", "")
            .trim()
        val combined = if (loadedAssetCrs.isNotEmpty()) loadedAssetCrs else crsByStationName
        return crsByStationName[cleaned]
            ?: combined[cleaned]
            ?: combined["london $cleaned"]
            ?: combined[cleaned.removePrefix("london ").trim()]
            ?: crsByStationName.entries.firstOrNull { cleaned.contains(it.key) }?.value
            ?: combined.entries
                .filter { cleaned.contains(it.key) }
                .maxByOrNull { it.key.length }
                ?.value
    }

    suspend fun fetchDepartures(
        stop: RouteStop,
        apiToken: String,
        numRows: Int = 10
    ): Result<List<BusArrival>> = withContext(Dispatchers.IO) {
        runCatching {
            val token = apiToken.trim()
            if (token.isEmpty()) error("No Rail Data Marketplace API key configured")

            val crs = resolveCrsCode(stop.name)
                ?: error("Unknown CRS code for ${stop.name}")

            fun fetchUrl(urlStr: String): Result<String> {
                val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 9000
                    readTimeout = 10000
                    useCaches = false
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("x-apikey", token)
                    setRequestProperty("User-Agent", "HorizonTravelTimesAndroid/1.9")
                }
                return try {
                    val code = conn.responseCode
                    val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
                        ?.bufferedReader()
                        ?.use { it.readText() }
                        .orEmpty()
                    if (code in 200..299 && text.isNotBlank()) {
                        Result.success(text)
                    } else {
                        val msg = "RDM LDBWS HTTP $code: ${text.take(140)}"
                        Log.w(TAG, "$msg for $urlStr")
                        Result.failure(IllegalStateException(msg))
                    }
                } catch (e: Exception) {
                    Result.failure(e)
                } finally {
                    conn.disconnect()
                }
            }

            // 1. Primary call: GetDepBoardWithDetails (max 10 rows — includes calling stops, coach loading & origin)
            val detailedRes = fetchUrl("$RDM_ENDPOINT/$crs?numRows=${numRows.coerceIn(1, 10)}")
            val detailedList = detailedRes.getOrNull()
                ?.let { parseJsonDepartures(it, stop, crs) }
                .orEmpty()

            // 2. If station is busy (hit 10-row cap) OR detailed endpoint failed, also fetch GetDepartureBoard (up to 40 rows)
            val extraList = if (detailedList.size >= 10 || detailedRes.isFailure) {
                val boardRes = fetchUrl("$RDM_FALLBACK_ENDPOINT/$crs?numRows=40")
                if (boardRes.isFailure && detailedList.isEmpty()) {
                    throw (detailedRes.exceptionOrNull() ?: boardRes.exceptionOrNull() ?: IllegalStateException("RDM empty response"))
                }
                boardRes.getOrNull()?.let { parseJsonDepartures(it, stop, crs) }.orEmpty()
            } else {
                emptyList()
            }

            if (extraList.isEmpty()) {
                detailedList
            } else {
                val seenIds = detailedList.map { it.vehicleId }.toHashSet()
                val merged = detailedList + extraList.filter { it.vehicleId !in seenIds }
                merged.sortedBy { it.etaSeconds }
            }
        }.onFailure { err ->
            Log.e(TAG, "fetchDepartures failed for ${stop.name}", err)
        }
    }

    private fun parseJsonDepartures(
        json: String,
        stop: RouteStop,
        crs: String
    ): List<BusArrival> {
        val root = JSONObject(json)

        // Parse & cache station-wide National Rail disruption messages (nrccMessages[])
        val nrccArr = root.optJSONArray("nrccMessages")
        val stationMessages = buildList {
            if (nrccArr != null) {
                for (m in 0 until nrccArr.length()) {
                    val raw = nrccArr.optJSONObject(m)?.optString("Value").orEmpty()
                        .replace(Regex("<[^>]*>"), " ")
                        .replace("&amp;", "&")
                        .replace("&nbsp;", " ")
                        .replace(Regex("\\s+"), " ")
                        .trim()
                    if (raw.isNotBlank()) add(raw)
                }
            }
        }
        if (stationMessages.isNotEmpty()) {
            cachedMessagesByCrs[crs] = stationMessages
        } else {
            cachedMessagesByCrs.remove(crs)
        }

        val services = root.optJSONArray("trainServices") ?: return emptyList()
        val results = mutableListOf<BusArrival>()

        for (i in 0 until services.length()) {
            val svc = services.optJSONObject(i) ?: continue
            val std = svc.optString("std").trim()
            val etd = svc.optString("etd").trim()
            val isCancelled = svc.optBoolean("isCancelled", false) ||
                etd.equals("Cancelled", ignoreCase = true)
            val futureDelay = svc.optBoolean("futureDelay", false)
            val futureCancellation = svc.optBoolean("futureCancellation", false)
            val isReverseFormation = svc.optBoolean("isReverseFormation", false)
            val platformVal = svc.optString("platform")
                .takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
                .orEmpty()
            val operatorRaw = svc.optString("operator").trim().ifBlank { "National Rail" }

            // Parse per-coach formation (class & loading %)
            val coachesArr = svc.optJSONObject("formation")?.optJSONArray("coaches")
            val coachLoadings = buildList {
                if (coachesArr != null) {
                    for (c in 0 until coachesArr.length()) {
                        val cObj = coachesArr.optJSONObject(c) ?: continue
                        val num = cObj.optString("number").ifBlank { "${c + 1}" }
                        val isFirst = cObj.optString("coachClass").equals("First", ignoreCase = true)
                        val loading = if (cObj.optBoolean("loadingSpecified", false)) {
                            cObj.optInt("loading", -1).takeIf { it in 0..100 }
                        } else null
                        add(CoachInfo(number = num, isFirstClass = isFirst, loadingPercent = loading))
                    }
                }
            }
            val coachCount = svc.optInt("length", 0).takeIf { it > 0 } ?: coachLoadings.size.coerceAtLeast(0)
            val delayReason = svc.optString("delayReason").takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
            val serviceId = svc.optString("serviceID").trim()
                .ifBlank { "${crs}_${std}_$i" }

            val originName = svc.optJSONArray("origin")?.optJSONObject(0)
                ?.optString("locationName")?.trim().orEmpty()

            val destArr = svc.optJSONArray("destination")
            val destObj = destArr?.optJSONObject(0)
            val destName = destObj?.optString("locationName")?.trim()
                ?.takeIf { it.isNotBlank() } ?: continue
            val destVia = destObj.optString("via").trim()
            val fullDest = if (destVia.isNotBlank() && !destVia.equals("null", ignoreCase = true)) {
                "$destName $destVia"
            } else {
                destName
            }

            // Cache subsequent calling points with delays, cancellations & detach warnings
            val callingGroups = svc.optJSONArray("subsequentCallingPoints")
            val callingList = callingGroups?.optJSONObject(0)?.optJSONArray("callingPoint")
            if (callingList != null && callingList.length() > 0) {
                val parsedStops = buildList {
                    val boardLabel = if (std.isNotBlank()) {
                        "${stop.name.substringBefore("(").trim()} ($std)"
                    } else {
                        stop.name.substringBefore("(").trim()
                    }
                    add(OrderedRouteStop("nr_origin_$serviceId", boardLabel, stop.latitude, stop.longitude))
                    for (j in 0 until callingList.length()) {
                        val cp = callingList.optJSONObject(j) ?: continue
                        val cpName = cp.optString("locationName").trim().takeIf { it.isNotBlank() } ?: continue
                        val st = cp.optString("st").trim()
                        val et = cp.optString("et").trim()
                        val cpCancelled = cp.optBoolean("isCancelled", false) || et.equals("Cancelled", ignoreCase = true)
                        val detachFront = cp.optBoolean("detachFront", false)
                        val cpStatus = when {
                            cpCancelled -> "Cancelled"
                            et.matches(Regex("\\d{2}:\\d{2}")) && st.isNotBlank() && et != st -> "$st → $et"
                            et.equals("Delayed", ignoreCase = true) && st.isNotBlank() -> "$st • Delayed"
                            st.isNotBlank() -> st
                            et.isNotBlank() -> et
                            else -> ""
                        }
                        val suffix = buildString {
                            if (cpStatus.isNotBlank()) append(" ($cpStatus)")
                            if (detachFront) append(" • Split")
                        }
                        add(OrderedRouteStop("nr_${serviceId}_$j", "$cpName$suffix", 0.0, 0.0))
                    }
                }
                cachedStopsByServiceId[serviceId] = parsedStops
            }

            val displayOperator = when {
                operatorRaw.contains("Southeastern", ignoreCase = true) -> "Southeastern"
                operatorRaw.contains("Thameslink", ignoreCase = true) -> "Thameslink"
                operatorRaw.contains("Southern", ignoreCase = true) -> "Southern"
                operatorRaw.contains("Elizabeth", ignoreCase = true) -> "Elizabeth line"
                operatorRaw.contains("Great Western", ignoreCase = true) -> "GWR"
                operatorRaw.contains("South Western", ignoreCase = true) -> "SWR"
                operatorRaw.contains("Greater Anglia", ignoreCase = true) -> "Greater Anglia"
                else -> operatorRaw.take(14)
            }

            val effectiveTime = when {
                etd.matches(Regex("\\d{2}:\\d{2}")) -> etd
                std.matches(Regex("\\d{2}:\\d{2}")) -> std
                else -> ""
            }
            val etaSeconds = if (effectiveTime.isNotBlank()) secondsUntilClockTime(effectiveTime) else 300
            val isDelayed = !isCancelled &&
                !etd.equals("On time", ignoreCase = true) &&
                etd.isNotBlank() &&
                etd != std

            val platformLabel = if (platformVal.isNotBlank()) "Platform $platformVal" else "Platform TBC"
            val coachHint = if (coachCount > 0) "$coachCount coaches" else ""
            val routeNameText = when {
                isCancelled -> "Cancelled"
                platformVal.isNotBlank() && coachHint.isNotBlank() -> "$platformLabel • $coachHint"
                platformVal.isNotBlank() -> platformLabel
                coachHint.isNotBlank() -> coachHint
                else -> displayOperator
            }
            val statusLabel = when {
                isCancelled -> svc.optString("cancelReason").takeIf { it.isNotBlank() && it != "null" } ?: "Cancelled"
                delayReason != null && etd.matches(Regex("\\d{2}:\\d{2}")) -> "Exp $etd (was $std) • $delayReason"
                delayReason != null -> "Scheduled $std • $delayReason"
                etd.equals("On time", ignoreCase = true) -> "Scheduled $std • National Rail"
                etd.matches(Regex("\\d{2}:\\d{2}")) -> "Scheduled $std • Exp $etd • National Rail"
                etd.equals("Delayed", ignoreCase = true) -> "Scheduled $std • Delayed • National Rail"
                else -> "Scheduled $std • National Rail"
            }

            results.add(
                BusArrival(
                    id = "nr_${crs}_${serviceId.ifBlank { std }}",
                    routeId = operatorRaw.lowercase(Locale.ROOT),
                    routeNumber = displayOperator,
                    routeName = routeNameText,
                    destination = fullDest,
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
                    currentStopLabel = statusLabel,
                    stopsAway = 1,
                    routeColor = RouteIndigo,
                    darkBadgeBg = if (isDelayed || isCancelled) Color(0xFF332912) else Color(0xFF1E2244),
                    stopSequence = listOf("Approaching", stop.name.substringBefore("(").trim(), destName.substringBefore("(").trim()),
                    activeStopIndex = if (etaSeconds <= 180) 1 else 0,
                    vehicleId = serviceId,
                    direction = "",
                    isTrain = true,
                    coachCount = coachCount,
                    originName = originName,
                    futureDelay = futureDelay,
                    futureCancellation = futureCancellation,
                    isReverseFormation = isReverseFormation,
                    coachLoadings = coachLoadings
                )
            )
        }

        return results.sortedBy { it.etaSeconds }
    }

    private fun secondsUntilClockTime(hhMm: String): Int {
        val parts = hhMm.split(":")
        if (parts.size != 2) return 300
        val targetHour = parts[0].toIntOrNull() ?: return 300
        val targetMin = parts[1].toIntOrNull() ?: return 300

        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, targetHour)
            set(Calendar.MINUTE, targetMin)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        var diffSec = ((target.timeInMillis - now.timeInMillis) / 1000L).toInt()
        if (diffSec < -3600) diffSec += 24 * 3600 // next day (e.g. after midnight)
        return diffSec.coerceAtLeast(0)
    }
}
