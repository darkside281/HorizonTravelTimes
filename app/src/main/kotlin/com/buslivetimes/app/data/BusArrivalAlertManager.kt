package com.buslivetimes.app.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.buslivetimes.app.MainActivity
import com.buslivetimes.app.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class ActiveBusAlert(
    val arrivalId: String,
    val routeNumber: String,
    val stopName: String,
    val targetMinutes: Int
)

data class ActiveStopProximityAlert(
    val stopId: String,
    val stopName: String,
    val routeNumber: String,
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Float = 250f
)

object BusArrivalAlertManager {
    private const val CHANNEL_ID = "horizon_bus_alerts"
    private const val NOTIFICATION_ID = 7001
    private const val PROXIMITY_NOTIFICATION_ID = 7002
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeJob: Job? = null
    private var proximityListener: LocationListener? = null
    private var proximityManager: LocationManager? = null
    var activeAlert: ActiveBusAlert? = null
        private set
    var activeStopAlert: ActiveStopProximityAlert? = null
        private set

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (mgr.getNotificationChannel(CHANNEL_ID) == null) {
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    "Bus Arrival Alerts",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Notifies you when your tracked bus is X minutes away."
                }
                mgr.createNotificationChannel(ch)
            }
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else true
    }

    fun scheduleAlert(
        context: Context,
        arrival: BusArrival,
        targetMinutes: Int
    ) {
        val appCtx = context.applicationContext
        ensureChannel(appCtx)
        activeJob?.cancel()
        activeAlert = ActiveBusAlert(
            arrivalId = arrival.id,
            routeNumber = arrival.routeNumber,
            stopName = arrival.stopName,
            targetMinutes = targetMinutes
        )

        val waitMillis = ((arrival.etaSeconds - targetMinutes * 60).coerceAtLeast(1)) * 1000L
        activeJob = scope.launch {
            delay(waitMillis)
            showNotification(
                context = appCtx,
                title = "Route ${arrival.routeNumber} is ${if (targetMinutes <= 1) "nearly here" else "$targetMinutes min away"}",
                body = "To ${arrival.destination} • ${arrival.stopName}"
            )
            activeAlert = null
        }
    }

    fun cancelAlert() {
        activeJob?.cancel()
        activeJob = null
        activeAlert = null
    }

    fun scheduleStopProximityAlert(
        context: Context,
        stop: OrderedRouteStop,
        routeNumber: String,
        radiusMeters: Float = 250f
    ): Boolean {
        val appCtx = context.applicationContext
        if (stop.latitude == 0.0 && stop.longitude == 0.0) return false
        val hasFine = ContextCompat.checkSelfPermission(
            appCtx,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(
            appCtx,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasFine && !hasCoarse) return false

        cancelStopProximityAlert()
        ensureChannel(appCtx)

        val locMgr = appCtx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        var gpsEnabledForApproach = false
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                val distOut = FloatArray(1)
                Location.distanceBetween(
                    location.latitude,
                    location.longitude,
                    stop.latitude,
                    stop.longitude,
                    distOut
                )
                val distMeters = distOut[0]
                if (distMeters <= radiusMeters) {
                    showNotification(
                        context = appCtx,
                        title = "Approaching ${stop.name}",
                        body = "About ${distMeters.toInt()} m away • Get ready to get off Route $routeNumber",
                        notificationId = PROXIMITY_NOTIFICATION_ID
                    )
                    cancelStopProximityAlert()
                } else if (distMeters <= 800f && !gpsEnabledForApproach && hasFine) {
                    // Promote to high-accuracy GPS only when within 800 m of target stop
                    runCatching {
                        if (locMgr.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                            locMgr.requestLocationUpdates(
                                LocationManager.GPS_PROVIDER,
                                10_000L,
                                35f,
                                this,
                                Looper.getMainLooper()
                            )
                            gpsEnabledForApproach = true
                        }
                    }
                }
            }
        }

        val registered = runCatching {
            var anyProvider = false
            // Start with low-power network provider when far away; fall back to GPS immediately if unavailable
            val lastLoc = runCatching {
                locMgr.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                    ?: locMgr.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            }.getOrNull()
            val alreadyClose = lastLoc?.let {
                val d = FloatArray(1)
                Location.distanceBetween(it.latitude, it.longitude, stop.latitude, stop.longitude, d)
                d[0] <= 800f
            } ?: false

            if (locMgr.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                locMgr.requestLocationUpdates(
                    LocationManager.NETWORK_PROVIDER,
                    15_000L,
                    80f,
                    listener,
                    Looper.getMainLooper()
                )
                anyProvider = true
            }
            if (locMgr.isProviderEnabled(LocationManager.GPS_PROVIDER) && (!anyProvider || alreadyClose)) {
                locMgr.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    10_000L,
                    35f,
                    listener,
                    Looper.getMainLooper()
                )
                gpsEnabledForApproach = true
                anyProvider = true
            }
            anyProvider
        }.getOrDefault(false)

        if (!registered) return false
        proximityManager = locMgr
        proximityListener = listener
        activeStopAlert = ActiveStopProximityAlert(
            stopId = stop.naptanId,
            stopName = stop.name,
            routeNumber = routeNumber,
            latitude = stop.latitude,
            longitude = stop.longitude,
            radiusMeters = radiusMeters
        )
        return true
    }

    fun cancelStopProximityAlert() {
        val listener = proximityListener
        val mgr = proximityManager
        if (listener != null && mgr != null) {
            runCatching { mgr.removeUpdates(listener) }
        }
        proximityListener = null
        proximityManager = null
        activeStopAlert = null
    }

    fun sendTestAlert(context: Context): Boolean {
        val appCtx = context.applicationContext
        ensureChannel(appCtx)
        if (!hasNotificationPermission(appCtx)) return false
        showNotification(
            context = appCtx,
            title = "Horizon Travel Times — Alerts Active",
            body = "Arrival and get-off reminders are working on this device.",
            notificationId = 7003
        )
        return true
    }

    private fun showNotification(
        context: Context,
        title: String,
        body: String,
        notificationId: Int = NOTIFICATION_ID
    ) {
        if (!hasNotificationPermission(context)) return
        val openIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        }
    }
}
