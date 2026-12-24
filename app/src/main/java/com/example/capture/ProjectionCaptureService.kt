package com.example.capture

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.SystemClock
import android.util.DisplayMetrics
import android.view.Display
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import kotlin.math.abs
import kotlin.math.max

/**
 * Compliant MediaProjection Foreground Service for experimental content-FPS measurement
 * and real downscaled frame-blend / motion-delta latency profiling.
 * Does NOT inject frames into other apps or modify game files.
 */
class ProjectionCaptureService : Service() {

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var workerThread: HandlerThread? = null
    private var workerHandler: Handler? = null

    private var prevSampleBytes: ByteArray? = null
    private var startElapsedMs = 0L
    private var lastFrameNanos = 0L
    private var lastPublishMs = 0L
    private var frameCount = 0
    private var duplicateFrames = 0

    private val frameIntervalsMs = ArrayDeque<Double>(180)
    private val processingLatenciesMs = ArrayList<Double>(2048)
    private val fpsTimeline = ArrayDeque<Float>(60)
    private var lastMotionPct = 0.0
    private var captureW = 0
    private var captureH = 0

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            stopCaptureInternal("Sessão encerrada pelo usuário ou pelo sistema Android.")
            stopSelf()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopCaptureInternal("Captura encerrada.")
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val data: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_DATA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_DATA_INTENT)
                }
                if (resultCode != Activity.RESULT_OK || data == null) {
                    ProjectionMetricsHub.update(
                        ProjectionTelemetry(
                            active = false,
                            statusMessage = "Autorização de captura não concedida.",
                            lastError = "resultCode inválido ou intent nulo"
                        )
                    )
                    stopSelf()
                    return START_NOT_STICKY
                }

                startForegroundSafe()
                beginProjection(resultCode, data)
                return START_NOT_STICKY
            }
            else -> return START_NOT_STICKY
        }
    }

    private fun startForegroundSafe() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.projection_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.projection_channel_desc)
            }
            nm.createNotificationChannel(channel)
        }

        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, ProjectionCaptureService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.projection_notif_title))
            .setContentText(getString(R.string.projection_notif_text))
            .setContentIntent(openIntent)
            .setOngoing(true)
            .addAction(0, getString(R.string.projection_notif_stop), stopIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun beginProjection(resultCode: Int, data: Intent) {
        try {
            val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val projection = mpm.getMediaProjection(resultCode, data)
            if (projection == null) {
                ProjectionMetricsHub.update(
                    ProjectionTelemetry(active = false, statusMessage = "Falha ao obter MediaProjection.", lastError = "getMediaProjection() retornou null")
                )
                stopSelf()
                return
            }

            workerThread = HandlerThread("EdgeFpsProjectionWorker").apply { start() }
            workerHandler = Handler(workerThread!!.looper)
            projection.registerCallback(projectionCallback, workerHandler)
            mediaProjection = projection

            val dm = getSystemService(DisplayManager::class.java)
            val display = dm?.getDisplay(Display.DEFAULT_DISPLAY)
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            display?.getRealMetrics(metrics)
            val rawW = if (metrics.widthPixels > 0) metrics.widthPixels else 1080
            val rawH = if (metrics.heightPixels > 0) metrics.heightPixels else 2400
            val density = if (metrics.densityDpi > 0) metrics.densityDpi else 420

            // Downscale capture deliberately to minimize bandwidth and thermal load on Mali-G615 MP2
            val scale = 240.0 / rawW.coerceAtLeast(rawH).coerceAtLeast(1)
            captureW = max(96, ((rawW * scale).toInt() / 2) * 2)
            captureH = max(96, ((rawH * scale).toInt() / 2) * 2)

            prevSampleBytes = null
            startElapsedMs = SystemClock.elapsedRealtime()
            lastFrameNanos = 0L
            lastPublishMs = startElapsedMs
            frameCount = 0
            duplicateFrames = 0
            frameIntervalsMs.clear()
            processingLatenciesMs.clear()
            fpsTimeline.clear()

            imageReader = ImageReader.newInstance(captureW, captureH, PixelFormat.RGBA_8888, 2).apply {
                setOnImageAvailableListener({ reader ->
                    processLatestImage(reader)
                }, workerHandler)
            }

            virtualDisplay = projection.createVirtualDisplay(
                "EdgeFpsLabProbe",
                captureW,
                captureH,
                density,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                imageReader!!.surface,
                null,
                workerHandler
            )

            ProjectionMetricsHub.update(
                ProjectionTelemetry(
                    active = true,
                    statusMessage = "Capturando em ${captureW}x${captureH} (escala reduzida p/ baixo impacto térmico).",
                    captureWidth = captureW,
                    captureHeight = captureH
                )
            )
        } catch (t: Throwable) {
            stopCaptureInternal("Erro ao iniciar MediaProjection: ${t.message}")
            ProjectionMetricsHub.update(
                ProjectionTelemetry(
                    active = false,
                    statusMessage = "Falha ao iniciar captura.",
                    lastError = t.message ?: t.javaClass.simpleName
                )
            )
            stopSelf()
        }
    }

    private fun processLatestImage(reader: ImageReader) {
        val image = runCatching { reader.acquireLatestImage() }.getOrNull() ?: return
        val procStartNs = System.nanoTime()
        try {
            val plane = image.planes.firstOrNull() ?: return
            val buffer = plane.buffer
            val remaining = buffer.remaining()
            val stride = plane.rowStride
            val pixelStride = plane.pixelStride.coerceAtLeast(1)

            // Sample every 4th pixel for real frame-difference & simulated CPU blend cost
            val step = 4
            val sampleW = captureW / step
            val sampleH = captureH / step
            val sampleSize = sampleW * sampleH
            if (sampleSize <= 0 || remaining <= 0) return

            val curr = ByteArray(sampleSize)
            var idx = 0
            for (y in 0 until sampleH) {
                val rowOffset = y * step * stride
                for (x in 0 until sampleW) {
                    val pos = rowOffset + x * step * pixelStride
                    if (pos + 2 < remaining) {
                        val r = buffer.get(pos).toInt() and 0xFF
                        val g = buffer.get(pos + 1).toInt() and 0xFF
                        val b = buffer.get(pos + 2).toInt() and 0xFF
                        curr[idx] = ((r * 3 + g * 6 + b) / 10).toByte()
                    }
                    idx++
                }
            }

            // Compute actual pixel delta & 50/50 blend pass to benchmark CPU interpolation cost
            val prev = prevSampleBytes
            if (prev != null && prev.size == curr.size) {
                var sumDiff = 0L
                val blended = ByteArray(curr.size)
                for (i in curr.indices) {
                    val a = prev[i].toInt() and 0xFF
                    val c = curr[i].toInt() and 0xFF
                    sumDiff += abs(a - c)
                    blended[i] = ((a + c) ushr 1).toByte()
                }
                val avgDiff = sumDiff.toDouble() / curr.size.toDouble()
                lastMotionPct = (avgDiff / 255.0) * 100.0
                if (avgDiff < 0.35) duplicateFrames++
                if (blended.isEmpty()) return
            }
            prevSampleBytes = curr

            val procMs = (System.nanoTime() - procStartNs) / 1_000_000.0
            if (processingLatenciesMs.size < 4000) processingLatenciesMs.add(procMs)

            val nowNs = System.nanoTime()
            if (lastFrameNanos > 0L) {
                val intervalMs = (nowNs - lastFrameNanos) / 1_000_000.0
                if (intervalMs in 1.0..2000.0) {
                    if (frameIntervalsMs.size >= 120) frameIntervalsMs.removeFirst()
                    frameIntervalsMs.addLast(intervalMs)
                    val instFps = (1000.0 / intervalMs).coerceAtMost(240.0)
                    if (fpsTimeline.size >= 60) fpsTimeline.removeFirst()
                    fpsTimeline.addLast(instFps.toFloat())
                }
            }
            lastFrameNanos = nowNs
            frameCount++

            val nowMs = SystemClock.elapsedRealtime()
            if (nowMs - lastPublishMs >= 250L) {
                lastPublishMs = nowMs
                val avgInterval = if (frameIntervalsMs.isNotEmpty()) frameIntervalsMs.average() else 0.0
                val avgFps = if (avgInterval > 0.0) 1000.0 / avgInterval else 0.0
                val instFps = fpsTimeline.lastOrNull()?.toDouble() ?: avgFps
                val avgProc = if (processingLatenciesMs.isNotEmpty()) processingLatenciesMs.average() else 0.0
                val sortedProc = processingLatenciesMs.sorted()
                val p99Proc = if (sortedProc.isNotEmpty()) sortedProc[((sortedProc.size - 1) * 0.99).toInt()] else 0.0

                ProjectionMetricsHub.update(
                    ProjectionTelemetry(
                        active = true,
                        statusMessage = "Capturando em ${captureW}x${captureH} • delta luminância + blend 50/50 CPU.",
                        captureWidth = captureW,
                        captureHeight = captureH,
                        capturedFps = instFps,
                        avgCapturedFps = avgFps,
                        avgProcessingLatencyMs = avgProc,
                        p99ProcessingLatencyMs = p99Proc,
                        avgMotionDiffPercent = lastMotionPct,
                        framesProcessed = frameCount,
                        duplicateFramesDetected = duplicateFrames,
                        durationSec = (nowMs - startElapsedMs) / 1000.0,
                        fpsHistory = fpsTimeline.toList()
                    )
                )
            }
        } catch (_: Throwable) {
            // Avoid crashing foreground service on transient buffer errors
        } finally {
            runCatching { image.close() }
        }
    }

    private fun stopCaptureInternal(status: String) {
        val current = ProjectionMetricsHub.state.value
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        runCatching { imageReader?.close() }
        imageReader = null
        runCatching {
            mediaProjection?.unregisterCallback(projectionCallback)
            mediaProjection?.stop()
        }
        mediaProjection = null
        runCatching { workerThread?.quitSafely() }
        workerThread = null
        workerHandler = null
        prevSampleBytes = null

        ProjectionMetricsHub.update(current.copy(active = false, statusMessage = status))
    }

    override fun onDestroy() {
        stopCaptureInternal("Serviço finalizado.")
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.example.capture.ACTION_START"
        const val ACTION_STOP = "com.example.capture.ACTION_STOP"
        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_DATA_INTENT = "extra_data_intent"
        private const val CHANNEL_ID = "edge_fps_projection_channel"
        private const val NOTIFICATION_ID = 4401
    }
}
