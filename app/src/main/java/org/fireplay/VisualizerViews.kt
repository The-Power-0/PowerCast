package org.fireplay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import kotlin.math.cos
import kotlin.math.sin

/** Full-frame ambient color fields. Shaders are rebuilt only on theme change. */
class AmbientVisualizerView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var glowA: RadialGradient? = null
    private var glowB: RadialGradient? = null
    private var base = Color.BLACK
    private var party = false
    private var phase = 0f
    private var energy = 0f
    private var pulse = 0f

    fun theme(primary: Int, accent: Int, brightness: Int, saturation: Int, full: Boolean) {
        party = full
        val a = if (full) VisualTheme.vivid(primary, brightness, saturation)
            else VisualTheme.grade(primary, brightness, saturation)
        val b = if (full) VisualTheme.vivid(accent, brightness, saturation)
            else VisualTheme.grade(accent, brightness, saturation)
        base = VisualTheme.mix(a, Color.BLACK, 0.78)
        glowA = glow(a)
        glowB = glow(b)
        invalidate()
    }
    private fun glow(color: Int) = RadialGradient(0f,0f,1f,
        intArrayOf(color, (color and 0x00ffffff) or 0x66000000, color and 0x00ffffff),
        floatArrayOf(0f,0.52f,1f), Shader.TileMode.CLAMP)

    fun frame(dynamics: VisualizerDynamics) {
        phase=dynamics.phase; energy=dynamics.energy; pulse=dynamics.pulse
        invalidate()
    }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width == 0 || height == 0) return
        if (party) canvas.drawColor(base)
        val w=width.toFloat(); val h=height.toFloat()
        // No random flashes: slow drift, smooth envelopes, capped alpha.
        val spread=if (party) 0.85f + energy*0.17f + pulse*0.10f else 0.74f + energy*0.08f
        val a=if (party) (160+65*energy+30*pulse).toInt() else (65+45*energy+18*pulse).toInt()
        val b=if (party) (150+50*energy+35*pulse).toInt() else (70+30*energy+15*pulse).toInt()
        circle(canvas,glowA,w*(0.18f+0.12f*sin(phase)),h*(0.35f+0.20f*cos(phase*0.8f)),w*spread,h*spread,a)
        circle(canvas,glowB,w*(0.82f+0.10f*cos(phase*0.85f)),h*(0.65f+0.18f*sin(phase*0.7f)),w*spread,h*spread,b)
    }
    private fun circle(c: Canvas, shader: Shader?, x: Float,y: Float,rx: Float,ry: Float,alpha: Int) {
        if (shader == null) return
        val restore=c.save()
        c.translate(x,y); c.scale(rx,ry)
        paint.shader=shader; paint.alpha=alpha.coerceIn(0,255)
        c.drawCircle(0f,0f,1f,paint)
        c.restoreToCount(restore)
        paint.shader=null; paint.alpha=255
    }
}

/** Real 24-band spectrum. Colors and geometry are cheap; no allocated paths per frame. */
class SpectrumVisualizerView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    private val values=FloatArray(VisualizerDynamics.BANDS)
    private val colors=IntArray(VisualizerDynamics.BANDS)
    fun theme(primary:Int, accent:Int, brightness:Int,saturation:Int) {
        val a=VisualTheme.vivid(primary,brightness,saturation)
        val b=VisualTheme.vivid(accent,brightness,saturation)
        for (i in colors.indices) colors[i]=VisualTheme.mix(
            VisualTheme.mix(a,b,i.toDouble()/(colors.size-1)),Color.WHITE,0.30)
        invalidate()
    }
    fun frame(dynamics:VisualizerDynamics) { dynamics.bands.copyInto(values); invalidate() }
    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        val step=width.toFloat()/values.size
        val gap=step*0.19f
        val bottom=height*0.93f
        val available=height*0.89f
        for (i in values.indices) {
            val x=i*step+gap*0.5f
            val height=(available*values[i]).coerceAtLeast(2f)
            paint.color=colors[i]
            paint.alpha=if (values[i]>0.01f) 235 else 65
            c.drawRoundRect(x,bottom-height,x+step-gap,bottom,gap*0.42f,gap*0.42f,paint)
        }
    }
}

/** A 33 1/3 rpm record with the actual sender artwork as its rotating label. */
class VinylVisualizerView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val matrix=Matrix()
    private var shader:BitmapShader?=null
    private var bitmap:Bitmap?=null
    private var rotation=0f
    private var accent=0xffbc2449.toInt()
    fun artwork(value:Bitmap?, color:Int) {
        if (bitmap !== value) {
            bitmap=value
            shader=value?.let { BitmapShader(it,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP) }
        }
        accent=color
        invalidate()
    }
    fun frame(dynamics:VisualizerDynamics) { rotation=dynamics.rotation; invalidate() }
    override fun onDraw(c:Canvas) {
        super.onDraw(c)
        val cx=width/2f; val cy=height/2f
        val r=minOf(cx,cy)*0.96f
        if (r<=0) return
        paint.style=Paint.Style.FILL; paint.shader=null; paint.color=0xff111217.toInt()
        c.drawCircle(cx,cy,r,paint)
        paint.style=Paint.Style.STROKE; paint.strokeWidth=(r*0.006f).coerceAtLeast(1f)
        for (i in 0.0.12) {
            paint.color=if (i%3==0) 0xff383940.toInt() else 0xff24252b.toInt()
            c.drawCircle(cx,cy,r*(0.43f+i*0.042f),paint)
        }
        paint.style=Paint.Style.FILL
        val save=c.save()
        c.rotate(rotation,cx,cy)
        paint.color=0xff51515a.toInt()
        c.drawRoundRect(cx-r*0.018f,cy-r*0.88f,cx+r*0.018f,cy-r*0.76f,r*0.012f,r*0.012f,paint)
        val label=r*0.39f
        val art=bitmap; val artShader=shader
        if (art!=null && artShader!=null) {
            val scale=maxOf(label*2/art.width,label*2/art.height)
            matrix.setScale(scale,scale)
            matrix.postTranslate(cx-art.width*scale*0.5f,cy-art.height*scale*0.5f)
            artShader.setLocalMatrix(matrix); paint.shader=artShader; paint.color=Color.WHITE
        } else { paint.shader=null; paint.color=accent }
        c.drawCircle(cx,cy,label,paint)
        paint.shader=null; paint.color=0xff0a0b0e.toInt()
        c.drawCircle(cx,cy,r*0.026f,paint)
        c.restoreToCount(save)
    }
}
