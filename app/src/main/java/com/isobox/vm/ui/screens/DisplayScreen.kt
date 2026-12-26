package com.isobox.vm.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.DesktopAccessDisabled
import androidx.compose.material.icons.rounded.DeveloperBoard
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Mouse
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.ZoomOutMap
import androidx.compose.material3.Button
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.isobox.vm.data.LogEntry
import com.isobox.vm.data.LogLevel
import com.isobox.vm.data.VmConfig
import com.isobox.vm.data.VmStatus
import com.isobox.vm.service.VmProcessManager
import com.isobox.vm.ui.components.ExpressiveGroupColumn
import com.isobox.vm.ui.components.ExpressiveGroupRow
import com.isobox.vm.ui.components.ShapeIconAvatar
import com.isobox.vm.ui.components.copyToClipboard
import com.isobox.vm.vnc.DisplayKeyMapper
import com.isobox.vm.vnc.RfbClient
import com.isobox.vm.vnc.VncState
import com.isobox.vm.vnc.X11Keysyms
import kotlin.math.roundToInt

private const val IME_SENTINEL = "\u200B"

private fun mapTapToFramebuffer(
    tap: Offset,
    viewW: Float,
    viewH: Float,
    fbW: Float,
    fbH: Float,
    scale: Float,
    panOffset: Offset,
): Pair<Float, Float> {
    val safeFbW = fbW.coerceAtLeast(1f)
    val safeFbH = fbH.coerceAtLeast(1f)
    val fitScale = minOf(viewW / safeFbW, viewH / safeFbH) * scale
    val drawW = safeFbW * fitScale
    val drawH = safeFbH * fitScale
    val left = (viewW - drawW) / 2f + panOffset.x
    val top = (viewH - drawH) / 2f + panOffset.y
    val gx = ((tap.x - left) / fitScale).coerceIn(0f, safeFbW - 1f)
    val gy = ((tap.y - top) / fitScale).coerceIn(0f, safeFbH - 1f)
    return gx to gy
}

private fun clampPan(
    rawPan: Offset,
    viewW: Float,
    viewH: Float,
    fbW: Float,
    fbH: Float,
    scale: Float,
): Offset {
    if (scale <= 1.01f) return Offset.Zero
    val safeFbW = fbW.coerceAtLeast(1f)
    val safeFbH = fbH.coerceAtLeast(1f)
    val fitScale = minOf(viewW / safeFbW, viewH / safeFbH) * scale
    val maxPanX = ((safeFbW * fitScale - viewW) / 2f).coerceAtLeast(0f) + viewW * 0.12f
    val maxPanY = ((safeFbH * fitScale - viewH) / 2f).coerceAtLeast(0f) + viewH * 0.12f
    return Offset(
        x = rawPan.x.coerceIn(-maxPanX, maxPanX),
        y = rawPan.y.coerceIn(-maxPanY, maxPanY),
    )
}

