package com.buslivetimes.app.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.buslivetimes.app.data.GeoCoord
import com.buslivetimes.app.data.LiveBusMarker
import com.buslivetimes.app.data.RouteStop
import com.buslivetimes.app.data.UserGpsLocation
import com.buslivetimes.app.ui.theme.TransitTheme
import org.osmdroid.config.Configuration
import org.osmdroid.events.DelayedMapListener
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline

private val darkMapColorMatrix = ColorMatrix(
    floatArrayOf(
        -0.88f, 0f, 0f, 0f, 226f,
        0f, -0.84f, 0f, 0f, 224f,
        0f, 0f, -0.78f, 0f, 222f,
        0f, 0f, 0f, 1f, 0f
    )
)

@Composable
fun OsmTransitMapView(
    stops: List<RouteStop>,
    selectedStopId: String,
    userLocation: UserGpsLocation?,
    isDarkMode: Boolean,
    recenterTrigger: Int,
    cameraTarget: GeoCoord? = null,
    showLiveBuses: Boolean = false,
    showWalkingRoute: Boolean = false,
    closedStopIds: Set<String> = emptySet(),
    liveBusMarkers: List<LiveBusMarker> = emptyList(),
    routePolyline: List<GeoCoord> = emptyList(),
    onSelectStop: (String) -> Unit,
    onMapCenterChanged: (Double, Double, Double) -> Unit = { _, _, _ -> },
    onBusMarkerTapped: (String) -> Unit = {},
    onEmptyMapTapped: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isPreview = LocalInspectionMode.current
    val colors = TransitTheme.colors

    if (isPreview) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(colors.mapLand),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Live OpenStreetMap View",
                color = colors.textSecondary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
        }
        return
    }

    val context = LocalContext.current
    val mapView = remember {
        Configuration.getInstance().apply {
            userAgentValue = context.packageName
            load(context, context.getSharedPreferences("osmdroid", Context.MODE_PRIVATE))
        }
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            controller.setZoom(16.0)
            val selectedGeo = stops.firstOrNull { it.id == selectedStopId }?.let {
                GeoPoint(it.latitude, it.longitude)
            }
            val initial = selectedGeo
                ?: userLocation?.let { GeoPoint(it.latitude, it.longitude) }
                ?: GeoPoint(51.4712, 0.1652)
            controller.setCenter(initial)
        }
    }

    DisposableEffect(mapView) {
        val listener = DelayedMapListener(object : MapListener {
            override fun onScroll(event: ScrollEvent?): Boolean {
                val center = mapView.mapCenter
                onMapCenterChanged(center.latitude, center.longitude, mapView.zoomLevelDouble)
                return false
            }

            override fun onZoom(event: ZoomEvent?): Boolean {
                val center = mapView.mapCenter
                onMapCenterChanged(center.latitude, center.longitude, mapView.zoomLevelDouble)
                return false
            }
        }, 350L)
        mapView.addMapListener(listener)
        mapView.onResume()
        onDispose {
            mapView.removeMapListener(listener)
            mapView.onPause()
            mapView.onDetach()
        }
    }

    // ONLY recenter when recenterTrigger genuinely increments while this map is on screen
    // (e.g. Locate Me button), never on re-entering from another tab or detail screen!
    val lastHandledTrigger = remember { mutableIntStateOf(recenterTrigger) }
    LaunchedEffect(recenterTrigger) {
        if (recenterTrigger == lastHandledTrigger.intValue) return@LaunchedEffect
        lastHandledTrigger.intValue = recenterTrigger
        val target = cameraTarget?.let { GeoPoint(it.latitude, it.longitude) }
            ?: userLocation?.let { GeoPoint(it.latitude, it.longitude) }
            ?: return@LaunchedEffect
        val keepZoom = mapView.zoomLevelDouble.coerceAtLeast(15.8)
        mapView.controller.animateTo(target, keepZoom, 350L)
    }

    val stopIconCache = remember { mutableMapOf<String, BitmapDrawable>() }
    val userGpsIcon = remember { createUserGpsDrawable(context) }
    val lastOverlaySignature = remember { arrayOfNulls<String>(1) }

    AndroidView(
        factory = { mapView },
        modifier = modifier.fillMaxSize().clipToBounds(),
        update = { view ->
            val gpsKey = userLocation?.let { "%.4f,%.4f".format(it.latitude, it.longitude) }.orEmpty()
            val busKey = if (showLiveBuses) {
                liveBusMarkers.joinToString("|") {
                    "${it.id}:${"%.4f".format(it.latitude)}:${"%.4f".format(it.longitude)}:${it.etaMinutes}"
                }
            } else ""
            val stopKey = stops.joinToString(",") { it.id }
            val closedKey = closedStopIds.sorted().joinToString(",")
            val polyKey = if (showLiveBuses) "${routePolyline.size}" else "0"
            val walkKey = if (showWalkingRoute && userLocation != null) "W1" else "W0"
            val signature = "$isDarkMode|$selectedStopId|$stopKey|$closedKey|$gpsKey|$showLiveBuses|$walkKey|$polyKey|$busKey"

            // Skip rebuilding overlays & bitmaps if nothing visible on the map changed!
            if (lastOverlaySignature[0] == signature) return@AndroidView
            lastOverlaySignature[0] = signature

            view.overlayManager.tilesOverlay.setColorFilter(
                if (isDarkMode) ColorMatrixColorFilter(darkMapColorMatrix) else null
            )

            view.overlays.clear()

            // Empty-area tap receiver added first so stop/bus markers always take priority
            view.overlays.add(
                MapEventsOverlay(
                    object : MapEventsReceiver {
                        override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean {
                            onEmptyMapTapped()
                            return true
                        }
                        override fun longPressHelper(p: GeoPoint?): Boolean = false
                    }
                )
            )

            // Optional dotted walking line from user's GPS pin to selected stop
            val selectedStopObj = stops.firstOrNull { it.id == selectedStopId }
            if (showWalkingRoute && userLocation != null && selectedStopObj != null && selectedStopObj.distanceMeters in 20..2500) {
                val walkLine = Polyline(view).apply {
                    setPoints(
                        listOf(
                            GeoPoint(userLocation.latitude, userLocation.longitude),
                            GeoPoint(selectedStopObj.latitude, selectedStopObj.longitude)
                        )
                    )
                    outlinePaint.color = if (isDarkMode) {
                        AndroidColor.parseColor("#60A5FA")
                    } else {
                        AndroidColor.parseColor("#2563EB")
                    }
                    outlinePaint.alpha = 215
                    outlinePaint.strokeWidth = 6f
                    outlinePaint.strokeCap = Paint.Cap.ROUND
                    outlinePaint.pathEffect = DashPathEffect(floatArrayOf(14f, 14f), 0f)
                }
                view.overlays.add(walkLine)
            }

            // Optional real TfL route polyline overlay when live buses are enabled
            if (showLiveBuses && routePolyline.size >= 2) {
                val poly = Polyline(view).apply {
                    setPoints(routePolyline.map { GeoPoint(it.latitude, it.longitude) })
                    outlinePaint.color = if (isDarkMode) {
                        AndroidColor.parseColor("#34D399")
                    } else {
                        AndroidColor.parseColor("#2563EB")
                    }
                    outlinePaint.alpha = if (isDarkMode) 170 else 150
                    outlinePaint.strokeWidth = 8f
                }
                view.overlays.add(poly)
            }

            // Directional bus stop markers with stop letter inside (cached bitmaps)
            stops.forEach { stop ->
                val isSelected = stop.id == selectedStopId
                val isClosed = stop.id in closedStopIds
                val bearingBucket = stop.bearingDegrees?.let { (it / 15f).toInt() * 15 }
                val cacheKey = if (stop.isTrainStation) {
                    "T|$isSelected|$isDarkMode|$isClosed"
                } else {
                    "B|${stop.stopLetter.orEmpty()}|$bearingBucket|$isSelected|$isDarkMode|$isClosed"
                }
                val iconDrawable = stopIconCache.getOrPut(cacheKey) {
                    if (stop.isTrainStation) {
                        createTrainStationMarker(
                            context = context,
                            isSelected = isSelected,
                            isDarkMode = isDarkMode,
                            isClosed = isClosed
                        )
                    } else {
                        createDirectionalStopMarker(
                            context = context,
                            stopLetter = stop.stopLetter,
                            bearingDegrees = stop.bearingDegrees,
                            isSelected = isSelected,
                            isDarkMode = isDarkMode,
                            isClosed = isClosed
                        )
                    }
                }
                val marker = Marker(view).apply {
                    position = GeoPoint(stop.latitude, stop.longitude)
                    title = stop.name
                    snippet = "${stop.bay} • ${stop.distanceMeters} m"
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    icon = iconDrawable
                    setOnMarkerClickListener { _, _ ->
                        onSelectStop(stop.id)
                        // Preserve user's current zoom level when selecting a stop
                        view.controller.animateTo(position, view.zoomLevelDouble, 250L)
                        true
                    }
                }
                view.overlays.add(marker)
            }

            // Optional live approaching bus markers on the map
            if (showLiveBuses) {
                liveBusMarkers.forEach { bus ->
                    val busMarker = Marker(view).apply {
                        position = GeoPoint(bus.latitude, bus.longitude)
                        title = "Route ${bus.routeNumber} → ${bus.destination}"
                        snippet = "Est. ${bus.etaMinutes} min away"
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                        icon = createLiveBusMarkerDrawable(
                            context = context,
                            routeNumber = bus.routeNumber,
                            etaMinutes = bus.etaMinutes,
                            bearingDegrees = bus.bearingDegrees,
                            isDarkMode = isDarkMode
                        )
                        setOnMarkerClickListener { _, _ ->
                            onBusMarkerTapped(bus.id)
                            true
                        }
                    }
                    view.overlays.add(busMarker)
                }
            }

            // Real user GPS blue dot marker on top
            if (userLocation != null) {
                val gpsMarker = Marker(view).apply {
                    position = GeoPoint(userLocation.latitude, userLocation.longitude)
                    title = "You are here"
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    icon = userGpsIcon
                    setOnMarkerClickListener { _, _ -> true }
                }
                view.overlays.add(gpsMarker)
            }

            view.invalidate()
        }
    )
}

