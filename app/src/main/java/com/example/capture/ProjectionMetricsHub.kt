package com.example.capture

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ProjectionTelemetry(
    val active: Boolean = false,
    val statusMessage: String = "Inativo — requer autorização explícita via MediaProjection.",
    val captureWidth: Int = 0,
    val captureHeight: Int = 0,
    val capturedFps: Double = 0.0,
    val avgCapturedFps: Double = 0.0,
    val avgProcessingLatencyMs: Double = 0.0,
    val p99ProcessingLatencyMs: Double = 0.0,
    val avgMotionDiffPercent: Double = 0.0,
    val framesProcessed: Int = 0,
    val duplicateFramesDetected: Int = 0,
    val durationSec: Double = 0.0,
    val fpsHistory: List<Float> = emptyList(),
    val lastError: String? = null
)

/**
 * In-process telemetry hub connecting ProjectionCaptureService to the Compose UI.
 */
object ProjectionMetricsHub {
    private val _state = MutableStateFlow(ProjectionTelemetry())
    val state: StateFlow<ProjectionTelemetry> = _state.asStateFlow()

    fun update(telemetry: ProjectionTelemetry) {
        _state.value = telemetry
    }

    fun reset(statusMessage: String = "Inativo — requer autorização explícita via MediaProjection.") {
        _state.value = ProjectionTelemetry(active = false, statusMessage = statusMessage)
    }
}
