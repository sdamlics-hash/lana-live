package ai.dreibus.lanalive

import android.content.Context

/** Mirrors «Запомни: …» notes into Lana's facts so the assistants can use them. A no-op until installed. */
internal object LanaFactsMirror {
    @Volatile private var sink: ((String) -> Boolean)? = null

    fun install(context: Context) {
        val prefs = context.getSharedPreferences("lana_claude_v1", Context.MODE_PRIVATE)
        sink = { fact ->
            val state = prefs.getString(LanaFacts.PREF, "[]") ?: "[]"
            prefs.edit().putString(LanaFacts.PREF, LanaFacts.add(state, fact)).apply()
            true
        }
    }

    /** True when the fact was added. */
    fun add(text: String): Boolean = sink?.invoke(text) ?: false
}
