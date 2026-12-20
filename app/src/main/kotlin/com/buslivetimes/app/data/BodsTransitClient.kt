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
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.abs

object BodsTransitClient {

    private const val TAG = "BodsTransitClient"
    private val palette = listOf(RouteTeal, RouteBlue, RouteOrange, RouteIndigo, RouteAmber)

    /**
     * Queries the free UK Bus Open Data Service (BODS) SIRI-VM vehicle feed
     * around the given stop coordinates (covering Arriva, Fastrack, Stagecoach, etc.).
     */
    suspend fun fetchLiveNearbyBuses(
        stop: RouteStop,
        apiKey: String,
        deltaDegrees: Double = 0.018
    ): Result<List<BusArrival>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanKey = apiKey.trim()
            if (cleanKey.isEmpty()) error("No BODS API key configured")

            val minLon = stop.longitude - deltaDegrees
            val minLat = stop.latitude - deltaDegrees
            val maxLon = stop.longitude + deltaDegrees
            val maxLat = stop.latitude + deltaDegrees
            val bbox = "%.5f,%.5f,%.5f,%.5f".format(minLon, minLat, maxLon, maxLat)
            val encodedKey = URLEncoder.encode(cleanKey, "UTF-8")

            val urlStr = "https://data.bus-data.dft.gov.uk/api/v1/datafeed/?boundingBox=$bbox&api_key=$encodedKey"
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 9000
                readTimeout = 12000
                setRequestProperty("Accept", "application/xml, text/xml")
                setRequestProperty("User-Agent", "HorizonTravelTimesAndroid/1.3")
            }

            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    error("BODS HTTP $code")
                }
                val xml = conn.inputStream.bufferedReader().use { it.readText() }
                parseSiriVm(xml, stop)
            } finally {
                conn.disconnect()
            }
        }.onFailure { err ->
            Log.e(TAG, "fetchLiveNearbyBuses failed for ${stop.name}", err)
        }
    }

    private fun parseSiriVm(xml: String, stop: RouteStop): List<BusArrival> {
        val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }
        val parser = factory.newPullParser()
        parser.setInput(StringReader(xml))

        val results = mutableListOf<BusArrival>()
        var inVehicle = false
        var currentTag = ""

        var lineName = ""
        var destination = ""
        var operatorRef = ""
        var vehicleRef = ""
        var lat = Double.NaN
        var lon = Double.NaN
        var bearing: Float? = null

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    currentTag = parser.name.orEmpty()
                    if (currentTag == "VehicleActivity") {
                        inVehicle = true
                        lineName = ""; destination = ""; operatorRef = ""; vehicleRef = ""
                        lat = Double.NaN; lon = Double.NaN; bearing = null
                    }
                }

                XmlPullParser.TEXT -> {
                    if (inVehicle) {
                        val txt = parser.text?.trim().orEmpty()
                        if (txt.isNotEmpty()) {
                            when (currentTag) {
                                "PublishedLineName", "LineRef" -> if (lineName.isBlank()) lineName = txt
                                "DestinationName" -> destination = txt.replace('_', ' ')
                                "OperatorRef" -> operatorRef = txt
                                "VehicleRef" -> vehicleRef = txt
                                "Latitude" -> lat = txt.toDoubleOrNull() ?: Double.NaN
                                "Longitude" -> lon = txt.toDoubleOrNull() ?: Double.NaN
                                "Bearing" -> bearing = txt.toFloatOrNull()
                            }
                        }
                    }
                }

                XmlPullParser.END_TAG -> {
                    if (parser.name == "VehicleActivity") {
                        inVehicle = false
                        if (lineName.isNotBlank() && !lat.isNaN() && !lon.isNaN()) {
                            val distOut = FloatArray(1)
                            Location.distanceBetween(lat, lon, stop.latitude, stop.longitude, distOut)
                            val distMeters = distOut[0].coerceAtLeast(10f)
                            // Estimate ETA at ~5.5 m/s (~12 mph) urban bus average
                            val etaSeconds = (distMeters / 5.5f).toInt().coerceIn(20, 1800)

                            val seed = abs(lineName.hashCode())
                            val color = palette[seed % palette.size]
                            val destLabel = destination.ifBlank { "Local Service" }
                            val opLabel = if (operatorRef.isNotBlank()) "BODS • $operatorRef" else "BODS Live GPS"

                            results.add(
                                BusArrival(
                                    id = "bods_${vehicleRef.ifBlank { "${lineName}_${results.size}" }}",
                                    routeId = "bods_$lineName",
                                    routeNumber = lineName,
                                    routeName = opLabel,
                                    destination = destLabel,
                                    stopId = stop.id,
                                    stopName = stop.name,
                                    bay = stop.bay,
                                    etaSeconds = etaSeconds,
                                    totalJourneySeconds = (etaSeconds + 420).coerceAtLeast(600),
                                    status = BusStatus.ON_TIME,
                                    occupancy = OccupancyLevel.MEDIUM,
                                    isWheelchairAccessible = true,
                                    isLiveGps = true,
                                    isNightRoute = lineName.startsWith("N", ignoreCase = true),
                                    isNearby = stop.isNearby,
                                    currentStopLabel = "${distMeters.toInt()}m away • Live GPS",
                                    stopsAway = ((distMeters / 300f).toInt() + 1).coerceIn(1, 8),
                                    routeColor = color,
                                    darkBadgeBg = Color(0xFF103329),
                                    stopSequence = listOf("Live GPS", stop.name.take(12), destLabel.take(12)),
                                    activeStopIndex = if (distMeters < 350f) 1 else 0,
                                    vehicleId = vehicleRef,
                                    direction = bearing?.toInt()?.toString().orEmpty()
                                )
                            )
                        }
                    }
                    currentTag = ""
                }
            }
            event = parser.next()
        }

        return results.sortedBy { it.etaSeconds }.take(20)
    }
}
