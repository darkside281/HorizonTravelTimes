package com.buslivetimes.app.data

import androidx.compose.ui.graphics.Color
import com.buslivetimes.app.ui.theme.RouteAmber
import com.buslivetimes.app.ui.theme.RouteBlue
import com.buslivetimes.app.ui.theme.RouteIndigo
import com.buslivetimes.app.ui.theme.RouteOrange
import com.buslivetimes.app.ui.theme.RouteTeal

object TransitSampleData {

    val stops: List<RouteStop> = listOf(
        RouteStop(
            id = "central",
            name = "Central Station",
            bay = "Bay B",
            position = MapPoint(0.50f, 0.45f),
            isNearby = true,
            stopCode = "4021",
            streetHint = "Central Plaza & 5th Ave",
            distanceMeters = 140,
            facilities = listOf("Shelter", "Live Display", "Step-free", "Bike Racks"),
            servingRoutes = listOf("42", "N7", "18", "108")
        ),
        RouteStop(
            id = "riverside",
            name = "Riverside Blvd",
            bay = "Stop 1204",
            position = MapPoint(0.28f, 0.66f),
            isNearby = true,
            stopCode = "1204",
            streetHint = "Riverside Blvd & Pier Rd",
            distanceMeters = 310,
            facilities = listOf("Shelter", "Bench", "Step-free"),
            servingRoutes = listOf("18", "108")
        ),
        RouteStop(
            id = "oak",
            name = "Oak St & 4th",
            bay = "Bay A",
            position = MapPoint(0.22f, 0.30f),
            isNearby = true,
            stopCode = "2180",
            streetHint = "Oak St near City Park",
            distanceMeters = 260,
            facilities = listOf("Bench", "Live Display", "Step-free"),
            servingRoutes = listOf("42")
        ),
        RouteStop(
            id = "market",
            name = "Market Square",
            bay = "Bay 2",
            position = MapPoint(0.72f, 0.28f),
            isNearby = false,
            stopCode = "3308",
            streetHint = "Market Sq North Entrance",
            distanceMeters = 490,
            facilities = listOf("Shelter", "Bench", "Live Display", "Lighting"),
            servingRoutes = listOf("108", "18", "15")
        ),
        RouteStop(
            id = "harbor",
            name = "Harbor Bridge",
            bay = "Stop 880",
            position = MapPoint(0.76f, 0.64f),
            isNearby = false,
            stopCode = "0880",
            streetHint = "East Harbor Approach",
            distanceMeters = 620,
            facilities = listOf("Shelter", "Step-free"),
            servingRoutes = listOf("42", "108", "15")
        ),
        RouteStop(
            id = "uni",
            name = "University Campus",
            bay = "South Gate",
            position = MapPoint(0.54f, 0.19f),
            isNearby = false,
            stopCode = "5512",
            streetHint = "University Ave & Library Walk",
            distanceMeters = 780,
            facilities = listOf("Shelter", "Live Display", "Bike Racks", "Step-free"),
            servingRoutes = listOf("N7", "15")
        )
    )

    val routes: List<BusRoute> = listOf(
        BusRoute(
            id = "r42",
            number = "42",
            name = "Downtown Express",
            destination = "Central Station",
            color = RouteBlue,
            darkBadgeBg = Color(0xFF103329),
            isNightRoute = false,
            polyline = listOf(
                MapPoint(0.10f, 0.12f),
                MapPoint(0.22f, 0.28f),
                MapPoint(0.36f, 0.36f),
                MapPoint(0.50f, 0.45f),
                MapPoint(0.64f, 0.56f),
                MapPoint(0.76f, 0.62f),
                MapPoint(0.92f, 0.80f)
            ),
            stops = listOf("Oak St & 4th", "Market Sq", "Civic Center", "Central Station")
        ),
        BusRoute(
            id = "r18",
            number = "18",
            name = "Harbor Loop",
            destination = "Harbor Bridge",
            color = RouteTeal,
            darkBadgeBg = Color(0xFF103329),
            isNightRoute = false,
            polyline = listOf(
                MapPoint(0.14f, 0.86f),
                MapPoint(0.28f, 0.64f),
                MapPoint(0.50f, 0.45f),
                MapPoint(0.68f, 0.26f),
                MapPoint(0.84f, 0.10f)
            ),
            stops = listOf("Riverside Blvd", "Central Station", "Market Square", "Harbor Bridge")
        ),
        BusRoute(
            id = "rN7",
            number = "N7",
            name = "Airport Nightliner",
            destination = "Airport Terminal 2",
            color = RouteAmber,
            darkBadgeBg = Color(0xFF332912),
            isNightRoute = true,
            polyline = listOf(
                MapPoint(0.38f, 0.06f),
                MapPoint(0.54f, 0.16f),
                MapPoint(0.50f, 0.45f),
                MapPoint(0.32f, 0.72f),
                MapPoint(0.20f, 0.92f)
            ),
            stops = listOf("University Campus", "Market Square", "Central Station", "Airport Terminal 2")
        ),
        BusRoute(
            id = "r108",
            number = "108",
            name = "Cross-Town Express",
            destination = "Harbor Bridge",
            color = RouteIndigo,
            darkBadgeBg = Color(0xFF172738),
            isNightRoute = false,
            polyline = listOf(
                MapPoint(0.06f, 0.50f),
                MapPoint(0.28f, 0.64f),
                MapPoint(0.50f, 0.45f),
                MapPoint(0.76f, 0.62f),
                MapPoint(0.95f, 0.52f)
            ),
            stops = listOf("West Park", "Riverside Blvd", "Central Station", "Harbor Bridge")
        ),
        BusRoute(
            id = "r15",
            number = "15",
            name = "University Line",
            destination = "University Campus",
            color = RouteOrange,
            darkBadgeBg = Color(0xFF332614),
            isNightRoute = false,
            polyline = listOf(
                MapPoint(0.54f, 0.16f),
                MapPoint(0.68f, 0.26f),
                MapPoint(0.50f, 0.45f),
                MapPoint(0.76f, 0.62f)
            ),
            stops = listOf("South Gate", "Library Plaza", "Civic Center", "University Campus")
        )
    )

