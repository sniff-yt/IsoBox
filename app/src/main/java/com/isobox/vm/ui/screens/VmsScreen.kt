package com.isobox.vm.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.isobox.vm.data.DeviceCapabilities
import com.isobox.vm.data.VmConfig
import com.isobox.vm.data.VmPreset
import com.isobox.vm.data.VmStatus
import com.isobox.vm.data.formatBytes
import com.isobox.vm.ui.components.InfoTag
import com.isobox.vm.ui.components.SectionCard
import com.isobox.vm.ui.components.ShapeIconAvatar
import com.isobox.vm.ui.components.StatusPill

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun VmsScreen(
    vms: List<VmConfig>,
    activeVm: VmConfig?,
    vmStatus: VmStatus,
    capabilities: DeviceCapabilities,
    buildScript: (VmConfig) -> String,
    onOpenWorkshop: () -> Unit,
    onCreateNew: () -> Unit,
    onQuickCreate: (VmPreset) -> Unit,
    onStartVm: (VmConfig) -> Unit,
    onStopVm: () -> Unit,
    onOpenDisplay: () -> Unit,
    onEditVm: (VmConfig) -> Unit,
    onDeleteVm: (VmConfig) -> Unit,
) {
    var deleteDialogVm by remember { mutableStateOf<VmConfig?>(null) }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text("Virtual Machines") },
                subtitle = { Text("IsoBox") },
                actions = {
                    IconButton(onClick = onOpenWorkshop) {
                        Icon(Icons.Rounded.Build, contentDescription = "3D PC Lab")
                    }
                },
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onCreateNew,
                shape = RoundedCornerShape(20.dp),
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text("New VM") },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Surface(
                    onClick = onOpenWorkshop,
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        ShapeIconAvatar(
                            polygon = MaterialShapes.Cookie6Sided,
                            icon = Icons.Rounded.Build,
                            containerColor = MaterialTheme.colorScheme.primary,
                            iconTint = MaterialTheme.colorScheme.onPrimary,
                            size = 48.dp,
                            iconSize = 24.dp,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "3D PC Building & Repair Lab",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Text(
                                "Interactive 3D case, parts tray, cables, networking, BIOS & diagnostics",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                            )
                        }
                    }
                }
            }
            // Expressive Device Hero Card
            item {
                val heroBg = if (capabilities.hasKvmAccess) {
                    MaterialTheme.colorScheme.tertiaryContainer
                } else {
                    MaterialTheme.colorScheme.secondaryContainer
                }
                val heroFg = if (capabilities.hasKvmAccess) {
                    MaterialTheme.colorScheme.onTertiaryContainer
                } else {
                    MaterialTheme.colorScheme.onSecondaryContainer
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(28.dp),
                    color = heroBg,
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            ShapeIconAvatar(
                                polygon = MaterialShapes.SoftBurst,
                                icon = Icons.Rounded.Speed,
                                containerColor = heroFg.copy(alpha = 0.14f),
                                iconTint = heroFg,
                                size = 54.dp,
                                iconSize = 26.dp,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (capabilities.hasKvmAccess) {
                                        "KVM hardware acceleration"
                                    } else {
                                        "Multi-threaded software mode"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = heroFg,
                                )
                                Text(
                                    text = if (capabilities.hasKvmAccess) {
                                        "Direct hardware virtualization is active."
                                    } else {
                                        "Android doesn't expose /dev/kvm on this device."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = heroFg.copy(alpha = 0.85f),
                                )
                            }
                        }

                        Spacer(Modifier.height(14.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            InfoTag(
                                "${String.format("%.1f", capabilities.totalRamMb / 1024.0)} GB RAM",
                                containerColor = heroFg.copy(alpha = 0.12f),
                                contentColor = heroFg,
                            )
                            InfoTag(
                                "${capabilities.cpuCores} cores",
                                containerColor = heroFg.copy(alpha = 0.12f),
                                contentColor = heroFg,
                            )
                            InfoTag(
                                capabilities.primaryAbi,
                                containerColor = heroFg.copy(alpha = 0.12f),
                                contentColor = heroFg,
                            )
                            InfoTag(
                                "${String.format("%.1f", capabilities.freeStorageGb)} GB free",
                                containerColor = heroFg.copy(alpha = 0.12f),
                                contentColor = heroFg,
                            )
                        }
                    }
                }
            }

            // Active VM Banner with Expressive Wavy Progress
            if (activeVm != null && (vmStatus == VmStatus.RUNNING || vmStatus == VmStatus.STARTING || vmStatus == VmStatus.PAUSED)) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = activeVm.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                    Text(
                                        text = "${vmStatus.label} · ${activeVm.ramMb} MB · ${activeVm.cpuCores} vCPU",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                                    )
                                }
                                Button(onClick = onOpenDisplay) {
                                    Text("Open")
                                }
                            }
                            if (vmStatus == VmStatus.STARTING) {
                                Spacer(Modifier.height(12.dp))
                                LinearWavyProgressIndicator(
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }

            if (vms.isEmpty()) {
                item {
                    SectionCard(
                        title = "No virtual machines yet",
                        subtitle = "Create a VM from an ISO image or start with a preset.",
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = onCreateNew,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp),
                            ) {
                                Icon(Icons.Rounded.Album, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Import ISO")
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                FilledTonalButton(
                                    onClick = { onQuickCreate(VmPreset.WINDOWS_11) },
                                    modifier = Modifier.weight(1f),
                                ) { Text("Windows 11") }
                                FilledTonalButton(
                                    onClick = { onQuickCreate(VmPreset.WINDOWS_10) },
                                    modifier = Modifier.weight(1f),
                                ) { Text("Windows 10") }
                            }
                        }
                    }
                }
            } else {
                items(vms, key = { it.id }) { vm ->
                    val isThisActive = activeVm?.id == vm.id &&
                        (vmStatus == VmStatus.RUNNING || vmStatus == VmStatus.STARTING || vmStatus == VmStatus.PAUSED)

                    ExpressiveVmCard(
                        vm = vm,
                        status = if (isThisActive) vmStatus else VmStatus.STOPPED,
                        modifier = Modifier.animateItem(
                            placementSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                        ),
                        onStart = { onStartVm(vm) },
                        onStop = onStopVm,
                        onOpenDisplay = onOpenDisplay,
                        onEdit = { onEditVm(vm) },
                        onDelete = { deleteDialogVm = vm },
                    )
                }
            }
        }
    }

    deleteDialogVm?.let { vm ->
        AlertDialog(
            onDismissRequest = { deleteDialogVm = null },
            title = { Text("Remove ${vm.name}?") },
            text = {
                Text("This deletes the VM profile. Your ISO and virtual disk files remain in Settings.")
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        onDeleteVm(vm)
                        deleteDialogVm = null
                    },
                ) { Text("Remove") }
            },
            dismissButton = {
                TextButton(onClick = { deleteDialogVm = null }) { Text("Cancel") }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
private fun ExpressiveVmCard(
    vm: VmConfig,
    status: VmStatus,
    modifier: Modifier = Modifier,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onOpenDisplay: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val (shapePolygon, icon) = when (vm.preset) {
        VmPreset.ANDROID_17_PC -> MaterialShapes.Cookie9Sided to Icons.Rounded.PhoneAndroid
        VmPreset.LINUX_MODERN -> MaterialShapes.Clover4Leaf to Icons.Rounded.Terminal
        VmPreset.WINDOWS_11 -> MaterialShapes.Cookie4Sided to Icons.Rounded.DesktopWindows
        VmPreset.WINDOWS_10 -> MaterialShapes.Sunny to Icons.Rounded.DesktopWindows
        else -> MaterialShapes.Pentagon to Icons.Rounded.DesktopWindows
    }
    val (pillBg, pillFg) = when (status) {
        VmStatus.RUNNING -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        VmStatus.STARTING -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        VmStatus.PAUSED -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        VmStatus.ERROR -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        VmStatus.STOPPED -> MaterialTheme.colorScheme.surfaceContainerHigh to MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ShapeIconAvatar(
                    polygon = shapePolygon,
                    icon = icon,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                    size = 52.dp,
                    iconSize = 24.dp,
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = vm.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${vm.ramMb} MB · ${vm.cpuCores} vCPU · ${vm.diskSizeGb} GB ${vm.diskFormat.extension.uppercase()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                StatusPill(label = status.label, containerColor = pillBg, contentColor = pillFg)
            }

            Spacer(Modifier.height(12.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                InfoTag(vm.preset.shortLabel)
                InfoTag(vm.performanceProfile.label)
                if (vm.enableAllDrivers) InfoTag("VirtIO drivers")
                if (vm.enableTpm2) InfoTag("TPM 2.0")
            }

            if (vm.isoDisplayName.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = buildString {
                        append(vm.isoDisplayName)
                        if (vm.isoSizeBytes > 0) append(" · ${formatBytes(vm.isoSizeBytes)}")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (status == VmStatus.RUNNING || status == VmStatus.STARTING || status == VmStatus.PAUSED) {
                    Button(
                        onClick = onOpenDisplay,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                    ) {
                        Text("Open Console")
                    }
                    FilledTonalIconButton(
                        onClick = onStop,
                        modifier = Modifier.size(48.dp),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        ),
                    ) {
                        Icon(Icons.Rounded.Stop, "Stop")
                    }
                } else {
                    Button(
                        onClick = onStart,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, null, Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Start")
                    }
                }
                FilledTonalIconButton(
                    onClick = onEdit,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(Icons.Rounded.Edit, "Edit")
                }
                FilledTonalIconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(48.dp),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) {
                    Icon(Icons.Rounded.DeleteOutline, "Delete")
                }
            }
        }
    }
}
