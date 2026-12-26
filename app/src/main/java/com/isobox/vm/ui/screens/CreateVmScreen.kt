package com.isobox.vm.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import com.isobox.vm.data.AudioAdapter
import com.isobox.vm.data.BootFirmware
import com.isobox.vm.data.BootOrderMode
import com.isobox.vm.data.CpuModels
import com.isobox.vm.data.DetectedOsFamily
import com.isobox.vm.data.DeviceCapabilities
import com.isobox.vm.data.DiskFormat
import com.isobox.vm.data.IsoMetadata
import com.isobox.vm.data.NetworkAdapter
import com.isobox.vm.data.PerformanceProfile
import com.isobox.vm.data.StorageBus
import com.isobox.vm.data.TargetArch
import com.isobox.vm.data.VgaAdapter
import com.isobox.vm.data.VirtualDiskInfo
import com.isobox.vm.data.VmConfig
import com.isobox.vm.data.VmExecutionMode
import com.isobox.vm.data.VmPreset
import com.isobox.vm.data.formatBytes
import com.isobox.vm.engine.QemuCommandBuilder
import com.isobox.vm.ui.components.CodeSnippetBox
import com.isobox.vm.ui.components.ExpressiveGroupColumn
import com.isobox.vm.ui.components.ExpressiveGroupRow
import com.isobox.vm.ui.components.InfoTag
import com.isobox.vm.ui.components.SectionCard
import com.isobox.vm.ui.components.ShapeIconAvatar
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun CreateVmScreen(
    editingVm: VmConfig?,
    capabilities: DeviceCapabilities,
    disks: List<VirtualDiskInfo>,
    inspectedIso: IsoMetadata?,
    isInspectingIso: Boolean,
    buildCommandPreview: (VmConfig) -> String,
    onInspectIso: (Uri) -> Unit,
    onCreateDisk: (String, Int, DiskFormat, (VirtualDiskInfo) -> Unit) -> Unit,
    onSaveVm: (VmConfig) -> Unit,
) {
    val initial = remember(editingVm) {
        editingVm ?: VmConfig(
            name = "Windows 11",
            preset = VmPreset.WINDOWS_11,
            executionMode = VmExecutionMode.LOCAL_BINARY,
            ramMb = minOf(4096, capabilities.recommendedMaxRamMb).coerceAtLeast(1024),
            cpuCores = minOf(4, capabilities.recommendedCores).coerceAtLeast(1),
            firmware = BootFirmware.UEFI_OVMF,
            enableTpm2 = true,
            machineType = "q35",
            storageBus = StorageBus.SATA_AHCI,
            networkAdapter = NetworkAdapter.E1000E,
            vgaAdapter = VgaAdapter.STD_VGA,
        )
    }

    var name by remember(initial) { mutableStateOf(initial.name) }
    var preset by remember(initial) { mutableStateOf(initial.preset) }
    var arch by remember(initial) { mutableStateOf(initial.arch) }
    var useDeviceSpecs by remember(initial) { mutableStateOf(initial.useDeviceSpecs) }
    var isoUri by remember(initial) { mutableStateOf(initial.isoUri) }
    var isoDisplayName by remember(initial) { mutableStateOf(initial.isoDisplayName) }
    var isoPathOverride by remember(initial) { mutableStateOf(initial.isoPathOverride) }
    var isoSizeBytes by remember(initial) { mutableStateOf(initial.isoSizeBytes) }
    var secondaryIsoPath by remember(initial) { mutableStateOf(initial.secondaryIsoPath) }
    var floppyAPath by remember(initial) { mutableStateOf(initial.floppyAPath) }
    var floppyBPath by remember(initial) { mutableStateOf(initial.floppyBPath) }
    var usbRemovablePath by remember(initial) { mutableStateOf(initial.usbRemovablePath) }

    var diskPath by remember(initial) { mutableStateOf(initial.diskPath) }
    var diskFormat by remember(initial) { mutableStateOf(initial.diskFormat) }
    var diskSizeGb by remember(initial) { mutableFloatStateOf(initial.diskSizeGb.toFloat()) }

    val maxRamSlider = maxOf(2048f, (capabilities.totalRamMb * 0.75f).coerceAtMost(12288f))
    var ramMb by remember(initial) { mutableFloatStateOf(initial.ramMb.toFloat().coerceIn(1f, maxRamSlider)) }
    var ramInputText by remember(initial) { mutableStateOf(initial.ramMb.coerceIn(1, maxRamSlider.roundToInt()).toString()) }
    var cpuCores by remember(initial) { mutableFloatStateOf(initial.cpuCores.toFloat().coerceIn(1f, capabilities.cpuCores.toFloat())) }
    var cpuModel by remember(initial) { mutableStateOf(initial.cpuModel) }
    var firmware by remember(initial) { mutableStateOf(initial.firmware) }
    var performanceProfile by remember(initial) { mutableStateOf(initial.performanceProfile) }
    var enableTpm2 by remember(initial) { mutableStateOf(initial.enableTpm2) }
    var useMultiThreadTcg by remember(initial) { mutableStateOf(initial.useMultiThreadTcg) }
    var bootFromIsoFirst by remember(initial) { mutableStateOf(initial.bootFromIsoFirst) }
    var bootOrderMode by remember(initial) { mutableStateOf(initial.bootOrderMode) }
    var bootToBios by remember(initial) { mutableStateOf(initial.bootToBios) }
    var storageBus by remember(initial) { mutableStateOf(initial.storageBus) }
    var networkAdapter by remember(initial) { mutableStateOf(initial.networkAdapter) }
    var vgaAdapter by remember(initial) { mutableStateOf(initial.vgaAdapter) }
    var enableUsbTablet by remember(initial) { mutableStateOf(initial.enableUsbTablet) }
    var enableAudio by remember(initial) { mutableStateOf(initial.enableAudio) }
    var audioAdapter by remember(initial) { mutableStateOf(initial.audioAdapter) }
    var enableModem by remember(initial) { mutableStateOf(initial.enableModem) }
    var enableAllDrivers by remember(initial) { mutableStateOf(initial.enableAllDrivers) }
    var showAdvanced by remember(initial) { mutableStateOf(false) }

    fun applyDeviceSpecsNow() {
        useDeviceSpecs = true
        val recCores = capabilities.recommendedCores.coerceIn(1, capabilities.cpuCores.coerceAtLeast(1))
        val recRam = capabilities.recommendedMaxRamMb.coerceIn(128, maxRamSlider.roundToInt())
        cpuCores = recCores.toFloat()
        ramMb = recRam.toFloat()
        ramInputText = recRam.toString()
        cpuModel = if (arch == TargetArch.X86_64) "max" else arch.defaultCpu
        vgaAdapter = when {
            arch == TargetArch.X86_64 && capabilities.hasVirglSupport -> VgaAdapter.VIRTIO_GL
            arch == TargetArch.POWERPC -> VgaAdapter.STD_VGA
            else -> VgaAdapter.VIRTIO_VGA
        }
        performanceProfile = PerformanceProfile.TURBO_MAX
        useMultiThreadTcg = true
    }

    fun applyPresetSpecs(option: VmPreset) {
        preset = option
        firmware = option.defaultFirmware
        enableTpm2 = option.defaultTpm
        storageBus = option.defaultStorageBus
        networkAdapter = option.defaultNetworkAdapter
        vgaAdapter = option.defaultVga
        cpuModel = option.defaultCpu
        diskSizeGb = option.defaultDiskGb.toFloat()
        val resolvedRam = minOf(option.defaultRamMb, capabilities.recommendedMaxRamMb).coerceAtLeast(1)
        ramMb = resolvedRam.toFloat()
        ramInputText = resolvedRam.toString()
        cpuCores = minOf(option.defaultCores, capabilities.recommendedCores).coerceAtLeast(1).toFloat()
    }

    LaunchedEffect(inspectedIso) {
        if (inspectedIso != null) {
            isoUri = inspectedIso.uriString
            isoDisplayName = inspectedIso.displayName
            isoSizeBytes = inspectedIso.sizeBytes
            if (isoPathOverride.isBlank() || isoPathOverride.startsWith("/sdcard/")) {
                isoPathOverride = inspectedIso.rawPathHint
            }
            val autoPreset = when (inspectedIso.detectedOs) {
                DetectedOsFamily.WINDOWS_11 -> VmPreset.WINDOWS_11
                DetectedOsFamily.WINDOWS_10 -> VmPreset.WINDOWS_10
                DetectedOsFamily.WINDOWS_8 -> VmPreset.WINDOWS_10
                DetectedOsFamily.WINDOWS_7 -> VmPreset.WINDOWS_7
                DetectedOsFamily.WINDOWS_XP -> VmPreset.WINDOWS_XP
                DetectedOsFamily.WINDOWS_98 -> VmPreset.WINDOWS_98
                DetectedOsFamily.WINDOWS_95 -> VmPreset.WINDOWS_95
                DetectedOsFamily.MS_DOS -> VmPreset.FREE_DOS
                DetectedOsFamily.WINDOWS_LEGACY -> VmPreset.WINDOWS_LEGACY
                DetectedOsFamily.ANDROID_X86 -> VmPreset.ANDROID_17_PC
                DetectedOsFamily.LINUX -> VmPreset.LINUX_MODERN
                else -> preset
            }
            if (editingVm == null) {
                applyPresetSpecs(autoPreset)
                if (name.isBlank() || name == "Windows 11") {
                    name = autoPreset.shortLabel
                }
            }
        }
    }

    val isoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) onInspectIso(uri)
    }

    val draftConfig = VmConfig(
        id = initial.id,
        name = name.ifBlank { preset.displayName },
        preset = preset,
        arch = arch,
        useDeviceSpecs = useDeviceSpecs,
        executionMode = VmExecutionMode.LOCAL_BINARY,
        isoUri = isoUri,
        isoDisplayName = isoDisplayName,
        isoPathOverride = isoPathOverride,
        isoSizeBytes = isoSizeBytes,
        secondaryIsoPath = secondaryIsoPath,
        diskPath = diskPath,
        diskFormat = diskFormat,
        diskSizeGb = diskSizeGb.roundToInt().coerceAtLeast(1),
        ramMb = ramMb.roundToInt().coerceIn(1, 32768),
        cpuCores = cpuCores.roundToInt().coerceAtLeast(1),
        machineType = if (arch == TargetArch.X86_64) preset.defaultMachine else arch.defaultMachine,
        cpuModel = cpuModel,
        performanceProfile = performanceProfile,
        useMultiThreadTcg = useMultiThreadTcg,
        tbCacheMb = performanceProfile.tbCacheMb,
        firmware = firmware,
        enableTpm2 = enableTpm2,
        bootFromIsoFirst = bootFromIsoFirst,
        bootOrderMode = bootOrderMode,
        bootToBios = bootToBios,
        floppyAPath = floppyAPath,
        floppyBPath = floppyBPath,
        usbRemovablePath = usbRemovablePath,
        storageBus = storageBus,
        networkAdapter = networkAdapter,
        vgaAdapter = vgaAdapter,
        enableUsbTablet = enableUsbTablet,
        enableAudio = enableAudio,
        audioAdapter = audioAdapter,
        enableModem = enableModem,
        enableAllDrivers = enableAllDrivers,
        enableSharedFolder = initial.enableSharedFolder,
        sharedFolderPath = initial.sharedFolderPath,
        sharedFolderMode = initial.sharedFolderMode,
        cloudIsoUrl = initial.cloudIsoUrl,
        extraArgs = initial.extraArgs,
        createdAtMs = initial.createdAtMs,
    )

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(if (editingVm != null) "Edit VM" else "Create VM") },
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                SectionCard(title = "Architecture & operating system") {
                    Text("Architecture", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TargetArch.entries.forEach { target ->
                            ToggleButton(
                                checked = arch == target,
                                onCheckedChange = {
                                    arch = target
                                    cpuModel = target.defaultCpu
                                    vgaAdapter = target.defaultVga
                                    networkAdapter = target.defaultNetwork
                                    if (target == TargetArch.ARM64 || target == TargetArch.ARM) {
                                        storageBus = StorageBus.VIRTIO_SCSI
                                    }
                                },
                                shapes = ToggleButtonDefaults.shapes(),
                            ) {
                                Text(target.label)
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        arch.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        VmPreset.entries.forEach { option ->
                            ToggleButton(
                                checked = preset == option,
                                onCheckedChange = {
                                    applyPresetSpecs(option)
                                    if (editingVm == null) name = option.shortLabel
                                },
                                shapes = ToggleButtonDefaults.shapes(),
                            ) {
                                Text(option.shortLabel)
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Name") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            item {
                SectionCard(
                    title = "Boot image (.iso / .img / any)",
                    subtitle = "Supports .iso, .img, .raw, .qcow2, .vhd, .vhdx, .vmdk, .vdi",
                ) {
                    if (isInspectingIso) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            ContainedLoadingIndicator(modifier = Modifier.size(44.dp))
                            Text("Inspecting image header…", style = MaterialTheme.typography.titleSmall)
                        }
                    } else {
                        FilledTonalButton(
                            onClick = { isoPicker.launch(arrayOf("*/*")) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                        ) {
                            Icon(Icons.Rounded.FolderOpen, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(if (isoDisplayName.isBlank()) "Select .iso / .img / disk file" else "Change boot image")
                        }
                    }

                    if (inspectedIso != null || isoDisplayName.isNotBlank()) {
                        Spacer(Modifier.height(12.dp))
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                ShapeIconAvatar(
                                    polygon = MaterialShapes.Cookie6Sided,
                                    icon = Icons.Rounded.Album,
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    size = 42.dp,
                                    iconSize = 20.dp,
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = inspectedIso?.displayName ?: isoDisplayName,
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        if (isoSizeBytes > 0) InfoTag(formatBytes(isoSizeBytes))
                                        inspectedIso?.let { meta ->
                                            InfoTag(meta.detectedOs.label)
                                            if (meta.isIso9660Valid) InfoTag("ISO 9660")
                                            if (meta.isElToritoBootable) InfoTag("Bootable")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = isoPathOverride,
                        onValueChange = { isoPathOverride = it },
                        label = { Text("Local ISO path") },
                        placeholder = { Text("/sdcard/Download/image.iso") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            item {
                SectionCard(
                    title = "Virtual disk",
                    subtitle = "Sparse storage only grows as files are written",
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DiskFormat.entries.forEach { fmt ->
                            ToggleButton(
                                checked = diskFormat == fmt,
                                onCheckedChange = { diskFormat = fmt },
                                shapes = ToggleButtonDefaults.shapes(),
                            ) {
                                Text(fmt.label)
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Capacity", style = MaterialTheme.typography.titleSmall)
                        Text("${diskSizeGb.roundToInt()} GB", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    }
                    Slider(value = diskSizeGb, onValueChange = { diskSizeGb = it }, valueRange = 8f..128f)
                    FilledTonalButton(
                        onClick = {
                            val slug = QemuCommandBuilder.safeSlug(name.ifBlank { "vm" })
                            onCreateDisk(slug, diskSizeGb.roundToInt(), diskFormat) { created ->
                                diskPath = created.filePath
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                    ) {
                        Icon(Icons.Rounded.Storage, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Create ${diskSizeGb.roundToInt()} GB disk")
                    }

                    if (disks.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            disks.forEach { existing ->
                                ToggleButton(
                                    checked = diskPath == existing.filePath,
                                    onCheckedChange = {
                                        diskPath = existing.filePath
                                        diskFormat = existing.format
                                        diskSizeGb = existing.virtualSizeGb.toFloat()
                                    },
                                    shapes = ToggleButtonDefaults.shapes(),
                                ) {
                                    Text("${existing.name} (${existing.virtualSizeGb}G)")
                                }
                            }
                        }
                    }

                    if (diskPath.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.CheckCircle, null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                diskPath.substringAfterLast('/'),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.tertiary,
                            )
                        }
                    }
                }
            }

            item {
                SectionCard(title = "Memory & processor") {
                    FilledTonalButton(
                        onClick = { applyDeviceSpecsNow() },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            if (useDeviceSpecs) {
                                "Using device specs (${capabilities.recommendedCores} cores · ${capabilities.recommendedMaxRamMb} MB)"
                            } else {
                                "Use device specs for CPU & GPU (${capabilities.cpuCores} cores · ${capabilities.totalRamMb} MB)"
                            },
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    val displayRam = ramMb.roundToInt().coerceIn(1, maxRamSlider.roundToInt())
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Memory", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = if (displayRam >= 1024) "${String.format("%.2f", displayRam / 1024.0)} GB ($displayRam MB)" else "$displayRam MB",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Slider(
                        value = ramMb.coerceIn(1f, maxRamSlider),
                        onValueChange = {
                            val clamped = it.roundToInt().coerceIn(1, maxRamSlider.roundToInt())
                            ramMb = clamped.toFloat()
                            ramInputText = clamped.toString()
                        },
                        valueRange = 1f..maxRamSlider,
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf(1, 4, 8, 16, 32, 64, 128, 256, 512, 1024, 2048, 4096, 6144, 8192)
                            .filter { it <= maxRamSlider.roundToInt() }
                            .forEach { presetMb ->
                                val label = if (presetMb >= 1024) "${presetMb / 1024} GB" else "$presetMb MB"
                                ToggleButton(
                                    checked = displayRam == presetMb,
                                    onCheckedChange = {
                                        ramMb = presetMb.toFloat()
                                        ramInputText = presetMb.toString()
                                    },
                                    shapes = ToggleButtonDefaults.shapes(),
                                ) {
                                    Text(label)
                                }
                            }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = ramInputText,
                        onValueChange = { text ->
                            val digits = text.filter { it.isDigit() }
                            ramInputText = digits
                            digits.toIntOrNull()?.let { parsed ->
                                ramMb = parsed.coerceIn(1, maxRamSlider.roundToInt()).toFloat()
                            }
                        },
                        label = { Text("Exact RAM (MB, 1–${maxRamSlider.roundToInt()})") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Recommended max on this device: ${capabilities.recommendedMaxRamMb} MB · Use 16–64 MB for DOS / Win 95, 128 MB for Win 98.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("CPU cores", style = MaterialTheme.typography.titleSmall)
                        Text("${cpuCores.roundToInt()}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    }
                    Slider(
                        value = cpuCores,
                        onValueChange = { cpuCores = it },
                        valueRange = 1f..capabilities.cpuCores.toFloat().coerceAtLeast(1f),
                        steps = (capabilities.cpuCores - 2).coerceAtLeast(0),
                    )

                    Spacer(Modifier.height(12.dp))
                    Text("CPU model", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CpuModels.options.forEach { option ->
                            ToggleButton(
                                checked = cpuModel == option.qemuId,
                                onCheckedChange = { cpuModel = option.qemuId },
                                shapes = ToggleButtonDefaults.shapes(),
                            ) {
                                Text(option.label)
                            }
                        }
                    }
                    CpuModels.options.firstOrNull { it.qemuId == cpuModel }?.let { selected ->
                        Spacer(Modifier.height(4.dp))
                        Text(
                            selected.note,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Spacer(Modifier.height(12.dp))
                    Text("GPU / Graphics", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        VgaAdapter.entries.forEach { adapter ->
                            ToggleButton(
                                checked = vgaAdapter == adapter,
                                onCheckedChange = { vgaAdapter = adapter },
                                shapes = ToggleButtonDefaults.shapes(),
                            ) {
                                Text(adapter.label)
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Standard VGA works out of the box. VirtIO / QXL / VMware auto-fallback if optional Alpine display modules aren't installed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PerformanceProfile.entries.forEach { prof ->
                            ToggleButton(
                                checked = performanceProfile == prof,
                                onCheckedChange = { performanceProfile = prof },
                                shapes = ToggleButtonDefaults.shapes(),
                            ) {
                                Text(prof.label)
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        performanceProfile.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Signature M3 Expressive grouped switch rows (2dp gap, 24dp outer / 6dp inner corners)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Drivers & firmware",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BootFirmware.entries.forEach { fw ->
                            ToggleButton(
                                checked = firmware == fw,
                                onCheckedChange = { firmware = fw },
                                shapes = ToggleButtonDefaults.shapes(),
                            ) { Text(fw.label) }
                        }
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        BootOrderMode.entries.forEach { order ->
                            ToggleButton(
                                checked = bootOrderMode == order,
                                onCheckedChange = {
                                    bootOrderMode = order
                                    bootFromIsoFirst = (order == BootOrderMode.CD_FIRST)
                                },
                                shapes = ToggleButtonDefaults.shapes(),
                            ) { Text(order.label) }
                        }
                    }
                    ExpressiveGroupColumn {
                        ExpressiveSwitchRow(0, 7, "Boot into BIOS / Boot menu", "Shows extended 10s firmware menu on start (Esc/F2/F12)", bootToBios) { bootToBios = it }
                        ExpressiveSwitchRow(1, 7, "TPM 2.0", "Required for standard Windows 11 setup", enableTpm2) { enableTpm2 = it }
                        ExpressiveSwitchRow(2, 7, "Paravirtual drivers", "VirtIO balloon, RNG, serial & guest agent", enableAllDrivers) { enableAllDrivers = it }
                        ExpressiveSwitchRow(3, 7, "Sound card", "Live speaker audio via SB16 / ES1370 / AC97 / Intel HDA", enableAudio) { enableAudio = it }
                        ExpressiveSwitchRow(4, 7, "Virtual 56K modem (COM1)", "Simulates a Hayes AT modem for dial-up, BBS & HyperTerminal", enableModem) { enableModem = it }
                        ExpressiveSwitchRow(5, 7, "USB tablet pointer", "Modern OSes only (auto-uses PS/2 on DOS / Win 95 / 98)", enableUsbTablet) { enableUsbTablet = it }
                        ExpressiveSwitchRow(6, 7, "Boot from ISO first", "Turn off after installation finishes", bootFromIsoFirst) {
                            bootFromIsoFirst = it
                            bootOrderMode = if (it) BootOrderMode.CD_FIRST else BootOrderMode.DISK_FIRST
                        }
                    }
                }
            }

            item {
                SectionCard(
                    title = "Floppy disks & removables",
                    subtitle = "Attach floppy images (.img, .flp, .ima) or a removable USB flash drive",
                ) {
                    OutlinedTextField(
                        value = floppyAPath,
                        onValueChange = { floppyAPath = it },
                        label = { Text("Floppy A: (optional)") },
                        placeholder = { Text("/isos/dos_boot.img or /sdcard/Download/floppy.flp") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = floppyBPath,
                        onValueChange = { floppyBPath = it },
                        label = { Text("Floppy B: (optional)") },
                        placeholder = { Text("/isos/drivers.img") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = usbRemovablePath,
                        onValueChange = { usbRemovablePath = it },
                        label = { Text("USB removable drive (optional)") },
                        placeholder = { Text("/isos/usb_boot.img or /disks/stick.raw") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            item {
                TextButton(onClick = { showAdvanced = !showAdvanced }) {
                    Text(if (showAdvanced) "Hide advanced options" else "Show advanced options")
                }
                AnimatedVisibility(
                    visible = showAdvanced,
                    enter = expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeIn(),
                    exit = shrinkVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeOut(),
                ) {
                    SectionCard(title = "Controllers & command preview") {
                        Text("Storage bus", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StorageBus.entries.forEach { bus ->
                                ToggleButton(checked = storageBus == bus, onCheckedChange = { storageBus = bus }, shapes = ToggleButtonDefaults.shapes()) {
                                    Text(bus.label)
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text("Network", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NetworkAdapter.entries.forEach { nic ->
                                ToggleButton(checked = networkAdapter == nic, onCheckedChange = { networkAdapter = nic }, shapes = ToggleButtonDefaults.shapes()) {
                                    Text(nic.label)
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text("Graphics", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            VgaAdapter.entries.forEach { adapter ->
                                ToggleButton(checked = vgaAdapter == adapter, onCheckedChange = { vgaAdapter = adapter }, shapes = ToggleButtonDefaults.shapes()) {
                                    Text(adapter.label)
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text("Sound card", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AudioAdapter.entries.forEach { snd ->
                                ToggleButton(checked = audioAdapter == snd, onCheckedChange = { audioAdapter = snd }, shapes = ToggleButtonDefaults.shapes()) {
                                    Text(snd.label)
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            value = secondaryIsoPath,
                            onValueChange = { secondaryIsoPath = it },
                            label = { Text("Driver ISO (optional)") },
                            placeholder = { Text("/sdcard/Download/virtio-win.iso") },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(12.dp))
                        CodeSnippetBox(
                            label = "Generated runtime arguments",
                            code = buildCommandPreview(draftConfig),
                        )
                    }
                }
            }

            item {
                Button(
                    onClick = { onSaveVm(draftConfig) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                ) {
                    Icon(Icons.Rounded.Save, null, Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (editingVm != null) "Save changes" else "Save VM", style = MaterialTheme.typography.labelLarge)
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun ExpressiveSwitchRow(
    index: Int,
    count: Int,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    ExpressiveGroupRow(
        index = index,
        count = count,
        onClick = { onCheckedChange(!checked) },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(12.dp))
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}
