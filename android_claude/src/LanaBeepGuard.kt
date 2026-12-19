package ai.dreibus.lanalive

import android.content.Context
import android.media.AudioManager
import android.os.Handler
import android.os.Looper

/** Mutes the system notification/system streams while the recognizer runs, so its start/stop beeps are silent.
 *  Only streams that were audible are touched, and they are restored 1.5 s after listening ends. */
internal object LanaBeepGuard {
    private val handler = Handler(Looper.getMainLooper())
    private val streams = intArrayOf(AudioManager.STREAM_NOTIFICATION, AudioManager.STREAM_SYSTEM)
    private val ours = mutableSetOf<Int>()
    private var manager: AudioManager? = null
    private val restore = Runnable { restoreNow() }

    fun mute(context: Context) {
        handler.removeCallbacks(restore)
        if (ours.isNotEmpty()) return
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        manager = am
        for (s in streams) {
            if (am.isStreamMute(s)) continue
            if (runCatching { am.adjustStreamVolume(s, AudioManager.ADJUST_MUTE, 0) }.isSuccess) ours.add(s)
        }
    }

    fun releaseSoon() {
        if (ours.isEmpty()) return
        handler.removeCallbacks(restore)
        handler.postDelayed(restore, 1500L)
    }

    fun restoreNow() {
        handler.removeCallbacks(restore)
        val am = manager
        if (am != null) for (s in ours) runCatching { am.adjustStreamVolume(s, AudioManager.ADJUST_UNMUTE, 0) }
        ours.clear()
    }
}
