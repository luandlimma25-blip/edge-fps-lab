package com.example.monitor

import android.view.Choreographer
import android.view.FrameMetrics
import android.view.Window
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.max
import kotlin.math.min

data class FrameStatsSnapshot(
    val isRunning: Boolean = false,
    val isRecording: Boolean = false,
    val currentFps: Double = 0.0,
    val avgFps: Double = 0.0,
    val minFps: Double = 0.0,
    val onePercentLowFps: Double = 0.0,
    val lastFrameTimeMs: Double = 0.0,
    val avgFrameTimeMs: Double = 0.0,
    val p99FrameTimeMs: Double = 0.0,
    val totalFrames: Int = 0,
    val dropsOver16Ms: Int = 0,
    val dropsOver33Ms: Int = 0,
    val sessionDurationSec: Double = 0.0,
    val fpsHistory: List<Float> = emptyList(),
    val frameTimeHistoryMs: List<Float> = emptyList(),
    val gpuDrawMs: Double? = null,
    val uiThreadMs: Double? = null,
    val syncMs: Double? = null,
    val displayVsyncTargetHz: Float = 60f
)

/**
 * Real Choreographer + Window.FrameMetrics monitor.
 * Explicitly measures ONLY this app's real rendering surface / display VSync pacing
 * (never invents external game FPS).
 */
class ChoreographerFpsMonitor {
    private val choreographer: Choreographer = Choreographer.getInstance()
    private val mainHandler = Handler(Looper.getMainLooper())

    private var active = false
    private var recording = false
    private var lastFrameNanos = 0L
    private var startNanos = 0L
    private var uiPublishCounter = 0

    // Rolling display window (last 120 frames)
    private val recentFrameTimesMs = ArrayDeque<Double>(128)
    private val fpsTimeline = ArrayDeque<Float>(96)
    private val frameTimeTimeline = ArrayDeque<Float>(96)

    // Session metrics (when recording)
    private val sessionFrameTimesMs = ArrayList<Double>(2048)
    private var totalFrames = 0
    private var drops16 = 0
    private var drops33 = 0
    private var displayHz = 60f

    private var lastGpuDrawMs: Double? = null
    private var lastUiMs: Double? = null
    private var lastSyncMs: Double? = null

    private var attachedWindow: Window? = null

    private val _state = MutableStateFlow(FrameStatsSnapshot())
    val state: StateFlow<FrameStatsSnapshot> = _state.asStateFlow()

