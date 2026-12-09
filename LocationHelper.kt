package my.edu.um.rainready.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.math.roundToInt

data class RoundedLocation(
    val lat: Double,
    val lng: Double
)

object LocationHelper {

    fun hasLocationPermission(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    /**
     * Rounds coordinates to ~20 m (0.0002 deg) for privacy (PLAN Sec 6.4 & DATA_LAYOUT.md).
     */
    fun roundTo20m(lat: Double, lng: Double): RoundedLocation {
        val rLat = (lat * 5000.0).roundToInt() / 5000.0
        val rLng = (lng * 5000.0).roundToInt() / 5000.0
        return RoundedLocation(rLat, rLng)
    }

    /**
     * Obtains device location ONCE using Android's built-in LocationManager
     * (no extra Play Services dependency required).
     */
    @SuppressLint("MissingPermission")
    suspend fun getLocationOnce(context: Context): Result<RoundedLocation> {
        if (!hasLocationPermission(context)) {
            return Result.failure(SecurityException("Location permission not granted."))
        }
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return Result.failure(IllegalStateException("LocationManager unavailable."))

        val provider = when {
            lm.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            else -> return Result.failure(IllegalStateException("Please turn on GPS / Location Services."))
        }

        return suspendCancellableCoroutine { cont ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val signal = CancellationSignal()
                cont.invokeOnCancellation { signal.cancel() }
                lm.getCurrentLocation(
                    provider,
                    signal,
                    context.mainExecutor
                ) { location: Location? ->
                    if (location != null) {
                        cont.resume(Result.success(roundTo20m(location.latitude, location.longitude)))
                    } else {
                        val last = lm.getLastKnownLocation(provider)
                        if (last != null) {
                            cont.resume(Result.success(roundTo20m(last.latitude, last.longitude)))
                        } else {
                            cont.resume(Result.failure(IllegalStateException("Could not obtain GPS fix. Try again outdoors.")))
                        }
                    }
                }
            } else {
                val last = lm.getLastKnownLocation(provider)
                if (last != null) {
                    cont.resume(Result.success(roundTo20m(last.latitude, last.longitude)))
                } else {
                    val listener = object : LocationListener {
                        override fun onLocationChanged(location: Location) {
                            lm.removeUpdates(this)
                            if (cont.isActive) {
                                cont.resume(Result.success(roundTo20m(location.latitude, location.longitude)))
                            }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onStatusChanged(p: String?, s: Int, e: Bundle?) {}
                        override fun onProviderEnabled(p: String) {}
                        override fun onProviderDisabled(p: String) {}
                    }
                    @Suppress("DEPRECATION")
                    lm.requestSingleUpdate(provider, listener, context.mainLooper)
                    cont.invokeOnCancellation { lm.removeUpdates(listener) }
                }
            }
        }
    }
}
