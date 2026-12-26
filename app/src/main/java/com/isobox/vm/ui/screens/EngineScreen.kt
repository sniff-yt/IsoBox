package com.isobox.vm.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.isobox.vm.data.DeviceCapabilities
import com.isobox.vm.data.DiskFormat
import com.isobox.vm.data.LogEntry
import com.isobox.vm.data.LogLevel
import com.isobox.vm.data.RuntimeEnvironmentStatus
import com.isobox.vm.data.VirtualDiskInfo
import com.isobox.vm.data.formatBytes
import com.isobox.vm.ui.components.ExpressiveGroupColumn
import com.isobox.vm.ui.components.ExpressiveGroupRow
import com.isobox.vm.ui.components.ShapeIconAvatar
import com.isobox.vm.ui.components.StatusPill
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun EngineScreen(
    capabilities: DeviceCapabilities,
    runtimeStatus: RuntimeEnvironmentStatus,
    disks: List<VirtualDiskInfo>,
    sharedFolderPath: String,
    sharedFiles: List<java.io.File>,
    logs: List<LogEntry>,
    onRefresh: () -> Unit,
    onImportAsset: (Uri, String, Boolean) -> Unit,
    onAddSharedFile: (Uri) -> Unit,
    onDeleteSharedFile: (java.io.File) -> Unit,
    onCreateDisk: (String, Int, DiskFormat) -> Unit,
    onDeleteDisk: (VirtualDiskInfo) -> Unit,
    onClearLogs: () -> Unit,
) {
    var pendingTargetName by remember { mutableStateOf("qemu-system-x86_64") }
    var pendingExecutable by remember { mutableStateOf(false) }
    var showCreateDiskDialog by remember { mutableStateOf(false) }
    var showLogs by remember { mutableStateOf(false) }

    val fileImporter = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            onImportAsset(uri, pendingTargetName, pendingExecutable)
        }
    }

    val sharedFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            onAddSharedFile(uri)
        }
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text("Settings") },
                actions = {
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Rounded.Refresh, "Refresh")
                    }
                },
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
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // Device & Acceleration (Grouped Expressive List)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GroupSectionHeader("Device & acceleration")
                    ExpressiveGroupColumn {
                        GroupInfoRow(0, 6, "Device", capabilities.deviceModel)
                        GroupInfoRow(1, 6, "CPU", "${capabilities.cpuCores} cores (${capabilities.primaryAbi})")
                        GroupInfoRow(2, 6, "Memory", "${String.format("%.1f", capabilities.totalRamMb / 1024.0)} GB total")
                        GroupInfoRow(
                            3,
                            6,
                            "KVM (/dev/kvm)",
                            if (capabilities.hasKvmAccess) "Active (hardware virt)" else "Blocked by Android kernel",
                        )
                        GroupInfoRow(
                            4,
                            6,
                            "VirGL 3D GPU",
                            if (capabilities.hasVirglSupport) "Available (host DRI)" else if (capabilities.hasDriRenderNode) "DRI present, no QEMU GL module" else "Not exposed (non-root Android)",
                        )
                        GroupInfoRow(
                            5,
                            6,
                            "Accelerator",
                            if (capabilities.hasKvmAccess) "KVM + host CPU" else "Multi-thread TCG + 512M TB cache",
                        )
                    }
                }
            }

            // Runtime Files (Grouped Expressive List)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GroupSectionHeader("Embedded runtime files")
                    ExpressiveGroupColumn {
                        ExpressiveRuntimeRow(0, 4, "qemu-system-x86_64", "x86_64 runtime binary (ARM64)", runtimeStatus.qemuBinaryReady) {
                            pendingTargetName = "qemu-system-x86_64"
                            pendingExecutable = true
                            fileImporter.launch(arrayOf("*/*"))
                        }
                        ExpressiveRuntimeRow(1, 4, "OVMF_CODE.fd", "UEFI firmware for Windows 11", runtimeStatus.ovmfCodeReady) {
                            pendingTargetName = "OVMF_CODE.fd"
                            pendingExecutable = false
                            fileImporter.launch(arrayOf("*/*"))
                        }
                        ExpressiveRuntimeRow(2, 4, "OVMF_VARS.fd", "UEFI variables template", runtimeStatus.ovmfVarsReady) {
                            pendingTargetName = "OVMF_VARS.fd"
                            pendingExecutable = false
                            fileImporter.launch(arrayOf("*/*"))
                        }
                        ExpressiveRuntimeRow(3, 4, "virtio-win.iso", "Windows VirtIO driver pack", runtimeStatus.virtioIsoReady) {
                            pendingTargetName = "virtio-win.iso"
                            pendingExecutable = false
                            fileImporter.launch(arrayOf("*/*"))
                        }
                    }
                }
            }

            // Where to install QEMU & VirtIO drivers
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GroupSectionHeader("QEMU, GPUs & VirtIO driver pack")
                    ExpressiveGroupColumn {
                        ExpressiveGroupRow(index = 0, count = 4) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Option 1: Built-in Alpine Terminal (recommended)", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "IsoBox bundles PRoot for arm64-v8a. Open the Terminal tab and run:",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                com.isobox.vm.ui.components.CodeSnippetBox(
                                    label = "Run in IsoBox Terminal",
                                    code = "apk update && apk add --no-cache qemu-system-x86_64 qemu-img curl",
                                )
                            }
                        }
                        ExpressiveGroupRow(index = 1, count = 4) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Install VirtIO driver pack (Windows)", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Downloads the official Fedora virtio-win.iso into /firmware/ for VirtIO SCSI, Network, Balloon, RNG & GPU drivers:",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                com.isobox.vm.ui.components.CodeSnippetBox(
                                    label = "Run in IsoBox Terminal",
                                    code = "mkdir -p /firmware && curl -L -C - -o /firmware/virtio-win.iso https://fedorapeople.org/groups/virt/virtio-win/direct-downloads/stable-virtio/virtio-win.iso",
                                )
                            }
                        }
                        ExpressiveGroupRow(index = 2, count = 4) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Optional GPU & 9p modules (Alpine)", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Unlocks VirtIO GPU, QXL, VMware SVGA, and 9p read/write shared folders inside Alpine QEMU:",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                com.isobox.vm.ui.components.CodeSnippetBox(
                                    label = "Run in IsoBox Terminal",
                                    code = "apk update && apk add --no-cache qemu-hw-display-virtio-vga qemu-hw-display-qxl qemu-hw-display-vmware-svga qemu-hw-9p",
                                )
                            }
                        }
                        ExpressiveGroupRow(index = 3, count = 4) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Option 2: Termux app (external fallback)", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "If your phone isn't arm64-v8a, run this inside the Termux app (F-Droid build):",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                com.isobox.vm.ui.components.CodeSnippetBox(
                                    label = "Run in Termux app",
                                    code = "pkg update -y && pkg install -y qemu-system-x86-64-headless qemu-utils edk2-ovmf swtpm",
                                )
                            }
                        }
                    }
                }
            }

            // Shared folder (visible inside VMs)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GroupSectionHeader("Shared folder (${sharedFiles.size})")
                        FilledTonalButton(
                            onClick = { sharedFilePicker.launch(arrayOf("*/*")) },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        ) {
                            Icon(Icons.Rounded.Add, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add file")
                        }
                    }
                    ExpressiveGroupColumn {
                        ExpressiveGroupRow(index = 0, count = if (sharedFiles.isEmpty()) 2 else 1 + sharedFiles.size) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    "Files here appear automatically as a USB drive inside any VM (and /shared for 9p Linux mounts).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = sharedFolderPath,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                com.isobox.vm.ui.components.CodeSnippetBox(
                                    label = "Mount in Linux / Alpine (USB or 9p)",
                                    code = "mkdir -p /mnt/shared && (mount /dev/sda1 /mnt/shared 2>/dev/null || mount /dev/sda /mnt/shared 2>/dev/null || mount -t 9p -o trans=virtio,version=9p2000.L shared /mnt/shared)",
                                )
                            }
                        }
                        if (sharedFiles.isEmpty()) {
                            ExpressiveGroupRow(index = 1, count = 2) {
                                Text(
                                    "No shared files yet — tap Add file to copy files from your phone into the VM.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        } else {
                            sharedFiles.forEachIndexed { idx, file ->
                                ExpressiveGroupRow(index = idx + 1, count = 1 + sharedFiles.size) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(file.name, style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                formatBytes(file.length()),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        IconButton(onClick = { onDeleteSharedFile(file) }) {
                                            Icon(Icons.Rounded.DeleteOutline, "Delete", tint = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Virtual Disks
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GroupSectionHeader("Virtual disks (${disks.size})")
                        FilledTonalButton(
                            onClick = { showCreateDiskDialog = true },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        ) {
                            Icon(Icons.Rounded.Add, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Create")
                        }
                    }
                    if (disks.isEmpty()) {
                        ExpressiveGroupRow(index = 0, count = 1) {
                            Text(
                                "No virtual disks yet.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        ExpressiveGroupColumn {
                            disks.forEachIndexed { idx, disk ->
                                ExpressiveGroupRow(index = idx, count = disks.size) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        ShapeIconAvatar(
                                            polygon = MaterialShapes.Pill,
                                            icon = Icons.Rounded.Storage,
                                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                            iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                                            size = 42.dp,
                                            iconSize = 20.dp,
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(disk.name, style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                "${disk.virtualSizeGb} GB virtual · ${formatBytes(disk.actualSizeBytes)} used",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        IconButton(onClick = { onDeleteDisk(disk) }) {
                                            Icon(Icons.Rounded.DeleteOutline, "Delete", tint = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Expandable Logs
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = { showLogs = !showLogs }) {
                        Text(if (showLogs) "Hide runtime logs (${logs.size})" else "Show runtime logs (${logs.size})")
                    }
                    if (showLogs && logs.isNotEmpty()) {
                        TextButton(onClick = onClearLogs) { Text("Clear") }
                    }
                }
                AnimatedVisibility(
                    visible = showLogs,
                    enter = expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeIn(),
                    exit = shrinkVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeOut(),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (logs.isEmpty()) {
                            Text(
                                "No logs recorded yet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp),
                            )
                        } else {
                            logs.takeLast(40).reversed().forEach { entry ->
                                val tint = if (entry.level == LogLevel.ERROR) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                ) {
                                    Text(
                                        text = "[${entry.tag}] ${entry.message}",
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        color = tint,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    if (showCreateDiskDialog) {
        var name by remember { mutableStateOf("disk") }
        var sizeGb by remember { mutableFloatStateOf(40f) }
        var format by remember { mutableStateOf(DiskFormat.QCOW2) }

        AlertDialog(
            onDismissRequest = { showCreateDiskDialog = false },
            title = { Text("Create virtual disk") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Name") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DiskFormat.entries.forEach { f ->
                            ToggleButton(
                                checked = format == f,
                                onCheckedChange = { format = f },
                                shapes = ToggleButtonDefaults.shapes(),
                            ) { Text(f.label) }
                        }
                    }
                    Text("${sizeGb.roundToInt()} GB", style = MaterialTheme.typography.titleSmall)
                    Slider(value = sizeGb, onValueChange = { sizeGb = it }, valueRange = 4f..128f)
                }
            },
            confirmButton = {
                Button(onClick = {
                    onCreateDisk(name, sizeGb.roundToInt(), format)
                    showCreateDiskDialog = false
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDiskDialog = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun GroupSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 8.dp),
    )
}

@Composable
private fun GroupInfoRow(index: Int, count: Int, label: String, value: String) {
    ExpressiveGroupRow(index = index, count = count) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(12.dp))
            Text(value, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun ExpressiveRuntimeRow(
    index: Int,
    count: Int,
    title: String,
    subtitle: String,
    ready: Boolean,
    onImport: () -> Unit,
) {
    ExpressiveGroupRow(index = index, count = count, onClick = onImport) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(title, style = MaterialTheme.typography.titleSmall)
                    if (ready) {
                        StatusPill(
                            label = "Ready",
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    }
                }
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(8.dp))
            FilledTonalIconButton(
                onClick = onImport,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = if (ready) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.primaryContainer,
                    contentColor = if (ready) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                ),
            ) {
                Icon(if (ready) Icons.Rounded.CheckCircle else Icons.Rounded.UploadFile, contentDescription = "Import $title")
            }
        }
    }
}
