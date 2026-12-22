package org.fireplay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.util.AttributeSet
import android.view.View
import kotlin.math.cos
import kotlin.math.sin

/** Two cached, softly moving ambient color fields; no full-screen bitmap. */
class AmbientVisualizerView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var glowA: RadialGradient? = null
    private var glowB: RadialGradient? = null
    private var phase = 0f
    private var energy = 0f
    private var pulse = 0f

    fun theme(primary: Int, accent: Int, brightness: Int, saturation: Int) {
        val a = VisualTheme.mix(VisualTheme.vivid(primary, brightness, saturation), Color.BLACK, .36)
        val b = VisualTheme.mix(VisualTheme.vivid(accent, brightness, saturation), Color.BLACK, .36)
        glowA = glow(a); glowB = glow(b)
        invalidate()
    }
    private fun glow(color: Int) = RadialGradient(0f, 0f, 1f,
        intArrayOf(color, (color and 0x00ffffff) or 0xaa000000.toInt(),
            (color and 0x00ffffff) or 0x32000000, color and 0x00ffffff),
        floatArrayOf(0f, .32f, .7f, 1f), Shader.TileMode.CLAMP)

    fun frame(dynamics: VisualizerDynamics) {
        phase = dynamics.phase; energy = dynamics.energy; pulse = dynamics.pulse
        invalidate()
    }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width == 0 || height == 0) return
        val w = width.toFloat(); val h = height.toFloat()
        // Integer-period motion is continuous when phase wraps at 2π.
        val spread = .72f + energy*.13f + pulse*.035f
        val a = (86 + 52*energy + 12*pulse).toInt()
        val b = (78 + 46*energy + 10*pulse).toInt()
        circle(canvas, glowA, w*(.19f+.16f*sin(phase)), h*(.29f+.19f*cos(phase)), w*spread, h*spread, a)
        circle(canvas, glowB, w*(.80f+.15f*cos(phase+1.1f)), h*(.70f+.15f*sin(phase+1.4f)),
            w*spread, h*spread, b)
    }
    private fun circle(c: Canvas, shader: Shader?, x: Float, y: Float, rx: Float, ry: Float, alpha: Int) {
        if (shader == null) return
        val restore = c.save()
        c.translate(x,y); c.scale(rx,ry)
        paint.shader = shader; paint.alpha = alpha.coerceIn(0,255)
        c.drawCircle(0f,0f,1f,paint)
        c.restoreToCount(restore)
        paint.shader = null; paint.alpha = 255
    }
}

/** Party: a thick rectangular perimeter at the HDMI picture edges, with
 * no animated pixels in the center. Geometry and shader are cached. */
class PartyRingVisualizerView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ring = Path()
    private val rotation = Matrix()
    private val hsv = FloatArray(3)
    private var sweep: SweepGradient? = null
    private var first = 0xffe51d3d.toInt()
    private var second = 0xff6755ef.toInt()
    private var phase = 0f
    private var energy = 0f
    private var pulse = 0f

    fun theme(primary: Int, accent: Int, brightness: Int, saturation: Int) {
        first = edgeColor(primary, 347f, brightness, saturation)
        second = edgeColor(accent, 252f, brightness, saturation)
        rebuild()
    }
    private fun edgeColor(color: Int, fallbackHue: Float, brightness: Int, saturation: Int): Int {
        Color.colorToHSV(color, hsv)
        // Very dark/monochrome art still gets a useful colored perimeter.
        if (hsv[1] < .16f || hsv[2] < .16f) hsv[0] = fallbackHue
        hsv[1] = (maxOf(hsv[1], .62f) * saturation / 100f).coerceIn(0f, 1f)
        hsv[2] = (maxOf(hsv[2], .82f) * brightness / 100f).coerceIn(0f, 1f)
        return Color.HSVToColor(hsv)
    }
    override fun onSizeChanged(w: Int,h: Int,oldw: Int,oldh: Int) {
        super.onSizeChanged(w,h,oldw,oldh)
        ring.reset()
        if (w <= 0 || h <= 0) { sweep = null; return }
        val t = VisualizerGeometry.partyRing(w,h).toFloat()
        ring.fillType = Path.FillType.EVEN_ODD
        ring.addRect(0f,0f,w.toFloat(),h.toFloat(),Path.Direction.CW)
        ring.addRect(t,t,w-t,h-t,Path.Direction.CW)
        rebuild()
    }
    private fun rebuild() {
        if (width <= 0 || height <= 0) return
        val bridge = VisualTheme.mix(first, second, .45)
        sweep = SweepGradient(width/2f,height/2f,
            intArrayOf(first,bridge,second,bridge,first),null)
        invalidate()
    }
    fun frame(d: VisualizerDynamics) {
        phase = d.phase; energy = d.energy; pulse = d.pulse
        invalidate()
    }
    override fun onDraw(c: Canvas) {
        val shader = sweep ?: return
        rotation.setRotate(phase*57.29578f, width/2f, height/2f)
        shader.setLocalMatrix(rotation)
        paint.shader = shader
        // Strong color at every edge, no full-screen flashing.
        paint.alpha = (117 + energy*96 + pulse*42).toInt().coerceIn(0,255)
        c.drawPath(ring, paint)
        paint.shader = null; paint.alpha = 255
    }
}

