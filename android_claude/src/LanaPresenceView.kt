package ai.dreibus.lanalive

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.view.View
import kotlin.math.min

/** Full portrait rendering. The illustration is a bundled local WebP resource,
 * never downloaded at runtime. Voice-state animation is only visual feedback.
 */
internal class LanaPresenceView(context: Context) : View(context) {
    companion object {
        const val GOLD_NAME = "GOLD Trading"
        const val GOLD_TEAM = "12 апостолов"
        const val GOLD_DISCONNECTED = "Не подключён"
    }

    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var phase = 0f
    private var state = "Готова"
    private var goldStatus = GOLD_DISCONNECTED
    private var goldReceivedAt: Long? = null
    private val goldBounds = RectF()
    var onGoldClick: (() -> Unit)? = null
        set(value) {
            field = value
            isClickable = value != null
            isFocusable = value != null
        }

    fun setGoldStatus(value: String, received: Boolean = false) {
        goldStatus = value
        goldReceivedAt = if (received) android.os.SystemClock.elapsedRealtime() else null
        describeScene()
        invalidate()
    }

    /** 1147: tap on Lana herself while she thinks or talks = instant stop. */
    var onLanaTap: (() -> Unit)? = null
    private var touchOnGold = true

    override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
        if (event.actionMasked == android.view.MotionEvent.ACTION_DOWN) {
            touchOnGold = goldBounds.contains(event.x, event.y)
            if (!touchOnGold && (onLanaTap == null || !animated)) return false
            if (!isClickable) isClickable = true
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        if (!touchOnGold) { onLanaTap?.invoke(); return onLanaTap != null }
        val open = onGoldClick ?: return false
        open()
        return true
    }

    private fun describeScene() {
        contentDescription = "LANA: $state. Локальный разговор. Облачные помощники недоступны офлайн. " +
            "Obsidian: макет памяти. $GOLD_NAME, $GOLD_TEAM: $goldStatus."
    }


