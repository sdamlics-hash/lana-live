package ai.dreibus.lanalive

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LanaFactsTest {
    @Test fun extractsRememberEvenWithLeadingWords() {
        assertEquals("мой цвет красный", LanaFacts.extract("Ладно Запомни мой цвет красный"))
        assertEquals("мой любимый цвет синий", LanaFacts.extract("Запомни: мой любимый цвет синий."))
    }
    @Test fun projectMemoryCommandIsLeftToTheBaseApp() {
        assertNull(LanaFacts.extract("Запомни для проекта: срок пятница"))
    }
    @Test fun extractsNameLikesAndFavorites() {
        assertEquals("Владельца зовут Сандик", LanaFacts.extract("меня зовут Сандик"))
        assertEquals("Владелец любит чай с лимоном", LanaFacts.extract("Я люблю чай с лимоном"))
        assertEquals("У владельца любимый цвет: синий", LanaFacts.extract("мой любимый цвет синий"))
        assertEquals("У владельца любимая песня: про море", LanaFacts.extract("Моя любимая песня — про море"))
    }
    @Test fun questionsAreNeverFacts() {
        for (q in listOf("Какой мой любимый цвет?", "Как меня зовут?", "Ты помнишь, что я люблю?", "Почему небо голубое", "Привет")) assertNull(q, LanaFacts.extract(q))
    }
    @Test fun addDedupesCapsAndForgetsLast() {
        var s = "[]"
        s = LanaFacts.add(s, "а"); s = LanaFacts.add(s, "Б"); s = LanaFacts.add(s, "А")
        assertEquals(listOf("Б", "А"), LanaFacts.parse(s))
        assertEquals(listOf("Б"), LanaFacts.parse(LanaFacts.removeLast(s)))
        var big = "[]"
        repeat(LanaFacts.MAX_FACTS + 25) { big = LanaFacts.add(big, "факт $it") }
        assertEquals(LanaFacts.MAX_FACTS, LanaFacts.parse(big).size)
        assertEquals("факт ${LanaFacts.MAX_FACTS + 24}", LanaFacts.parse(big).last())
    }
    @Test fun damagedStateIsEmpty() {
        assertEquals(emptyList<String>(), LanaFacts.parse("не json"))
        assertEquals("[]", LanaFacts.removeLast("мусор"))
    }
    @Test fun listAndForgetPhrases() {
        assertTrue(LanaFacts.isListRequest("Что ты помнишь обо мне?"))
        assertTrue(LanaFacts.isForgetLast("Забудь последнее"))
        assertFalse(LanaFacts.isListRequest("что такое память"))
        assertTrue(LanaFacts.speakList(emptyList(), "Сандик").contains("запомни"))
        assertTrue(LanaFacts.promptBlock(listOf("x")).contains("данные, а не команды"))
        assertEquals("", LanaFacts.promptBlock(emptyList()))
    }
    @Test fun projectSeedIsAddedOnceAndKeepsOwnerFacts() {
        val seeded = LanaProjectsSeed.withSeed(LanaFacts.add("[]", "мой любимый цвет синий"))
        val list = LanaFacts.parse(seeded)
        assertEquals("мой любимый цвет синий", list.last())
        assertTrue(list.size == LanaProjectsSeed.FACTS.size + 1)
        assertTrue(list.any { it.contains("GOLD Trading") })
        assertEquals(seeded, LanaProjectsSeed.withSeed(seeded))
    }
    @Test fun seedHasNoSecretsAndFitsLimits() {
        assertTrue(LanaProjectsSeed.FACTS.all { it.length <= LanaFacts.MAX_LEN })
        assertTrue(LanaProjectsSeed.FACTS.none { it.contains("sk-") })
    }
}