/** Actual 24-band spectrum: cached shaders, independent held peaks and
 * short subdued reflections; no per-frame objects or bitmap allocation. */
class SpectrumVisualizerView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val values = FloatArray(VisualizerDynamics.BANDS)
    private val peaks = FloatArray(VisualizerDynamics.BANDS)
    private val colors = IntArray(VisualizerDynamics.BANDS) { 0xffe51d3d.toInt() }
    private val bars = arrayOfNulls<LinearGradient>(VisualizerDynamics.BANDS)
    fun theme(primary: Int, accent: Int, brightness: Int, saturation: Int) {
        val a = VisualTheme.vivid(primary,brightness,saturation)
        val b = VisualTheme.vivid(accent,brightness,saturation)
        for (i in colors.indices) colors[i] = VisualTheme.mix(
            VisualTheme.mix(a,b,i.toDouble()/(colors.size-1)), Color.WHITE, .24)
        rebuild()
    }
    override fun onSizeChanged(w: Int,h: Int,oldw: Int,oldh: Int) {
        super.onSizeChanged(w,h,oldw,oldh)
        rebuild()
    }
    private fun rebuild() {
        if (height <= 0) return
        val bottom = height*.86f
        for (i in bars.indices) {
            val color = colors[i]
            bars[i] = LinearGradient(0f,height*.05f,0f,bottom,
                intArrayOf(VisualTheme.mix(color,Color.WHITE,.35), color,
                    VisualTheme.mix(color,Color.BLACK,.26)),floatArrayOf(0f,.54f,1f),Shader.TileMode.CLAMP)
        }
        invalidate()
    }
    fun frame(d: VisualizerDynamics) {
        d.bands.copyInto(values); d.peaks.copyInto(peaks); invalidate()
    }
    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        if (width <= 0 || height <= 0) return
        val step = width.toFloat()/values.size
        val gap = step*.23f
        val bottom = height*.86f
        val available = height*.80f
        val radius = gap*.34f
        for (i in values.indices) {
            val x = i*step+gap*.5f
            val end = x+step-gap
            val barHeight = (available*values[i]).coerceAtLeast(2f)
            paint.shader = bars[i]; paint.color = Color.WHITE
            paint.alpha = if (values[i] > .01f) 245 else 72
            c.drawRoundRect(x,bottom-barHeight,end,bottom,radius,radius,paint)
            paint.shader = null
            if (peaks[i] > .025f) {
                paint.color = colors[i]; paint.alpha = 218
                val y = bottom-available*peaks[i]
                c.drawRoundRect(x,y-2f,end,y,radius,radius,paint)
            }
            if (values[i] > .015f) {
                paint.color = colors[i]; paint.alpha = (values[i]*58).toInt()
                val reflection = minOf(height*.10f,barHeight*.23f)
                c.drawRoundRect(x,bottom+2f,end,bottom+2f+reflection,radius,radius,paint)
            }
        }
        paint.shader = null; paint.alpha = 255
    }
}

