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

/** Bright, opaque HDMI sampling zones. The expensive full-screen sweep
 * shader and overlapping translucent rails are replaced with a cached palette
 * and pixel-aligned rectangles; only the small cover rim uses a shader. */
class PartyRingVisualizerView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    private val paint = Paint()
    private val hsv = FloatArray(3)
    private val signal = PartySignal()
    private val hosting = PartyEngine()
    private val lighting = PartyLighting()
    private val fallback = PartyPalette.artworkColors(null)
    private var artworkColors = true
    private var lastArtwork: IntArray? = null
    private var colors = fallback
    private var brightness = .75f
    private var saturation = 1f
    private val stops = IntArray(5)
    private val palette = PartyEdgePalette()
    private var ready = false
    private var coverSweep: SweepGradient? = null
    private val coverMatrix = Matrix()
    private val coverBounds = RectF()
    private val haloBounds = RectF()
    private var t = 0f
    private val railTiles = 32
    private val railAngles = IntArray(railTiles*2)
    private val sideAngles = IntArray(24)
    private val spectrumAngles = IntArray(24)
    private val tileEdges = IntArray(railTiles+1)
    private var drawWindow = 0L
    private var drawCount = 0
    private var measuredFps = 0f
    private var lastDraw = 0L
    private var reducedDetail = false
    fun setReducedDetail(reduced: Boolean){reducedDetail=reduced}
    fun reactivityDiagnostics(): String = "Detail: ${if(reducedDetail) "adaptive" else "full"} · Tempo: ${lighting.tempo.displayedBpm.toInt()} BPM${if(lighting.tempo.holding) " (held)" else ""}\nMeter headroom: ${(lighting.meterScale*100).toInt()}% scale · Raw clipped bands: ${lighting.clippedBands}/24"

    fun drawRate(): String = if(android.os.SystemClock.uptimeMillis()-lastDraw>1100 || measuredFps<=0) "Idle / measuring"
        else String.format(java.util.Locale.US,"%.1f FPS (draw calls)",measuredFps)

    fun theme(artwork: IntArray?, brightness: Int, saturation: Int) {
        lastArtwork=artwork
        val next=if(artworkColors)artwork?:fallback else fallback
        val b=(brightness/100f).coerceIn(0f,1f)
        val sat=(saturation/100f).coerceIn(0f,1.5f)
        if (!colors.contentEquals(next)||this.brightness!=b||this.saturation!=sat||!ready){
            colors=next;this.brightness=b;this.saturation=sat
            rebuildPalette()
        }
        invalidate()
    }
    fun artworkBounds(x: Float,y: Float,w: Float,h: Float) {
        if(w<=0f||h<=0f)return
        if(coverBounds.left==x&&coverBounds.top==y&&coverBounds.width()==w&&coverBounds.height()==h)return
        coverBounds.set(x,y,x+w,y+h)
        rebuildCover()
        invalidate()
    }
    override fun onSizeChanged(w: Int,h: Int,oldw: Int,oldh: Int) {
        super.onSizeChanged(w,h,oldw,oldh)
        t=VisualizerGeometry.partyRing(w,h).toFloat()
        for(i in 0..railTiles)tileEdges[i]=i*w/railTiles
        for(i in 0 until railTiles){
            val x=(tileEdges[i]+tileEdges[i+1])*.5f
            railAngles[i]=PartyEdgePalette.angle(x,0f,w*.5f,h*.5f)
            railAngles[i+railTiles]=PartyEdgePalette.angle(x,h.toFloat(),w*.5f,h*.5f)
        }
        val slot=(h-2*t)/12f
        val margin=t*1.14f
        val step=(w-2*margin)/24f
        val baseline=VisualizerGeometry.goveeSpectrumBaseline(h.toFloat(),t)
        for(i in 0 until 12){
            val y=h-t-(i+.5f)*slot
            sideAngles[i*2]=PartyEdgePalette.angle(0f,y,w*.5f,h*.5f)
            sideAngles[i*2+1]=PartyEdgePalette.angle(w.toFloat(),y,w*.5f,h*.5f)
        }
        for(i in 0 until 24)spectrumAngles[i]=PartyEdgePalette.angle(margin+(i+.5f)*step,baseline,w*.5f,h*.5f)
        rebuildPalette()
    }
    private fun rebuildPalette(){
        if(width<=0||height<=0)return
        for(i in 0 until 4){
            Color.colorToHSV(colors[i],hsv)
            // Tone-map dark album colors for actual HDMI sampling, retaining
            // source hue and neutral character. Respect brightness zero.
            val neutral=hsv[1]<.16f
            hsv[2]=brightness*(if(neutral) .23f+.64f*hsv[2] else .52f+.48f*hsv[2])
            hsv[1]=(hsv[1]*saturation*1.12f).coerceIn(0f,1f)
            stops[i]=Color.HSVToColor(hsv)
        }
        stops[4]=stops[0]
        palette.rebuild(stops)
        ready=true
        rebuildCover()
    }
    private fun rebuildCover(){
        if(coverBounds.isEmpty||!ready)return
        coverSweep=SweepGradient(coverBounds.centerX(),coverBounds.centerY(),stops,null)
        val rim=t*.045f
        haloBounds.set(coverBounds.left-rim,coverBounds.top-rim,coverBounds.right+rim,coverBounds.bottom+rim)
    }
    fun configureParty(atmosphere: PartyEngine.Atmosphere, intensity: Int, rotation: Boolean,
                       artwork: Boolean, look: PartyEngine.Look) {
        hosting.configure(atmosphere,intensity,rotation,look)
        if(artworkColors!=artwork){
            artworkColors=artwork
            val next=if(artwork)lastArtwork?:fallback else fallback
            if(!colors.contentEquals(next)){colors=next;rebuildPalette()}
        }
        invalidate()
    }
    fun partyStatus(): String = hosting.look().name.lowercase().replaceFirstChar { it.uppercase() }
    fun trackChanged(){lighting.tempo.trackChanged(android.os.SystemClock.uptimeMillis());lighting.resetMeters()}
    fun reset(){hosting.reset();signal.reset();lighting.reset();reducedDetail=false;drawWindow=0;drawCount=0;measuredFps=0f;invalidate()}
    fun frame(samples: FloatArray, receiving: Boolean, time: Long, beatAt: Long, minorAt: Long,
              kickAt: Long,hatAt: Long,holdMs: Int,bpm: Int,confidence: Int) {
        hosting.update(samples,receiving,time,beatAt)
        signal.updateEvents(samples,receiving,time,hosting.gain,beatAt,minorAt,holdMs,hosting.motion)
        lighting.update(samples,receiving,signal,hosting,time,kickAt,hatAt,beatAt,holdMs,bpm,confidence)
        invalidate()
    }
    private fun rail(c: Canvas,h: Float,top: Boolean,depth: Float,level: Float,turn: Int){
        val gain=PartyEdgePalette.railGain(signal.activity,hosting.light,level)
        if(gain<.005f)return
        val d=VisualizerGeometry.goveeRailDepth(t,depth)
        val y0=if(top)0f else h-d
        val y1=if(top)d else h
        val offset=if(top)0 else railTiles
        // Adjacent opaque tiles touch exactly at integer pixels, with no
        // gaps or expensive alpha-blended cores; hue shifts continuously.
        val step=if(reducedDetail)2 else 1
        var i=0
        while(i<railTiles){
            paint.color=palette.color(railAngles[offset+i],turn,gain)
            c.drawRect(tileEdges[i].toFloat(),y0,tileEdges[i+step].toFloat(),y1,paint)
            i+=step
        }
    }
    private fun sideMeters(c: Canvas,w: Float,h: Float,turn: Int){
        val slot=(h-2*t)/12f
        val power=lighting.meterLight*(.75f+.25f*hosting.sideShape)
        if(power<.005f)return
        for(i in 0 until 12){
            val y=h-t-(i+.5f)*slot
            for(side in 0..1){
                val band=PartyLighting.sideBand(i,side==1)
                val level=lighting.meters[band]
                val d=VisualizerGeometry.goveeSideDepth(t,level)
                val extent=VisualizerGeometry.goveeSlotHeight(slot,level)*.5f
                paint.color=palette.color(sideAngles[band],turn,PartyEdgePalette.sideGain(power,lighting.meterCues[band]))
                c.drawRect(if(side==0)0f else w-d,y-extent,if(side==0)d else w,y+extent,paint)
            }
        }
    }
    private fun spectrum(c: Canvas,w: Float,h: Float,turn: Int){
        val margin=t*1.14f
        val span=(w-2*margin)/24f
        val baseline=VisualizerGeometry.goveeSpectrumBaseline(h,t)
        val maxHeight=h*(.085f+.045f*hosting.stage)
        val bar=span*.60f
        for(i in 0 until 24){
            val level=lighting.meters[i]
            if(level<.012f)continue
            val x=margin+(i+.5f)*span
            paint.color=palette.color(spectrumAngles[i],turn,lighting.meterLight*(.26f+.74f*lighting.meterCues[i]))
            c.drawRect(x-bar*.5f,baseline-maxHeight*level,x+bar*.5f,baseline,paint)
        }
    }
    private fun artworkHalo(c: Canvas){
        val shader=coverSweep?:return
        if(coverBounds.isEmpty||lighting.haloLight<.003f)return
        coverMatrix.setRotate(lighting.tempo.angle,coverBounds.centerX(),coverBounds.centerY())
        shader.setLocalMatrix(coverMatrix)
        paint.shader=shader;paint.alpha=(lighting.haloLight*230f).toInt().coerceIn(0,230)
        paint.isAntiAlias=true;paint.style=Paint.Style.STROKE;paint.strokeWidth=t*.065f
        val r=coverBounds.width()*.046f+t*.045f
        c.drawRoundRect(haloBounds,r,r,paint)
        paint.shader=null;paint.alpha=255;paint.isAntiAlias=false;paint.style=Paint.Style.FILL
    }
    override fun onDraw(c: Canvas) {
        // The parent already owns an opaque, dark Party background.
        // Do not draw another full-screen layer over it.
        val now=android.os.SystemClock.uptimeMillis()
        if(drawWindow==0L||now-lastDraw>1100L){drawWindow=now;drawCount=0;measuredFps=0f}
        lastDraw=now;drawCount++
        if(now-drawWindow>=1000L){
            measuredFps=(drawCount-1)*1000f/(now-drawWindow)
            drawWindow=now;drawCount=1
        }
        if(!ready||t<=0f||hosting.light<=0f||brightness<=0f)return
        val w=width.toFloat();val h=height.toFloat()
        val turn=PartyEdgePalette.rotation(lighting.tempo.angle)
        artworkHalo(c)
        rail(c,h,true,lighting.top,lighting.hatLight,turn)
        rail(c,h,false,lighting.bottom,lighting.bassLight,turn)
        sideMeters(c,w,h,turn)
        spectrum(c,w,h,turn)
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
