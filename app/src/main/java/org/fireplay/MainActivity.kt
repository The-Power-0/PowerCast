package org.fireplay

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.DisplayMetrics
import android.util.Log
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import android.graphics.Color
import androidx.core.graphics.ColorUtils

class MainActivity : Activity(), SurfaceHolder.Callback {

    private lateinit var surfaceView: SurfaceView
    private lateinit var splash: View
    private lateinit var nowPlaying: View
    private lateinit var cover: ImageView
    private lateinit var title: TextView
    private lateinit var artist: TextView
    private lateinit var album: TextView
    private lateinit var status: TextView
    private lateinit var receiver: TextView
    private val stateListener: (NowPlaying.State) -> Unit = { render(it) }

    companion object {
        private const val TAG = "PowerCast"
        init { System.loadLibrary("fireplay") }

        @JvmStatic external fun nativeStart(name: String, airplayPort: Int, raopPort: Int, mac: String, pi: String, keyFile: String): Int
        @JvmStatic external fun nativeStop()
        @JvmStatic external fun nativeSetSurface(surface: Surface?)
        @JvmStatic external fun nativeGetTxtRecordsAirplay(): Map<String, String>
        @JvmStatic external fun nativeGetTxtRecordsRaop(): Map<String, String>

        @JvmStatic fun onFirstFrame() = NowPlaying.videoStarted()
        // Codec teardown can occur during a surface resize; it is not a
        // receiver disconnect and must not discard the song or exit the UI.
        @JvmStatic fun onMediaIdle() { }
        @JvmStatic fun onVideoEnded() = NowPlaying.videoEnded()
        @JvmStatic fun onReceiverDisconnected() = NowPlaying.disconnected()
        @JvmStatic fun onAudioMetadata(bytes: ByteArray) = NowPlaying.metadata(bytes)
        @JvmStatic fun onAudioArtwork(bytes: ByteArray) = NowPlaying.artwork(bytes)
        @JvmStatic fun onAudioArtworkCleared() = NowPlaying.clearArtwork()
        @JvmStatic fun onVideoSizeChanged(width: Int, height: Int) {
            instance?.runOnUiThread { instance?.applyAspectRatio(width, height) }
        }
        @JvmStatic
        fun onConnectionStart() {
            NowPlaying.connected()
            val ctx = appContext ?: instance ?: return
            Log.i(TAG, "onConnectionStart: launching Activity from ${ctx.javaClass.simpleName}")
            val intent = Intent(ctx, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP
                addCategory(Intent.CATEGORY_LAUNCHER)
                action = Intent.ACTION_MAIN
            }
            try {
                ctx.startActivity(intent)
            } catch (e: RuntimeException) {
                Log.w(TAG, "Fire OS blocked automatic launch; open PowerCast manually", e)
            }
        }
        var appContext: android.content.Context? = null
        var instance: MainActivity? = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_main)
        surfaceView = findViewById(R.id.surface)
        splash = findViewById(R.id.splash)
        nowPlaying = findViewById(R.id.now_playing)
        cover = findViewById(R.id.cover)
        title = findViewById(R.id.song_title)
        artist = findViewById(R.id.song_artist)
        album = findViewById(R.id.song_album)
        status = findViewById(R.id.playback_status)
        receiver = findViewById(R.id.receiver_name)
        // Responsive square cover, with TV-safe margins and remaining space
        // reserved for long song titles.
        nowPlaying.addOnLayoutChangeListener { _, left, top, right, bottom, _, _, _, _ ->
            val size = minOf((bottom - top) * 62 / 100, (right - left) * 38 / 100)
            if (size > 0 && (cover.layoutParams.width != size || cover.layoutParams.height != size)) {
                cover.layoutParams = cover.layoutParams.apply { width = size; height = size }
            }
        }
        NowPlaying.attach(stateListener)
        surfaceView.holder.addCallback(this)
        instance = this
        appContext = applicationContext
        scheduleAutoStart()

        val intent = Intent(this, FirePlayService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent)
        else startService(intent)
        Log.i(TAG, "MainActivity: FirePlayService requested")
    }

    override fun onDestroy() {
        NowPlaying.detach(stateListener)
        if (instance === this) instance = null
        super.onDestroy()
    }

    private fun render(state: NowPlaying.State) {
        receiver.text = state.receiver
        splash.visibility = if (!state.connected && !state.video) View.VISIBLE else View.GONE
        nowPlaying.visibility = if (state.connected && !state.video) View.VISIBLE else View.GONE
        if (!state.connected || state.video) return

        val color = state.color
        nowPlaying.setBackgroundColor(color)
        val foreground = if (ColorUtils.calculateContrast(Color.WHITE, color) >=
            ColorUtils.calculateContrast(Color.BLACK, color)) Color.WHITE else Color.BLACK
        title.setTextColor(foreground)
        artist.setTextColor(foreground)
        album.setTextColor(foreground)
        status.setTextColor(foreground)
        title.text = state.title.ifBlank { "AirPlay audio" }
        artist.text = state.artist
        artist.visibility = if (state.artist.isBlank()) View.GONE else View.VISIBLE
        album.text = state.album
        album.visibility = if (state.album.isBlank()) View.GONE else View.VISIBLE
        if (state.artwork == null) cover.setImageResource(R.drawable.powercast_mark)
        else cover.setImageBitmap(state.artwork)
    }

    private fun scheduleAutoStart() {
        val req = androidx.work.PeriodicWorkRequestBuilder<StartWorker>(
            15, java.util.concurrent.TimeUnit.MINUTES
        ).build()
        androidx.work.WorkManager.getInstance(this)
            .enqueueUniquePeriodicWork(
                "powercast-keepalive",
                androidx.work.ExistingPeriodicWorkPolicy.KEEP,
                req
            )
        Log.i(TAG, "WorkManager keepalive scheduled")
    }

    fun applyAspectRatio(videoWidth: Int, videoHeight: Int) {
        if (videoWidth <= 0 || videoHeight <= 0) return
        val metrics = DisplayMetrics()
        windowManager.defaultDisplay.getMetrics(metrics)
        val screenW = metrics.widthPixels
        val screenH = metrics.heightPixels

        val videoAR = videoWidth.toFloat() / videoHeight.toFloat()
        val screenAR = screenW.toFloat() / screenH.toFloat()

        val (viewW, viewH) = if (videoAR > screenAR) {
            screenW to (screenW / videoAR).toInt()
        } else {
            (screenH * videoAR).toInt() to screenH
        }

        val lp = surfaceView.layoutParams as FrameLayout.LayoutParams
        lp.width = viewW
        lp.height = viewH
        lp.gravity = android.view.Gravity.CENTER
        surfaceView.layoutParams = lp
        Log.i(TAG, "aspect ratio applied: video=${videoWidth}x${videoHeight} -> view=${viewW}x${viewH} (screen=${screenW}x${screenH})")
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        Log.i(TAG, "surfaceCreated")
        nativeSetSurface(holder.surface)
    }
    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        Log.i(TAG, "surfaceChanged ${width}x${height}")
        nativeSetSurface(holder.surface)
    }
    override fun surfaceDestroyed(holder: SurfaceHolder) {
        Log.i(TAG, "surfaceDestroyed")
        nativeSetSurface(null)
    }

}
