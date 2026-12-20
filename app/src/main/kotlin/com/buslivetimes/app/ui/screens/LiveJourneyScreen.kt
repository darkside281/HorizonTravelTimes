package com.buslivetimes.app.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.buslivetimes.app.data.BusArrivalAlertManager
import com.buslivetimes.app.data.GeoCoord
import com.buslivetimes.app.data.MapPoint
import com.buslivetimes.app.data.OrderedRouteStop
import com.buslivetimes.app.data.RouteStop
import com.buslivetimes.app.data.UserGpsLocation
import com.buslivetimes.app.ui.components.LivePulseDot
import com.buslivetimes.app.ui.components.OsmTransitMapView
import com.buslivetimes.app.ui.components.TransitIcons
import com.buslivetimes.app.ui.theme.TransitTheme
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun LiveJourneyDialog(
    routeName: String,
    stops: List<OrderedRouteStop>,
    destinationStop: OrderedRouteStop,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = false
        )
    ) {
        LiveJourneyScreen(
            routeName = routeName,
            stops = stops,
            destinationStop = destinationStop,
            onStopJourney = {
                BusArrivalAlertManager.cancelStopProximityAlert()
                onDismiss()
            },
            onClose = onDismiss
        )
    }
}

@Composable
private fun LiveJourneyScreen(
    routeName: String,
    stops: List<OrderedRouteStop>,
    destinationStop: OrderedRouteStop,
    onStopJourney: () -> Unit,
    onClose: () -> Unit
) {
    val colors = TransitTheme.colors
    val context = LocalContext.current

    var currentLocation by remember { mutableStateOf<Location?>(null) }
    var showMiniMap by remember { mutableStateOf(true) }

    val lifecycleOwner = LocalLifecycleOwner.current

    // Stream foreground GPS while this live journey screen is visible; pause automatically on ON_STOP
    DisposableEffect(lifecycleOwner) {
        val locMgr = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                currentLocation = location
            }
        }

        fun startUpdates() {
            if (!hasFine && !hasCoarse) return
            currentLocation = runCatching {
                locMgr.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                    ?: locMgr.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            }.getOrNull() ?: currentLocation
            runCatching {
                if (locMgr.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                    locMgr.requestLocationUpdates(
                        LocationManager.GPS_PROVIDER,
                        5_000L,
                        20f,
                        listener,
                        Looper.getMainLooper()
                    )
                }
                if (locMgr.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                    locMgr.requestLocationUpdates(
                        LocationManager.NETWORK_PROVIDER,
                        10_000L,
                        40f,
                        listener,
                        Looper.getMainLooper()
                    )
                }
            }
        }

        fun stopUpdates() {
            runCatching { locMgr.removeUpdates(listener) }
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> startUpdates()
                Lifecycle.Event.ON_STOP -> stopUpdates()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            startUpdates()
        }

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            stopUpdates()
        }
    }

    // Compute distances to every stop along this journey segment
    val distancesMeters = remember(currentLocation, stops) {
        val loc = currentLocation
        stops.map { s ->
            if (loc == null || (s.latitude == 0.0 && s.longitude == 0.0)) null
            else {
                val out = FloatArray(1)
                Location.distanceBetween(loc.latitude, loc.longitude, s.latitude, s.longitude, out)
                out[0]
            }
        }
    }

    val closestIndex = remember(distancesMeters) {
        distancesMeters.withIndex()
            .filter { it.value != null }
            .minByOrNull { it.value!! }
            ?.index ?: 0
    }
    val closestDist = distancesMeters.getOrNull(closestIndex)
    val isAtClosestStop = closestDist != null && closestDist <= 120f

    // Determine whether user is right at closestIndex or between two stops
    val nextAfterClosest = (closestIndex + 1).coerceAtMost(stops.lastIndex)
    val distToDestination = distancesMeters.lastOrNull()
    val hasArrived = distToDestination != null && distToDestination <= 250f
    val stopsRemaining = (stops.lastIndex - closestIndex).coerceAtLeast(0)

    val betweenLabel = when {
        currentLocation == null -> "Waiting for GPS lock…"
        hasArrived -> "Approaching ${destinationStop.name} — Get ready!"
        isAtClosestStop -> "At ${stops.getOrNull(closestIndex)?.name.orEmpty()}"
        closestIndex < stops.lastIndex -> "Between ${stops[closestIndex].name} & ${stops[nextAfterClosest].name}"
        else -> "Near ${stops.lastOrNull()?.name.orEmpty()}"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Header
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.cardSurface)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onClose, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = TransitIcons.ArrowBack,
                        contentDescription = "Back",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Live Journey • Route $routeName",
                        color = colors.livePositive,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp
                    )
                    Text(
                        text = "To ${destinationStop.name}",
                        color = colors.textPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (hasArrived) colors.livePositive else colors.chipSelectedBg,
                    border = BorderStroke(1.dp, if (hasArrived) colors.livePositive else colors.chipSelectedBorder)
                ) {
                    Text(
                        text = if (hasArrived) "ARRIVING" else "$stopsRemaining left",
                        color = if (hasArrived) Color(0xFF042218) else colors.chipSelectedText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Live status banner
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = if (hasArrived) colors.livePositive.copy(alpha = 0.18f) else colors.cardElevated,
                border = BorderStroke(1.dp, if (hasArrived) colors.livePositive else colors.cardBorder)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LivePulseDot(
                        color = if (currentLocation != null) colors.livePositive else colors.delayWarning,
                        sizeDp = 8
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = betweenLabel,
                        color = if (hasArrived) colors.livePositive else colors.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    distToDestination?.let { d ->
                        Spacer(modifier = Modifier.width(8.dp))
                        val distText = if (d >= 1000f) {
                            String.format(Locale.UK, "%.1f km", d / 1000f)
                        } else {
                            "${d.roundToInt()} m"
                        }
                        Text(
                            text = distText,
                            color = colors.livePositive,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = colors.cardBorder, thickness = 0.8.dp)

        // Collapsible Live Journey mini-map showing your GPS dot & route to destination
        val mapStops = remember(stops, destinationStop) {
            stops.filter { it.latitude != 0.0 || it.longitude != 0.0 }.map { s ->
                RouteStop(
                    id = s.naptanId,
                    name = s.name,
                    bay = if (s.naptanId == destinationStop.naptanId) "Your stop" else "Stop",
                    position = MapPoint(0.5f, 0.5f),
                    latitude = s.latitude,
                    longitude = s.longitude,
                    stopLetter = if (s.naptanId == destinationStop.naptanId) "★" else null
                )
            }
        }
        val mapPolyline = remember(stops) {
            stops.filter { it.latitude != 0.0 || it.longitude != 0.0 }
                .map { GeoCoord(it.latitude, it.longitude) }
        }
        if (mapStops.isNotEmpty()) {
            AnimatedVisibility(visible = showMiniMap) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(175.dp)
                        .clipToBounds()
                ) {
                    OsmTransitMapView(
                        stops = listOf(mapStops.last()),
                        selectedStopId = destinationStop.naptanId,
                        userLocation = currentLocation?.let {
                            UserGpsLocation(it.latitude, it.longitude, it.accuracy, it.provider ?: "gps")
                        },
                        isDarkMode = colors.isDark,
                        recenterTrigger = 0,
                        showLiveBuses = true,
                        routePolyline = mapPolyline,
                        onSelectStop = {}
                    )
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { showMiniMap = false },
                        shape = RoundedCornerShape(999.dp),
                        color = colors.cardSurface.copy(alpha = 0.92f),
                        border = BorderStroke(1.dp, colors.cardBorder)
                    ) {
                        Text(
                            text = "Hide map",
                            color = colors.textPrimary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
            }
            if (!showMiniMap) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.cardSurface)
                        .clickable { showMiniMap = true }
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Show live mini-map ▾",
                        color = colors.livePositive,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            HorizontalDivider(color = colors.cardBorder, thickness = 0.8.dp)
        }

        // Vertical live stop-by-stop timeline
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp)
        ) {
            itemsIndexed(stops, key = { idx, s -> "${s.naptanId}_$idx" }) { index, s ->
                val isPassed = index < closestIndex || (index == closestIndex && !isAtClosestStop)
                val isHere = index == closestIndex && isAtClosestStop
                val isBetweenAfter = index == closestIndex && !isAtClosestStop && index < stops.lastIndex
                val isDest = index == stops.lastIndex
                val d = distancesMeters.getOrNull(index)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                ) {
                    // Track column with dots & live pulsing indicator
                    Column(
                        modifier = Modifier
                            .width(28.dp)
                            .fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(if (isHere || isDest) 18.dp else 11.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        isHere -> colors.livePositive.copy(alpha = 0.25f)
                                        isDest -> colors.livePositive
                                        isPassed -> colors.livePositive.copy(alpha = 0.55f)
                                        else -> colors.cardBorder
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isHere) {
                                LivePulseDot(color = colors.livePositive, sizeDp = 10)
                            } else if (isDest) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF042218))
                                )
                            }
                        }
                        if (!isDest) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .weight(1f)
                                    .background(
                                        if (index < closestIndex) colors.livePositive.copy(alpha = 0.55f)
                                        else colors.cardBorder
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isBetweenAfter) {
                                    LivePulseDot(color = Color(0xFF38BDF8), sizeDp = 10)
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(bottom = if (isDest) 4.dp else 20.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = s.name,
                                color = when {
                                    isHere || isDest -> colors.textPrimary
                                    isPassed -> colors.textSecondary.copy(alpha = 0.55f)
                                    else -> colors.textSecondary
                                },
                                fontSize = if (isHere || isDest) 15.sp else 13.sp,
                                fontWeight = if (isHere || isDest) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (d != null && !isPassed) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (d >= 1000f) String.format(Locale.UK, "%.1f km", d / 1000f)
                                    else "${d.roundToInt()} m",
                                    color = if (isHere || isDest) colors.livePositive else colors.textSecondary.copy(alpha = 0.7f),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        if (isHere) {
                            Text(
                                text = "You are here",
                                color = colors.livePositive,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        } else if (isDest) {
                            Text(
                                text = "Your stop • 250 m alert active",
                                color = colors.livePositive,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        } else if (isBetweenAfter) {
                            Text(
                                text = "You are moving toward the next stop",
                                color = Color(0xFF38BDF8),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        // Bottom Stop Journey button
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = colors.cardSurface,
            border = BorderStroke(0.5.dp, colors.cardBorder)
        ) {
            Button(
                onClick = onStopJourney,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.cardElevated,
                    contentColor = colors.textPrimary
                ),
                border = BorderStroke(1.dp, colors.cardBorder)
            ) {
                Text(
                    text = "Stop Journey & Alert",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
