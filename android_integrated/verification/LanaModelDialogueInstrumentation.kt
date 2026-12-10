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
                    fun walk(view: View): Sequence<View> = sequence {
                        yield(view)
                        if (view is android.view.ViewGroup) {
                            for (i in 0 until view.childCount) yieldAll(walk(view.getChildAt(i)))
                        }
                    }
                    val tree = launched.window.decorView
                    fun button(name: String): Button = checkNotNull(walk(tree).filterIsInstance<Button>()
                        .firstOrNull { it.contentDescription?.toString() == name || it.text.toString() == name }) {
                        "Missing button: $name"
                    }
                    val updater = button("Обновление Ланы")
                    check(updater.isShown && updater.isClickable && updater.text.toString() == "↻")
                    val version = launched.packageManager.getPackageInfo(launched.packageName, 0).longVersionCode
                    val updateControl = updater.parent as android.view.ViewGroup
                    val buildLabel = updateControl.getChildAt(1) as android.widget.TextView
                    check(buildLabel.text.toString() == version.toString() && buildLabel.top >= updater.bottom)
                    val scene = checkNotNull(walk(tree).filterIsInstance<LanaPresenceView>().firstOrNull())
                    check(scene.isShown && scene.contentDescription.toString().contains(LanaPresenceView.GOLD_NAME))

                    check(button("workspace_tab_2").performClick())
                    val folder = button("📁 Проект Лана")
                    check(folder.isShown && folder.performClick())
                    val plan = button("План работы")
                    check(plan.isShown && plan.performClick())
                    check(walk(tree).filterIsInstance<android.widget.TextView>()
                        .any { it.isShown && it.text.contains("Голос на Samsung") }) { "Plan was not displayed" }
                    val archivedPlan = java.io.File(launched.filesDir, "project_lana/plan.txt")
                    check(archivedPlan.readText().contains("GOLD Trading"))
                    val reply = LanaOfflineCore(projectPlan = { LanaProjectPlan.shortAnswer(launched) })
                        .answer("Напомни план работы над Ланой")
                    check(reply.startsWith("Наш план:") && reply.contains("GOLD Trading"))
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
