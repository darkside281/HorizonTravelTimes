package com.buslivetimes.app.data

import android.util.Log
import androidx.compose.ui.graphics.Color
import com.buslivetimes.app.ui.theme.RouteIndigo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
        "barnehurst" to "BNH",
        "bexleyheath" to "BXH",
        "erith" to "ERH",
        "slade green" to "SGR",
        "abbey wood" to "ABW",
        "dartford" to "DFD",
        "crayford" to "CRY",
        "bexley" to "BXY",
        "sidcup" to "SID",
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
        "london bridge" to "LBG",
        "london charing cross" to "CHX",
        "charing cross" to "CHX",
        "london cannon street" to "CST",
        "cannon street" to "CST",
        "waterloo east" to "WAE",
        "london victoria" to "VIC",
        "london waterloo" to "WAT",
        "kidbrooke" to "KDB",
        "greenhithe" to "GNH",
        "gravesend" to "GRV",
        "stone crossing" to "SCG",
        "swanscombe" to "SWM",
        "st pancras" to "STP",
        "ebbsfleet" to "EBD"
    )

    fun resolveCrsCode(stationName: String): String? {
        val cleaned = stationName
            .lowercase(Locale.ROOT)
            .replace(" rail station", "")
            .replace(" station", "")
            .trim()
        return crsByStationName[cleaned]
            ?: crsByStationName.entries.firstOrNull { cleaned.contains(it.key) }?.value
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
