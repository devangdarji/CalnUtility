package com.calnutility.app.features.sensors

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.GnssStatus
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.location.OnNmeaMessageListener
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

enum class GnssConstellation(val label: String, val shortCode: String, val colorHex: Long) {
    GPS("GPS", "US", 0xFF4CAF50),
    GLONASS("GLONASS", "RU", 0xFF29B6F6),
    GALILEO("Galileo", "EU", 0xFFAB47BC),
    BEIDOU("BeiDou", "CN", 0xFFFF7043),
    QZSS("QZSS", "JP", 0xFFFFCA28),
    IRNSS("NavIC", "IN", 0xFF26A69A),
    SBAS("SBAS", "SB", 0xFF78909C),
    UNKNOWN("Other", "?", 0xFF90A4AE)
}

data class GnssSatelliteInfo(
    val svid: Int,
    val constellation: GnssConstellation,
    val cn0DbHz: Float,
    val elevationDeg: Float,
    val azimuthDeg: Float,
    val usedInFix: Boolean,
    val hasEphemeris: Boolean,
    val hasAlmanac: Boolean,
    val bandLabel: String
)

data class GnssMonitorState(
    val isTracking: Boolean = false,
    val hasPermission: Boolean = false,
    val isGpsProviderEnabled: Boolean = false,
    val hasFix: Boolean = false,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val altitudeMeters: Double? = null,
    val mslAltitudeMeters: Double? = null,
    val accuracyMeters: Float? = null,
    val speedMps: Float? = null,
    val bearingDeg: Float? = null,
    val lastFixMillis: Long? = null,
    val ttffSeconds: Float? = null,
    val satellitesInView: Int = 0,
    val satellitesUsedInFix: Int = 0,
    val avgCn0DbHz: Float = 0f,
    val maxCn0DbHz: Float = 0f,
    val satellites: List<GnssSatelliteInfo> = emptyList(),
    val constellationCounts: Map<GnssConstellation, Pair<Int, Int>> = emptyMap(),
    val errorMessage: String? = null
)

fun hasLocationPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED

private fun mapConstellation(type: Int): GnssConstellation = when (type) {
    GnssStatus.CONSTELLATION_GPS -> GnssConstellation.GPS
    GnssStatus.CONSTELLATION_GLONASS -> GnssConstellation.GLONASS
    GnssStatus.CONSTELLATION_GALILEO -> GnssConstellation.GALILEO
    GnssStatus.CONSTELLATION_BEIDOU -> GnssConstellation.BEIDOU
    GnssStatus.CONSTELLATION_QZSS -> GnssConstellation.QZSS
    GnssStatus.CONSTELLATION_SBAS -> GnssConstellation.SBAS
    GnssStatus.CONSTELLATION_IRNSS -> GnssConstellation.IRNSS
    else -> GnssConstellation.UNKNOWN
}

private fun classifyBand(constellation: GnssConstellation, freqHz: Float): String {
    if (freqHz <= 0f) return "—"
    val mhz = freqHz / 1_000_000f
    return when {
        mhz in 1160f..1200f -> if (constellation == GnssConstellation.IRNSS) "L5" else "L5/E5a"
        mhz in 1200f..1260f -> "L2/E5b"
        mhz in 1555f..1615f -> "L1/E1"
        else -> String.format(java.util.Locale.US, "%.0f MHz", mhz)
    }
}

/**
 * Extracts Mean Sea Level (orthometric) altitude in meters from NMEA 0183 GGA
 * sentences ($GPGGA, $GNGGA, etc.) with checksum verification and fix-quality > 0.
 */
