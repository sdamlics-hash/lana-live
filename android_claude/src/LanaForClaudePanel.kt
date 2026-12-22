package ai.dreibus.lanalive

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Color
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/** Top of the «Память» tab: shows the list; it leaves the tablet only through the owner's tap. */
internal object LanaForClaudePanel {
    fun addTo(activity: Activity, panel: LinearLayout) {
        LanaForClaude.install(activity)
        val box = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        panel.addView(box, 0)
        val prefs = LanaForClaude.prefs(activity)
        render(activity, box)
        // Voice remarks arrive while the tab exists; the view keeps the listener alive.
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key -> if (key == LanaForClaude.PREF) box.post { render(activity, box) } }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        box.tag = listener
    }

    private fun render(activity: Activity, box: LinearLayout) {
        box.removeAllViews()
        val prefs = LanaForClaude.prefs(activity)
        val items = LanaForClaude.parse(prefs.getString(LanaForClaude.PREF, "[]") ?: "[]")
        val ink = Color.rgb(52, 44, 42)
        fun label(value: String, size: Float) = box.addView(TextView(activity).apply { text = value; textSize = size; setTextColor(ink); setPadding(12, 12, 12, 8) })
        label("Для Claude (${items.size})", 20f)
        label("Скажи «плохой ответ» или «запиши для Claude: …». Без твоего нажатия ничего не отправляется.", 15f)
        if (items.isEmpty()) return
        items.takeLast(5).forEach { label("• $it", 14f) }
        val version = activity.packageManager.getPackageInfo(activity.packageName, 0).longVersionCode
        fun button(name: String, action: () -> Unit) = box.addView(Button(activity).apply { text = name; setOnClickListener { action() } })
        button("Скопировать всё для Claude") {
            (activity.getSystemService(Activity.CLIPBOARD_SERVICE) as ClipboardManager)
                .setPrimaryClip(ClipData.newPlainText("Для Claude", LanaForClaude.message(items, version)))
            Toast.makeText(activity, "Скопировано. Вставь в чат Claude.", Toast.LENGTH_LONG).show()
        }
        button("Отправить через…") {
            runCatching {
                activity.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, LanaForClaude.message(items, version)), "Для Claude"))
            }
        }
        button("Очистить список") {
            android.app.AlertDialog.Builder(activity).setMessage("Очистить список для Claude?")
                .setNegativeButton("Оставить", null)
                .setPositiveButton("Очистить") { _, _ -> prefs.edit().putString(LanaForClaude.PREF, "[]").apply(); render(activity, box) }.show()
        }
    }
}
