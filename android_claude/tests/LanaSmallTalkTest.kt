package ai.dreibus.lanalive

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LanaSmallTalkTest {
    @Test fun trivialPhrasesAnsweredLocallyWithOwnerName() {
        for (q in listOf("Привет!", "Здравствуй, Лана", "как дела?", "Спасибо", "ладно", "Как меня зовут", "как тебя зовут", "Ты тут?")) {
            val a = LanaSmallTalk.reply(q, "Сандик")
            assertNotNull(q, a)
        }
        assertTrue(LanaSmallTalk.reply("Как меня зовут", "Сандик")!!.contains("Сандик"))
    }
    @Test fun realQuestionsAreNotIntercepted() {
        for (q in listOf("Почему небо голубое", "Привет, расскажи про золото", "как дела у золота сегодня", "какая погода", "помнишь наш разговор")) {
            assertNull(q, LanaSmallTalk.reply(q, "Сандик"))
        }
    }
    @Test fun varietyAndFemaleForm() {
        val a = LanaSmallTalk.reply("привет", "Сандик", 0)
        val b = LanaSmallTalk.reply("привет", "Сандик", 1)
        assertTrue(a != b)
        assertTrue(LanaSmallTalk.reply("привет", "Сандик", 0)!!.contains("Рада"))
    }
    @Test fun normalizeStripsPunctuation() {
        assertEquals("как дела", LanaSmallTalk.normalize("  Как, дела?! "))
    }
}