    private val animated get() = state in setOf("Слушаю", "Думаю", "Отвечаю")
    private val animator = ValueAnimator.ofFloat(0f,1f).apply {
        duration=1700L
        repeatCount=ValueAnimator.INFINITE
        repeatMode=ValueAnimator.RESTART
        addUpdateListener { phase=it.animatedValue as Float; invalidate() }
    }
    fun update(value:String) {
        state = when {
            value.startsWith("Слушаю") -> "Слушаю"
            value.startsWith("Думаю") || value.startsWith("Передаю") -> "Думаю"
            value.startsWith("Отвечаю") -> "Отвечаю"
            value.contains("остановлен",true) -> "Остановлена"
            else -> value.take(40)
        }
        describeScene()
        manageMotion(); invalidate()
    }
    private fun manageMotion() {
        if (isAttachedToWindow && isShown) {
            if (!animator.isStarted) animator.start()
        } else { animator.cancel(); phase=0f }
    }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); manageMotion() }
    override fun onDetachedFromWindow() { animator.cancel(); super.onDetachedFromWindow() }
    override fun onVisibilityChanged(changedView:View,visibility:Int) {
        super.onVisibilityChanged(changedView,visibility)
        if (isAttachedToWindow) manageMotion()
    }
    private val lanaPortrait by lazy {
        BitmapFactory.decodeResource(resources, R.drawable.lana_face_1097)
    }
    private val assistantPortraits by lazy {
        listOf(R.drawable.lana_gpt_1097, R.drawable.lana_claude_1097, R.drawable.lana_gemini_1097)
            .map { BitmapFactory.decodeResource(resources, it) }
    }
    private val goldIngot by lazy {
        (context.getDrawable(R.drawable.lana_gold_ingot) as? android.graphics.drawable.BitmapDrawable)
            ?.apply { setFilterBitmap(true) }
    }
    private val roadMeasure = PathMeasure()
    private val sparkPosition = FloatArray(2)
    private val chestLettering = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(255, 216, 147)
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        setShadowLayer(2f, 0f, 1f, Color.BLACK)
    }
    private val portraitPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private fun drawPortrait(canvas: Canvas, frame: RectF, image: Bitmap?) {
        if (image == null) return
        val save = canvas.save()
        val clip = Path().apply { addCircle(frame.centerX(), frame.centerY(), frame.width()/2f, Path.Direction.CW) }
        canvas.clipPath(clip)
        canvas.drawBitmap(image, null, frame, portraitPaint)
        canvas.restoreToCount(save)
    }
    /** Voice-phase feedback outside the portrait. Animation is cosmetic and
     * driven only by the current state, never a fabricated microphone meter.
     */
    private fun drawVoiceActivity(canvas: Canvas, centerX: Float, centerY: Float, unit: Float) {
        if (!animated) return
        strokePaint.reset()
        strokePaint.isAntiAlias = true
        strokePaint.strokeCap = Paint.Cap.ROUND
        val green = Color.rgb(48,154,91)
        val gold = Color.rgb(185,138,58)
        when(state) {
            "Слушаю" -> {
                strokePaint.style = Paint.Style.STROKE
                strokePaint.strokeWidth = maxOf(1.5f,unit*.16f)
                strokePaint.color = Color.argb((110+100*phase).toInt(),48,154,91)
                canvas.drawCircle(centerX,centerY,unit*(.45f+.36f*phase),strokePaint)
                strokePaint.style = Paint.Style.FILL
                strokePaint.color = green
                canvas.drawCircle(centerX,centerY,unit*.26f,strokePaint)
            }
            "Думаю" -> {
                strokePaint.style = Paint.Style.FILL
                for(i in 0..2) {
                    strokePaint.color = if(i == (phase*3f).toInt().coerceIn(0,2)) gold else Color.argb(90,185,138,58)
                    canvas.drawCircle(centerX+(i-1)*unit*.82f,centerY,unit*.23f,strokePaint)
                }
            }
            "Отвечаю" -> {
                strokePaint.style = Paint.Style.STROKE
                strokePaint.strokeWidth = maxOf(1.6f,unit*.2f)
                strokePaint.color = Color.rgb(175,101,77)
                for(i in 0..4) {
                    val amplitude = if(i%2==0) .38f else .75f
                    val half = unit*(amplitude+.20f*phase)
                    val x=centerX+(i-2)*unit*.52f
                    canvas.drawLine(x,centerY-half,x,centerY+half,strokePaint)
                }
            }
        }
    }
    private val starShape = Path()
    private fun drawStar(canvas: Canvas, x: Float, y: Float, size: Float, color: Int, paint: Paint) {
        val inset = size * .25f
        starShape.rewind()
        starShape.moveTo(x, y - size)
        starShape.lineTo(x + inset, y - inset)
        starShape.lineTo(x + size, y)
        starShape.lineTo(x + inset, y + inset)
        starShape.lineTo(x, y + size)
        starShape.lineTo(x - inset, y + inset)
        starShape.lineTo(x - size, y)
        starShape.lineTo(x - inset, y - inset)
        starShape.close()
        paint.color = color
        canvas.drawPath(starShape, paint)
    }
    override fun onDraw(canvas:Canvas) {
        super.onDraw(canvas)
        if(width<=0||height<=0)return
        val density=resources.displayMetrics.density
        val w=width.toFloat()
        val h=height.toFloat()
        val targetWidth = min(w * .58f, h * .53f)
        val frame = RectF((w - targetWidth) / 2f, h * .325f, (w + targetWidth) / 2f, h * .325f + targetWidth)
        val orbit=Paint(Paint.ANTI_ALIAS_FLAG)
        orbit.shader=LinearGradient(0f,0f,w,h,intArrayOf(Color.rgb(8,10,16),Color.rgb(29,23,26),Color.rgb(8,10,16)),null,Shader.TileMode.CLAMP)
        canvas.drawRoundRect(RectF(0f,0f,w,h),18*density,18*density,orbit)
        orbit.shader=null
        fun stars(x:Float,y:Float,r:Float,tint:Int,count:Int) {
            orbit.style=Paint.Style.STROKE
            orbit.strokeWidth=density
            orbit.color=Color.argb(80,Color.red(tint),Color.green(tint),Color.blue(tint))
            canvas.drawCircle(x,y,r,orbit)
            orbit.strokeWidth=2*density
            orbit.color=tint
            canvas.drawCircle(x,y,r+2*density,orbit)
            orbit.style=Paint.Style.FILL
            for(i in 0 until count) {
                val angle=i*6.283185/count+phase*6.283185
                orbit.color=tint
                canvas.drawCircle(x+kotlin.math.cos(angle).toFloat()*r,y+kotlin.math.sin(angle).toFloat()*r,2f*density,orbit)
            }
        }
        val radius = min(w * .091f, h * .10f)
        val nodeY = maxOf(radius + 7 * density, h * .116f)
        val slotWidth = w / 4
        fun label(value: String, x: Float, y: Float, size: Float, color: Int) {
            orbit.textAlign = Paint.Align.CENTER
            orbit.textSize = size * resources.displayMetrics.scaledDensity
            val measured = orbit.measureText(value)
            val limit = slotWidth - 8 * density
            if (measured > limit && limit > 0) orbit.textSize *= limit / measured
            orbit.color = color
            canvas.drawText(value, x, y, orbit)
        }
        fun node(x: Float, y: Float, name: String, image: Bitmap?, tint: Int, status: String, statusColor: Int) {
            stars(x, y, radius + 3 * density, tint, 6)
            drawPortrait(canvas, RectF(x - radius, y - radius, x + radius, y + radius), image)
            orbit.typeface = Typeface.DEFAULT_BOLD
            label(name, x, y + radius + 16 * density, 15f, Color.rgb(235, 231, 225))
            orbit.typeface = Typeface.DEFAULT
            label(status, x, y + radius + 29 * density, 11f, statusColor)
        }
        val colors = listOf(Color.rgb(70, 165, 255), Color.rgb(246, 165, 70), Color.rgb(169, 113, 243))
        val names = listOf("ChatGPT", "Claude", "Gemini")
        val nowMs = android.os.SystemClock.elapsedRealtime()
        val online = List(names.size) { LanaAiLink.shared.online(it, nowMs) }
        val gold = Color.rgb(245, 181, 78)
        fun drawRoad(road: Path) { /* lines removed by owner request: only stars travel */ }
        for (i in names.indices) {
            val x = w / 2 + (i - 1) * w * .34f
            val startY = nodeY + radius + 35 * density
            val endX = frame.centerX() + (i - 1) * targetWidth * .38f
            val endY = frame.top + targetWidth * .19f
            val road = Path().apply {
                moveTo(x, startY)
                cubicTo(x, startY + 16 * density, endX, endY - 18 * density, endX, endY)
            }
            drawRoad(road)

            // Stars run only while this assistant is being asked (Lana -> assistant) and briefly back after its reply.
            val flow = LanaAiLink.shared.flow(i, nowMs)
            if (flow != LanaAiLink.Flow.NONE) {
                roadMeasure.setPath(road, false)
                orbit.style = Paint.Style.FILL
                for (spark in 0..5) {
                    val forward = (phase * 2f + spark * .16f) % 1f
                    val position = if (flow == LanaAiLink.Flow.TO_LANA) forward else 1 - forward
                    if (roadMeasure.getPosTan(position * roadMeasure.length, sparkPosition, null)) {
                        val fade = 255 - spark * 30
                        orbit.color = Color.argb(fade / 3, 255, 214, 120)
                        canvas.drawCircle(sparkPosition[0], sparkPosition[1], 9 * density, orbit)
                        drawStar(canvas, sparkPosition[0], sparkPosition[1], 6.5f * density, Color.argb(fade, 255, 240, 190), orbit)
                    }
                }
            }
            node(x, nodeY, names[i], assistantPortraits[i], colors[i],
                if (online[i]) "Онлайн" else "Офлайн",
                if (online[i]) Color.rgb(96, 220, 140) else Color.WHITE)
        }
        val goldX = slotWidth * 3.5f
        val goldRadius = min(radius, w * .072f)
        val goldY = (h * .67f).coerceAtMost(h - goldRadius - 48 * density)
        val goldEndX = frame.right - targetWidth * .04f
        val goldEndY = frame.centerY()
        val goldRoad = Path().apply {
            moveTo(goldX - goldRadius, goldY)
            cubicTo(goldX - goldRadius - slotWidth * .19f, goldY, goldEndX + slotWidth * .2f, goldEndY, goldEndX, goldEndY)
        }
        drawRoad(goldRoad)
        val elapsed = goldReceivedAt?.let { android.os.SystemClock.elapsedRealtime() - it }
        if (elapsed != null && elapsed in 0L..1400L) {
            roadMeasure.setPath(goldRoad, false)
            val fraction = elapsed / 1400f
            if (roadMeasure.getPosTan(fraction * roadMeasure.length, sparkPosition, null)) {
                drawStar(canvas, sparkPosition[0], sparkPosition[1], 4 * density, gold, orbit)
            }
        }
        goldBounds.set(goldX - slotWidth / 2, goldY - goldRadius - 4 * density,
            goldX + slotWidth / 2, goldY + goldRadius + 45 * density)
        orbit.color = Color.rgb(45, 33, 17)
        canvas.drawCircle(goldX, goldY, goldRadius, orbit)

        orbit.style = Paint.Style.STROKE
        orbit.strokeWidth = 1.5f * density
        orbit.color = gold
        canvas.drawCircle(goldX, goldY, goldRadius, orbit)
        canvas.drawCircle(goldX, goldY, goldRadius * .72f, orbit)
        orbit.style = Paint.Style.FILL
        for (marker in 0 until 12) {
            val angle = marker * Math.PI / 6
            val x = goldX + kotlin.math.cos(angle).toFloat() * goldRadius * .86f
            val y = goldY + kotlin.math.sin(angle).toFloat() * goldRadius * .86f
            canvas.drawCircle(x, y, maxOf(1f, 1.5f * density), orbit)
        }
        goldIngot?.apply {
            val halfWidth = goldRadius * .67f
            val halfHeight = halfWidth * intrinsicHeight / intrinsicWidth
            setBounds(
                (goldX - halfWidth).toInt(), (goldY - halfHeight).toInt(),
                (goldX + halfWidth).toInt(), (goldY + halfHeight).toInt()
            )
            draw(canvas)
        }
        orbit.typeface = Typeface.DEFAULT_BOLD
        label(GOLD_NAME, goldX, goldY + goldRadius + 16 * density, 14f, gold)
        orbit.typeface = Typeface.DEFAULT
        label(GOLD_TEAM, goldX, goldY + goldRadius + 28 * density, 11f, Color.rgb(235, 218, 180))
        label(goldStatus, goldX, goldY + goldRadius + 40 * density, 10f, Color.rgb(216, 209, 205))

        stars(frame.centerX(), frame.centerY(), targetWidth * .53f, gold, 14)
        drawPortrait(canvas, frame, lanaPortrait)
        chestLettering.textSize = frame.width() * .066f
        canvas.drawText("AI Lana", frame.centerX(), frame.top + frame.height() * .865f, chestLettering)
        orbit.color=Color.rgb(188,151,255)
        orbit.textAlign=Paint.Align.CENTER
        orbit.textSize=14f*resources.displayMetrics.scaledDensity
        canvas.drawText("◆ Obsidian · макет памяти",w/2,h*.91f,orbit)
        val accent=when(state) {
            "Слушаю" -> Color.rgb(50,153,95)
            "Думаю" -> Color.rgb(195,152,76)
            "Отвечаю" -> Color.rgb(195,123,101)
            else -> Color.rgb(117,164,123)
        }
        // The badge lives above the portrait, not on the face. A separate
        // drawable path avoids the masked fox/halo bug seen in 1036-1038.
        // No corner leaf badge: keep the portrait unobstructed.
        strokePaint.color=accent
        strokePaint.style=Paint.Style.STROKE
        strokePaint.strokeWidth=if(animated) 3.2f else 1.7f
        canvas.drawCircle(frame.centerX(),frame.centerY(),frame.width()/2f,strokePaint)
        val feedbackY = min(frame.bottom + height*.045f, height*.85f)
        drawVoiceActivity(canvas,frame.right+18*density,feedbackY,min(height*.026f,16f*resources.displayMetrics.density))
        strokePaint.style=Paint.Style.FILL
        strokePaint.typeface=Typeface.create("sans-serif-medium",Typeface.NORMAL)
        strokePaint.textAlign=Paint.Align.CENTER
        strokePaint.textSize=min(14f*resources.displayMetrics.scaledDensity,height*.085f)
        strokePaint.color=Color.rgb(126,220,166)
        canvas.drawText(state.take(30),width/2f,height*.975f,strokePaint)
    }
}
