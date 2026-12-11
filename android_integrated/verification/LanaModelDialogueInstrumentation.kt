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
    private var mode = ""

    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        mode = arguments?.getString("mode").orEmpty()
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
                    val displayedPlan = checkNotNull(walk(tree).filterIsInstance<android.widget.TextView>()
                        .firstOrNull { it.isShown && it.text.contains("Голос на Samsung") }) {
                        "Plan was not displayed"
                    }.text.toString()
                    val archivedPlan = java.io.File(launched.filesDir, "project_lana/plan.txt")
                    check(archivedPlan.readText() == displayedPlan && displayedPlan.contains("GOLD Trading"))
                    val offline = LanaOfflineCore(
                        projectPlan = { LanaProjectPlan.shortAnswer(launched) },
                        fullProjectPlan = { LanaProjectPlan.read(launched) },
                    )
                    val reply = offline.answer("Напомни план работы над Ланой")
                    check(reply.startsWith("Наш план:") && reply.contains("GOLD Trading"))
                    check(offline.answer("Прочитай весь план работы") == displayedPlan) {
                        "Full plan reply differs from the saved plan shown in Memory"
                    }
                    check(launched.getPreferences(Activity.MODE_PRIVATE).edit().putString("voice_history",
                        "Вы: Какой статус?\nLANA: Тестовый ответ.\nВторая строка ответа.\nВы: Повтори последний ответ")
                        .commit())
                }
            }
            checkNotNull(result).getOrThrow()
        } finally {
            runOnMainSync { launched.finish() }
        }
    }

    private fun verifyRepeat() {
        val launched = startActivitySync(Intent(targetContext, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
        try {
            val prefs = launched.getPreferences(Activity.MODE_PRIVATE)
            val repeat = LanaOfflineCore(conversationHistory = {
                prefs.getString("voice_history", "").orEmpty()
            }).answer("Повтори последний ответ")
            check(repeat == "Тестовый ответ.\nВторая строка ответа.") { "Saved reply was not recovered" }
        } finally {
            runOnMainSync { launched.finish() }
        }
    }

    override fun onStart() {
        var model: LanaLocalInference? = null
        val label = when (mode) {
            "folder" -> "LANA_FOLDER"
            "repeat" -> "LANA_REPEAT"
            else -> "LANA_REAL_MODEL"
        }
        val error = runCatching {
            when (mode) {
                "folder" -> { verifyFolder(); return@runCatching }
                "repeat" -> { verifyRepeat(); return@runCatching }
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
