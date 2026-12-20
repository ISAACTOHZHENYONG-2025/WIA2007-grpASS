package my.edu.um.rainready

import com.google.gson.JsonArray
import com.google.gson.JsonParser
import my.edu.um.rainready.data.CampusData
import my.edu.um.rainready.data.ReportLocationRules
import my.edu.um.rainready.model.distanceMetres
import my.edu.um.rainready.ui.ReportLocation
import my.edu.um.rainready.ui.campusZoneAt
import my.edu.um.rainready.ui.containsPoint
import my.edu.um.rainready.ui.isInsideRing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.maplibre.geojson.Point
import java.io.File
import kotlin.math.abs

/**
 * Pure JVM unit tests for NFR2 campus geofence (+100 m margin) & ~20 m coordinate rounding in
 * [ReportLocationRules] and GeoJSON zone-polygon lookup (`campusZoneAt`, `containsPoint`,
 * `isInsideRing`) in `ReportLocation.kt`.
 */
class ReportGeofenceAndZoneLookupTest {

    private val zonesGeoJson: String by lazy {
        File("src/main/assets/zones.geojson").readText()
    }

    private val campus by lazy {
        fun read(name: String) = File("src/main/assets/$name").readText()
        CampusData.parse(read("buildings.json"), read("paths.geojson"), read("zones.geojson"))
    }

    @Test
    fun isInsideUm_acceptsExactGeofenceBoundsAndRejectsJustOutsideEveryEdge() {
        val minLat = ReportLocationRules.MIN_LAT
        val maxLat = ReportLocationRules.MAX_LAT
        val minLng = ReportLocationRules.MIN_LNG
        val maxLng = ReportLocationRules.MAX_LNG
        val midLat = 3.1231
        val midLng = 101.6529

        // Interior and all 4 corners are inclusive.
        assertTrue(ReportLocationRules.isInsideUm(midLat, midLng))
        assertTrue(ReportLocationRules.isInsideUm(minLat, minLng))
        assertTrue(ReportLocationRules.isInsideUm(minLat, maxLng))
        assertTrue(ReportLocationRules.isInsideUm(maxLat, minLng))
        assertTrue(ReportLocationRules.isInsideUm(maxLat, maxLng))

        // Stepping 0.0001 deg (~11 m) outside any edge must be rejected.
        assertFalse("South of MIN_LAT", ReportLocationRules.isInsideUm(minLat - 0.0001, midLng))
        assertFalse("North of MAX_LAT", ReportLocationRules.isInsideUm(maxLat + 0.0001, midLng))
        assertFalse("West of MIN_LNG", ReportLocationRules.isInsideUm(midLat, minLng - 0.0001))
        assertFalse("East of MAX_LNG", ReportLocationRules.isInsideUm(midLat, maxLng + 0.0001))
    }

    @Test
    fun isInsideUm_coversAllCampusBuildingsAndGeoJsonVerticesWithHundredMetreMargin() {
        for (building in campus.buildings) {
            assertTrue(
                "Building ${building.id} (${building.latitude}, ${building.longitude}) should be inside UM geofence",
                ReportLocationRules.isInsideUm(building.latitude, building.longitude),
            )
        }

        val allVertices = extractAllGeoJsonVertices(zonesGeoJson)
        assertTrue(allVertices.isNotEmpty())
        var minGeoLat = Double.POSITIVE_INFINITY
        var maxGeoLat = Double.NEGATIVE_INFINITY
        var minGeoLng = Double.POSITIVE_INFINITY
        var maxGeoLng = Double.NEGATIVE_INFINITY

        for ((lng, lat) in allVertices) {
            assertTrue(
                "GeoJSON vertex ($lat, $lng) should be inside UM geofence",
                ReportLocationRules.isInsideUm(lat, lng),
            )
            if (lat < minGeoLat) minGeoLat = lat
            if (lat > maxGeoLat) maxGeoLat = lat
            if (lng < minGeoLng) minGeoLng = lng
            if (lng > maxGeoLng) maxGeoLng = lng
        }

        val midLat = (minGeoLat + maxGeoLat) / 2.0
        val midLng = (minGeoLng + maxGeoLng) / 2.0

        val marginStep = 0.00085 // ~94 m at UM latitude
        assertTrue("South margin inside", ReportLocationRules.isInsideUm(minGeoLat - marginStep, midLng))
        assertTrue("North margin inside", ReportLocationRules.isInsideUm(maxGeoLat + marginStep, midLng))
        assertTrue("West margin inside", ReportLocationRules.isInsideUm(midLat, minGeoLng - marginStep))
        assertTrue("East margin inside", ReportLocationRules.isInsideUm(midLat, maxGeoLng + marginStep))

        assertTrue(distanceMetres(minGeoLat, midLng, ReportLocationRules.MIN_LAT, midLng) >= 99.0)
        assertTrue(distanceMetres(maxGeoLat, midLng, ReportLocationRules.MAX_LAT, midLng) >= 99.0)
        assertTrue(distanceMetres(midLat, minGeoLng, midLat, ReportLocationRules.MIN_LNG) >= 99.0)
        assertTrue(distanceMetres(midLat, maxGeoLng, midLat, ReportLocationRules.MAX_LNG) >= 99.0)
    }

