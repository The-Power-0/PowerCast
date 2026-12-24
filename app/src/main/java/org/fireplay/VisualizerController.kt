package org.fireplay

import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.view.Choreographer
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Audio analysis on a bounded worker; main-thread drawing is paced by display
 * vsync, not FFT completion. No queued frame backlog or idle render loop.
 */
class VisualizerController(private val onFrame: (FloatArray, Boolean, Long, Long) -> Unit) {
    private val main = Handler(Looper.getMainLooper())
    private var session: Session? = null

    fun configure(enabled: Boolean, fps: Int, analysis: Int, autoSync: Boolean, offsetMs: Int, displayHz: Float) {
        if (!enabled) { stop(); return }
        // The composited Vinyl disc is inexpensive and always uses the display cap.
        val rate = if (analysis == 2) 60 else if (fps == 0) 0 else fps.coerceIn(15, 60)
        val existing = session
        if (existing != null && existing.rate == rate && existing.analysis == analysis &&
            existing.autoSync == autoSync && existing.offsetMs == offsetMs && existing.displayHz == displayHz) return
        stop()
        MainActivity.nativeVisualizerEnable(true)
        Session(rate, analysis, autoSync, offsetMs, displayHz).also { session = it; it.start() }
    }

    fun renderTarget(): Int? = session?.targetRate()

    fun diagnostics(): String = session?.diagnostics() ?: "Inactive"

    fun stop() {
        val old = session ?: return
        session = null
        MainActivity.nativeVisualizerEnable(false)
        old.stop()
    }

    private inner class Session(val rate: Int, val analysis: Int, val autoSync: Boolean,
                                val offsetMs: Int, val displayHz: Float) {
        private val thread = HandlerThread("PowerCast-visualizer", Process.THREAD_PRIORITY_BACKGROUND)
        private lateinit var worker: Handler
        private val alive = AtomicBoolean(true)
        private val choreographer = Choreographer.getInstance()
        private val pacer = VisualizerPacer(rate, displayHz)
        @Volatile private var effectiveRate = pacer.rate()
        fun targetRate() = effectiveRate
        private val work = FloatArray(VisualizerDynamics.VALUES)
        private val captured = FloatArray(VisualizerDynamics.VALUES)
        private val history = VisualizerDelay()
        private var epoch = -1L
        private val latest = FloatArray(VisualizerDynamics.VALUES)
        private val display = FloatArray(VisualizerDynamics.VALUES)
        // All shared render state is protected by this short monitor.
        private var playing = false
        private var renderNeeded = false
        private var rendering = false
        private var sequence = 0L
        private var renderedSequence = -1L
        private var lastData = -1000L
        private var quietSince = -1L
        private var settled = false
        @Volatile private var capturedCount = 0L
        @Volatile private var deliveredCount = 0L
        @Volatile private var latestRms = 0f
        @Volatile private var recent = false
        fun diagnostics() = "Captured: $capturedCount · Delivered: $deliveredCount\nRecent audio: $recent · RMS: $latestRms\nRender target: $effectiveRate FPS · Analysis: $analysis"
        private val frame = object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                if (!alive.get() || session !== this@Session) return
                var fresh: Boolean
                var keep: Boolean
                synchronized(latest) {
                    if (renderedSequence != sequence) {
                        latest.copyInto(display)
                        renderedSequence = sequence
                    }
                    fresh = playing
                    keep = renderNeeded
                    if (!keep) rendering = false
                }
                // Use elapsedRealtime for the same monotonic time base as the
                // worker's output-delay history. Vsync controls cadence only.
                val due = pacer.frame(frameTimeNanos)
                effectiveRate = pacer.rate()
                if (due || !keep) onFrame(display, fresh, SystemClock.elapsedRealtime(), frameTimeNanos)
                if (keep) choreographer.postFrameCallback(this)
                else pacer.sleep()
            }
        }
        private val wakeRenderer = Runnable {
            if (alive.get() && session === this) choreographer.postFrameCallback(frame)
        }
        private fun publish(fresh: Boolean, keep: Boolean) {
            var wake = false
            synchronized(latest) {
                work.copyInto(latest)
                playing = fresh
                renderNeeded = keep
                sequence++
                if (!rendering && keep) { rendering = true; wake = true }
            }
            if (wake && alive.get()) main.post(wakeRenderer)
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
                    val after = MainActivity.nativeVisualizerTiming()
                    if ((after ushr 32) == epoch) {
                        val estimate = ((after and 0xffffffffL).toInt() - 1).coerceIn(0, 1000)
                        val delay = ((if (autoSync) estimate else 0) + offsetMs).coerceIn(0, 1000)
                        history.push(captured, start, delay)
                        capturedCount++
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
                if (history.poll(start, work)) {
                    lastData = start; deliveredCount++; latestRms = work[VisualizerDynamics.BANDS]
                }
                // Bursty AAudio writes and delay-history jitter previously made
                // activity flicker off between samples while music was playing.
                val fresh = start - lastData <= VisualizerPacer.activityHoldMs(analysis)
                recent = fresh
                if (fresh) {
                    quietSince = -1L
                    settled = false
                } else {
                    work.fill(0f)
                    if (quietSince < 0) quietSince = start
                }
                val quietFor = if (quietSince < 0) 0L else start - quietSince
                if (!settled) {
                    val keep = quietFor < 1500
                    publish(fresh, keep)
                    settled = !keep
                }
                val period = if (settled) 200L else 1000L / VisualizerPacer.analysisRate(effectiveRate, analysis)
                if (alive.get()) worker.postDelayed(this,
                    (period - (SystemClock.elapsedRealtime() - start)).coerceAtLeast(1))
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
            main.removeCallbacks(wakeRenderer)
            choreographer.removeFrameCallback(frame)
            thread.quitSafely()
        }
    }
}
