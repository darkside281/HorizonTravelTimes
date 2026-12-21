package com.buslivetimes.app.data

import android.content.Context
import android.util.Log
import androidx.compose.ui.graphics.Color
import com.buslivetimes.app.ui.theme.RouteIndigo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar
import java.util.Locale

object NationalRailClient {

    private const val TAG = "NationalRailClient"
    private const val LDBWS_ENDPOINT = "https://lite.realtime.nationalrail.co.uk/OpenLDBWS/ldb12.asmx"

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
            if (token.isEmpty()) error("No National Rail LDBWS token configured")

            val crs = resolveCrsCode(stop.name)
                ?: error("Unknown CRS code for ${stop.name}")

            val soapBody = """
                <?xml version="1.0" encoding="utf-8"?>
                <soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/"
                               xmlns:ldb="http://thalesgroup.com/RTTI/2021-11-01/ldb/"
                               xmlns:typ="http://thalesgroup.com/RTTI/2013-11-28/Token/types">
                  <soap:Header>
                    <typ:AccessToken>
                      <typ:TokenValue>${escapeXml(token)}</typ:TokenValue>
                    </typ:AccessToken>
                  </soap:Header>
                  <soap:Body>
                    <ldb:GetDepartureBoardRequest>
                      <ldb:numRows>$numRows</ldb:numRows>
                      <ldb:crs>$crs</ldb:crs>
                    </ldb:GetDepartureBoardRequest>
                  </soap:Body>
                </soap:Envelope>
            """.trimIndent()

            val conn = (URL(LDBWS_ENDPOINT).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 9000
                readTimeout = 10000
                setRequestProperty("Content-Type", "text/xml; charset=utf-8")
                setRequestProperty("SOAPAction", "http://thalesgroup.com/RTTI/2012-01-13/ldb/GetDepartureBoard")
            }

            try {
                conn.outputStream.use { it.write(soapBody.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                val responseText = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()
                    ?.use { it.readText() }
                    .orEmpty()
                if (code !in 200..299) {
                    error("LDBWS HTTP $code")
                }
                parseSoapDepartures(responseText, stop, crs)
            } finally {
                conn.disconnect()
            }
        }.onFailure { err ->
            Log.e(TAG, "fetchDepartures failed for ${stop.name}", err)
        }
    }

    private fun parseSoapDepartures(
        xml: String,
        stop: RouteStop,
        crs: String
    ): List<BusArrival> {
        val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }
        val parser = factory.newPullParser()
        parser.setInput(StringReader(xml))

        val results = mutableListOf<BusArrival>()
        var inService = false
        var inDestination = false
        var currentTag = ""

        var std = ""
        var etd = ""
        var platform = ""
        var operatorName = ""
        var destinationName = ""
        var destinationCrs = ""
        var serviceId = ""

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    currentTag = parser.name.orEmpty()
                    when (currentTag) {
                        "service" -> {
                            inService = true
                            std = ""; etd = ""; platform = ""; operatorName = ""
                            destinationName = ""; destinationCrs = ""; serviceId = ""
                        }
                        "destination" -> if (inService) inDestination = true
                    }
                }

                XmlPullParser.TEXT -> {
                    if (inService) {
                        val txt = parser.text?.trim().orEmpty()
                        if (txt.isNotEmpty()) {
                            when {
                                inDestination && currentTag == "locationName" -> destinationName = txt
                                inDestination && currentTag == "crs" -> destinationCrs = txt
                                currentTag == "std" -> std = txt
                                currentTag == "etd" -> etd = txt
                                currentTag == "platform" -> platform = txt
                                currentTag == "operator" -> operatorName = txt
                                currentTag == "serviceID" -> serviceId = txt
                            }
                        }
                    }
                }

                XmlPullParser.END_TAG -> {
                    when (parser.name) {
                        "destination" -> inDestination = false
                        "service" -> {
                            inService = false
                            if (std.isNotBlank() && destinationName.isNotBlank()) {
                                val effectiveTime = if (etd.matches(Regex("\\d{2}:\\d{2}"))) etd else std
                                val etaSeconds = secondsUntilClockTime(effectiveTime)
                                val isDelayed = !etd.equals("On time", ignoreCase = true) && etd.isNotBlank()
                                val destLabel = if (destinationCrs.isNotBlank()) {
                                    "$destinationName ($destinationCrs)"
                                } else destinationName
                                val statusLabel = when {
                                    etd.equals("On time", ignoreCase = true) -> "On time"
                                    etd.isNotBlank() -> "Expected $etd"
                                    else -> "Scheduled $std"
                                }
                                val platLabel = if (platform.isNotBlank()) "Platform $platform" else "Platform TBC"

                                results.add(
                                    BusArrival(
                                        id = "nr_${crs}_${serviceId.ifBlank { std }}",
                                        routeId = "nr_$crs",
                                        routeNumber = if (platform.isNotBlank()) "P$platform" else "NR",
                                        routeName = operatorName.ifBlank { "National Rail" },
                                        destination = destLabel,
                                        stopId = stop.id,
                                        stopName = stop.name,
                                        bay = platLabel,
                                        etaSeconds = etaSeconds,
                                        totalJourneySeconds = (etaSeconds + 600).coerceAtLeast(900),
                                        status = if (isDelayed) BusStatus.SLIGHT_DELAY else BusStatus.ON_TIME,
                                        occupancy = OccupancyLevel.MEDIUM,
                                        isWheelchairAccessible = true,
                                        isLiveGps = true,
                                        isNightRoute = false,
                                        isNearby = stop.isNearby,
                                        currentStopLabel = "$std • $statusLabel",
                                        stopsAway = 1,
                                        routeColor = RouteIndigo,
                                        darkBadgeBg = if (isDelayed) Color(0xFF332912) else Color(0xFF1E2244),
                                        stopSequence = listOf(stop.name.take(12), destinationName.take(12)),
                                        activeStopIndex = 0
                                    )
                                )
                            }
                        }
                    }
                    currentTag = ""
                }
            }
            event = parser.next()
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

    private fun escapeXml(input: String): String =
        input.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
}
