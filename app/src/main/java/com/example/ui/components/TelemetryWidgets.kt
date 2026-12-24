package com.example.ui.components

import android.opengl.GLSurfaceView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.benchmark.BenchmarkLoadPreset
import com.example.benchmark.BenchmarkLiveMetrics
import com.example.benchmark.BenchmarkType
import com.example.benchmark.InterpolationShaderMode
import com.example.benchmark.LabGlRenderer
import com.example.diagnostics.DiagnosticTone
import com.example.diagnostics.ThermalSeverity
import com.example.ui.theme.AmberMuted
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.CoralMuted
import com.example.ui.theme.CyanMuted
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.EmeraldMuted
import com.example.ui.theme.EmeraldSignal
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SurfaceLayer1
import com.example.ui.theme.SurfaceLayer2
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VioletExperimental
import com.example.ui.theme.VioletMuted
import kotlin.math.max

@Composable
fun TelemetryCard(
    modifier: Modifier = Modifier,
    borderColor: Color = BorderHairline,
    backgroundColor: Color = SurfaceLayer1,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = backgroundColor,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            content = content
        )
    }
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    accentColor: Color = CyanPrimary,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(accentColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
            }
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        if (trailing != null) trailing()
    }
}

@Composable
fun StatusPill(
    label: String,
    tone: DiagnosticTone,
    modifier: Modifier = Modifier
) {
    val (bg, fg) = when (tone) {
        DiagnosticTone.OK -> EmeraldMuted to EmeraldSignal
        DiagnosticTone.INFO -> CyanMuted to CyanPrimary
        DiagnosticTone.WARNING -> AmberMuted to AmberWarning
        DiagnosticTone.BLOCKED -> CoralMuted to CoralAlert
        DiagnosticTone.EXPERIMENTAL -> VioletMuted to VioletExperimental
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(fg)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

fun thermalTone(severity: ThermalSeverity): DiagnosticTone = when (severity) {
    ThermalSeverity.NOMINAL -> DiagnosticTone.OK
    ThermalSeverity.LIGHT -> DiagnosticTone.INFO
    ThermalSeverity.MODERATE -> DiagnosticTone.WARNING
    ThermalSeverity.SEVERE, ThermalSeverity.CRITICAL -> DiagnosticTone.BLOCKED
    ThermalSeverity.UNKNOWN -> DiagnosticTone.INFO
}

@Composable
fun MetricTile(
    label: String,
    value: String,
    unit: String? = null,
    accent: Color = CyanPrimary,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = SurfaceLayer2,
        border = BorderStroke(1.dp, BorderHairline)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = value,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleLarge,
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!unit.isNullOrBlank()) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = unit,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        modifier = Modifier.padding(bottom = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun SpecRow(label: String, value: String, valueColor: Color = TextPrimary) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted,
            modifier = Modifier.weight(0.42f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = valueColor,
            modifier = Modifier.weight(0.58f)
        )
    }
}

@Composable
fun RealtimeLineChart(
    samples: List<Float>,
    maxY: Float = 120f,
    accentColor: Color = CyanPrimary,
    referenceLine60: Boolean = true,
    emptyLabel: String = "Inicie o monitoramento ou teste para plotar dados reais.",
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(140.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(SurfaceLayer2)
            .padding(10.dp),
        contentAlignment = Alignment.Center
    ) {
        if (samples.size < 2) {
            Text(
                text = emptyLabel,
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )
            return@Box
        }

        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val effectiveMax = max(maxY, (samples.maxOrNull() ?: 60f) * 1.15f)

            // Subtle horizontal grid lines
            listOf(0.25f, 0.5f, 0.75f).forEach { frac ->
                val y = h * frac
                drawLine(
                    color = BorderHairline.copy(alpha = 0.65f),
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            if (referenceLine60 && effectiveMax >= 60f) {
                val y60 = h - (60f / effectiveMax) * h
                drawLine(
                    color = EmeraldSignal.copy(alpha = 0.55f),
                    start = Offset(0f, y60),
                    end = Offset(w, y60),
                    strokeWidth = 1.2.dp.toPx()
                )
            }

            val stepX = w / (samples.size - 1).coerceAtLeast(1)
            val linePath = Path()
            val fillPath = Path()

            samples.forEachIndexed { idx, value ->
                val x = idx * stepX
                val normalized = (value / effectiveMax).coerceIn(0f, 1f)
                val y = h - normalized * h
                if (idx == 0) {
                    linePath.moveTo(x, y)
                    fillPath.moveTo(x, h)
                    fillPath.lineTo(x, y)
                } else {
                    linePath.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
                if (idx == samples.lastIndex) {
                    fillPath.lineTo(x, h)
                    fillPath.close()
                }
            }

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(accentColor.copy(alpha = 0.30f), Color.Transparent)
                )
            )
            drawPath(
                path = linePath,
                color = accentColor,
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }
}

@Composable
fun FrameTimeBarsChart(
    frameTimesMs: List<Float>,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(92.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(SurfaceLayer2)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        if (frameTimesMs.isEmpty()) {
            Text(
                text = "Sem amostras de frametime (ms) ainda.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )
            return@Box
        }
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val maxMs = max(36f, frameTimesMs.maxOrNull() ?: 36f)
            val barWidth = (w / frameTimesMs.size.coerceAtLeast(1)) * 0.72f
            val step = w / frameTimesMs.size.coerceAtLeast(1)

            // 16.67ms threshold line
            val y16 = h - (16.67f / maxMs).coerceIn(0f, 1f) * h
            drawLine(
                color = EmeraldSignal.copy(alpha = 0.55f),
                start = Offset(0f, y16),
                end = Offset(w, y16),
                strokeWidth = 1.dp.toPx()
            )

            frameTimesMs.forEachIndexed { i, ms ->
                val ratio = (ms / maxMs).coerceIn(0.05f, 1f)
                val barH = h * ratio
                val color = when {
                    ms > 33.3f -> CoralAlert
                    ms > 18.0f -> AmberWarning
                    else -> CyanPrimary
                }
                drawRect(
                    color = color,
                    topLeft = Offset(i * step, h - barH),
                    size = Size(barWidth.coerceAtLeast(1.5f), barH)
                )
            }
        }
    }
}

@Composable
fun GlBenchmarkSurface(
    benchmarkType: BenchmarkType,
    preset: BenchmarkLoadPreset,
    interpolationMode: InterpolationShaderMode = InterpolationShaderMode.LINEAR_BLEND,
    onMetricsUpdate: (BenchmarkLiveMetrics) -> Unit,
    onCompleted: (BenchmarkLiveMetrics) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val glView = androidx.compose.runtime.remember(benchmarkType, preset, interpolationMode) {
        GLSurfaceView(context).apply {
            setEGLContextClientVersion(2) // Safe across ES 2.0/3.0/3.2 devices; shaders use GLSL ES 1.00 compatible core
            preserveEGLContextOnPause = false
            setRenderer(
                LabGlRenderer(
                    benchmarkType = benchmarkType,
                    preset = preset,
                    interpolationMode = interpolationMode,
                    onMetricsUpdate = { metrics -> post { onMetricsUpdate(metrics) } },
                    onCompleted = { metrics -> post { onCompleted(metrics) } }
                )
            )
            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
        }
    }

    DisposableEffect(lifecycleOwner, glView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> glView.onResume()
                Lifecycle.Event.ON_PAUSE -> glView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching { glView.onPause() }
        }
    }

    AndroidView(
        factory = { glView },
        modifier = modifier
            .fillMaxWidth()
            .height(210.dp)
            .clip(RoundedCornerShape(14.dp))
    )
}
