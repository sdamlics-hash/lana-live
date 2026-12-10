package ai.dreibus.lanalive

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class LanaGoldReportTest {
    private fun report() = JSONObject()
        .put("version", "V25").put("environment", "DEMO")
        .put("read_only", true).put("trading_enabled", false).put("orders_sent", 0)
        .put("asof", 1796901600L)
        .put("role_counts", JSONObject().put("invoked_this_pass", 12)
            .put("evaluated_this_pass", 4).put("live_evidence_verified", 2))
        .put("roles", JSONArray(listOf("Broker", "Flow", "News", "Scanner", "Regime",
            "Investigator", "Entry", "Risk", "Budget", "Exit", "TimeMachine", "Alerts")
            .map { JSONObject().put("role", it).put("decision", "AWAITING") }))

    @Test fun preservesSeparateCountsFromTheReport() {
        val status = LanaGoldReport.parse(report().toString())
        assertEquals(12, status.invoked)
        assertEquals(4, status.evaluated)
        assertEquals(2, status.verified)
        assertEquals(12, status.roles.size)
        assertEquals(1796901600L, status.asOfSeconds)
    }

    @Test fun rejectsOrderEnabledAndMalformedReports() {
        listOf(report().put("environment", "LIVE"), report().put("orders_sent", 1),
            report().put("trading_enabled", true), report().put("roles", JSONArray())).forEach {
            assertThrows(IllegalArgumentException::class.java) { LanaGoldReport.parse(it.toString()) }
        }
    }
}
