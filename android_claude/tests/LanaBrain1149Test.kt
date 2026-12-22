package ai.dreibus.lanalive

import org.junit.Assert.*
import org.junit.Test

class LanaBrain1149Test {
    @Test fun promptKnowsItsOwnBrain() {
        val s = LanaClaudeRoute.system(brain = "GPT")
        assertTrue(s.contains("думаешь с помощью GPT"))
        assertTrue(s.contains("никогда не спрашивай разрешения"))
        assertTrue(LanaClaudeRoute.system(brain = "Claude").contains("думаешь с помощью Claude"))
    }
    @Test fun oldSeedLinesAreRewordedAndOwnerFactsKept() {
        val old = org.json.JSONArray(LanaProjectsSeed.REWORDED.keys.toList() + "любимый цвет синий").toString()
        val now = LanaFacts.parse(LanaProjectsSeed.reword(old))
        assertEquals(LanaProjectsSeed.REWORDED.values.toList() + "любимый цвет синий", now)
        assertTrue(LanaProjectsSeed.FACTS.containsAll(LanaProjectsSeed.REWORDED.values))
        assertEquals("[]", LanaProjectsSeed.reword("[]"))
    }
    @Test fun goldStatusPhrasesFromTheTablet() {
        for (q in listOf("что ты можешь проверить что у нас с голдом происходит", "gpt Ты можешь проверить Что происходит с Gold", "как там голд", "Что происходит с золотом", "что с золотом", "Что происходит с голдрейдингом", "что происходит с голд трейдингом", "как там goldtrading"))
            assertTrue(q, LanaGoldVoice.isStatusRequest(q))
        for (q in listOf("объясни стратегию голд", "разбери сделки голда", "почему золото растет", "что происходит в мире", "напиши код для голд"))
            assertFalse(q, LanaGoldVoice.isStatusRequest(q))
    }
    @Test fun goldReportIsSpokenWithItsAge() {
        val roles = (1..12).map { LanaGoldReport.Role("r$it", if (it <= 7) "PASS" else if (it <= 9) "VETO" else "WARN") }
        val s = LanaGoldVoice.speak(LanaGoldReport(1000L, 12, 12, 0, roles), 1000L + 7200)
        assertTrue(s, s.contains("2 ч назад") && s.contains("не свежий") && s.contains("за 7, против 2, остальные 3"))
        assertFalse(LanaGoldVoice.speak(LanaGoldReport(1000L, 12, 12, 0, roles), 1010L).contains("не свежий"))
    }
    @Test fun misheardNameStillGreets() {
        assertTrue(LanaSmallTalk.reply("Доброе утро ладно", "Сандик")!!.startsWith("Доброе утро"))
        assertNotNull(LanaSmallTalk.reply("ладно", "Сандик"))
        assertNull(LanaSmallTalk.reply("ладно расскажи про золото", "Сандик"))
    }
    @Test fun noiseAfterAWholePhraseDoesNotLoseIt() {
        val a = LanaSpeechAssembly()
        a.segment("что происходит с голдом", 0L); a.speechBegan()
        assertTrue(a.endContinuation(100L)); assertTrue(a.ready(100L))
        assertEquals("что происходит с голдом", a.take())
        a.segment("расскажи про", 0L); a.speechBegan()
        assertFalse(a.endContinuation(100L))
    }
    @Test fun remarksForClaudeAreCollected() {
        val turns = listOf(LanaLegacyTurn("user", "что с голдом"), LanaLegacyTurn("assistant", "Разрешаешь вызов?"))
        val item = LanaForClaude.extract("Плохой ответ!", turns)!!
        assertTrue(item.contains("что с голдом") && item.contains("Разрешаешь вызов?"))
        assertEquals("она говорит медленно", LanaForClaude.extract("Лана, запиши для Клода: она говорит медленно", emptyList()))
        assertEquals("проверь голос", LanaForClaude.extract("передай клоуду проверь голос", emptyList()))
        for (q in listOf("что такое ошибка", "расскажи про клод моне", "передай команде задание")) assertNull(q, LanaForClaude.extract(q, turns))
    }
    @Test fun remarkListIsBoundedAndReadable() {
        var s = "[]"
        s = LanaForClaude.added(s, "а"); s = LanaForClaude.added(s, "а")
        assertEquals(1, LanaForClaude.parse(s).size)
        repeat(150) { s = LanaForClaude.added(s, "n$it") }
        assertEquals(LanaForClaude.MAX, LanaForClaude.parse(s).size)
        assertTrue(LanaForClaude.message(listOf("а", "б"), 1149).contains("2. б"))
        assertEquals(emptyList<String>(), LanaForClaude.parse("сломано"))
    }
    @Test fun wholeQuestionsWaitLess() {
        val a = LanaSpeechAssembly()
        a.segment("Что происходит с золотом", 0L); assertFalse(a.ready(499L)); assertTrue(a.ready(500L)); a.clear()
        a.segment("что происходит на", 0L); assertFalse(a.ready(1399L)); a.clear()
        a.segment("расскажи про золото", 0L); assertFalse(a.ready(899L)); assertTrue(a.ready(900L))
    }
    @Test fun stopWordsWhileLanaTalks() {
        for (q in listOf("стоп", "Лана, хватит!", "остановись", "рынок сегодня стоп")) assertTrue(q, LanaStopWords.heard(q, "Рынок сегодня растёт"))
        assertFalse(LanaStopWords.heard("поставь стоп на уровне", "Поставь стоп на уровне 4000"))
        assertTrue(LanaStopWords.heard("хватит", "Поставь стоп на уровне 4000"))
        assertFalse(LanaStopWords.heard("рынок растёт", "Рынок растёт"))
    }
    private val live = """{"schema":"lana.gold.v2","now":1797954375,"read_only":true,"roles":{"Entry":"PASS","Flow":"UNKNOWN"},"report_at":1797954352,"decision":"NO_TRADE","candidate":false,"real_enabled":false,"bar_at":1797954300,"price":3608.58,"trades":{"captured_at":1797954339,"currency":"EUR","demo_only":true,"opened_total":42,"opened_today":0,"closed_total":42,"open_now":0,"unreadable":0,"wins":15,"losses":27,"net_total":-27.88,"closed_today":0,"net_today":0,"last_closed":{"closed_at":1797505315,"net":-3.07}}}"""
    @Test fun liveGoldIsSpokenFromRealFigures() {
        val s = LanaGoldLive.parse(live).status()
        for (part in listOf("новых входов пока не видит", "Золото сейчас 3608,58", "Сегодня сделок не было", "на демо 42 сделки: 15 в плюс, 27 в минус, итог минус 27,88 евро"))
            assertTrue(part + " / " + s, s.contains(part))
        assertEquals("На связи · 42 сделки", LanaGoldLive.parse(live).badge())
        assertTrue(LanaGoldLive.parse(live).forModel().contains("Entry: PASS"))
    }
    @Test fun staleOrMissingGoldIsNotCalledCurrent() {
        val stale = LanaGoldLive.parse(live.replace("1797954375", "1797980000"))
        assertTrue(stale.status().contains("устарел") && stale.price().contains("не свежая"))
        assertEquals("Данные устарели", stale.badge())
        val empty = LanaGoldLive.parse("""{"schema":"lana.gold.v2","now":1,"read_only":true,"report_error":"X"}""").status()
        assertTrue(empty, empty.contains("не удалось") && !empty.contains("Сегодня"))
        assertThrows(IllegalArgumentException::class.java) { LanaGoldLive.parse(live.replace("gold.v2", "gold.v9")) }
    }
    @Test fun goldQuestionKinds() {
        assertEquals(LanaGoldVoice.Ask.PRICE, LanaGoldVoice.kind("какая цена золота"))
        assertEquals(LanaGoldVoice.Ask.TRADES, LanaGoldVoice.kind("сколько сделок у голда"))
        assertEquals(LanaGoldVoice.Ask.STATUS, LanaGoldVoice.kind("Что происходит с золотом"))
        assertEquals(LanaGoldVoice.Ask.NONE, LanaGoldVoice.kind("GPT, разбери сделки голда"))
    }
    @Test fun goldAddressIsReadFromWhateverWasPasted() {
        for (s in listOf("sol-a-b.trycloudflare.com", " https://Sol-a-b.trycloudflare.com/ ", "Адрес сервера: https://sol-a-b.trycloudflare.com"))
            assertEquals(s, "https://sol-a-b.trycloudflare.com", LanaGoldLink.address(s))
        for (s in listOf("", "привет", "http://a.example.com", "localhost")) assertNull(s, LanaGoldLink.address(s))
    }
    @Test fun serverCommandCarriesOnlyTheHash() {
        val key = LanaGoldLink.newKey(); val command = LanaGoldLink.command(LanaGoldLink.hash(key))
        assertEquals(64, key.length); assertFalse(command.contains(key))
        assertTrue(command.contains("printf '%s\\n'") && command.contains("curl -fsSL \$B/install.py") && command.endsWith(LanaGoldLink.hash(key)))
        java.io.File("build/gold-command.txt").apply { parentFile?.mkdirs(); writeText(command) }
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", LanaGoldLink.hash("abc"))
    }
    @Test fun openTradeIsDescribedWithoutFakeZero() {
        val open = live.replace("\"opened_today\":0", "\"opened_today\":1").replace("\"open_now\":0", "\"open_now\":1")
            .replace("\"last_closed\"", "\"last\":{\"side\":\"SELL\",\"opened_at\":1797954000,\"price\":3612.0},\"last_closed\"")
        val s = LanaGoldLive.parse(open).status()
        assertTrue(s, s.contains("Сегодня 1 новая сделка. Сейчас в работе: 1. Цена прошла 3,42 в нашу сторону.") && !s.contains("ноль"))
        assertTrue(LanaGoldLive.parse(open.replace("SELL", "BUY")).status().contains("Цена ушла на 3,42 против нас."))
        assertTrue(LanaGoldLive.parse(live).tradesOnly().contains("Последняя закрыта 17 декабря, минус 3,07 евро"))
    }
    @Test fun talkingOverLanaStopsHerButHerEchoDoesNot() {
        val ear = LanaBargeIn()
        repeat(25) { assertFalse(ear.feed(if (it % 3 == 0) 1200.0 else 500.0)) }
        repeat(200) { assertFalse("echo $it", ear.feed(if (it % 4 == 0) 1500.0 else 600.0)) }
        assertFalse(ear.feed(6000.0)) // one click
        repeat(12) { ear.feed(700.0) }
        assertTrue((1..10).any { ear.feed(6000.0) })
        val quiet = LanaBargeIn(); repeat(100) { assertFalse(quiet.feed(200.0)) }
    }
    @Test fun softestFreeVoiceIsPickedAndOfflineTwinReplacesIt() {
        fun v(n: String, net: Boolean, q: Int = 400) = LanaVoicePick.V(n, net, q)
        val all = listOf(v("ru-RU-language", false), v("ru-ru-x-rud-network", true), v("ru-ru-x-ruc-local", false), v("ru-ru-x-ruc-network", true), v("ru-ru-x-dfc-local", false), v("ru-ru-x-dfc-network", true))
        assertEquals("ru-ru-x-dfc-network", LanaVoicePick.pick(all, null, true)!!.name)
        assertEquals("ru-ru-x-ruc-local", LanaVoicePick.pick(all, "ru-ru-x-ruc-network", false)!!.name)
        assertEquals("ru-ru-x-rud-network", LanaVoicePick.pick(all, "ru-ru-x-rud-network", true)!!.name)
        assertEquals(listOf("dfc", "ruc", "rud"), LanaVoicePick.choices(all).map { it.name.split('-')[3] })
        assertEquals("ru-default", LanaVoicePick.pick(listOf(v("ru-default", false)), null, false)!!.name)
        assertNull(LanaVoicePick.pick(emptyList(), null, true))
    }
    @Test fun sentencesKeepTheWholeText() {
        val text = "Привет! Золото сейчас 3608,58. Всего 42 сделки: 15 в плюс, т. е. мало. Да?"
        assertEquals(text, LanaVoicePick.sentences(text).joinToString(" "))
        assertTrue(LanaVoicePick.sentences(text).size in 3..4)
    }
}
