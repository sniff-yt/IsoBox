package com.isobox.vm

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.isobox.vm.ui.MainViewModel
import com.isobox.vm.ui.screens.CreateVmScreen
import com.isobox.vm.ui.screens.DisplayScreen
import com.isobox.vm.ui.screens.EngineScreen
import com.isobox.vm.ui.screens.StoreScreen
import com.isobox.vm.ui.screens.TerminalScreen
import com.isobox.vm.ui.screens.VmsScreen
import com.isobox.vm.ui.screens.WorkshopScreen
import com.isobox.vm.ui.theme.IsoBoxTheme

private enum class NavTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    VMS("VMs", Icons.Rounded.Computer, Icons.Outlined.Computer),
    STORE("Store", Icons.Rounded.Storefront, Icons.Outlined.Storefront),
    CONSOLE("Console", Icons.Rounded.Tv, Icons.Outlined.Tv),
    TERMINAL("Terminal", Icons.Rounded.Terminal, Icons.Outlined.Terminal),
    SETTINGS("Settings", Icons.Rounded.Settings, Icons.Outlined.Settings),
}

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* handled gracefully */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        handleIncomingIsoIntent(intent)

        setContent {
            IsoBoxTheme {
                IsoBoxRoot(viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIsoIntent(intent)
    }

    private fun handleIncomingIsoIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) {
            intent.data?.let { uri ->
                viewModel.beginEditVm(null)
                viewModel.inspectIsoUri(uri)
            }
        }
    }
}

