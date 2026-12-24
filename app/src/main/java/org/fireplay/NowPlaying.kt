package org.fireplay

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.security.MessageDigest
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
        val receiver: String = "PowerCast",
        val receiverStatus: String = "Starting receiver",
        val accent: Int = 0xff080e24.toInt(), val softArtwork: Bitmap? = null,
        val progress: PlaybackProgress? = null, val artworkDigest: ByteArray? = null,
        val partyHues: FloatArray? = null
    )

    private val main = Handler(Looper.getMainLooper())
    private val worker = ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS,
        ArrayBlockingQueue<Runnable>(1), ThreadPoolExecutor.DiscardOldestPolicy())
    private var state = State()
    private var artworkVersion = 0L
    private var lastArtwork = -1L
    private var lastTrack = -1L
    private var lastProgress = -1L
    private var listener: ((State) -> Unit)? = null

    fun attach(callback: (State) -> Unit) { listener = callback; callback(state) }
    fun detach(callback: (State) -> Unit) { if (listener === callback) listener = null }
    private fun emit(value: State) { state = value; listener?.invoke(value) }

    fun receiverName(name: String) { main.post { emit(state.copy(receiver = name)) } }
    fun receiverStatus(status: String) { main.post { emit(state.copy(receiverStatus = status)) } }
    fun connected() { main.post {
        if (!state.connected) {
            artworkVersion++; worker.queue.clear(); lastArtwork = -1; lastTrack = -1; lastProgress = -1
            emit(State(connected = true, receiver = state.receiver, receiverStatus = state.receiverStatus))
        }
    } }
    fun disconnected() { main.post {
        artworkVersion++; worker.queue.clear(); lastArtwork = -1; lastTrack = -1; lastProgress = -1
        emit(State(receiver = state.receiver, receiverStatus = state.receiverStatus))
    } }
    fun videoStarted() { main.post { emit(state.copy(connected = true, video = true, progress = null)) } }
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
            // A track change within the same explicitly identified album need
            // not flash the logo while waiting for the (often identical) cover.
            val sameAlbum = !md.album.isNullOrBlank() && md.album == state.album &&
                (md.artist == null || md.artist == state.artist)
            val clear = changed && !freshCover && !sameAlbum
            val freshProgress = lastProgress > lastTrack && now - lastProgress <= 1500 &&
                (state.progress?.elapsedTicks ?: Long.MAX_VALUE) < 44100L * 5
            val resetProgress = changed && !freshProgress
            if (clear) { artworkVersion++; worker.queue.clear() }
            if (changed) lastTrack = now
            emit(state.copy(connected = true,
                title = md.title ?: state.title,
                artist = md.artist ?: if (md.title != null && md.title != state.title) "" else state.artist,
                album = md.album ?: if (md.title != null && md.title != state.title) "" else state.album,
                artwork = if (clear) null else state.artwork,
                color = if (clear) VisualTheme.FALLBACK else state.color,
                accent = if (clear) 0xff080e24.toInt() else state.accent,
                softArtwork = if (clear) null else state.softArtwork,
                partyHues = if (clear) null else state.partyHues,
                progress = if (resetProgress) null else state.progress,
                artworkDigest = if (clear) null else state.artworkDigest))
        }
    }

    fun artwork(bytes: ByteArray) { main.post {
        if (!state.connected || bytes.isEmpty() || bytes.size > 8 * 1024 * 1024) return@post
        lastArtwork = SystemClock.elapsedRealtime()
        val token = ++artworkVersion
        val previousDigest = state.artworkDigest
        worker.execute {
            try {
                val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
                if (previousDigest != null && digest.contentEquals(previousDigest)) return@execute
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
                // 12x12 filtered thumbnail: intentionally soft at TV size,
                // no full-screen blur or per-frame image processing.
                val soft = Bitmap.createScaledBitmap(small, 12, 12, true)
                if (small !== bitmap && small !== soft) small.recycle()
                val palette = VisualTheme.palette(pixels)
                val partyHues = PartyPalette.fromPixels(pixels)
                main.post {
                    if (token == artworkVersion) emit(state.copy(artwork = bitmap,
                        color = palette[0], accent = palette[1], softArtwork = soft, artworkDigest = digest, partyHues = partyHues))
                    else { bitmap.recycle(); if (soft !== bitmap) soft.recycle() }
                }
            } catch (_: Exception) { /* Invalid sender artwork is nonfatal. */ }
            catch (_: OutOfMemoryError) { /* Continue audio playback on memory-constrained TVs. */ }
        }
    } }

    fun progress(start: Long, current: Long, end: Long, anchor: Long) { main.post {
        if (!state.connected || state.video) return@post
        val value = PlaybackProgress.from(start, current, end, anchor)
        lastProgress = if (value == null) -1 else SystemClock.elapsedRealtime()
        emit(state.copy(progress = value))
    } }

    fun clearArtwork() { main.post {
        artworkVersion++; worker.queue.clear(); lastArtwork = -1
        emit(state.copy(artwork = null, color = VisualTheme.FALLBACK,
            accent = 0xff080e24.toInt(), softArtwork = null, artworkDigest = null, partyHues = null))
    } }
}
