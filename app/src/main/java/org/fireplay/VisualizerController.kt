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
class VisualizerController(private val onDetail: (Boolean) -> Unit = {}, private val onFrame: (FloatArray, Boolean, Long, Long, Long, Long, Long, Long, Int, Int) -> Unit) {
    private val main = Handler(Looper.getMainLooper())
    private var session: Session? = null

    fun configure(enabled: Boolean, fps: Int, analysis: Int, autoSync: Boolean, offsetMs: Int, displayHz: Float, intelligent: Boolean) {
        if (!enabled) { stop(); return }
        // Only the simplified Party renderer earns a higher ceiling.
        val rate = if (fps == 0) 0 else fps.coerceIn(15, if(analysis==3) 60 else 30)
        val existing = session
        if (existing != null && existing.rate == rate && existing.analysis == analysis &&
            existing.autoSync == autoSync && existing.offsetMs == offsetMs && existing.displayHz == displayHz && existing.intelligent == intelligent) return
        stop()
        MainActivity.nativeVisualizerEnable(true, analysis, intelligent)
        Session(rate, analysis, autoSync, offsetMs, displayHz, intelligent).also { session = it; it.start() }
    }

    fun renderTarget(): Int? = session?.targetRate()

    fun diagnostics(): String = session?.diagnostics() ?: "Inactive"

    fun stop() {
        val old = session ?: return
        session = null
        MainActivity.nativeVisualizerEnable(false, 0, false)
        old.stop()
    }