    private val frameMetricsListener = Window.OnFrameMetricsAvailableListener { _, frameMetrics, _ ->
        val totalNs = frameMetrics.getMetric(FrameMetrics.TOTAL_DURATION)
        val drawNs = frameMetrics.getMetric(FrameMetrics.DRAW_DURATION)
        val syncNs = frameMetrics.getMetric(FrameMetrics.SYNC_DURATION)
        val gpuNs = frameMetrics.getMetric(FrameMetrics.COMMAND_ISSUE_DURATION)
        if (totalNs > 0L) {
            lastUiMs = drawNs / 1_000_000.0
            lastSyncMs = syncNs / 1_000_000.0
            lastGpuDrawMs = if (gpuNs >= 0L) gpuNs / 1_000_000.0 else null
        }
    }

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!active) return

            if (lastFrameNanos > 0L) {
                val deltaMs = (frameTimeNanos - lastFrameNanos) / 1_000_000.0
                if (deltaMs in 1.0..500.0) {
                    if (recentFrameTimesMs.size >= 120) recentFrameTimesMs.removeFirst()
                    recentFrameTimesMs.addLast(deltaMs)

                    val instFps = (1000.0 / deltaMs).coerceAtMost(240.0)
                    if (fpsTimeline.size >= 90) fpsTimeline.removeFirst()
                    fpsTimeline.addLast(instFps.toFloat())
                    if (frameTimeTimeline.size >= 90) frameTimeTimeline.removeFirst()
                    frameTimeTimeline.addLast(deltaMs.toFloat())

                    totalFrames++
                    if (deltaMs > 18.0) drops16++
                    if (deltaMs > 34.0) drops33++

                    if (recording && sessionFrameTimesMs.size < 20_000) {
                        sessionFrameTimesMs.add(deltaMs)
                    }

                    uiPublishCounter++
                    if (uiPublishCounter >= 3) {
                        uiPublishCounter = 0
                        publishSnapshot(instFps, deltaMs, frameTimeNanos)
                    }
                }
            } else {
                startNanos = frameTimeNanos
            }

            lastFrameNanos = frameTimeNanos
            choreographer.postFrameCallback(this)
        }
    }

    fun attachWindow(window: Window) {
        if (attachedWindow === window) return
        detachWindow()
        attachedWindow = window
        runCatching {
            window.addOnFrameMetricsAvailableListener(frameMetricsListener, mainHandler)
        }
    }

    fun detachWindow() {
        attachedWindow?.let { w ->
            runCatching { w.removeOnFrameMetricsAvailableListener(frameMetricsListener) }
        }
        attachedWindow = null
    }

    fun setDisplayRefreshHz(hz: Float) {
        displayHz = if (hz > 0f) hz else 60f
        _state.value = _state.value.copy(displayVsyncTargetHz = displayHz)
    }

    fun start(recordSession: Boolean = false) {
        if (active) {
            if (recordSession && !recording) {
                recording = true
                resetSessionCounters()
            }
            return
        }
        active = true
        recording = recordSession
        lastFrameNanos = 0L
        startNanos = 0L
        recentFrameTimesMs.clear()
        fpsTimeline.clear()
        frameTimeTimeline.clear()
        resetSessionCounters()
        _state.value = FrameStatsSnapshot(
            isRunning = true,
            isRecording = recording,
            displayVsyncTargetHz = displayHz
        )
        choreographer.postFrameCallback(frameCallback)
    }

    fun stop(): FrameStatsSnapshot {
        active = false
        choreographer.removeFrameCallback(frameCallback)
        val finalSnapshot = buildSnapshot(
            instFps = _state.value.currentFps,
            lastMs = _state.value.lastFrameTimeMs,
            nowNanos = System.nanoTime()
        ).copy(isRunning = false, isRecording = false)
        recording = false
        _state.value = finalSnapshot
        return finalSnapshot
    }

    fun clear() {
        recentFrameTimesMs.clear()
        fpsTimeline.clear()
        frameTimeTimeline.clear()
        resetSessionCounters()
        _state.value = _state.value.copy(
            currentFps = 0.0,
            avgFps = 0.0,
            minFps = 0.0,
            onePercentLowFps = 0.0,
            lastFrameTimeMs = 0.0,
            avgFrameTimeMs = 0.0,
            p99FrameTimeMs = 0.0,
            totalFrames = 0,
            dropsOver16Ms = 0,
            dropsOver33Ms = 0,
            sessionDurationSec = 0.0,
            fpsHistory = emptyList(),
            frameTimeHistoryMs = emptyList()
        )
    }

    private fun resetSessionCounters() {
        sessionFrameTimesMs.clear()
        totalFrames = 0
        drops16 = 0
        drops33 = 0
        startNanos = 0L
    }

    private fun publishSnapshot(instFps: Double, lastMs: Double, nowNanos: Long) {
        _state.value = buildSnapshot(instFps, lastMs, nowNanos)
    }

    private fun buildSnapshot(instFps: Double, lastMs: Double, nowNanos: Long): FrameStatsSnapshot {
        val sampleSource = if (recording && sessionFrameTimesMs.size >= 10) {
            sessionFrameTimesMs
        } else {
            recentFrameTimesMs.toList()
        }
        if (sampleSource.isEmpty()) {
            return _state.value.copy(isRunning = active, isRecording = recording, displayVsyncTargetHz = displayHz)
        }
        val avgMs = sampleSource.average()
        val avgFps = if (avgMs > 0.0) min(240.0, 1000.0 / avgMs) else 0.0
        val sorted = sampleSource.sorted()
        val maxMs = sorted.last()
        val p99Index = max(0, ((sorted.size - 1) * 0.99).toInt())
        val p99Ms = sorted[p99Index]
        val minFps = if (maxMs > 0.0) 1000.0 / maxMs else 0.0
        val onePercentLow = if (p99Ms > 0.0) 1000.0 / p99Ms else 0.0
        val durationSec = if (startNanos > 0L) (nowNanos - startNanos) / 1_000_000_000.0 else 0.0

        return FrameStatsSnapshot(
            isRunning = active,
            isRecording = recording,
            currentFps = instFps,
            avgFps = avgFps,
            minFps = minFps,
            onePercentLowFps = onePercentLow,
            lastFrameTimeMs = lastMs,
            avgFrameTimeMs = avgMs,
            p99FrameTimeMs = p99Ms,
            totalFrames = totalFrames,
            dropsOver16Ms = drops16,
            dropsOver33Ms = drops33,
            sessionDurationSec = durationSec.coerceAtLeast(0.0),
            fpsHistory = fpsTimeline.toList(),
            frameTimeHistoryMs = frameTimeTimeline.toList(),
            gpuDrawMs = lastGpuDrawMs,
            uiThreadMs = lastUiMs,
            syncMs = lastSyncMs,
            displayVsyncTargetHz = displayHz
        )
    }
}
