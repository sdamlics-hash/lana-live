package ai.dreibus.lanalive

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.time.LocalDate

/** Free (non-rule) questions go to Claude when a key exists and the daily budget allows; otherwise, or on any failure,
 *  the local model answers. One attempt, no retry. */
internal object LanaClaudeRoute {
    const val MODEL = "claude-sonnet-5-5"
    const val GPT_MODEL = "gpt-4.1-mini"
    const val ANSWER_TOKENS = 250
    const val MAX_CALLS = 100
    const val MAX_TOKENS = 30_000
    const val SYSTEM = "Ты Лана, голосовой помощник владельца. Отвечай по-русски, коротко и по делу: 1–3 предложения, без списков и без разметки, чтобы ответ удобно озвучить. Если не знаешь, скажи об этом честно."

    fun ask(
        context: Context,
        question: String,
        previous: List<LanaLegacyTurn>,
        complete: (String?, String?) -> Unit,
        diagnostic: (String) -> Unit,
        fallback: () -> LanaConversationRuntime.Cancel,
    ): LanaConversationRuntime.Cancel {
        val claudeKey = runCatching { LanaClaudeKeyStore(context).load() }.getOrNull()
        val gptKey = if (claudeKey == null) runCatching { LanaClaudeKeyStore(context, "gpt").load() }.getOrNull() else null
        val key = claudeKey ?: gptKey ?: return fallback()
        val gpt = claudeKey == null
        val name = if (gpt) "GPT" else "Claude"
        val prefs = context.getSharedPreferences("lana_claude_v1", Context.MODE_PRIVATE)
        val budgetKey = if (gpt) "gpt_budget" else "budget"
        val budget = LanaClaudeBudget.restore(prefs.getString(budgetKey, "") ?: "", MAX_CALLS, MAX_TOKENS)
        val denied = budget.claim(LocalDate.now().toString(), ANSWER_TOKENS)
        if (denied != null) { runCatching { diagnostic("$name пропущен: $denied Отвечает локальная модель.") }; return fallback() }
        prefs.edit().putString(budgetKey, budget.state()).apply()
        val main = Handler(Looper.getMainLooper())
        val cancelled = java.util.concurrent.atomic.AtomicBoolean(false)
        val inner = java.util.concurrent.atomic.AtomicReference<LanaConversationRuntime.Cancel?>(null)
        val started = SystemClock.elapsedRealtime()
        Thread {
            val result = runCatching {
                val turns = previous.map { it.role to it.content }
                if (gpt) LanaGptClient().askBody(key, LanaGptMessage.request(GPT_MODEL, SYSTEM, turns, question, ANSWER_TOKENS))
                else LanaClaudeClient().askBody(key, LanaClaudeMessage.requestWithHistory(MODEL, SYSTEM, turns, question, ANSWER_TOKENS))
            }
            main.post {
                if (cancelled.get()) return@post
                val ms = SystemClock.elapsedRealtime() - started
                result.onSuccess { runCatching { diagnostic("Ответ $name: $ms мс") }; complete(it, null) }
                    .onFailure { runCatching { diagnostic("$name не ответил ($ms мс): " + (it.message ?: "ошибка") + " Отвечает локальная модель.") }; inner.set(fallback()) }
            }
        }.apply { isDaemon = true; this.name = "LanaClaudeAsk" }.start()
        return LanaConversationRuntime.Cancel { cancelled.set(true); inner.get()?.cancel() }
    }
}
