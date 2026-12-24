package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesomeMotion
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.ScreenShare
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.benchmark.BenchmarkLiveMetrics
import com.example.benchmark.BenchmarkLoadPreset
import com.example.benchmark.BenchmarkType
import com.example.benchmark.InterpolationShaderMode
import com.example.capture.ProjectionTelemetry
import com.example.diagnostics.DiagnosticTone
import com.example.ui.components.GlBenchmarkSurface
import com.example.ui.components.MetricTile
import com.example.ui.components.RealtimeLineChart
import com.example.ui.components.SectionHeader
import com.example.ui.components.SpecRow
import com.example.ui.components.StatusPill
import com.example.ui.components.TelemetryCard
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.EmeraldSignal
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VioletExperimental

@Composable
fun InterpolationScreen(
    projectionState: ProjectionTelemetry,
    readAvailableRamMb: () -> Long,
    onRequestProjectionStart: () -> Unit,
    onStopProjection: () -> Unit,
    onSaveProjectionSession: () -> Unit,
    onGpuInterpFinished: (InterpolationShaderMode, BenchmarkLiveMetrics) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedMode by remember { mutableStateOf(InterpolationShaderMode.LINEAR_BLEND) }
    var runningShaderBench by remember { mutableStateOf(false) }
    var shaderMetrics by remember { mutableStateOf(BenchmarkLiveMetrics()) }
    var startRam by remember { mutableStateOf(0L) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Mandatory Honesty Banner
            item {
                TelemetryCard(borderColor = AmberWarning.copy(alpha = 0.55f)) {
                    SectionHeader(
                        title = "Laboratório de Interpolação (Experimental)",
                        subtitle = "Avaliação realista para Mali-G615 MP2 — sem Frame Generation fictício",
                        icon = Icons.Outlined.WarningAmber,
                        accentColor = AmberWarning
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Interpolação visual ≠ aumento de FPS nativo do jogo. Um app externo sem root não injeta quadros no swapchain do Monster Hunter Outlanders. Este módulo mede o custo real em milissegundos (CPU e GPU) para saber se interpolação externa seria viável neste hardware.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            // Part 1: Real GPU Interpolation Cost Shader Bench
            item {
                TelemetryCard(borderColor = if (runningShaderBench) VioletExperimental else MaterialTheme.colorScheme.outline) {
                    SectionHeader(
                        title = "1. Custo Real de Shader GPU (OpenGL ES)",
                        subtitle = "Compara Blend Linear vs SAD Local vs Edge-Aware em 16,67 ms",
                        icon = Icons.Outlined.AutoAwesomeMotion,
                        accentColor = VioletExperimental
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        InterpolationShaderMode.entries.forEach { mode ->
                            FilterChip(
                                selected = selectedMode == mode,
                                enabled = !runningShaderBench,
                                onClick = { selectedMode = mode },
                                label = { Text(mode.label, style = MaterialTheme.typography.labelMedium) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = VioletExperimental.copy(alpha = 0.25f),
                                    selectedLabelColor = VioletExperimental
                                ),
                                modifier = Modifier.testTag("interp_mode_${mode.name.lowercase()}")
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = selectedMode.shortNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    if (runningShaderBench) {
                        GlBenchmarkSurface(
                            benchmarkType = BenchmarkType.INTERPOLATION_BLEND,
                            preset = BenchmarkLoadPreset.LIGHT,
                            interpolationMode = selectedMode,
                            onMetricsUpdate = { m ->
                                shaderMetrics = m.copy(ramStartMb = startRam, ramCurrentMb = readAvailableRamMb())
                            },
                            onCompleted = { m ->
                                val done = m.copy(ramStartMb = startRam, ramCurrentMb = readAvailableRamMb())
                                shaderMetrics = done
                                runningShaderBench = false
                                if (done.error == null) {
                                    onGpuInterpFinished(selectedMode, done)
                                }
                            }
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { shaderMetrics.progress },
                            modifier = Modifier.fillMaxWidth(),
                            color = VioletExperimental
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    Button(
                        onClick = {
                            if (runningShaderBench) {
                                runningShaderBench = false
                            } else {
                                startRam = readAvailableRamMb()
                                shaderMetrics = BenchmarkLiveMetrics(running = true)
                                runningShaderBench = true
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (runningShaderBench) CoralAlert else VioletExperimental,
                            contentColor = ObsidianBackground
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("run_interp_shader_button")
                    ) {
                        Icon(
                            if (runningShaderBench) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (runningShaderBench) "Parar shader" else "Medir custo GPU (${BenchmarkLoadPreset.LIGHT.durationSec}s)")
                    }

                    if (shaderMetrics.framesRendered > 0) {
                        Spacer(modifier = Modifier.height(12.dp))
                        val budgetRatio = (shaderMetrics.avgFrameTimeMs / 16.67).toFloat().coerceIn(0f, 1.5f)
                        val overBudget = shaderMetrics.avgFrameTimeMs > 16.67
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MetricTile(
                                label = "CUSTO MÉDIO",
                                value = "%.2f".format(shaderMetrics.avgFrameTimeMs),
                                unit = "ms/q",
                                accent = if (overBudget) CoralAlert else EmeraldSignal,
                                modifier = Modifier.weight(1f)
                            )
                            MetricTile(
                                label = "P99 LATÊNCIA",
                                value = "%.2f".format(shaderMetrics.p99FrameTimeMs),
                                unit = "ms/q",
                                accent = if (shaderMetrics.p99FrameTimeMs > 16.67) AmberWarning else CyanPrimary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Uso do orçamento de 60 FPS (16,67 ms)", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            StatusPill(
                                label = if (overBudget) "EXCEDE ORÇAMENTO" else "VIÁVEL EM ISOLADO",
                                tone = if (overBudget) DiagnosticTone.BLOCKED else DiagnosticTone.OK
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { budgetRatio.coerceAtMost(1f) },
                            color = if (overBudget) CoralAlert else EmeraldSignal,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (overBudget) {
                                "Gargalo: este passe sozinho levou +${"%.2f".format(shaderMetrics.avgFrameTimeMs - 16.67)} ms acima do orçamento de 60 FPS. Somado ao jogo rodando na Mali-G615 MP2, degradaria a fluidez."
                            } else {
                                "Em execução isolada coube em 16,67 ms (${"%.0f".format(budgetRatio * 100)}%). Porém, ao concorrer com um jogo 3D real, o custo de memória/energia e aquecimento ainda pode derrubar o FPS."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }

            // Part 2: Real User-Authorized MediaProjection Capture Probe
            item {
                TelemetryCard(borderColor = if (projectionState.active) CyanPrimary else MaterialTheme.colorScheme.outline) {
                    SectionHeader(
                        title = "2. Captura Real via MediaProjection",
                        subtitle = "Exige permissão explícita do Android — mede FPS capturado + blend CPU",
                        icon = Icons.Outlined.ScreenShare,
                        accentColor = CyanPrimary,
                        trailing = {
                            StatusPill(
                                label = if (projectionState.active) "CAPTURA ATIVA" else "INATIVO",
                                tone = if (projectionState.active) DiagnosticTone.OK else DiagnosticTone.INFO
                            )
                        }
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = projectionState.statusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (projectionState.lastError != null) CoralAlert else TextSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (!projectionState.active) {
                            Button(
                                onClick = onRequestProjectionStart,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CyanPrimary,
                                    contentColor = ObsidianBackground
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("start_projection_button")
                            ) {
                                Icon(Icons.Outlined.ScreenShare, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Autorizar captura")
                            }
                        } else {
                            Button(
                                onClick = onStopProjection,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CoralAlert,
                                    contentColor = ObsidianBackground
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("stop_projection_button")
                            ) {
                                Icon(Icons.Outlined.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Encerrar captura")
                            }
                        }

                        OutlinedButton(
                            onClick = onSaveProjectionSession,
                            enabled = projectionState.framesProcessed >= 3,
                            modifier = Modifier
                                .weight(0.65f)
                                .height(48.dp)
                                .testTag("save_projection_button")
                        ) {
                            Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Salvar")
                        }
                    }

                    if (projectionState.framesProcessed > 0) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MetricTile(
                                label = "FPS CAPTURADO",
                                value = "%.1f".format(projectionState.avgCapturedFps),
                                unit = "fps",
                                accent = CyanPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            MetricTile(
                                label = "LATÊNCIA BLEND CPU",
                                value = "%.2f".format(projectionState.avgProcessingLatencyMs),
                                unit = "ms/q",
                                accent = if (projectionState.avgProcessingLatencyMs > 8.33) AmberWarning else EmeraldSignal,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        RealtimeLineChart(
                            samples = projectionState.fpsHistory,
                            maxY = 60f,
                            accentColor = CyanPrimary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        SpecRow("Resolução reduzida", "${projectionState.captureWidth} x ${projectionState.captureHeight} px")
                        SpecRow("Quadros / Duplicados", "${projectionState.framesProcessed} / ${projectionState.duplicateFramesDetected}")
                        SpecRow("Diferença média (movimento)", "${"%.2f".format(projectionState.avgMotionDiffPercent)}%")
                        SpecRow("Latência p99 (CPU)", "${"%.2f".format(projectionState.p99ProcessingLatencyMs)} ms")
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}
