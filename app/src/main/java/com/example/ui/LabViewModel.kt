package com.example.ui

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.EdgeFpsLabApp
import com.example.benchmark.BenchmarkLiveMetrics
import com.example.benchmark.BenchmarkLoadPreset
import com.example.benchmark.BenchmarkType
import com.example.benchmark.CpuMemoryBench
import com.example.benchmark.CpuMemoryBenchResult
import com.example.benchmark.InterpolationShaderMode
import com.example.capture.ProjectionCaptureService
import com.example.capture.ProjectionMetricsHub
import com.example.capture.ProjectionTelemetry
import com.example.data.local.TestRecordEntity
import com.example.diagnostics.HardwareDiagnosticsProvider
import com.example.diagnostics.HardwareReport
import com.example.diagnostics.ThermalSnapshot
import com.example.monitor.ChoreographerFpsMonitor
import com.example.monitor.FrameStatsSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class LabViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as EdgeFpsLabApp
    private val repository = app.repository
    val diagnosticsProvider = HardwareDiagnosticsProvider(application)
    val fpsMonitor = ChoreographerFpsMonitor()

    private val _hardwareReport = MutableStateFlow<HardwareReport?>(null)
    val hardwareReport: StateFlow<HardwareReport?> = _hardwareReport.asStateFlow()

    private val _isLoadingHardware = MutableStateFlow(true)
    val isLoadingHardware: StateFlow<Boolean> = _isLoadingHardware.asStateFlow()

    private val _thermalLive = MutableStateFlow(ThermalSnapshot())
    val thermalLive: StateFlow<ThermalSnapshot> = _thermalLive.asStateFlow()

    val fpsState: StateFlow<FrameStatsSnapshot> = fpsMonitor.state
    val projectionState: StateFlow<ProjectionTelemetry> = ProjectionMetricsHub.state

    val historyRecords: StateFlow<List<TestRecordEntity>> = repository.allRecords
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    // CPU & Memory benchmark state
    private val _cpuBenchRunning = MutableStateFlow(false)
    val cpuBenchRunning: StateFlow<Boolean> = _cpuBenchRunning.asStateFlow()

    private val _cpuBenchProgress = MutableStateFlow(0f)
    val cpuBenchProgress: StateFlow<Float> = _cpuBenchProgress.asStateFlow()

    private val _cpuBenchResult = MutableStateFlow<CpuMemoryBenchResult?>(null)
    val cpuBenchResult: StateFlow<CpuMemoryBenchResult?> = _cpuBenchResult.asStateFlow()

    // Transient feedback snackbar / status banner
    private val _statusToast = MutableStateFlow<String?>(null)
    val statusToast: StateFlow<String?> = _statusToast.asStateFlow()

    init {
        refreshDiagnostics()
    }

    fun refreshDiagnostics() {
        viewModelScope.launch {
            _isLoadingHardware.value = true
            val report = diagnosticsProvider.collectReport()
            _hardwareReport.value = report
            _thermalLive.value = report.thermal
            fpsMonitor.setDisplayRefreshHz(report.displayCurrentHz)
            _isLoadingHardware.value = false
        }
    }

    fun refreshThermal() {
        _thermalLive.value = diagnosticsProvider.readThermalSnapshot()
    }

    fun clearStatusToast() {
        _statusToast.value = null
    }

    fun showMessage(msg: String) {
        _statusToast.value = msg
    }

    fun saveFpsMonitorSession(snapshot: FrameStatsSnapshot) {
        if (snapshot.totalFrames < 5) {
            _statusToast.value = "Colete ao menos 5 quadros antes de salvar a sessão."
            return
        }
        val thermal = diagnosticsProvider.readThermalSnapshot()
        _thermalLive.value = thermal
        viewModelScope.launch {
            repository.saveRecord(
                TestRecordEntity(
                    category = "FPS_MONITOR",
                    title = "Monitor Choreographer (App)",
                    preset = "${"%.0f".format(snapshot.displayVsyncTargetHz)} Hz alvo",
                    durationSec = snapshot.sessionDurationSec,
                    avgFps = snapshot.avgFps,
                    minFps = snapshot.minFps,
                    onePercentLowFps = snapshot.onePercentLowFps,
                    avgFrameTimeMs = snapshot.avgFrameTimeMs,
                    p99FrameTimeMs = snapshot.p99FrameTimeMs,
                    frameDrops = snapshot.dropsOver16Ms,
                    thermalStatusLabel = thermal.statusLabel,
                    ramDeltaMb = 0.0,
                    sourceKind = "FPS REAL DA TELA",
                    notes = "Quedas >18ms: ${snapshot.dropsOver16Ms} | >34ms: ${snapshot.dropsOver33Ms} | ${snapshot.totalFrames} quadros."
                )
            )
            _statusToast.value = "Sessão de FPS salva no histórico local."
        }
    }

    fun saveGlBenchmarkResult(
        type: BenchmarkType,
        preset: BenchmarkLoadPreset,
        metrics: BenchmarkLiveMetrics,
        interpolationMode: InterpolationShaderMode? = null
    ) {
        val thermal = diagnosticsProvider.readThermalSnapshot()
        _thermalLive.value = thermal
        val ramDelta = (metrics.ramStartMb - metrics.ramCurrentMb).toDouble()
        val label = if (type == BenchmarkType.INTERPOLATION_BLEND && interpolationMode != null) {
            "Interp. GPU — ${interpolationMode.label}"
        } else {
            type.label
        }
        val note = buildString {
            append("GPU: ${metrics.glRenderer.ifBlank { "Indisponível" }}")
            append(" | ${metrics.framesRendered} quadros")
            if (interpolationMode != null) {
                val budgetDiff = metrics.avgFrameTimeMs - 16.67
                append(if (budgetDiff <= 0) " | Dentro do orçamento 60 FPS" else " | Excede 16.67ms em +${"%.2f".format(budgetDiff)}ms")
            }
        }

        viewModelScope.launch {
            repository.saveRecord(
                TestRecordEntity(
                    category = type.id,
                    title = label,
                    preset = preset.label,
                    durationSec = metrics.elapsedSec,
                    avgFps = metrics.avgFps,
                    minFps = metrics.minFps,
                    onePercentLowFps = metrics.onePercentLowFps,
                    avgFrameTimeMs = metrics.avgFrameTimeMs,
                    p99FrameTimeMs = metrics.p99FrameTimeMs,
                    frameDrops = metrics.frameDrops,
                    thermalStatusLabel = thermal.statusLabel,
                    ramDeltaMb = ramDelta,
                    sourceKind = "RENDER INTERNO GLES 3.0",
                    notes = note
                )
            )
            _statusToast.value = "Resultado salvo: ${"%.1f".format(metrics.avgFps)} FPS médios."
        }
    }

    fun runCpuMemoryBenchmark() {
        if (_cpuBenchRunning.value) return
        _cpuBenchRunning.value = true
        _cpuBenchProgress.value = 0f
        viewModelScope.launch {
            val result = CpuMemoryBench.run(
                iterations = 40,
                readRamMb = { diagnosticsProvider.readAvailableRamMb() },
                readThermalLabel = { diagnosticsProvider.readThermalSnapshot().statusLabel },
                onProgress = { _cpuBenchProgress.value = it }
            )
            _cpuBenchResult.value = result
            _thermalLive.value = diagnosticsProvider.readThermalSnapshot()
            _cpuBenchRunning.value = false

            repository.saveRecord(
                TestRecordEntity(
                    category = "CPU_MEMORY",
                    title = "CPU FP + Cópia de Memória",
                    preset = "40 iterações (4 MB)",
                    durationSec = result.durationSec,
                    avgFps = if (result.avgComputeIterMs > 0) 1000.0 / result.avgComputeIterMs else 0.0,
                    minFps = if (result.p99ComputeIterMs > 0) 1000.0 / result.p99ComputeIterMs else 0.0,
                    onePercentLowFps = if (result.p99ComputeIterMs > 0) 1000.0 / result.p99ComputeIterMs else 0.0,
                    avgFrameTimeMs = result.avgComputeIterMs,
                    p99FrameTimeMs = result.p99ComputeIterMs,
                    frameDrops = 0,
                    thermalStatusLabel = result.thermalStatusAfter,
                    ramDeltaMb = result.ramDeltaMb,
                    sourceKind = "BENCHMARK CPU/MEM",
                    notes = "Banda memória: ${"%.0f".format(result.memoryCopyMbps)} MB/s | ${"%.1f".format(result.estimatedOpsPerSecM)} M-ops/s"
                )
            )
            _statusToast.value = "Teste CPU/Memória concluído e salvo."
        }
    }

    fun saveVulkanProbeRecord() {
        val vk = _hardwareReport.value?.vulkanCapabilities ?: return
        val thermal = diagnosticsProvider.readThermalSnapshot()
        viewModelScope.launch {
            repository.saveRecord(
                TestRecordEntity(
                    category = "VULKAN_PROBE",
                    title = "Sonda Vulkan Hardware",
                    preset = vk.hardwareLevelLabel,
                    durationSec = 0.0,
                    avgFps = 0.0,
                    minFps = 0.0,
                    onePercentLowFps = 0.0,
                    avgFrameTimeMs = 0.0,
                    p99FrameTimeMs = 0.0,
                    frameDrops = 0,
                    thermalStatusLabel = thermal.statusLabel,
                    ramDeltaMb = 0.0,
                    sourceKind = "API PACKAGEMANAGER",
                    notes = "Versão: ${vk.versionFormatted} | Compute: ${vk.supportsCompute} | dEQP: ${vk.deqpLevel} | ${vk.technicalNote}"
                )
            )
            _statusToast.value = "Sonda Vulkan registrada no histórico."
        }
    }

    fun saveProjectionSession() {
        val state = ProjectionMetricsHub.state.value
        if (state.framesProcessed < 3) {
            _statusToast.value = "Nenhuma captura suficiente para salvar."
            return
        }
        val thermal = diagnosticsProvider.readThermalSnapshot()
        viewModelScope.launch {
            repository.saveRecord(
                TestRecordEntity(
                    category = "PROJECTION_CAPTURE",
                    title = "Captura MediaProjection (${state.captureWidth}x${state.captureHeight})",
                    preset = "Blend 50/50 CPU",
                    durationSec = state.durationSec,
                    avgFps = state.avgCapturedFps,
                    minFps = 0.0,
                    onePercentLowFps = 0.0,
                    avgFrameTimeMs = state.avgProcessingLatencyMs,
                    p99FrameTimeMs = state.p99ProcessingLatencyMs,
                    frameDrops = state.duplicateFramesDetected,
                    thermalStatusLabel = thermal.statusLabel,
                    ramDeltaMb = 0.0,
                    sourceKind = "CONTEÚDO CAPTURADO",
                    notes = "Quadros: ${state.framesProcessed} | Duplicados: ${state.duplicateFramesDetected} | Latência blend: ${"%.2f".format(state.avgProcessingLatencyMs)} ms"
                )
            )
            _statusToast.value = "Sessão MediaProjection salva no histórico."
        }
    }

    fun stopProjectionService() {
        val stopIntent = Intent(app, ProjectionCaptureService::class.java).apply {
            action = ProjectionCaptureService.ACTION_STOP
        }
        app.startService(stopIntent)
    }

    fun deleteHistoryRecord(id: Long) {
        viewModelScope.launch {
            repository.deleteRecord(id)
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            repository.clearAll()
            _statusToast.value = "Histórico limpo."
        }
    }

    fun buildFullExportText(): String = buildString {
        val hw = _hardwareReport.value
        if (hw != null) {
            append(hw.toShareableText())
        } else {
            appendLine("=== EDGE FPS LAB — RELATÓRIO ===")
            appendLine("Diagnóstico ainda carregando.")
        }
        val recs = historyRecords.value
        if (recs.isNotEmpty()) {
            appendLine()
            appendLine("--- HISTÓRICO DE TESTES (${recs.size}) ---")
            recs.take(20).forEach { r ->
                appendLine("• [${r.sourceKind}] ${r.title} (${r.preset}) | Méd: ${"%.1f".format(r.avgFps)} FPS | FT: ${"%.2f".format(r.avgFrameTimeMs)} ms | p99: ${"%.2f".format(r.p99FrameTimeMs)} ms | Quedas: ${r.frameDrops}")
                if (r.notes.isNotBlank()) appendLine("  Notas: ${r.notes}")
            }
        }
    }

    override fun onCleared() {
        fpsMonitor.stop()
        fpsMonitor.detachWindow()
        super.onCleared()
    }
}
