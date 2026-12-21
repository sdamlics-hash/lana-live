package ai.dreibus.lanalive

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.widget.Button
import android.widget.LinearLayout
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** «⚡ Живой голос» button under СЛУШАТЬ: one tap starts GPT Realtime, a second tap (or tap on Lana) stops it. */
internal object LanaLiveButton {
    fun install(activity: Activity, anchor: Button, status: (String) -> Unit, line: (String) -> Unit, stopRegular: () -> Unit) {
        val parent = anchor.parent as? LinearLayout ?: return
        val density = activity.resources.displayMetrics.density
        val button = Button(activity).apply {
            isAllCaps = false; textSize = 17f; setTextColor(Color.rgb(255, 224, 150))
            background = GradientDrawable().apply { cornerRadius = 28 * density; setColor(Color.rgb(36, 28, 52)); setStroke((2 * density).toInt(), Color.rgb(170, 120, 255)) }
            contentDescription = "live_voice_button"
        }
        fun idle() { button.text = "⚡ Живой голос: Лана отвечает сразу, можно перебивать (GPT, платно)" }
        idle()
        var live: LanaLiveVoice? = null
        button.setOnClickListener {
            live?.takeIf { it.active }?.let { it.stop("Живой голос выключен."); return@setOnClickListener }
            if (activity.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                status("Нужно разрешение на микрофон."); activity.requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 501); return@setOnClickListener
            }
            val key = runCatching { LanaClaudeKeyStore(activity, "gpt").load() }.getOrNull()
            if (key.isNullOrBlank()) { status("Для живого голоса нужен ключ GPT: Настройки → GPT."); return@setOnClickListener }
            stopRegular()
            val voice = LanaLiveVoice(activity,
                onStatus = { s -> if (!activity.isDestroyed) status(s) },
                onLine = { s -> if (!activity.isDestroyed) line(s) },
                onEnd = { s -> if (!activity.isDestroyed) { status(s); idle() }; if (LanaInterrupt.live === live) LanaInterrupt.live = null })
            live = voice; LanaInterrupt.live = voice
            button.text = "■ Остановить живой голос"
            val left = (LanaLiveVoice.DAY_MS - LanaLiveVoice.usedToday(activity)) / 60_000L
            line("LANA: Живой голос включён, на сегодня осталось около $left мин.")
            voice.start(key, instructions())
        }
        parent.addView(button, parent.indexOfChild(anchor) + 1, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = (8 * density).toInt(); bottomMargin = (4 * density).toInt()
        })
    }

    private fun instructions(): String {
        val today = LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale("ru")))
        return "Ты Лана — тёплая, дружелюбная голосовая помощница своего владельца. Его зовут Сандик, обращайся к нему по имени. " +
            "Говори по-русски, коротко и живо, с улыбкой и иногда с лёгкой шуткой, с уважением. Отвечай 1–3 предложениями, если не просят подробнее. " +
            "Если тебя перебили — сразу замолчи и слушай. Сегодня $today. Не придумывай факты; если не знаешь — так и скажи. " +
            "Ты не можешь сама нажимать кнопки в этом режиме: для команд планшета скажи, что их выполняет обычный разговор."
    }
}
