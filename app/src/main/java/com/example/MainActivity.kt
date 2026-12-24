package com.example

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.AutoAwesomeMotion
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.AutoAwesomeMotion
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Whatshot
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.capture.ProjectionCaptureService
import com.example.ui.LabViewModel
import com.example.ui.screens.BenchmarksScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.FpsMonitorScreen
import com.example.ui.screens.InterpolationScreen
import com.example.ui.screens.ShizukuHistoryScreen
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.EdgeFpsLabTheme
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.SurfaceLayer1
import com.example.ui.theme.TextMuted

private object Routes {
    const val DASHBOARD = "dashboard"
    const val FPS = "fps"
    const val BENCHMARKS = "benchmarks"
    const val INTERPOLATION = "interpolation"
    const val LAB = "lab"
}

private data class NavDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val labDestinations = listOf(
    NavDestination(Routes.DASHBOARD, R.string.nav_dashboard, Icons.Filled.Dashboard, Icons.Outlined.Dashboard),
    NavDestination(Routes.FPS, R.string.nav_fps, Icons.Filled.Speed, Icons.Outlined.Speed),
    NavDestination(Routes.BENCHMARKS, R.string.nav_benchmarks, Icons.Filled.Whatshot, Icons.Outlined.Whatshot),
    NavDestination(Routes.INTERPOLATION, R.string.nav_interpolation, Icons.Filled.AutoAwesomeMotion, Icons.Outlined.AutoAwesomeMotion),
    NavDestination(Routes.LAB, R.string.nav_lab, Icons.Filled.AdminPanelSettings, Icons.Outlined.AdminPanelSettings)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            EdgeFpsLabTheme {
                EdgeFpsLabRoot(activity = this)
            }
        }
    }
}

