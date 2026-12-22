package ai.dreibus.lanalive

import android.app.Activity
import android.app.AlertDialog
import android.speech.tts.TextToSpeech
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** «Голос Ланы»: tap to hear, tap to choose. No technical names. */
internal object LanaVoicePicker {
    private const val SAMPLE = "Привет, Сандик! Я рядом. Расскажи, как прошёл твой день?"

    fun open(activity: MainActivity) {
        if (!activity.memoryTransferAllowed()) {
            android.widget.Toast.makeText(activity, "Сначала останови разговор кнопкой «Слушать / остановить».", android.widget.Toast.LENGTH_LONG).show(); return
        }
        val pad = (20 * activity.resources.displayMetrics.density).toInt()
        val box = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, pad / 2, pad, 0) }
        val status = TextView(activity).apply { textSize = 17f; text = "Собираю голоса…" }
        box.addView(status)
        var engine: TextToSpeech? = null
        val dialog = AlertDialog.Builder(activity).setTitle("Голос Ланы").setView(ScrollView(activity).apply { addView(box) })
            .setNegativeButton("Закрыть", null).setOnDismissListener { engine?.stop(); engine?.shutdown(); engine = null }.show()
        engine = LanaVoicePick.engine(activity) { code -> activity.runOnUiThread {
            val tts = engine ?: return@runOnUiThread
            if (!dialog.isShowing) return@runOnUiThread
            val voices = if (code == TextToSpeech.SUCCESS) LanaVoicePick.russian(tts) else emptyList()
            val choices = LanaVoicePick.choices(voices.map(LanaVoicePick::of))
            if (choices.isEmpty()) { status.text = "Русских голосов не нашлось. Проверь интернет и открой снова."; return@runOnUiThread }
            val prefs = LanaVoicePick.prefs(activity)
            fun current() = LanaVoicePick.pick(voices.map(LanaVoicePick::of), prefs.getString(LanaVoicePick.PREF, null), true)?.name
            status.text = "Нажми «Послушать», потом «Выбрать». Все голоса бесплатные."
            val picks = mutableListOf<Pair<Button, String>>()
            fun marks() { val now = current(); picks.forEach { (b, n) -> b.text = if (n == now) "Выбран ✓" else "Выбрать" } }
            choices.forEachIndexed { i, v ->
                val row = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
                val half = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                row.addView(Button(activity).apply {
                    isAllCaps = false; text = "▶ Голос ${i + 1}" + if (v.network) "" else " (без интернета)"
                    setOnClickListener {
                        val voice = voices.firstOrNull { it.name == v.name } ?: return@setOnClickListener
                        tts.stop(); tts.setVoice(voice); tts.setSpeechRate(0.96f)
                        tts.speak(SAMPLE, TextToSpeech.QUEUE_FLUSH, null, "lana_sample_$i")
                    }
                }, half)
                row.addView(Button(activity).apply {
                    isAllCaps = false; picks += this to v.name
                    setOnClickListener { prefs.edit().putString(LanaVoicePick.PREF, v.name).apply(); marks() }
                }, half)
                box.addView(row)
            }
            marks()
        } }
    }

    fun button(activity: MainActivity) = Button(activity).apply {
        isAllCaps = false; text = "Послушать и выбрать голос Ланы"; setOnClickListener { open(activity) }
    }
}
