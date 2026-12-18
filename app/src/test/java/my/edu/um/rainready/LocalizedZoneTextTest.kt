package my.edu.um.rainready

import my.edu.um.rainready.model.LocalizedZoneText
import my.edu.um.rainready.zone.ReportInput
import my.edu.um.rainready.zone.ZoneColourRules
import my.edu.um.rainready.zone.ZoneInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalizedZoneTextTest {

    @Test
    fun zoneDetail_translatesRealZoneColourRulesOutputsToMalay() {
        val now = 1_700_000_000_000L
        val realStates = listOf(
            ZoneColourRules.compute(
                ZoneInput(
                    zoneId = "Z1",
                    groundLevel = "high",
                    staffOverride = null,
                    staffOverrideUntilMillis = null,
                    reports = emptyList(),
                    rainMmPerHour = 0.0,
                    weatherFetchedAtMillis = now,
                ),
                now,
            ),
            ZoneColourRules.compute(
                ZoneInput(
                    zoneId = "Z1",
                    groundLevel = "high",
                    staffOverride = "yellow",
                    staffOverrideUntilMillis = now + 60_000L,
                    reports = emptyList(),
                    rainMmPerHour = 0.0,
                    weatherFetchedAtMillis = now,
                ),
                now,
            ),
            ZoneColourRules.compute(
                ZoneInput(
                    zoneId = "Z1",
                    groundLevel = "high",
                    staffOverride = null,
                    staffOverrideUntilMillis = null,
                    reports = listOf(ReportInput(status = "confirmed", category = "flood", createdAtMillis = now - 60_000L, fixedAtMillis = null)),
                    rainMmPerHour = 0.0,
                    weatherFetchedAtMillis = now,
                ),
                now,
            ),
            ZoneColourRules.compute(
                ZoneInput(
                    zoneId = "Z1",
                    groundLevel = "high",
                    staffOverride = null,
                    staffOverrideUntilMillis = null,
                    reports = listOf(ReportInput(status = "confirmed", category = "fallen tree", createdAtMillis = now - 60_000L, fixedAtMillis = null)),
                    rainMmPerHour = 0.0,
                    weatherFetchedAtMillis = now,
                ),
                now,
            ),
            ZoneColourRules.compute(
                ZoneInput(
                    zoneId = "Z1",
                    groundLevel = "high",
                    staffOverride = null,
                    staffOverrideUntilMillis = null,
                    reports = listOf(ReportInput(status = "confirmed", category = "blocked drain", createdAtMillis = now - 60_000L, fixedAtMillis = null)),
                    rainMmPerHour = 0.0,
                    weatherFetchedAtMillis = now,
                ),
                now,
            ),
            ZoneColourRules.compute(
                ZoneInput(
                    zoneId = "Z6",
                    groundLevel = "low",
                    staffOverride = null,
                    staffOverrideUntilMillis = null,
                    reports = emptyList(),
                    rainMmPerHour = 10.0,
                    weatherFetchedAtMillis = now,
                ),
                now,
            ),
            ZoneColourRules.compute(
                ZoneInput(
                    zoneId = "Z2",
                    groundLevel = "medium",
                    staffOverride = null,
                    staffOverrideUntilMillis = null,
                    reports = emptyList(),
                    rainMmPerHour = 20.0,
                    weatherFetchedAtMillis = now,
                ),
                now,
            ),
            ZoneColourRules.compute(
                ZoneInput(
                    zoneId = "Z1",
                    groundLevel = "high",
                    staffOverride = null,
                    staffOverrideUntilMillis = null,
                    reports = emptyList(),
                    rainMmPerHour = null,
                    weatherFetchedAtMillis = null,
                ),
                now,
            ),
        )

        realStates.forEach { state ->
            val en = LocalizedZoneText.zoneDetail(state.message, isMalay = false)
            val ms = LocalizedZoneText.zoneDetail(state.message, isMalay = true)
            assertEquals(state.message, en)
            assertTrue("Expected non-blank BM detail for '${state.message}'", ms.isNotBlank())
            assertNotEquals("Expected BM translation to differ for '${state.message}'", state.message, ms)
        }
    }

    @Test
    fun zoneLabelAndNameReturnFallbackInEnglishAndLocalizedInMalay() {
        for (i in 1..10) {
            val id = "Z$i"
            assertEquals("Fallback $id", LocalizedZoneText.zoneLabel(id, "Fallback $id", isMalay = false))
            assertEquals("Full $id", LocalizedZoneText.zoneName(id, "Full $id", isMalay = false))

            val bmLabel = LocalizedZoneText.zoneLabel(id, "Fallback $id", isMalay = true)
            val bmName = LocalizedZoneText.zoneName(id, "Full $id", isMalay = true)
            assertTrue("Expected non-blank BM label for $id", bmLabel.isNotBlank())
            assertTrue("Expected non-blank BM name for $id", bmName.isNotBlank())
            assertNotEquals("Expected localized BM label for $id", "Fallback $id", bmLabel)
            assertNotEquals("Expected localized BM name for $id", "Full $id", bmName)
        }

        assertEquals("UnknownZone", LocalizedZoneText.zoneLabel("Z99", "UnknownZone", isMalay = true))
        assertEquals("UnknownFull", LocalizedZoneText.zoneName("Z99", "UnknownFull", isMalay = true))
    }

    @Test
    fun zoneDetailTranslatesAllZoneColourRulesMessages() {
        val cases = listOf(
            "No problems reported" to "Tiada masalah dilaporkan",
            "Set by staff" to "Ditetapkan oleh kakitangan",
            "Flood confirmed" to "Banjir disahkan",
            "Fallen tree confirmed" to "Pokok tumbang disahkan",
            "fallen_tree confirmed" to "Pokok tumbang disahkan",
            "Blocked drain confirmed" to "Longkang tersumbat disahkan",
            "blocked_drain confirmed" to "Longkang tersumbat disahkan",
            "Heavy rain forecast on low ground, forecast only" to
                "Hujan lebat diramalkan di kawasan rendah, ramalan sahaja",
            "Heavy rain forecast on medium ground, forecast only" to
                "Hujan lebat diramalkan di kawasan sederhana, ramalan sahaja",
            "Weather data stale or unavailable; no active incidents reported" to
                "Data cuaca lama atau tidak tersedia; tiada insiden aktif dilaporkan",
        )

        cases.forEach { (english, expectedMalay) ->
            assertEquals(english, LocalizedZoneText.zoneDetail(english, isMalay = false))
            assertEquals(expectedMalay, LocalizedZoneText.zoneDetail(english, isMalay = true))
        }

        assertEquals("Custom detail", LocalizedZoneText.zoneDetail("Custom detail", isMalay = true))
    }
}
