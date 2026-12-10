package ai.dreibus.lanalive

import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import androidx.activity.result.contract.ActivityResultContracts
import java.text.DateFormat
import java.util.Date
import java.util.concurrent.Executors

/** Reads only the report chosen by the user through the Android document picker. */
internal class LanaGoldReportController(private val activity: MainActivity) : AutoCloseable {
    private val prefs = activity.getSharedPreferences("lana_gold_report", 0)
    private val executor = Executors.newSingleThreadExecutor()
    private var view: LanaPresenceView? = null
    private var report: LanaGoldReport? = null
    private var reading = false
    private var sourceProblem = false
    private var source: Uri? = prefs.getString("source", null)?.let(Uri::parse)
    private val picker = activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data
        if (result.resultCode == android.app.Activity.RESULT_OK && uri?.scheme == "content") {
            val retained = runCatching {
                activity.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }.isSuccess
            if (retained) prefs.edit().putString("source", uri.toString()).apply()
            else prefs.edit().remove("source").apply()
            source = uri
            report = null
            refresh()
        }
    }

    fun attach(scene: LanaPresenceView) {
        view = scene
        scene.onGoldClick = ::open
        if (source != null) refresh()
    }

    private fun open() {
        val current = report
        val message = buildString {
            if (current == null) {
                append("Выбери файл отчёта GOLD v25_role_contract.json. Лана читает его в режиме DEMO.")
            } else {
                append("Отчёт за ").append(DateFormat.getDateTimeInstance().format(Date(current.asOfSeconds * 1000)))
                append("\nЗапущено: ").append(current.invoked).append(" / 12")
                append("\nОценили данные: ").append(current.evaluated).append(" / 12")
                append("\nС подтверждёнными данными: ").append(current.verified).append(" / 12\n")
                current.roles.forEach { append("\n").append(it.name).append(" · ").append(it.decision) }
            }
            if (sourceProblem) append("\n\nНе удалось прочитать выбранный файл. Проверь источник.")
        }
        val panel = AlertDialog.Builder(activity)
            .setTitle("GOLD Trading · 12 апостолов")
            .setMessage(message)
            .setNegativeButton("Закрыть", null)
            .setPositiveButton("Выбрать отчёт") { _, _ ->
                picker.launch(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                    putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/json", "text/plain", "application/octet-stream"))
                    putExtra(Intent.EXTRA_LOCAL_ONLY, true)
                })
            }
        if (source != null) panel.setNeutralButton("Прочитать снова") { _, _ -> refresh() }
        panel.show()
    }

    private fun refresh() {
        val uri = source ?: return
        if (reading || executor.isShutdown) return
        reading = true
        view?.setGoldStatus("Читаю отчёт…")
        executor.execute {
            val result = runCatching {
                val bytes = requireNotNull(activity.contentResolver.openInputStream(uri)).use {
                    val result = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(4096)
                    while (true) {
                        val count = it.read(buffer)
                        if (count < 0) break
                        require(count > 0 && result.size() + count <= LanaGoldReport.MAX_BYTES)
                        result.write(buffer, 0, count)
                    }
                    result.toByteArray()
                }
                require(bytes.size in 1..LanaGoldReport.MAX_BYTES)
                LanaGoldReport.parse(bytes.toString(Charsets.UTF_8))
            }
            activity.runOnUiThread {
                if (executor.isShutdown || activity.isDestroyed) return@runOnUiThread
                reading = false
                if (uri != source) {
                    refresh()
                    return@runOnUiThread
                }
                val received = result.getOrNull()
                sourceProblem = received == null
                if (received == null) {
                    view?.setGoldStatus("Отчёт недоступен")
                } else {
                    report = received
                    view?.setGoldStatus("Оценили: ${received.evaluated}/12", received = true)
                }
            }
        }
    }

    override fun close() {
        view?.onGoldClick = null
        view = null
        executor.shutdownNow()
    }
}
