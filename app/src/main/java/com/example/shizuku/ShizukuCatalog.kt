package com.example.shizuku

data class DiagnosticCommandItem(
    val title: String,
    val command: String,
    val purpose: String,
    val readOnly: Boolean = true
)

/**
 * Safe, read-only ADB / Shizuku diagnostic commands strictly respecting OS security.
 * Contains ZERO destructive commands, ZERO root requirements, and ZERO game file tampering.
 */
object ShizukuCatalog {
    val safeReadOnlyCommands = listOf(
        DiagnosticCommandItem(
            title = "Modos de taxa de atualização da tela",
            command = "dumpsys display | grep -E \"mBaseDisplayInfo|supportedModes|activeMode\"",
            purpose = "Confirma modos reais de 60/90/120 Hz reportados pelo DisplayManagerService do Android."
        ),
        DiagnosticCommandItem(
            title = "Configurações de refresh rate do sistema",
            command = "settings get system peak_refresh_rate && settings get system min_refresh_rate",
            purpose = "Verifica se o Motorola Edge 60 Fusion está limitando o teto da tela por economia de energia."
        ),
        DiagnosticCommandItem(
            title = "Estatísticas térmicas (Thermal Service)",
            command = "dumpsys thermalservice | head -n 45",
            purpose = "Inspeciona sensores térmicos reais e limites de throttling configurados pelo OEM MediaTek."
        ),
        DiagnosticCommandItem(
            title = "Latência de quadros (SurfaceFlinger)",
            command = "dumpsys SurfaceFlinger --list | head -n 30",
            purpose = "Lista camadas ativas para análise de pacing em ambiente de teste (somente leitura)."
        ),
        DiagnosticCommandItem(
            title = "Propriedades SoC / GPU (somente leitura)",
            command = "getprop ro.soc.manufacturer && getprop ro.soc.model && getprop ro.hardware.egl",
            purpose = "Confirma exatamente o identificador enviado a jogos que fazem checagem de hardware."
        ),
        DiagnosticCommandItem(
            title = "Estado do Game Mode API (Android 12–17)",
            command = "cmd game mode",
            purpose = "Exibe a sintaxe oficial do GameManager para inspecionar o modo de desempenho atribuído pelo sistema."
        )
    )

    val prohibitedPractices = listOf(
        "Não alteramos arquivos internos, OBB, PAK ou configurações protegidas do Monster Hunter Outlanders.",
        "Não executamos comandos destrutivos, desativação de thermal throttling ou escrita em partições do sistema.",
        "Não contornamos anti-cheat, assinatura de APK ou políticas de segurança do Android.",
        "Não exigimos root nem simulamos privilégios Shizuku não concedidos pelo usuário."
    )
}
