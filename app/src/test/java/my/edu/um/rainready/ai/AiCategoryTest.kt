package my.edu.um.rainready.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AiCategoryTest {

    @Test
    fun validWordsWork() {
        assertEquals(AiCategory.FLOOD, AiCategory.fromModelText(" Flood \n"))
        assertEquals(AiCategory.FALLEN_TREE, AiCategory.fromModelText("fallen_tree"))
        assertEquals(AiCategory.BLOCKED_DRAIN, AiCategory.fromModelText("BLOCKED_DRAIN"))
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
}