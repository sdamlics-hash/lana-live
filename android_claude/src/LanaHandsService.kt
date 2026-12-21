package ai.dreibus.lanalive

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/** «Руки» Ланы: presses buttons, goes back/home, scrolls, reads the screen and draws a hint frame on top.
 *  The owner turns it on once in Android settings. Never presses send/pay/delete-type buttons.
 *  Volume-down while Lana talks stops her instantly, from any app. */
class LanaHandsService : AccessibilityService() {
    companion object {
        @Volatile var instance: LanaHandsService? = null
            private set
        fun enabled() = instance != null
        fun openSettings(context: Context): Boolean = runCatching {
            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
        }.getOrDefault(false)
    }

    private val main = Handler(Looper.getMainLooper())
    private var overlay: View? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        serviceInfo = serviceInfo.apply { flags = flags or AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS }
    }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}
    override fun onUnbind(intent: Intent?): Boolean { instance = null; removeOverlay(); return super.onUnbind(intent) }
    override fun onDestroy() { instance = null; removeOverlay(); super.onDestroy() }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN && LanaInterrupt.busy()) {
            if (event.action == KeyEvent.ACTION_DOWN) LanaInterrupt.now()
            return true
        }
        return false
    }

    private fun nodes(): List<AccessibilityNodeInfo> {
        val out = ArrayList<AccessibilityNodeInfo>()
        val roots = runCatching { windows.mapNotNull { it.root } }.getOrDefault(emptyList()).ifEmpty { listOfNotNull(rootInActiveWindow) }
        fun walk(n: AccessibilityNodeInfo?, depth: Int) {
            if (n == null || depth > 40 || out.size > 1500) return
            out += n
            for (i in 0 until n.childCount) walk(n.getChild(i), depth + 1)
        }
        roots.forEach { walk(it, 0) }
        return out
    }
    private fun label(n: AccessibilityNodeInfo): String = (n.text ?: n.contentDescription ?: "").toString().trim()

    private fun find(target: String): AccessibilityNodeInfo? {
        val want = LanaAppIntent.normalize(target)
        if (want.isEmpty()) return null
        val all = nodes().filter { it.isVisibleToUser && label(it).isNotEmpty() }
        val scored = all.mapNotNull { n ->
            val l = LanaAppIntent.normalize(label(n))
            val s = when { l == want -> 3; l.startsWith(want) || (want.startsWith(l) && l.length >= 3) -> 2; l.contains(want) -> 1; else -> 0 }
            if (s > 0) n to s else null
        }
        return scored.maxByOrNull { it.second }?.first
    }
    private fun clickable(n: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var c: AccessibilityNodeInfo? = n
        var hops = 0
        while (c != null && hops < 6) { if (c.isClickable) return c; c = c.parent; hops++ }
        return null
    }

    fun tap(target: String, who: String): String {
        val node = find(target) ?: return "Не вижу на экране «$target», $who. Скажи «прочитай экран» — перечислю, что есть."
        val name = label(node)
        if (LanaAppIntent.dangerous(name) || LanaAppIntent.dangerous(target))
            return "Кнопку «$name» нажми сам, $who: отправку, оплату и удаление подтверждаешь ты. Показываю, где она.".also { highlight(node) }
        val target2 = clickable(node) ?: return "«$name» вижу, но это не кнопка, $who.".also { highlight(node) }
        highlight(node, 900)
        return if (target2.performAction(AccessibilityNodeInfo.ACTION_CLICK)) "Нажала «$name», $who." else "Не получилось нажать «$name», $who."
    }

    fun point(target: String, who: String): String {
        val node = find(target) ?: return "Не вижу на экране «$target», $who."
        highlight(node)
        return "Вот здесь, $who — в золотой рамке: «${label(node)}»."
    }

    fun nav(action: String, who: String): String {
        val code = when (action) {
            "back" -> GLOBAL_ACTION_BACK; "home" -> GLOBAL_ACTION_HOME
            "recents" -> GLOBAL_ACTION_RECENTS; else -> GLOBAL_ACTION_NOTIFICATIONS
        }
        return if (performGlobalAction(code)) when (action) {
            "back" -> "Назад, $who."; "home" -> "На главном экране, $who."; "recents" -> "Открытые приложения, $who."; else -> "Уведомления открыты, $who."
        } else "Не получилось, $who."
    }

    fun scroll(forward: Boolean, who: String): String {
        val node = nodes().filter { it.isScrollable && it.isVisibleToUser }.maxByOrNull { val r = Rect(); it.getBoundsInScreen(r); r.width() * r.height() }
            ?: return "Здесь нечего листать, $who."
        val ok = node.performAction(if (forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)
        return if (ok) (if (forward) "Листаю вниз, $who." else "Листаю вверх, $who.") else "Дальше листать некуда, $who."
    }

    fun readScreen(who: String): String {
        val seen = LinkedHashSet<String>()
        for (n in nodes()) {
            if (!n.isVisibleToUser) continue
            val l = label(n).replace(Regex("\\s+"), " ")
            if (l.length in 1..120 && n.packageName?.toString() != packageName) seen += l
            if (seen.size >= 25) break
        }
        if (seen.isEmpty()) return "На экране сейчас только я, $who. Открой другое приложение и спроси ещё раз."
        return "На экране, $who: " + seen.joinToString("; ") + "."
    }

    /** Gold frame on top of any app for a few seconds (accessibility overlay: no extra permission). */
    fun highlight(node: AccessibilityNodeInfo, millis: Long = 4500) {
        val r = Rect(); node.getBoundsInScreen(r)
        if (r.isEmpty) return
        main.post {
            removeOverlay()
            val wm = getSystemService(WindowManager::class.java) ?: return@post
            val pad = (8 * resources.displayMetrics.density).toInt()
            val view = object : View(this) {
                private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 4 * resources.displayMetrics.density; color = Color.rgb(255, 196, 64) }
                private val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = Color.argb(46, 255, 196, 64) }
                override fun onDraw(canvas: Canvas) {
                    val inset = paint.strokeWidth
                    val rr = android.graphics.RectF(inset, inset, width - inset, height - inset)
                    canvas.drawRoundRect(rr, 18f, 18f, glow); canvas.drawRoundRect(rr, 18f, 18f, paint)
                }
            }
            val lp = WindowManager.LayoutParams(r.width() + pad * 2, r.height() + pad * 2,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT).apply { gravity = Gravity.TOP or Gravity.START; x = r.left - pad; y = r.top - pad }
            if (runCatching { wm.addView(view, lp) }.isSuccess) { overlay = view; main.postDelayed({ if (overlay === view) removeOverlay() }, millis) }
        }
    }
    private fun removeOverlay() {
        val v = overlay ?: return
        overlay = null
        runCatching { getSystemService(WindowManager::class.java)?.removeView(v) }
    }
}
