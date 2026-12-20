package my.edu.um.rainready.ai

import my.edu.um.rainready.data.ReportCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AiCategoryTest {

    @Test
    fun validWordsWork() {
        assertEquals(AiCategory.FLOOD, AiCategory.fromModelText(" Flood \n"))
        assertEquals(AiCategory.FLOOD, AiCategory.fromModelText("flood."))
        assertEquals(AiCategory.FALLEN_TREE, AiCategory.fromModelText("fallen_tree"))
        assertEquals(AiCategory.FALLEN_TREE, AiCategory.fromModelText("fallen tree"))
        assertEquals(AiCategory.BLOCKED_DRAIN, AiCategory.fromModelText("BLOCKED_DRAIN"))
        assertEquals(AiCategory.BLOCKED_DRAIN, AiCategory.fromModelText("blocked-drain!"))
    }

    @Test
    fun unsureBecomesNull() {
        assertNull(AiCategory.fromModelText("unsure"))
    }

    @Test
    fun nonsenseBecomesNull() {
        assertNull(AiCategory.fromModelText("maybe a river"))
        assertNull(AiCategory.fromModelText(""))
        assertNull(AiCategory.fromModelText(null))
    }

    @Test
    fun mapsToReportCategoryFirestoreValues() {
        assertEquals(ReportCategory.FLOOD, AiCategory.FLOOD.toReportCategory())
        assertEquals("flood", AiCategory.FLOOD.toReportCategory().firestoreValue)

        assertEquals(ReportCategory.FALLEN_TREE, AiCategory.FALLEN_TREE.toReportCategory())
        assertEquals("fallen tree", AiCategory.FALLEN_TREE.toReportCategory().firestoreValue)

        assertEquals(ReportCategory.BLOCKED_DRAIN, AiCategory.BLOCKED_DRAIN.toReportCategory())
        assertEquals("blocked drain", AiCategory.BLOCKED_DRAIN.toReportCategory().firestoreValue)
    }

    @Test
    fun usesValidFlashLiteModelId() {
        assertEquals("gemini-3.5-flash-lite", AiCategoryChecker.MODEL_ID)
    }
}