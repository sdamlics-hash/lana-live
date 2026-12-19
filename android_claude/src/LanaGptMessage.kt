package ai.dreibus.lanalive

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Pure request/response logic for a direct OpenAI chat call. No network, no key here. */
internal object LanaGptMessage {
    const val ENDPOINT = "https://api.openai.com/v1/chat/completions"
    const val MAX_ANSWER_CHARS = 8000

    fun request(model: String, system: String, turns: List<Pair<String, String>>, question: String, maxTokens: Int = 250): String {
        require(model.isNotBlank()) { "model" }
        require(question.isNotBlank()) { "text" }
        require(maxTokens in 1..4096) { "max_tokens" }
        val messages = JSONArray()
        if (system.isNotBlank()) messages.put(JSONObject().put("role", "system").put("content", system))
        for ((role, text) in turns.takeLast(LanaClaudeMessage.MAX_TURNS)) {
            if ((role != "user" && role != "assistant") || text.isBlank()) continue
            messages.put(JSONObject().put("role", role).put("content", text.take(LanaClaudeMessage.MAX_TURN_CHARS)))
        }
        messages.put(JSONObject().put("role", "user").put("content", question.take(LanaClaudeMessage.MAX_TURN_CHARS)))
        return JSONObject().put("model", model).put("max_tokens", maxTokens).put("messages", messages).toString()
    }

    fun answer(raw: String): String {
        val json = try { JSONObject(raw) } catch (_: JSONException) { throw IllegalStateException("Ответ GPT не разобран.") }
        json.optJSONObject("error")?.let { throw IllegalStateException(describeError(it.optString("type"), it.optString("code"))) }
        val text = json.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")?.optString("content").orEmpty().trim()
        if (text.isEmpty()) throw IllegalStateException("GPT прислал пустой ответ.")
        return if (text.length > MAX_ANSWER_CHARS) text.take(MAX_ANSWER_CHARS) else text
    }

    fun describeError(type: String, code: String = ""): String = when {
        code == "insufficient_quota" -> "На счёте OpenAI нет денег или исчерпан лимит."
        code == "invalid_api_key" || type == "authentication_error" -> "Ключ OpenAI не принят."
        type == "rate_limit_error" || code == "rate_limit_exceeded" -> "OpenAI просит подождать: превышен лимит запросов."
        type == "invalid_request_error" -> "Запрос к OpenAI отклонён как неверный."
        type == "server_error" -> "OpenAI сейчас перегружен. Повтор вручную."
        else -> "OpenAI вернул ошибку."
    }

    fun statusError(status: Int, raw: String): String {
        val e = runCatching { JSONObject(raw).optJSONObject("error") }.getOrNull()
        val type = e?.optString("type").orEmpty(); val code = e?.optString("code").orEmpty()
        if (type.isNotEmpty() || code.isNotEmpty()) return describeError(type, code)
        return when (status) { 401, 403 -> describeError("authentication_error"); 429 -> describeError("rate_limit_error"); 400 -> describeError("invalid_request_error"); else -> describeError("server_error") }
    }
}
