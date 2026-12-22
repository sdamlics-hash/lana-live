package ai.dreibus.lanalive

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** «Подключить сервер» behind the gold ingot: copy one command, paste one address, see a real answer. */
internal object LanaGoldConnect {
    private const val PREF = "gold_address"
    private fun prefs(c: Context) = c.getSharedPreferences("lana_claude_v1", Context.MODE_PRIVATE)
    private fun store(c: Context) = LanaClaudeKeyStore(c, "gold")

    /** Address and key of the GOLD bridge, or null before the first setup. */
    fun saved(c: Context): Pair<String, String>? {
        val address = prefs(c).getString(PREF, null) ?: return null
        return address to (store(c).load() ?: return null)
    }

    fun open(activity: Activity, connected: () -> Unit) {
        val clipboard = activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val pad = (20 * activity.resources.displayMetrics.density).toInt()
        val box = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, pad / 2, pad, 0) }
        fun label(value: String) = TextView(activity).apply { text = value; textSize = 17f; setPadding(0, pad / 2, 0, pad / 4) }.also { box.addView(it) }
        label("Шаг 1. Скопируй команду, вставь её в чёрное окно сервера и дождись «ГОТОВО».")
        val status = TextView(activity).apply { textSize = 16f; setPadding(0, pad / 2, 0, pad / 2) }
        box.addView(Button(activity).apply {
            isAllCaps = false; text = "Скопировать команду"
            setOnClickListener {
                runCatching {
                    val key = store(activity).load() ?: LanaGoldLink.newKey().also { store(activity).save(it) }
                    clipboard.setPrimaryClip(ClipData.newPlainText("Команда для сервера", LanaGoldLink.command(LanaGoldLink.hash(key))))
                }.onSuccess { status.text = "Команда скопирована. Вставь её в чёрное окно." }
                    .onFailure { status.text = "Не удалось создать ключ на планшете." }
            }
        })
        label("Шаг 2. Скопируй адрес сервера и вставь его сюда.")
        val field = EditText(activity).apply { hint = "https://…"; isSingleLine = true; setText(prefs(activity).getString(PREF, "")) }
        box.addView(field)
        box.addView(Button(activity).apply {
            isAllCaps = false; text = "Вставить адрес"
            setOnClickListener { field.setText(clipboard.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(activity)?.toString().orEmpty().take(300)) }
        })
        box.addView(Button(activity).apply {
            isAllCaps = false; text = "Подключить и проверить"
            setOnClickListener {
                val address = LanaGoldLink.address(field.text.toString())
                if (address == null) { status.text = "Это не похоже на адрес. Нужен вид https://имя.trycloudflare.com"; return@setOnClickListener }
                val key = store(activity).load()
                if (key == null) { status.text = "Сначала шаг 1: скопируй команду и выполни её на сервере."; return@setOnClickListener }
                field.setText(address); isEnabled = false; status.text = "Проверяю…"
                Thread {
                    val (data, reason) = LanaGoldVoice.fetch(address, key)
                    activity.runOnUiThread {
                        if (activity.isDestroyed) return@runOnUiThread
                        isEnabled = true
                        if (data != null) {
                            prefs(activity).edit().putString(PREF, address).apply()
                            status.text = "Подключено ✓ " + data.status(); connected()
                        } else status.text = reason
                    }
                }.apply { isDaemon = true }.start()
            }
        })
        box.addView(status)
        AlertDialog.Builder(activity).setTitle("Подключить GOLD").setView(ScrollView(activity).apply { addView(box) })
            .setNegativeButton("Закрыть", null).show()
    }
}
