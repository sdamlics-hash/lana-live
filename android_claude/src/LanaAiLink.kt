package ai.dreibus.lanalive

/** Real link state of the three assistant nodes. Online only after a real reply; stars flow only during a request.
 *  Pure logic with an injected clock, no Android classes. Index: 0 ChatGPT, 1 Claude, 2 Gemini. */
internal class LanaAiLink {
    enum class Flow { NONE, TO_AI, TO_LANA }

    companion object {
        const val GPT = 0
        const val CLAUDE = 1
        const val GEMINI = 2
        const val ONLINE_WINDOW_MS = 6L * 60 * 60 * 1000
        const val PENDING_MAX_MS = 25_000L
        const val BURST_MS = 1_600L
        const val MIN_OUT_MS = 900L
        val shared = LanaAiLink()
    }

    private class Node { var okAt = -1L; var pendingAt = -1L; var requestAt = -1L; var replyAt = -1L; var failed = false }
    private val nodes = Array(3) { Node() }

    private fun node(i: Int) = nodes[i.coerceIn(0, 2)]

    @Synchronized fun request(i: Int, now: Long) { node(i).apply { pendingAt = now; requestAt = now; replyAt = -1 } }
    @Synchronized fun reply(i: Int, now: Long) { node(i).apply { pendingAt = -1; replyAt = now; okAt = now; failed = false } }
    @Synchronized fun failure(i: Int, now: Long) { node(i).apply { pendingAt = -1; failed = true } }

    /** The user interrupted: stop the stars, but do not change the online status. */
    @Synchronized fun cancel(i: Int) { node(i).pendingAt = -1 }

    @Synchronized fun online(i: Int, now: Long): Boolean {
        val n = node(i)
        return n.okAt >= 0 && !n.failed && now - n.okAt <= ONLINE_WINDOW_MS
    }

    /** Stars go to the assistant while the request is pending (at least MIN_OUT_MS so it is visible), then back for BURST_MS. */
    @Synchronized fun flow(i: Int, now: Long): Flow {
        val n = node(i)
        if (n.pendingAt >= 0 && now - n.pendingAt <= PENDING_MAX_MS) return Flow.TO_AI
        if (n.replyAt >= 0 && n.requestAt >= 0) {
            val backStart = maxOf(n.replyAt, n.requestAt + MIN_OUT_MS)
            if (now < backStart) return Flow.TO_AI
            if (now <= backStart + BURST_MS) return Flow.TO_LANA
        }
        return Flow.NONE
    }
}
