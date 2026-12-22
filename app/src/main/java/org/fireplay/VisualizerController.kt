package org.fireplay

import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Lifecycle-owned native spectrum sampler. One bounded outstanding UI update;
 * no FFT on main/audio threads and no worker while hidden or in static modes.
 */
class VisualizerController(private val onFrame: (FloatArray, Boolean, Long) -> Unit) {
    private val main = Handler(Looper.getMainLooper())
    private var session: Session? = null

    fun configure(enabled: Boolean, fps: Int, analysis: Int, autoSync: Boolean, offsetMs: Int) {
        if (!enabled) { stop(); return }
        val rate = fps.coerceIn(15, 30)
        val existing = session
        if (existing != null && existing.rate == rate && existing.analysis == analysis &&
            existing.autoSync == autoSync && existing.offsetMs == offsetMs) return
        stop()
        MainActivity.nativeVisualizerEnable(true)
        Session(rate, analysis, autoSync, offsetMs).also { session = it; it.start() }
    }

    fun stop() {
        val old = session ?: return
        session = null
        MainActivity.nativeVisualizerEnable(false)
        old.stop()
    }

    private inner class Session(val rate: Int, val analysis: Int,
                                val autoSync: Boolean, val offsetMs: Int) {
        private val thread = HandlerThread("PowerCast-visualizer", Process.THREAD_PRIORITY_BACKGROUND)
        private lateinit var worker: Handler
        private val alive = AtomicBoolean(true)
        private val posted = AtomicBoolean(false)
        private val work = FloatArray(VisualizerDynamics.VALUES)
        private val captured = FloatArray(VisualizerDynamics.VALUES)
        private val history = VisualizerDelay()
        private var epoch = -1L
        private val latest = FloatArray(VisualizerDynamics.VALUES)
        private val display = FloatArray(VisualizerDynamics.VALUES)
        private var lastData = -1000L
        private var quietSince = -1L
        private var settled = false
        private var receiving = false
        private var time = 0L
        private val delivery = Runnable {
            posted.set(false)
            if (alive.get() && session === this) {
                val frameReceiving: Boolean
                val frameTime: Long
                synchronized(latest) {
                    latest.copyInto(display)
                    frameReceiving = receiving
                    frameTime = time
                }
                onFrame(display, frameReceiving, frameTime)
            }
        }
        private val pump = object : Runnable {
            override fun run() {
                if (!alive.get()) return
                val start = SystemClock.elapsedRealtime()
                val timing = MainActivity.nativeVisualizerTiming()
                val generation = timing ushr 32
                if (generation != epoch) {
                    epoch = generation
                    history.clear()
                    work.fill(0f)
                    lastData = -1000L
                    quietSince = -1L
                    settled = false
                }
                if (MainActivity.nativeVisualizerRead(captured, analysis)) {
                    // Native data is sampled only from PCM accepted by AAudio.
                    // Compensate estimated queued output time plus a user trim.
                    val after = MainActivity.nativeVisualizerTiming()
                    if ((after ushr 32) == epoch) {
                        val estimate = ((after and 0xffffffffL).toInt() - 1).coerceIn(0, 1000)
                        val delay = ((if (autoSync) estimate else 0) + offsetMs).coerceIn(0, 1000)
                        history.push(captured, start, delay)
                        settled = false
                        quietSince = -1L
                    } else {
                        epoch = after ushr 32
                        history.clear()
                        work.fill(0f)
                        lastData = -1000L
                        quietSince = -1L
                        settled = false
                    }
                }
                if (history.poll(start, work)) lastData = start
                // A missed read/try-lock is not silence; tolerate brief gaps,
                // then decay the display and stop the record when packets stop.
                val fresh = start - lastData <= 150
                if (fresh) {
                    quietSince = -1L
                    settled = false
                } else {
                    work.fill(0f)
                    if (quietSince < 0) quietSince=start
                }
                // Decay smoothly when audio stops, then stop UI invalidation
                // and reduce polling to 5Hz until another decoded window arrives.
                val quietFor = if (quietSince < 0) 0L else start-quietSince
                if (!settled) {
                    synchronized(latest) {
                        work.copyInto(latest)
                        receiving = fresh
                        time = start
                    }
                    if (posted.compareAndSet(false, true)) main.post(delivery)
                    if (quietFor >= 1500) settled=true
                }
                val period = if (settled) 200L else 1000L/rate
                if (alive.get()) worker.postDelayed(this,
                    (period - (SystemClock.elapsedRealtime()-start)).coerceAtLeast(1))
            }
        }
        fun start() {
            thread.start()
            worker = Handler(thread.looper)
            worker.post(pump)
        }
        fun stop() {
            alive.set(false)
            worker.removeCallbacks(pump)
            main.removeCallbacks(delivery)
            thread.quitSafely()
        }
    }
}