    private inner class Session(val rate: Int, val analysis: Int, val autoSync: Boolean,
                                val offsetMs: Int, val displayHz: Float, val intelligent: Boolean) {
        private val timestamped = analysis==3 && intelligent
        // BACKGROUND can be heavily throttled on Fire OS; normal worker
        // priority is still below the audio thread and never blocks it.
        private val thread = HandlerThread("PowerCast-visualizer", if(timestamped) Process.THREAD_PRIORITY_DEFAULT else Process.THREAD_PRIORITY_BACKGROUND)
        private lateinit var worker: Handler
        private val alive = AtomicBoolean(true)
        private val choreographer = Choreographer.getInstance()
        private val ceiling = if(analysis==3) 60 else 30
        private val pacer = VisualizerPacer(rate, displayHz, ceiling,analysis==3)
        init { pacer.setPlaybackCap(ceiling) }
        @Volatile private var effectiveRate = pacer.rate()
        fun targetRate() = effectiveRate
        private val work = FloatArray(VisualizerDynamics.VALUES)
        private val captured = FloatArray(VisualizerDynamics.VALUES)
        private val history = VisualizerDelay()
        private val spectrumTimeline = PartySpectrumTimeline()
        private val batch = FloatArray(8*VisualizerDynamics.VALUES)
        private val batchTimes = LongArray(16)
        private val beatHistory = PartyBeatTimeline()
        private val minorHistory = PartyBeatTimeline()
        private val kickHistory = PartyBeatTimeline()
        private val hatHistory = PartyBeatTimeline()
        private val timingPair = LongArray(2)
        private val beatPair = LongArray(6)
        private var nextAnalysis = 0L
        private val playbackGuard = PlaybackGuard(ceiling,ceiling,if(timestamped)4 else 15)
        @Volatile private var playbackCap = ceiling
        private var nextHealthCheck = 0L
        private var beatAt = -1L
        private var sharedBeat = -1L
        private var sharedNextBeat = -1L
        private var minorAt = -1L
        private var sharedMinor = -1L
        private var sharedNextMinor = -1L
        private var kickAt = -1L
        private var hatAt = -1L
        private var sharedKick = -1L
        private var sharedNextKick = -1L
        private var sharedHat = -1L
        private var sharedNextHat = -1L
        private var sharedBpm = 0
        private var sharedConfidence = 0
        @Volatile private var bpm = 0
        @Volatile private var confidence = 0
        @Volatile private var beatCount = 0L
        private var epoch = -1L
        private val latest = FloatArray(VisualizerDynamics.VALUES)
        private val display = FloatArray(VisualizerDynamics.VALUES)
        // All shared render state is protected by this short monitor.
        private var playing = false
        private var renderNeeded = false
        private var rendering = false
        private var sequence = 0L
        private var renderedSequence = -1L
        private var lastPresentedStamp = -1L
        private var lastData = -1000L
        private var quietSince = -1L
        private var settled = false
        @Volatile private var capturedCount = 0L
        @Volatile private var deliveredCount = 0L
        @Volatile private var latestRms = 0f
        @Volatile private var recent = false
        @Volatile private var analysisHz = 0f
        private var captureWindow = 0L
        private var captureWindowCount = 0
        private fun recordCaptures(n:Int,now:Long){
            capturedCount+=n
            if(captureWindow==0L){captureWindow=now;captureWindowCount=0}
            captureWindowCount+=n
            if(now-captureWindow>=1000L){
                analysisHz=captureWindowCount*1000f/(now-captureWindow)
                captureWindow=now;captureWindowCount=0
            }
        }
        fun diagnostics() = "Captured: $capturedCount · Presented: $deliveredCount · PCM rate: ${analysisHz.toInt()} Hz\nQueued presentation frames: ${if(timestamped)spectrumTimeline.queued() else 0}\nRecent audio: $recent · RMS: $latestRms\nRender target: $effectiveRate FPS · Policy: ${pacer.limitReason()} · Display: ${displayHz} Hz · Analysis: $analysis · PCM accents: $beatCount\nParty engine: ${if (intelligent) "Adaptive PCM" else "Legacy"} · BPM: $bpm · confidence: ${confidence/10}%\nAnalysis queue overruns: ${MainActivity.nativeVisualizerOverruns()} · Playback protection: ${if(playbackCap<ceiling) "$playbackCap FPS cap" else "normal"}"
        private val frame = object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                if (!alive.get() || session !== this@Session) return
                var fresh: Boolean
                var keep: Boolean
                var onset: Long
                var minor: Long
                var kick: Long
                var hat: Long
                var tempo: Int
                var trust: Int
                val now = SystemClock.uptimeMillis()
                synchronized(latest) {
                    if (!timestamped && renderedSequence != sequence) {
                        latest.copyInto(display)
                        renderedSequence = sequence
                    }
                    fresh = playing
                    onset = if (sharedNextBeat > 0 && PartyBeatTimeline.time(sharedNextBeat) <= now) sharedNextBeat else sharedBeat
                    minor = if (sharedNextMinor > 0 && PartyBeatTimeline.time(sharedNextMinor) <= now) sharedNextMinor else sharedMinor
                    kick = if(sharedNextKick>0 && PartyBeatTimeline.time(sharedNextKick)<=now) sharedNextKick else sharedKick
                    hat = if(sharedNextHat>0 && PartyBeatTimeline.time(sharedNextHat)<=now) sharedNextHat else sharedHat
                    tempo = sharedBpm
                    trust = sharedConfidence
                    keep = renderNeeded
                    if (!keep) rendering = false
                }
                // uptimeMillis shares native CLOCK_MONOTONIC. Vsync controls cadence only.
                pacer.setPlaybackCap(playbackCap)
                val due = pacer.frame(frameTimeNanos)
                effectiveRate = pacer.rate()
                if (due || !keep) {
                    if(analysis==3)onDetail(pacer.reducedDetail())
                    if(timestamped){
                        val stamp=spectrumTimeline.sample(now,display)
                        if(stamp>=0 && stamp!=lastPresentedStamp){deliveredCount++;lastPresentedStamp=stamp}
                        if(stamp<0)lastPresentedStamp=-1
                        latestRms=display[VisualizerDynamics.BANDS]
                        val percussion=maxOf(onset,kick,hat)
                        fresh=(stamp>=0 && latestRms>.00015f) ||
                            (percussion>0 && now-PartyBeatTimeline.time(percussion) in 0L..170L)
                    }
                    onFrame(display, fresh, now, frameTimeNanos, onset, minor, kick, hat, tempo, trust)
                }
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
                if(!timestamped)work.copyInto(latest)
                playing = fresh
                sharedBeat = beatAt
                sharedNextBeat = beatHistory.nextEvent()
                sharedMinor = minorAt
                sharedNextMinor = minorHistory.nextEvent()
                sharedKick = kickAt
                sharedNextKick = kickHistory.nextEvent()
                sharedHat = hatAt
                sharedNextHat = hatHistory.nextEvent()
                sharedBpm = bpm
                sharedConfidence = confidence
                renderNeeded = keep
                sequence++
                if (!rendering && keep) { rendering = true; wake = true }
            }
            if (wake && alive.get()) main.post(wakeRenderer)
        }
        private val pump = object : Runnable {
            override fun run() {
                if (!alive.get()) return
                val start = SystemClock.uptimeMillis()
                val timing = MainActivity.nativeVisualizerTiming()
                val generation = timing ushr 32
                if (generation != epoch) {
                    epoch = generation
                    if(nextHealthCheck==0L)nextHealthCheck=start+1500L
                    history.clear(); spectrumTimeline.clear(); beatHistory.clear(); minorHistory.clear(); kickHistory.clear(); hatHistory.clear(); beatAt = -1L; minorAt = -1L; kickAt = -1L; hatAt = -1L; bpm = 0; confidence = 0; nextAnalysis = 0L
                    work.fill(0f)
                    lastData = -1000L
                    quietSince = -1L
                    settled = false
                }
                // Poll cumulative audio errors slowly; never trade continuous
                // music for a particular rendering FPS. No calls on the UI.
                if (start >= nextHealthCheck) {
                    nextHealthCheck = start + 1000L
                    val stats = MainActivity.nativeAudioStats()
                    if (stats.size == 11) playbackCap = minOf(ceiling, playbackGuard.observe(
                        stats[0] == 2L, stats[1], stats[3], stats[5]))
                }
                // Party drains PCM beat events independently of its
                // bounded FFT cadence. Upcoming deadlines are visible to vsync.
                if (analysis == 3) {
                    if (timestamped && alive.get()) {
                        MainActivity.nativeVisualizerPump()
                        val count=MainActivity.nativeVisualizerReadPartyBatch(batch,batchTimes)
                        val currentEpoch=MainActivity.nativeVisualizerTiming() ushr 32
                        if(count>0 && currentEpoch==epoch){
                            spectrumTimeline.pushBatch(batch,batchTimes,count,autoSync,offsetMs)
                            recordCaptures(count,start)
                        }
                    }
                    for (i in 0 until 8) {
                        if (!MainActivity.nativeVisualizerReadBeat(beatPair)) break
                        if ((MainActivity.nativeVisualizerTiming() ushr 32) == epoch) {
                            val kind=beatPair[2].toInt()
                            val strength=beatPair[3].toInt()
                            if((kind and PartyBeatTimeline.ACCENT) != 0){
                                beatHistory.push(beatPair[0],beatPair[1],autoSync,offsetMs,kind,strength)
                                beatCount++
                            }else minorHistory.push(beatPair[0],beatPair[1],autoSync,offsetMs,kind,strength)
                            if((kind and PartyBeatTimeline.KICK)!=0)kickHistory.push(beatPair[0],beatPair[1],autoSync,offsetMs,kind,strength)
                            if((kind and PartyBeatTimeline.HAT)!=0)hatHistory.push(beatPair[0],beatPair[1],autoSync,offsetMs,kind,strength)
                            bpm=beatPair[4].toInt(); confidence=beatPair[5].toInt()
                            settled = false
                            quietSince = -1L
                        }
                    }
                    beatAt = beatHistory.pollEvent(start)
                    minorAt = minorHistory.pollEvent(start)
                    kickAt = kickHistory.pollEvent(start)
                    hatAt = hatHistory.pollEvent(start)
                }
                val analysisPeriod = 1000L / VisualizerPacer.analysisRate(effectiveRate, analysis)
                if (!timestamped && start >= nextAnalysis) {
                    nextAnalysis = if (nextAnalysis == 0L || start-nextAnalysis > 2*analysisPeriod) start+analysisPeriod else nextAnalysis+analysisPeriod
                    if (MainActivity.nativeVisualizerRead(captured, analysis, timingPair)) {
                        val after = MainActivity.nativeVisualizerTiming()
                        if ((after ushr 32) == epoch) {
                            val estimate = ((after and 0xffffffffL).toInt() - 1).coerceIn(0, 1000)
                            val delay = ((if (autoSync) estimate else 0) + offsetMs).coerceIn(0, 1000)
                            if (analysis == 3 && timingPair[0] > 0) {
                                val base = if (autoSync && timingPair[1] > 0) timingPair[1] else timingPair[0]
                                history.pushAt(captured, base + offsetMs)
                            } else history.push(captured, start, delay)
                            recordCaptures(1,start)
                            if (analysis != 3 || captured[VisualizerDynamics.BANDS] > .00015f) {
                                settled = false
                                quietSince = -1L
                            }
                        } else {
                            epoch = after ushr 32
                            history.clear(); spectrumTimeline.clear(); beatHistory.clear(); minorHistory.clear(); kickHistory.clear(); hatHistory.clear(); beatAt = -1L; minorAt = -1L; kickAt = -1L; hatAt = -1L; bpm = 0; confidence = 0; nextAnalysis = 0L
                            work.fill(0f)
                            lastData = -1000L
                            quietSince = -1L
                            settled = false
                        }
                    }
                }
                if (history.poll(start, work)) {
                    lastData = start; deliveredCount++; latestRms = work[VisualizerDynamics.BANDS]
                }
                // Bursty AAudio writes and delay-history jitter previously made
                // activity flicker off between samples while music was playing.
                val dataFresh = start - lastData <= VisualizerPacer.activityHoldMs(analysis)
                val fresh = (if(timestamped) spectrumTimeline.audioNear(start,VisualizerPacer.activityHoldMs(analysis))
                    else (dataFresh && (analysis != 3 || work[VisualizerDynamics.BANDS] > .00015f))) ||
                    (analysis == 3 && maxOf(beatAt,kickAt,hatAt)>0 && start-PartyBeatTimeline.time(maxOf(beatAt,kickAt,hatAt)) < 320)
                recent = fresh
                if(!fresh || (beatAt>0 && start-PartyBeatTimeline.time(beatAt)>2000)){bpm=0;confidence=0}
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
                // PCM processing and vsync are independent. 10 ms active polling
                // preserves each 11.6 ms hop and drains burst arrivals promptly.
                val period = if (settled) (if (timestamped) 40L else if (analysis == 3) 100L else 200L)
                    else if (timestamped) 10L else if (analysis == 3) 16L else analysisPeriod
                if (alive.get()) worker.postDelayed(this,
                    (period - (SystemClock.uptimeMillis() - start)).coerceAtLeast(1))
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

