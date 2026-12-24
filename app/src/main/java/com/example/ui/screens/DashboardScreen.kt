package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeviceThermostat
import androidx.compose.material.icons.outlined.DeveloperBoard
import androidx.compose.material.icons.outlined.DisplaySettings
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.diagnostics.DiagnosticTone
import com.example.diagnostics.HardwareReport
import com.example.diagnostics.InvestigationItem
import com.example.ui.components.MetricTile
import com.example.ui.components.SectionHeader
import com.example.ui.components.SpecRow
import com.example.ui.components.StatusPill
import com.example.ui.components.TelemetryCard
import com.example.ui.components.thermalTone
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.EmeraldSignal
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.SurfaceLayer2
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VioletExperimental

@Composable
fun DashboardScreen(
    report: HardwareReport?,
    isLoading: Boolean,
    onRefresh: () -> Unit,
    onExportReport: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        if (isLoading && report == null) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularProgressIndicator(color = CyanPrimary)
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Lendo hardware via APIs Android e EGL...",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
            return@Box
        }

        val hw = report ?: return@Box

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Hero Telemetry Banner
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = SurfaceLayer2,
                    border = androidx.compose.foundation.BorderStroke(1.dp, BorderHairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(modifier = Modifier.height(152.dp)) {
                        Image(
                            painter = painterResource(id = R.drawable.img_lab_hero_1798087964500),
                            contentDescription = stringResource(R.string.cd_hero_banner),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(
                                            ObsidianBackground.copy(alpha = 0.94f),
                                            ObsidianBackground.copy(alpha = 0.72f),
                                            Color.Transparent
                                        )
                                    )
                                )
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StatusPill(
                                    label = "MODO LABORATÓRIO • SEM ROOT",
                                    tone = DiagnosticTone.INFO
                                )
                                Row {
                                    IconButton(
                                        onClick = onRefresh,
                                        modifier = Modifier.testTag("refresh_diagnostics_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Refresh,
                                            contentDescription = stringResource(R.string.cd_refresh_diagnostics),
                                            tint = CyanPrimary
                                        )
                                    }
                                    IconButton(
                                        onClick = onExportReport,
                                        modifier = Modifier.testTag("export_report_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Share,
                                            contentDescription = stringResource(R.string.cd_export_report),
                                            tint = TextPrimary
                                        )
                                    }
                                }
                            }
                            Column {
                                Text(
                                    text = stringResource(R.string.brand_wordmark),
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "${hw.manufacturer} ${hw.model} • Android ${hw.androidRelease} (SDK ${hw.sdkInt})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CyanPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // 4 Quick Telemetry KPIs
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MetricTile(
                        label = "TELA ATUAL / MÁX",
                        value = "${"%.0f".format(hw.displayCurrentHz)}",
                        unit = "/ ${"%.0f".format(hw.displayMaxHz)} Hz",
                        accent = if (hw.displayMaxHz >= 90f) EmeraldSignal else AmberWarning,
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = "RAM LIVRE",
                        value = "${"%.1f".format(hw.ramAvailableMb / 1024.0)}",
                        unit = "/ ${"%.1f".format(hw.ramTotalMb / 1024.0)} GB",
                        accent = if (hw.ramLowMemory) AmberWarning else CyanPrimary,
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
                        label = "GPU API",
                        value = if (hw.glCapabilities.supportsEs32) "ES 3.2" else if (hw.glCapabilities.supportsEs30) "ES 3.0" else "ES 2.0",
                        unit = "VK ${hw.vulkanCapabilities.versionFormatted.substringBeforeLast(".")}",
                        accent = VioletExperimental,
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = "TÉRMICO",
                        value = hw.thermal.batteryTempC?.let { "%.1f".format(it) } ?: "N/D",
                        unit = if (hw.thermal.batteryTempC != null) "°C bat" else hw.thermal.statusLabel.substringBefore(" "),
                        accent = when (hw.thermal.severityLevel) {
                            com.example.diagnostics.ThermalSeverity.NOMINAL -> EmeraldSignal
                            com.example.diagnostics.ThermalSeverity.LIGHT -> CyanPrimary
                            com.example.diagnostics.ThermalSeverity.MODERATE -> AmberWarning
                            else -> TextSecondary
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Hardware & SoC Details
            item {
                TelemetryCard {
                    SectionHeader(
                        title = "Processador & Plataforma",
                        subtitle = "Leitura real via Build / Runtime / sysfs",
                        icon = Icons.Outlined.DeveloperBoard,
                        accentColor = CyanPrimary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    SpecRow("Modelo / Código", "${hw.manufacturer} ${hw.model} (${hw.deviceCode})")
                    SpecRow("SoC reportado", "${hw.socManufacturer} ${hw.socModel}")
                    SpecRow("Hardware / Board", "${hw.hardware} / ${hw.board}")
                    SpecRow("ABIs / Núcleos", "${hw.supportedAbis.joinToString(", ")} • ${hw.cpuCores} cores")
                    SpecRow(
                        "Freq. máx CPU",
                        if (hw.cpuMaxFreqMhz.isNotEmpty()) "${hw.cpuMaxFreqMhz.distinct().sortedDescending().joinToString(" / ")} MHz" else "Restrito pelo SELinux"
                    )
                    SpecRow("Android / Patch", "${hw.androidRelease} (SDK ${hw.sdkInt}) • ${hw.securityPatch}")
                    SpecRow("Root (su visível)", if (hw.isRootSuBinaryVisible) "Sim (não exigido)" else "Não (modo padrão)", if (hw.isRootSuBinaryVisible) AmberWarning else EmeraldSignal)
                    SpecRow("Shizuku", if (hw.shizukuInstalled) "Instalado (v${hw.shizukuVersionName ?: "?"})" else "Não detectado", if (hw.shizukuInstalled) EmeraldSignal else TextSecondary)
                }
            }

            // GPU & OpenGL ES + Vulkan Real Probe
            item {
                TelemetryCard {
                    SectionHeader(
                        title = "GPU, OpenGL ES & Vulkan",
                        subtitle = "Extraído de contexto EGL real e PackageManager",
                        icon = Icons.Outlined.Memory,
                        accentColor = VioletExperimental
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    val gl = hw.glCapabilities
                    SpecRow("EGL / Vendor", "${gl.eglVersion} • ${gl.glVendor}")
                    SpecRow("Renderer", gl.glRenderer, CyanPrimary)
                    SpecRow("OpenGL ES", gl.glVersion)
                    SpecRow("GLSL", gl.glslVersion)
                    SpecRow("ES 3.0 / 3.1 / 3.2", "${if (gl.supportsEs30) "Sim" else "Não"} / ${if (gl.supportsEs31) "Sim" else "Não"} / ${if (gl.supportsEs32) "Sim" else "Não"}")
                    SpecRow("Limites textura / VP", "${gl.maxTextureSize} px • ${gl.maxViewportDims}")
                    SpecRow("ASTC / Extensões", "${if (gl.supportsAstc) "Sim" else "Não"} • ${gl.extensionCount} exts")
                    if (gl.probeError != null) {
                        SpecRow("Aviso EGL", gl.probeError, AmberWarning)
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = BorderHairline)
                    val vk = hw.vulkanCapabilities
                    SpecRow("Vulkan Hardware", if (vk.supported) "Suportado (${vk.versionFormatted})" else "Indisponível", if (vk.supported) EmeraldSignal else AmberWarning)
                    SpecRow("Nível / Compute", "${vk.hardwareLevelLabel} • Compute: ${if (vk.supportsCompute) "Sim" else "Não"}")
                    SpecRow("dEQP / libvulkan.so", "${vk.deqpLevel} • ${if (vk.libVulkanPresent) "Presente" else "Não visível"}")
                }
            }

            // Display & Thermal Details
            item {
                TelemetryCard {
                    SectionHeader(
                        title = "Tela & Controle Térmico",
                        subtitle = "Modos nativos do DisplayManager e PowerManager",
                        icon = Icons.Outlined.DisplaySettings,
                        accentColor = EmeraldSignal
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    SpecRow("Resolução / DPI", "${hw.displayWidthPx} x ${hw.displayHeightPx} (${hw.displayDensityDpi} dpi)")
                    SpecRow("Modos suportados", hw.displayModes.joinToString(" • ") { "${"%.0f".format(it.refreshRateHz)} Hz${if (it.isCurrent) "*" else ""}" })
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = BorderHairline)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.DeviceThermostat, contentDescription = null, tint = AmberWarning, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Estado térmico", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                        }
                        StatusPill(label = hw.thermal.statusLabel, tone = thermalTone(hw.thermal.severityLevel))
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    SpecRow(
                        "Thermal Headroom (10s)",
                        hw.thermal.headroom10s?.let { "${"%.2f".format(it)} ${hw.thermal.headroomNote}" } ?: "Indisponível ${hw.thermal.headroomNote}"
                    )
                    SpecRow("Temp. bateria (sensor)", hw.thermal.batteryTempC?.let { "${"%.1f".format(it)} °C" } ?: "Indisponível")
                }
            }

            // Honest Investigation Header
            item {
                TelemetryCard(borderColor = AmberWarning.copy(alpha = 0.45f)) {
                    SectionHeader(
                        title = "Investigação: Monster Hunter Outlanders (60 FPS)",
                        subtitle = "Análise técnica baseada somente em evidências reais deste aparelho",
                        icon = Icons.Outlined.Search,
                        accentColor = AmberWarning
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Aviso técnico: nenhum aplicativo externo sem root comprova ou desbloqueia a configuração interna de 60 FPS do jogo. O objetivo abaixo é isolar gargalos reais de hardware, API gráfica e tela.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            items(hw.investigationItems, key = { it.index }) { item ->
                InvestigationCard(item)
            }

            // Export full technical report button
            item {
                OutlinedButton(
                    onClick = onExportReport,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("export_full_report_bottom_button")
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = stringResource(R.string.action_export_report))
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun InvestigationCard(item: InvestigationItem) {
    TelemetryCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Speed, contentDescription = null, tint = CyanPrimary, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "HIPÓTESE #${item.index}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }
            StatusPill(label = item.statusLabel, tone = item.tone)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(text = item.question, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        Spacer(modifier = Modifier.height(6.dp))
        Text(text = "Evidência: ${item.evidence}", style = MaterialTheme.typography.labelMedium, color = CyanPrimary)
        Spacer(modifier = Modifier.height(6.dp))
        Text(text = item.conclusion, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
    }
}
