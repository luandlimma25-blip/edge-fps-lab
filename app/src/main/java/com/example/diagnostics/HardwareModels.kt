package com.example.diagnostics

data class GlCapabilities(
    val eglVersion: String = "Indisponível",
    val glVendor: String = "Indisponível",
    val glRenderer: String = "Indisponível",
    val glVersion: String = "Indisponível",
    val glslVersion: String = "Indisponível",
    val maxTextureSize: Int = 0,
    val maxViewportDims: String = "Indisponível",
    val maxRenderbufferSize: Int = 0,
    val maxTextureImageUnits: Int = 0,
    val supportsEs30: Boolean = false,
    val supportsEs31: Boolean = false,
    val supportsEs32: Boolean = false,
    val supportsAstc: Boolean = false,
    val supportsHalfFloatColorBuffer: Boolean = false,
    val supportsDebugOutput: Boolean = false,
    val extensionCount: Int = 0,
    val probeError: String? = null
)

data class VulkanCapabilities(
    val supported: Boolean = false,
    val hardwareLevel: Int = -1,
    val hardwareLevelLabel: String = "Não suportado",
    val versionRaw: Int = 0,
    val versionFormatted: String = "Indisponível",
    val supportsCompute: Boolean = false,
    val deqpLevel: String = "N/D",
    val libVulkanPresent: Boolean = false,
    val technicalNote: String = ""
)

data class DisplayModeSummary(
    val modeId: Int,
    val width: Int,
    val height: Int,
    val refreshRateHz: Float,
    val isCurrent: Boolean
)

data class ThermalSnapshot(
    val statusCode: Int = -1,
    val statusLabel: String = "Indisponível",
    val severityLevel: ThermalSeverity = ThermalSeverity.UNKNOWN,
    val headroom10s: Float? = null,
    val headroomNote: String = "",
    val batteryTempC: Float? = null
)

enum class ThermalSeverity {
    UNKNOWN, NOMINAL, LIGHT, MODERATE, SEVERE, CRITICAL
}

data class InvestigationItem(
    val index: Int,
    val question: String,
    val statusLabel: String,
    val tone: DiagnosticTone,
    val evidence: String,
    val conclusion: String
)

enum class DiagnosticTone {
    OK, INFO, WARNING, BLOCKED, EXPERIMENTAL
}