@Composable
private fun EdgeFpsLabRoot(
    activity: ComponentActivity,
    vm: LabViewModel = viewModel()
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: Routes.DASHBOARD

    val hardwareReport by vm.hardwareReport.collectAsStateWithLifecycle()
    val isLoadingHw by vm.isLoadingHardware.collectAsStateWithLifecycle()
    val thermalLive by vm.thermalLive.collectAsStateWithLifecycle()
    val fpsState by vm.fpsState.collectAsStateWithLifecycle()
    val projectionState by vm.projectionState.collectAsStateWithLifecycle()
    val historyRecords by vm.historyRecords.collectAsStateWithLifecycle()
    val cpuBenchRunning by vm.cpuBenchRunning.collectAsStateWithLifecycle()
    val cpuBenchProgress by vm.cpuBenchProgress.collectAsStateWithLifecycle()
    val cpuBenchResult by vm.cpuBenchResult.collectAsStateWithLifecycle()
    val statusToast by vm.statusToast.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusToast) {
        val msg = statusToast ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        vm.clearStatusToast()
    }

    // Attach real FrameMetrics listener to Activity window
    DisposableEffect(activity.window) {
        vm.fpsMonitor.attachWindow(activity.window)
        onDispose { vm.fpsMonitor.detachWindow() }
    }

    // Compliant MediaProjection consent launcher
    val projectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val svcIntent = Intent(context, ProjectionCaptureService::class.java).apply {
                action = ProjectionCaptureService.ACTION_START
                putExtra(ProjectionCaptureService.EXTRA_RESULT_CODE, result.resultCode)
                putExtra(ProjectionCaptureService.EXTRA_DATA_INTENT, result.data)
            }
            ContextCompat.startForegroundService(context, svcIntent)
        } else {
            vm.showMessage("Captura MediaProjection cancelada pelo usuário.")
        }
    }

    val launchProjectionConsent = {
        val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projectionLauncher.launch(mpm.createScreenCaptureIntent())
    }

    // Android 13+ notification permission launcher before starting foreground MediaProjection service
    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        // Proceed to MediaProjection prompt regardless (notification is optional fallback on some OEMs)
        launchProjectionConsent()
    }

    val requestProjectionStart = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            launchProjectionConsent()
        }
    }

    val shareText = { content: String ->
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "EDGE FPS LAB — Relatório Técnico")
            putExtra(Intent.EXTRA_TEXT, content)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "Exportar relatório técnico"))
        }.onFailure {
            vm.showMessage("Nenhum aplicativo disponível para compartilhar.")
        }
    }

    val copyCommand = { cmd: String ->
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("edge_fps_cmd", cmd))
        vm.showMessage("Comando somente leitura copiado!")
    }

    val openShizuku = {
        val launchIntent = context.packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
        if (launchIntent != null) {
            runCatching { context.startActivity(launchIntent) }
        } else {
            vm.showMessage("Não foi possível abrir o Shizuku.")
        }
    }

    val navigateTo: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = ObsidianBackground,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = SurfaceLayer1,
                        tonalElevation = 2.dp
                    ) {
                        labDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTo(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(dest.labelRes),
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = ObsidianBackground,
                                    selectedTextColor = CyanPrimary,
                                    indicatorColor = CyanPrimary,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                ),
                                modifier = Modifier.testTag("nav_${dest.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = SurfaceLayer1,
                        header = null
                    ) {
                        labDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(dest.labelRes),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = ObsidianBackground,
                                    selectedTextColor = CyanPrimary,
                                    indicatorColor = CyanPrimary,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                ),
                                modifier = Modifier.testTag("rail_${dest.route}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    NavHost(
                        navController = navController,
                        startDestination = Routes.DASHBOARD
                    ) {
                        composable(Routes.DASHBOARD) {
                            DashboardScreen(
                                report = hardwareReport,
                                isLoading = isLoadingHw,
                                onRefresh = { vm.refreshDiagnostics() },
                                onExportReport = { shareText(vm.buildFullExportText()) }
                            )
                        }
                        composable(Routes.FPS) {
                            FpsMonitorScreen(
                                stats = fpsState,
                                thermal = thermalLive,
                                onStart = { vm.fpsMonitor.start(recordSession = true) },
                                onStop = { vm.fpsMonitor.stop() },
                                onSave = { vm.saveFpsMonitorSession(fpsState) },
                                onClear = { vm.fpsMonitor.clear() }
                            )
                        }
                        composable(Routes.BENCHMARKS) {
                            BenchmarksScreen(
                                vulkanCapabilities = hardwareReport?.vulkanCapabilities,
                                thermal = thermalLive,
                                cpuBenchRunning = cpuBenchRunning,
                                cpuBenchProgress = cpuBenchProgress,
                                cpuBenchResult = cpuBenchResult,
                                readAvailableRamMb = { vm.diagnosticsProvider.readAvailableRamMb() },
                                onRefreshThermal = { vm.refreshThermal() },
                                onGlBenchmarkFinished = { type, preset, metrics ->
                                    vm.saveGlBenchmarkResult(type, preset, metrics)
                                },
                                onRunCpuBench = { vm.runCpuMemoryBenchmark() },
                                onSaveVulkanProbe = { vm.saveVulkanProbeRecord() }
                            )
                        }
                        composable(Routes.INTERPOLATION) {
                            InterpolationScreen(
                                projectionState = projectionState,
                                readAvailableRamMb = { vm.diagnosticsProvider.readAvailableRamMb() },
                                onRequestProjectionStart = { requestProjectionStart() },
                                onStopProjection = { vm.stopProjectionService() },
                                onSaveProjectionSession = { vm.saveProjectionSession() },
                                onGpuInterpFinished = { mode, metrics ->
                                    vm.saveGlBenchmarkResult(
                                        type = com.example.benchmark.BenchmarkType.INTERPOLATION_BLEND,
                                        preset = com.example.benchmark.BenchmarkLoadPreset.LIGHT,
                                        metrics = metrics,
                                        interpolationMode = mode
                                    )
                                }
                            )
                        }
                        composable(Routes.LAB) {
                            ShizukuHistoryScreen(
                                report = hardwareReport,
                                records = historyRecords,
                                onCopyCommand = { copyCommand(it) },
                                onOpenShizuku = { openShizuku() },
                                onDeleteRecord = { vm.deleteHistoryRecord(it) },
                                onClearHistory = { vm.clearAllHistory() },
                                onExportAll = { shareText(vm.buildFullExportText()) }
                            )
                        }
                    }
                }
            }
        }
    }
}
