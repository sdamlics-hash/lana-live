package ai.dreibus.lanalive
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
class LanaClaudeMessageTest {
    @Test fun requestHasModelMessagesAndNoKey() {
        val json = JSONObject(LanaClaudeMessage.request("m-1", "Ты Лана.", "Привет", 256))
        assertEquals("m-1", json.getString("model"))
        assertEquals(256, json.getInt("max_tokens"))
        assertEquals("Ты Лана.", json.getString("system"))
        assertEquals("Привет", json.getJSONArray("messages").getJSONObject(0).getString("content"))
        assertFalse(json.toString().contains("key"))
    }
    @Test fun requestRejectsBadInput() {
        for (call in listOf({ LanaClaudeMessage.request("", "", "x") }, { LanaClaudeMessage.request("m", "", " ") }, { LanaClaudeMessage.request("m", "", "x", 0) })) {
            try { call(); fail("must reject") } catch (_: IllegalArgumentException) {}
        }
    }
    @Test fun answerJoinsTextBlocksAndSkipsOthers() {
        val raw = """{"content":[{"type":"text","text":"Один "},{"type":"thinking","text":"скрыто"},{"type":"text","text":"два"}]}"""
        assertEquals("Один два", LanaClaudeMessage.answer(raw))
    }
    @Test fun answerMapsErrorsAndBadBodies() {
        val err = """{"type":"error","error":{"type":"rate_limit_error","message":"x"}}"""
        try { LanaClaudeMessage.answer(err); fail() } catch (e: IllegalStateException) { assertTrue(e.message!!.contains("лимит")) }
        for (bad in listOf("not json", """{"content":[]}""", """{"content":[{"type":"text","text":"  "}]}""")) {
            try { LanaClaudeMessage.answer(bad); fail() } catch (_: IllegalStateException) {}
        }
    }
    @Test fun answerIsBounded() {
        val long = "a".repeat(LanaClaudeMessage.MAX_ANSWER_CHARS + 50)
        assertEquals(LanaClaudeMessage.MAX_ANSWER_CHARS, LanaClaudeMessage.answer("""{"content":[{"type":"text","text":"$long"}]}""").length)
    }
}
class LanaClaudeHistoryTest {
    @Test fun historyAlternatesStartsWithUserAndEndsWithQuestion() {
        val turns = listOf("assistant" to "лишнее начало", "user" to "Привет", "user" to "Как дела", "assistant" to "Хорошо", "system" to "x", "assistant" to "")
        val json = JSONObject(LanaClaudeMessage.requestWithHistory("m", "s", turns, "Что нового?"))
        val m = json.getJSONArray("messages")
        assertEquals("user", m.getJSONObject(0).getString("role"))
        assertEquals("Привет\nКак дела", m.getJSONObject(0).getString("content"))
        assertEquals("assistant", m.getJSONObject(1).getString("role"))
        assertEquals("user", m.getJSONObject(m.length() - 1).getString("role"))
        assertEquals("Что нового?", m.getJSONObject(m.length() - 1).getString("content"))
        for (i in 1 until m.length()) assertNotEquals(m.getJSONObject(i - 1).getString("role"), m.getJSONObject(i).getString("role"))
    }
    @Test fun emptyHistoryGivesSingleUserMessage() {
        val m = JSONObject(LanaClaudeMessage.requestWithHistory("m", "", emptyList(), "Вопрос")).getJSONArray("messages")
        assertEquals(1, m.length())
    }
    @Test fun historyIsBounded() {
        val turns = (1..20).flatMap { listOf("user" to "в$it", "assistant" to "о$it") }
        val m = JSONObject(LanaClaudeMessage.requestWithHistory("m", "", turns, "q")).getJSONArray("messages")
        assertTrue(m.length() <= LanaClaudeMessage.MAX_TURNS + 1)
    }
    @Test fun fastModeTurnsOffUpFrontThinkingAndPlainModeDoesNot() {
        val fast = JSONObject(LanaClaudeMessage.requestWithHistory("m", "s", emptyList(), "q"))
        assertEquals("between_tools", fast.getJSONObject("thinking").getString("type"))
        val plain = JSONObject(LanaClaudeMessage.requestWithHistory("m", "s", emptyList(), "q", fast = false))
        assertFalse(plain.has("thinking"))
        assertEquals("between_tools", JSONObject(LanaClaudeMessage.request("m", "s", "q")).getJSONObject("thinking").getString("type"))
    }
}
