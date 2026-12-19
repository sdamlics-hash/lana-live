package ai.dreibus.lanalive

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/** Shows the facts Lana remembers inside the «Память» tab, with delete buttons. Facts live in the claude prefs. */
internal object LanaFactsPanel {
    private val ink = Color.rgb(52, 44, 42)

    private fun prefs(activity: Activity) = activity.getSharedPreferences("lana_claude_v1", Context.MODE_PRIVATE)

    fun addTo(activity: Activity, panel: LinearLayout) {
        LanaProjectsSeed.ensure(prefs(activity))
        val box = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        panel.addView(box)
        render(activity, box)
    }

    private fun render(activity: Activity, box: LinearLayout) {
        box.removeAllViews()
        val facts = LanaFacts.parse(prefs(activity).getString(LanaFacts.PREF, "[]") ?: "[]")
        box.addView(TextView(activity).apply {
            text = "Что Лана помнит (${facts.size}). Новое добавляется голосом: «Запомни: …»."
            textSize = 18f; setTextColor(ink); setPadding(12, 16, 12, 8)
        })
        if (facts.isEmpty()) box.addView(TextView(activity).apply { text = "Пока пусто."; setTextColor(ink); setPadding(12, 8, 12, 8) })
        for (i in facts.indices.reversed()) {
            val fact = facts[i]
            val row = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL; setPadding(8, 8, 8, 8) }
            row.addView(TextView(activity).apply { text = fact; setTextColor(ink); setPadding(12, 4, 12, 4) })
            row.addView(Button(activity).apply {
                text = "Забыть это"
                setOnClickListener {
                    android.app.AlertDialog.Builder(activity).setMessage("Удалить этот факт?")
                        .setNegativeButton("Оставить", null)
                        .setPositiveButton("Удалить") { _, _ ->
                            val p = prefs(activity)
                            val now = LanaFacts.parse(p.getString(LanaFacts.PREF, "[]") ?: "[]").toMutableList()
                            val at = now.indexOf(fact)
                            if (at >= 0) now.removeAt(at)
                            p.edit().putString(LanaFacts.PREF, org.json.JSONArray(now).toString()).apply()
                            render(activity, box)
                        }.show()
                }
            })
            box.addView(row)
        }
    }
}
