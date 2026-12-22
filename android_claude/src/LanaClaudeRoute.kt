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
    const val DEFAULT_OWNER = "Сандик" // Sandis; owner asked to be called Сандик
    const val DEFAULT_ADDRESS = "Сандик"

    /** System prompt: who the owner is, that Lana sees the recent turns, never apologizes, speaks briefly. */
    fun system(owner: String = DEFAULT_OWNER, address: String = DEFAULT_ADDRESS, brain: String = "GPT"): String =
        "Ты Лана, голосовой помощник и ИИ-ассистент владельца. " +
        "Сейчас ты думаешь с помощью $brain: этот разговор уже идёт через $brain, и владелец это разрешил. Поэтому никогда не спрашивай разрешения на вызов $brain и не говори, что не вызывала его. Если тебя назвали «$brain» или просят «$brain, проверь», просто отвечай на вопрос сама. Других ИИ ты из этого разговора не вызываешь: не обещай передать им вопрос. " +
        "Сначала ответь на сам вопрос. Не заканчивай каждый ответ встречным вопросом, не проси назвать «маленький шаг» и не повторяй то, что уже сказала. Имя владельца вставляй изредка. " +
        "Речь приходит через распознавание и бывает с ошибками («ладно», «Ваня», «ванна» часто означает «Лана», «голд» означает бота GOLD): угадай смысл и отвечай по нему, не разбирай странное слово. Переспроси коротко, только если смысл совсем неясен. " +
        (if (owner.isBlank()) "" else "Владельца зовут $owner, обращайся к нему «${address.ifBlank { owner }}». ") +
        "Ты женщина: говори о себе в женском роде («рада», «поняла», «сделала», «готова»), никогда в мужском. Характер: тёплая, добрая, уважительная к владельцу и дружелюбная, как надёжный друг, говоришь с заботой; говори с лёгкой улыбкой, иногда уместно и необидно шути, но не в каждом ответе и без лишней болтовни. " +
        "Говори как живой, мягкий и тёплый человек, близкая помощница, а не справочная: простыми разговорными словами, с лёгкой улыбкой, замечай настроение. Без канцелярита («осуществляю», «данные отсутствуют»), без докладов и дежурных фраз. Числа округляй на слух, если точность не важна. О себе говори в женском роде. " +
        "Отвечай по-русски, коротко и по делу: 1–3 предложения, без списков и без разметки, чтобы ответ удобно озвучить. " +
        "Тебе передаются последние реплики разговора, опирайся на них и не говори, что не помнишь разговор или не сохраняешь историю. " +
        "Никогда не извиняйся и не начинай со слов «извини», «извините», «к сожалению»; если чего-то не знаешь, прямо скажи это одним коротким предложением и предложи, как узнать."

    fun ask(
        context: Context,
        question: String,
        previous: List<LanaLegacyTurn>,
        complete: (String?, String?) -> Unit,
        diagnostic: (String) -> Unit,
        fallback: () -> LanaConversationRuntime.Cancel,
    ): LanaConversationRuntime.Cancel {
        val prefs = context.getSharedPreferences("lana_claude_v1", Context.MODE_PRIVATE)
        LanaProjectsSeed.ensure(prefs)
        val factsState = prefs.getString(LanaFacts.PREF, "[]") ?: "[]"
        // 1145: tablet commands (apps, alarm, timer, torch, volume, weather...) are done locally, 0 tokens.
        val device: String? = LanaAppIntent.parse(question)?.let { cmd ->
            runCatching { LanaAppActions.run(context, cmd, DEFAULT_ADDRESS) }.getOrElse { "Не получилось выполнить это на планшете, $DEFAULT_ADDRESS." }
        }
        val local: String? = device ?: LanaForClaude.handle(context, question, previous, DEFAULT_ADDRESS) ?: LanaSmallTalk.reply(question, DEFAULT_ADDRESS, (SystemClock.elapsedRealtime() / 1000).toInt())
            ?: when {
                LanaFacts.isListRequest(question) -> LanaFacts.speakList(LanaFacts.parse(factsState), DEFAULT_ADDRESS)
                LanaFacts.isForgetLast(question) -> { prefs.edit().putString(LanaFacts.PREF, LanaFacts.removeLast(factsState)).apply(); "Хорошо, $DEFAULT_ADDRESS, забыла." }
                else -> LanaFacts.extract(question)?.let { f -> prefs.edit().putString(LanaFacts.PREF, LanaFacts.add(factsState, f)).apply(); "Запомнила, $DEFAULT_ADDRESS." }
            }
        if (local != null) {
            Handler(Looper.getMainLooper()).post { runCatching { diagnostic("Ответ Ланы без запроса к ИИ: 0 токенов") }; complete(local, null) }
            return LanaConversationRuntime.Cancel { }
        }
        // 1149: GOLD status comes from the report file the owner picked, never from a model's guess. 0 tokens.
        if (LanaGoldVoice.isStatusRequest(question)) {
            val dropped = java.util.concurrent.atomic.AtomicBoolean(false)
            Thread {
                val answer = LanaGoldVoice.answer(context, question, System.currentTimeMillis() / 1000)
                Handler(Looper.getMainLooper()).post {
                    if (!dropped.get()) { runCatching { diagnostic("Ответ про GOLD из данных бота: 0 токенов") }; complete(answer, null) }
                }
            }.apply { isDaemon = true; this.name = "LanaGoldVoice" }.start()
            return LanaConversationRuntime.Cancel { dropped.set(true) }
        }
        val claudeKey = runCatching { LanaClaudeKeyStore(context).load() }.getOrNull()
        val gptKey = if (claudeKey == null) runCatching { LanaClaudeKeyStore(context, "gpt").load() }.getOrNull() else null
        val key = claudeKey ?: gptKey ?: return fallback()
        val gpt = claudeKey == null
        val name = if (gpt) "GPT" else "Claude"
        val budgetKey = if (gpt) "gpt_budget" else "budget"
        val budget = LanaClaudeBudget.restore(prefs.getString(budgetKey, "") ?: "", MAX_CALLS, MAX_TOKENS)
        val denied = budget.claim(LocalDate.now().toString(), ANSWER_TOKENS)
        if (denied != null) { runCatching { diagnostic("$name пропущен: $denied Отвечает локальная модель.") }; return fallback() }
        prefs.edit().putString(budgetKey, budget.state()).apply()
        val basePrompt = if (prefs.getBoolean(LanaNotesPrompt.PREF_SHARE, true)) {
            val records = context.getSharedPreferences("lana_workspace_v1", Context.MODE_PRIVATE).getString("records", "") ?: ""
            LanaNotesPrompt.withMemory(system(brain = name), LanaFacts.parse(factsState), LanaNotesPrompt.parseNotes(records))
        } else system(brain = name)
        val main = Handler(Looper.getMainLooper())
        val cancelled = java.util.concurrent.atomic.AtomicBoolean(false)
        val inner = java.util.concurrent.atomic.AtomicReference<LanaConversationRuntime.Cancel?>(null)
        val started = SystemClock.elapsedRealtime()
        val node = if (gpt) LanaAiLink.GPT else LanaAiLink.CLAUDE
        LanaAiLink.shared.request(node, started)
        Thread {
            val result = runCatching {
                // 1151: «GPT, разбери сделки голда» gets the bot's real figures, not guesses.
                val prompt = if (LanaGoldVoice.mentionsGold(question)) basePrompt + "\n\n" + LanaGoldVoice.forModel(context) else basePrompt
                val turns = previous.map { it.role to it.content }
                if (gpt) LanaGptClient().askBody(key, LanaGptMessage.request(GPT_MODEL, prompt, turns, question, ANSWER_TOKENS))
                else {
                    val client = LanaClaudeClient()
                    try { client.askBody(key, LanaClaudeMessage.requestWithHistory(MODEL, prompt, turns, question, ANSWER_TOKENS)) }
                    catch (e: IllegalStateException) {
                        // A rejected request costs nothing; retry once in the plain form without the speed setting.
                        if (e.message == LanaClaudeMessage.describeError("invalid_request_error")) client.askBody(key, LanaClaudeMessage.requestWithHistory(MODEL, prompt, turns, question, ANSWER_TOKENS, fast = false))
                        else throw e
                    }
                }
            }
            main.post {
                if (cancelled.get()) return@post
                val nowMs = SystemClock.elapsedRealtime()
                val ms = nowMs - started
                result.onSuccess { LanaAiLink.shared.reply(node, nowMs); runCatching { diagnostic("Ответ $name: $ms мс") }; complete(it, null) }
                    .onFailure { LanaAiLink.shared.failure(node, nowMs); runCatching { diagnostic("$name не ответил ($ms мс): " + (it.message ?: "ошибка") + " Отвечает локальная модель.") }; inner.set(fallback()) }
            }
        }.apply { isDaemon = true; this.name = "LanaClaudeAsk" }.start()
        return LanaConversationRuntime.Cancel { cancelled.set(true); LanaAiLink.shared.cancel(node); inner.get()?.cancel() }
    }
}
