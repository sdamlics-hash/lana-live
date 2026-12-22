package ai.dreibus.lanalive

import java.util.Locale

/** Assembles final Android recognition segments; partial hypotheses never leave the device. */
internal class LanaSpeechAssembly {
    companion object {
        const val CONTINUATION_MS = 900L
        const val INCOMPLETE_CONTINUATION_MS = 1400L

        fun immediate(text: String): Boolean = normalized(text) in setOf(
            "ты тут", "ты здесь", "ты меня слышишь", "лана ты тут", "лана ты здесь",
            "лана ты меня слышишь", "ты тут лана", "ты здесь лана", "ты меня слышишь лана",
            "ладно ты слышишь меня", "ладно ты меня слышишь", "ты слышишь меня",
            "который час", "сколько времени", "сколько время", "сколько сейчас времени",
            "лана который час", "лана сколько времени", "приятно сколько время"
        )

        private fun normalized(text: String) = text.lowercase(Locale.ROOT)
            .replace(Regex("[\\p{P}\\s]+"), " ").trim()

        const val QUESTION_CONTINUATION_MS = 500L
        private val questionWords = setOf("что", "кто", "где", "когда", "как", "какой", "какая", "какое", "какие", "почему")
        /** A whole question of three or more words needs less waiting; an open ending still gets the long pause. */
        private fun wholeQuestion(text: String): Boolean {
            val words = normalized(text).removePrefix("лана ").split(' ')
            return words.size >= 3 && words.first() in questionWords
        }

        private fun unfinished(text: String): Boolean =
            normalized(text) == "лана" || normalized(text).substringAfterLast(' ') in setOf(
                "и", "или", "но", "что", "чтобы", "плюс", "минус", "на", "про"
            ) || text.trimEnd().lastOrNull() in listOf(',', ':', '+', '-', '×', '÷')
    }
    private val segments = mutableListOf<String>()
    private var deadline: Long? = null
    var continuing = false
        private set
    val hasText get() = segments.isNotEmpty()
    /** Noise after a complete phrase must not lose it. False when the phrase itself is visibly unfinished. */
    fun endContinuation(now: Long): Boolean {
        val last = segments.lastOrNull() ?: return false
        if (unfinished(last)) return false
        continuing = false; deadline = now
        return true
    }
    fun speechBegan() { continuing = true; deadline = null }

    private fun tokens(value: String) = value.trim().split(Regex("\\s+"))
    private fun equalWord(a: String, b: String): Boolean =
        a.trim('.', ',', '!', '?', ':', ';').lowercase(Locale.ROOT) ==
        b.trim('.', ',', '!', '?', ':', ';').lowercase(Locale.ROOT)

    /** Only high-confidence final-to-final overlap is collapsed; never remove an unrelated word. */
    private fun fold(previous: String, next: String): String? {
        val old = tokens(previous)
        val fresh = tokens(next)
        if (old.size == fresh.size && old.indices.all { equalWord(old[it], fresh[it]) }) return previous
        // Google recognizer may first finalize "Лана" and then "Лана, сколько будет..." as two finals.
        if (old.size <= fresh.size && old.indices.all { equalWord(old[it], fresh[it]) }) return next
        // A late shorter final containing only the old prefix is not a new utterance.
        if (fresh.size < old.size && fresh.indices.all { equalWord(old[it], fresh[it]) }) return previous
        val possible = minOf(old.size, fresh.size)
        for (count in possible downTo 2) {
            if ((0 until count).all { equalWord(old[old.size - count + it], fresh[it]) }) {
                return previous + " " + fresh.drop(count).joinToString(" ")
            }
        }
        return null
    }

    fun segment(text: String, now: Long): Boolean {
        require(text.isNotBlank())
        val next = text.trim()
        val last = segments.lastOrNull()
        val folded = if(last != null) fold(last,next) else null
        val total = segments.dropLast(if(last == null) 0 else 1).sumOf { it.length } +
            if(last == null) next.length else (folded ?: last).length + if(folded == null) next.length else 0
        // Atomic rejection: never mutate the buffer if a boundary would be exceeded.
        if (total > 8000 || (folded == null && segments.size >= 16)) return false
        if (last == null) segments.add(next)
        else if (folded != null) segments[segments.lastIndex] = folded
        else segments.add(next)
        continuing = false
        deadline = now + if (unfinished(folded ?: next)) INCOMPLETE_CONTINUATION_MS else if (wholeQuestion(folded ?: next)) QUESTION_CONTINUATION_MS else CONTINUATION_MS
        return true
    }
    fun ready(now: Long) = hasText && !continuing && deadline?.let { now >= it } == true
    fun remaining(now: Long) = deadline?.let { (it-now).coerceAtLeast(0L) }
    fun take(): String = segments.joinToString(" ").also { clear() }
    fun clear() { segments.clear(); deadline = null; continuing = false }
}
