package ai.dreibus.lanalive

import android.graphics.Color
import android.graphics.Typeface
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.TextView

/** Regroups the long Settings column into collapsible "chapters". Any surprise leaves the original column untouched. */
internal object LanaSettingsChapters {
    /** Pure: chapter start indices from anchor texts, or null when the layout is not what we expect. */
    fun split(texts: List<String>): List<Int>? {
        fun first(prefix: String) = texts.indexOfFirst { it.trim().startsWith(prefix, ignoreCase = true) }
        val a = first("Скачать локальную модель")
        val b = first("Импорт локальной модели")
        val c = texts.indexOfFirst { it.trim().equals("Как разговаривает Лана", ignoreCase = true) }
        return if (a in 1 until b && b in (a + 1) until c) listOf(0, a, b, c) else null
    }

    private fun textOf(v: View): String = when (v) {
        is Button -> v.text.toString()
        is CheckBox -> v.text.toString()
        is TextView -> v.text.toString()
        else -> ""
    }

    private val titles = listOf(
        "Глава 1 · Голос и слух" to "Скорость и выбор голоса, микрофон, русский пакет, разговор в фоне.",
        "Глава 2 · Помощники ИИ" to "Локальная модель, ключи GPT и Claude, использование твоих фактов и заметок.",
        "Глава 3 · Память и копии" to "Сохранить и восстановить задачи, заметки, память проектов; новый разговор.",
        "Глава 4 · Стиль разговора" to "Короткие ответы, тон, юмор.",
    )

    fun apply(panel: LinearLayout) {
        val original = (0 until panel.childCount).map { panel.getChildAt(it) }
        try {
            val starts = split(original.map { textOf(it) }) ?: return
            val context = panel.context
            val density = context.resources.displayMetrics.density
            panel.removeAllViews()
            for (i in starts.indices) {
                val from = starts[i]
                val to = if (i + 1 < starts.size) starts[i + 1] else original.size
                val body = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; visibility = if (i == 1) View.VISIBLE else View.GONE
                    setPadding((8 * density).toInt(), 0, 0, (8 * density).toInt()) }
                for (k in from until to) body.addView(original[k])
                val (title, hint) = titles[i]
                val header = TextView(context).apply {
                    fun label() = (if (body.visibility == View.VISIBLE) "▾ " else "▸ ") + title
                    text = label(); textSize = 20f; typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
                    setTextColor(Color.rgb(74, 48, 30)); setBackgroundColor(Color.argb(40, 193, 87, 67))
                    setPadding((12 * density).toInt(), (14 * density).toInt(), (12 * density).toInt(), (14 * density).toInt())
                    isClickable = true; isFocusable = true
                    setOnClickListener { body.visibility = if (body.visibility == View.VISIBLE) View.GONE else View.VISIBLE; text = label() }
                }
                val sub = TextView(context).apply { text = hint; textSize = 13f; setTextColor(Color.rgb(121, 98, 88))
                    setPadding((12 * density).toInt(), (2 * density).toInt(), (12 * density).toInt(), (6 * density).toInt()) }
                val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = (10 * density).toInt() }
                panel.addView(header, lp); panel.addView(sub); panel.addView(body)
            }
        } catch (_: Exception) {
            panel.removeAllViews(); original.forEach { (it.parent as? android.view.ViewGroup)?.removeView(it); panel.addView(it) }
        }
    }
}