@Composable
private fun IsoBoxRoot(viewModel: MainViewModel) {
    var currentTab by remember { mutableIntStateOf(NavTab.VMS.ordinal) }
    var showCreateScreen by remember { mutableStateOf(false) }
    var showWorkshop by remember { mutableStateOf(false) }
    var workshopLandscape by remember { mutableStateOf(false) }
    var displayFullscreen by remember { mutableStateOf(false) }
    var displayLandscape by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    val vms by viewModel.vms.collectAsState()
    val activeVm by viewModel.activeVm.collectAsState()
    val vmStatus by viewModel.vmStatus.collectAsState()
    val vncState by viewModel.vncState.collectAsState()
    val frameVersion by viewModel.frameVersion.collectAsState()
    val capabilities by viewModel.capabilities.collectAsState()
    val runtimeStatus by viewModel.runtimeStatus.collectAsState()
    val disks by viewModel.disks.collectAsState()
    val sharedFiles by viewModel.sharedFiles.collectAsState()
    val logs by viewModel.logs.collectAsState()
    val inspectedIso by viewModel.inspectedIso.collectAsState()
    val isInspectingIso by viewModel.isInspectingIso.collectAsState()
    val editingVm by viewModel.editingVm.collectAsState()
    val statusMessage by viewModel.statusMessage.collectAsState()
    val downloadStates by viewModel.downloadStates.collectAsState()
    val terminalLines by viewModel.terminalLines.collectAsState()
    val terminalRunning by viewModel.terminalRunning.collectAsState()
    val terminalCwd by viewModel.terminalCwd.collectAsState()
    val terminalMode by viewModel.terminalMode.collectAsState()
    val alpineStatus by viewModel.alpineStatus.collectAsState()

    LaunchedEffect(statusMessage) {
        statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeStatusMessage()
        }
    }

    LaunchedEffect(inspectedIso) {
        if (inspectedIso != null) {
            showCreateScreen = true
        }
    }

    val context = androidx.compose.ui.platform.LocalContext.current
    var crashTrace by remember {
        mutableStateOf(
            java.io.File(context.filesDir, "last_crash.txt").takeIf { it.exists() }
                ?.runCatching { readText(Charsets.UTF_8) }?.getOrNull()
        )
    }

    crashTrace?.let { trace ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = {
                java.io.File(context.filesDir, "last_crash.txt").delete()
                crashTrace = null
            },
            title = { Text("Previous crash report") },
            text = {
                androidx.compose.foundation.lazy.LazyColumn(
                    modifier = Modifier.padding(top = 4.dp),
                ) {
                    item {
                        Text(
                            text = trace.take(2000),
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                        )
                    }
                }
            },
            confirmButton = {
                androidx.compose.material3.Button(onClick = {
                    com.isobox.vm.ui.components.copyToClipboard(context, "Crash Report", trace)
                }) { Text("Copy") }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = {
                    java.io.File(context.filesDir, "last_crash.txt").delete()
                    crashTrace = null
                }) { Text("Dismiss") }
            },
        )
    }

    val isImmersiveConsole = showWorkshop || (!showCreateScreen && currentTab == NavTab.CONSOLE.ordinal && displayFullscreen)
    val activeLandscape = if (showWorkshop) workshopLandscape else displayLandscape
    val view = LocalView.current
    DisposableEffect(isImmersiveConsole, activeLandscape, view) {
        val activity = view.context as? Activity
        val window = activity?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, view)
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (isImmersiveConsole) {
                controller.hide(WindowInsetsCompat.Type.systemBars())
                activity.requestedOrientation = if (activeLandscape) {
                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                } else {
                    ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                }
            } else {
                controller.show(WindowInsetsCompat.Type.systemBars())
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
        onDispose {
            if (activity != null && window != null) {
                WindowCompat.getInsetsController(window, view).show(WindowInsetsCompat.Type.systemBars())
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
    }

    Scaffold(
        containerColor = if (isImmersiveConsole) androidx.compose.ui.graphics.Color.Black else MaterialTheme.colorScheme.surfaceContainerLow,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (!isImmersiveConsole) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    NavTab.entries.forEachIndexed { index, tab ->
                        val selected = !showCreateScreen && currentTab == index
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                showCreateScreen = false
                                currentTab = index
                            },
                            icon = {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = tab.label,
                                )
                            },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = if (isImmersiveConsole) {
                Modifier.fillMaxSize()
            } else {
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            },
        ) {
            if (showWorkshop) {
                val targetVm = activeVm ?: vms.firstOrNull()
                fun mergeHardware(base: com.isobox.vm.data.VmConfig, obj: org.json.JSONObject): com.isobox.vm.data.VmConfig {
                    val vgaName = obj.optString("vgaAdapter", base.vgaAdapter.name)
                    val audioName = obj.optString("audioAdapter", base.audioAdapter.name)
                    val netName = obj.optString("networkAdapter", base.networkAdapter.name)
                    val busName = obj.optString("storageBus", base.storageBus.name)
                    return base.copy(
                        ramMb = obj.optInt("ramMb", base.ramMb).coerceIn(1, capabilities.recommendedMaxRamMb.coerceAtLeast(1024)),
                        cpuCores = obj.optInt("cpuCores", base.cpuCores).coerceIn(1, capabilities.cpuCores.coerceAtLeast(1)),
                        cpuModel = obj.optString("cpuModel", base.cpuModel).ifBlank { base.cpuModel },
                        vgaAdapter = runCatching { com.isobox.vm.data.VgaAdapter.valueOf(vgaName) }.getOrDefault(base.vgaAdapter),
                        audioAdapter = runCatching { com.isobox.vm.data.AudioAdapter.valueOf(audioName) }.getOrDefault(base.audioAdapter),
                        networkAdapter = runCatching { com.isobox.vm.data.NetworkAdapter.valueOf(netName) }.getOrDefault(base.networkAdapter),
                        storageBus = runCatching { com.isobox.vm.data.StorageBus.valueOf(busName) }.getOrDefault(base.storageBus),
                        enableModem = obj.optBoolean("enableModem", base.enableModem),
                        enableAudio = obj.optBoolean("enableAudio", base.enableAudio),
                    )
                }
                WorkshopScreen(
                    activeVm = targetVm,
                    capabilities = capabilities,
                    vncClient = viewModel.vncClient,
                    vncState = vncState,
                    frameVersion = frameVersion,
                    processManager = viewModel.processManager,
                    onApplyHardware = { obj ->
                        if (targetVm != null) {
                            viewModel.saveVm(mergeHardware(targetVm, obj))
                        }
                    },
                    onPhysicalPower = { turnOn, obj ->
                        if (turnOn) {
                            if (targetVm != null) {
                                val updated = mergeHardware(targetVm, obj)
                                viewModel.saveVm(updated)
                                viewModel.startVm(updated)
                            } else {
                                viewModel.createQuickDemoVm(com.isobox.vm.data.VmPreset.LINUX_MODERN)
                            }
                        } else {
                            viewModel.stopVm()
                        }
                    },
                    onOpenFullConsole = {
                        showWorkshop = false
                        workshopLandscape = false
                        currentTab = NavTab.CONSOLE.ordinal
                    },
                    onToggleLandscape = { workshopLandscape = !workshopLandscape },
                    onExit = {
                        showWorkshop = false
                        workshopLandscape = false
                    },
                )
            } else if (showCreateScreen) {
                CreateVmScreen(
                    editingVm = editingVm,
                    capabilities = capabilities,
                    disks = disks,
                    inspectedIso = inspectedIso,
                    isInspectingIso = isInspectingIso,
                    buildCommandPreview = { viewModel.buildCommandPreview(it) },
                    onInspectIso = { uri -> viewModel.inspectIsoUri(uri) },
                    onCreateDisk = { name, sizeGb, fmt, cb ->
                        viewModel.createAndAttachDisk(name, sizeGb, fmt, cb)
                    },
                    onSaveVm = { vm ->
                        viewModel.saveVm(vm)
                        showCreateScreen = false
                        currentTab = NavTab.VMS.ordinal
                    },
                )
            } else {
                when (NavTab.entries[currentTab]) {
                    NavTab.VMS -> VmsScreen(
                        vms = vms,
                        activeVm = activeVm,
                        vmStatus = vmStatus,
                        capabilities = capabilities,
                        buildScript = { viewModel.buildTermuxScript(it) },
                        onOpenWorkshop = { showWorkshop = true },
                        onCreateNew = {
                            viewModel.beginEditVm(null)
                            showCreateScreen = true
                        },
                        onQuickCreate = { preset -> viewModel.createQuickDemoVm(preset) },
                        onStartVm = { vm ->
                            viewModel.startVm(vm)
                            currentTab = NavTab.CONSOLE.ordinal
                        },
                        onStopVm = { viewModel.stopVm() },
                        onOpenDisplay = { currentTab = NavTab.CONSOLE.ordinal },
                        onEditVm = { vm ->
                            viewModel.beginEditVm(vm)
                            showCreateScreen = true
                        },
                        onDeleteVm = { vm -> viewModel.deleteVm(vm) },
                    )

                    NavTab.STORE -> StoreScreen(
                        downloadStates = downloadStates,
                        isoDownloader = viewModel.isoDownloader,
                        onStartDownload = { entry -> viewModel.startStoreDownload(entry) },
                        onCancelDownload = { id -> viewModel.cancelStoreDownload(id) },
                        onCreateVmFromIso = { entry, path ->
                            viewModel.beginCreateFromStoreIso(entry, path)
                            showCreateScreen = true
                        },
                    )

                    NavTab.CONSOLE -> DisplayScreen(
                        activeVm = activeVm,
                        vmStatus = vmStatus,
                        vncState = vncState,
                        frameVersion = frameVersion,
                        logs = logs,
                        vncClient = viewModel.vncClient,
                        processManager = viewModel.processManager,
                        isFullscreen = displayFullscreen,
                        isLandscape = displayLandscape,
                        onToggleFullscreen = {
                            displayFullscreen = !displayFullscreen
                            if (!displayFullscreen) displayLandscape = false
                        },
                        onToggleLandscapeFullscreen = {
                            if (displayFullscreen && displayLandscape) {
                                displayLandscape = false
                            } else {
                                displayFullscreen = true
                                displayLandscape = true
                            }
                        },
                        onGoToVms = {
                            displayFullscreen = false
                            displayLandscape = false
                            currentTab = NavTab.VMS.ordinal
                        },
                        onGoToTerminal = {
                            displayFullscreen = false
                            displayLandscape = false
                            currentTab = NavTab.TERMINAL.ordinal
                        },
                        onGoToSettings = {
                            displayFullscreen = false
                            displayLandscape = false
                            currentTab = NavTab.SETTINGS.ordinal
                        },
                    )

                    NavTab.TERMINAL -> TerminalScreen(
                        lines = terminalLines,
                        isRunning = terminalRunning,
                        cwdLabel = terminalCwd,
                        mode = terminalMode,
                        alpineStatus = alpineStatus,
                        onSetMode = { m -> viewModel.terminal.setMode(m) },
                        onResetAlpine = { viewModel.terminal.resetAlpine() },
                        onRunCommand = { cmd -> viewModel.terminal.runCommand(cmd) },
                        onStop = { viewModel.terminal.killActive() },
                        onClear = { viewModel.terminal.clear() },
                    )

                    NavTab.SETTINGS -> EngineScreen(
                        capabilities = capabilities,
                        runtimeStatus = runtimeStatus,
                        disks = disks,
                        sharedFolderPath = viewModel.sharedFolderDir.absolutePath,
                        sharedFiles = sharedFiles,
                        logs = logs,
                        onRefresh = { viewModel.refreshEnvironment() },
                        onImportAsset = { uri, name, exec -> viewModel.importRuntimeFile(uri, name, exec) },
                        onAddSharedFile = { uri -> viewModel.addFileToSharedFolder(uri) },
                        onDeleteSharedFile = { file -> viewModel.deleteSharedFile(file) },
                        onCreateDisk = { name, sizeGb, fmt -> viewModel.createAndAttachDisk(name, sizeGb, fmt) },
                        onDeleteDisk = { disk -> viewModel.deleteDisk(disk) },
                        onClearLogs = { viewModel.clearLogs() },
                    )
                }
            }
        }
    }
}
