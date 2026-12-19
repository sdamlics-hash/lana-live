package ai.dreibus.lanalive

/** One direct OpenAI call. Key is a parameter; never stored, logged or retried here. */
internal class LanaGptClient(
    private val transport: (url: String, headers: Map<String, String>, body: String) -> Pair<Int, String> = LanaClaudeClient.Companion::httpPost,
) {
    fun askBody(apiKey: String, body: String): String {
        if (apiKey.isBlank()) throw IllegalStateException("Ключ OpenAI не задан.")
        val headers = mapOf("authorization" to "Bearer $apiKey", "content-type" to "application/json")
        val (status, raw) = try { transport(LanaGptMessage.ENDPOINT, headers, body) }
        catch (_: java.net.SocketTimeoutException) { throw IllegalStateException("GPT не ответил вовремя. Повтор вручную.") }
        catch (_: java.io.IOException) { throw IllegalStateException("Нет связи с OpenAI. Повтор вручную.") }
        if (status in 200..299) return LanaGptMessage.answer(raw)
        throw IllegalStateException(LanaGptMessage.statusError(status, raw))
    }
}
