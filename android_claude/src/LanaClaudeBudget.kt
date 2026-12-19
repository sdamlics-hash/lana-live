package ai.dreibus.lanalive

/** Daily cap on Claude calls and output tokens. Pure logic: caller supplies the day and persists the state. */
internal class LanaClaudeBudget(
    private val maxCalls: Int = 30,
    private val maxTokens: Int = 20_000,
    private var day: String = "",
    private var calls: Int = 0,
    private var tokens: Int = 0,
) {
    init { require(maxCalls > 0 && maxTokens > 0) { "limits" } }

    /** Returns null if the call may go ahead and is counted, otherwise a short Russian reason. */
    fun claim(today: String, requestedTokens: Int): String? {
        if (today != day) { day = today; calls = 0; tokens = 0 }
        if (requestedTokens < 1) return "Неверный размер запроса."
        if (calls + 1 > maxCalls) return "Дневной лимит запросов к Claude исчерпан."
        if (tokens + requestedTokens > maxTokens) return "Дневной лимит объёма ответов Claude исчерпан."
        calls += 1; tokens += requestedTokens
        return null
    }

    fun state(): String = "$day|$calls|$tokens"

    companion object {
        fun restore(state: String, maxCalls: Int = 30, maxTokens: Int = 20_000): LanaClaudeBudget {
            val p = state.split("|")
            val c = p.getOrNull(1)?.toIntOrNull(); val t = p.getOrNull(2)?.toIntOrNull()
            return if (p.size == 3 && c != null && t != null && c >= 0 && t >= 0)
                LanaClaudeBudget(maxCalls, maxTokens, p[0], c, t)
            else LanaClaudeBudget(maxCalls, maxTokens)
        }
    }
}
