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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Whatshot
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
import com.example.benchmark.CpuMemoryBenchResult
import com.example.diagnostics.DiagnosticTone
import com.example.diagnostics.ThermalSnapshot
import com.example.diagnostics.VulkanCapabilities
import com.example.ui.components.GlBenchmarkSurface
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
fun BenchmarksScreen(
    vulkanCapabilities: VulkanCapabilities?,
    thermal: ThermalSnapshot,
    cpuBenchRunning: Boolean,
    cpuBenchProgress: Float,
    cpuBenchResult: CpuMemoryBenchResult?,
    readAvailableRamMb: () -> Long,
    onRefreshThermal: () -> Unit,
    onGlBenchmarkFinished: (BenchmarkType, BenchmarkLoadPreset, BenchmarkLiveMetrics) -> Unit,
    onRunCpuBench: () -> Unit,
    onSaveVulkanProbe: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedType by remember { mutableStateOf(BenchmarkType.GLES_RAYMARCH) }
    var selectedPreset by remember { mutableStateOf(BenchmarkLoadPreset.MEDIUM) }
    var glRunning by remember { mutableStateOf(false) }
    var liveMetrics by remember { mutableStateOf(BenchmarkLiveMetrics()) }
    var startRamMb by remember { mutableStateOf(0L) }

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
            // Header Card
            item {
                TelemetryCard {
                    SectionHeader(
                        title = "Testes Gráficos Reais (OpenGL ES & Vulkan)",
                        subtitle = "Executados isoladamente dentro do app sem tocar em arquivos de jogos",
                        icon = Icons.Outlined.Whatshot,
                        accentColor = CyanPrimary,
                        trailing = {
                            StatusPill(
                                label = thermal.statusLabel.substringBefore(" "),
                                tone = thermalTone(thermal.severityLevel)
                            )
                        }
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Selecione a carga gráfica:",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(BenchmarkType.GLES_RAYMARCH, BenchmarkType.GLES_OVERDRAW).forEach { type ->
                            FilterChip(
                                selected = selectedType == type,
                                enabled = !glRunning,
                                onClick = { selectedType = type },
                                label = {
                                    Text(
                                        text = if (type == BenchmarkType.GLES_RAYMARCH) "Raymarch GLES" else "Overdraw/Fillrate",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CyanPrimary.copy(alpha = 0.2f),
                                    selectedLabelColor = CyanPrimary
                                ),
                                modifier = Modifier.testTag("bench_type_${type.id.lowercase()}")
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BenchmarkLoadPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = selectedPreset == preset,
                                enabled = !glRunning,
                                onClick = { selectedPreset = preset },
                                label = {
                                    Text(
                                        text = "${preset.label} (${preset.durationSec}s)",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = VioletExperimental.copy(alpha = 0.24f),
                                    selectedLabelColor = VioletExperimental
                                ),
                                modifier = Modifier.testTag("bench_preset_${preset.name.lowercase()}")
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = selectedType.shortDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            // Live OpenGL ES Surface & Progress
            item {
                TelemetryCard(borderColor = if (glRunning) CyanPrimary else MaterialTheme.colorScheme.outline) {
                    if (glRunning) {
                        GlBenchmarkSurface(
                            benchmarkType = selectedType,
                            preset = selectedPreset,
                            onMetricsUpdate = { m ->
                                liveMetrics = m.copy(
                                    ramStartMb = startRamMb,
                                    ramCurrentMb = readAvailableRamMb()
                                )
                            },
                            onCompleted = { m ->
                                val enriched = m.copy(
                                    ramStartMb = startRamMb,
                                    ramCurrentMb = readAvailableRamMb()
                                )
                                liveMetrics = enriched
                                glRunning = false
                                onRefreshThermal()
                                if (enriched.error == null) {
                                    onGlBenchmarkFinished(selectedType, selectedPreset, enriched)
                                }
                            }
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { liveMetrics.progress },
                            modifier = Modifier.fillMaxWidth(),
                            color = CyanPrimary
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (!glRunning) {
                            Button(
                                onClick = {
                                    startRamMb = readAvailableRamMb()
                                    liveMetrics = BenchmarkLiveMetrics(running = true, ramStartMb = startRamMb, ramCurrentMb = startRamMb)
                                    glRunning = true
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CyanPrimary,
                                    contentColor = ObsidianBackground
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("start_gl_benchmark_button")
                            ) {
                                Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Executar teste OpenGL ES (${selectedPreset.durationSec}s)")
                            }
                        } else {
                            Button(
                                onClick = {
                                    glRunning = false
                                    onRefreshThermal()
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CoralAlert,
                                    contentColor = ObsidianBackground
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("stop_gl_benchmark_button")
                            ) {
                                Icon(Icons.Outlined.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Interromper teste")
                            }
                        }
                    }

                    if (liveMetrics.error != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Erro OpenGL: ${liveMetrics.error}",
                            style = MaterialTheme.typography.bodySmall,
                            color = CoralAlert
                        )
                    }

                    if (liveMetrics.framesRendered > 0) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MetricTile(
                                label = "FPS MÉDIO",
                                value = "%.1f".format(liveMetrics.avgFps),
                                unit = "fps",
                                accent = if (liveMetrics.avgFps >= 55) EmeraldSignal else AmberWarning,
                                modifier = Modifier.weight(1f)
                            )
                            MetricTile(
                                label = "1% LOW",
                                value = "%.1f".format(liveMetrics.onePercentLowFps),
                                unit = "fps",
                                accent = VioletExperimental,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        RealtimeLineChart(
                            samples = liveMetrics.fpsTimeline,
                            maxY = 65f,
                            accentColor = EmeraldSignal
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        SpecRow("Renderer real", liveMetrics.glRenderer.ifBlank { "Indisponível" }, CyanPrimary)
                        SpecRow("FrameTime méd / p99", "${"%.2f".format(liveMetrics.avgFrameTimeMs)} / ${"%.2f".format(liveMetrics.p99FrameTimeMs)} ms")
                        SpecRow("Quedas (>18 ms) / Quadros", "${liveMetrics.frameDrops} / ${liveMetrics.framesRendered}")
                        val deltaMb = liveMetrics.ramStartMb - liveMetrics.ramCurrentMb
                        SpecRow("Delta RAM disponível", "${if (deltaMb >= 0) "+" else ""}$deltaMb MB usados")
                    }
                }
            }

            // CPU + Memory Bandwidth Test
            item {
                TelemetryCard {
                    SectionHeader(
                        title = "CPU + Largura de Banda de Memória",
                        subtitle = "40 iterações de cópia de 8 MB + matemática ponto flutuante",
                        icon = Icons.Outlined.Bolt,
                        accentColor = EmeraldSignal
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    if (cpuBenchRunning) {
                        LinearProgressIndicator(
                            progress = { cpuBenchProgress },
                            modifier = Modifier.fillMaxWidth(),
                            color = EmeraldSignal
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    Button(
                        onClick = onRunCpuBench,
                        enabled = !cpuBenchRunning,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldSignal,
                            contentColor = ObsidianBackground
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("run_cpu_bench_button")
                    ) {
                        Icon(Icons.Outlined.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (cpuBenchRunning) "Executando... ${(cpuBenchProgress * 100).toInt()}%" else "Executar teste CPU & Memória")
                    }

                    cpuBenchResult?.let { res ->
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MetricTile(
                                label = "BANDA MEMÓRIA",
                                value = "%.0f".format(res.memoryCopyMbps),
                                unit = "MB/s",
                                accent = EmeraldSignal,
                                modifier = Modifier.weight(1f)
                            )
                            MetricTile(
                                label = "TEMPO/ITER",
                                value = "%.1f".format(res.avgComputeIterMs),
                                unit = "ms",
                                accent = CyanPrimary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        SpecRow("p99 iteração", "${"%.2f".format(res.p99ComputeIterMs)} ms")
                        SpecRow("Vazão estimada FP", "${"%.1f".format(res.estimatedOpsPerSecM)} M-ops/s")
                        SpecRow("Duração / Térmico", "${"%.2f".format(res.durationSec)} s • ${res.thermalStatusAfter}")
                    }
                }
            }

            // Vulkan Capability Probe
            item {
                TelemetryCard(borderColor = VioletExperimental.copy(alpha = 0.45f)) {
                    SectionHeader(
                        title = "Sonda Vulkan (API Nativa)",
                        subtitle = "Inspeção real de recursos do driver via PackageManager",
                        icon = Icons.Outlined.Memory,
                        accentColor = VioletExperimental
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    if (vulkanCapabilities != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatusPill(
                                label = if (vulkanCapabilities.supported) "VULKAN ${vulkanCapabilities.versionFormatted}" else "INDISPONÍVEL",
                                tone = if (vulkanCapabilities.supported) DiagnosticTone.OK else DiagnosticTone.BLOCKED
                            )
                            if (vulkanCapabilities.supportsCompute) {
                                StatusPill(label = "COMPUTE", tone = DiagnosticTone.EXPERIMENTAL)
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        SpecRow("Nível Hardware", vulkanCapabilities.hardwareLevelLabel)
                        SpecRow("dEQP Level", vulkanCapabilities.deqpLevel)
                        SpecRow("libvulkan.so", if (vulkanCapabilities.libVulkanPresent) "Detectado no sistema" else "Não visível pelo sandbox")
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "${vulkanCapabilities.technicalNote} Nota: um pipeline compute Vulkan C++ (shaders SPIR-V) requer compilação NDK (.so) separada; este APK mantém execução 100% Kotlin/GLES portátil e registra o perfil real Vulkan do dispositivo.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = onSaveVulkanProbe,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("save_vulkan_probe_button")
                        ) {
                            Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Registrar sonda Vulkan no histórico")
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}
