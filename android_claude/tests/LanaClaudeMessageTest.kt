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
