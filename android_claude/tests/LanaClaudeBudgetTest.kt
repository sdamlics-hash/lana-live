package ai.dreibus.lanalive
import org.junit.Assert.*
import org.junit.Test
class LanaClaudeBudgetTest {
    @Test fun stopsAtCallLimitAndResetsNextDay() {
        val b = LanaClaudeBudget(maxCalls = 2, maxTokens = 1000)
        assertNull(b.claim("d1", 10)); assertNull(b.claim("d1", 10))
        assertNotNull(b.claim("d1", 10))
        assertNull(b.claim("d2", 10))
    }
    @Test fun stopsAtTokenLimit() {
        val b = LanaClaudeBudget(maxCalls = 10, maxTokens = 100)
        assertNull(b.claim("d", 60))
        assertNotNull(b.claim("d", 60))
        assertNull(b.claim("d", 40))
    }
    @Test fun rejectedClaimIsNotCounted() {
        val b = LanaClaudeBudget(maxCalls = 5, maxTokens = 50)
        assertNotNull(b.claim("d", 60))
        assertEquals("d|0|0", b.state())
    }
    @Test fun restoreSurvivesBadStateAndKeepsCounts() {
        val b = LanaClaudeBudget(maxCalls = 3, maxTokens = 100); b.claim("d", 10)
        val r = LanaClaudeBudget.restore(b.state(), 3, 100)
        assertEquals("d|1|10", r.state())
        for (bad in listOf("", "x", "d|a|b", "d|-1|0")) assertEquals("|0|0", LanaClaudeBudget.restore(bad).state())
    }
}
