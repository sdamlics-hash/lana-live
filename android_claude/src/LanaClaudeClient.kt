package ai.dreibus.lanalive

import java.net.HttpURLConnection
import java.net.URL

/** One direct Claude call. The key is a parameter: it is never stored, logged or retried here. */
internal class LanaClaudeClient(
    private val transport: (url: String, headers: Map<String, String>, body: String) -> Pair<Int, String> = ::httpPost,
) {
    /** Returns Claude's text. Throws IllegalStateException with a short Russian reason. No automatic retry. */
    fun ask(apiKey: String, model: String, system: String, text: String, maxTokens: Int = 1024): String {
        if (apiKey.isBlank()) throw IllegalStateException("Ключ Claude не задан.")
        return askBody(apiKey, LanaClaudeMessage.request(model, system, text, maxTokens))
    }

    /** Same as ask, with a ready request body. */
    fun askBody(apiKey: String, body: String): String {
        if (apiKey.isBlank()) throw IllegalStateException("Ключ Claude не задан.")
        val headers = mapOf(
            "x-api-key" to apiKey,
            "anthropic-version" to LanaClaudeMessage.VERSION,
            "content-type" to "application/json",
        )
        val (status, raw) = try {
            transport(LanaClaudeMessage.ENDPOINT, headers, body)
        } catch (_: java.net.SocketTimeoutException) {
            throw IllegalStateException("Claude не ответил вовремя. Повтор вручную.")
        } catch (_: java.io.IOException) {
            throw IllegalStateException("Нет связи с Claude. Повтор вручную.")
        }
        if (status in 200..299) return LanaClaudeMessage.answer(raw)
        val type = runCatching { org.json.JSONObject(raw).optJSONObject("error")?.optString("type").orEmpty() }.getOrDefault("")
        throw IllegalStateException(LanaClaudeMessage.describeError(type.ifEmpty { statusType(status) }))
    }

    private fun statusType(status: Int) = when (status) {
        401, 403 -> "authentication_error"
        429 -> "rate_limit_error"
        400 -> "invalid_request_error"
        else -> "api_error"
    }

    companion object {
        const val MAX_BYTES = 1_000_000
        fun httpPost(url: String, headers: Map<String, String>, body: String): Pair<Int, String> {
            val c = URL(url).openConnection() as HttpURLConnection
            try {
                c.requestMethod = "POST"
                c.connectTimeout = 8000
                c.readTimeout = 15000
                c.instanceFollowRedirects = false
                c.doOutput = true
                headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
                c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val code = c.responseCode
                val stream = if (code in 200..299) c.inputStream else c.errorStream
                val bytes = stream?.use { it.readNBytes(MAX_BYTES) } ?: ByteArray(0)
                return code to String(bytes, Charsets.UTF_8)
            } finally { c.disconnect() }
        }
    }
}
