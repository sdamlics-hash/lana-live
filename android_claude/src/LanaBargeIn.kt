package ai.dreibus.lanalive

/** Pure loudness detector: a voice clearly louder than the leftover of Lana's own voice for about a third of a second. */
internal class LanaBargeIn {
    companion object {
        const val FRAME_MS = 40
        private const val LEARN_FRAMES = 25
        private const val WINDOW = 10
        private const val NEEDED = 8
        private const val FACTOR = 2.5
        private const val FLOOR = 900.0
        fun rms(samples: ShortArray, count: Int): Double {
            if (count <= 0) return 0.0
            var sum = 0.0
            for (i in 0 until count) sum += samples[i].toDouble() * samples[i]
            return Math.sqrt(sum / count)
        }
    }
    private var frames = 0
    private var echo = 0.0
    private val recent = ArrayDeque<Boolean>()

    /** Feed one 40 ms frame; true once when the owner is talking over Lana. */
    fun feed(level: Double): Boolean {
        frames++
        if (frames <= LEARN_FRAMES) { echo = maxOf(echo, level); return false }
        val loud = level > maxOf(echo * FACTOR, FLOOR)
        if (!loud) echo = maxOf(echo * 0.995, level)
        recent.addLast(loud); if (recent.size > WINDOW) recent.removeFirst()
        return recent.count { it } >= NEEDED
    }
}
