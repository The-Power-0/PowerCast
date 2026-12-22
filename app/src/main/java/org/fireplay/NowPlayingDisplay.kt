package org.fireplay

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.TransitionDrawable
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import java.util.Locale

/** Activity-owned visual renderer. Does no work when the receiver UI is hidden. */
class NowPlayingDisplay(private val activity: Activity) {
    private val container = activity.findViewById<View>(R.id.now_playing)
    private val header = activity.findViewById<View>(R.id.playback_header)
    private val body = activity.findViewById<View>(R.id.playback_body)
    private val cover = activity.findViewById<ImageView>(R.id.cover)
    private val title = activity.findViewById<TextView>(R.id.song_title)
    private val artist = activity.findViewById<TextView>(R.id.song_artist)
    private val album = activity.findViewById<TextView>(R.id.song_album)
    private val details = activity.findViewById<View>(R.id.track_details)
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

    // One tick per second only while a known timeline is visible.
    private val tick = object : Runnable {
        override fun run() {
            if (!active || !visible || minimal || state.progress == null) return
            renderProgress()
            panel.postDelayed(this, 1000)
        }
    }

    init {
        body.addOnLayoutChangeListener { _, l, t, r, b, _, _, _, _ ->
            val size = minOf((b - t) * 87 / 100, (r - l) * 37 / 100)
            if (size > 0 && (cover.layoutParams.width != size || cover.layoutParams.height != size)) {
                cover.layoutParams = cover.layoutParams.apply { width = size; height = size }
            }
        }
        activity.findViewById<View>(R.id.playing_settings).setOnClickListener { settings() }
        activity.findViewById<View>(R.id.idle_settings).setOnClickListener { settings() }
    }

    fun resume() {
        active = true
        if (visible) update(state, true)
    }

    fun pause() {
        active = false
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
            val song = value.title.ifBlank { "AirPlay audio" }
            title.text = song
            // Keep two lines even for unusually long titles; no ticker or marquee.
            title.textSize = when {
                song.length > 90 -> 25f
                song.length > 55 -> 30f
                song.length > 30 -> 34f
                else -> 38f
            }
            artist.text = value.artist
            artist.visibility = if (value.artist.isBlank()) View.GONE else View.VISIBLE
            album.text = value.album
            album.visibility = if (value.album.isBlank()) View.GONE else View.VISIBLE
            if (animate && textChanged) {
                details.animate().cancel()
                details.alpha = 0.72f
                details.animate().alpha(1f).setDuration(250).start()
            }
        }
        header.visibility = if (minimal) View.GONE else View.VISIBLE
        applied = value
        panel.removeCallbacks(tick)
        renderProgress()
        if (!minimal && value.progress != null) panel.postDelayed(tick, 1000)
    }

    private fun applyBackground(value: NowPlaying.State, animate: Boolean) {
        val primary = VisualTheme.grade(value.color, brightness, saturation)
        val secondary = VisualTheme.grade(value.accent, brightness, saturation)
        val soft = value.softArtwork
        val next: Drawable = when {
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
        if (animate && old != null) {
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
        panel.visibility = if (progress != null && !minimal) View.VISIBLE else View.GONE
        if (progress == null) { displayedProgress = null; displayedPosition = 0; return }
        if (minimal) return
        val length = progress.durationMillis()
        val position = progress.elapsedMillis(MainActivity.nativeLatestAudioRtp()).coerceIn(0, length)
        // A new sender report can legitimately move backwards (seek). Between
        // reports, hold the last valid position over an RTP clock reset.
        if (displayedProgress !== progress) {
            displayedProgress = progress
            displayedPosition = position
        } else displayedPosition = maxOf(displayedPosition, position)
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
            .putBoolean("transitions", transitions).apply()
        if (visible && active) {
            finishAnimations()
            update(state, true)
        }
    }

    fun settings() {
        if (state.video || !active || dialog?.isShowing == true) return
        val styles = arrayOf("Album gradient", "Soft artwork", "Solid color")
        val menu = arrayOf("Background · ${styles[style]}", "Brightness · ${brightness}%",
            "Saturation · ${saturation}%", "Minimal interface · ${if (minimal) "On" else "Off"}",
            "Transitions · ${if (transitions) "On" else "Off"}", "Reset display defaults")
        dialog = AlertDialog.Builder(activity).setTitle("PowerCast display")
            .setItems(menu) { _, which ->
                when (which) {
                    0 -> choose("Background", styles, style) { style = it }
                    1 -> {
                        val levels = intArrayOf(25, 50, 75, 100)
                        choose("Brightness", levels.map { "${it}%" }.toTypedArray(),
                            levels.indexOf(brightness)) { brightness = levels[it] }
                    }
                    2 -> {
                        val levels = intArrayOf(0, 70, 100, 130)
                        choose("Saturation", levels.map { "${it}%" }.toTypedArray(),
                            levels.indexOf(saturation)) { saturation = levels[it] }
                    }
                    3 -> { minimal = !minimal; applySettings() }
                    4 -> { transitions = !transitions; applySettings() }
                    5 -> {
                        style = 0; brightness = 75; saturation = 100
                        minimal = false; transitions = true; applySettings()
                    }
                }
            }.setNegativeButton("Close", null).show()
    }

    private fun choose(label: String, values: Array<String>, selected: Int, change: (Int) -> Unit) {
        dialog = AlertDialog.Builder(activity).setTitle(label)
            .setSingleChoiceItems(values, selected) { d, which ->
                change(which); applySettings(); d.dismiss()
            }.setNegativeButton("Cancel", null).show()
    }
}
