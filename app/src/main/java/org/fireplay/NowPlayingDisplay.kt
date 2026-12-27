package org.fireplay

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Bitmap
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.TransitionDrawable
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.EditText
import android.widget.Toast
import android.text.InputType
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.TypedValue
import android.widget.ProgressBar
import android.widget.TextView
import java.util.Locale

/** Activity-owned visual renderer. Does no work when the receiver UI is hidden. */
class NowPlayingDisplay(private val activity: Activity) {
    private enum class Mode(val label: String, val reactive: Boolean) {
        CLASSIC("Classic", false), ATMOSPHERE("Atmosphere", true), VINYL("Vinyl", true),
        SPECTRUM("Spectrum", true), NIGHT("Night", false), PARTY("Party Mode", true)
    }
    private val container = activity.findViewById<View>(R.id.now_playing)
    private val header = activity.findViewById<View>(R.id.playback_header)
    private val body = activity.findViewById<LinearLayout>(R.id.playback_body)
    private val cover = activity.findViewById<ImageView>(R.id.cover)
    private val coverFrame = activity.findViewById<View>(R.id.cover_frame)
    private val content = activity.findViewById<LinearLayout>(R.id.playback_content)
    private val ambient = activity.findViewById<AmbientVisualizerView>(R.id.ambient_visualizer)
    private val partyRing = activity.findViewById<PartyRingVisualizerView>(R.id.party_visualizer)
    private val spectrum = activity.findViewById<SpectrumVisualizerView>(R.id.spectrum_visualizer)
    private val vinyl = activity.findViewById<VinylVisualizerView>(R.id.vinyl_visualizer)
    private val title = activity.findViewById<TextView>(R.id.song_title)
    private val artist = activity.findViewById<TextView>(R.id.song_artist)
    private val album = activity.findViewById<TextView>(R.id.song_album)
    private val details = activity.findViewById<LinearLayout>(R.id.track_details)
    private val panel = activity.findViewById<View>(R.id.progress_panel)
    private val bar = activity.findViewById<ProgressBar>(R.id.song_progress)
    private val elapsed = activity.findViewById<TextView>(R.id.song_elapsed)
    private val duration = activity.findViewById<TextView>(R.id.song_duration)
    private val prefs = activity.getSharedPreferences("powercast_display", Context.MODE_PRIVATE)
    private var style = prefs.getInt("background", 0).coerceIn(0, 2)
    private var brightness = prefs.getInt("brightness", 75).coerceIn(0, 100)
    private var saturation = prefs.getInt("saturation", 100).coerceIn(0, 150)
    private var minimal = prefs.getBoolean("minimal", false)
    private var transitions = prefs.getBoolean("transitions", true)
    private var mode = Mode.values().firstOrNull { it.name == prefs.getString("visualizer_mode", "CLASSIC") }
        ?: Mode.CLASSIC
    private var lastNonParty = Mode.values().firstOrNull { !it.equals(Mode.PARTY) && it.name == prefs.getString("hosting_previous_mode", "CLASSIC") } ?: Mode.CLASSIC
    private val frameRates = intArrayOf(0,15,24,30)
    private var fps = prefs.getInt("visualizer_fps", 0).let { if (it in frameRates) it else 0 }
    private fun rateLabel(rate: Int) = if (rate == 0) "Auto (playback-first, up to 30 FPS)" else "$rate FPS"
    private var intensity = prefs.getInt("visualizer_intensity", 100).coerceIn(25,150)
    private var autoSync = prefs.getBoolean("visualizer_auto_sync", true)
    // The new fixed-storage analyzer is the default for this update;
    // keep the explicit legacy switch for devices needing the lighter path.
    private var intelligentParty = if (prefs.getBoolean("hosting_engine_v1", false)) {
        prefs.getBoolean("party_intelligence", true)
    } else {
        prefs.edit().putBoolean("party_intelligence", true)
            .putBoolean("hosting_engine_v1", true).apply()
        true
    }
    private val partyAtmospheres = PartyEngine.Atmosphere.values()
    private val partyLooks = PartyEngine.Look.values()
    private var partyAtmosphere = partyAtmospheres.firstOrNull {
        it.name == prefs.getString("hosting_atmosphere", "SOCIAL")
    } ?: PartyEngine.Atmosphere.SOCIAL
    private var partyLook = partyLooks.firstOrNull {
        it.name == prefs.getString("hosting_look", "FLUID")
    } ?: PartyEngine.Look.FLUID
    private var partyIntensity = prefs.getInt("hosting_intensity",100).coerceIn(0,100)
    private var partyRotation = prefs.getBoolean("hosting_rotation",true)
    private var partyArtwork = prefs.getBoolean("hosting_artwork",true)
    private fun atmosphereLabel() = partyAtmosphere.name.lowercase().replaceFirstChar { it.uppercase() }
    private var goveeHold = prefs.getInt("party_govee_hold", 90).coerceIn(60,180)
    private var syncOffset = prefs.getInt("visualizer_sync_offset", 0).coerceIn(-200, 500)
    private val dynamics = VisualizerDynamics()
    private val visualizer = VisualizerController { samples, receiving, time, frameNanos, beatAt, minorAt ->
        if (mode != Mode.VINYL && mode != Mode.PARTY) dynamics.update(samples, receiving, time, intensity/100f)
        when (mode) {
            Mode.ATMOSPHERE -> ambient.frame(dynamics)
            Mode.PARTY -> partyRing.frame(samples, receiving, time, beatAt, minorAt, goveeHold)
            Mode.VINYL -> vinyl.frame(receiving, frameNanos)
            Mode.SPECTRUM -> spectrum.frame(dynamics)
            else -> Unit
        }
    }
    private var active = false
    private var visible = false
    private var state = NowPlaying.State()
    private var applied: NowPlaying.State? = null
    private var background: Drawable? = null
    private var coverImage: Drawable? = null
    private var dialog: AlertDialog? = null
    private var displayedProgress: PlaybackProgress? = null
    private var displayedPosition = 0L
    private var finishBackground: Runnable? = null
    private var finishCover: Runnable? = null
    private val originalPadding = intArrayOf(content.paddingStart, content.paddingTop, content.paddingEnd, content.paddingBottom)
    private val originalDetailsMargin = (details.layoutParams as LinearLayout.LayoutParams).marginStart
    private var partyLayout = false
    // Party-specific styling is restored exactly when switching visualizers.
    private val textViews = arrayOf(title,artist,album)
    private val originalFonts = textViews.map { it.typeface }
    private val originalLetterSpacing = textViews.map { it.letterSpacing }
    private val originalFontPadding = textViews.map { it.includeFontPadding }
    private val originalBreakStrategy = textViews.map { it.breakStrategy }
    private val originalHyphenation = textViews.map { it.hyphenationFrequency }
    private val originalTopMargins = textViews.map { (it.layoutParams as LinearLayout.LayoutParams).topMargin }
    private val originalCoverBackground = coverFrame.background
    private val originalCoverClip = coverFrame.clipToOutline
    private val showcaseCoverShape = GradientDrawable().apply { setColor(Color.BLACK) }
    private val showcaseTitleFont = Typeface.create(Typeface.create("sans-serif",Typeface.NORMAL), 650, false)
    private val showcaseArtistFont = Typeface.create(Typeface.create("sans-serif",Typeface.NORMAL), 450, false)
    private val showcaseAlbumFont = Typeface.create("sans-serif",Typeface.NORMAL)
    private var partyWidth = -1
    private var partyHeight = -1
    private var partyText = ""
    private fun dp(value: Int) = (value * activity.resources.displayMetrics.density + .5f).toInt()


