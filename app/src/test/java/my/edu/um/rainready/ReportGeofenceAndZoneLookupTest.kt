package my.edu.um.rainready

import com.google.gson.JsonArray
import com.google.gson.JsonParser
import my.edu.um.rainready.data.CampusData
import my.edu.um.rainready.data.ReportRepository
import my.edu.um.rainready.model.distanceMetres
import my.edu.um.rainready.ui.ReportLocation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.maplibre.geojson.Point
import java.io.File

/**
 * Pure JVM unit tests for NFR2 campus geofence (+100 m margin) in [ReportRepository.isInsideUm]
 * and GeoJSON zone-polygon lookup (`campusZoneAt`, `containsPoint`, `isInsideRing`) in
 * `ReportLocation.kt`.
 *
 * Note on ~20 m coordinate rounding: in `main`, rounding (`(coord * 5000.0).roundToInt() / 5000.0`)
 * is currently inlined inside `ReportRepository.submitReport` after Firestore calls rather than
 * exposed as a pure helper in `ReportLocation.kt` or `ReportRepository.kt`.
 */
class ReportGeofenceAndZoneLookupTest {

    private val repository: ReportRepository by lazy {
        UmEmailAuthValidationTest.allocateReportRepositoryWithoutFirebase()
    }

    private val zonesGeoJson: String by lazy {
        File("src/main/assets/zones.geojson").readText()
    }

    private val campus by lazy {
        fun read(name: String) = File("src/main/assets/$name").readText()
        CampusData.parse(read("buildings.json"), read("paths.geojson"), read("zones.geojson"))
    }

    private val reportLocationClass by lazy {
        Class.forName("my.edu.um.rainready.ui.ReportLocationKt")
    }

    private val campusZoneAtMethod by lazy {
        reportLocationClass
            .getDeclaredMethod("campusZoneAt", String::class.java, Point::class.java)
            .apply { isAccessible = true }
    }

    private val containsPointMethod by lazy {
        reportLocationClass
            .getDeclaredMethod("containsPoint", List::class.java, Point::class.java)
            .apply { isAccessible = true }
    }

    private val isInsideRingMethod by lazy {
        reportLocationClass
            .getDeclaredMethod("isInsideRing", List::class.java, Point::class.java)
            .apply { isAccessible = true }
    }

    private fun campusZoneAt(geoJson: String, point: Point): String? =
        campusZoneAtMethod.invoke(null, geoJson, point) as String?

    private fun containsPoint(rings: List<List<Point>>, point: Point): Boolean =
        containsPointMethod.invoke(null, rings, point) as Boolean

    private fun isInsideRing(ring: List<Point>, point: Point): Boolean =
        isInsideRingMethod.invoke(null, ring, point) as Boolean

    @Test
    fun isInsideUm_acceptsExactGeofenceBoundsAndRejectsJustOutsideEveryEdge() {
        // Exact bounds matching firestore.rules isInsideUM (GeoJSON extent + ~100 m margin).
        val minLat = 3.1119
        val maxLat = 3.1356
        val minLng = 101.6365
        val maxLng = 101.6651
        val midLat = 3.1231
        val midLng = 101.6529

        // Interior and all 4 corners are inclusive.
        assertTrue(repository.isInsideUm(midLat, midLng))
        assertTrue(repository.isInsideUm(minLat, minLng))
        assertTrue(repository.isInsideUm(minLat, maxLng))
        assertTrue(repository.isInsideUm(maxLat, minLng))
        assertTrue(repository.isInsideUm(maxLat, maxLng))

        // Stepping 0.0001 deg (~11 m) outside any edge must be rejected.
        assertFalse("South of MIN_LAT", repository.isInsideUm(minLat - 0.0001, midLng))
        assertFalse("North of MAX_LAT", repository.isInsideUm(maxLat + 0.0001, midLng))
        assertFalse("West of MIN_LNG", repository.isInsideUm(midLat, minLng - 0.0001))
        assertFalse("East of MAX_LNG", repository.isInsideUm(midLat, maxLng + 0.0001))
    }

