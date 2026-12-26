package com.lite.shower.session

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class LocationFix(
    val lat: Double,
    val lng: Double,
    val accuracyMeters: Float,
    val timestampMs: Long
) {
    val coordinateForDisplay: String
        get() = String.format(Locale.US, "%.5f, %.5f", lat, lng)
}

sealed class LocationOutcome {
    data class Success(val fix: LocationFix) : LocationOutcome()
    data object PermissionDenied : LocationOutcome()
    data object LocationDisabled : LocationOutcome()
    data class Timeout(val message: String = "定位超时（15s 未获取到现场位置），请靠近窗户或到室外后重试") : LocationOutcome()
    data class Failure(val message: String) : LocationOutcome()
}

data class RawLocation(
    val lat: Double,
    val lng: Double,
    val accuracyMeters: Float,
    val elapsedRealtimeMs: Long
)

interface LocationGateway {
    fun hasLocationPermission(): Boolean
    fun isLocationEnabled(): Boolean
    fun lastKnownFixes(): List<RawLocation>
    suspend fun requestSingleLocation(): RawLocation
}

class LocationTracker(
    private val gateway: LocationGateway,
    private val elapsedRealtimeProvider: () -> Long,
    private val timeoutMs: Long = SINGLE_FIX_TIMEOUT_MS
) {
    companion object {
        const val MAX_ACCURACY_METERS = 100f
        const val MAX_CACHE_AGE_MS = 60_000L
        const val SINGLE_FIX_TIMEOUT_MS = 15_000L

        fun isValidChinaCoordinate(lat: Double, lng: Double): Boolean {
            return lat in 18.0..54.0 && lng in 73.0..136.0
        }

        fun formatFiveDecimals(value: Double): String = String.format(Locale.US, "%.5f", value)
    }

    fun isAcceptableCache(fix: RawLocation): Boolean {
        val age = elapsedRealtimeProvider() - fix.elapsedRealtimeMs
        return fix.accuracyMeters in 0f..MAX_ACCURACY_METERS &&
            age in 0L..MAX_CACHE_AGE_MS &&
            isValidChinaCoordinate(fix.lat, fix.lng)
    }

    suspend fun getCurrentLocation(): LocationOutcome {
        if (!gateway.hasLocationPermission()) return LocationOutcome.PermissionDenied
        if (!gateway.isLocationEnabled()) return LocationOutcome.LocationDisabled

        val cached = gateway.lastKnownFixes()
            .filter { isAcceptableCache(it) }
            .maxByOrNull { it.elapsedRealtimeMs }
        if (cached != null) return LocationOutcome.Success(cached.toFix())

        return try {
            val raw = withTimeout(timeoutMs) {
                gateway.requestSingleLocation()
            }
            when {
                raw.accuracyMeters !in 0f..MAX_ACCURACY_METERS ->
                    LocationOutcome.Failure("定位精度过低（${raw.accuracyMeters.toInt()}m），请靠近窗户或到室外后重新获取定位")
                !isValidChinaCoordinate(raw.lat, raw.lng) ->
                    LocationOutcome.Failure("定位坐标超出有效范围，请靠近设备后重新获取定位")
                else -> LocationOutcome.Success(raw.toFix())
            }
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            LocationOutcome.Timeout()
        } catch (e: SecurityException) {
            LocationOutcome.PermissionDenied
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            LocationOutcome.Failure(e.message ?: "定位失败")
        }
    }

    private fun RawLocation.toFix() = LocationFix(lat, lng, accuracyMeters, timestampMs())
    private fun RawLocation.timestampMs(): Long = elapsedRealtimeProvider()

}

@Suppress("MissingPermission")
class AndroidLocationGateway(private val context: android.content.Context) : LocationGateway {
    private val locationManager = context.getSystemService(android.content.Context.LOCATION_SERVICE) as android.location.LocationManager

    override fun hasLocationPermission(): Boolean {
        val fine = androidx.core.content.ContextCompat.checkSelfPermission(
            context, android.Manifest.permission.ACCESS_FINE_LOCATION
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        val coarse = androidx.core.content.ContextCompat.checkSelfPermission(
            context, android.Manifest.permission.ACCESS_COARSE_LOCATION
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    override fun isLocationEnabled(): Boolean {
        return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            locationManager.isLocationEnabled
        } else {
            locationManager.isProviderEnabled(android.location.LocationManager.GPS_PROVIDER) ||
                locationManager.isProviderEnabled(android.location.LocationManager.NETWORK_PROVIDER)
        }
    }

    override fun lastKnownFixes(): List<RawLocation> {
        val nowElapsed = android.os.SystemClock.elapsedRealtime()
        val providers = listOf(
            android.location.LocationManager.GPS_PROVIDER,
            android.location.LocationManager.NETWORK_PROVIDER,
            android.location.LocationManager.PASSIVE_PROVIDER
        )
        val result = mutableListOf<RawLocation>()
        for (p in providers) {
            try {
                val loc = locationManager.getLastKnownLocation(p) ?: continue
                val ageMs = (nowElapsed - loc.elapsedRealtimeNanos / 1_000_000L).coerceAtLeast(0L)
                result.add(RawLocation(loc.latitude, loc.longitude, loc.accuracy, nowElapsed - ageMs))
            } catch (_: SecurityException) {
                return emptyList()
            }
        }
        return result
    }

    override suspend fun requestSingleLocation(): RawLocation = suspendCancellableCoroutine { cont ->
        val providers = listOf(
            android.location.LocationManager.GPS_PROVIDER,
            android.location.LocationManager.NETWORK_PROVIDER
        ).filter { runCatching { locationManager.isProviderEnabled(it) }.getOrDefault(false) }
        if (providers.isEmpty()) {
            cont.resumeWithException(IllegalStateException("系统未启用可用的定位 provider"))
            return@suspendCancellableCoroutine
        }
        val completed = AtomicBoolean(false)
        val listener = object : android.location.LocationListener {
            override fun onLocationChanged(location: android.location.Location) {
                if (completed.compareAndSet(false, true)) {
                    providers.forEach { p -> runCatching { locationManager.removeUpdates(this) } }
                    cont.resume(
                        RawLocation(
                            location.latitude,
                            location.longitude,
                            location.accuracy,
                            android.os.SystemClock.elapsedRealtime()
                        )
                    )
                }
            }

            override fun onProviderDisabled(provider: String) {}
            override fun onProviderEnabled(provider: String) {}
        }
        cont.invokeOnCancellation {
            if (completed.compareAndSet(false, true)) {
                providers.forEach { p -> runCatching { locationManager.removeUpdates(listener) } }
            }
        }
        try {
            for (p in providers) {
                locationManager.requestLocationUpdates(p, 1000L, 0f, listener, android.os.Looper.getMainLooper())
            }
        } catch (e: SecurityException) {
            providers.forEach { p -> runCatching { locationManager.removeUpdates(listener) } }
            completed.set(true)
            cont.resumeWithException(e)
        } catch (e: Exception) {
            providers.forEach { p -> runCatching { locationManager.removeUpdates(listener) } }
            completed.set(true)
            cont.resumeWithException(e)
        }
    }
}
