package ai.dreibus.lanalive

import android.content.Context
import org.json.JSONArray

/** «Для Claude»: the owner's remarks and Lana's bad answers, kept on the tablet until he sends them himself. */
internal object LanaForClaude {
    const val PREF = "for_claude"
    const val MAX = 100
    const val MAX_LEN = 900
    @Volatile private var context: Context? = null

    private const val NAME = "(?:claude|клоду|клода|клод|клоуду|клоуда|клоуд|клауду|клауда|клауд)"
    private val note = Regex("^(?:(?:лана|ладно)[, ]+)?(?:запиши|скажи|передай|отправь|напиши)\\s+(?:для\\s+)?$NAME\\s*[:,—-]?\\s+(.+)$", RegexOption.IGNORE_CASE)
    private val bad = setOf("плохой ответ", "это плохой ответ", "это ошибка", "ответ неправильный", "неправильный ответ", "запиши ошибку", "это неправильно")

    fun install(value: Context) { context = value.applicationContext }

    /** The remark to store, or null. The last exchange is attached only to a "bad answer" phrase. */
    fun extract(question: String, previous: List<LanaLegacyTurn>): String? {
        note.matchEntire(question.trim())?.let { return it.groupValues[1].trim().take(MAX_LEN) }
        if (LanaSmallTalk.normalize(question).removePrefix("лана ") !in bad) return null
        val asked = previous.lastOrNull { it.role == "user" }?.content ?: return "Плохой ответ (вопрос не сохранился)"
        val said = previous.lastOrNull { it.role == "assistant" }?.content.orEmpty()
        return "Плохой ответ. Вопрос: «${asked.take(350)}» Ответ Ланы: «${said.take(450)}»"
    }

    fun parse(state: String): List<String> = try {
        val a = JSONArray(state); (0 until a.length()).mapNotNull { (a.opt(it) as? String)?.takeIf { s -> s.isNotBlank() } }
    } catch (_: Exception) { emptyList() }

    fun added(state: String, item: String): String {
        val list = parse(state)
        return JSONArray(if (list.lastOrNull() == item) list else (list + item).takeLast(MAX)).toString()
    }

    fun message(items: List<String>, version: Long): String =
        "Для Claude. Лана, сборка $version. Замечаний: ${items.size}.\n\n" + items.mapIndexed { i, s -> "${i + 1}. $s" }.joinToString("\n\n")

    fun prefs(c: Context) = c.getSharedPreferences("lana_claude_v1", Context.MODE_PRIVATE)

    fun handle(c: Context?, question: String, previous: List<LanaLegacyTurn>, owner: String): String? {
        val item = extract(question, previous) ?: return null
        val p = prefs(c ?: context ?: return null)
        val next = added(p.getString(PREF, "[]") ?: "[]", item)
        p.edit().putString(PREF, next).apply()
        return "Записала для Claude, $owner. В списке ${parse(next).size}. Отправить можно во вкладке «Память»."
    }
}