/**
 * Embedded Material 3 Expressive console.
 * Uses a floating pill HorizontalFloatingToolbar over a full-bleed framebuffer surface
 * connected via a private Unix domain socket inside the app sandbox.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DisplayScreen(
    activeVm: VmConfig?,
    vmStatus: VmStatus,
    vncState: VncState,
    frameVersion: Long,
    logs: List<LogEntry>,
    vncClient: RfbClient,
    processManager: VmProcessManager,
    isFullscreen: Boolean,
    isLandscape: Boolean,
    onToggleFullscreen: () -> Unit,
    onToggleLandscapeFullscreen: () -> Unit,
    onGoToVms: () -> Unit,
    onGoToTerminal: () -> Unit,
    onGoToSettings: () -> Unit,
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    var showKeyboard by remember { mutableStateOf(false) }
    var showPowerSheet by remember { mutableStateOf(false) }
    var directTouchMode by remember { mutableStateOf(true) }
    var useSystemKeyboard by remember { mutableStateOf(false) }
    var cursorX by remember { mutableFloatStateOf(320f) }
    var cursorY by remember { mutableFloatStateOf(240f) }
    var textToSend by remember { mutableStateOf("") }
    var liveImeValue by remember { mutableStateOf(TextFieldValue(IME_SENTINEL, TextRange(1))) }
    val canvasFocusRequester = remember { FocusRequester() }
    val systemImeFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(vncState is VncState.Connected) {
        if (vncState is VncState.Connected) {
            runCatching { canvasFocusRequester.requestFocus() }
        }
    }

    LaunchedEffect(showKeyboard, useSystemKeyboard) {
        if (showKeyboard && useSystemKeyboard) {
            runCatching { systemImeFocusRequester.requestFocus() }
            keyboardController?.show()
        } else {
            keyboardController?.hide()
        }
    }

    Scaffold(
        containerColor = if (isFullscreen) Color.Black else MaterialTheme.colorScheme.surfaceContainerLow,
    ) { innerPadding ->
        Box(
            modifier = if (isFullscreen) {
                Modifier.fillMaxSize()
            } else {
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            },
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(
                            if (vncState is VncState.Connected || isFullscreen) Color.Black else MaterialTheme.colorScheme.surfaceContainerLow,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    when (vncState) {
                        is VncState.Connected -> {
                            Canvas(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .focusRequester(canvasFocusRequester)
                                    .focusable()
                                    .onKeyEvent { keyEvent ->
                                        val native = keyEvent.nativeKeyEvent
                                        val ks = DisplayKeyMapper.toX11Keysym(native.keyCode, native.unicodeChar)
                                            ?: return@onKeyEvent false
                                        when (keyEvent.type) {
                                            KeyEventType.KeyDown -> {
                                                val mods = mutableListOf<Int>()
                                                if (keyEvent.isCtrlPressed) mods.add(X11Keysyms.CONTROL_L)
                                                if (keyEvent.isAltPressed) mods.add(X11Keysyms.ALT_L)
                                                if (keyEvent.isShiftPressed && native.unicodeChar == 0) mods.add(X11Keysyms.SHIFT_L)
                                                if (mods.isEmpty()) {
                                                    vncClient.sendKey(ks, true)
                                                } else {
                                                    mods.forEach { vncClient.sendKey(it, true) }
                                                    vncClient.sendKey(ks, true)
                                                }
                                                true
                                            }
                                            KeyEventType.KeyUp -> {
                                                vncClient.sendKey(ks, false)
                                                if (keyEvent.isCtrlPressed) vncClient.sendKey(X11Keysyms.CONTROL_L, false)
                                                if (keyEvent.isAltPressed) vncClient.sendKey(X11Keysyms.ALT_L, false)
                                                if (keyEvent.isShiftPressed && native.unicodeChar == 0) vncClient.sendKey(X11Keysyms.SHIFT_L, false)
                                                true
                                            }
                                            else -> false
                                        }
                                    }
                                    .pointerInput(directTouchMode, scale, panOffset) {
                                        detectTransformGestures { _, pan, zoom, _ ->
                                            val fbW = vncClient.currentWidth.takeIf { it > 0 }?.toFloat() ?: vncState.width.toFloat().coerceAtLeast(1f)
                                            val fbH = vncClient.currentHeight.takeIf { it > 0 }?.toFloat() ?: vncState.height.toFloat().coerceAtLeast(1f)
                                            if (!directTouchMode && zoom == 1f) {
                                                cursorX = (cursorX + pan.x * 1.55f).coerceIn(0f, fbW - 1f)
                                                cursorY = (cursorY + pan.y * 1.55f).coerceIn(0f, fbH - 1f)
                                                vncClient.sendPointer(cursorX.roundToInt(), cursorY.roundToInt(), 0)
                                            } else {
                                                val newScale = (scale * zoom).coerceIn(1f, 4f)
                                                scale = newScale
                                                panOffset = clampPan(
                                                    rawPan = if (newScale > 1f) panOffset + pan else Offset.Zero,
                                                    viewW = size.width.toFloat(),
                                                    viewH = size.height.toFloat(),
                                                    fbW = fbW,
                                                    fbH = fbH,
                                                    scale = newScale,
                                                )
                                            }
                                        }
                                    }
                                    .pointerInput(directTouchMode, scale, panOffset) {
                                        detectTapGestures(
                                            onTap = { tap ->
                                                runCatching { canvasFocusRequester.requestFocus() }
                                                val fbW = vncClient.currentWidth.takeIf { it > 0 }?.toFloat() ?: vncState.width.toFloat().coerceAtLeast(1f)
                                                val fbH = vncClient.currentHeight.takeIf { it > 0 }?.toFloat() ?: vncState.height.toFloat().coerceAtLeast(1f)
                                                if (directTouchMode) {
                                                    val (gx, gy) = mapTapToFramebuffer(tap, size.width.toFloat(), size.height.toFloat(), fbW, fbH, scale, panOffset)
                                                    cursorX = gx
                                                    cursorY = gy
                                                }
                                                vncClient.sendClick(cursorX.roundToInt(), cursorY.roundToInt(), 1)
                                            },
                                            onDoubleTap = { tap ->
                                                runCatching { canvasFocusRequester.requestFocus() }
                                                val fbW = vncClient.currentWidth.takeIf { it > 0 }?.toFloat() ?: vncState.width.toFloat().coerceAtLeast(1f)
                                                val fbH = vncClient.currentHeight.takeIf { it > 0 }?.toFloat() ?: vncState.height.toFloat().coerceAtLeast(1f)
                                                if (directTouchMode) {
                                                    val (gx, gy) = mapTapToFramebuffer(tap, size.width.toFloat(), size.height.toFloat(), fbW, fbH, scale, panOffset)
                                                    cursorX = gx
                                                    cursorY = gy
                                                }
                                                vncClient.sendDoubleClick(cursorX.roundToInt(), cursorY.roundToInt())
                                            },
                                            onLongPress = { tap ->
                                                val fbW = vncClient.currentWidth.takeIf { it > 0 }?.toFloat() ?: vncState.width.toFloat().coerceAtLeast(1f)
                                                val fbH = vncClient.currentHeight.takeIf { it > 0 }?.toFloat() ?: vncState.height.toFloat().coerceAtLeast(1f)
                                                if (directTouchMode) {
                                                    val (gx, gy) = mapTapToFramebuffer(tap, size.width.toFloat(), size.height.toFloat(), fbW, fbH, scale, panOffset)
                                                    cursorX = gx
                                                    cursorY = gy
                                                }
                                                vncClient.sendRightClick(cursorX.roundToInt(), cursorY.roundToInt())
                                            },
                                        )
                                    },
                            ) {
                                if (frameVersion >= 0L) {
                                    vncClient.withBitmap { bmp ->
                                        val fbW = bmp.width.toFloat()
                                        val fbH = bmp.height.toFloat()
                                        val fitScale = minOf(size.width / fbW, size.height / fbH) * scale
                                        val drawW = fbW * fitScale
                                        val drawH = fbH * fitScale
                                        val dstLeft = (size.width - drawW) / 2f + panOffset.x
                                        val dstTop = (size.height - drawH) / 2f + panOffset.y

                                        drawImage(
                                            image = bmp.asImageBitmap(),
                                            dstOffset = IntOffset(dstLeft.roundToInt(), dstTop.roundToInt()),
                                            dstSize = IntSize(drawW.roundToInt(), drawH.roundToInt()),
                                        )
                                    }
                                }
                            }
                        }

                        is VncState.Connecting -> {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                ContainedLoadingIndicator(modifier = Modifier.size(64.dp))
                                Spacer(Modifier.height(18.dp))
                                Text("Starting embedded display…", style = MaterialTheme.typography.titleMedium)
                            }
                        }

                        else -> {
                            val context = androidx.compose.ui.platform.LocalContext.current
                            val recentLogs = logs.takeLast(8)
                            Column(
                                modifier = Modifier
                                    .padding(24.dp)
                                    .fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                ShapeIconAvatar(
                                    polygon = MaterialShapes.Cookie9Sided,
                                    icon = Icons.Rounded.DesktopAccessDisabled,
                                    containerColor = if (vmStatus == VmStatus.ERROR) {
                                        MaterialTheme.colorScheme.errorContainer
                                    } else {
                                        MaterialTheme.colorScheme.secondaryContainer
                                    },
                                    iconTint = if (vmStatus == VmStatus.ERROR) {
                                        MaterialTheme.colorScheme.onErrorContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    },
                                    size = 76.dp,
                                    iconSize = 34.dp,
                                )
                                Text(
                                    text = when {
                                        vmStatus == VmStatus.ERROR -> "VM failed to start"
                                        activeVm != null && recentLogs.isNotEmpty() -> "${activeVm.name} stopped"
                                        else -> "No active session"
                                    },
                                    style = MaterialTheme.typography.headlineSmall,
                                )
                                Text(
                                    text = if (vmStatus == VmStatus.ERROR) {
                                        "Check the output below. If QEMU isn't installed yet, run apk in Terminal."
                                    } else if (recentLogs.isEmpty()) {
                                        "Start a virtual machine from the VMs tab to open its screen here."
                                    } else {
                                        "Last runtime output:"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (recentLogs.isNotEmpty()) {
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(16.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            recentLogs.forEach { entry ->
                                                val color = when (entry.level) {
                                                    LogLevel.ERROR -> MaterialTheme.colorScheme.error
                                                    LogLevel.WARN -> MaterialTheme.colorScheme.primary
                                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                                }
                                                Text(
                                                    text = "[${entry.tag}] ${entry.message}",
                                                    color = color,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                                    maxLines = 3,
                                                )
                                            }
                                        }
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = onGoToTerminal) { Text("Terminal") }
                                    FilledTonalButton(onClick = onGoToVms) { Text("VMs") }
                                    if (recentLogs.isNotEmpty()) {
                                        FilledTonalButton(onClick = {
                                            val text = logs.takeLast(40).joinToString("\n") { "[${it.tag}] ${it.message}" }
                                            copyToClipboard(context, "VM Log", text)
                                        }) { Text("Copy log") }
                                    } else {
                                        FilledTonalButton(onClick = onGoToSettings) {
                                            Icon(Icons.Rounded.Settings, null, Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Settings")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Full PC Keyboard Drawer (sticky modifiers, F1-F12, nav cluster, symbols, combos)
                AnimatedVisibility(
                    visible = showKeyboard,
                    enter = expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeIn(),
                    exit = shrinkVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeOut(),
                ) {
                    var ctrlLatched by remember { mutableStateOf(false) }
                    var altLatched by remember { mutableStateOf(false) }
                    var shiftLatched by remember { mutableStateOf(false) }
                    var winLatched by remember { mutableStateOf(false) }

                    fun sendWithModifiers(keysym: Int) {
                        val combo = mutableListOf<Int>()
                        if (ctrlLatched) combo.add(X11Keysyms.CONTROL_L)
                        if (altLatched) combo.add(X11Keysyms.ALT_L)
                        if (shiftLatched) combo.add(X11Keysyms.SHIFT_L)
                        if (winLatched) combo.add(X11Keysyms.SUPER_L)
                        combo.add(keysym)
                        if (combo.size == 1) {
                            vncClient.sendKeyTap(keysym)
                        } else {
                            vncClient.sendKeyCombo(*combo.toIntArray())
                        }
                        ctrlLatched = false
                        altLatched = false
                        shiftLatched = false
                        winLatched = false
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            // Mode Switcher: My Keyboard (Android system IME) vs IsoBox Keyboard (built-in PC layout)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                FilterChip(
                                    selected = useSystemKeyboard,
                                    onClick = { useSystemKeyboard = true },
                                    label = { Text("My Keyboard") },
                                )
                                FilterChip(
                                    selected = !useSystemKeyboard,
                                    onClick = { useSystemKeyboard = false },
                                    label = { Text("IsoBox Keyboard") },
                                )
                                Spacer(Modifier.weight(1f))
                                PcKeyChip("2× Click") {
                                    vncClient.sendDoubleClick(cursorX.roundToInt(), cursorY.roundToInt())
                                }
                                PcKeyChip("Hide") { showKeyboard = false }
                            }

                            // Row 1: Sticky modifiers + quick Windows/Linux combos + Mouse actions
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                PcModifierChip("Ctrl", ctrlLatched) { ctrlLatched = !ctrlLatched }
                                PcModifierChip("Alt", altLatched) { altLatched = !altLatched }
                                PcModifierChip("Shift", shiftLatched) { shiftLatched = !shiftLatched }
                                PcModifierChip("Win", winLatched) { winLatched = !winLatched }
                                PcKeyChip("R-Click") {
                                    vncClient.sendRightClick(cursorX.roundToInt(), cursorY.roundToInt())
                                }
                                PcKeyChip("BIOS") { processManager.sendBiosHotkeys() }
                                PcKeyChip("C+A+Del") {
                                    vncClient.sendKeyCombo(X11Keysyms.CONTROL_L, X11Keysyms.ALT_L, X11Keysyms.DELETE)
                                }
                                PcKeyChip("Shift+F10") {
                                    vncClient.sendKeyCombo(X11Keysyms.SHIFT_L, X11Keysyms.F10)
                                }
                                PcKeyChip("Alt+Tab") {
                                    vncClient.sendKeyCombo(X11Keysyms.ALT_L, X11Keysyms.TAB)
                                }
                                PcKeyChip("Alt+F4") {
                                    vncClient.sendKeyCombo(X11Keysyms.ALT_L, X11Keysyms.F4)
                                }
                                PcKeyChip("Ctrl+C") {
                                    vncClient.sendKeyCombo(X11Keysyms.CONTROL_L, 'c'.code)
                                }
                                PcKeyChip("Ctrl+V") {
                                    vncClient.sendKeyCombo(X11Keysyms.CONTROL_L, 'v'.code)
                                }
                                PcKeyChip("Ctrl+L") {
                                    vncClient.sendKeyCombo(X11Keysyms.CONTROL_L, 'l'.code)
                                }
                                PcKeyChip("Mount Shared") {
                                    vncClient.sendText("mkdir -p /mnt/shared && (mount /dev/sda1 /mnt/shared 2>/dev/null || mount /dev/sda /mnt/shared 2>/dev/null || mount -t 9p -o trans=virtio,version=9p2000.L shared /mnt/shared)\n")
                                }
                            }

                            if (useSystemKeyboard) {
                                // Compact special-key strip above the user's own Android keyboard
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    listOf(
                                        "Esc" to X11Keysyms.ESCAPE,
                                        "Tab" to X11Keysyms.TAB,
                                        "Enter" to X11Keysyms.RETURN,
                                        "Bksp" to X11Keysyms.BACKSPACE,
                                        "Del" to X11Keysyms.DELETE,
                                        "←" to X11Keysyms.LEFT,
                                        "↑" to X11Keysyms.UP,
                                        "↓" to X11Keysyms.DOWN,
                                        "→" to X11Keysyms.RIGHT,
                                        "F1" to X11Keysyms.F1,
                                        "F2" to X11Keysyms.F2,
                                        "F8" to X11Keysyms.F8,
                                        "F10" to X11Keysyms.F10,
                                        "F12" to X11Keysyms.F12,
                                    ).forEach { (label, ks) ->
                                        PcKeyChip(label) { sendWithModifiers(ks) }
                                    }
                                }
                                // Live diff input wired directly to the user's Android keyboard (letters, Space, Backspace, Enter)
                                OutlinedTextField(
                                    value = liveImeValue,
                                    onValueChange = { next ->
                                        val clean = next.text
                                        val hasNonShiftMod = ctrlLatched || altLatched || winLatched
                                        if (clean.isEmpty()) {
                                            sendWithModifiers(X11Keysyms.BACKSPACE)
                                        } else {
                                            val payload = if (clean.startsWith(IME_SENTINEL)) clean.removePrefix(IME_SENTINEL) else clean
                                            if (payload.isNotEmpty()) {
                                                if (!hasNonShiftMod) {
                                                    val normalized = payload.replace('\n', '\n')
                                                    vncClient.sendText(normalized)
                                                } else {
                                                    for (ch in payload) {
                                                        sendWithModifiers(if (ch == '\n') X11Keysyms.RETURN else X11Keysyms.fromChar(ch))
                                                    }
                                                }
                                            }
                                        }
                                        liveImeValue = TextFieldValue(IME_SENTINEL, TextRange(1))
                                    },
                                    placeholder = { Text("Tap here to type live with your phone keyboard") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(16.dp),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                    keyboardActions = KeyboardActions(
                                        onSend = { sendWithModifiers(X11Keysyms.RETURN) },
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .focusRequester(systemImeFocusRequester),
                                )
                            } else {
                                // IsoBox built-in PC keyboard (F1-F12, navigation, symbols, full QWERTY)
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    PcKeyChip("Esc") { sendWithModifiers(X11Keysyms.ESCAPE) }
                                    listOf(
                                        "F1" to X11Keysyms.F1,
                                        "F2" to X11Keysyms.F2,
                                        "F3" to X11Keysyms.F3,
                                        "F4" to X11Keysyms.F4,
                                        "F5" to X11Keysyms.F5,
                                        "F6" to X11Keysyms.F6,
                                        "F7" to X11Keysyms.F7,
                                        "F8" to X11Keysyms.F8,
                                        "F9" to X11Keysyms.F9,
                                        "F10" to X11Keysyms.F10,
                                        "F11" to X11Keysyms.F11,
                                        "F12" to X11Keysyms.F12,
                                        "PrtSc" to X11Keysyms.PRINT_SCREEN,
                                        "Pause" to X11Keysyms.PAUSE,
                                        "Ins" to X11Keysyms.INSERT,
                                        "Del" to X11Keysyms.DELETE,
                                    ).forEach { (label, ks) ->
                                        PcKeyChip(label) { sendWithModifiers(ks) }
                                    }
                                }

                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    listOf(
                                        "Tab" to X11Keysyms.TAB,
                                        "Caps" to X11Keysyms.CAPS_LOCK,
                                        "Enter" to X11Keysyms.RETURN,
                                        "Bksp" to X11Keysyms.BACKSPACE,
                                        "Space" to ' '.code,
                                        "Home" to X11Keysyms.HOME,
                                        "End" to X11Keysyms.END,
                                        "PgUp" to X11Keysyms.PAGE_UP,
                                        "PgDn" to X11Keysyms.PAGE_DOWN,
                                        "←" to X11Keysyms.LEFT,
                                        "↑" to X11Keysyms.UP,
                                        "↓" to X11Keysyms.DOWN,
                                        "→" to X11Keysyms.RIGHT,
                                        "Menu" to X11Keysyms.MENU,
                                        "Num" to X11Keysyms.NUM_LOCK,
                                    ).forEach { (label, ks) ->
                                        PcKeyChip(label) { sendWithModifiers(ks) }
                                    }
                                }

                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    listOf("-", "_", "=", "+", "/", "\\", "|", ":", ";", "'", "\"", ",", ".", "~", "`", "<", ">", "&", "*").forEach { sym ->
                                        PcKeyChip(sym) { sendWithModifiers(X11Keysyms.fromChar(sym[0])) }
                                    }
                                }

                                listOf(
                                    "1234567890",
                                    "qwertyuiop",
                                    "asdfghjkl",
                                    "zxcvbnm",
                                ).forEach { rowChars ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally),
                                    ) {
                                        rowChars.forEach { ch ->
                                            val display = if (shiftLatched) ch.uppercaseChar().toString() else ch.toString()
                                            val targetChar = if (shiftLatched) ch.uppercaseChar() else ch
                                            Surface(
                                                onClick = { sendWithModifiers(X11Keysyms.fromChar(targetChar)) },
                                                shape = RoundedCornerShape(8.dp),
                                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                Box(
                                                    modifier = Modifier.padding(vertical = 8.dp),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Text(
                                                        text = display,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                // Optional batch text bar inside built-in keyboard
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    OutlinedTextField(
                                        value = textToSend,
                                        onValueChange = { textToSend = it },
                                        placeholder = { Text("Paste or send a full command") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(16.dp),
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                        keyboardActions = KeyboardActions(
                                            onSend = {
                                                if (textToSend.isNotEmpty()) {
                                                    vncClient.sendText(textToSend)
                                                    textToSend = ""
                                                }
                                            },
                                        ),
                                        modifier = Modifier.weight(1f),
                                    )
                                    Button(
                                        onClick = {
                                            if (textToSend.isNotEmpty()) {
                                                vncClient.sendText(textToSend)
                                                textToSend = ""
                                            }
                                        },
                                        contentPadding = PaddingValues(14.dp),
                                    ) {
                                        Icon(Icons.AutoMirrored.Rounded.Send, "Send", Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                // Normal-mode toolbar docked cleanly BELOW the OS screen so it never covers the taskbar / Start button!
                if (!showKeyboard && !isFullscreen) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        HorizontalFloatingToolbar(
                            expanded = true,
                            colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(),
                        ) {
                            IconButton(onClick = { directTouchMode = !directTouchMode }) {
                                Icon(
                                    imageVector = if (directTouchMode) Icons.Rounded.TouchApp else Icons.Rounded.Mouse,
                                    contentDescription = "Pointer mode",
                                )
                            }
                            IconButton(onClick = {
                                vncClient.sendDoubleClick(cursorX.roundToInt(), cursorY.roundToInt())
                            }) {
                                Text("2×", style = MaterialTheme.typography.labelLarge)
                            }
                            IconButton(onClick = {
                                scale = 1f
                                panOffset = Offset.Zero
                            }) {
                                Icon(Icons.Rounded.ZoomOutMap, "Reset zoom")
                            }
                            IconButton(onClick = onToggleLandscapeFullscreen) {
                                Icon(Icons.Rounded.ScreenRotation, "Horizontal full screen")
                            }
                            IconButton(onClick = onToggleFullscreen) {
                                Icon(Icons.Rounded.Fullscreen, "Full screen")
                            }
                            IconButton(onClick = { showKeyboard = !showKeyboard }) {
                                Icon(Icons.Rounded.Keyboard, "Keyboard")
                            }
                            IconButton(onClick = { showPowerSheet = true }) {
                                Icon(Icons.Rounded.PowerSettingsNew, "Power & BIOS")
                            }
                        }
                    }
                }
            }

            // Fullscreen translucent pill stays compact in the top-right corner
            if (!showKeyboard && isFullscreen) {
                Surface(
                    color = Color.Black.copy(alpha = 0.58f),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 12.dp, end = 12.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = {
                            vncClient.sendDoubleClick(cursorX.roundToInt(), cursorY.roundToInt())
                        }) {
                            Text("2×", style = MaterialTheme.typography.labelMedium, color = Color.White)
                        }
                        IconButton(onClick = onToggleLandscapeFullscreen) {
                            Icon(
                                imageVector = Icons.Rounded.ScreenRotation,
                                contentDescription = if (isLandscape) "Exit landscape" else "Horizontal full screen",
                                tint = if (isLandscape) MaterialTheme.colorScheme.primaryContainer else Color.White,
                            )
                        }
                        IconButton(onClick = { showKeyboard = true }) {
                            Icon(Icons.Rounded.Keyboard, "Keyboard", tint = Color.White)
                        }
                        IconButton(onClick = { showPowerSheet = true }) {
                            Icon(Icons.Rounded.PowerSettingsNew, "Power & BIOS", tint = Color.White)
                        }
                        IconButton(onClick = onToggleFullscreen) {
                            Icon(Icons.Rounded.FullscreenExit, "Exit full screen", tint = Color.White)
                        }
                    }
                }
            }
        }
    }

    if (showPowerSheet) {
        ModalBottomSheet(
            onDismissRequest = { showPowerSheet = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = activeVm?.name ?: "Session controls",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(start = 4.dp),
                )
                ExpressiveGroupColumn {
                    SheetActionRow(0, 6, "Boot into BIOS / Boot menu", Icons.Rounded.DeveloperBoard) {
                        processManager.rebootIntoBios()
                        showPowerSheet = false
                    }
                    SheetActionRow(1, 6, "Pause", Icons.Rounded.Pause) {
                        processManager.sendQmpAction("Pause") { it.pause() }
                        showPowerSheet = false
                    }
                    SheetActionRow(2, 6, "Resume", Icons.Rounded.PlayArrow) {
                        processManager.sendQmpAction("Resume") { it.resume() }
                        showPowerSheet = false
                    }
                    SheetActionRow(3, 6, "Shut down gracefully", Icons.Rounded.PowerSettingsNew) {
                        processManager.sendQmpAction("ACPI Shutdown") { it.acpiPowerDown() }
                        showPowerSheet = false
                    }
                    SheetActionRow(4, 6, "Restart", Icons.Rounded.RestartAlt) {
                        processManager.sendQmpAction("Hard Reset") { it.hardReset() }
                        showPowerSheet = false
                    }
                    SheetActionRow(5, 6, "Reconnect display", Icons.Rounded.Refresh) {
                        processManager.reconnectVnc()
                        showPowerSheet = false
                    }
                }
                Text(
                    text = "Hot-swap (while OS is running)",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilledTonalButton(onClick = { processManager.hotEjectCdrom() }) {
                        Text("Eject CD")
                    }
                    FilledTonalButton(onClick = { processManager.hotSetNetworkLink(false) }) {
                        Text("Net OFF")
                    }
                    FilledTonalButton(onClick = { processManager.hotSetNetworkLink(true) }) {
                        Text("Net ON")
                    }
                    FilledTonalButton(onClick = { processManager.reconnectModem() }) {
                        Text("Reset Modem")
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        "Live RAM:",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.CenterVertically),
                    )
                    listOf(512, 1024, 2048, 4096).forEach { targetMb ->
                        PcKeyChip(if (targetMb >= 1024) "${targetMb / 1024} GB" else "$targetMb MB") {
                            processManager.hotSetBalloonRamMb(targetMb)
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    var eqOn by remember { mutableStateOf(false) }
                    Text(
                        "Audio (48 kHz):",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    listOf("Mute" to 0f, "50%" to 0.5f, "100%" to 1.0f).forEach { (label, vol) ->
                        PcKeyChip(label) { processManager.setAudioVolume(vol) }
                    }
                    PcModifierChip("Clarity EQ", eqOn) {
                        eqOn = !eqOn
                        processManager.setAudioEqEnabled(eqOn)
                    }
                }
                ExpressiveGroupRow(
                    index = 0,
                    count = 1,
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    onClick = {
                        processManager.stopVm()
                        showPowerSheet = false
                    },
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Rounded.PowerSettingsNew, null, tint = MaterialTheme.colorScheme.onErrorContainer)
                        Text("Force stop", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onErrorContainer)
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetActionRow(
    index: Int,
    count: Int,
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    ExpressiveGroupRow(index = index, count = count, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(label, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun PcKeyChip(
    label: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun PcModifierChip(
    label: String,
    latched: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (latched) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
            style = MaterialTheme.typography.labelMedium,
            color = if (latched) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer,
        )
    }
}
