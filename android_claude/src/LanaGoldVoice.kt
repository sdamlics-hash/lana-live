package ai.dreibus.lanalive

import android.content.Context
import android.net.Uri

/** Spoken GOLD status from the report file the owner picked with the gold ingot. Read-only; no model, no trading. */
internal object LanaGoldVoice {
    const val STALE_SECONDS = 3600L
    const val NO_REPORT = "Живых данных GOLD у меня пока нет: бот ко мне не подключён. Нажми на золотой слиток и выбери файл отчёта, тогда расскажу, что там."
    const val BAD_REPORT = "Файл отчёта GOLD не открылся или повреждён. Нажми на золотой слиток и выбери свежий."

    private val gold = Regex("(^| )(голд|голда|голде|голду|голдом|gold|апостол|апостолы|апостолов|апостолами)( |$)")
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

    fun answer(context: Context, nowSeconds: Long): String {
        val source = context.getSharedPreferences("lana_gold_report", Context.MODE_PRIVATE).getString("source", null) ?: return NO_REPORT
        return runCatching {
            val bytes = context.contentResolver.openInputStream(Uri.parse(source))!!.use { input ->
                val out = java.io.ByteArrayOutputStream(); val buffer = ByteArray(8192)
                while (true) { val n = input.read(buffer); if (n < 0) break; out.write(buffer, 0, n); require(out.size() <= LanaGoldReport.MAX_BYTES) }
                out.toByteArray()
            }
            speak(LanaGoldReport.parse(String(bytes, Charsets.UTF_8)), nowSeconds)
        }.getOrDefault(BAD_REPORT)
    }
}
