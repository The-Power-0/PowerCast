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
import android.widget.FrameLayout
import android.widget.ImageView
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

/** Hi-Fi Showcase: one continuous, edge-confined fluid shape. A single
 * artwork-derived sweep shader flows around all four sides, while the 24
 * actual spectral bands determine the mirrored contours. Reuse all drawing
 * objects; no frame bitmaps, blur passes, per-frame shader creation or center fills. */
class PartyRingVisualizerView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val hsv = floatArrayOf(0f, .92f, .85f)
    private val signal = PartySignal()
    private val hosting = PartyEngine()
    private val fallbackHues = PartyPalette.fromPixels(null)
    private var artworkColors = true
    private var lastArtworkHues: FloatArray? = null
    private val wide = Path()
    private val core = Path()
    private val rotation = Matrix()
    private val stagePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stageMatrix = Matrix()
    private val stageMeterLines = FloatArray(24*4*2)
    private val stageRayLines = FloatArray(16*4)
    private val stageRect = RectF()
    private var stageGlow: RadialGradient? = null
    private var stageAccent = Color.RED
    private var wave = 1f
    private var waveAt = -1L
    private val stops = IntArray(49)
    private var hues = fallbackHues
    private var gradient: SweepGradient? = null
    private var beatGradient: LinearGradient? = null
    private val accentShaders = arrayOfNulls<LinearGradient>(24)
    private var beatHue = Float.NaN
    private var t = 0f
    private var brightness = .75f
    private var saturation = .92f

    fun theme(artworkHues: FloatArray?, brightness: Int, saturation: Int) {
        lastArtworkHues = artworkHues
        val next = if (artworkColors) artworkHues ?: fallbackHues else fallbackHues
        val b=(brightness/100f).coerceIn(0f,1f)
        val s=(.72f+.24f*saturation/100f).coerceIn(.72f,1f)
        if (!hues.contentEquals(next) || this.brightness!=b || this.saturation!=s || gradient==null) {
            hues=next
            this.brightness=b
            this.saturation=s
            rebuildShader()
        }
        invalidate()
    }

    override fun onSizeChanged(w: Int,h: Int,oldw: Int,oldh: Int) {
        super.onSizeChanged(w,h,oldw,oldh)
        t=VisualizerGeometry.partyRing(w,h).toFloat()
        rebuildShader()
    }

    private fun rebuildShader() {
        if(width<=0 || height<=0)return
        // Interpolate in hue, not RGB, keeping strong chroma across the ring.
        // The last stop equals the first, so the moving gradient has no seam.
        hsv[1]=saturation; hsv[2]=brightness
        for(i in stops.indices) {
            hsv[0]=PartyPalette.hueAt(hues,i.toFloat()/(stops.size-1))
            stops[i]=Color.HSVToColor(hsv)
        }
        stops[stops.lastIndex]=stops[0]
        gradient=SweepGradient(width*.5f,height*.5f,stops,null)
        // Cache one atmospheric wash. Center stays dark and the brightest
        // response is actually at the perimeter for HDMI light samplers.
        val tint=stops[stops.size/3]
        stageGlow=RadialGradient(0f,0f,1f,
            intArrayOf(Color.TRANSPARENT,Color.TRANSPARENT,
                (tint and 0x00ffffff) or 0x32000000,
                (tint and 0x00ffffff) or 0xa0000000.toInt()),
            floatArrayOf(0f,.36f,.78f,1f),Shader.TileMode.CLAMP)
        stageMatrix.setScale(width*.72f,height*.80f)
        stageMatrix.postTranslate(width*.5f,height*.5f)
        stageGlow?.setLocalMatrix(stageMatrix)
        // Cache by 15-degree hue steps. Changing colors during a drum roll
        // only swaps a reference, not a stream of native gradient objects.
        val positions=floatArrayOf(0f,.047f,.15f,.85f,.953f,1f)
        for(i in accentShaders.indices){
            hsv[0]=i*360f/accentShaders.size
            val opaque=Color.HSVToColor(hsv)
            val clear=opaque and 0x00ffffff
            accentShaders[i]=LinearGradient(0f,0f,0f,height.toFloat(),
                intArrayOf(opaque,opaque,clear,clear,opaque,opaque),positions,Shader.TileMode.CLAMP)
        }
        rebuildBeatShader()
    }

    private fun rebuildBeatShader() {
        if(height<=0 || !beatHue.isFinite()){beatGradient=null;return}
        val index=((PartyPalette.wrap(beatHue)+7.5f)/15f).toInt()%accentShaders.size
        beatGradient=accentShaders[index]
    }

    fun configureParty(atmosphere: PartyEngine.Atmosphere, intensity: Int, rotation: Boolean,
                       artwork: Boolean, look: PartyEngine.Look) {
        hosting.configure(atmosphere,intensity,rotation,look)
        if (artworkColors != artwork) {
            artworkColors = artwork
            val next = if (artwork) lastArtworkHues ?: fallbackHues else fallbackHues
            if (!hues.contentEquals(next)) {
                hues = next
                rebuildShader()
            }
        }
        invalidate()
    }

    fun partyStatus(): String = hosting.look().name.lowercase().replaceFirstChar { it.uppercase() }

    fun reset() { hosting.reset();signal.reset();beatHue=Float.NaN;beatGradient=null;wave=1f;waveAt=-1L;invalidate() }

    fun frame(samples: FloatArray, receiving: Boolean, time: Long, beatAt: Long, minorAt: Long, holdMs: Int) {
        val prior=signal.colors.beats()
        val angle=signal.colors.angle()
        hosting.update(samples,receiving,time,beatAt)
        signal.updateEvents(samples,receiving,time,hosting.gain,beatAt,minorAt,holdMs,hosting.motion)
        if(signal.colors.beats()!=prior){
            beatHue=PartyPalette.beatAccent(hues,angle,beatHue)
            rebuildBeatShader()
            hsv[0]=beatHue;hsv[1]=saturation;hsv[2]=brightness
            stageAccent=Color.HSVToColor(hsv)
            waveAt=time
        }
        // The colored pulse travels inward only on a real accepted accent;
        // no invented beat clock. A new hit restarts the bounded envelope.
        wave=if(waveAt>=0)((time-waveAt)/420f).coerceIn(0f,1f) else 1f
        invalidate()
    }

    // A winding hole in a screen-covering outer rectangle makes one seamless
    // perimeter. All inner control points are bounded to the shared safe
    // edge zone. No separate corner rectangles or disconnected side bars.
    private fun rim(path: Path, w: Float, h: Float, scale: Float) {
        val b=VisualizerGeometry.partyBase(t)
        val top=b+(VisualizerGeometry.partyBeatDepth(t,signal.snarePulse)-b)*scale*hosting.horizontalShape
        val bottom=b+(VisualizerGeometry.partyBeatDepth(t,signal.kickPulse)-b)*scale*hosting.horizontalShape
        fun sideDepth(index: Int): Float {
            val fluid=VisualizerGeometry.partyProfileWidth(t,signal.levels,index)
            val direct=VisualizerGeometry.partySideWidth(t,signal.levels[index])
            val detail=fluid+(direct-fluid)*hosting.meterDetail
            val wash=VisualizerGeometry.partySideWidth(t,signal.energy*.65f)
            return b+((detail+(wash-detail)*hosting.haloMix)-b)*scale*hosting.sideShape
        }
        path.rewind()
        path.fillType=Path.FillType.EVEN_ODD
        path.addRect(0f,0f,w,h,Path.Direction.CW)
        path.moveTo(b,b)
        path.cubicTo(w*.27f,b,w*.34f,top,w*.5f,top)
        path.cubicTo(w*.66f,top,w*.73f,b,w-b,b)
        val bands=PartySignal.SIDE_BANDS
        val span=(h-2*b)/bands
        var x=w-b; var y=b
        // Right spectrum: treble at top, bass at bottom. Controlled cubic
        // segments cannot overshoot the endpoints or the safe perimeter.
        for(i in 0 until bands) {
            val depth=sideDepth(bands-1-i)
            val nx=w-depth; val ny=b+(i+.5f)*span
            val mid=(y+ny)*.5f
            path.cubicTo(x,mid,nx,mid,nx,ny)
            x=nx; y=ny
        }
        var mid=(y+h-b)*.5f
        path.cubicTo(x,mid,w-b,mid,w-b,h-b)
        path.cubicTo(w*.73f,h-b,w*.66f,h-bottom,w*.5f,h-bottom)
        path.cubicTo(w*.34f,h-bottom,w*.27f,h-b,b,h-b)
        x=b; y=h-b
        // Left spectrum is the exact geometry mirror, but the global sweep
        // shader carries colors around the complete loop without a seam.
        for(i in 0 until bands) {
            val depth=sideDepth(i)
            val nx=depth; val ny=h-b-(i+.5f)*span
            mid=(y+ny)*.5f
            path.cubicTo(x,mid,nx,mid,nx,ny)
            x=nx; y=ny
        }
        mid=(y+b)*.5f
        path.cubicTo(x,mid,b,mid,b,b)
        path.close()
    }

    /** Hype stage lighting: fixed-storage spectrum ladders, moving edge
     * beams and a traveling, colored bass contour. No textures, particles,
     * shader creation or full-screen white flashing on a frame. */
    private fun drawStage(c: Canvas,w: Float,h: Float,shader: SweepGradient) {
        val power=hosting.stage*signal.activity
        if(power<.005f)return
        val glow=stageGlow
        if(glow!=null){
            stagePaint.shader=glow
            stagePaint.style=Paint.Style.FILL
            stagePaint.alpha=(power*(84f+signal.energy*76f)).toInt().coerceIn(0,160)
            c.drawRect(0f,0f,w,h,stagePaint)
        }
        stagePaint.shader=shader
        stagePaint.style=Paint.Style.STROKE
        stagePaint.strokeCap=Paint.Cap.ROUND
        // Symmetric 24-band energy ladders along the HDMI top/bottom edges.
        // Bass near the center; treble toward the corners. Real per-band
        // PCM determines height; the kick and snare drive distinct edges.
        val span=w*.86f/24f
        for(i in 0 until 24){
            val band=if(i<12)23-i*2 else (i-12)*2
            val level=signal.levels[band.coerceIn(0,23)]
            val x=w*.07f+(i+.5f)*span
            val extent=t*(.18f+.90f*level)
            val top=extent+t*.33f*signal.snarePulse
            val bottom=extent+t*.52f*signal.kickPulse
            val k=i*8
            stageMeterLines[k]=x;stageMeterLines[k+1]=t*.035f
            stageMeterLines[k+2]=x;stageMeterLines[k+3]=top
            stageMeterLines[k+4]=x;stageMeterLines[k+5]=h-t*.035f
            stageMeterLines[k+6]=x;stageMeterLines[k+7]=h-bottom
        }
        stagePaint.strokeWidth=(span*.62f).coerceAtLeast(2f)
        stagePaint.alpha=(power*160).toInt()
        c.drawLines(stageMeterLines,stagePaint)
        stagePaint.strokeWidth=(span*.18f).coerceAtLeast(1f)
        stagePaint.alpha=(power*225).toInt()
        c.drawLines(stageMeterLines,stagePaint)
        // Narrow colored beams sweep from the corners across the outer
        // screen, never a flashing white rectangle or an opaque text cover.
        val drift=signal.colors.angle()/360f
        for(i in 0 until 16){
            val right=i>=8
            val local=i%8
            val x=if(right)w else 0f
            val base=h*(.10f+.80f*local/7f)
            val spread=(.045f+.065f*signal.levels[local*3]+.025f*sin((drift+local*.1f)*6.283f))
            val k=i*4
            stageRayLines[k]=x;stageRayLines[k+1]=base
            stageRayLines[k+2]=if(right)w-w*spread else w*spread
            stageRayLines[k+3]=base+(h*.07f*(if(local%2==0)1f else -1f))*(.35f+signal.kickPulse)
        }
        stagePaint.strokeWidth=(t*.095f).coerceAtLeast(1f)
        stagePaint.alpha=(power*(60f+signal.energy*70f)).toInt()
        c.drawLines(stageRayLines,stagePaint)
        if(wave<1f){
            val fade=(1f-wave)*(1f-wave)
            val inset=t*(.12f+wave*.93f)
            stageRect.set(inset,inset,w-inset,h-inset)
            stagePaint.shader=null
            stagePaint.color=stageAccent
            stagePaint.strokeWidth=t*(.10f+.14f*signal.kickPulse)
            stagePaint.alpha=(power*fade*210f).toInt().coerceIn(0,210)
            c.drawRoundRect(stageRect,t*.25f,t*.25f,stagePaint)
        }
        stagePaint.style=Paint.Style.FILL;stagePaint.shader=null;stagePaint.alpha=255
    }

    override fun onDraw(c: Canvas) {
        c.drawColor(Color.BLACK)
        val shader=gradient ?: return
        if(t<=0f)return
        val w=width.toFloat(); val h=height.toFloat()
        rotation.setRotate(signal.colors.angle(),w*.5f,h*.5f)
        shader.setLocalMatrix(rotation)
        paint.shader=shader
        // Bright solid outer rail for HDMI sampling; a softer inner liquid
        // contour adds depth without tinting the artwork or the black center.
        val light=maxOf(.18f+.82f*signal.activity,signal.chromaPulse*.96f)*hosting.light
        rim(wide,w,h,1f)
        paint.alpha=(light*142).toInt().coerceIn(0,255)
        c.drawPath(wide,paint)
        rim(core,w,h,.69f)
        paint.alpha=(light*255).toInt().coerceIn(0,255)
        c.drawPath(core,paint)
        val flash=beatGradient
        if(flash!=null && signal.chromaPulse>.001f){
            paint.shader=flash
            paint.alpha=(light*signal.chromaPulse*hosting.chroma*(.65f+.35f*signal.accentStrength)*255).toInt().coerceIn(0,255)
            c.drawPath(wide,paint)
        }
        paint.alpha=255; paint.shader=null
        drawStage(c,w,h,shader)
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

/** Record player: separate static, spinning and tonearm layers. Only the
 * record ImageView's compositor transform changes on the display clock. */
class VinylVisualizerView(context: Context, attrs: AttributeSet?) : FrameLayout(context, attrs) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val deckBounds = RectF()
    private val arm = Path()
    private val glossRing = Path()
    private var disc: Bitmap? = null
    private var bitmap: Bitmap? = null
    private var deckLight: LinearGradient? = null
    private var platter: RadialGradient? = null
    private var reflection: SweepGradient? = null
    private val motor = VinylSpinClock()
    private var accent = 0xffbc2449.toInt()
    private var cx = 0f
    private var cy = 0f
    private var r = 0f
    private var scaleUnit = 0f
    private var recordLeft = 0
    private var recordTop = 0
    private var recordSize = 1
    private var pivotX = 0f
    private var pivotY = 0f
    private var tipX = 0f
    private var tipY = 0f
    private var tipAngle = 0f
    private val stylus = FloatArray(2)
    private var progress = 0f

    private val deckView = object : View(context) {
        override fun onDraw(c: Canvas) { drawDeck(c) }
    }
    private val recordView = ImageView(context).apply {
        scaleType = ImageView.ScaleType.FIT_XY
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    private val overlayView = object : View(context) {
        override fun onDraw(c: Canvas) { drawOverlay(c) }
    }
    init {
        // Default Android hardware acceleration caches the static display lists.
        addView(deckView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(recordView, LayoutParams(1,1))
        addView(overlayView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }
    fun artwork(value: Bitmap?, color: Int) {
        if (bitmap !== value || accent != color) {
            bitmap = value; accent = color
            rebuildRecord()
            overlayView.invalidate()
        }
    }
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec,heightMeasureSpec)
        val physical=(minOf(measuredWidth,measuredHeight)*.78f).toInt().coerceAtLeast(1)
        val exact=View.MeasureSpec.makeMeasureSpec(physical,View.MeasureSpec.EXACTLY)
        recordView.measure(exact,exact)
    }
    override fun onLayout(changed: Boolean,left: Int,top: Int,right: Int,bottom: Int) {
        super.onLayout(changed,left,top,right,bottom)
        recordView.layout(recordLeft,recordTop,recordLeft+recordSize,recordTop+recordSize)
    }
    override fun onSizeChanged(w: Int,h: Int,oldw: Int,oldh: Int) {
        super.onSizeChanged(w,h,oldw,oldh)
        val size = minOf(w,h)
        if (size <= 0) { disc = null; recordView.setImageDrawable(null); r = 0f; return }
        scaleUnit = size.toFloat()
        cx = w/2f-size*.065f
        cy = h/2f+size*.015f
        r = size*.39f
        pivotX = w/2f+size*.381f
        pivotY = h/2f-size*.358f
        deckBounds.set(w/2f-size*.49f,h/2f-size*.475f,w/2f+size*.49f,h/2f+size*.475f)
        val physical = (size*.78f).toInt().coerceAtLeast(1)
        recordSize=physical
        recordLeft=(cx-physical/2f+.5f).toInt()
        recordTop=(cy-physical/2f+.5f).toInt()
        // Align stationary platter and reflections to the exact layer center.
        cx=recordLeft+physical/2f; cy=recordTop+physical/2f
        r=physical/2f
        val pixels = minOf(physical,720)
        if (disc?.width != pixels) disc = makeDisc(pixels)
        deckLight = LinearGradient(deckBounds.left,deckBounds.top,deckBounds.right,deckBounds.bottom,
            intArrayOf(0xff31343c.toInt(),0xff17191f.toInt(),0xff0e1015.toInt()),
            floatArrayOf(0f,.38f,1f),Shader.TileMode.CLAMP)
        platter = RadialGradient(cx,cy,r*1.075f,
            intArrayOf(0xff0d0e12.toInt(),0xff20232a.toInt(),0xff989ba2.toInt(),
                0xff35383e.toInt(),0xff08090b.toInt()),floatArrayOf(0f,.90f,.945f,.975f,1f),Shader.TileMode.CLAMP)
        reflection = SweepGradient(cx,cy,intArrayOf(0x00ffffff,0x36ffffff,0x08ffffff,
            0x00ffffff,0x2effffff,0x03ffffff,0x00ffffff),
            floatArrayOf(0f,.09f,.17f,.49f,.59f,.70f,1f))
        glossRing.reset()
        glossRing.fillType = Path.FillType.EVEN_ODD
        glossRing.addCircle(cx,cy,r*.98f,Path.Direction.CW)
        glossRing.addCircle(cx,cy,r*.445f,Path.Direction.CW)
        rebuildRecord()
        updateArm()
        deckView.invalidate(); overlayView.invalidate()
    }
    private fun makeDisc(size: Int): Bitmap {
        val texture = Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888)
        val c = Canvas(texture)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val center = size/2f; val radius = center*.994f
        p.shader = RadialGradient(center,center,radius,
            intArrayOf(0xff1c1d22.toInt(),0xff101116.toInt(),0xff202126.toInt(),
                0xff111216.toInt(),0xff090a0c.toInt()),
            floatArrayOf(0f,.43f,.77f,.96f,1f),Shader.TileMode.CLAMP)
        c.drawCircle(center,center,radius,p)
        p.shader = null; p.style = Paint.Style.STROKE; p.strokeWidth = maxOf(.60f,size*.00095f)
        // Closely spaced grooves plus slightly wider track separators.
        for (i in 0..78) {
            val groove = .45f+i*.00675f
            val level = if (i%13 == 0) 61 else 24+(i*17%20)
            p.color = Color.rgb(level,level+1,level+4)
            c.drawCircle(center,center,radius*groove,p)
        }
        p.color = 0xff55565b.toInt()
        c.drawCircle(center,center,radius*.982f,p)
        p.color = 0xff313239.toInt()
        c.drawCircle(center,center,radius*.438f,p)
        // Rotating, subtle broken groove details make the disc itself move;
        // the room-light reflections remain stationary above it.
        p.color = 0x164d515e
        for (i in 0..23) {
            val g = radius*(.48f+i*.019f)
            c.drawArc(center-g,center-g,center+g,center+g,i*47f,72f,false,p)
        }
        return texture
    }
    private fun rebuildRecord() {
        val texture = disc ?: return
        val size = texture.width
        val center = size/2f
        val label = center*.432f
        val image = Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888)
        val c = Canvas(image)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        c.drawBitmap(texture,0f,0f,p)
        p.color=0xff0c0d10.toInt(); c.drawCircle(center,center,center*.446f,p)
        val art=bitmap
        if (art != null) {
            val artShader=BitmapShader(art,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP)
            val scale=maxOf(label*2/art.width,label*2/art.height)
            val matrix=Matrix()
            matrix.setScale(scale,scale)
            matrix.postTranslate(center-art.width*scale*.5f,center-art.height*scale*.5f)
            artShader.setLocalMatrix(matrix)
            p.shader=artShader; p.color=Color.WHITE
        } else p.color=accent
        c.drawCircle(center,center,label,p)
        p.shader=null
        p.color=0xff202229.toInt(); c.drawCircle(center,center,center*.033f,p)
        p.color=0xffc0c3ca.toInt(); c.drawCircle(center,center,center*.019f,p)
        recordView.setImageBitmap(image)
    }
    fun progress(value: Float) {
        val next = value.coerceIn(0f,1f)
        if (next != progress) { progress = next; updateArm(); overlayView.invalidate() }
    }
    private fun updateArm() {
        if (r <= 0) return
        // Intersection of the stylus groove radius and constant arm length.
        val length = scaleUnit*.66f
        VisualizerGeometry.vinylStylus(cx,cy,pivotX,pivotY,r,length,progress,stylus)
        tipX = stylus[0]; tipY = stylus[1]
        val ux = (tipX-pivotX)/length
        val uy = (tipY-pivotY)/length
        val bendX = pivotX+ux*length*.66f-uy*scaleUnit*.045f
        val bendY = pivotY+uy*length*.66f+ux*scaleUnit*.045f
        arm.reset()
        arm.moveTo(pivotX,pivotY)
        arm.quadTo(bendX,bendY,tipX,tipY)
        tipAngle = (kotlin.math.atan2(tipY-bendY,tipX-bendX)*57.29578f)
    }
    fun frame(receiving: Boolean, frameNanos: Long) {
        val angle = motor.step(frameNanos, receiving)
        if (recordView.rotation != angle) recordView.rotation=angle
    }
    fun resetMotion() { motor.reset(); recordView.rotation=0f }
    private fun solid(color: Int) {
        paint.shader=null; paint.style=Paint.Style.FILL; paint.color=color
    }
    private fun drawDeck(c: Canvas) {
        if (r<=0) return
        val u = scaleUnit
        val corner = u*.045f
        solid(0xff08090c.toInt())
        c.drawRoundRect(deckBounds.left,deckBounds.top+u*.012f,deckBounds.right,
            deckBounds.bottom+u*.012f,corner,corner,paint)
        solid(Color.WHITE); paint.shader=deckLight
        c.drawRoundRect(deckBounds,corner,corner,paint)
        solid(0xff454951.toInt()); paint.style=Paint.Style.STROKE; paint.strokeWidth=u*.002f
        c.drawRoundRect(deckBounds,corner,corner,paint)
        solid(Color.WHITE); paint.shader=platter
        c.drawCircle(cx,cy,r*1.075f,paint)
    }
    private fun drawOverlay(c: Canvas) {
        if (r<=0) return
        val u=scaleUnit
        solid(Color.WHITE); paint.shader=reflection
        c.drawPath(glossRing,paint)

        // Tonearm and pivot are drawn after the spinning record and reflections.
        solid(0xff101116.toInt()); c.drawCircle(pivotX,pivotY,u*.054f,paint)
        solid(0xff777d86.toInt()); c.drawCircle(pivotX,pivotY,u*.044f,paint)
        solid(0xff2d3037.toInt()); c.drawCircle(pivotX,pivotY,u*.033f,paint)
        paint.style=Paint.Style.STROKE; paint.strokeCap=Paint.Cap.ROUND
        paint.strokeWidth=u*.026f; paint.color=0xff0b0c10.toInt()
        c.drawPath(arm,paint)
        paint.strokeWidth=u*.016f; paint.color=0xffa3a8af.toInt()
        c.drawPath(arm,paint)
        paint.strokeWidth=u*.006f; paint.color=0xffe2e4e7.toInt()
        c.drawPath(arm,paint)
        paint.strokeCap=Paint.Cap.BUTT
        val head=c.save()
        c.rotate(tipAngle,tipX,tipY)
        solid(0xff20232a.toInt())
        c.drawRoundRect(tipX-u*.042f,tipY-u*.014f,tipX+u*.006f,tipY+u*.014f,u*.004f,u*.004f,paint)
        solid(0xffc6c8ce.toInt())
        c.drawRect(tipX-u*.009f,tipY-u*.009f,tipX+u*.005f,tipY+u*.009f,paint)
        c.restoreToCount(head)
        // Small power indicator, not a second visualizer.
        solid(accent); c.drawCircle(deckBounds.right-u*.046f,deckBounds.bottom-u*.046f,u*.009f,paint)
    }
}