/**
 * Draws a circular bus stop badge with the stop letter (e.g. "H", "N", "A")
 * and a sharp directional arrow tip rotated to the bus compass heading.
 */
private fun createDirectionalStopMarker(
    context: Context,
    stopLetter: String?,
    bearingDegrees: Float?,
    isSelected: Boolean,
    isDarkMode: Boolean,
    isClosed: Boolean = false
): BitmapDrawable {
    val sizePx = if (isSelected) 112 else 88
    val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val center = sizePx / 2f
    val badgeRadius = if (isSelected) 27f else 21f

    val accentColor = when {
        isSelected && isDarkMode -> AndroidColor.parseColor("#34D399")
        isSelected -> AndroidColor.parseColor("#0D9488")
        isDarkMode -> AndroidColor.parseColor("#38BDF8")
        else -> AndroidColor.parseColor("#DC2626") // Classic TfL bus red in light mode!
    }
    val textColor = if (isSelected && isDarkMode) {
        AndroidColor.parseColor("#042218")
    } else {
        AndroidColor.WHITE
    }

    // Subtle selection halo
    if (isSelected) {
        val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            alpha = 65
        }
        canvas.drawCircle(center, center, badgeRadius + 14f, haloPaint)
    }

    // Directional arrow pointer showing bus travel heading (0° = North / up)
    if (bearingDegrees != null) {
        canvas.save()
        canvas.rotate(bearingDegrees, center, center)
        val tipY = center - badgeRadius - (if (isSelected) 20f else 16f)
        val baseY = center - badgeRadius + 5f
        val halfW = if (isSelected) 12f else 9.5f

        val arrowBorderPath = Path().apply {
            moveTo(center, tipY - 3f)
            lineTo(center - halfW - 3f, baseY)
            lineTo(center + halfW + 3f, baseY)
            close()
        }
        val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isClosed) AndroidColor.parseColor("#EF4444") else AndroidColor.WHITE
            style = Paint.Style.FILL
        }
        canvas.drawPath(arrowBorderPath, whitePaint)

        val arrowPath = Path().apply {
            moveTo(center, tipY)
            lineTo(center - halfW, baseY)
            lineTo(center + halfW, baseY)
            close()
        }
        val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            style = Paint.Style.FILL
        }
        canvas.drawPath(arrowPath, arrowPaint)
        canvas.restore()
    }

    // Crisp outer ring (red when stop is closed)
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (isClosed) AndroidColor.parseColor("#EF4444") else AndroidColor.WHITE
        style = Paint.Style.FILL
    }
    canvas.drawCircle(center, center, badgeRadius + 4f, borderPaint)

    // Colored stop circle
    val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accentColor
        style = Paint.Style.FILL
    }
    canvas.drawCircle(center, center, badgeRadius, circlePaint)

    // Stop letter label centered inside the pin
    val label = stopLetter?.take(3)?.uppercase().orEmpty()
    if (label.isNotEmpty()) {
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = when {
                label.length == 1 && isSelected -> 28f
                label.length == 1 -> 22f
                label.length == 2 && isSelected -> 21f
                label.length == 2 -> 17f
                isSelected -> 16f
                else -> 13f
            }
        }
        val textY = center - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(label, center, textY, textPaint)
    } else {
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = textColor }
        canvas.drawCircle(center, center, if (isSelected) 6f else 4.5f, dotPaint)
    }

    return BitmapDrawable(context.resources, bitmap)
}

