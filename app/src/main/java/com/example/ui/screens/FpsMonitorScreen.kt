package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.diagnostics.DiagnosticTone
import com.example.diagnostics.ThermalSnapshot
import com.example.monitor.FrameStatsSnapshot
import com.example.ui.components.FrameTimeBarsChart
import com.example.ui.components.MetricTile
import com.example.ui.components.RealtimeLineChart
import com.example.ui.components.SectionHeader
import com.example.ui.components.SpecRow
import com.example.ui.components.StatusPill
import com.example.ui.components.TelemetryCard
import com.example.ui.components.thermalTone
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.EmeraldSignal
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VioletExperimental

@Composable
fun FpsMonitorScreen(
    stats: FrameStatsSnapshot,
    thermal: ThermalSnapshot,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onSave: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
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
            // Honest source badge card
            item {
                TelemetryCard(borderColor = CyanPrimary.copy(alpha = 0.45f)) {
                    SectionHeader(
                        title = "Monitor de FPS em Tempo Real",
                        subtitle = "Fonte real: Choreographer + Window.FrameMetrics",
                        icon = Icons.Outlined.Speed,
                        accentColor = CyanPrimary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatusPill(label = "FPS REAL DA TELA", tone = DiagnosticTone.OK)
                        StatusPill(label = thermal.statusLabel.substringBefore(" "), tone = thermalTone(thermal.severityLevel))
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Transparência técnica: sem root ou depuração ADB/Shizuku privilegiada, o Android bloqueia a leitura direta do swapchain de outros aplicativos. Aqui medimos o pacing real da janela atual (Choreographer) — para FPS de conteúdo capturado, use o Módulo D (MediaProjection).",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            // Primary FPS Metrics
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MetricTile(
                        label = "FPS ATUAL",
                        value = if (stats.currentFps > 0) "%.1f".format(stats.currentFps) else "--",
                        unit = "fps",
                        accent = when {
                            stats.currentFps >= 58 -> EmeraldSignal
                            stats.currentFps >= 40 -> AmberWarning
                            stats.currentFps > 0 -> CoralAlert
                            else -> CyanPrimary
                        },
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = "FPS MÉDIO",
                        value = if (stats.avgFps > 0) "%.1f".format(stats.avgFps) else "--",
                        unit = "fps",
                        accent = CyanPrimary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MetricTile(
                        label = "1% LOW (P99)",
                        value = if (stats.onePercentLowFps > 0) "%.1f".format(stats.onePercentLowFps) else "--",
                        unit = "fps",
                        accent = VioletExperimental,
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = "QUEDAS (>18 ms)",
                        value = "${stats.dropsOver16Ms}",
                        unit = ">34ms: ${stats.dropsOver33Ms}",
                        accent = if (stats.dropsOver16Ms > 0) AmberWarning else EmeraldSignal,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Controls
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!stats.isRunning) {
                        Button(
                            onClick = onStart,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyanPrimary,
                                contentColor = ObsidianBackground
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("fps_monitor_start_button")
                        ) {
                            Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Iniciar gravação")
                        }
                    } else {
                        Button(
                            onClick = onStop,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CoralAlert,
                                contentColor = ObsidianBackground
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("fps_monitor_stop_button")
                        ) {
                            Icon(Icons.Outlined.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Parar")
                        }
                    }
                    OutlinedButton(
                        onClick = onSave,
                        enabled = stats.totalFrames >= 5,
                        modifier = Modifier
                            .weight(0.75f)
                            .height(48.dp)
                            .testTag("fps_monitor_save_button")
                    ) {
                        Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Salvar")
                    }
                }
            }

            // FPS Line Chart
            item {
                TelemetryCard {
                    SectionHeader(
                        title = "Estabilidade de FPS (Linha verde = 60 FPS)",
                        subtitle = "${stats.totalFrames} quadros coletados • ${"%.1f".format(stats.sessionDurationSec)} s",
                        icon = Icons.Outlined.Timeline,
                        accentColor = EmeraldSignal
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    RealtimeLineChart(
                        samples = stats.fpsHistory,
                        maxY = stats.displayVsyncTargetHz.coerceAtLeast(60f),
                        accentColor = CyanPrimary
                    )
                }
            }

            // FrameTime Histogram
            item {
                TelemetryCard {
                    SectionHeader(
                        title = "Frame Time (ms) — Alvo 60 FPS = 16,67 ms",
                        subtitle = "Ciano ≤18 ms • Âmbar >18 ms • Vermelho >33,3 ms",
                        icon = Icons.Outlined.Timeline,
                        accentColor = AmberWarning
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    FrameTimeBarsChart(frameTimesMs = stats.frameTimeHistoryMs)
                    Spacer(modifier = Modifier.height(10.dp))
                    SpecRow("FrameTime médio", if (stats.avgFrameTimeMs > 0) "${"%.2f".format(stats.avgFrameTimeMs)} ms" else "--")
                    SpecRow("FrameTime p99", if (stats.p99FrameTimeMs > 0) "${"%.2f".format(stats.p99FrameTimeMs)} ms" else "--")
                    SpecRow("UI Draw / Sync / GPU", "${stats.uiThreadMs?.let { "%.2f".format(it) } ?: "N/D"} / ${stats.syncMs?.let { "%.2f".format(it) } ?: "N/D"} / ${stats.gpuDrawMs?.let { "%.2f".format(it) } ?: "N/D"} ms")
                    SpecRow("Taxa VSync alvo", "${"%.1f".format(stats.displayVsyncTargetHz)} Hz")
                    if (stats.totalFrames > 0 && !stats.isRunning) {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = onClear,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("fps_monitor_clear_button")
                        ) {
                            Text("Limpar amostras")
                        }
                    }
                }
            }

            // Source legend
            item {
                TelemetryCard {
                    SectionHeader(
                        title = "Diferenciação de Fontes de FPS",
                        icon = Icons.Outlined.Info,
                        accentColor = VioletExperimental
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    SpecRow("FPS real da tela", "Medido aqui via Choreographer/FrameMetrics (VSync real da superfície).", EmeraldSignal)
                    SpecRow("FPS estimado (carga)", "Medido nos benchmarks internos OpenGL ES 3.0 do Módulo C.", CyanPrimary)
                    SpecRow("FPS conteúdo capturado", "Medido via ImageReader no Módulo D com consentimento MediaProjection.", VioletExperimental)
                    SpecRow("FPS interno do jogo", "Inacessível diretamente sem root/SurfaceFlinger/perfetto privilegiado.", AmberWarning)
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}
