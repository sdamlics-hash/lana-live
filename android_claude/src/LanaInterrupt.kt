package ai.dreibus.lanalive

import android.os.Handler
import android.os.Looper

/** One place to stop Lana mid-answer: tap on Lana, volume-down (with «руки»), or the live-voice stop.
 *  The voice service registers itself; everything runs on the main thread. */
internal object LanaInterrupt {
    @Volatile private var stopper: (() -> Boolean)? = null
    @Volatile private var busyCheck: (() -> Boolean)? = null
    private val main = Handler(Looper.getMainLooper())

    fun register(stop: () -> Boolean, busy: () -> Boolean) { stopper = stop; busyCheck = busy }
    fun unregister() { stopper = null; busyCheck = null }
    @Volatile var live: LanaLiveVoice? = null
    fun busy(): Boolean = live?.active == true || runCatching { busyCheck?.invoke() ?: false }.getOrDefault(false)

    /** @return true when an answer was being thought or spoken and is now stopped. */
    fun now(): Boolean {
        live?.takeIf { it.active }?.let { v -> main.post { v.stop("Стоп — живой голос выключен.") }; return true }
        val stop = stopper ?: return false
        if (Looper.myLooper() == Looper.getMainLooper()) return runCatching { stop() }.getOrDefault(false)
        main.post { runCatching { stop() } }
        return busy()
    }
}
