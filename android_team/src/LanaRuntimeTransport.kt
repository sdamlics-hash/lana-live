package ai.dreibus.lanalive

import android.content.Context
import android.os.Handler
import android.os.Looper
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/** Bounded worker and durable context are Service-owned. Credentials never enter diagnostics. */
internal object LanaTraffic {
    @Volatile var pending = false
        private set
    @Volatile var receivedAt = 0L
        private set
    private var generation = 0L
    @Synchronized fun begin(): Long { generation++; pending=true; receivedAt=0L; return generation }
    @Synchronized fun finish(id:Long, success:Boolean) {
        if(id!=generation)return
        pending=false
        receivedAt=if(success) android.os.SystemClock.elapsedRealtime() else 0L
    }
}
internal class LanaRuntimeTransport(private val context: Context, private val diagnostic: (String) -> Unit = {}) : LanaConversationRuntime.Transport {
    private val main = Handler(Looper.getMainLooper())
    private val worker = ThreadPoolExecutor(1,1,30,TimeUnit.SECONDS,ArrayBlockingQueue(2),{ task -> Thread(task,"LanaDialogue").apply { isDaemon = true } })
    private val storage = LanaDialogueStorage(context)
    private val history = LanaLegacyHistory({ storage.read(it) },{ scope, raw -> storage.write(scope,raw) })
    private fun scope(request: LanaRuntimeRequest): String {
        val fingerprint = java.util.Base64.getEncoder().encodeToString(java.security.MessageDigest.getInstance("SHA-256").digest(request.token.toByteArray(Charsets.UTF_8)))
        return request.address+"|"+request.conversationId+"|"+request.legacy+"|"+fingerprint
    }
    override fun ask(request: LanaRuntimeRequest, complete: (String?, String?) -> Unit): LanaConversationRuntime.Cancel {
        val prior = if (request.legacy) history.snapshot(scope(request),diagnostic) else emptyList()
        if (request.legacy) {
            val error = LanaLegacyQuota.claim(context)
            if (error != null) { complete(null,error); return LanaConversationRuntime.Cancel {} }
        }
        val queuedAt = android.os.SystemClock.elapsedRealtime()
        val cancelled = java.util.concurrent.atomic.AtomicBoolean(false)
        val trafficId = LanaTraffic.begin()
        val cancellation = LanaHttpCancellation()
        val future = try { worker.submit {
            val startedAt = android.os.SystemClock.elapsedRealtime()
            val answer = runCatching { LanaChatClient.ask(request.address,request.token,request.conversationId,request.prompt,request.notes,request.legacy,prior,cancellation=cancellation) }
            val finishedAt = android.os.SystemClock.elapsedRealtime()
            val timing = LanaDialogueTiming(queuedAt,startedAt,finishedAt,prior.size / 2,answer.isSuccess)
            main.post {
                if (!cancelled.get()) {
                    LanaTraffic.finish(trafficId,answer.isSuccess && !answer.getOrNull().isNullOrBlank())
                    runCatching { diagnostic(timing.report()) }
                    if (answer.isSuccess) complete(answer.getOrNull(),null)
                    else {
                        val failure = answer.exceptionOrNull()
                        if (failure is LanaChatTimeout) {
                            runCatching { diagnostic("HTTP timeout stage=" + failure.stage + "; repeat=none") }
                        }
                        val reason = when (failure) {
                            is LanaChatTimeout -> failure.message ?: "Время ожидания связи истекло."
                            is LanaChatFailure -> failure.message ?: "Сервер отклонил запрос."
                            is java.net.SocketTimeoutException -> "Сервер не ответил вовремя."
                            is java.net.UnknownHostException -> "Адрес сервера не найден. Временный адрес мог измениться."
                            is javax.net.ssl.SSLException -> "Не удалось подтвердить защищённое соединение с сервером."
                            is IllegalArgumentException, is org.json.JSONException -> "Настройки запроса или формат ответа сервера несовместимы."
                            else -> "Связь с сервером прервалась."
                        }
                        complete(null,reason + " Автоматического повтора нет.")
                    }
                }
            }
        } } catch (_: java.util.concurrent.RejectedExecutionException) {
            LanaTraffic.finish(trafficId,false)
            complete(null,"Предыдущий запрос ещё завершается. Дождись его остановки и повтори вопрос.")
            return LanaConversationRuntime.Cancel {}
        }
        return LanaConversationRuntime.Cancel {
            cancelled.set(true)
            LanaTraffic.finish(trafficId,false)
            cancellation.cancel { connection ->
                // disconnect() may wait on platform networking; never block STOP on the UI thread.
                Thread({ runCatching { connection.disconnect() } },"LanaHttpCancel").apply { isDaemon = true }.start()
            }
            future.cancel(true)
            worker.purge() // Cancelled queued requests must not block a fresh turn after STOP.
        }
    }
    /** Local-only memory lookup. Never sends a model request or changes saved dialogue. */
    fun recall(request: LanaRuntimeRequest): String {
        if (!request.legacy) return LanaDialogueRecall.reply(false, emptyList())
        val prior = history.snapshot(scope(request), diagnostic)
        return LanaDialogueRecall.reply(true, prior, history.storageWarning != null)
    }
    fun accepted(request: LanaRuntimeRequest, answer: String): Boolean = !request.legacy || history.commit(scope(request),request.question,answer)
    fun close() { worker.shutdownNow(); main.removeCallbacksAndMessages(null) }
}