    // One tick per second only while a known timeline is visible.
    private val tick = object : Runnable {
        override fun run() {
            if (!active || !visible || (!showProgress() && mode != Mode.VINYL) || state.progress == null) return
            renderProgress()
            panel.postDelayed(this, 1000)
        }
    }

    init {
        body.addOnLayoutChangeListener { _, l, t, r, b, _, _, _, _ ->
            resizeCover(r-l,b-t)
        }
        container.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            if (partyLayout) applyInsets()
        }
        activity.findViewById<View>(R.id.playing_settings).setOnClickListener { settings() }
        activity.findViewById<View>(R.id.idle_settings).setOnClickListener { settings() }
    }

    private fun resizeCover(w: Int = body.width, h: Int = body.height) {
        if (w<=0 || h<=0) return
        val heightPercent = when (mode) { Mode.NIGHT -> 52; Mode.VINYL -> 95; else -> 87 }
        val widthPercent = when (mode) { Mode.NIGHT -> 23; Mode.VINYL -> 45; else -> 37 }
        val size = if (partyLayout) VisualizerGeometry.partyCover(w,h)
            else minOf(h*heightPercent/100,w*widthPercent/100)
        if (size > 0 && (coverFrame.layoutParams.width != size || coverFrame.layoutParams.height != size))
            coverFrame.layoutParams = coverFrame.layoutParams.apply { width=size; height=size }
        if (!partyLayout) return
        val song=title.text.toString()
        if (w==partyWidth && h==partyHeight && song==partyText) return
        partyWidth=w; partyHeight=h; partyText=song
        val gap=VisualizerGeometry.partyGap(w)
        val lp=details.layoutParams as LinearLayout.LayoutParams
        if(lp.marginStart!=gap){lp.marginStart=gap;details.layoutParams=lp}
        // The showcase scales from physical display dimensions rather than
        // a fixed dp size, keeping it balanced on 720p through 4K TVs.
        showcaseCoverShape.cornerRadius=size*.025f
        coverFrame.invalidateOutline()
        val available=(w-size-gap).coerceAtLeast(1)
        val desired=VisualizerGeometry.partyTitleSize(w,h)
        title.setTextSize(TypedValue.COMPLEX_UNIT_PX,fitShowcaseTitle(song,available,desired,h))
        artist.setTextSize(TypedValue.COMPLEX_UNIT_PX,VisualizerGeometry.partyArtistSize(w,h))
        album.setTextSize(TypedValue.COMPLEX_UNIT_PX,VisualizerGeometry.partyAlbumSize(w,h))
        for(i in 1..2) {
            val textLp=textViews[i].layoutParams as LinearLayout.LayoutParams
            val margin=(w*(if(i==1) .018f else .013f)).toInt()
            if(textLp.topMargin!=margin){textLp.topMargin=margin;textViews[i].layoutParams=textLp}
        }
    }

    /** Preflight long and CJK titles with the same font and break rules as the
     * native TextView. Size only during metadata/layout changes, never per beat. */
    private fun fitShowcaseTitle(song: String, available: Int, desired: Float, bodyHeight: Int): Float {
        val paint=TextPaint(title.paint)
        var px=desired.coerceAtLeast(1f)
        val minimum=(desired*.56f).coerceAtLeast(1f)
        // Use bounded iterations and a real line layout, not character count.
        repeat(12) {
            paint.textSize=px
            val trial=StaticLayout.Builder.obtain(song,0,song.length,paint,available)
                .setBreakStrategy(Layout.BREAK_STRATEGY_BALANCED)
                .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE)
                .setIncludePad(false).build()
            if ((trial.lineCount<=2 && trial.height<=bodyHeight*.37f) || px<=minimum) return px
            px=(px*.91f).coerceAtLeast(minimum)
        }
        return px
    }

    private fun applyInsets() {
        val horizontal=if(partyLayout)VisualizerGeometry.partyHorizontalInset(container.width,container.height) else 0
        val vertical=if(partyLayout)VisualizerGeometry.partyVerticalInset(container.width,container.height) else 0
        val start = if (partyLayout) horizontal else originalPadding[0]
        val top = if (partyLayout) vertical else originalPadding[1]
        val end = if (partyLayout) horizontal else originalPadding[2]
        val bottom = if (partyLayout) vertical else originalPadding[3]
        if (content.paddingStart != start || content.paddingTop != top ||
            content.paddingEnd != end || content.paddingBottom != bottom)
            content.setPaddingRelative(start,top,end,bottom)
    }

    private fun setPartyLayout(party: Boolean) {
        if (partyLayout == party) return
        partyLayout = party
        partyWidth=-1; partyHeight=-1; partyText=""
        body.orientation=LinearLayout.HORIZONTAL
        body.gravity=Gravity.CENTER_VERTICAL
        val lp=details.layoutParams as LinearLayout.LayoutParams
        lp.width=0;lp.weight=1f
        lp.marginStart=if(party)VisualizerGeometry.partyGap(body.width) else originalDetailsMargin
        lp.topMargin=0
        details.layoutParams=lp
        details.gravity=Gravity.START
        for(i in textViews.indices){
            val view=textViews[i]
            view.gravity=Gravity.START
            view.typeface=if(party) when(i){0->showcaseTitleFont;1->showcaseArtistFont;else->showcaseAlbumFont} else originalFonts[i]
            view.letterSpacing=if(party)when(i){0->-.035f;1->-.015f;else->-.005f}else originalLetterSpacing[i]
            view.includeFontPadding=if(party)false else originalFontPadding[i]
            view.breakStrategy=if(party)Layout.BREAK_STRATEGY_BALANCED else originalBreakStrategy[i]
            view.hyphenationFrequency=if(party)Layout.HYPHENATION_FREQUENCY_NONE else originalHyphenation[i]
            val params=view.layoutParams as LinearLayout.LayoutParams
            if(!party && params.topMargin!=originalTopMargins[i]){
                params.topMargin=originalTopMargins[i];view.layoutParams=params
            }
        }
        artist.maxLines=if(party)1 else 2
        album.maxLines=2
        coverFrame.background=if(party)showcaseCoverShape else originalCoverBackground
        coverFrame.clipToOutline=if(party)true else originalCoverClip
        applyInsets()
        resizeCover()
    }

    private fun showProgress() = !minimal && mode != Mode.NIGHT && mode != Mode.PARTY

    private fun stopVisualizer() {
        visualizer.stop()
        dynamics.reset()
        ambient.frame(dynamics); partyRing.reset(); spectrum.frame(dynamics); vinyl.resetMotion()
    }

    private fun updateMode(force: Boolean, themeChanged: Boolean, artChanged: Boolean) {
        val party = mode == Mode.PARTY
        val night = mode == Mode.NIGHT
        val vinylMode = mode == Mode.VINYL
        val ambientMode = mode == Mode.ATMOSPHERE
        content.visibility = View.VISIBLE
        setPartyLayout(party)
        header.visibility = if (party || minimal) View.GONE else View.VISIBLE
        cover.visibility = if (vinylMode) View.GONE else View.VISIBLE
        vinyl.visibility = if (vinylMode) View.VISIBLE else View.GONE
        ambient.visibility = if (ambientMode) View.VISIBLE else View.GONE
        partyRing.visibility = if (party) View.VISIBLE else View.GONE
        spectrum.visibility = if (mode == Mode.SPECTRUM) View.VISIBLE else View.GONE
        if (party) partyRing.configureParty(partyAtmosphere,partyIntensity,partyRotation,partyArtwork,partyLook)
        if (force || themeChanged || artChanged) {
            if (ambientMode) ambient.theme(state.color,state.accent,brightness,saturation)
            if (party) partyRing.theme(state.partyHues,brightness,saturation)
            if (mode == Mode.SPECTRUM) spectrum.theme(state.color,state.accent,brightness,saturation)
        }
        if (vinylMode && (force || artChanged || themeChanged)) vinyl.artwork(state.artwork,state.accent)
        else if (!vinylMode && force) vinyl.artwork(null, VisualTheme.FALLBACK)
        if (force) {
            title.setTextColor(if (night) 0xffa8a8ad.toInt() else Color.WHITE)
            artist.setTextColor(when {night->0xff929299.toInt();party->0xffe0e0e6.toInt();else->0xfff5f5f5.toInt()})
            album.setTextColor(when {night->0xff82828a.toInt();party->0xffa1a1ad.toInt();else->0xffeeeeee.toInt()})
            resizeCover()
        }
        // 0: spectrum, 1: RMS/bass, 2: activity, 3: timestamped Party beats.
        val analysis = when (mode) {
            Mode.VINYL -> 2
            Mode.ATMOSPHERE -> 1
            Mode.PARTY -> 3
            else -> 0
        }
        visualizer.configure(active && visible && mode.reactive, fps, analysis, autoSync, syncOffset,
            activity.windowManager.defaultDisplay.refreshRate, intelligentParty)
    }

    fun resume() {
        active = true
        if (visible) update(state, true)
    }

    fun pause() {
        active = false
        stopVisualizer()
        panel.removeCallbacks(tick)
        finishAnimations()
        dialog?.dismiss()
    }

    private fun finishAnimations() {
        finishBackground?.let { container.removeCallbacks(it) }
        finishCover?.let { cover.removeCallbacks(it) }
        finishBackground = null
        finishCover = null
        background?.let { container.background = it }
        coverImage?.let { cover.setImageDrawable(it) }
        details.animate().cancel()
        details.alpha = 1f
    }

    fun update(value: NowPlaying.State, force: Boolean = false) {
        state = value
        val show = value.connected && !value.video
        val wasVisible = visible
        visible = show
        if (!show) {
            if (wasVisible) stopVisualizer()
            vinyl.artwork(null, VisualTheme.FALLBACK)
            panel.removeCallbacks(tick)
            finishAnimations()
            // Release prior artwork and animated drawables on disconnect/video.
            applied = null
            background = null
            coverImage = null
            container.setBackgroundColor(VisualTheme.FALLBACK)
            cover.setImageResource(R.drawable.powercast_mark)
            panel.visibility = View.GONE
            displayedProgress = null
            displayedPosition = 0
            if (value.video) dialog?.dismiss()
            return
        }
        if (!active) return
        val previous = applied
        val animate = transitions && wasVisible && previous != null && !force
        val artChanged = previous == null || previous.artwork !== value.artwork
        val themeChanged = previous == null || previous.color != value.color ||
            previous.accent != value.accent || (style == 1 && previous.softArtwork !== value.softArtwork)
        if (themeChanged || force) applyBackground(value, animate)
        if (artChanged) applyCover(value, animate)
        val textChanged = previous == null || previous.title != value.title ||
            previous.artist != value.artist || previous.album != value.album
        if (textChanged || force) {
            if (mode == Mode.PARTY) partyWidth=-1
            val song = value.title.ifBlank { "AirPlay audio" }
            title.text = song
            // Keep two lines even for unusually long titles; no ticker or marquee.
            title.textSize = when {
                mode == Mode.PARTY -> 38f
                mode == Mode.SPECTRUM && song.length > 50 -> 24f
                mode == Mode.SPECTRUM -> 31f
                song.length > 90 -> 25f
                song.length > 55 -> 30f
                song.length > 30 -> 34f
                else -> 38f
            }
            artist.text = value.artist
            artist.textSize = when (mode) { Mode.PARTY -> 24f; Mode.SPECTRUM -> 19f; else -> 24f }
            album.textSize = when (mode) { Mode.PARTY -> 18f; Mode.SPECTRUM -> 15f; else -> 18f }
            artist.visibility = if (value.artist.isBlank()) View.GONE else View.VISIBLE
            album.text = value.album
            album.visibility = if (value.album.isBlank()) View.GONE else View.VISIBLE
            if (animate && textChanged) {
                details.animate().cancel()
                details.alpha = 0.72f
                details.animate().alpha(1f).setDuration(250).start()
            }
        }
        updateMode(force || previous == null, themeChanged, artChanged)
        if (partyLayout && textChanged) resizeCover()
        applied = value
        panel.removeCallbacks(tick)
        renderProgress()
        if ((showProgress() || mode == Mode.VINYL) && value.progress != null) panel.postDelayed(tick, 1000)
    }

    private fun applyBackground(value: NowPlaying.State, animate: Boolean) {
        val primary = VisualTheme.grade(value.color, brightness, saturation)
        val secondary = VisualTheme.grade(value.accent, brightness, saturation)
        val soft = value.softArtwork
        val next: Drawable = when {
            mode == Mode.NIGHT -> ColorDrawable(VisualTheme.grade(value.color,minOf(brightness,18),50))
            mode == Mode.PARTY -> ColorDrawable(Color.BLACK)
            mode == Mode.VINYL -> GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(VisualTheme.mix(primary,Color.BLACK,.76),
                    VisualTheme.mix(secondary,Color.BLACK,.88), 0xff090a0e.toInt()))
            style == 2 -> ColorDrawable(primary)
            style == 1 && soft != null -> {
                val width = soft.width
                val height = soft.height
                val pixels = IntArray(width * height)
                soft.getPixels(pixels, 0, width, 0, 0, width, height)
                for (i in pixels.indices) pixels[i] = VisualTheme.grade(pixels[i], brightness, saturation)
                val tiny = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
                BitmapDrawable(activity.resources, tiny).apply {
                    gravity = Gravity.FILL
                    isFilterBitmap = true
                }
            }
            else -> GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(primary, VisualTheme.mix(primary, secondary, 0.40), secondary))
        }
        val old = background
        finishBackground?.let { container.removeCallbacks(it) }
        background = next
        if (animate && old != null && mode != Mode.PARTY) {
            container.background = TransitionDrawable(arrayOf(old, next)).apply {
                // The opaque old layer stays in place; no flash to black.
                isCrossFadeEnabled = false
                startTransition(450)
            }
            val finish = Runnable { container.background = next; finishBackground = null }
            finishBackground = finish
            container.postDelayed(finish, 470)
        } else {
            finishBackground = null
            container.background = next
        }
    }

    private fun applyCover(value: NowPlaying.State, animate: Boolean) {
        val next = value.artwork?.let { BitmapDrawable(activity.resources, it) }
            ?: activity.getDrawable(R.drawable.powercast_mark)!!
        val old = coverImage
        finishCover?.let { cover.removeCallbacks(it) }
        coverImage = next
        if (animate && old != null) {
            cover.setImageDrawable(TransitionDrawable(arrayOf(old, next)).apply {
                isCrossFadeEnabled = true
                startTransition(320)
            })
            val finish = Runnable { cover.setImageDrawable(next); finishCover = null }
            finishCover = finish
            cover.postDelayed(finish, 340)
        } else {
            finishCover = null
            cover.setImageDrawable(next)
        }
    }

    private fun renderProgress() {
        val progress = state.progress
        panel.visibility = if (progress != null && showProgress()) View.VISIBLE else View.GONE
        if (progress == null) { displayedProgress = null; displayedPosition = 0; if (mode == Mode.VINYL) vinyl.progress(0f); return }
        if (!showProgress() && mode != Mode.VINYL) return
        val length = progress.durationMillis()
        val position = progress.elapsedMillis(MainActivity.nativeLatestAudioRtp()).coerceIn(0, length)
        // A new sender report can legitimately move backwards (seek). Between
        // reports, hold the last valid position over an RTP clock reset.
        if (displayedProgress !== progress) {
            displayedProgress = progress
            displayedPosition = position
        } else displayedPosition = maxOf(displayedPosition, position)
        if (mode == Mode.VINYL) vinyl.progress(displayedPosition.toFloat()/length)
        if (!showProgress()) return
        bar.progress = (displayedPosition * 1000 / length).toInt()
        elapsed.text = time(displayedPosition)
        duration.text = time(length)
    }

    private fun time(ms: Long): String {
        val seconds = ms / 1000
        return if (seconds >= 3600) String.format(Locale.ROOT, "%d:%02d:%02d",
            seconds / 3600, seconds / 60 % 60, seconds % 60)
        else String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60)
    }

    private fun applySettings() {
        prefs.edit().putInt("background", style).putInt("brightness", brightness)
            .putInt("saturation", saturation).putBoolean("minimal", minimal)
            .putBoolean("transitions", transitions).putString("visualizer_mode",mode.name)
            .putInt("visualizer_fps",fps).putInt("visualizer_intensity",intensity)
            .putBoolean("visualizer_auto_sync", autoSync)
            .putInt("visualizer_sync_offset", syncOffset)
            .putBoolean("party_intelligence",intelligentParty).putInt("party_govee_hold",goveeHold)
            .putString("hosting_previous_mode",lastNonParty.name)
            .putString("hosting_atmosphere",partyAtmosphere.name)
            .putString("hosting_look",partyLook.name).putInt("hosting_intensity",partyIntensity)
            .putBoolean("hosting_rotation",partyRotation).putBoolean("hosting_artwork",partyArtwork).apply()
        if (visible && active) {
            finishAnimations()
            update(state, true)
        }
    }

    fun settings() {
        if (state.video || !active || dialog?.isShowing == true) return
        val styles = arrayOf("Album gradient", "Soft artwork", "Solid color")
        val target = visualizer.renderTarget()?.let { " · target ${it} FPS" } ?: ""
        val frameLabel = rateLabel(fps)
        val menu = arrayOf("Visualization · ${mode.label}", "Background · ${styles[style]}",
            "Brightness · ${brightness}%", "Saturation · ${saturation}%",
            "Reactivity · ${if (mode == Mode.PARTY) partyIntensity else intensity}%", "Visualizer frame rate · $frameLabel$target",
            "Minimal interface · ${if (minimal) "On" else "Off"}",
            "Transitions · ${if (transitions) "On" else "Off"}", "Reset display defaults",
            "Receiver settings", "Playback controls", "Audio & performance",
            "Party Mode · ${if (mode == Mode.PARTY) atmosphereLabel() else "Off"}")
        dialog = AlertDialog.Builder(activity).setTitle("PowerCast settings")
            .setItems(menu) { _, which ->
                when (which) {
                    0 -> choose("Visualization", Mode.values().map { it.label }.toTypedArray(), mode.ordinal) {
                        if (mode != Mode.values()[it]) {
                            stopVisualizer()
                            if (mode != Mode.PARTY) lastNonParty=mode
                            mode=Mode.values()[it]
                            if (mode != Mode.PARTY) lastNonParty=mode
                        }
                    }
                    1 -> choose("Background", styles, style) { style = it }
                    2 -> {
                        val levels=intArrayOf(25,50,75,100)
                        choose("Brightness",levels.map { "${it}%" }.toTypedArray(),levels.indexOf(brightness)) { brightness=levels[it] }
                    }
                    3 -> {
                        val levels=intArrayOf(0,70,100,130)
                        choose("Saturation",levels.map { "${it}%" }.toTypedArray(),levels.indexOf(saturation)) { saturation=levels[it] }
                    }
                    4 -> {
                        if (mode == Mode.PARTY) { partySettings(); return@setItems }
                        val levels=intArrayOf(25,50,100,150)
                        choose("Audio reactivity",levels.map { "${it}%" }.toTypedArray(),levels.indexOf(intensity)) { intensity=levels[it] }
                    }
                    5 -> {
                        choose("Visualizer frame rate",frameRates.map { rateLabel(it) }.toTypedArray(),
                            frameRates.indexOf(fps)) { fps=frameRates[it] }
                    }
                    6 -> { minimal=!minimal; applySettings() }
                    7 -> { transitions=!transitions; applySettings() }
                    8 -> {
                        stopVisualizer()
                        mode=Mode.CLASSIC; lastNonParty=Mode.CLASSIC; fps=0; intensity=100
                        autoSync=true; syncOffset=0; intelligentParty=true; goveeHold=90
                        style=0; brightness=75; saturation=100
                        partyAtmosphere=PartyEngine.Atmosphere.SOCIAL; partyLook=PartyEngine.Look.FLUID
                        partyIntensity=100; partyRotation=true; partyArtwork=true
                        minimal=false; transitions=true; applySettings()
                    }
                    9 -> receiverSettings()
                    10 -> playbackSettings()
                    11 -> audioSettings()
                    12 -> partySettings()
                }
            }.setNegativeButton("Close", null).show()
    }

    private fun partySettings() {
        val enabled = mode == Mode.PARTY
        val labels = arrayOf("Lounge · relaxed and subtle", "Social · colorful, balanced",
            "Hype · powerful bass response", "Auto · adjusts to musical energy")
        val looks = arrayOf("Fluid perimeter", "Spectrum emphasis", "Soft halo")
        val options = arrayOf(
            if (enabled) "Exit Party Mode" else "Start Party Mode",
            "Atmosphere · ${atmosphereLabel()}",
            "Visual intensity · $partyIntensity%",
            "Automatic look rotation · ${if (partyRotation) "On (45 s)" else "Off"}",
            "Starting / manual look · ${looks[partyLook.ordinal]}",
            "Album artwork colors · ${if (partyArtwork) "On" else "Off"}",
            "Analysis & Govee timing")
        dialog = AlertDialog.Builder(activity).setTitle("Party Mode")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> {
                        stopVisualizer()
                        if (!enabled) lastNonParty=mode
                        mode = if (enabled) lastNonParty else Mode.PARTY
                        applySettings()
                    }
                    1 -> partyChoose("Atmosphere",labels,partyAtmosphere.ordinal) {
                        partyAtmosphere=partyAtmospheres[it]
                    }
                    2 -> {
                        val values = intArrayOf(0,25,50,65,75,100)
                        partyChoose("Party visual intensity (audio unchanged)",values.map { "$it%" }.toTypedArray(),
                            values.indexOf(partyIntensity)) { partyIntensity=values[it] }
                    }
                    3 -> { partyRotation=!partyRotation; applySettings(); partySettings() }
                    4 -> partyChoose("Perimeter look",looks,partyLook.ordinal) { partyLook=partyLooks[it] }
                    5 -> { partyArtwork=!partyArtwork; applySettings(); partySettings() }
                    6 -> audioSettings()
                }
            }.setNegativeButton("Back") { _, _ -> dialog=null; settings() }.show()
    }

    private fun partyChoose(label: String, values: Array<String>, selected: Int, change: (Int) -> Unit) {
        dialog = AlertDialog.Builder(activity).setTitle(label)
            .setSingleChoiceItems(values, selected) { d, which ->
                change(which); applySettings(); d.dismiss(); partySettings()
            }.setNegativeButton("Back") { _, _ -> partySettings() }.show()
    }

    private fun receiverSettings() {
        val p = ReceiverPreferences.prefs(activity)
        val options = arrayOf("Receiver name · ${ReceiverPreferences.name(activity)}",
            "Start at boot / automatic recovery · ${if (ReceiverPreferences.autoStart(activity)) "On" else "Off"}",
            "Open TV display when casting · ${if (ReceiverPreferences.autoOpen(activity)) "On" else "Off"}")
        dialog = AlertDialog.Builder(activity).setTitle("Receiver settings")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> editReceiverName()
                    1 -> {
                        p.edit().putBoolean(ReceiverPreferences.AUTO_START, !ReceiverPreferences.autoStart(activity)).apply()
                        ReceiverPreferences.schedule(activity)
                        Toast.makeText(activity, "Applies to future automatic starts", Toast.LENGTH_SHORT).show()
                        receiverSettings()
                    }
                    2 -> {
                        p.edit().putBoolean(ReceiverPreferences.AUTO_OPEN, !ReceiverPreferences.autoOpen(activity)).apply()
                        receiverSettings()
                    }
                }
            }.setNegativeButton("Close", null).show()
    }

    private fun editReceiverName() {
        val p = ReceiverPreferences.prefs(activity)
        val input = EditText(activity).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            setSingleLine(true)
            setText(ReceiverPreferences.name(activity))
            selectAll()
        }
        val d = AlertDialog.Builder(activity).setTitle("AirPlay receiver name")
            .setMessage("Choose a room name. Saving or resetting restarts the receiver and may disconnect playback.")
            .setView(input).setNegativeButton("Cancel", null)
            .setNeutralButton("Default") { _, _ -> p.edit().remove(ReceiverPreferences.NAME).apply() }
            .setPositiveButton("Save", null).create()
        dialog = d
        d.show()
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val name = ReceiverPolicy.customName(input.text.toString())
            if (name == null) input.error = "Enter a name up to 50 UTF-8 bytes, without dots, backslashes or emoji."
            else { p.edit().putString(ReceiverPreferences.NAME, name).apply(); d.dismiss() }
        }
    }

    private fun playbackSettings() {
        if (!state.connected || state.video || !RemotePlayback.available()) {
            Toast.makeText(activity, "Sender remote control unavailable", Toast.LENGTH_SHORT).show()
            return
        }
        val commands = arrayOf("previtem", "playpause", "nextitem")
        dialog = AlertDialog.Builder(activity).setTitle("Playback controls")
            .setItems(arrayOf("Previous track", "Play / pause", "Next track")) { _, which ->
                (activity as MainActivity).sendPlaybackCommand(commands[which])
            }.setNegativeButton("Close", null).show()
    }

    private fun audioSettings() {
        val labels = AudioPreferences.labels
        val profile = AudioPreferences.profile(activity)
        val offsetLabel = if (syncOffset > 0) "+${syncOffset} ms" else "${syncOffset} ms"
        val options = arrayOf("Audio buffer · ${labels[profile]}",
            "Visualizer sync · ${if (autoSync) "Auto (output estimate)" else "Manual"}",
            "Visualizer delay adjustment · $offsetLabel",
            "Audio diagnostics", "Spatial audio · ${AudioPreferences.spatialLabels[AudioPreferences.spatialMode(activity)]}",
            "Party engine · ${if(intelligentParty) "Adaptive PCM" else "Legacy"}",
            "Govee color hold · ${goveeHold} ms")
        dialog = AlertDialog.Builder(activity).setTitle("Audio & performance")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> {
                        dialog = AlertDialog.Builder(activity).setTitle("Audio buffer profile")
                            .setSingleChoiceItems(arrayOf("Balanced · 350 ms", "Low latency · 125 ms",
                                "Resilient · 750 ms + 500 ms prebuffer"), profile) { d, selected ->
                                AudioPreferences.setProfile(activity, selected)
                                d.dismiss()
                                Toast.makeText(activity, "Applies when audio output next opens", Toast.LENGTH_SHORT).show()
                            }.setNegativeButton("Cancel", null).show()
                    }
                    1 -> {
                        autoSync = !autoSync
                        if (!autoSync && syncOffset < 0) syncOffset = 0
                        stopVisualizer(); applySettings(); audioSettings()
                    }
                    2 -> {
                        val values = if (autoSync) intArrayOf(-200,-150,-100,-75,-50,-25,0,25,50,75,100,125,150,200,250,300,400,500)
                            else intArrayOf(0,25,50,75,100,125,150,200,250,300,400,500)
                        choose("Visualizer timing: negative = earlier, positive = later", values.map {
                            if (it > 0) "+$it ms" else "$it ms"
                        }.toTypedArray(), values.indexOf(syncOffset)) {
                            syncOffset = values[it]; stopVisualizer()
                        }
                    }
                    3 -> audioDiagnostics()
                    4 -> spatialSettings()
                    5 -> choose("Party analysis engine",arrayOf("Adaptive PCM · multiband (recommended)","Legacy · stability-first detector"),if(intelligentParty)0 else 1){
                        intelligentParty=it==0; stopVisualizer()
                    }
                    6 -> {
                        val holds=intArrayOf(60,90,120,150,180)
                        choose("Govee color pulse hold",holds.map{"${it} ms"}.toTypedArray(),holds.indexOf(goveeHold)){goveeHold=holds[it]}
                    }
                }
            }.setNegativeButton("Close", null).show()
    }

    private fun spatialSettings() {
        val mode = AudioPreferences.spatialMode(activity)
        val strength = AudioPreferences.spatialStrength(activity)
        val options = arrayOf(
            "Music profile · ${AudioPreferences.spatialLabels[mode]}",
            "Surround intensity · ${strength}%",
            "About matrix-compatible audio")
        dialog = AlertDialog.Builder(activity).setTitle("Spatial audio (beta)")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> {
                        dialog = AlertDialog.Builder(activity).setTitle("Spatial music profile")
                            .setSingleChoiceItems(AudioPreferences.spatialLabels, mode) { d, selected ->
                                AudioPreferences.setSpatial(activity, selected, strength)
                                d.dismiss()
                                spatialSettings()
                            }.setNegativeButton("Cancel", null).show()
                    }
                    1 -> {
                        val strengths = AudioPreferences.spatialStrengths
                        dialog = AlertDialog.Builder(activity).setTitle("Surround intensity")
                            .setSingleChoiceItems(strengths.map { "${it}%" }.toTypedArray(),
                                strengths.indexOf(strength)) { d, selected ->
                                AudioPreferences.setSpatial(activity, mode, strengths[selected])
                                d.dismiss()
                                spatialSettings()
                            }.setNegativeButton("Cancel", null).show()
                    }
                    2 -> {
                        dialog = AlertDialog.Builder(activity).setTitle("Spatial audio")
                            .setMessage("For ALAC stereo music sent to a matrix-surround receiver (e.g. original Pro Logic). Select ordinary Pro Logic on the receiver and keep the TV audio in stereo PCM. Natural is subtle; Music is balanced; Concert is wider; Cinema favors stable transients. Original stereo disables processing. Changes apply during playback. AAC/mirroring is unchanged. This is not a discrete 5.1 or Atmos encoder.")
                            .setPositiveButton("OK") { _, _ -> spatialSettings() }.show()
                    }
                }
            }.setNegativeButton("Back") { _, _ -> audioSettings() }.show()
    }

    private fun audioDiagnostics() {
        val s = MainActivity.nativeAudioStats()
        if (s.size != 11) return
        fun ms(frames: Long) = frames * 1000 / 44100
        val stateName = when (s[0].toInt()) {
            1 -> "Opening"; 2 -> "Running"; 3 -> "Recovering"; else -> "Idle"
        }
        val estimate = if (s[8] < 0) "Unavailable" else "${s[8]} ms"
        val message = """Output: $stateName
AAudio buffer: ${ms(s[7])} ms
Decoded PCM backlog: ${ms(s[6])} ms
Estimated output delay: $estimate

Output recoveries: ${s[2]}
Platform XRuns: ${s[1]}
Output errors: ${s[5]}
Dropped PCM frames: ${s[3]}
Short writes handled: ${s[4]}
Decoder errors: ${s[9]}
AAC input drops: ${s[10]}

Visualizer (current session):
${visualizer.diagnostics()}
${if(mode == Mode.PARTY) "Hosting: ${atmosphereLabel()} · ${partyRing.partyStatus()} · $partyIntensity%" else ""}

Current / last connection. XRuns can include pauses; this is not a measured HDMI or acoustic latency."""
        dialog = AlertDialog.Builder(activity).setTitle("Audio diagnostics")
            .setMessage(message).setPositiveButton("Refresh") { _, _ -> audioDiagnostics() }
            .setNegativeButton("Close", null).show()
    }

    private fun choose(label: String, values: Array<String>, selected: Int, change: (Int) -> Unit) {
        dialog = AlertDialog.Builder(activity).setTitle(label)
            .setSingleChoiceItems(values, selected) { d, which ->
                change(which); applySettings(); d.dismiss()
            }.setNegativeButton("Cancel", null).show()
    }
}

