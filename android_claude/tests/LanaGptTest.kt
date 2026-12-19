package ai.dreibus.lanalive
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
class LanaGptTest {
    private val ok = """{"choices":[{"message":{"role":"assistant","content":" Привет "}}]}"""
    @Test fun requestHasSystemHistoryAndQuestion() {
        val m = JSONObject(LanaGptMessage.request("m", "sys", listOf("user" to "а", "assistant" to "б", "x" to "?"), "вопрос")).getJSONArray("messages")
        assertEquals("system", m.getJSONObject(0).getString("role"))
        assertEquals(4, m.length())
        assertEquals("вопрос", m.getJSONObject(3).getString("content"))
    }
    @Test fun answerParsesAndMapsErrors() {
        assertEquals("Привет", LanaGptMessage.answer(ok))
        for (bad in listOf("nope", """{"choices":[]}""", """{"choices":[{"message":{"content":" "}}]}""")) {
            try { LanaGptMessage.answer(bad); fail() } catch (_: IllegalStateException) {}
        }
        try { LanaGptMessage.answer("""{"error":{"type":"insufficient_quota","code":"insufficient_quota"}}"""); fail() } catch (e: IllegalStateException) { assertTrue(e.message!!.contains("нет денег")) }
    }
    @Test fun clientSendsBearerOnceAndMapsHttpErrors() {
        var calls = 0; var auth = ""
        assertEquals("Привет", LanaGptClient { _, h, _ -> calls++; auth = h["authorization"]!!; 200 to ok }.askBody("sk-test", "{}"))
        assertEquals("Bearer sk-test", auth); assertEquals(1, calls)
        for ((code, word) in listOf(401 to "Ключ", 429 to "лимит", 500 to "перегружен")) {
            try { LanaGptClient { _, _, _ -> code to "{}" }.askBody("sk-secret", "{}"); fail() }
            catch (e: IllegalStateException) { assertTrue(e.message!!.contains(word)); assertFalse(e.message!!.contains("sk-secret")) }
        }
        try { LanaGptClient { _, _, _ -> 200 to ok }.askBody(" ", "{}"); fail() } catch (_: IllegalStateException) {}
    }
}
