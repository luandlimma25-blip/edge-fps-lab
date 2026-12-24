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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.TestRecordEntity
import com.example.diagnostics.DiagnosticTone
import com.example.diagnostics.HardwareReport
import com.example.shizuku.ShizukuCatalog
import com.example.ui.components.SectionHeader
import com.example.ui.components.SpecRow
import com.example.ui.components.StatusPill
import com.example.ui.components.TelemetryCard
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.EmeraldSignal
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.SurfaceLayer2
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VioletExperimental
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ShizukuHistoryScreen(
    report: HardwareReport?,
    records: List<TestRecordEntity>,
    onCopyCommand: (String) -> Unit,
    onOpenShizuku: () -> Unit,
    onDeleteRecord: (Long) -> Unit,
    onClearHistory: () -> Unit,
    onExportAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Shizuku", "Histórico (${records.size})")

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
        ) {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                tabs.forEachIndexed { idx, label ->
                    SegmentedButton(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = tabs.size),
                        modifier = Modifier.testTag("lab_tab_$idx")
                    ) {
                        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            if (selectedTab == 0) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        TelemetryCard(
                            borderColor = if (report?.shizukuInstalled == true) EmeraldSignal.copy(alpha = 0.5f) else AmberWarning.copy(alpha = 0.45f)
                        ) {
                            SectionHeader(
                                title = "Compatibilidade Shizuku",
                                subtitle = "Diagnóstico sem root — comandos somente leitura",
                                icon = Icons.Outlined.AdminPanelSettings,
                                accentColor = if (report?.shizukuInstalled == true) EmeraldSignal else AmberWarning
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            StatusPill(
                                label = if (report?.shizukuInstalled == true) "SHIZUKU DETECTADO" else "SHIZUKU NÃO DETECTADO",
                                tone = if (report?.shizukuInstalled == true) DiagnosticTone.OK else DiagnosticTone.WARNING
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            SpecRow("Pacote", "moe.shizuku.privileged.api")
                            SpecRow("Versão instalada", report?.shizukuVersionName ?: "Não detectado")
                            SpecRow("Acesso root (su)", if (report?.isRootSuBinaryVisible == true) "Visível (não usado)" else "Ausente (sem root)")
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "O Shizuku permite executar consultas ADB de diagnóstico (sem root) quando autorizado pelo usuário. Este aplicativo não embute o SDK privilegiado nem altera configurações protegidas silenciosamente — use os comandos abaixo para auditar com segurança.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            if (report?.shizukuInstalled == true) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Button(
                                    onClick = onOpenShizuku,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = EmeraldSignal,
                                        contentColor = ObsidianBackground
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("open_shizuku_button")
                                ) {
                                    Icon(Icons.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Abrir Shizuku")
                                }
                            }
                        }
                    }

                    item {
                        SectionHeader(
                            title = "Comandos ADB / Shizuku (Somente Leitura)",
                            subtitle = "Toque em copiar para colar no terminal Shizuku / ADB",
                            icon = Icons.Outlined.ContentCopy,
                            accentColor = CyanPrimary
                        )
                    }

                    items(ShizukuCatalog.safeReadOnlyCommands, key = { it.title }) { cmd ->
                        TelemetryCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(cmd.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(cmd.purpose, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                }
                                IconButton(
                                    onClick = { onCopyCommand(cmd.command) },
                                    modifier = Modifier.testTag("copy_cmd_${cmd.title.hashCode()}")
                                ) {
                                    Icon(
                                        Icons.Outlined.ContentCopy,
                                        contentDescription = stringResource(R.string.cd_copy_command),
                                        tint = CyanPrimary
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = SurfaceLayer2,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = cmd.command,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = CyanPrimary,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }

                    item {
                        TelemetryCard(borderColor = CoralAlert.copy(alpha = 0.4f)) {
                            SectionHeader(
                                title = "Limites de Segurança Respeitados",
                                icon = Icons.Outlined.Security,
                                accentColor = CoralAlert
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            ShizukuCatalog.prohibitedPractices.forEach { rule ->
                                Text(
                                    text = "• $rule",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    modifier = Modifier.padding(vertical = 3.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                }
            } else {
                HistoryListContent(
                    records = records,
                    onDeleteRecord = onDeleteRecord,
                    onClearHistory = onClearHistory,
                    onExportAll = onExportAll
                )
            }
        }
    }
}

@Composable
private fun HistoryListContent(
    records: List<TestRecordEntity>,
    onDeleteRecord: (Long) -> Unit,
    onClearHistory: () -> Unit,
    onExportAll: () -> Unit
) {
    val formatter = remember { SimpleDateFormat("dd/MM HH:mm:ss", Locale.getDefault()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (records.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onExportAll,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("export_history_button")
                    ) {
                        Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Exportar tudo")
                    }
                    OutlinedButton(
                        onClick = onClearHistory,
                        modifier = Modifier
                            .weight(0.75f)
                            .height(48.dp)
                            .testTag("clear_history_button")
                    ) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = CoralAlert, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Limpar", color = CoralAlert)
                    }
                }
            }
        }

        if (records.isEmpty()) {
            item {
                TelemetryCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Outlined.History,
                            contentDescription = null,
                            tint = TextMuted,
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Nenhum resultado salvo ainda",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Execute uma sessão no módulo FPS, um benchmark OpenGL ES / CPU ou um teste de interpolação para registrar aqui.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        } else {
            items(records, key = { it.id }) { rec ->
                TelemetryCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPill(
                            label = rec.sourceKind,
                            tone = when (rec.category) {
                                "FPS_MONITOR" -> DiagnosticTone.OK
                                "INTERPOLATION_GPU", "VULKAN_PROBE" -> DiagnosticTone.EXPERIMENTAL
                                "PROJECTION_CAPTURE" -> DiagnosticTone.INFO
                                else -> DiagnosticTone.WARNING
                            }
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = formatter.format(Date(rec.timestampMs)),
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                            IconButton(
                                onClick = { onDeleteRecord(rec.id) },
                                modifier = Modifier.testTag("delete_record_${rec.id}")
                            ) {
                                Icon(
                                    Icons.Outlined.DeleteOutline,
                                    contentDescription = stringResource(R.string.cd_delete_record),
                                    tint = TextMuted,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(rec.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Text("Preset: ${rec.preset} • ${rec.thermalStatusLabel}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    Spacer(modifier = Modifier.height(6.dp))
                    if (rec.category != "VULKAN_PROBE") {
                        SpecRow(
                            "FPS méd / 1% Low",
                            "${"%.1f".format(rec.avgFps)} / ${"%.1f".format(rec.onePercentLowFps)} fps",
                            if (rec.avgFps >= 55) EmeraldSignal else CyanPrimary
                        )
                        SpecRow(
                            "FrameTime méd / p99",
                            "${"%.2f".format(rec.avgFrameTimeMs)} / ${"%.2f".format(rec.p99FrameTimeMs)} ms",
                            VioletExperimental
                        )
                        SpecRow("Quedas / Duração", "${rec.frameDrops} • ${"%.1f".format(rec.durationSec)} s")
                    }
                    if (rec.notes.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(rec.notes, style = MaterialTheme.typography.bodySmall, color = TextMuted)
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}
