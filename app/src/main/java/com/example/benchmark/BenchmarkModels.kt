package com.example.benchmark

enum class BenchmarkType(val id: String, val label: String, val shortDesc: String) {
    GLES_RAYMARCH(
        id = "GLES_RAYMARCH",
        label = "OpenGL ES 3.0 — Shader Raymarch",
        shortDesc = "Estressa ALUs de fragmento com raymarching 3D procedural em tempo real."
    ),
    GLES_OVERDRAW(
        id = "GLES_OVERDRAW",
        label = "OpenGL ES 3.0 — Fillrate & Overdraw",
        shortDesc = "Camadas translúcidas alfa em sobreposição para simular pós-processamento pesado."
    ),
    INTERPOLATION_BLEND(
        id = "INTERPOLATION_GPU",
        label = "GPU — Interpolação Linear vs Borda",
        shortDesc = "Mede o custo real (ms/quadro) de shaders de blend/interpolação entre 2 texturas."
    )
}

enum class BenchmarkLoadPreset(
    val label: String,
    val shaderSteps: Int,
    val overdrawLayers: Int,
    val durationSec: Int
) {
    LIGHT("Leve", 18, 12, 8),
    MEDIUM("Médio", 36, 28, 10),
    HIGH("Intenso", 60, 48, 12),
    STRESS("Stress 60 FPS", 88, 72, 15)
}

enum class InterpolationShaderMode(val code: Int, val label: String, val shortNote: String) {
    LINEAR_BLEND(0, "Blend Linear 50/50", "Média direta entre quadro A e B. Barato, porém gera ghosting visível."),
    GRADIENT_MOTION(1, "Estimativa Local (SAD)", "Amostragem 3x3 por gradiente de luminância para suavizar bordas móveis."),
    EDGE_AWARE_MIX(2, "Edge-Aware + Nitidez", "Combina detecção de borda e filtro de nitidez para simular interpolação avançada.")
}

data class BenchmarkLiveMetrics(
    val running: Boolean = false,
    val progress: Float = 0f,
    val elapsedSec: Double = 0.0,
    val currentFps: Double = 0.0,
    val avgFps: Double = 0.0,
    val minFps: Double = 0.0,
    val onePercentLowFps: Double = 0.0,
    val avgFrameTimeMs: Double = 0.0,
    val p99FrameTimeMs: Double = 0.0,
    val frameDrops: Int = 0,
    val framesRendered: Int = 0,
    val ramStartMb: Long = 0,
    val ramCurrentMb: Long = 0,
    val fpsTimeline: List<Float> = emptyList(),
    val glRenderer: String = "",
    val error: String? = null
)

data class CpuMemoryBenchResult(
    val durationSec: Double,
    val avgComputeIterMs: Double,
    val p99ComputeIterMs: Double,
    val memoryCopyMbps: Double,
    val estimatedOpsPerSecM: Double,
    val ramDeltaMb: Double,
    val thermalStatusAfter: String
)