private fun createTrainStationMarker(
    context: Context,
    isSelected: Boolean,
    isDarkMode: Boolean,
    isClosed: Boolean = false
): BitmapDrawable {
    val sizePx = if (isSelected) 96 else 74
    val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val center = sizePx / 2f
    val half = if (isSelected) 27f else 21f

    val accentColor = when {
        isSelected && isDarkMode -> AndroidColor.parseColor("#A78BFA")
        isSelected -> AndroidColor.parseColor("#4F46E5")
        isDarkMode -> AndroidColor.parseColor("#6366F1")
        else -> AndroidColor.parseColor("#4338CA")
    }
    val fgColor = if (isSelected && isDarkMode) {
        AndroidColor.parseColor("#0F172A")
    } else {
        AndroidColor.WHITE
    }

    if (isSelected) {
        val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            alpha = 70
        }
        canvas.drawRoundRect(
            center - half - 10f, center - half - 10f,
            center + half + 10f, center + half + 10f,
            20f, 20f, haloPaint
        )
    }

    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (isClosed) AndroidColor.parseColor("#EF4444") else AndroidColor.WHITE
    }
    canvas.drawRoundRect(
        center - half - 4f, center - half - 4f,
        center + half + 4f, center + half + 4f,
        16f, 16f, borderPaint
    )

    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor }
    canvas.drawRoundRect(
        center - half, center - half,
        center + half, center + half,
        12f, 12f, bgPaint
    )

    // Draw a crisp front-view train silhouette (much easier to spot than a bare "T")
    val s = if (isSelected) 1.2f else 0.96f
    val fgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fgColor }
    val cutoutPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor }
    val railPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = fgColor
        strokeWidth = 2.6f * s
        strokeCap = Paint.Cap.ROUND
    }

    // Train body
    val bodyLeft = center - 9.5f * s
    val bodyRight = center + 9.5f * s
    val bodyTop = center - 11.5f * s
    val bodyBottom = center + 7.5f * s
    canvas.drawRoundRect(bodyLeft, bodyTop, bodyRight, bodyBottom, 4.2f * s, 4.2f * s, fgPaint)

    // Wide cab windshield cutout
    canvas.drawRoundRect(
        center - 6.8f * s, center - 7.8f * s,
        center + 6.8f * s, center - 0.8f * s,
        2.0f * s, 2.0f * s, cutoutPaint
    )

    // Twin headlights (cutout circles)
    canvas.drawCircle(center - 4.8f * s, center + 3.6f * s, 1.9f * s, cutoutPaint)
    canvas.drawCircle(center + 4.8f * s, center + 3.6f * s, 1.9f * s, cutoutPaint)

    // Angled tracks underneath
    canvas.drawLine(center - 5.5f * s, center + 9.5f * s, center - 9.0f * s, center + 13.0f * s, railPaint)
    canvas.drawLine(center + 5.5f * s, center + 9.5f * s, center + 9.0f * s, center + 13.0f * s, railPaint)

    return BitmapDrawable(context.resources, bitmap)
}