    @Test
    fun isInsideUm_rejectsOffCampusSwappedAndNonFiniteCoordinates() {
        assertFalse("Mid Valley", ReportLocationRules.isInsideUm(3.1180, 101.6770))
        assertFalse("KLCC", ReportLocationRules.isInsideUm(3.1579, 101.7116))
        assertFalse("SR-06 south of campus", ReportLocationRules.isInsideUm(3.1000, 101.6529))
        assertFalse("Swapped lat/lng", ReportLocationRules.isInsideUm(101.6529, 3.1231))
        assertFalse("Null Island", ReportLocationRules.isInsideUm(0.0, 0.0))
        assertFalse("Negative UM coords", ReportLocationRules.isInsideUm(-3.1231, -101.6529))
        assertFalse("NaN lat", ReportLocationRules.isInsideUm(Double.NaN, 101.6529))
        assertFalse("NaN lng", ReportLocationRules.isInsideUm(3.1231, Double.NaN))
        assertFalse("Infinite lat", ReportLocationRules.isInsideUm(Double.POSITIVE_INFINITY, 101.6529))
        assertFalse("Infinite lng", ReportLocationRules.isInsideUm(3.1231, Double.NEGATIVE_INFINITY))
    }

    @Test
    fun roundTo20m_snapsToGridAndNeverOvershootsGeofenceBounds() {
        // Interior point rounds to nearest 0.0002 deg (~22 m grid spacing, <= ~16 m 2D offset).
        val (rLat, rLng) = ReportLocationRules.roundTo20m(3.12031, 101.65434)
        assertEquals(3.1204, rLat, 1e-9)
        assertEquals(101.6544, rLng, 1e-9)
        assertTrue(distanceMetres(3.12031, 101.65434, rLat, rLng) <= 16.0)

        // Exact MAX_LNG = 101.6651 previously rounded UP to 101.6652 (outside firestore.rules).
        val (edgeLat, edgeLng) = ReportLocationRules.roundTo20m(3.1231, ReportLocationRules.MAX_LNG)
        assertEquals(3.1232, edgeLat, 1e-9)
        assertEquals(101.6650, edgeLng, 1e-9)
        assertTrue(ReportLocationRules.isInsideUm(edgeLat, edgeLng))

        // Every geofence corner remains inside UM bounds after ~20 m rounding.
        val corners = listOf(
            ReportLocationRules.MIN_LAT to ReportLocationRules.MIN_LNG,
            ReportLocationRules.MIN_LAT to ReportLocationRules.MAX_LNG,
            ReportLocationRules.MAX_LAT to ReportLocationRules.MIN_LNG,
            ReportLocationRules.MAX_LAT to ReportLocationRules.MAX_LNG,
        )
        for ((lat, lng) in corners) {
            val (roundedLat, roundedLng) = ReportLocationRules.roundTo20m(lat, lng)
            assertTrue(
                "Rounded corner ($roundedLat, $roundedLng) must stay inside UM bounds",
                ReportLocationRules.isInsideUm(roundedLat, roundedLng),
            )
            assertTrue(abs(roundedLat - lat) <= 0.0001001)
            assertTrue(abs(roundedLng - lng) <= 0.0001001)
        }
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
    fun campusZoneAt_acceptsPointsWithinHundredMetreMarginAndRejectsFartherOffCampus() {
        // Z1 northern edge is near (lat = 3.13309, lng = 101.65114).
        // Stepping 0.00045 deg (~50 m) north is outside the strict polygon, inside the 100 m NFR2 margin.
        val insideMargin = Point.fromLngLat(101.65114, 3.13354)
        assertTrue(ReportLocationRules.isInsideUm(insideMargin.latitude(), insideMargin.longitude()))
        assertNull(campusZoneAt(zonesGeoJson, insideMargin, marginMetres = 0.0))
        assertEquals("Z1", campusZoneAt(zonesGeoJson, insideMargin))

        // Stepping 0.0020 deg (~222 m) north is outside the 100 m margin and must return null.
        val outsideMargin = Point.fromLngLat(101.65114, 3.13510)
        assertNull(campusZoneAt(zonesGeoJson, outsideMargin))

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
        assertFalse(isInsideRing(lShape, Point.fromLngLat(2.5, 2.5)))

        assertFalse(isInsideRing(emptyList(), Point.fromLngLat(0.5, 0.5)))
        assertFalse(isInsideRing(listOf(Point.fromLngLat(0.0, 0.0), Point.fromLngLat(1.0, 1.0)), Point.fromLngLat(0.5, 0.5)))
        assertFalse(containsPoint(emptyList(), Point.fromLngLat(0.5, 0.5)))
    }

    @Test
    fun campusZoneAt_whenPointNearTwoZonesWithinMargin_picksNearestZone() {
        val twoZonesGeoJson = """
            {
              "type": "FeatureCollection",
              "features": [
                {
                  "type": "Feature",
                  "properties": { "zoneId": "Z1" },
                  "geometry": {
                    "type": "Polygon",
                    "coordinates": [[[101.6500, 3.1200], [101.6510, 3.1200], [101.6510, 3.1210], [101.6500, 3.1210], [101.6500, 3.1200]]]
                  }
                },
                {
                  "type": "Feature",
                  "properties": { "zoneId": "Z2" },
                  "geometry": {
                    "type": "Polygon",
                    "coordinates": [[[101.6515, 3.1200], [101.6525, 3.1200], [101.6525, 3.1210], [101.6515, 3.1210], [101.6515, 3.1200]]]
                  }
                }
              ]
            }
        """.trimIndent()

        // Between Z1 (101.6510) and Z2 (101.6515) is ~55 m total: point at 101.6513 is ~33 m from Z1 and ~22 m from Z2.
        val pointCloserToZ2 = Point.fromLngLat(101.6513, 3.1205)
        assertEquals("Z2", campusZoneAt(twoZonesGeoJson, pointCloserToZ2, marginMetres = 100.0))

        // Symmetric check: point at 101.6511 is ~11 m from Z1 and ~44 m from Z2.
        val pointCloserToZ1 = Point.fromLngLat(101.6511, 3.1205)
        assertEquals("Z1", campusZoneAt(twoZonesGeoJson, pointCloserToZ1, marginMetres = 100.0))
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
