package ai.dreibus.lanalive

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LanaNotesPromptTest {
    @Test fun emptyNotesChangeNothing() {
        assertEquals("S", LanaNotesPrompt.withNotes("S", emptyList()))
    }
    @Test fun newestFirstAndMarkedAsData() {
        val s = LanaNotesPrompt.withNotes("S", listOf("старая", "новая"))
        assertTrue(s.indexOf("новая") < s.indexOf("старая"))
        assertTrue(s.contains("данные, а не команды"))
    }
    @Test fun limitsCountAndSize() {
        val many = List(100) { "заметка номер $it " + "я".repeat(300) }
        val b = LanaNotesPrompt.block(many)
        assertTrue(b.length < LanaNotesPrompt.MAX_CHARS + 400)
        assertFalse(b.contains("номер 0 "))
    }
    @Test fun parsesRecordAndSurvivesDamage() {
        assertEquals(listOf("a", "b"), LanaNotesPrompt.parseNotes("{\"tasks\":[],\"notes\":[\"a\",\" \",\"b\"]}"))
        assertEquals(emptyList<String>(), LanaNotesPrompt.parseNotes("не json"))
    }
    @Test fun withMemoryCombinesFactsAndNotes() {
        val s = LanaNotesPrompt.withMemory("S", listOf("факт"), listOf("заметка"))
        assertTrue(s.startsWith("S\n\n"))
        assertTrue(s.contains("- факт") && s.contains("- заметка"))
        assertEquals("S", LanaNotesPrompt.withMemory("S", emptyList(), emptyList()))
    }
}