    @Test
    fun isInsideUm_coversAllCampusBuildingsAndGeoJsonVerticesWithHundredMetreMargin() {
        for (building in campus.buildings) {
            assertTrue(
                "Building ${building.id} (${building.latitude}, ${building.longitude}) should be inside UM geofence",
                repository.isInsideUm(building.latitude, building.longitude),
            )
        }

        val allVertices = extractAllGeoJsonVertices(zonesGeoJson)
        assertTrue(allVertices.isNotEmpty())
        var minGeoLat = Double.POSITIVE_INFINITY
        var maxGeoLat = Double.NEGATIVE_INFINITY
        var minGeoLng = Double.POSITIVE_INFINITY
        var maxGeoLng = Double.NEGATIVE_INFINITY

        for ((lng, lat) in allVertices) {
            assertTrue("GeoJSON vertex ($lat, $lng) should be inside UM geofence", repository.isInsideUm(lat, lng))
            if (lat < minGeoLat) minGeoLat = lat
            if (lat > maxGeoLat) maxGeoLat = lat
            if (lng < minGeoLng) minGeoLng = lng
            if (lng > maxGeoLng) maxGeoLng = lng
        }

        val midLat = (minGeoLat + maxGeoLat) / 2.0
        val midLng = (minGeoLng + maxGeoLng) / 2.0

        // NFR2: 100 m margin beyond the GeoJSON bounding box on all 4 sides (~0.00089 deg ~ 99 m).
        val marginStep = 0.00085 // ~94 m at UM latitude
        assertTrue("South margin inside", repository.isInsideUm(minGeoLat - marginStep, midLng))
        assertTrue("North margin inside", repository.isInsideUm(maxGeoLat + marginStep, midLng))
        assertTrue("West margin inside", repository.isInsideUm(midLat, minGeoLng - marginStep))
        assertTrue("East margin inside", repository.isInsideUm(midLat, maxGeoLng + marginStep))

        // Verify the configured geofence margin itself is ~100 m on all four sides.
        assertTrue(distanceMetres(minGeoLat, midLng, 3.1119, midLng) >= 99.0)
        assertTrue(distanceMetres(maxGeoLat, midLng, 3.1356, midLng) >= 99.0)
        assertTrue(distanceMetres(midLat, minGeoLng, midLat, 101.6365) >= 99.0)
        assertTrue(distanceMetres(midLat, maxGeoLng, midLat, 101.6651) >= 99.0)
    }

    @Test
    fun isInsideUm_rejectsOffCampusSwappedAndNonFiniteCoordinates() {
        assertFalse("Mid Valley", repository.isInsideUm(3.1180, 101.6770))
        assertFalse("KLCC", repository.isInsideUm(3.1579, 101.7116))
        assertFalse("SR-06 south of campus", repository.isInsideUm(3.1000, 101.6529))
        assertFalse("Swapped lat/lng", repository.isInsideUm(101.6529, 3.1231))
        assertFalse("Null Island", repository.isInsideUm(0.0, 0.0))
        assertFalse("Negative UM coords", repository.isInsideUm(-3.1231, -101.6529))
        assertFalse("NaN lat", repository.isInsideUm(Double.NaN, 101.6529))
        assertFalse("NaN lng", repository.isInsideUm(3.1231, Double.NaN))
        assertFalse("Infinite lat", repository.isInsideUm(Double.POSITIVE_INFINITY, 101.6529))
        assertFalse("Infinite lng", repository.isInsideUm(3.1231, Double.NEGATIVE_INFINITY))
    }

    @Test
    fun campusZoneAt_mapsEveryZoneLabelAndEveryBuildingToItsZone() {
        val features = JsonParser.parseString(zonesGeoJson)
            .asJsonObject
            .getAsJsonArray("features")

        for (element in features) {
            val props = element.asJsonObject.getAsJsonObject("properties")
            val zoneId = props["zoneId"].asString
            val labelLon = props["labelLon"].asDouble
            val labelLat = props["labelLat"].asDouble

            assertEquals(
                "Label point for $zoneId should resolve to $zoneId",
                zoneId,
                campusZoneAt(zonesGeoJson, Point.fromLngLat(labelLon, labelLat)),
            )
        }

        // Covers both Polygon zones (Z1, Z2, Z4, Z6, Z7, Z8, Z9) and MultiPolygon zones (Z3 KK9/KK13, Z5, Z10).
        for (building in campus.buildings) {
            assertEquals(
                "Building ${building.id} should resolve to ${building.zoneId}",
                building.zoneId,
                campusZoneAt(zonesGeoJson, Point.fromLngLat(building.longitude, building.latitude)),
            )
        }
    }

    @Test
    fun campusZoneAt_returnsNullForOffCampusPoints() {
        assertNull(campusZoneAt(zonesGeoJson, Point.fromLngLat(101.6770, 3.1180))) // Mid Valley
        assertNull(campusZoneAt(zonesGeoJson, Point.fromLngLat(101.7116, 3.1579))) // KLCC
        assertNull(campusZoneAt(zonesGeoJson, Point.fromLngLat(0.0, 0.0)))
    }

