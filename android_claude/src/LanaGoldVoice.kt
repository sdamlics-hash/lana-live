package ai.dreibus.lanalive

import android.content.Context
import android.net.Uri

/** Spoken GOLD status: first from the owner's server, then from the report file picked with the gold ingot. Read-only; no model, no trading. */
internal object LanaGoldVoice {
    const val PATH = "/v1/lana/gold"
    const val STALE_SECONDS = 3600L
    const val NO_REPORT = "Живых данных GOLD у меня пока нет: бот ко мне не подключён. Нажми на золотой слиток и выбери файл отчёта, тогда расскажу, что там."
    const val BAD_REPORT = "Файл отчёта GOLD не открылся или повреждён. Нажми на золотой слиток и выбери свежий."

    private val gold = Regex("(^| )(голд|голда|голде|голду|голдом|gold|голод|голода|голоду|голодом|золото|золота|золоту|золотом|золоте|апостол|апостолы|апостолов|апостолами)( |$)")
    private val status = Regex("(что происходит|происходит|как дела|что там|что у нас|что с|как там|статус|состояние|проверь|проверить|посмотри|отчет|работает ли|как работает)")
    private val otherTopic = Regex("(код|ошибк|напиши|объясни|стратег|сценари|цена|курс|почему|запомни|задач|открой)")

    /** Only short "how is GOLD doing" questions; anything about code, strategy or price goes to the model. */
    fun isStatusRequest(question: String): Boolean {
        val q = LanaSmallTalk.normalize(question)
        return q.split(' ').size <= 12 && gold.containsMatchIn(q) && status.containsMatchIn(q) && !otherTopic.containsMatchIn(q)
    }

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

    /** Read-only GET to the owner's own saved server, with that server's own key. Null when it has no GOLD report. */
    private fun fromServer(context: Context): LanaGoldReport? = runCatching {
        val (address, token) = LanaConnectionVault(context).load() ?: return null
        val c = java.net.URL(LanaConnectionStatus.root(address) + PATH).openConnection() as javax.net.ssl.HttpsURLConnection
        try {
            c.connectTimeout = 4000; c.readTimeout = 5000; c.instanceFollowRedirects = false; c.useCaches = false
            c.setRequestProperty("Authorization", "Bearer $token"); c.setRequestProperty("Accept", "application/json")
            if (c.responseCode != 200) return null
            LanaGoldReport.parse(String(c.inputStream.use { read(it) }, Charsets.UTF_8))
        } finally { c.disconnect() }
    }.getOrNull()

    private fun read(input: java.io.InputStream): ByteArray {
        val out = java.io.ByteArrayOutputStream(); val buffer = ByteArray(8192)
        while (true) { val n = input.read(buffer); if (n < 0) break; out.write(buffer, 0, n); require(out.size() <= LanaGoldReport.MAX_BYTES) }
        return out.toByteArray()
    }

    fun answer(context: Context, nowSeconds: Long): String {
        fromServer(context)?.let { return speak(it, nowSeconds) }
        val source = context.getSharedPreferences("lana_gold_report", Context.MODE_PRIVATE).getString("source", null) ?: return NO_REPORT
        return runCatching {
            val bytes = context.contentResolver.openInputStream(Uri.parse(source))!!.use { read(it) }
            speak(LanaGoldReport.parse(String(bytes, Charsets.UTF_8)), nowSeconds)
        }.getOrDefault(BAD_REPORT)
    }
}
