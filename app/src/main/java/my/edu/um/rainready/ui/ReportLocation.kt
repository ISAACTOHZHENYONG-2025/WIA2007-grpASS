package my.edu.um.rainready.ui

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import android.os.SystemClock
import androidx.core.location.LocationListenerCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.location.LocationRequestCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import my.edu.um.rainready.R
import my.edu.um.rainready.data.ReportRepository
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.MultiPolygon
import org.maplibre.geojson.Point
import org.maplibre.geojson.Polygon
import kotlin.coroutines.resume
import kotlin.math.cos
import kotlin.math.hypot

internal data class ReportLocation(val zoneId: String, val latitude: Double, val longitude: Double)

internal suspend fun currentReportLocation(
    context: Context,
    repository: ReportRepository,
): ReportLocation {
    val manager = context.getSystemService(LocationManager::class.java)
    check(manager != null && manager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
        context.getString(R.string.report_err_location_off)
    }
    val location = withTimeoutOrNull(15_000) { newGpsFix(manager) }
        ?: error(context.getString(R.string.report_err_location_timeout))
    val latitude = location.latitude
    val longitude = location.longitude
    check(repository.isInsideUm(latitude, longitude)) {
        context.getString(R.string.report_err_outside_um)
    }
    val zoneId = withContext(Dispatchers.IO) {
        val zones = context.assets.open("zones.geojson").bufferedReader().use { it.readText() }
        campusZoneAt(zones, Point.fromLngLat(longitude, latitude))
    } ?: error(context.getString(R.string.report_err_outside_zones))
    return ReportLocation(zoneId, latitude, longitude)
}

/**
 * Waits for a GPS reading taken after this call, or returns null if GPS is turned off meanwhile.
 * Android's getCurrentLocation() can return a reading up to 30 seconds old, so a user who had just
 * moved kept getting the place they had left, however many times they tapped the button.
 *
 * The report screen checks precise location permission before calling this function.
 */
@SuppressLint("MissingPermission")
private suspend fun newGpsFix(manager: LocationManager): Location? =
    suspendCancellableCoroutine { continuation ->
        val askedAt = SystemClock.elapsedRealtimeNanos()
        val listener = object : LocationListenerCompat {
            override fun onLocationChanged(location: Location) {
                if (location.elapsedRealtimeNanos >= askedAt) finish(location)
            }

            override fun onProviderDisabled(provider: String) = finish(null)

            private fun finish(location: Location?) {
                LocationManagerCompat.removeUpdates(manager, this)
                if (continuation.isActive) continuation.resume(location)
            }
        }
        continuation.invokeOnCancellation { LocationManagerCompat.removeUpdates(manager, listener) }
        LocationManagerCompat.requestLocationUpdates(
            manager,
            LocationManager.GPS_PROVIDER,
            LocationRequestCompat.Builder(0).setQuality(LocationRequestCompat.QUALITY_HIGH_ACCURACY).build(),
            listener,
            Looper.getMainLooper(),
        )
    }

internal const val ZONE_LOOKUP_MARGIN_METRES = 100.0

internal fun campusZoneAt(
    geoJson: String,
    point: Point,
    marginMetres: Double = ZONE_LOOKUP_MARGIN_METRES,
): String? {
    val features = FeatureCollection.fromJson(geoJson).features().orEmpty()
    val exact = features.firstOrNull { feature ->
        when (val geometry = feature.geometry()) {
            is Polygon -> containsPoint(geometry.coordinates(), point)
            is MultiPolygon -> geometry.coordinates().any { containsPoint(it, point) }
            else -> false
        }
    }?.getStringProperty("zoneId")
    if (exact != null || marginMetres <= 0.0) return exact

    var nearestZoneId: String? = null
    var nearestDist = Double.POSITIVE_INFINITY
    for (feature in features) {
        val zoneId = feature.getStringProperty("zoneId") ?: continue
        val dist = when (val geometry = feature.geometry()) {
            is Polygon -> distanceToPolygonMetres(geometry.coordinates(), point)
            is MultiPolygon -> geometry.coordinates().minOfOrNull { distanceToPolygonMetres(it, point) }
                ?: Double.POSITIVE_INFINITY
            else -> Double.POSITIVE_INFINITY
        }
        if (dist <= marginMetres && dist < nearestDist) {
            nearestDist = dist
            nearestZoneId = zoneId
        }
    }
    return nearestZoneId
}

internal fun containsPoint(rings: List<List<Point>>, point: Point): Boolean =
    rings.isNotEmpty() && isInsideRing(rings.first(), point) &&
        rings.drop(1).none { isInsideRing(it, point) }

internal fun isInsideRing(ring: List<Point>, point: Point): Boolean {
    if (ring.size < 3) return false
    var inside = false
    var previous = ring.last()
    for (current in ring) {
        val crossesLatitude = (current.latitude() > point.latitude()) !=
            (previous.latitude() > point.latitude())
        if (crossesLatitude) {
            val longitudeAtCrossing = current.longitude() +
                (point.latitude() - current.latitude()) * (previous.longitude() - current.longitude()) /
                (previous.latitude() - current.latitude())
            if (point.longitude() < longitudeAtCrossing) inside = !inside
        }
        previous = current
    }
    return inside
}

private fun distanceToPolygonMetres(rings: List<List<Point>>, point: Point): Double =
    rings.minOfOrNull { distanceToRingMetres(it, point) } ?: Double.POSITIVE_INFINITY

private fun distanceToRingMetres(ring: List<Point>, point: Point): Double {
    if (ring.size < 2) return Double.POSITIVE_INFINITY
    val metersPerDegLat = 111_132.0
    val metersPerDegLng = 111_320.0 * cos(Math.toRadians(point.latitude()))
    var best = Double.POSITIVE_INFINITY
    var previous = ring.last()
    for (current in ring) {
        val ax = (previous.longitude() - point.longitude()) * metersPerDegLng
        val ay = (previous.latitude() - point.latitude()) * metersPerDegLat
        val bx = (current.longitude() - point.longitude()) * metersPerDegLng
        val by = (current.latitude() - point.latitude()) * metersPerDegLat
        val dx = bx - ax
        val dy = by - ay
        val lenSq = dx * dx + dy * dy
        val t = if (lenSq == 0.0) 0.0 else (-(ax * dx + ay * dy) / lenSq).coerceIn(0.0, 1.0)
        val dist = hypot(ax + t * dx, ay + t * dy)
        if (dist < best) best = dist
        previous = current
    }
    return best
}