data class HardwareReport(
    val timestampMs: Long = System.currentTimeMillis(),
    val manufacturer: String = "Desconhecido",
    val model: String = "Desconhecido",
    val deviceCode: String = "Desconhecido",
    val brand: String = "Desconhecido",
    val hardware: String = "Desconhecido",
    val socModel: String = "Indisponível",
    val socManufacturer: String = "Indisponível",
    val board: String = "Desconhecido",
    val androidRelease: String = "Desconhecido",
    val sdkInt: Int = 0,
    val securityPatch: String = "Indisponível",
    val supportedAbis: List<String> = emptyList(),
    val cpuCores: Int = 0,
    val cpuInfoSummary: String = "Restrito pelo sistema",
    val cpuMaxFreqMhz: List<Int> = emptyList(),
    val ramTotalMb: Long = 0,
    val ramAvailableMb: Long = 0,
    val ramLowMemory: Boolean = false,
    val displayWidthPx: Int = 0,
    val displayHeightPx: Int = 0,
    val displayDensityDpi: Int = 0,
    val displayCurrentHz: Float = 0f,
    val displayMaxHz: Float = 0f,
    val displayModes: List<DisplayModeSummary> = emptyList(),
    val glCapabilities: GlCapabilities = GlCapabilities(),
    val vulkanCapabilities: VulkanCapabilities = VulkanCapabilities(),
    val thermal: ThermalSnapshot = ThermalSnapshot(),
    val detectedTargetGamePackage: String? = null,
    val shizukuInstalled: Boolean = false,
    val shizukuVersionName: String? = null,
    val isRootSuBinaryVisible: Boolean = false,
    val investigationItems: List<InvestigationItem> = emptyList()
) {
    fun toShareableText(): String = buildString {
        appendLine("=== EDGE FPS LAB — RELATÓRIO TÉCNICO ===")
        appendLine("Dispositivo: $manufacturer $model ($deviceCode)")
        appendLine("Marca / Board / Hardware: $brand / $board / $hardware")
        appendLine("SoC: $socManufacturer $socModel")
        appendLine("Android: $androidRelease (SDK $sdkInt) | Patch: $securityPatch")
        appendLine("ABIs: ${supportedAbis.joinToString(", ")}")
        appendLine("Núcleos CPU: $cpuCores | Frequências máx (MHz): ${if (cpuMaxFreqMhz.isEmpty()) "Indisponível" else cpuMaxFreqMhz.joinToString("/")}")
        appendLine("RAM: ${ramAvailableMb} MB livre / ${ramTotalMb} MB total (lowMemory=$ramLowMemory)")
        appendLine()
        appendLine("--- GPU & OPENGL ES ---")
        appendLine("EGL: ${glCapabilities.eglVersion}")
        appendLine("Vendor: ${glCapabilities.glVendor}")
        appendLine("Renderer: ${glCapabilities.glRenderer}")
        appendLine("Versão GL: ${glCapabilities.glVersion}")
        appendLine("GLSL: ${glCapabilities.glslVersion}")
        appendLine("ES 3.0/3.1/3.2: ${glCapabilities.supportsEs30}/${glCapabilities.supportsEs31}/${glCapabilities.supportsEs32}")
        appendLine("ASTC: ${glCapabilities.supportsAstc} | Extensões: ${glCapabilities.extensionCount}")
        appendLine("Max Texture: ${glCapabilities.maxTextureSize}px | Viewport: ${glCapabilities.maxViewportDims}")
        if (glCapabilities.probeError != null) appendLine("Erro EGL: ${glCapabilities.probeError}")
        appendLine()
        appendLine("--- VULKAN ---")
        appendLine("Suportado: ${vulkanCapabilities.supported} | Versão: ${vulkanCapabilities.versionFormatted}")
        appendLine("Nível Hardware: ${vulkanCapabilities.hardwareLevelLabel} | Compute: ${vulkanCapabilities.supportsCompute}")
        appendLine("dEQP Level: ${vulkanCapabilities.deqpLevel} | libvulkan.so: ${vulkanCapabilities.libVulkanPresent}")
        appendLine("Nota: ${vulkanCapabilities.technicalNote}")
        appendLine()
        appendLine("--- TELA & TÉRMICO ---")
        appendLine("Resolução: ${displayWidthPx}x${displayHeightPx} (${displayDensityDpi} dpi)")
        appendLine("Taxa atual / máx: ${"%.1f".format(displayCurrentHz)} Hz / ${"%.1f".format(displayMaxHz)} Hz")
        appendLine("Modos suportados: ${displayModes.joinToString(" | ") { "${it.width}x${it.height}@${"%.0f".format(it.refreshRateHz)}Hz" }}")
        appendLine("Status térmico: ${thermal.statusLabel} (código ${thermal.statusCode})")
        appendLine("Headroom térmico (10s): ${thermal.headroom10s?.let { "%.2f".format(it) } ?: "Indisponível"} ${thermal.headroomNote}")
        appendLine("Temp. bateria: ${thermal.batteryTempC?.let { "${"%.1f".format(it)} °C" } ?: "Indisponível"}")
        appendLine()
        appendLine("--- COMPATIBILIDADE ---")
        appendLine("Shizuku instalado: $shizukuInstalled ${shizukuVersionName?.let { "(v$it)" } ?: ""}")
        appendLine("Binário su visível: $isRootSuBinaryVisible")
        appendLine("Pacote MH Outlanders detectado: ${detectedTargetGamePackage ?: "Não encontrado entre pacotes conhecidos"}")
        appendLine()
        appendLine("--- INVESTIGAÇÃO (6 PONTOS) ---")
        investigationItems.forEach {
            appendLine("${it.index}. [${it.statusLabel}] ${it.question}")
            appendLine("   Evidência: ${it.evidence}")
            appendLine("   Conclusão: ${it.conclusion}")
        }
    }
}