    fun initialArrivals(): List<BusArrival> = listOf(
        BusArrival(
            id = "a1",
            routeId = "r42",
            routeNumber = "42",
            routeName = "Downtown Express",
            destination = "Central Station",
            stopId = "central",
            stopName = "Central Station",
            bay = "Bay B",
            etaSeconds = 165, // 3 min
            totalJourneySeconds = 900,
            status = BusStatus.ON_TIME,
            occupancy = OccupancyLevel.MEDIUM,
            isWheelchairAccessible = true,
            isLiveGps = true,
            isNightRoute = false,
            isNearby = true,
            currentStopLabel = "Arriving at Oak St & 4th",
            stopsAway = 1,
            routeColor = RouteBlue,
            darkBadgeBg = Color(0xFF103329),
            stopSequence = listOf("Oak St", "Market Sq", "Civic Center", "Central Stn"),
            activeStopIndex = 1
        ),
        BusArrival(
            id = "a2",
            routeId = "rN7",
            routeNumber = "N7",
            routeName = "Airport Nightliner",
            destination = "Airport Terminal 2",
            stopId = "central",
            stopName = "Central Station",
            bay = "Bay 4",
            etaSeconds = 405, // 7 min
            totalJourneySeconds = 960,
            status = BusStatus.SLIGHT_DELAY,
            occupancy = OccupancyLevel.LOW,
            isWheelchairAccessible = true,
            isLiveGps = true,
            isNightRoute = true,
            isNearby = true,
            currentStopLabel = "Northbound • 2 stops away",
            stopsAway = 2,
            routeColor = RouteAmber,
            darkBadgeBg = Color(0xFF332912),
            stopSequence = listOf("University", "Market Sq", "Central Stn", "Terminal 2"),
            activeStopIndex = 1
        ),
        BusArrival(
            id = "a3",
            routeId = "r18",
            routeNumber = "18",
            routeName = "Harbor Loop",
            destination = "Harbor Loop",
            stopId = "riverside",
            stopName = "Riverside Blvd",
            bay = "Stop 1204",
            etaSeconds = 520, // 9 min
            totalJourneySeconds = 1000,
            status = BusStatus.ON_TIME,
            occupancy = OccupancyLevel.MEDIUM,
            isWheelchairAccessible = true,
            isLiveGps = true,
            isNightRoute = false,
            isNearby = true,
            currentStopLabel = "Passing Dockside Market",
            stopsAway = 3,
            routeColor = RouteTeal,
            darkBadgeBg = Color(0xFF103329),
            stopSequence = listOf("Riverside", "Dockside", "Central Stn", "Harbor"),
            activeStopIndex = 1
        ),
        BusArrival(
            id = "a4",
            routeId = "r108",
            routeNumber = "108",
            routeName = "Cross-Town Express",
            destination = "Harbor Bridge",
            stopId = "market",
            stopName = "Market Square",
            bay = "Bay 2",
            etaSeconds = 700, // 12 min
            totalJourneySeconds = 1100,
            status = BusStatus.ON_TIME,
            occupancy = OccupancyLevel.LOW,
            isWheelchairAccessible = true,
            isLiveGps = true,
            isNightRoute = false,
            isNearby = false,
            currentStopLabel = "Express • Live GPS",
            stopsAway = 4,
            routeColor = RouteIndigo,
            darkBadgeBg = Color(0xFF103329),
            stopSequence = listOf("West Park", "Riverside", "Central Stn", "Harbor Br"),
            activeStopIndex = 0
        ),
        BusArrival(
            id = "a5",
            routeId = "r15",
            routeNumber = "15",
            routeName = "University Line",
            destination = "University Campus",
            stopId = "uni",
            stopName = "University Campus",
            bay = "South Gate",
            etaSeconds = 1050, // 18 min
            totalJourneySeconds = 1280,
            status = BusStatus.SLIGHT_DELAY,
            occupancy = OccupancyLevel.HIGH,
            isWheelchairAccessible = true,
            isLiveGps = true,
            isNightRoute = false,
            isNearby = false,
            currentStopLabel = "South Gate • Slight delay",
            stopsAway = 5,
            routeColor = RouteOrange,
            darkBadgeBg = Color(0xFF332912),
            stopSequence = listOf("South Gate", "Library", "Civic Center", "University"),
            activeStopIndex = 0
        ),
        BusArrival(
            id = "a6",
            routeId = "r42",
            routeNumber = "42",
            routeName = "Downtown Express",
            destination = "Oak St & 4th",
            stopId = "oak",
            stopName = "Oak St & 4th",
            bay = "Bay A",
            etaSeconds = 830, // 14 min
            totalJourneySeconds = 1100,
            status = BusStatus.ON_TIME,
            occupancy = OccupancyLevel.LOW,
            isWheelchairAccessible = true,
            isLiveGps = false,
            isNightRoute = true,
            isNearby = true,
            currentStopLabel = "Scheduled • On time",
            stopsAway = 4,
            routeColor = RouteBlue,
            darkBadgeBg = Color(0xFF103329),
            stopSequence = listOf("Central Stn", "Civic Center", "Market Sq", "Oak St"),
            activeStopIndex = 0
        )
    )
}
