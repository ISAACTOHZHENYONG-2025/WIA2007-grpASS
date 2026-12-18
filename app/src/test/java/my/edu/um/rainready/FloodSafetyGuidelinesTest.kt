package my.edu.um.rainready

import my.edu.um.rainready.model.FloodSafetyGuidelines
import my.edu.um.rainready.model.ZoneStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FloodSafetyGuidelinesTest {

    @Test
    fun legendCoversAllZoneStatusesInEnglishAndMalay() {
        val en = FloodSafetyGuidelines.legendFor(isMalay = false)
        val ms = FloodSafetyGuidelines.legendFor(isMalay = true)

        assertEquals(ZoneStatus.entries, en.map { it.status })
        assertEquals(ZoneStatus.entries, ms.map { it.status })

        en.forEach { entry ->
            assertTrue("EN explanation blank for ${entry.status}", entry.explanation.isNotBlank())
        }
        ms.forEach { entry ->
            assertTrue("BM explanation blank for ${entry.status}", entry.explanation.isNotBlank())
        }

        en.zip(ms).forEach { (enEntry, msEntry) ->
            assertNotEquals(
                "BM explanation should differ from EN for ${enEntry.status}",
                enEntry.explanation,
                msEntry.explanation,
            )
        }
    }

    @Test
    fun safetyTipsHaveFourOrMoreLocalizedEntriesInEnglishAndMalay() {
        val en = FloodSafetyGuidelines.tipsFor(isMalay = false)
        val ms = FloodSafetyGuidelines.tipsFor(isMalay = true)

        assertTrue("Expected at least 4 safety tips", en.size >= 4)
        assertEquals(en.size, ms.size)

        en.zip(ms).forEachIndexed { index, (enTip, msTip) ->
            assertTrue("EN tip title blank at $index", enTip.title.isNotBlank())
            assertTrue("EN tip body blank at $index", enTip.body.isNotBlank())
            assertTrue("BM tip title blank at $index", msTip.title.isNotBlank())
            assertTrue("BM tip body blank at $index", msTip.body.isNotBlank())
            assertNotEquals("BM tip title matches EN at $index", enTip.title, msTip.title)
            assertNotEquals("BM tip body matches EN at $index", enTip.body, msTip.body)
        }
    }

    @Test
    fun wordingFollowsSafetyAndForecastRules() {
        val enLegend = FloodSafetyGuidelines.legendFor(isMalay = false)
        val msLegend = FloodSafetyGuidelines.legendFor(isMalay = true)
        val enTips = FloodSafetyGuidelines.tipsFor(isMalay = false)

        val allEnglishText = buildList {
            enLegend.forEach { add(it.explanation) }
            enTips.forEach {
                add(it.title)
                add(it.body)
            }
        }
        allEnglishText.forEach { text ->
            assertFalse(
                "Must never promise 'all clear': $text",
                text.contains("all clear", ignoreCase = true),
            )
        }

        val enCaution = enLegend.first { it.status == ZoneStatus.CAUTION }.explanation
        val msCaution = msLegend.first { it.status == ZoneStatus.CAUTION }.explanation
        assertTrue(
            "EN CAUTION legend should mention forecast",
            enCaution.contains("forecast", ignoreCase = true),
        )
        assertTrue(
            "BM CAUTION legend should mention ramalan",
            msCaution.contains("ramalan", ignoreCase = true),
        )
    }
}