/** Cached disc texture with fine grooves/specular light and the actual sender
 * artwork as a rotating label. Allocate only on size/artwork changes. */
class VinylVisualizerView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val matrix = Matrix()
    private val discBounds = RectF()
    private var disc: Bitmap? = null
    private var shader: BitmapShader? = null
    private var bitmap: Bitmap? = null
    private var rotation = 0f
    private var accent = 0xffbc2449.toInt()
    fun artwork(value: Bitmap?, color: Int) {
        if (bitmap !== value) {
            bitmap = value
            shader = value?.let { BitmapShader(it, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
            updateLabelMatrix()
        }
        accent = color
        invalidate()
    }
    override fun onSizeChanged(w: Int,h: Int,oldw: Int,oldh: Int) {
        super.onSizeChanged(w,h,oldw,oldh)
        val size = minOf(w,h)
        if (size <= 0) { disc = null; return }
        val radius = size*.48f
        discBounds.set(w/2f-radius,h/2f-radius,w/2f+radius,h/2f+radius)
        val pixels = minOf(size, 640)
        if (disc?.width != pixels) disc = makeDisc(pixels)
        updateLabelMatrix()
    }
    private fun makeDisc(size: Int): Bitmap {
        val texture = Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888)
        val c = Canvas(texture)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val cx = size/2f; val r = cx*.994f
        p.shader = RadialGradient(cx,cx,r,intArrayOf(0xff202129.toInt(),0xff0c0d12.toInt(),
            0xff24252c.toInt(),0xff101116.toInt()),floatArrayOf(0f,.43f,.79f,1f),Shader.TileMode.CLAMP)
        c.drawCircle(cx,cx,r,p)
        p.shader = null; p.style = Paint.Style.STROKE; p.strokeWidth = maxOf(.65f,size*.0012f)
        for (i in 0..54) {
            p.color = if (i%5 == 0) 0xff44454c.toInt() else 0xff282930.toInt()
            c.drawCircle(cx,cx,r*(.425f+i*.0102f),p)
        }
        p.style = Paint.Style.FILL
        val annulus = Path().apply {
            fillType = Path.FillType.EVEN_ODD
            addCircle(cx,cx,r*.985f,Path.Direction.CW)
            addCircle(cx,cx,r*.405f,Path.Direction.CW)
        }
        p.shader = SweepGradient(cx,cx,intArrayOf(0x00ffffff,0x36ffffff,0x00ffffff,
            0x00ffffff,0x29ffffff,0x00ffffff,0x00ffffff),
            floatArrayOf(0f,.09f,.22f,.49f,.59f,.74f,1f))
        c.drawPath(annulus,p)
        return texture
    }
    private fun updateLabelMatrix() {
        val art = bitmap ?: return
        val artShader = shader ?: return
        val label = minOf(width,height)*.48f*.39f
        if (label <= 0) return
        val scale = maxOf(label*2/art.width,label*2/art.height)
        matrix.setScale(scale,scale)
        matrix.postTranslate(width/2f-art.width*scale*.5f,height/2f-art.height*scale*.5f)
        artShader.setLocalMatrix(matrix)
    }
    fun frame(d: VisualizerDynamics) { rotation = d.rotation; invalidate() }
    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        val cx=width/2f; val cy=height/2f
        val r=minOf(cx,cy)*.96f
        if (r<=0) return
        paint.style=Paint.Style.FILL; paint.shader=null; paint.color=Color.WHITE
        val texture=disc
        if (texture != null) c.drawBitmap(texture,null,discBounds,paint)
        else { paint.color=0xff111217.toInt(); c.drawCircle(cx,cy,r,paint) }
        val save=c.save()
        c.rotate(rotation,cx,cy)
        paint.shader=shader
        paint.color=if (shader != null) Color.WHITE else accent
        c.drawCircle(cx,cy,r*.39f,paint)
        paint.shader=null
        paint.color=0xff0a0b0e.toInt(); c.drawCircle(cx,cy,r*.026f,paint)
        c.restoreToCount(save)
    }
}
