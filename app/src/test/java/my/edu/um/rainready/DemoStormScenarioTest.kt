package my.edu.um.rainready

import my.edu.um.rainready.data.DemoStormController
import my.edu.um.rainready.data.DemoStormScenario
import my.edu.um.rainready.data.ZoneRulesRepository.Companion.isIndicativeScore
import my.edu.um.rainready.zone.ZoneColour
import my.edu.um.rainready.zone.ZoneColourRules
import my.edu.um.rainready.zone.ZoneReason
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit tests for the "Simulate storm" demo switch and scripted storm scenario. */
class DemoStormScenarioTest {

    private val now = 1_800_000_000_000L

    private val campusGroundLevels = mapOf(
        "Z1" to "high",
        "Z2" to "high",
        "Z3" to "medium",
        "Z4" to "medium",
        "Z5" to "medium",
        "Z6" to "low",
        "Z7" to "low",
        "Z8" to "medium",
        "Z9" to "high",
        "Z10" to "medium",
    )

    @After
    fun tearDown() {
        DemoStormController.reset()
    }

    @Test
    fun controllerDefaultsOffAndTogglesCleanly() {
        DemoStormController.reset()
        assertFalse(DemoStormController.isEnabled)
        assertFalse(DemoStormController.enabled.value)

        DemoStormController.setEnabled(true)
        assertTrue(DemoStormController.isEnabled)
        assertTrue(DemoStormController.enabled.value)

        DemoStormController.setEnabled(false)
        assertFalse(DemoStormController.isEnabled)
    }

    @Test
    fun stormScenarioProducesExpectedColoursThroughZoneColourRules() {
        val feed = DemoStormScenario.stormFeed(campusGroundLevels, now)
        val states = feed.inputs.associate { input ->
            input.zoneId to ZoneColourRules.compute(input, now, null)
        }

        assertEquals(10, states.size)
        assertEquals(DemoStormScenario.STORM_RAIN_MM_PER_HOUR, feed.rainNextHourMm)

        // Z7: confirmed flood -> RED
        val z7 = states.getValue("Z7")
        assertEquals(ZoneColour.RED, z7.colour)
        assertEquals(ZoneReason.CONFIRMED_REPORT, z7.reason)
        assertEquals("flood", z7.reportCategory)

        // Z5: confirmed fallen tree -> RED
        val z5 = states.getValue("Z5")
        assertEquals(ZoneColour.RED, z5.colour)
        assertEquals(ZoneReason.CONFIRMED_REPORT, z5.reason)
        assertEquals("fallen tree", z5.reportCategory)

        // Z6: heavy rain on low ground + unconfirmed grey pin -> YELLOW (forecast-only / FR5.4 indicative, NOT RED)
        val z6 = states.getValue("Z6")
        assertEquals(ZoneColour.YELLOW, z6.colour)
        assertEquals(ZoneReason.RAIN_ON_GROUND, z6.reason)
        assertTrue(z6.forecastOnly)
        assertTrue(z6.isIndicativeScore())

        // Z1: high ground, light rain, no reports -> GREEN
        val z1 = states.getValue("Z1")
        assertEquals(ZoneColour.GREEN, z1.colour)
        assertEquals(ZoneReason.NO_PROBLEMS_REPORTED, z1.reason)
    }

    @Test
    fun stormPinsContainBothConfirmedRedAndUnconfirmedGreyDemoIds() {
        val pins = DemoStormScenario.stormPins
        assertEquals(3, pins.size)
        assertTrue(pins.all { it.id.startsWith("DEMO_STORM_") })
        assertEquals(2, pins.count { it.confirmed })
        assertEquals(1, pins.count { !it.confirmed })
    }
}
