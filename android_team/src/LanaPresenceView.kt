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
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var phase = 0f
    private var state = "Готова"
    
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
        contentDescription="LANA: $state. GPT: связь не проверена. Claude и Gemini не подключены. Obsidian: макет памяти."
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
    /** Local vector android face; never loads an external image. */
    private val newPortrait by lazy {
        BitmapFactory.decodeResource(resources, R.drawable.lana_approved_1047)
    }
    private val portraitPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private fun drawAndroid(canvas: Canvas, frame: RectF) {
        val image = newPortrait ?: return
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
    override fun onDraw(canvas:Canvas) {
        super.onDraw(canvas)
        if(width<=0||height<=0)return
        val density=resources.displayMetrics.density
        val w=width.toFloat()
        val h=height.toFloat()
        val targetWidth=min(w*.53f,h*.43f)
        val frame=RectF((w-targetWidth)/2f,h*.39f,(w+targetWidth)/2f,h*.39f+targetWidth)
        val orbit=Paint(Paint.ANTI_ALIAS_FLAG)
        orbit.shader=LinearGradient(0f,0f,w,h,intArrayOf(Color.rgb(9,15,27),Color.rgb(27,30,44),Color.rgb(9,15,27)),null,Shader.TileMode.CLAMP)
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
        fun node(x:Float,y:Float,name:String,symbol:String,tint:Int,status:String) {
            val radius=min(w*.09f,h*.085f)
            stars(x,y,radius+4*density,tint,6)
            orbit.color=tint
            canvas.drawCircle(x,y,radius,orbit)
            orbit.color=Color.WHITE
            orbit.textAlign=Paint.Align.CENTER
            orbit.typeface=Typeface.DEFAULT_BOLD
            // Distinct stylized faces; idle blinking is decorative, not speech.
            orbit.color=Color.argb(225,245,233,218)
            canvas.drawOval(RectF(x-radius*.54f,y-radius*.65f,x+radius*.54f,y+radius*.60f),orbit)
            orbit.color=Color.rgb(48,42,45)
            val blink=if(phase>.92f) .035f else .10f
            for(side in listOf(-1f,1f)) {
                val ex=x+side*radius*.23f
                canvas.drawOval(RectF(ex-radius*.08f,y-radius*.19f-blink*radius,ex+radius*.08f,y-radius*.19f+blink*radius),orbit)
            }
            orbit.style=Paint.Style.STROKE
            orbit.strokeWidth=maxOf(1f,radius*.055f)
            canvas.drawArc(RectF(x-radius*.22f,y+radius*.08f,x+radius*.22f,y+radius*.34f),0f,180f,false,orbit)
            orbit.style=Paint.Style.FILL
            orbit.color=Color.WHITE
            orbit.textSize=radius*.35f
            canvas.drawText(symbol,x,y-radius*.70f,orbit)
            orbit.color=Color.rgb(235,231,225)
            orbit.textSize=min(15f*resources.displayMetrics.scaledDensity,w*.047f)
            canvas.drawText(name,x,y+radius+18*density,orbit)
            orbit.typeface=Typeface.DEFAULT
            orbit.textSize=min(11f*resources.displayMetrics.scaledDensity,w*.036f)
            canvas.drawText(status,x,y+radius+32*density,orbit)
        }
        val span=min(w*.35f,260*density)
        node(w/2-span,h*.12f,"GPT","G",Color.rgb(52,135,220),"Не проверено")
        node(w/2,h*.12f,"Claude","C",Color.rgb(224,149,66),"Не подключён")
        node(w/2+span,h*.12f,"Gemini","✦",Color.rgb(125,94,180),"Не подключён")
        stars(frame.centerX(),frame.centerY(),targetWidth*.55f,Color.rgb(211,157,65),18)
        // Persistent topology, not a claim that providers are connected.
        for (i in 0..2) {
            val x=w/2+(i-1)*span
            val y=h*.12f+min(w*.09f,h*.085f)+36*density
            val road=Path().apply {
                moveTo(x,y)
                cubicTo(x,h*.38f,frame.centerX()+(i-1)*targetWidth*.55f,h*.32f,
                    frame.centerX()+(i-1)*targetWidth*.35f,frame.top+targetWidth*.12f)
            }
            orbit.style=Paint.Style.STROKE
            orbit.strokeWidth=5*density
            orbit.color=Color.argb(24,211,157,65)
            canvas.drawPath(road,orbit)
            orbit.strokeWidth=1.2f*density
            orbit.color=Color.argb(145,211,157,65)
            canvas.drawPath(road,orbit)
            orbit.style=Paint.Style.FILL

        }
        // Transport activity is provider-neutral until the endpoint identity is verified.
        val elapsed=android.os.SystemClock.elapsedRealtime()-LanaTraffic.receivedAt
        val incoming=LanaTraffic.receivedAt>0L && elapsed in 0L..1800L
        if(LanaTraffic.pending || incoming) {
            for(j in 0..7) {
                val t=(phase+j/8f)%1f
                val angle=j*6.283185f/8f
                val r=targetWidth*(if(incoming) .72f-.17f*t else .55f+.17f*t)
                val x=frame.centerX()+kotlin.math.cos(angle)*r
                val y=frame.centerY()+kotlin.math.sin(angle)*r
                orbit.color=Color.rgb(255,215,125)
                val d=3*density
                val star=Path().apply { moveTo(x,y-d); lineTo(x+d*.25f,y-d*.25f); lineTo(x+d,y); lineTo(x+d*.25f,y+d*.25f); lineTo(x,y+d); lineTo(x-d*.25f,y+d*.25f); lineTo(x-d,y); lineTo(x-d*.25f,y-d*.25f); close() }
                canvas.drawPath(star,orbit)
            }
        }
        drawAndroid(canvas,frame)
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
        drawVoiceActivity(canvas,width/2f,feedbackY,min(height*.026f,16f*resources.displayMetrics.density))
        strokePaint.style=Paint.Style.FILL
        strokePaint.typeface=Typeface.create("sans-serif-medium",Typeface.NORMAL)
        strokePaint.textAlign=Paint.Align.CENTER
        strokePaint.textSize=min(14f*resources.displayMetrics.scaledDensity,height*.085f)
        strokePaint.color=Color.rgb(126,220,166)
        canvas.drawText(state.take(30),width/2f,height*.975f,strokePaint)
    }
}
