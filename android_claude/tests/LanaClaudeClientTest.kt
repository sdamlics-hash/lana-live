package ai.dreibus.lanalive
import org.junit.Assert.*
import org.junit.Test
class LanaClaudeClientTest {
    private val ok = """{"content":[{"type":"text","text":"Привет"}]}"""
    @Test fun sendsKeyHeaderToFixedEndpointAndReturnsText() {
        var seenUrl = ""; var seen = emptyMap<String, String>(); var calls = 0
        val client = LanaClaudeClient { url, h, _ -> calls++; seenUrl = url; seen = h; 200 to ok }
        assertEquals("Привет", client.ask("k-test", "m", "", "Привет"))
        assertEquals(LanaClaudeMessage.ENDPOINT, seenUrl)
        assertEquals("k-test", seen["x-api-key"])
        assertEquals(1, calls)
    }
    @Test fun blankKeyNeverReachesNetwork() {
        var calls = 0
        try { LanaClaudeClient { _, _, _ -> calls++; 200 to ok }.ask(" ", "m", "", "x"); fail() } catch (_: IllegalStateException) {}
        assertEquals(0, calls)
    }
    @Test fun httpErrorsMapWithoutRetryAndWithoutKeyInMessage() {
        for ((code, word) in listOf(401 to "Ключ", 429 to "лимит", 400 to "неверный", 500 to "перегружен")) {
            var calls = 0
            try { LanaClaudeClient { _, _, _ -> calls++; code to "{}" }.ask("secret-key", "m", "", "x"); fail() }
            catch (e: IllegalStateException) { assertTrue(e.message!!.contains(word)); assertFalse(e.message!!.contains("secret-key")) }
            assertEquals(1, calls)
        }
    }
    @Test fun networkFailuresBecomeShortMessages() {
        for (ex in listOf(java.net.SocketTimeoutException(), java.io.IOException())) {
            try { LanaClaudeClient { _, _, _ -> throw ex }.ask("k", "m", "", "x"); fail() } catch (e: IllegalStateException) { assertTrue(e.message!!.contains("Повтор вручную")) }
        }
    }
}
