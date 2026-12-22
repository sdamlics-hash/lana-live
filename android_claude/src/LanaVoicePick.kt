package ai.dreibus.lanalive

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice

/** Chooses the most natural free voice Android offers. Network voices of Google's engine cost nothing and sound softer. */
internal object LanaVoicePick {
    const val PREF = "human_voice"
    const val GOOGLE = "com.google.android.tts"
    data class V(val name: String, val network: Boolean, val quality: Int)

    /** Codes usually voiced by women in Google's Russian set; only an order of preference, the owner decides by ear. */
    private val soft = listOf("dfc", "ruc", "rue")
    private fun code(name: String) = name.split('-').getOrNull(3).orEmpty()

    fun order(all: List<V>): List<V> = all.sortedWith(compareBy<V>(
        { soft.indexOf(code(it.name)).let { i -> if (i < 0) soft.size else i } }, { if (it.network) 0 else 1 }, { -it.quality }, { it.name }))

    /** The owner's choice first; without internet, the same speaker offline, then any offline voice. */
    fun pick(all: List<V>, wanted: String?, network: Boolean): V? {
        val usable = all.filter { network || !it.network }
        usable.firstOrNull { it.name == wanted }?.let { return it }
        if (!wanted.isNullOrBlank()) order(usable).firstOrNull { code(it.name).isNotBlank() && code(it.name) == code(wanted) }?.let { return it }
        return order(usable).firstOrNull()
    }

    /** One entry per speaker for the picker: the network version when there is one. */
    fun choices(all: List<V>): List<V> = order(all.filter { code(it.name).isNotBlank() && code(it.name) != "language" }.ifEmpty { all })
        .distinctBy { code(it.name).ifBlank { it.name } }.take(8)

    fun russian(engine: TextToSpeech): List<Voice> = runCatching { engine.voices }.getOrNull().orEmpty()
        .filter { it.locale.language == "ru" && !it.features.orEmpty().contains("notInstalled") }
    fun of(voice: Voice) = V(voice.name, voice.isNetworkConnectionRequired, voice.quality)

    fun prefs(c: Context) = c.getSharedPreferences("lana_claude_v1", Context.MODE_PRIVATE)
    fun online(c: Context): Boolean = runCatching {
        val m = c.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        m.getNetworkCapabilities(m.activeNetwork)?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
    }.getOrDefault(false)

    /** Google's engine when installed, otherwise the tablet's default one. */
    fun engine(c: Context, ready: (Int) -> Unit): TextToSpeech {
        val google = runCatching { c.packageManager.getPackageInfo(GOOGLE, 0) }.isSuccess
        return if (google) TextToSpeech(c, { ready(it) }, GOOGLE) else TextToSpeech(c) { ready(it) }
    }

    /** Sentences are spoken with a small breath between them instead of one flat stream. */
    fun sentences(text: String): List<String> {
        val parts = text.split(Regex("(?<=[.!?…])\\s+(?=[А-ЯЁA-Z«])|\\n+")).map { it.trim() }.filter { it.isNotEmpty() }
        val out = mutableListOf<String>()
        for (p in parts) if (out.isNotEmpty() && out.last().length < 12) out[out.lastIndex] = out.last() + " " + p else out += p
        return out
    }
}
