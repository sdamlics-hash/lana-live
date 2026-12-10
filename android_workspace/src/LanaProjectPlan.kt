package ai.dreibus.lanalive

import android.content.Context
import android.util.AtomicFile
import java.io.File

/** The document in Memory is the same one Lana can read when asked about the project. */
internal object LanaProjectPlan {
    private const val PATH = "project_lana/plan.txt"

    @Synchronized
    fun read(context: Context): String {
        val target = File(context.filesDir, PATH)
        val plan = AtomicFile(target)
        if (!target.isFile) {
            val bundled = context.assets.open(PATH).use { it.readBytes() }
            val output = plan.startWrite()
            try {
                output.write(bundled)
                plan.finishWrite(output)
            } catch (error: Exception) {
                plan.failWrite(output)
                throw error
            }
        }
        return plan.openRead().bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    fun shortAnswer(context: Context): String? = runCatching {
        val steps = read(context).lineSequence()
            .mapNotNull { Regex("""^\d+\.\s+(.+)$""").matchEntire(it)?.groupValues?.get(1) }
            .take(4).toList()
        if (steps.isEmpty()) null else "Наш план: " + steps.joinToString(". ") + "."
    }.getOrNull()
}
