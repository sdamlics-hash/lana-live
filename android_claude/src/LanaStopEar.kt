package ai.dreibus.lanalive

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/** Listens only while Lana speaks and only for a stop word. Nothing it hears is stored, shown or sent to a model.
 *  Uses its own recognizer, destroyed before the normal listening starts. Main thread only. */
internal class LanaStopEar(private val context: Context, private val diagnostic: (String) -> Unit, private val onStop: () -> Unit) {
    companion object {
        /** While true, losing audio focus to our own recognizer must not cut Lana's voice. */
        @Volatile var active = false
            private set
        private const val MAX_STARTS = 40
        private const val MAX_FAILURES = 3
    }
    private val handler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var generation = 0
    private var starts = 0
    private var failures = 0
    private var answer = ""

    fun begin(text: String) {
        if (active) return
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return
        active = true; generation++; starts = 0; failures = 0; answer = text
        listen(generation)
    }

    fun end() {
        if (!active && recognizer == null) return
        active = false; generation++
        handler.removeCallbacksAndMessages(null)
        runCatching { recognizer?.cancel() }
        runCatching { recognizer?.destroy() }
        recognizer = null
        LanaBeepGuard.releaseSoon()
    }

    private fun again(id: Int, delay: Long) {
        handler.postDelayed({ if (active && id == generation) listen(id) }, delay)
    }

    private fun listen(id: Int) {
        if (++starts > MAX_STARTS) { end(); return }
        try {
            val engine = recognizer ?: SpeechRecognizer.createSpeechRecognizer(context).also { recognizer = it }
            engine.setRecognitionListener(object : RecognitionListener {
                private fun live() = active && id == generation
                private fun check(results: Bundle?): Boolean {
                    if (!live()) return true
                    val found = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty().any { LanaStopWords.heard(it, answer) }
                    if (found) { end(); diagnostic("Стоп: услышала голос во время ответа"); onStop() }
                    return found
                }
                override fun onPartialResults(results: Bundle?) { check(results) }
                override fun onResults(results: Bundle?) { failures = 0; if (!check(results)) again(id, 100L) }
                override fun onError(code: Int) {
                    if (!live()) return
                    if (code == SpeechRecognizer.ERROR_NO_MATCH || code == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) { again(id, 100L); return }
                    if (++failures >= MAX_FAILURES) { diagnostic("Стоп голосом недоступен, код $code. Коснись Ланы, чтобы остановить."); end() }
                    else again(id, 400L)
                }
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            LanaBeepGuard.mute(context)
            engine.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            })
        } catch (_: Exception) { end() }
    }
}
