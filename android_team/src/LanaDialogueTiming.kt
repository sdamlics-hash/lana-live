package ai.dreibus.lanalive

/** Monotonic client timings only. No inference about provider computation or model quality. */
internal data class LanaDialogueTiming(
    val queuedAt: Long, val startedAt: Long, val finishedAt: Long,
    val historyPairs: Int, val success: Boolean
) {
    init {
        require(queuedAt >= 0 && startedAt >= queuedAt && finishedAt >= startedAt)
        require(historyPairs in 0..8)
    }
    fun report(): String = "dialogue queue_ms=${startedAt-queuedAt} request_ms=${finishedAt-startedAt} " +
        "local_pairs=$historyPairs result=${if (success) "ok" else "error"}"
}

/** Monotonic client-side speech timings; never contains audio, text, URL or token. */
internal data class LanaSpeechTiming(
    val queuedAt: Long, val startedAt: Long, val receivedAt: Long, val success: Boolean
) {
    init { require(queuedAt >= 0 && startedAt >= queuedAt && receivedAt >= startedAt) }
    fun report(playbackAt: Long? = null): String {
        require(playbackAt == null || (success && playbackAt >= receivedAt))
        val base = "speech queue_ms=${startedAt-queuedAt} request_ms=${receivedAt-startedAt} result=${if (success) "ok" else "error"}"
        return if (playbackAt == null) base else base +
            " prepare_ms=${playbackAt-receivedAt} start_ms=${playbackAt-queuedAt}"
    }
}
