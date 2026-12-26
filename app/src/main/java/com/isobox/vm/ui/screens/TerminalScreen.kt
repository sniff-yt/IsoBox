package com.isobox.vm.ui.screens

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.isobox.vm.engine.AlpineStatus
import com.isobox.vm.engine.TerminalLine
import com.isobox.vm.engine.TerminalShellMode
import com.isobox.vm.ui.components.StatusPill
import com.isobox.vm.ui.components.copyToClipboard

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TerminalScreen(
    lines: List<TerminalLine>,
    isRunning: Boolean,
    cwdLabel: String,
    mode: TerminalShellMode,
    alpineStatus: AlpineStatus,
    onSetMode: (TerminalShellMode) -> Unit,
    onResetAlpine: () -> Unit,
    onRunCommand: (String) -> Unit,
    onStop: () -> Unit,
    onClear: () -> Unit,
) {
    val context = LocalContext.current
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(lines.size) {
        if (lines.isNotEmpty()) {
            listState.animateScrollToItem(lines.lastIndex)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column {
                            Text("Alpine Terminal")
                            Text(
                                text = cwdLabel,
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        StatusPill(
                            label = if (alpineStatus.installed) "v${alpineStatus.version}" else "Setup",
                            containerColor = if (alpineStatus.canExecProot) {
                                MaterialTheme.colorScheme.tertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.primaryContainer
                            },
                            contentColor = if (alpineStatus.canExecProot) {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            },
                        )
                    }
                },
                actions = {
                    if (isRunning) {
                        FilledTonalIconButton(
                            onClick = onStop,
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            ),
                        ) {
                            Icon(Icons.Rounded.Stop, "Stop")
                        }
                    }
                    IconButton(onClick = onResetAlpine) {
                        Icon(Icons.Rounded.Refresh, "Reset Alpine rootfs")
                    }
                    IconButton(onClick = onClear) {
                        Icon(Icons.Rounded.DeleteSweep, "Clear")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (isRunning) {
                LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            // Shell mode switch (Alpine Linux vs Android sh)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TerminalShellMode.entries.forEach { shellMode ->
                    ToggleButton(
                        checked = mode == shellMode,
                        onCheckedChange = { onSetMode(shellMode) },
                        shapes = ToggleButtonDefaults.shapes(),
                    ) {
                        Text(shellMode.label)
                    }
                }
            }

            // Quick Alpine & download chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SuggestionChip(
                    onClick = { onRunCommand("cat /etc/os-release && echo '---' && cat /etc/alpine-release") },
                    label = { Text("OS info") },
                )
                SuggestionChip(
                    onClick = { onRunCommand("apk update && apk add --no-cache qemu-system-x86_64 qemu-img curl") },
                    label = { Text("Install QEMU (apk)") },
                )
                SuggestionChip(
                    onClick = {
                        copyToClipboard(
                            context,
                            "Termux QEMU command",
                            "pkg update -y && pkg install -y qemu-system-x86-64-headless qemu-utils edk2-ovmf swtpm proot-distro",
                        )
                    },
                    label = { Text("Copy Termux cmd") },
                )
                SuggestionChip(
                    onClick = { onRunCommand("ls -la /firmware /isos /disks") },
                    label = { Text("List files") },
                )
                SuggestionChip(
                    onClick = { onRunCommand("curl -L -C - -o /isos/TinyCore-current.iso http://tinycorelinux.net/16.x/x86/release/TinyCore-current.iso") },
                    label = { Text("Get TinyCore (25 MB)") },
                )
                SuggestionChip(
                    onClick = { onRunCommand("curl -L -C - -o /isos/alpine-virt-3.21.3-x86_64.iso https://dl-cdn.alpinelinux.org/alpine/v3.21/releases/x86_64/alpine-virt-3.21.3-x86_64.iso") },
                    label = { Text("Get Alpine ISO (66 MB)") },
                )
                SuggestionChip(
                    onClick = { onRunCommand("curl -L -C - -o /firmware/virtio-win.iso https://fedorapeople.org/groups/virt/virtio-win/direct-downloads/stable-virtio/virtio-win.iso") },
                    label = { Text("Get VirtIO ISO") },
                )
                SuggestionChip(
                    onClick = { onRunCommand("ls -la /dev/kvm 2>&1 || true") },
                    label = { Text("Check KVM") },
                )
            }

            Spacer(Modifier.height(6.dp))

            // Clean M3 Expressive output surface
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
            ) {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    items(lines) { line ->
                        val color = when {
                            line.isError -> MaterialTheme.colorScheme.error
                            line.isCommand -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.onSurface
                        }
                        Text(
                            text = line.text,
                            color = color,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = if (line.isCommand) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text("Enter Alpine / shell command…") },
                    singleLine = true,
                    shape = RoundedCornerShape(999.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (input.isNotBlank()) {
                                onRunCommand(input)
                                input = ""
                            }
                        },
                    ),
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = {
                        if (input.isNotBlank()) {
                            onRunCommand(input)
                            input = ""
                        }
                    },
                    contentPadding = PaddingValues(14.dp),
                    modifier = Modifier.size(52.dp),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, "Run")
                }
            }
        }
    }
}