internal fun parseGgaMslAltitude(sentence: String): Double? {
    val trimmed = sentence.trim()
    if (!trimmed.startsWith("$")) return null
    val starIdx = trimmed.indexOf('*')
    val body = if (starIdx > 1) {
        val hexChecksum = trimmed.substring(starIdx + 1).trim()
        val expected = hexChecksum.take(2).toIntOrNull(16) ?: return null
        val payload = trimmed.substring(1, starIdx)
        var xor = 0
        for (ch in payload) {
            xor = xor xor ch.code
        }
        if (xor != expected) return null
        payload
    } else {
        trimmed.substring(1)
    }

    val parts = body.split(',')
    if (parts.size < 11) return null
    if (!parts[0].endsWith("GGA")) return null
    val fixQuality = parts[6].toIntOrNull() ?: return null
    if (fixQuality <= 0) return null
    if (!parts[10].equals("M", ignoreCase = true)) return null
    return parts[9].toDoubleOrNull()
}

/**
 * Pure AOSP LocationManager + GnssStatus.Callback monitor.
 * Registers GPS updates only while active tab & lifecycle RESUMED.
 */
@Composable
fun rememberGnssMonitorState(
    active: Boolean,
    enabled: Boolean
): State<GnssMonitorState> {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val state = remember {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val gpsEnabled = runCatching { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false)
        mutableStateOf(
            GnssMonitorState(
                hasPermission = hasLocationPermission(context),
                isGpsProviderEnabled = gpsEnabled
            )
        )
    }

    @SuppressLint("MissingPermission")
    DisposableEffect(context, lifecycleOwner, active, enabled) {
        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val granted = hasLocationPermission(context)
        val gpsEnabled = runCatching {
            locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)
        }.getOrDefault(false)

        if (!active || !enabled || !granted) {
            state.value = state.value.copy(
                isTracking = false,
                hasPermission = granted,
                isGpsProviderEnabled = gpsEnabled,
                errorMessage = if (!granted && active && enabled) "Fine Location permission needed for GNSS data" else null
            )
            return@DisposableEffect onDispose {}
        }

        var isRegistered = false
        var startedElapsedMs = 0L

        val gnssCallback = object : GnssStatus.Callback() {
            override fun onFirstFix(ttffMillis: Int) {
                state.value = state.value.copy(
                    ttffSeconds = ttffMillis / 1000f
                )
            }

            override fun onSatelliteStatusChanged(status: GnssStatus) {
                val count = status.satelliteCount
                val list = ArrayList<GnssSatelliteInfo>(count)
                val counts = LinkedHashMap<GnssConstellation, Pair<Int, Int>>()
                var usedCount = 0
                var cn0Sum = 0f
                var cn0Count = 0
                var maxCn0 = 0f

                for (i in 0 until count) {
                    val c = mapConstellation(status.getConstellationType(i))
                    val cn0 = status.getCn0DbHz(i)
                    val elev = status.getElevationDegrees(i)
                    val azim = status.getAzimuthDegrees(i)
                    val used = status.usedInFix(i)
                    val freq = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && status.hasCarrierFrequencyHz(i)) {
                        status.getCarrierFrequencyHz(i)
                    } else 0f

                    if (used) usedCount++
                    if (cn0 > 0f) {
                        cn0Sum += cn0
                        cn0Count++
                        if (cn0 > maxCn0) maxCn0 = cn0
                    }

                    val prev = counts[c] ?: (0 to 0)
                    counts[c] = (prev.first + if (used) 1 else 0) to (prev.second + 1)

                    list.add(
                        GnssSatelliteInfo(
                            svid = status.getSvid(i),
                            constellation = c,
                            cn0DbHz = cn0,
                            elevationDeg = elev,
                            azimuthDeg = azim,
                            usedInFix = used,
                            hasEphemeris = status.hasEphemerisData(i),
                            hasAlmanac = status.hasAlmanacData(i),
                            bandLabel = classifyBand(c, freq)
                        )
                    )
                }

                list.sortWith(compareByDescending<GnssSatelliteInfo> { it.usedInFix }.thenByDescending { it.cn0DbHz })

                state.value = state.value.copy(
                    satellitesInView = count,
                    satellitesUsedInFix = usedCount,
                    avgCn0DbHz = if (cn0Count > 0) cn0Sum / cn0Count else 0f,
                    maxCn0DbHz = maxCn0,
                    satellites = list,
                    constellationCounts = counts
                )
            }
        }

        val locationListener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                val ttff = state.value.ttffSeconds
                    ?: ((SystemClock.elapsedRealtime() - startedElapsedMs) / 1000f).coerceAtLeast(0.1f)
                state.value = state.value.copy(
                    hasFix = true,
                    latitude = location.latitude,
                    longitude = location.longitude,
                    altitudeMeters = if (location.hasAltitude()) location.altitude else null,
                    accuracyMeters = if (location.hasAccuracy()) location.accuracy else null,
                    speedMps = if (location.hasSpeed()) location.speed else null,
                    bearingDeg = if (location.hasBearing()) location.bearing else null,
                    lastFixMillis = System.currentTimeMillis(),
                    ttffSeconds = ttff,
                    isGpsProviderEnabled = true,
                    errorMessage = null
                )
            }

            override fun onProviderEnabled(provider: String) {
                if (provider == LocationManager.GPS_PROVIDER) {
                    state.value = state.value.copy(isGpsProviderEnabled = true)
                }
            }

            override fun onProviderDisabled(provider: String) {
                if (provider == LocationManager.GPS_PROVIDER) {
                    state.value = state.value.copy(isGpsProviderEnabled = false)
                }
            }

            @Deprecated("Deprecated in API 29")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        }

        val nmeaListener = OnNmeaMessageListener { message, _ ->
            parseGgaMslAltitude(message)?.let { msl ->
                state.value = state.value.copy(mslAltitudeMeters = msl)
            }
        }

        fun register() {
            if (isRegistered) return
            val hasGps = runCatching {
                locationManager.allProviders.contains(LocationManager.GPS_PROVIDER)
            }.getOrDefault(false)
            if (!hasGps) {
                state.value = state.value.copy(
                    isTracking = false,
                    errorMessage = "Device does not expose GPS hardware provider"
                )
                return
            }

            startedElapsedMs = SystemClock.elapsedRealtime()
            val providerEnabled = runCatching {
                locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)
            }.getOrDefault(false)

            runCatching {
                locationManager.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    1000L,
                    0f,
                    locationListener,
                    Looper.getMainLooper()
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    locationManager.registerGnssStatusCallback(
                        ContextCompat.getMainExecutor(context),
                        gnssCallback
                    )
                    locationManager.addNmeaListener(
                        ContextCompat.getMainExecutor(context),
                        nmeaListener
                    )
                } else {
                    @Suppress("DEPRECATION")
                    locationManager.registerGnssStatusCallback(
                        gnssCallback,
                        Handler(Looper.getMainLooper())
                    )
                    @Suppress("DEPRECATION")
                    locationManager.addNmeaListener(
                        nmeaListener,
                        Handler(Looper.getMainLooper())
                    )
                }
                isRegistered = true
                state.value = state.value.copy(
                    isTracking = true,
                    hasPermission = true,
                    isGpsProviderEnabled = providerEnabled,
                    errorMessage = if (!providerEnabled) "Turn on Location / GPS in Quick Settings to lock satellites" else null
                )
            }.onFailure { err ->
                state.value = state.value.copy(
                    isTracking = false,
                    errorMessage = err.message ?: "Unable to start GNSS tracking"
                )
            }
        }

        fun unregister() {
            if (!isRegistered) return
            runCatching { locationManager.removeUpdates(locationListener) }
            runCatching { locationManager.unregisterGnssStatusCallback(gnssCallback) }
            runCatching { locationManager.removeNmeaListener(nmeaListener) }
            isRegistered = false
            state.value = state.value.copy(isTracking = false)
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> register()
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> unregister()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            register()
        }

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            unregister()
        }
    }

    return state
}
