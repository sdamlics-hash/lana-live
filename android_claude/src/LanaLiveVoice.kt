package ai.dreibus.lanalive

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Base64
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/** «Живой голос»: GPT Realtime speech-to-speech over one WebSocket. Lana answers while the owner is still
 *  finishing, and he can talk over her (server voice detection cuts her off). Paid per minute, so:
 *  started only by the owner's button, max 5 minutes per session, 15 minutes per day, ends after 60 s of silence. */
internal class LanaLiveVoice(
    private val context: Context,
    private val onStatus: (String) -> Unit,
    private val onLine: (String) -> Unit,
    private val onEnd: (String) -> Unit,
) {
    companion object {
        const val MODEL = "gpt-realtime-mini"
        const val RATE = 24000
        const val SESSION_MS = 5 * 60_000L
        const val DAY_MS = 15 * 60_000L
        const val SILENCE_MS = 60_000L
        private const val PREFS = "lana_live_voice"

        fun usedToday(context: Context): Long {
            val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            return if (p.getString("day", "") == java.time.LocalDate.now().toString()) p.getLong("ms", 0L) else 0L
        }
        private fun addUsed(context: Context, ms: Long) {
            val today = java.time.LocalDate.now().toString()
            val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val base = if (p.getString("day", "") == today) p.getLong("ms", 0L) else 0L
            p.edit().putString("day", today).putLong("ms", base + ms).apply()
        }

        fun sessionUpdate(instructions: String): String = JSONObject()
            .put("type", "session.update")
            .put("session", JSONObject()
                .put("type", "realtime")
                .put("instructions", instructions)
                .put("output_modalities", JSONArray().put("audio"))
                .put("audio", JSONObject()
                    .put("input", JSONObject()
                        .put("format", JSONObject().put("type", "audio/pcm").put("rate", RATE))
                        .put("transcription", JSONObject().put("model", "gpt-4o-mini-transcribe").put("language", "ru"))
                        .put("turn_detection", JSONObject().put("type", "server_vad").put("silence_duration_ms", 450).put("interrupt_response", true).put("create_response", true)))
                    .put("output", JSONObject()
                        .put("format", JSONObject().put("type", "audio/pcm").put("rate", RATE))
                        .put("voice", "marin"))))
            .toString()

        /** 48 kHz mono PCM16 -> 24 kHz by averaging sample pairs. */
        fun downsample(input: ShortArray, count: Int): ByteArray {
            val n = count / 2
            val out = ByteArray(n * 2)
            for (i in 0 until n) {
                val v = (input[2 * i].toInt() + input[2 * i + 1].toInt()) / 2
                out[2 * i] = (v and 0xff).toByte(); out[2 * i + 1] = ((v shr 8) and 0xff).toByte()
            }
            return out
        }
    }

    private val main = Handler(Looper.getMainLooper())
    private val audio = context.getSystemService(AudioManager::class.java)
    private var socket: WebSocket? = null
    private var client: OkHttpClient? = null
    private var record: AudioRecord? = null
    private var track: AudioTrack? = null
    private val playQueue = LinkedBlockingQueue<ByteArray>()
    @Volatile private var running = false
    @Volatile private var opened = false
    @Volatile private var talking = false
    private var startedAt = 0L
    @Volatile private var lastActivity = 0L
    private var oldMode = AudioManager.MODE_NORMAL
    val active get() = running
    val speaking get() = talking

    private val watchdog = object : Runnable {
        override fun run() {
            if (!running) return
            val now = SystemClock.elapsedRealtime()
            val used = now - startedAt
            when {
                used >= SESSION_MS -> stop("5 минут прошло — живой голос выключен, бережём лимит. Нажми ещё раз, если нужно.")
                usedToday(context) + used >= DAY_MS -> stop("На сегодня 15 минут живого голоса израсходованы. Обычный разговор работает.")
                now - lastActivity >= SILENCE_MS -> stop("Минуту тишины — выключила живой голос.")
                else -> main.postDelayed(this, 1000)
            }
        }
    }

    fun start(key: String, instructions: String) {
        if (running) return
        if (usedToday(context) >= DAY_MS) { onEnd("На сегодня 15 минут живого голоса израсходованы."); return }
        running = true; opened = false
        startedAt = SystemClock.elapsedRealtime(); lastActivity = startedAt
        onStatus("Подключаю живой голос…")
        val http = OkHttpClient.Builder().readTimeout(0, TimeUnit.MILLISECONDS).pingInterval(20, TimeUnit.SECONDS).build()
        client = http
        val request = Request.Builder().url("wss://api.openai.com/v1/realtime?model=$MODEL")
            .header("Authorization", "Bearer $key").build()
        socket = http.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                opened = true
                webSocket.send(sessionUpdate(instructions))
                main.post { if (running) beginAudio() }
            }
            override fun onMessage(webSocket: WebSocket, text: String) { handle(text) }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                val why = when (response?.code) {
                    401 -> "ключ GPT не принят"
                    429 -> "лимит OpenAI исчерпан"
                    403, 404 -> "модель живого голоса недоступна для этого ключа"
                    else -> "связь прервалась"
                }
                main.post { stop("Живой голос: $why. Обычный разговор работает.") }
            }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) { main.post { stop("Живой голос завершён.") } }
        })
        main.postDelayed(watchdog, 1000)
    }

    private fun handle(text: String) {
        val event = runCatching { JSONObject(text) }.getOrNull() ?: return
        when (event.optString("type")) {
            "response.output_audio.delta", "response.audio.delta" -> {
                val bytes = runCatching { Base64.decode(event.optString("delta"), Base64.DEFAULT) }.getOrNull() ?: return
                talking = true; lastActivity = SystemClock.elapsedRealtime()
                playQueue.offer(bytes)
                main.post { if (running) onStatus("Живой голос: отвечаю (перебей — я замолчу)") }
            }
            "input_audio_buffer.speech_started" -> {
                lastActivity = SystemClock.elapsedRealtime()
                clearPlayback()
                main.post { if (running) onStatus("Живой голос: слушаю…") }
            }
            "conversation.item.input_audio_transcription.completed" ->
                event.optString("transcript").trim().takeIf { it.isNotEmpty() }?.let { t -> main.post { onLine("Вы: $t") } }
            "response.output_audio_transcript.done", "response.audio_transcript.done" ->
                event.optString("transcript").trim().takeIf { it.isNotEmpty() }?.let { t -> main.post { onLine("LANA: $t") } }
            "response.done" -> { talking = false; main.post { if (running) onStatus("Живой голос: говори, я слушаю") } }
            "session.updated" -> main.post { if (running) onStatus("Живой голос включён — говори, Сандик!") }
            "error" -> {
                val message = event.optJSONObject("error")?.optString("message").orEmpty().take(160)
                main.post { if (running) { onStatus("Живой голос: ошибка — $message"); if (!opened || message.contains("session", true)) stop("Живой голос не запустился: $message") } }
            }
        }
    }

    private fun routeToSpeaker() {
        val am = audio ?: return
        oldMode = am.mode
        runCatching { am.mode = AudioManager.MODE_IN_COMMUNICATION }
        if (Build.VERSION.SDK_INT >= 31) {
            am.availableCommunicationDevices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }?.let { runCatching { am.setCommunicationDevice(it) } }
        } else @Suppress("DEPRECATION") runCatching { am.isSpeakerphoneOn = true }
    }
    private fun restoreAudio() {
        val am = audio ?: return
        if (Build.VERSION.SDK_INT >= 31) runCatching { am.clearCommunicationDevice() } else @Suppress("DEPRECATION") runCatching { am.isSpeakerphoneOn = false }
        runCatching { am.mode = oldMode }
    }

    @android.annotation.SuppressLint("MissingPermission")
    private fun beginAudio() {
        routeToSpeaker()
        val inRate = 48000
        val minIn = AudioRecord.getMinBufferSize(inRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val rec = runCatching { AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, inRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(minIn, inRate / 5 * 2)) }.getOrNull()
        if (rec == null || rec.state != AudioRecord.STATE_INITIALIZED) { rec?.release(); stop("Микрофон занят. Останови обычный разговор и попробуй снова."); return }
        if (AcousticEchoCanceler.isAvailable()) runCatching { AcousticEchoCanceler.create(rec.audioSessionId)?.enabled = true }
        if (NoiseSuppressor.isAvailable()) runCatching { NoiseSuppressor.create(rec.audioSessionId)?.enabled = true }
        record = rec
        val minOut = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val out = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
            .setTransferMode(AudioTrack.MODE_STREAM).setBufferSizeInBytes(maxOf(minOut, RATE)).build()
        track = out
        out.play()
        rec.startRecording()
        Thread {
            val buf = ShortArray(inRate / 10) // 100 ms
            runCatching {
                while (running) {
                    val n = rec.read(buf, 0, buf.size)
                    if (n <= 0) { if (n < 0) break else continue }
                    val pcm = downsample(buf, n)
                    val msg = JSONObject().put("type", "input_audio_buffer.append").put("audio", Base64.encodeToString(pcm, Base64.NO_WRAP)).toString()
                    socket?.send(msg)
                }
            }
            runCatching { rec.release() }
        }.apply { isDaemon = true; name = "LanaLiveMic" }.start()
        Thread {
            runCatching {
                while (running) {
                    val chunk = playQueue.poll(200, TimeUnit.MILLISECONDS) ?: continue
                    if (running) out.write(chunk, 0, chunk.size)
                }
            }
            runCatching { out.release() }
        }.apply { isDaemon = true; name = "LanaLiveSpeaker" }.start()
    }

    private fun clearPlayback() {
        playQueue.clear(); talking = false
        track?.let { runCatching { it.pause(); it.flush(); it.play() } }
    }

    /** Stop the live voice instantly (button, tap on Lana, volume-down). */
    fun stop(reason: String = "Живой голос выключен.") {
        if (!running) return
        running = false
        main.removeCallbacks(watchdog)
        addUsed(context, SystemClock.elapsedRealtime() - startedAt)
        playQueue.clear()
        runCatching { socket?.close(1000, "owner_stop") }; socket = null
        // The mic and speaker threads release their own devices when they see running == false.
        runCatching { record?.stop() }; record = null
        runCatching { track?.pause(); track?.flush() }; track = null
        restoreAudio()
        client?.dispatcher?.executorService?.shutdown(); client = null
        talking = false
        onEnd(reason)
    }
}
