package ai.dreibus.lanalive

import org.json.JSONObject

/** Extracts display status from the GOLD V25 report without retaining account or signal data. */
internal data class LanaGoldReport(
    val asOfSeconds: Long,
    val invoked: Int,
    val evaluated: Int,
    val verified: Int,
    val roles: List<Role>,
) {
    data class Role(val name: String, val decision: String)

    companion object {
        const val MAX_BYTES = 128 * 1024
        private val requiredRoles = setOf("Broker", "Flow", "News", "Scanner", "Regime",
            "Investigator", "Entry", "Risk", "Budget", "Exit", "TimeMachine", "Alerts")
        private val decisions = setOf("PASS", "WARN", "VETO", "UNKNOWN", "AWAITING")

        fun parse(source: String): LanaGoldReport {
            val root = JSONObject(source)
            require(root.getString("version") == "V25" && root.getString("environment") == "DEMO")
            require(root.get("read_only") == true && root.get("trading_enabled") == false)
            require(root.get("orders_sent") == 0)
            val timestamp = root.getLong("asof")
            require(timestamp in 1L..4_102_444_800L)
            val counts = root.getJSONObject("role_counts")
            fun count(name: String) = counts.getInt(name).also { require(it in 0..12) }
            val entries = root.getJSONArray("roles")
            require(entries.length() == 12)
            val roles = (0 until entries.length()).map { index ->
                val row = entries.getJSONObject(index)
                val name = row.getString("role")
                val decision = row.getString("decision")
                require(decision in decisions)
                Role(name, decision)
            }
            require(roles.map { it.name }.toSet() == requiredRoles)
            return LanaGoldReport(timestamp, count("invoked_this_pass"),
                count("evaluated_this_pass"), count("live_evidence_verified"), roles)
        }
    }
}