    @Test
    fun campusZoneAt_respectsPolygonHolesMultiPolygonsAndNonPolygonGeometries() {
        val syntheticGeoJson = """
            {
              "type": "FeatureCollection",
              "features": [
                {
                  "type": "Feature",
                  "properties": { "zoneId": "Z_POINT" },
                  "geometry": { "type": "Point", "coordinates": [101.650, 3.120] }
                },
                {
                  "type": "Feature",
                  "properties": { "zoneId": "Z_HOLE" },
                  "geometry": {
                    "type": "Polygon",
                    "coordinates": [
                      [[0.0, 0.0], [10.0, 0.0], [10.0, 10.0], [0.0, 10.0], [0.0, 0.0]],
                      [[3.0, 3.0], [7.0, 3.0], [7.0, 7.0], [3.0, 7.0], [3.0, 3.0]]
                    ]
                  }
                },
                {
                  "type": "Feature",
                  "properties": { "zoneId": "Z_MULTI" },
                  "geometry": {
                    "type": "MultiPolygon",
                    "coordinates": [
                      [[[20.0, 0.0], [24.0, 0.0], [24.0, 4.0], [20.0, 4.0], [20.0, 0.0]]],
                      [[[30.0, 0.0], [34.0, 0.0], [34.0, 4.0], [30.0, 4.0], [30.0, 0.0]]]
                    ]
                  }
                }
              ]
            }
        """.trimIndent()

        // Non-polygon Point geometry is ignored.
        assertNull(campusZoneAt(syntheticGeoJson, Point.fromLngLat(101.650, 3.120)))

        // Polygon with interior hole: outer ring included, interior hole excluded.
        assertEquals("Z_HOLE", campusZoneAt(syntheticGeoJson, Point.fromLngLat(1.5, 1.5)))
        assertNull(campusZoneAt(syntheticGeoJson, Point.fromLngLat(5.0, 5.0)))

        // MultiPolygon: matches either disjoint part, returns null in the gap between parts.
        assertEquals("Z_MULTI", campusZoneAt(syntheticGeoJson, Point.fromLngLat(22.0, 2.0)))
        assertEquals("Z_MULTI", campusZoneAt(syntheticGeoJson, Point.fromLngLat(32.0, 2.0)))
        assertNull(campusZoneAt(syntheticGeoJson, Point.fromLngLat(27.0, 2.0)))

        // Empty FeatureCollection returns null.
        assertNull(campusZoneAt("""{"type":"FeatureCollection","features":[]}""", Point.fromLngLat(1.0, 1.0)))
    }

    @Test
    fun rayCastingHelpers_handleConcavePolygonsAndDegenerateRings() {
        // Concave L-shape: (0,0)-(4,0)-(4,1)-(1,1)-(1,4)-(0,4).
        val lShape = listOf(
            Point.fromLngLat(0.0, 0.0),
            Point.fromLngLat(4.0, 0.0),
            Point.fromLngLat(4.0, 1.0),
            Point.fromLngLat(1.0, 1.0),
            Point.fromLngLat(1.0, 4.0),
            Point.fromLngLat(0.0, 4.0),
        )
        assertTrue(isInsideRing(lShape, Point.fromLngLat(0.5, 0.5)))
        assertTrue(isInsideRing(lShape, Point.fromLngLat(3.5, 0.5)))
        assertTrue(isInsideRing(lShape, Point.fromLngLat(0.5, 3.5)))
        // Inside bounding box of L-shape, but inside the concave cutout -> must be outside.
        assertFalse(isInsideRing(lShape, Point.fromLngLat(2.5, 2.5)))

        // Degenerate rings (< 3 points) and empty ring lists return false.
        assertFalse(isInsideRing(emptyList(), Point.fromLngLat(0.5, 0.5)))
        assertFalse(isInsideRing(listOf(Point.fromLngLat(0.0, 0.0), Point.fromLngLat(1.0, 1.0)), Point.fromLngLat(0.5, 0.5)))
        assertFalse(containsPoint(emptyList(), Point.fromLngLat(0.5, 0.5)))
    }

    @Test
    fun reportLocation_preservesZoneAndCoordinates() {
        val location = ReportLocation(zoneId = "Z6", latitude = 3.1203, longitude = 101.65434)
        assertEquals("Z6", location.zoneId)
        assertEquals(3.1203, location.latitude, 0.0)
        assertEquals(101.65434, location.longitude, 0.0)
        assertEquals(location, ReportLocation("Z6", 3.1203, 101.65434))
    }

    private fun extractAllGeoJsonVertices(geoJson: String): List<Pair<Double, Double>> {
        val result = mutableListOf<Pair<Double, Double>>()
        val features = JsonParser.parseString(geoJson).asJsonObject.getAsJsonArray("features")
        for (featureEl in features) {
            val geom = featureEl.asJsonObject.getAsJsonObject("geometry")
            val type = geom["type"].asString
            val coords = geom.getAsJsonArray("coordinates")
            when (type) {
                "Polygon" -> collectRings(coords, result)
                "MultiPolygon" -> coords.forEach { polygonEl -> collectRings(polygonEl.asJsonArray, result) }
            }
        }
        return result
    }

    private fun collectRings(polygon: JsonArray, out: MutableList<Pair<Double, Double>>) {
        for (ringEl in polygon) {
            for (pointEl in ringEl.asJsonArray) {
                val pair = pointEl.asJsonArray
                out += pair[0].asDouble to pair[1].asDouble
            }
        }
    }
}
