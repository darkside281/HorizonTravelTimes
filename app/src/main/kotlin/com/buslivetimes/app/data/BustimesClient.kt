package com.buslivetimes.app.data

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL

data class BustimesVehicle(
    val lineName: String,
    val vehicleName: String,
    val destination: String,
    val latitude: Double,
    val longitude: Double,
    val headingDegrees: Float?,
    val delaySeconds: Int?,
    val operatorName: String = "",
    val vehicleType: String = "",
    val liveryColour: String = ""
)

object BustimesClient {

    private const val TAG = "BustimesClient"

    /**
     * Fetches live GPS vehicle positions from bustimes.org/vehicles.json within a small
     * bounding box around (centerLat, centerLon). Works for both TfL London buses and
     * outside-London operators (e.g. Bluewater Fastrack B/C, Arriva).
     */
    suspend fun fetchLiveVehiclesAround(
        centerLat: Double,
        centerLon: Double,
        deltaDeg: Double = 0.03
    ): List<BustimesVehicle> = withContext(Dispatchers.IO) {
        runCatching {
            val ymin = centerLat - deltaDeg
            val ymax = centerLat + deltaDeg
            val xmin = centerLon - deltaDeg
            val xmax = centerLon + deltaDeg
            val urlStr = "https://bustimes.org/vehicles.json?ymin=%.5f&ymax=%.5f&xmin=%.5f&xmax=%.5f"
                .format(ymin, ymax, xmin, xmax)

            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 7000
                readTimeout = 9000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "HorizonTravelTimesAndroid/1.3 (personal test app)")
            }

            try {
                if (conn.responseCode !in 200..299) return@runCatching emptyList()
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val array = JSONArray(body)
                buildList {
                    for (i in 0 until array.length()) {
                        val obj = array.optJSONObject(i) ?: continue
                        val coords = obj.optJSONArray("coordinates") ?: continue
                        val lon = coords.optDouble(0, Double.NaN)
                        val lat = coords.optDouble(1, Double.NaN)
                        if (lat.isNaN() || lon.isNaN()) continue

                        val serviceObj = obj.optJSONObject("service")
                        val vehicleObj = obj.optJSONObject("vehicle")
                        val lineName = serviceObj?.optString("line_name").orEmpty()
                        val vehicleName = vehicleObj?.optString("name").orEmpty()
                        val operatorName = vehicleObj?.optString("operator").orEmpty()
                            .ifBlank { serviceObj?.optString("operator").orEmpty() }
                        val vehicleType = vehicleObj?.optJSONObject("type")?.optString("name").orEmpty()
                            .ifBlank { vehicleObj?.optString("type").orEmpty() }
                        val liveryColour = vehicleObj?.optString("colour").orEmpty()
                        val destination = obj.optString("destination").orEmpty()
                        val heading = if (obj.has("heading") && !obj.isNull("heading")) {
                            obj.optDouble("heading").toFloat()
                        } else null
                        val delay = if (obj.has("delay") && !obj.isNull("delay")) {
                            obj.optInt("delay")
                        } else null

                        add(
                            BustimesVehicle(
                                lineName = lineName,
                                vehicleName = vehicleName,
                                destination = destination,
                                latitude = lat,
                                longitude = lon,
                                headingDegrees = heading,
                                delaySeconds = delay,
                                operatorName = operatorName,
                                vehicleType = vehicleType,
                                liveryColour = liveryColour
                            )
                        )
                    }
                }
            } finally {
                conn.disconnect()
            }
        }.onFailure { err ->
            Log.e(TAG, "fetchLiveVehiclesAround failed", err)
        }.getOrDefault(emptyList())
    }
}
