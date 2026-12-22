package ai.dreibus.lanalive

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/** Listens only while Lana speaks. Echo-cancelled microphone; two ways to stop her: a stop word, or simply talking over her.
 *  Nothing is stored, shown or sent to a model. Main thread only, except the microphone reader. */
internal class LanaStopEar(private val context: Context, private val diagnostic: (String) -> Unit, private val onStop: () -> Unit) {
    companion object {
        /** While true, losing audio focus to our own recognizer must not cut Lana's voice. */
        @Volatile var active = false
            private set
        /** Shown on screen so a failure on a real tablet can be understood. */
        @Volatile var onScreen: ((String) -> Unit)? = null
        private const val RATE = 16000
        private const val MAX_STARTS = 60
        private const val MAX_FAILURES = 3
    }
    private val handler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var record: AudioRecord? = null
    private var echo: AcousticEchoCanceler? = null
    @Volatile private var pipe: ParcelFileDescriptor.AutoCloseOutputStream? = null
    @Volatile private var generation = 0
    private var starts = 0
    private var failures = 0
    private var answer = ""

    private fun report(text: String) { diagnostic(text); onScreen?.invoke(text) }

    fun begin(text: String) {
        if (active) return
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return
        active = true; generation++; starts = 0; failures = 0; answer = text
        val own = openMicrophone(generation)
        // Without our own microphone (or before Android 13) the recognizer opens it itself.
        listen(generation, own && Build.VERSION.SDK_INT >= 33)
    }

    fun end() {
        if (!active && recognizer == null && record == null) return
        active = false; generation++
        handler.removeCallbacksAndMessages(null)
        runCatching { recognizer?.cancel() }; runCatching { recognizer?.destroy() }; recognizer = null
        closePipe()
        runCatching { echo?.release() }; echo = null
        record?.let { r -> runCatching { r.stop() }; runCatching { r.release() } }; record = null
        LanaBeepGuard.releaseSoon()
    }

    private fun stopNow(id: Int, how: String) {
        if (!active || id != generation) return
        end(); report("Стоп: $how"); onStop()
    }

    private fun closePipe() { val old = pipe; pipe = null; runCatching { old?.close() } }

    @android.annotation.SuppressLint("MissingPermission")
    private fun openMicrophone(id: Int): Boolean = try {
        val frame = RATE * LanaBargeIn.FRAME_MS / 1000
        val size = maxOf(AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT), frame * 8)
        val mic = AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, size)
        if (mic.state != AudioRecord.STATE_INITIALIZED) { mic.release(); false } else {
            record = mic
            if (AcousticEchoCanceler.isAvailable()) echo = runCatching { AcousticEchoCanceler.create(mic.audioSessionId)?.apply { enabled = true } }.getOrNull()
            mic.startRecording()
            Thread({
                val samples = ShortArray(frame); val bytes = ByteArray(frame * 2); val voice = LanaBargeIn(); var told = false
                while (active && id == generation) {
                    val n = runCatching { mic.read(samples, 0, frame) }.getOrDefault(-1)
                    if (n <= 0) break
                    for (i in 0 until n) { bytes[2 * i] = samples[i].toInt().toByte(); bytes[2 * i + 1] = (samples[i].toInt() shr 8).toByte() }
                    pipe?.let { out -> runCatching { out.write(bytes, 0, n * 2) }.onFailure { if (pipe === out) pipe = null } }
                    if (!told && voice.feed(LanaBargeIn.rms(samples, n))) { told = true; handler.post { stopNow(id, "ты заговорил, я замолчала") } }
                }
            }, "LanaStopEar").apply { isDaemon = true }.start()
            true
        }
    } catch (_: Exception) { runCatching { record?.release() }; record = null; false }

    private fun again(id: Int, delay: Long, piped: Boolean) {
        handler.postDelayed({ if (active && id == generation) listen(id, piped) }, delay)
    }

    private fun listen(id: Int, piped: Boolean) {
        if (++starts > MAX_STARTS) return
        var source: ParcelFileDescriptor? = null
        try {
            closePipe()
            val engine = recognizer ?: SpeechRecognizer.createSpeechRecognizer(context).also { recognizer = it }
            engine.setRecognitionListener(object : RecognitionListener {
                private fun live() = active && id == generation
                private fun check(results: Bundle?): Boolean {
                    if (!live()) return true
                    val found = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty().any { LanaStopWords.heard(it, answer) }
                    if (found) stopNow(id, "услышала твоё слово")
                    return found
                }
                override fun onPartialResults(results: Bundle?) { check(results) }
                override fun onResults(results: Bundle?) { failures = 0; if (!check(results)) again(id, 60L, piped) }
                override fun onError(code: Int) {
                    if (!live()) return
                    if (code == SpeechRecognizer.ERROR_NO_MATCH || code == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) { again(id, 60L, piped); return }
                    // The loudness detector keeps working even when word recognition is unavailable.
                    if (++failures >= MAX_FAILURES) report("Стоп-слова недоступны, код $code; слушаю по громкости") else again(id, 300L, piped)
                }
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            LanaBeepGuard.mute(context)
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            }
            if (piped && Build.VERSION.SDK_INT >= 33) {
                val ends = ParcelFileDescriptor.createPipe()
                source = ends[0]
                intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, ends[0])
                intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
                intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
                intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, RATE)
                pipe = ParcelFileDescriptor.AutoCloseOutputStream(ends[1])
            }
            engine.startListening(intent)
            // The recognizer has its own duplicate; ours is closed a little later so a slow binder call still finds it open.
            source?.let { s -> handler.postDelayed({ runCatching { s.close() } }, 2000L) }
        } catch (_: Exception) { runCatching { source?.close() }; closePipe() }
    }
}