private fun createLiveBusMarkerDrawable(
    context: Context,
    routeNumber: String,
    etaMinutes: Int,
    bearingDegrees: Float,
    isDarkMode: Boolean
): BitmapDrawable {
    val sizePx = 220
    val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val cx = sizePx / 2f
    val cy = sizePx / 2f

    val pillColor = if (isDarkMode) {
        AndroidColor.parseColor("#34D399")
    } else {
        AndroidColor.parseColor("#1D4ED8")
    }
    val textColor = if (isDarkMode) {
        AndroidColor.parseColor("#042218")
    } else {
        AndroidColor.WHITE
    }

    // Rotate and draw crisp directional arrow pointer OUTSIDE the pill box
    canvas.save()
    canvas.rotate(bearingDegrees, cx, cy)
    val tipY = cy - 78f
    val baseY = cy - 42f
    val halfW = 14f
    val whiteArrow = Path().apply {
        moveTo(cx, tipY - 4f)
        lineTo(cx - halfW - 4f, baseY)
        lineTo(cx + halfW + 4f, baseY)
        close()
    }
    val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        style = Paint.Style.FILL
    }
    canvas.drawPath(whiteArrow, whitePaint)

    val coloredArrow = Path().apply {
        moveTo(cx, tipY)
        lineTo(cx - halfW, baseY)
        lineTo(cx + halfW, baseY)
        close()
    }
    val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = pillColor
        style = Paint.Style.FILL
    }
    canvas.drawPath(coloredArrow, arrowPaint)
    canvas.restore()

    // Pill box dimensions centered in canvas
    val pillW = 142f
    val pillH = 54f
    val left = cx - pillW / 2f
    val top = cy - pillH / 2f
    val right = cx + pillW / 2f
    val bottom = cy + pillH / 2f

    // Soft glow behind the live bus badge
    val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = pillColor
        alpha = 65
    }
    canvas.drawRoundRect(left - 6f, top - 6f, right + 6f, bottom + 6f, 32f, 32f, glowPaint)

    // Crisp white border
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AndroidColor.WHITE }
    canvas.drawRoundRect(left, top, right, bottom, 27f, 27f, borderPaint)

    // Core route badge pill
    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pillColor }
    canvas.drawRoundRect(left + 4f, top + 4f, right - 4f, bottom - 4f, 23f, 23f, bgPaint)

    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = textColor
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textSize = 23f
    }
    val label = if (etaMinutes <= 0) "$routeNumber • DUE" else "$routeNumber • ${etaMinutes}m"
    val textY = cy - (textPaint.descent() + textPaint.ascent()) / 2f
    canvas.drawText(label, cx, textY, textPaint)

    return BitmapDrawable(context.resources, bitmap)
}

private fun createUserGpsDrawable(context: Context): BitmapDrawable {
    val sizePx = 68
    val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val center = sizePx / 2f

    val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.parseColor("#2563EB")
        alpha = 55
    }
    canvas.drawCircle(center, center, 30f, haloPaint)

    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
    }
    canvas.drawCircle(center, center, 16f, borderPaint)

    val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.parseColor("#2563EB")
    }
    canvas.drawCircle(center, center, 11f, corePaint)

    return BitmapDrawable(context.resources, bitmap)
}
