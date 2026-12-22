package ai.dreibus.lanalive

import android.content.Context
import android.net.Uri

/** Spoken GOLD status: first from the owner's server, then from the report file picked with the gold ingot. Read-only; no model, no trading. */
internal object LanaGoldVoice {
    const val PATH = "/v1/lana/gold"
    const val STALE_SECONDS = 3600L
    const val BAD_REPORT = "Файл отчёта GOLD не открылся или повреждён. Нажми на золотой слиток и выбери свежий."

    /** Stems, because the recognizer joins words: «голдрейдинг», «голдтрейдинг», «золотом». */
    private val gold = Regex("(^| )((голд|gold|золот|апостол)\\S*|голод|голода|голоду|голодом)( |$)")
    private val status = Regex("(что происходит|происходит|как дела|что там|что у нас|что с|как там|статус|состояние|проверь|проверить|посмотри|отчет|работает ли|как работает)")

    private val money = Regex("(сделк|сделок|заработ|прибыл|убыт|итог|в плюс|в минус|результат)")
    private val price = Regex("(цена|цену|цене|курс|стоит|почем)")
    private val analysis = Regex("(код|ошибк|напиши|объясни|разбер|анализ|стратег|сценари|почему|зачем|совет|запомни|задач|открой|останови|запусти|вчера|недел|месяц)")

    enum class Ask { NONE, STATUS, TRADES, PRICE }

    /** Short questions the bot's own data answers; anything needing thought goes to the model together with that data. */
    fun kind(question: String): Ask {
        val q = LanaSmallTalk.normalize(question)
        if (q.split(' ').size > 12 || !gold.containsMatchIn(q) || analysis.containsMatchIn(q)) return Ask.NONE
        return when {
            price.containsMatchIn(q) -> Ask.PRICE
            money.containsMatchIn(q) -> Ask.TRADES
            status.containsMatchIn(q) -> Ask.STATUS
            else -> Ask.NONE
        }
    }
    fun isStatusRequest(question: String): Boolean = kind(question) != Ask.NONE
    fun mentionsGold(question: String): Boolean = gold.containsMatchIn(LanaSmallTalk.normalize(question))

    @Volatile var lastSpoken: String? = null
        private set

    fun speak(report: LanaGoldReport, nowSeconds: Long): String {
        val age = (nowSeconds - report.asOfSeconds).coerceAtLeast(0L)
        val ago = when {
            age < 120 -> "только что"
            age < 3600 -> "${age / 60} мин назад"
            age < 86_400 -> "${age / 3600} ч назад"
            else -> "${age / 86_400} дн. назад"
        }
        val pass = report.roles.count { it.decision == "PASS" }
        val veto = report.roles.count { it.decision == "VETO" }
        val rest = report.roles.size - pass - veto
        return "Отчёт GOLD составлен $ago" + (if (age >= STALE_SECONDS) ", он уже не свежий" else "") +
            ". Демо-счёт, ордеров не отправлено. Из ${report.roles.size} ролей: за $pass, против $veto, остальные $rest."
    }

    /** Read-only GET to the owner's own saved server, with that server's own key. Returns data or a plain reason. */
    fun live(context: Context): Pair<LanaGoldLive?, String> {
        val saved = LanaGoldConnect.saved(context)
            ?: return null to "GOLD ещё не подключён. Нажми на золотой слиток и выбери «Подключить сервер»."
        return fetch(saved.first, saved.second)
    }

    fun fetch(address: String, key: String): Pair<LanaGoldLive?, String> {
        return try {
            val c = java.net.URL(LanaConnectionStatus.root(address) + PATH).openConnection() as javax.net.ssl.HttpsURLConnection
            try {
                c.connectTimeout = 4000; c.readTimeout = 6000; c.instanceFollowRedirects = false; c.useCaches = false
                c.setRequestProperty("Authorization", "Bearer $key"); c.setRequestProperty("Accept", "application/json")
                when (val code = c.responseCode) {
                    200 -> LanaGoldLive.parse(String(c.inputStream.use { read(it) }, Charsets.UTF_8)).also { lastSpoken = it.status() } to ""
                    401, 403 -> null to "Сервер не принял ключ планшета, поэтому данных GOLD нет."
                    404 -> null to "На сервере ещё не включён мост к GOLD."
                    else -> null to "Сервер GOLD ответил ошибкой $code."
                }
            } finally { c.disconnect() }
        } catch (_: java.io.IOException) { null to "Сервер GOLD сейчас не отвечает. Возможно, сменился его адрес."
        } catch (_: Exception) { null to "На сервере ещё не включён мост к GOLD: выполни там команду из шага 1." }
    }

    fun forModel(context: Context): String = live(context).let { (data, reason) -> data?.forModel() ?: "Живых данных бота GOLD сейчас нет: $reason Скажи об этом прямо и ничего не придумывай." }
    fun badge(context: Context): String? = live(context).first?.badge()

    private fun read(input: java.io.InputStream): ByteArray {
        val out = java.io.ByteArrayOutputStream(); val buffer = ByteArray(8192)
        while (true) { val n = input.read(buffer); if (n < 0) break; out.write(buffer, 0, n); require(out.size() <= LanaGoldReport.MAX_BYTES) }
        return out.toByteArray()
    }

    fun answer(context: Context, question: String, nowSeconds: Long): String {
        val (data, reason) = live(context)
        if (data != null) return when (kind(question)) {
            Ask.PRICE -> data.price()
            Ask.TRADES -> data.tradesOnly()
            else -> data.status()
        }
        val source = context.getSharedPreferences("lana_gold_report", Context.MODE_PRIVATE).getString("source", null) ?: return reason
        return runCatching {
            val bytes = context.contentResolver.openInputStream(Uri.parse(source))!!.use { read(it) }
            speak(LanaGoldReport.parse(String(bytes, Charsets.UTF_8)), nowSeconds)
        }.getOrDefault(BAD_REPORT)
    }
}
