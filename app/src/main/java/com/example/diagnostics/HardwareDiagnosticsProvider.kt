package com.example.diagnostics

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.util.DisplayMetrics
import android.view.Display
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class HardwareDiagnosticsProvider(private val context: Context) {

    suspend fun collectReport(): HardwareReport = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        activityManager?.getMemoryInfo(memInfo)

        val ramTotalMb = memInfo.totalMem / (1024L * 1024L)
        val ramAvailMb = memInfo.availMem / (1024L * 1024L)

        val socModel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Build.SOC_MODEL.takeIf { it.isNotBlank() && it != Build.UNKNOWN } ?: "Indisponível"
        } else {
            "API < 31"
        }
        val socManufacturer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Build.SOC_MANUFACTURER.takeIf { it.isNotBlank() && it != Build.UNKNOWN } ?: "Indisponível"
        } else {
            "API < 31"
        }

        val glCaps = GlInfoProbe.probe()
        val vulkanCaps = probeVulkan(pm)
        val displaySnapshot = probeDisplay()
        val thermalSnapshot = readThermalSnapshot()
        val cpuFreqs = readCpuMaxFrequencies()
        val cpuInfoSummary = readCpuInfoSummary()
        val shizukuInfo = probeShizukuPackage(pm)
        val gamePkg = detectKnownTargetGame(pm)
        val suVisible = checkSuBinaryVisible()

        val report = HardwareReport(
            timestampMs = System.currentTimeMillis(),
            manufacturer = Build.MANUFACTURER.orEmpty().ifBlank { "Desconhecido" },
            model = Build.MODEL.orEmpty().ifBlank { "Desconhecido" },
            deviceCode = Build.DEVICE.orEmpty().ifBlank { "Desconhecido" },
            brand = Build.BRAND.orEmpty().ifBlank { "Desconhecido" },
            hardware = Build.HARDWARE.orEmpty().ifBlank { "Desconhecido" },
            socModel = socModel,
            socManufacturer = socManufacturer,
            board = Build.BOARD.orEmpty().ifBlank { "Desconhecido" },
            androidRelease = Build.VERSION.RELEASE.orEmpty().ifBlank { "Desconhecido" },
            sdkInt = Build.VERSION.SDK_INT,
            securityPatch = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) Build.VERSION.SECURITY_PATCH else "N/D",
            supportedAbis = Build.SUPPORTED_ABIS.toList(),
            cpuCores = Runtime.getRuntime().availableProcessors(),
            cpuInfoSummary = cpuInfoSummary,
            cpuMaxFreqMhz = cpuFreqs,
            ramTotalMb = ramTotalMb,
            ramAvailableMb = ramAvailMb,
            ramLowMemory = memInfo.lowMemory,
            displayWidthPx = displaySnapshot.widthPx,
            displayHeightPx = displaySnapshot.heightPx,
            displayDensityDpi = displaySnapshot.densityDpi,
            displayCurrentHz = displaySnapshot.currentHz,
            displayMaxHz = displaySnapshot.maxHz,
            displayModes = displaySnapshot.modes,
            glCapabilities = glCaps,
            vulkanCapabilities = vulkanCaps,
            thermal = thermalSnapshot,
            detectedTargetGamePackage = gamePkg,
            shizukuInstalled = shizukuInfo.first,
            shizukuVersionName = shizukuInfo.second,
            isRootSuBinaryVisible = suVisible
        )

        report.copy(investigationItems = buildInvestigationMatrix(report))
    }

    fun readThermalSnapshot(): ThermalSnapshot {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val statusCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && pm != null) {
            runCatching { pm.currentThermalStatus }.getOrDefault(-1)
        } else -1

        val (statusLabel, severity) = when (statusCode) {
            PowerManager.THERMAL_STATUS_NONE -> "NONE (Normal)" to ThermalSeverity.NOMINAL
            PowerManager.THERMAL_STATUS_LIGHT -> "LIGHT (Aquecimento leve)" to ThermalSeverity.LIGHT
            PowerManager.THERMAL_STATUS_MODERATE -> "MODERATE (Moderado)" to ThermalSeverity.MODERATE
            PowerManager.THERMAL_STATUS_SEVERE -> "SEVERE (Alto — risco de throttle)" to ThermalSeverity.SEVERE
            PowerManager.THERMAL_STATUS_CRITICAL -> "CRITICAL (Crítico)" to ThermalSeverity.CRITICAL
            PowerManager.THERMAL_STATUS_EMERGENCY -> "EMERGENCY (Emergência)" to ThermalSeverity.CRITICAL
            PowerManager.THERMAL_STATUS_SHUTDOWN -> "SHUTDOWN (Desligamento)" to ThermalSeverity.CRITICAL
            else -> "Indisponível" to ThermalSeverity.UNKNOWN
        }

        val headroom = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && pm != null) {
            runCatching {
                val h = pm.getThermalHeadroom(10)
                if (h.isNaN() || h <= 0f) null else h
            }.getOrNull()
        } else null

        val headroomNote = when {
            Build.VERSION.SDK_INT < Build.VERSION_CODES.R -> "(Requer Android 11+)"
            headroom == null -> "(Driver térmico não retornou valor válido)"
            headroom < 0.7f -> "(Margem boa)"
            headroom < 0.95f -> "(Aproximando do limite)"
            else -> "(No limite de throttling)"
        }

        val batteryIntent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val rawTemp = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
        val batteryTempC = if (rawTemp != Int.MIN_VALUE && rawTemp > -200 && rawTemp < 1000) {
            rawTemp / 10f
        } else null

        return ThermalSnapshot(
            statusCode = statusCode,
            statusLabel = statusLabel,
            severityLevel = severity,
            headroom10s = headroom,
            headroomNote = headroomNote,
            batteryTempC = batteryTempC
        )
    }

    fun readAvailableRamMb(): Long {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return 0L
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        return info.availMem / (1024L * 1024L)
    }

    private fun probeVulkan(pm: PackageManager): VulkanCapabilities {
        val supported = pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL) ||
            pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_VERSION)

        val level = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val feature = pm.systemAvailableFeatures.firstOrNull {
                it.name == PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL
            }
            feature?.version ?: -1
        } else -1

        val versionRaw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val feature = pm.systemAvailableFeatures.firstOrNull {
                it.name == PackageManager.FEATURE_VULKAN_HARDWARE_VERSION
            }
            feature?.version ?: 0
        } else 0

        val major = (versionRaw shr 22) and 0x3FF
        val minor = (versionRaw shr 12) and 0x3FF
        val patch = versionRaw and 0xFFF
        val versionFormatted = if (versionRaw > 0) "$major.$minor.$patch" else "Indisponível"

        val supportsCompute = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_COMPUTE)
        } else false

        val deqpLevel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val feat = pm.systemAvailableFeatures.firstOrNull {
                it.name == PackageManager.FEATURE_VULKAN_DEQP_LEVEL
            }
            feat?.version?.let { v ->
                val y = (v shr 16) and 0xFFFF
                val m = (v shr 8) and 0xFF
                val d = v and 0xFF
                "%04d-%02d-%02d".format(y, m, d)
            } ?: "Não reportado"
        } else "API < 31"

        val libVulkanPresent = listOf(
            "/system/lib64/libvulkan.so",
            "/system/lib/libvulkan.so",
            "/vendor/lib64/hw/vulkan.mt6878.so",
            "/vendor/lib64/hw/vulkan.mali.so"
        ).any { path -> runCatching { File(path).exists() }.getOrDefault(false) }

        val levelLabel = when {
            !supported -> "Não suportado"
            level == 1 -> "Nível 1 (Completo)"
            level == 0 -> "Nível 0 (Básico)"
            level >= 2 -> "Nível $level"
            else -> "Detectado (nível não informado)"
        }

        val note = when {
            !supported -> "Sistema não declara feature Vulkan de hardware."
            major >= 1 && minor >= 3 -> "Vulkan $versionFormatted declarado via PackageManager. Pipeline compute C++/NDK exige biblioteca nativa (.so) adicional."
            else -> "Vulkan $versionFormatted disponível em nível $levelLabel. Consulte limites do driver no teste Vulkan."
        }

        return VulkanCapabilities(
            supported = supported,
            hardwareLevel = level,
            hardwareLevelLabel = levelLabel,
            versionRaw = versionRaw,
            versionFormatted = versionFormatted,
            supportsCompute = supportsCompute,
            deqpLevel = deqpLevel,
            libVulkanPresent = libVulkanPresent,
            technicalNote = note
        )
    }

    private data class DisplayProbeResult(
        val widthPx: Int,
        val heightPx: Int,
        val densityDpi: Int,
        val currentHz: Float,
        val maxHz: Float,
        val modes: List<DisplayModeSummary>
    )

    private fun probeDisplay(): DisplayProbeResult {
        val dm = context.getSystemService(DisplayManager::class.java)
        val display = dm?.getDisplay(Display.DEFAULT_DISPLAY)
        val metrics: DisplayMetrics = context.resources.displayMetrics
        if (display == null) {
            return DisplayProbeResult(metrics.widthPixels, metrics.heightPixels, metrics.densityDpi, 0f, 0f, emptyList())
        }
        val activeMode = display.mode
        val modes = display.supportedModes.map { mode ->
            DisplayModeSummary(
                modeId = mode.modeId,
                width = mode.physicalWidth,
                height = mode.physicalHeight,
                refreshRateHz = mode.refreshRate,
                isCurrent = mode.modeId == activeMode.modeId
            )
        }.sortedByDescending { it.refreshRateHz }
        val maxHz = modes.maxOfOrNull { it.refreshRateHz } ?: activeMode.refreshRate

        return DisplayProbeResult(
            widthPx = activeMode.physicalWidth,
            heightPx = activeMode.physicalHeight,
            densityDpi = metrics.densityDpi,
            currentHz = activeMode.refreshRate,
            maxHz = maxHz,
            modes = modes
        )
    }

    private fun readCpuMaxFrequencies(): List<Int> {
        val cores = Runtime.getRuntime().availableProcessors().coerceAtMost(16)
        val list = mutableListOf<Int>()
        for (i in 0 until cores) {
            val file = File("/sys/devices/system/cpu/cpu$i/cpufreq/cpuinfo_max_freq")
            val mhz = runCatching {
                if (file.canRead()) {
                    file.readText().trim().toIntOrNull()?.div(1000)
                } else null
            }.getOrNull()
            if (mhz != null && mhz > 0) list.add(mhz)
        }
        return list
    }

    private fun readCpuInfoSummary(): String {
        return runCatching {
            val f = File("/proc/cpuinfo")
            if (!f.canRead()) return@runCatching "Acesso restrito pelo SELinux"
            val lines = f.readLines()
            val hw = lines.firstOrNull { it.startsWith("Hardware", ignoreCase = true) }?.substringAfter(":")?.trim()
            val model = lines.firstOrNull { it.startsWith("model name", ignoreCase = true) }?.substringAfter(":")?.trim()
            hw ?: model ?: "${Runtime.getRuntime().availableProcessors()} núcleos (${Build.HARDWARE})"
        }.getOrDefault("Acesso restrito pelo SELinux")
    }

    private fun probeShizukuPackage(pm: PackageManager): Pair<Boolean, String?> {
        return runCatching {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo("moe.shizuku.privileged.api", PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo("moe.shizuku.privileged.api", 0)
            }
            true to info.versionName
        }.getOrDefault(false to null)
    }

    private fun detectKnownTargetGame(pm: PackageManager): String? {
        val candidates = listOf(
            "com.levelinfinite.mhoutlanders",
            "com.proximabeta.mhoutlanders",
            "com.levelinfinite.mho",
            "com.tencent.tmgp.mho",
            "com.capcom.mho"
        )
        return candidates.firstOrNull { pkg ->
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(pkg, 0)
                }
                true
            }.getOrDefault(false)
        }
    }

    private fun checkSuBinaryVisible(): Boolean {
        val paths = listOf("/system/bin/su", "/system/xbin/su", "/sbin/su", "/data/local/su")
        return paths.any { runCatching { File(it).exists() }.getOrDefault(false) }
    }

    private fun buildInvestigationMatrix(report: HardwareReport): List<InvestigationItem> {
        val isMali = report.glCapabilities.glRenderer.contains("Mali", ignoreCase = true)
        val isDimensity = report.socModel.contains("7300", ignoreCase = true) ||
            report.socModel.contains("MT6878", ignoreCase = true) ||
            report.hardware.contains("mt6878", ignoreCase = true)
        val highHz = report.displayMaxHz >= 90f

        return listOf(
            InvestigationItem(
                index = 1,
                question = "O bloqueio de 60 FPS está ligado à identificação do dispositivo?",
                statusLabel = "HIPÓTESE PROVÁVEL",
                tone = DiagnosticTone.WARNING,
                evidence = "Modelo reportado: ${report.manufacturer} ${report.model} | SoC: ${report.socModel} | Hardware: ${report.hardware}.",
                conclusion = "Jogos mobile AAA frequentemente consultam Build.MODEL/SOC_MODEL/GPU_RENDERER em tabelas internas. Este app não lê nem altera arquivos protegidos do jogo, então não confirma o gatilho interno sem inspeção oficial."
            ),
            InvestigationItem(
                index = 2,
                question = "Existe limitação técnica da GPU para renderização 60 FPS?",
                statusLabel = if (report.glCapabilities.supportsEs32 || report.vulkanCapabilities.supported) "SUPORTE MODERNO" else "LIMITADO",
                tone = if (report.glCapabilities.supportsEs32 && report.vulkanCapabilities.supported) DiagnosticTone.OK else DiagnosticTone.INFO,
                evidence = "GPU: ${report.glCapabilities.glRenderer} | GL: ${report.glCapabilities.glVersion} | Vulkan: ${report.vulkanCapabilities.versionFormatted}.",
                conclusion = if (isMali) {
                    "A família Mali-G615 MP2 suporta OpenGL ES 3.2 e Vulkan moderno, mas possui apenas 2 shader cores — cargas pesadas de raymarch/overdraw podem aquecer e causar queda abaixo de 60 FPS. Use o Módulo C para medir o orçamento real de ms/quadro."
                } else {
                    "A GPU reporta APIs modernas. Execute os testes internos de OpenGL ES 3.0 e Fillrate no Módulo C para medir o desempenho real antes de concluir sobre 60 FPS."
                }
            ),
            InvestigationItem(
                index = 3,
                question = "O jogo pode usar lista de aparelhos autorizados (whitelist)?",
                statusLabel = "COMUM / NÃO CONFIRMADO",
                tone = DiagnosticTone.INFO,
                evidence = if (report.detectedTargetGamePackage != null) {
                    "Pacote detectado: ${report.detectedTargetGamePackage}. Não adulteramos arquivos ou flags do jogo."
                } else {
                    "Nenhum pacote conhecido do Monster Hunter Outlanders visível neste aparelho."
                },
                conclusion = "Títulos baseados em Unreal/Unity costumam manter allowlists de modelos homologados por OEM/GPU (especialmente novos chips Dimensity${if (isDimensity) " — confirmado aqui" else ""}). Alterar essa lista externamente violaria segurança/anti-cheat e não é feito por este app."
            ),
            InvestigationItem(
                index = 4,
                question = "A taxa de atualização da tela limita o jogo?",
                statusLabel = if (highHz) "TELA OK (≥90 Hz)" else "TELA ATÉ ${"%.0f".format(report.displayMaxHz)} Hz",
                tone = if (highHz) DiagnosticTone.OK else DiagnosticTone.WARNING,
                evidence = "Taxa atual: ${"%.1f".format(report.displayCurrentHz)} Hz | Máxima reportada: ${"%.1f".format(report.displayMaxHz)} Hz (${report.displayModes.size} modos).",
                conclusion = if (highHz) {
                    "O painel suporta taxas superiores a 60 Hz, portanto a tela não é o gargalo físico para 60 FPS. Verifique se o sistema reduz dinamicamente a taxa durante jogos (LTPO/economia de bateria)."
                } else {
                    "A taxa reportada no modo atual não ultrapassa 60 Hz. Se o aparelho suporta 120 Hz, ajuste nas configurações de tela do sistema."
                }
            ),
            InvestigationItem(
                index = 5,
                question = "É viável processar quadros externamente (sem root)?",
                statusLabel = "RESTRITO / ALTA LATÊNCIA",
                tone = DiagnosticTone.EXPERIMENTAL,
                evidence = "Sem root (su visível: ${report.isRootSuBinaryVisible}) | MediaProjection exige permissão explícita e cópia GPU→CPU→GPU ou VirtualDisplay.",
                conclusion = "Aplicativos externos não injetam quadros dentro do swapchain de outro jogo no Android sem privilégios de sistema. A captura externa via MediaProjection serve para medição e protótipos visuais, não para destravar o FPS nativo."
            ),
            InvestigationItem(
                index = 6,
                question = "Interpolação visual pode melhorar fluidez sem perda excessiva?",
                statusLabel = "TESTAR NO MÓDULO D",
                tone = DiagnosticTone.EXPERIMENTAL,
                evidence = "Orçamento de 60 FPS = 16,67 ms/quadro (120 FPS = 8,33 ms). Cópia de textura + shader de interpolação precisa caber em uma fração disso.",
                conclusion = "Em GPUs de 2 núcleos (ex.: Mali-G615 MP2), blend linear simples costuma ser barato porém gera ghosting; motion-estimation real via CPU/GPU concorre diretamente com o jogo por largura de banda de memória e energia térmica. Meça os valores reais no Módulo D."
            )
        )
    }
}
