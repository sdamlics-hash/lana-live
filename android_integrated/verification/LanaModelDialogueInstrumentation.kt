package ai.dreibus.lanalive

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.view.View
import android.widget.Button
import android.os.Bundle
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Runs the actual production inference code with a pinned model in an isolated test app. */
class LanaModelDialogueInstrumentation : Instrumentation() {
    private var folderMode = false

    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        folderMode = arguments?.getString("mode") == "folder"
        start()
    }

    private fun verifyFolder() {
        val launched = startActivitySync(Intent(targetContext, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
        var result: Result<Unit>? = null
        try {
            runOnMainSync {
                result = runCatching {
                    val matches = arrayListOf<View>()
                    launched.window.decorView.findViewsWithText(matches, "Обновление Ланы",
                        View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION)
                    val updater = matches.filterIsInstance<Button>().single()
                    check(updater.isShown && updater.isClickable && updater.text.toString() == "↻") { "update button invisible" }
                    check(updater.background is android.graphics.drawable.InsetDrawable)
                    val packageInfo = launched.packageManager.getPackageInfo(launched.packageName, 0)
                    val version = if (android.os.Build.VERSION.SDK_INT >= 28) packageInfo.longVersionCode
                        else packageInfo.versionCode.toLong()
                    val updateControl = updater.parent as android.view.ViewGroup
                    val buildLabel = updateControl.getChildAt(1) as android.widget.TextView
                    check(buildLabel.text.toString() == version.toString())
                    check(buildLabel.top >= updater.bottom) { "version not below update button" }
                    matches.clear()
                    launched.window.decorView.findViewsWithText(matches, LanaPresenceView.GOLD_NAME,
                        View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION)
                    val scene = matches.filterIsInstance<LanaPresenceView>().single()
                    val description = scene.contentDescription.toString()
                    check(scene.isShown && description.contains(LanaPresenceView.GOLD_TEAM) &&
                        description.contains(LanaPresenceView.GOLD_DISCONNECTED))

                    fun buttonFor(value: String, kind: Int): Button {
                        val buttons = arrayListOf<View>()
                        launched.window.decorView.findViewsWithText(buttons, value, kind)
                        return buttons.filterIsInstance<Button>().single()
                    }
                    check(buttonFor("workspace_tab_2", View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION).performClick()) { "memory tab did not open" }
                    check(buttonFor("Проект Лана", View.FIND_VIEWS_WITH_TEXT).performClick())
                    check(buttonFor("План работы", View.FIND_VIEWS_WITH_TEXT).performClick())
                    val displayed = arrayListOf<View>()
                    launched.window.decorView.findViewsWithText(displayed, "Голос на Samsung", View.FIND_VIEWS_WITH_TEXT)
                    check(displayed.any { it.isShown }) { "plan document not displayed" }
                    val archivedPlan = java.io.File(launched.filesDir, "project_lana/plan.txt")
                    check(archivedPlan.readText().contains("GOLD Trading")) { "plan document not stored" }
                    check(buttonFor("workspace_tab_0", View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION).performClick())
                }
            }
            checkNotNull(result).getOrThrow()
        } finally {
            runOnMainSync { launched.finish() }
        }
    }

    override fun onStart() {
        var model: LanaLocalInference? = null
        val label = if (folderMode) "LANA_FOLDER" else "LANA_REAL_MODEL"
        val error = runCatching {
            if (folderMode) {
                verifyFolder()
                return@runCatching
            }
            runOnMainSync { model = LanaLocalInference(targetContext) }
            val inference = checkNotNull(model)
            fun verify(question: String, previous: List<LanaLegacyTurn>, expected: Regex) {
                val done = CountDownLatch(1)
                var matched = false
                runOnMainSync {
                    inference.ask(question, previous) { answer, error ->
                        matched = error == null && answer != null &&
                            LanaOfflineCore.checkedModelReply(question, answer) != LanaOfflineCore.REPHRASE &&
                            expected.containsMatchIn(answer)
                        done.countDown()
                    }
                }
                check(done.await(120, TimeUnit.SECONDS) && matched) { "Expected model answer was not verified." }
            }
            verify("Сколько будет 12 плюс 5? Ответь одним числом.", emptyList(), Regex("\\b17\\b"))
            verify("Как называется город из предыдущего сообщения? Ответь одним словом.",
                listOf(LanaLegacyTurn("user", "Мой город — Рига."), LanaLegacyTurn("assistant", "Поняла.")),
                Regex("риг[ауе]", RegexOption.IGNORE_CASE))
        }.exceptionOrNull()
        runOnMainSync { model?.close() }
        val message = if (error == null) "${label}_OK" else "${label}_FAILED: ${error.javaClass.simpleName}: ${error.message}"
        finish(if (error == null) Activity.RESULT_OK else Activity.RESULT_CANCELED,
            Bundle().apply { putString("stream", "$message\n") })
    }
}
