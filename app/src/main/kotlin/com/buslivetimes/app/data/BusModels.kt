package com.buslivetimes.app.data

import androidx.compose.ui.graphics.Color

enum class BusStatus(val label: String) {
    ON_TIME("ON TIME"),
    SLIGHT_DELAY("SLIGHT DELAY")
}

enum class OccupancyLevel(val filledSegments: Int, val totalSegments: Int, val label: String) {
    LOW(2, 6, "Plenty of seats"),
    MEDIUM(4, 6, "Seats available"),
    HIGH(5, 6, "Standing room")
}

enum class BoardFilter(val label: String) {
    ALL("All"),
    SAVED("Saved"),
    NEARBY("Nearby"),
    NIGHT("Night")
}

enum class MainTab(val label: String) {
    MAP("Map"),
    PLAN("Plan"),
    STATUS("Status"),
    SAVED("Saved"),
    OPTIONS("Options")
}

data class ServiceLineStatus(
    val id: String,
    val name: String,
    val modeName: String,
    val statusSeverityDescription: String,
    val reason: String? = null
)

data class StopNotice(
    val category: String,
    val description: String
)

data class StopSearchSuggestion(
    val id: String,
    val name: String,
    val modes: List<String>,
    val latitude: Double,
    val longitude: Double
)

data class JourneyLeg(
    val modeName: String,
    val lineName: String,
    val instruction: String,
    val durationMinutes: Int,
    val departureName: String,
    val arrivalName: String,
    val departureTime: String = "",
    val arrivalTime: String = "",
    val departureStopLetter: String = "",
    val arrivalStopLetter: String = "",
    val intermediateStops: List<String> = emptyList()
)

data class PlannedJourney(
    val durationMinutes: Int,
    val startTime: String,
    val arrivalTime: String,
    val legs: List<JourneyLeg>,
    val farePounds: Double? = null,
    val firstDepartureStop: String = ""
)

data class GroupedJourneyPlan(
    val suggested: List<PlannedJourney> = emptyList(),
    val busOnly: List<PlannedJourney> = emptyList(),
    val railOnly: List<PlannedJourney> = emptyList(),
    val stepFree: List<PlannedJourney> = emptyList(),
    val walkMinutes: Int? = null,
    val cycleMinutes: Int? = null
)

data class MapPoint(val x: Float, val y: Float)

data class GeoCoord(val latitude: Double, val longitude: Double)

data class OrderedRouteStop(
    val naptanId: String,
    val name: String,
    val latitude: Double,
    val longitude: Double
)

data class RouteSequenceData(
    val lineId: String,
    val direction: String,
    val orderedStops: List<OrderedRouteStop>,
    val polyline: List<GeoCoord>
)

data class VehicleLiveFix(
    val vehicleId: String,
    val lineId: String,
    val direction: String,
    val nextStopNaptanId: String,
    val nextStopName: String,
    val timeToNextStopSeconds: Int,
    val bearingDegrees: Float?
)

data class LiveBusMarker(
    val id: String,
    val routeNumber: String,
    val destination: String,
    val etaMinutes: Int,
    val latitude: Double,
    val longitude: Double,
    val bearingDegrees: Float,
    val routeColor: Color
)

data class RouteStop(
    val id: String,
    val name: String,
    val bay: String,
    val position: MapPoint,
    val latitude: Double = 51.5074,
    val longitude: Double = -0.1278,
    val isNearby: Boolean = false,
    val stopCode: String = "1001",
    val stopLetter: String? = null,
    val bearingDegrees: Float? = null,
    val streetHint: String = "Main Transit Corridor",
    val distanceMeters: Int = 220,
    val facilities: List<String> = listOf("Shelter", "Bench", "Live Display", "Step-free"),
    val servingRoutes: List<String> = listOf("42", "18"),
    val isTrainStation: Boolean = false
)

data class BusRoute(
    val id: String,
    val number: String,
    val name: String,
    val destination: String,
    val color: Color,
    val darkBadgeBg: Color,
    val isNightRoute: Boolean,
    val polyline: List<MapPoint>,
    val stops: List<String>
)

data class CoachInfo(
    val number: String,
    val isFirstClass: Boolean = false,
    val loadingPercent: Int? = null
)

data class BusArrival(
    val id: String,
    val routeId: String,
    val routeNumber: String,
    val routeName: String,
    val destination: String,
    val stopId: String,
    val stopName: String,
    val bay: String,
    val etaSeconds: Int,
    val totalJourneySeconds: Int,
    val status: BusStatus,
    val occupancy: OccupancyLevel,
    val isWheelchairAccessible: Boolean,
    val isLiveGps: Boolean,
    val isNightRoute: Boolean,
    val isNearby: Boolean,
    val currentStopLabel: String,
    val stopsAway: Int,
    val routeColor: Color,
    val darkBadgeBg: Color,
    val stopSequence: List<String>,
    val activeStopIndex: Int,
    val vehicleId: String = "",
    val direction: String = "",
    val isTrain: Boolean = false,
    val coachCount: Int = 0,
    val originName: String = "",
    val futureDelay: Boolean = false,
    val futureCancellation: Boolean = false,
    val isReverseFormation: Boolean = false,
    val coachLoadings: List<CoachInfo> = emptyList()
) {
    val isDue: Boolean
        get() = etaSeconds <= 60

    val etaMinutes: Int
        get() = (etaSeconds / 60).coerceAtLeast(0)

    val etaLabel: String
        get() = if (isDue) "DUE" else "$etaMinutes min"

    val progressFraction: Float
        get() = (1f - (etaSeconds.toFloat() / totalJourneySeconds.coerceAtLeast(1)))
            .coerceIn(0.08f, 0.96f)
}
