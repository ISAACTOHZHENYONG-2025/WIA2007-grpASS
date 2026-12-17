package my.edu.um.rainready.risk

import my.edu.um.rainready.zone.ZoneColour
import my.edu.um.rainready.zone.ZoneColourRules
import my.edu.um.rainready.zone.ZoneInput
import my.edu.um.rainready.zone.ZoneReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** FR5.4: the indicative flood-risk score follows the table in docs/FEATURES.md exactly. */
class FloodRiskScoreTest {

    private val green = RiskScore.GREEN
    private val yellow = RiskScore.YELLOW

    @Test
    fun everyCellOfTheFeaturesTable() {
        // Forecast rain:        light (under 5)   moderate (5 to 15)         heavy (over 15)
        val cases = listOf(
            Triple("high", 0.0, green), Triple("high", 10.0, green), Triple("high", 40.0, green),
            Triple("medium", 0.0, green), Triple("medium", 10.0, green), Triple("medium", 40.0, yellow),
            Triple("low", 0.0, green), Triple("low", 10.0, yellow), Triple("low", 40.0, yellow),
        )
        cases.forEach { (ground, mm, expected) ->
            assertEquals("$ground ground, $mm mm/h", expected, FloodRiskScore.indicative(ground, mm))
        }
    }

    @Test
    fun bandEdges_fiveIsModerate_fifteenIsStillModerate() {
        assertEquals(RainBand.LIGHT, FloodRiskScore.rainBand(4.99))
        assertEquals(RainBand.MODERATE, FloodRiskScore.rainBand(5.0))
        assertEquals(RainBand.MODERATE, FloodRiskScore.rainBand(15.0))
        assertEquals(RainBand.HEAVY, FloodRiskScore.rainBand(15.01))

        assertEquals(green, FloodRiskScore.indicative("low", 4.99))
        assertEquals(yellow, FloodRiskScore.indicative("low", 5.0))
        assertEquals(green, FloodRiskScore.indicative("medium", 15.0))
        assertEquals(yellow, FloodRiskScore.indicative("medium", 15.01))
    }

    @Test
    fun theScoreNeverShowsRed() {
        assertEquals(listOf(RiskScore.GREEN, RiskScore.YELLOW), RiskScore.entries)
        for (ground in listOf("high", "medium", "low")) {
            var mm = 0.0
            while (mm <= 200.0) {
                assertNotNull("$ground ground, $mm mm/h", FloodRiskScore.indicative(ground, mm))
                mm += 0.5
            }
        }
    }

    @Test
    fun missingOrBadInputs_giveNoScore() {
        assertNull(FloodRiskScore.indicative(null, 10.0))
        assertNull(FloodRiskScore.indicative("", 10.0))
        assertNull(FloodRiskScore.indicative("swamp", 10.0))
        assertNull(FloodRiskScore.indicative("low", null))
        assertNull(FloodRiskScore.indicative("low", Double.NaN))
        assertNull(FloodRiskScore.indicative("low", Double.POSITIVE_INFINITY))
        assertNull(FloodRiskScore.indicative("low", -1.0))
    }

    @Test
    fun groundLevel_ignoresCaseAndSpaces() {
        assertEquals(yellow, FloodRiskScore.indicative(" LOW ", 10.0))
        assertEquals(yellow, FloodRiskScore.indicative("Medium", 20.0))
        assertEquals(green, FloodRiskScore.indicative("HIGH", 20.0))
    }

    @Test
    fun theZoneColourShowsTheScore_whenNothingElseDecidesIt() {
        val now = 1_700_000_000_000L
        for (ground in listOf("high", "medium", "low")) {
            for (mm in listOf(0.0, 4.99, 5.0, 10.0, 15.0, 15.01, 40.0)) {
                val state = ZoneColourRules.compute(
                    ZoneInput(
                        zoneId = "Z6",
                        groundLevel = ground,
                        staffOverride = null,
                        staffOverrideUntilMillis = null,
                        reports = emptyList(),
                        rainMmPerHour = mm,
                        weatherFetchedAtMillis = now - 5 * 60_000L,
                    ),
                    nowMillis = now,
                )
                val score = FloodRiskScore.indicative(ground, mm)
                val label = "$ground ground, $mm mm/h"
                if (score == yellow) {
                    assertEquals(label, ZoneColour.YELLOW, state.colour)
                    assertEquals(label, ZoneReason.RAIN_ON_GROUND, state.reason)
                    assertEquals(label, true, state.forecastOnly)
                } else {
                    assertEquals(label, ZoneColour.GREEN, state.colour)
                }
            }
        }
    }
}
