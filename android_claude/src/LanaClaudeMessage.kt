package ai.dreibus.lanalive

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Pure request/response logic for a direct Claude call. No network, no key storage here. */
internal object LanaClaudeMessage {
    const val ENDPOINT = "https://api.anthropic.com/v1/messages"
    const val VERSION = "2023-06-01"
    const val MAX_ANSWER_CHARS = 8000
    const val MAX_TURNS = 6
    const val MAX_TURN_CHARS = 1500

    fun request(model: String, system: String, userText: String, maxTokens: Int = 1024, fast: Boolean = true): String {
        require(model.isNotBlank()) { "model" }
        require(userText.isNotBlank()) { "text" }
        require(maxTokens in 1..4096) { "max_tokens" }
        val messages = JSONArray().put(JSONObject().put("role", "user").put("content", userText))
        val body = JSONObject().put("model", model).put("max_tokens", maxTokens).put("messages", messages)
        if (system.isNotBlank()) body.put("system", system)
        // Sonnet 5.5 thinks up front by default (slow). "between_tools" is its lowest setting: no up-front thinking.
        if (fast) body.put("thinking", JSONObject().put("type", "between_tools"))
        return body.toString()
    }

    /** Conversation request: last turns (role "user"/"assistant") plus the new question; roles are made to alternate. */
    fun requestWithHistory(model: String, system: String, turns: List<Pair<String, String>>, question: String, maxTokens: Int = 300, fast: Boolean = true): String {
        require(model.isNotBlank()) { "model" }
        require(question.isNotBlank()) { "text" }
        require(maxTokens in 1..4096) { "max_tokens" }
        val merged = ArrayList<Pair<String, String>>()
        for ((role, text) in turns.takeLast(MAX_TURNS)) {
            if ((role != "user" && role != "assistant") || text.isBlank()) continue
            if (merged.isNotEmpty() && merged.last().first == role) merged[merged.size - 1] = role to (merged.last().second + "\n" + text)
            else merged.add(role to text)
        }
        while (merged.isNotEmpty() && merged.first().first != "user") merged.removeAt(0)
        if (merged.isNotEmpty() && merged.last().first == "user") merged[merged.size - 1] = "user" to (merged.last().second + "\n" + question)
        else merged.add("user" to question)
        val messages = JSONArray()
        for ((role, text) in merged) messages.put(JSONObject().put("role", role).put("content", text.take(MAX_TURN_CHARS)))
        val body = JSONObject().put("model", model).put("max_tokens", maxTokens).put("messages", messages)
        if (system.isNotBlank()) body.put("system", system)
        // Sonnet 5.5 thinks up front by default (slow). "between_tools" is its lowest setting: no up-front thinking.
        if (fast) body.put("thinking", JSONObject().put("type", "between_tools"))
        return body.toString()
    }

    /** Returns the joined text blocks, or throws IllegalStateException with a short Russian reason. */
    fun answer(raw: String): String {
        val json = try { JSONObject(raw) } catch (_: JSONException) { throw IllegalStateException("Ответ Claude не разобран.") }
        if (json.optString("type") == "error") throw IllegalStateException(describeError(json.optJSONObject("error")?.optString("type").orEmpty()))
        val content = json.optJSONArray("content") ?: throw IllegalStateException("В ответе Claude нет текста.")
        val out = StringBuilder()
        for (i in 0 until content.length()) {
            val block = content.optJSONObject(i) ?: continue
            if (block.optString("type") == "text") out.append(block.optString("text"))
        }
        val text = out.toString().trim()
        if (text.isEmpty()) throw IllegalStateException("Claude прислал пустой ответ.")
        return if (text.length > MAX_ANSWER_CHARS) text.take(MAX_ANSWER_CHARS) else text
    }

    fun describeError(type: String): String = when (type) {
        "authentication_error", "permission_error" -> "Ключ Claude не принят."
        "rate_limit_error" -> "Claude просит подождать: превышен лимит запросов."
        "overloaded_error", "api_error" -> "Claude сейчас перегружен. Повтор вручную."
        "invalid_request_error" -> "Запрос к Claude отклонён как неверный."
        else -> "Claude вернул ошибку."
    }
}
