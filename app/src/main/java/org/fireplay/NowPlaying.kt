package org.fireplay

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/** Process-wide receiver state; UI listeners and state changes run on main. */
object NowPlaying {
    data class State(
        val connected: Boolean = false,
        val video: Boolean = false,
        val title: String = "", val artist: String = "", val album: String = "",
        val artwork: Bitmap? = null, val color: Int = 0xff200c16.toInt(),
        val receiver: String = "PowerCast"
    )

    private val main = Handler(Looper.getMainLooper())
    private val worker = ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS,
        ArrayBlockingQueue<Runnable>(1), ThreadPoolExecutor.DiscardOldestPolicy())
    private var state = State()
    private var artworkVersion = 0L
    private var lastArtwork = -1L
    private var lastTrack = -1L
    private var listener: ((State) -> Unit)? = null

    fun attach(callback: (State) -> Unit) { listener = callback; callback(state) }
    fun detach(callback: (State) -> Unit) { if (listener === callback) listener = null }
    private fun emit(value: State) { state = value; listener?.invoke(value) }

    fun receiverName(name: String) { main.post { emit(state.copy(receiver = name)) } }
    fun connected() { main.post {
        if (!state.connected) {
            artworkVersion++; worker.queue.clear(); lastArtwork = -1; lastTrack = -1
            emit(State(connected = true, receiver = state.receiver))
        }
    } }
    fun disconnected() { main.post {
        artworkVersion++; worker.queue.clear(); lastArtwork = -1; lastTrack = -1
        emit(State(receiver = state.receiver))
    } }
    fun videoStarted() { main.post { emit(state.copy(connected = true, video = true)) } }
    fun videoEnded() { main.post { emit(state.copy(video = false)) } }

    fun metadata(bytes: ByteArray) {
        main.post {
            if (!state.connected) return@post
            val md = DmapMetadata.parse(bytes) ?: return@post
            val changed = (md.title != null && md.title != state.title) ||
                (md.artist != null && md.artist != state.artist) ||
                (md.album != null && md.album != state.album)
            val now = SystemClock.elapsedRealtime()
            // Artwork and DMAP may arrive in either order. Preserve artwork
            // that just arrived ahead of this track's metadata.
            val freshCover = lastArtwork > lastTrack && now - lastArtwork <= 1500
            val clear = changed && !freshCover
            if (clear) { artworkVersion++; worker.queue.clear() }
            if (changed) lastTrack = now
            emit(state.copy(connected = true,
                title = md.title ?: state.title,
                artist = md.artist ?: if (md.title != null && md.title != state.title) "" else state.artist,
                album = md.album ?: if (md.title != null && md.title != state.title) "" else state.album,
                artwork = if (clear) null else state.artwork,
                color = if (clear) 0xff200c16.toInt() else state.color))
        }
    }

    fun artwork(bytes: ByteArray) { main.post {
        if (!state.connected || bytes.isEmpty() || bytes.size > 8 * 1024 * 1024) return@post
        lastArtwork = SystemClock.elapsedRealtime()
        val token = ++artworkVersion
        emit(state.copy(connected = true))
        worker.execute {
            try {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@execute
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 960) sample *= 2
                val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size,
                    BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = Bitmap.Config.ARGB_8888 })
                    ?: return@execute
                val small = Bitmap.createScaledBitmap(bitmap, 48, 48, true)
                val pixels = IntArray(48 * 48)
                small.getPixels(pixels, 0, 48, 0, 0, 48, 48)
                if (small !== bitmap) small.recycle()
                val color = ArtworkPalette.dominant(pixels)
                main.post {
                    if (token == artworkVersion) emit(state.copy(artwork = bitmap, color = color))
                    else bitmap.recycle()
                }
            } catch (_: Exception) { /* Invalid sender artwork is nonfatal. */ }
            catch (_: OutOfMemoryError) { /* Continue audio playback on memory-constrained TVs. */ }
        }
    } }

    fun clearArtwork() { main.post {
        artworkVersion++; worker.queue.clear(); lastArtwork = -1
        emit(state.copy(artwork = null, color = 0xff200c16.toInt()))
    } }
}
