package ai.dreibus.lanalive

import android.text.InputType
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** Settings block: enter the OpenAI key, run one tiny real test call. Online status only after a real reply. */
internal class LanaGptSettings(private val activity: MainActivity) {
    private val store = LanaClaudeKeyStore(activity, "gpt")
    private val prefs = activity.getSharedPreferences("lana_claude_v1", android.app.Activity.MODE_PRIVATE)
    private var status: TextView? = null
    private var busy = false

    private fun report(text: String) { activity.runOnUiThread { if (!activity.isDestroyed) status?.text = text } }

    private fun idleText() = if (store.hasKey()) "GPT: ключ сохранён, связь не проверена" else "GPT: ключ не задан"

    private fun test() {
        if (busy) { report("Запрос уже идёт."); return }
        val key = store.load()
        if (key == null) { report("GPT: ключ не задан или не читается. Введи его заново."); return }
        val budget = LanaClaudeBudget.restore(prefs.getString("gpt_budget", "") ?: "")
        val denied = budget.claim(LocalDate.now().toString(), TEST_TOKENS)
        if (denied != null) { report(denied); return }
        prefs.edit().putString("gpt_budget", budget.state()).apply()
        busy = true
        LanaAiLink.shared.request(LanaAiLink.GPT, android.os.SystemClock.elapsedRealtime())
        report("GPT: отправляю один короткий запрос…")
        Thread {
            val result = runCatching { LanaGptClient().askBody(key, LanaGptMessage.request(LanaClaudeRoute.GPT_MODEL, "Отвечай одним словом по-русски.", emptyList(), "Скажи: на связи", TEST_TOKENS)) }
            busy = false
            result.fold({ LanaAiLink.shared.reply(LanaAiLink.GPT, android.os.SystemClock.elapsedRealtime()) }, { LanaAiLink.shared.failure(LanaAiLink.GPT, android.os.SystemClock.elapsedRealtime()) })
            val time = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"))
            report(result.fold(
                { "GPT: ответил в $time. Связь подтверждена этим ответом." },
                { "GPT: ошибка в $time. " + (it.message ?: "Неизвестная ошибка.") + " Автоповтора нет." },
            ))
        }.start()
    }

    fun mount(panel: LinearLayout) {
        status = TextView(activity).apply { text = idleText(); setTextColor(0xff342c2a.toInt()) }
        panel.addView(status)
        val field = EditText(activity).apply {
            hint = "Ключ OpenAI (вставь и нажми «Сохранить»)"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setTextColor(0xff342c2a.toInt())
        }
        panel.addView(field)
        fun button(label: String, action: () -> Unit) { panel.addView(Button(activity).apply { text = label; setOnClickListener { action() } }) }
        button("Сохранить ключ OpenAI") {
            val value = field.text.toString()
            field.setText("")
            runCatching { store.save(value) }
                .onSuccess { report("GPT: ключ сохранён в защищённой памяти. Связь не проверена.") }
                .onFailure { report("Ключ не сохранён: проверь, что вставлен целиком.") }
        }
        button("Проверить связь с GPT (один короткий запрос)") { test() }
        button("Удалить ключ OpenAI") { store.delete(); report("GPT: ключ удалён") }
        panel.addView(CheckBox(activity).apply {
            text = "Лана использует мои факты и заметки в ответах (передаются GPT/Claude вместе с вопросом). Выключи, если не хочешь."
            isChecked = prefs.getBoolean(LanaNotesPrompt.PREF_SHARE, true)
            setOnCheckedChangeListener { _, on -> prefs.edit().putBoolean(LanaNotesPrompt.PREF_SHARE, on).apply() }
        })
    }

    private companion object {
        const val TEST_TOKENS = 16
    }
}
