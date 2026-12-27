package com.isobox.vm.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.view.View
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.isobox.vm.BuildConfig
import com.isobox.vm.data.AudioAdapter
import com.isobox.vm.data.CpuModels
import com.isobox.vm.data.DeviceCapabilities
import com.isobox.vm.data.NetworkAdapter
import com.isobox.vm.data.StorageBus
import com.isobox.vm.data.VgaAdapter
import com.isobox.vm.data.VmConfig
import com.isobox.vm.service.VmProcessManager
import com.isobox.vm.vnc.RfbClient
import com.isobox.vm.vnc.VncState
import com.isobox.vm.vnc.X11Keysyms
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException

private const val WORKSHOP_HOST = "workshop.isobox.local"
private const val WORKSHOP_BASE_URL = "https://$WORKSHOP_HOST/index.html"

private enum class WorkshopRenderMode(val query: String, val label: String) {
    STUDIO("", "Studio 3D"),
    SAFE_3D("?safemode=1", "Safe 3D"),
}

private fun guessMimeType(path: String): String {
    val lower = path.lowercase()
    return when {
        lower.endsWith(".html") -> "text/html"
        lower.endsWith(".js") || lower.endsWith(".mjs") -> "application/javascript"
        lower.endsWith(".css") -> "text/css"
        lower.endsWith(".glb") -> "model/gltf-binary"
        lower.endsWith(".gltf") -> "model/gltf+json"
        lower.endsWith(".wasm") -> "application/wasm"
        lower.endsWith(".pck") -> "application/octet-stream"
        lower.endsWith(".hdr") -> "application/octet-stream"
        lower.endsWith(".json") -> "application/json"
        lower.endsWith(".png") -> "image/png"
        lower.endsWith(".jpg") || lower.endsWith(".jpeg") -> "image/jpeg"
        lower.endsWith(".svg") -> "image/svg+xml"
        else -> "application/octet-stream"
    }
}

private fun buildRealVmStateJson(vm: VmConfig?, caps: DeviceCapabilities): String {
    val obj = JSONObject()
    obj.put("vmName", vm?.name ?: "No VM selected")
    obj.put("preset", vm?.preset?.displayName ?: "Linux")
    obj.put("isoName", vm?.isoDisplayName?.ifBlank { "No ISO attached" } ?: "No ISO attached")
    obj.put("diskName", vm?.diskPath?.substringAfterLast('/')?.ifBlank { "None" } ?: "None")
    obj.put("cpuCores", vm?.cpuCores ?: caps.recommendedCores)
    obj.put("hostCores", caps.cpuCores.coerceAtLeast(1))
    obj.put("ramMb", vm?.ramMb ?: 1024)
    obj.put("hostTotalRamMb", caps.totalRamMb)
    obj.put("hostMaxRamMb", caps.recommendedMaxRamMb.coerceAtLeast(1024))
    obj.put("hasKvm", caps.hasKvmAccess)
    obj.put("hasDri", caps.hasDriRenderNode)
    obj.put("hasVirgl", caps.hasVirglSupport)
    obj.put("cpuModel", vm?.cpuModel ?: "max")
    obj.put("vgaAdapter", vm?.vgaAdapter?.name ?: VgaAdapter.STD_VGA.name)
    obj.put("audioAdapter", vm?.audioAdapter?.name ?: AudioAdapter.AUTO.name)
    obj.put("networkAdapter", vm?.networkAdapter?.name ?: NetworkAdapter.E1000E.name)
    obj.put("storageBus", vm?.storageBus?.name ?: StorageBus.SATA_AHCI.name)
    obj.put("enableModem", vm?.enableModem ?: false)
    obj.put("enableAudio", vm?.enableAudio ?: true)
    obj.put("enableSharedFolder", vm?.enableSharedFolder ?: true)
    obj.put("deviceModel", caps.deviceModel)

    obj.put("cpuOptions", JSONArray().apply {
        CpuModels.options.forEach { put(JSONObject().put("id", it.qemuId).put("label", it.label)) }
    })
    obj.put("vgaOptions", JSONArray().apply {
        VgaAdapter.entries.forEach { put(JSONObject().put("id", it.name).put("label", it.label)) }
    })
    obj.put("audioOptions", JSONArray().apply {
        AudioAdapter.entries.forEach { put(JSONObject().put("id", it.name).put("label", it.label)) }
    })
    obj.put("netOptions", JSONArray().apply {
        NetworkAdapter.entries.forEach { put(JSONObject().put("id", it.name).put("label", it.label)) }
    })
    obj.put("storageOptions", JSONArray().apply {
        StorageBus.entries.forEach { put(JSONObject().put("id", it.name).put("label", it.label)) }
    })
    return obj.toString()
}

/**
 * Minimal Blender 4.0 + Three.js 3D PC Workbench wired directly to IsoBox's REAL host/VM hardware,
 * physical Power/Reset case buttons, 3D mechanical keyboard/mouse, Web Audio foley, and live monitor.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WorkshopScreen(
    activeVm: VmConfig?,
    capabilities: DeviceCapabilities,
    vncClient: RfbClient,
    vncState: VncState,
    frameVersion: Long,
    processManager: VmProcessManager,
    onApplyHardware: (JSONObject) -> Unit,
    onPhysicalPower: (turnOn: Boolean, hwJson: JSONObject) -> Unit,
    onOpenFullConsole: () -> Unit,
    onToggleLandscape: () -> Unit,
    onExit: () -> Unit,
) {
    val context = LocalContext.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val latestFrameVersion by rememberUpdatedState(frameVersion)
    val latestVm by rememberUpdatedState(activeVm)
    val latestCaps by rememberUpdatedState(capabilities)

    var loadError by remember { mutableStateOf<String?>(null) }
    var stage by remember { mutableStateOf("Starting WebView…") }
    var isPageFinished by remember { mutableStateOf(false) }
    var isFirstFrameDrawn by remember { mutableStateOf(false) }
    var showWatchdog by remember { mutableStateOf(false) }
    var renderMode by remember { mutableStateOf(WorkshopRenderMode.STUDIO) }
    var webViewGeneration by remember { mutableIntStateOf(0) }

    BackHandler(onBack = onExit)

    fun reloadWith(mode: WorkshopRenderMode) {
        loadError = null
        showWatchdog = false
        isPageFinished = false
        isFirstFrameDrawn = false
        stage = "Reloading (${mode.label})…"
        renderMode = mode
        webViewGeneration++
    }

    val webView = remember(webViewGeneration) {
        if (BuildConfig.DEBUG) {
            runCatching { WebView.setWebContentsDebuggingEnabled(true) }
        }
        WebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            setLayerType(View.LAYER_TYPE_NONE, null)
            setBackgroundColor(android.graphics.Color.parseColor("#EFEAF6"))
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                allowFileAccess = true
                allowContentAccess = true
                mediaPlaybackRequiresUserGesture = false
                cacheMode = WebSettings.LOAD_NO_CACHE
                useWideViewPort = false
                loadWithOverviewMode = false
                builtInZoomControls = false
                displayZoomControls = false
                setSupportZoom(false)
                mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            }
            webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(msg: ConsoleMessage?): Boolean {
                    if (msg?.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                        val text = msg.message().orEmpty()
                        mainHandler.post {
                            if (text.contains("WebGL", ignoreCase = true) ||
                                text.contains("TypeError", ignoreCase = true) ||
                                text.contains("ReferenceError", ignoreCase = true) ||
                                text.contains("SyntaxError", ignoreCase = true)
                            ) {
                                loadError = text
                            }
                        }
                    }
                    return true
                }
            }
            webViewClient = object : WebViewClient() {
                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    mainHandler.post {
                        isPageFinished = false
                        stage = "Page started (${renderMode.label})"
                    }
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    mainHandler.post {
                        isPageFinished = true
                        if (!isFirstFrameDrawn) stage = "HTML loaded — starting 3D"
                    }
                }

                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?,
                ): WebResourceResponse? {
                    val uri = request?.url ?: return null
                    if (uri.host != WORKSHOP_HOST) return null
                    val rawPath = (uri.path ?: "/index.html").trimStart('/').ifBlank { "index.html" }
                    val cleanPath = rawPath.substringBefore('?').substringBefore('#')
                    return try {
                        val stream = context.assets.open("workshop/$cleanPath")
                        WebResourceResponse(
                            guessMimeType(cleanPath),
                            if (cleanPath.endsWith(".glb") || cleanPath.endsWith(".png") || cleanPath.endsWith(".jpg") || cleanPath.endsWith(".wasm") || cleanPath.endsWith(".pck") || cleanPath.endsWith(".hdr")) null else "UTF-8",
                            200,
                            "OK",
                            mapOf("Access-Control-Allow-Origin" to "*", "Cache-Control" to "no-store"),
                            stream,
                        )
                    } catch (_: IOException) {
                        null
                    }
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?,
                ) {
                    if (request?.isForMainFrame == true) {
                        mainHandler.post {
                            loadError = "Load error (${error?.errorCode}): ${error?.description}"
                        }
                    }
                }

                override fun onRenderProcessGone(
                    view: WebView?,
                    detail: RenderProcessGoneDetail?,
                ): Boolean {
                    mainHandler.post { reloadWith(WorkshopRenderMode.SAFE_3D) }
                    return true
                }
            }
            addJavascriptInterface(
                object {
                    @JavascriptInterface
                    fun closeWorkshop() {
                        mainHandler.post { onExit() }
                    }

                    @JavascriptInterface
                    fun toggleLandscape() {
                        mainHandler.post { onToggleLandscape() }
                    }

                    @JavascriptInterface
                    fun openFullConsole() {
                        mainHandler.post { onOpenFullConsole() }
                    }

                    @JavascriptInterface
                    fun getRealVmStateJson(): String = buildRealVmStateJson(latestVm, latestCaps)

                    @JavascriptInterface
                    fun applyHardwareJson(jsonStr: String) {
                        mainHandler.post {
                            runCatching { onApplyHardware(JSONObject(jsonStr)) }
                        }
                    }

                    @JavascriptInterface
                    fun onPhysicalPower(turnOn: Boolean, jsonStr: String) {
                        mainHandler.post {
                            runCatching {
                                onPhysicalPower(turnOn, JSONObject(jsonStr.ifBlank { "{}" }))
                            }.onFailure { err ->
                                Toast.makeText(context, "Power error: ${err.message}", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }

                    @JavascriptInterface
                    fun onPhysicalReset() {
                        mainHandler.post {
                            processManager.sendQmpAction("Hard Reset") { it.hardReset() }
                        }
                    }

                    @JavascriptInterface
                    fun sendKeyTap(keysym: Int) {
                        vncClient.sendKeyTap(keysym)
                    }

                    @JavascriptInterface
                    fun sendTextToVm(text: String) {
                        vncClient.sendText(text)
                    }

                    @JavascriptInterface
                    fun sendBiosHotkeys() {
                        mainHandler.post { processManager.sendBiosHotkeys() }
                    }

                    @JavascriptInterface
                    fun sendCtrlAltDel() {
                        vncClient.sendKeyCombo(X11Keysyms.CONTROL_L, X11Keysyms.ALT_L, X11Keysyms.DELETE)
                    }

                    @JavascriptInterface
                    fun sendMouseMove(normX: Double, normY: Double) {
                        val fbW = vncClient.currentWidth.coerceAtLeast(1)
                        val fbH = vncClient.currentHeight.coerceAtLeast(1)
                        val px = (normX.coerceIn(0.0, 1.0) * (fbW - 1)).toInt()
                        val py = (normY.coerceIn(0.0, 1.0) * (fbH - 1)).toInt()
                        vncClient.sendPointer(px, py, 0)
                    }

                    @JavascriptInterface
                    fun sendMouseClick(normX: Double, normY: Double) {
                        val fbW = vncClient.currentWidth.coerceAtLeast(1)
                        val fbH = vncClient.currentHeight.coerceAtLeast(1)
                        val px = (normX.coerceIn(0.0, 1.0) * (fbW - 1)).toInt()
                        val py = (normY.coerceIn(0.0, 1.0) * (fbH - 1)).toInt()
                        vncClient.sendClick(px, py)
                    }

                    @JavascriptInterface
                    fun sendMouseDoubleClick(normX: Double, normY: Double) {
                        val fbW = vncClient.currentWidth.coerceAtLeast(1)
                        val fbH = vncClient.currentHeight.coerceAtLeast(1)
                        val px = (normX.coerceIn(0.0, 1.0) * (fbW - 1)).toInt()
                        val py = (normY.coerceIn(0.0, 1.0) * (fbH - 1)).toInt()
                        vncClient.sendDoubleClick(px, py)
                    }

                    @JavascriptInterface
                    fun sendMouseRightClick(normX: Double, normY: Double) {
                        val fbW = vncClient.currentWidth.coerceAtLeast(1)
                        val fbH = vncClient.currentHeight.coerceAtLeast(1)
                        val px = (normX.coerceIn(0.0, 1.0) * (fbW - 1)).toInt()
                        val py = (normY.coerceIn(0.0, 1.0) * (fbH - 1)).toInt()
                        vncClient.sendRightClick(px, py)
                    }

                    @JavascriptInterface
                    fun reportStage(newStage: String) {
                        mainHandler.post {
                            stage = newStage
                            if (newStage == "firstFrame") {
                                isFirstFrameDrawn = true
                                showWatchdog = false
                                loadError = null
                            }
                        }
                    }

                    @JavascriptInterface
                    fun reportReady() {
                        mainHandler.post {
                            loadError = null
                            showWatchdog = false
                        }
                    }

                    @JavascriptInterface
                    fun reportError(msg: String) {
                        mainHandler.post { loadError = msg }
                    }
                },
                "IsoBoxWorkshopBridge",
            )
            loadUrl("$WORKSHOP_BASE_URL${renderMode.query}")
        }
    }

    // Refresh JS hardware panel whenever the selected VM or host caps change
    LaunchedEffect(activeVm, isPageFinished) {
        if (!isPageFinished) return@LaunchedEffect
        val json = JSONObject.quote(buildRealVmStateJson(activeVm, capabilities))
        webView.evaluateJavascript("window.refreshRealVmState && window.refreshRealVmState($json);", null)
    }

    // Watchdog: show clean recovery controls if first frame stalls (allow WASM startup on mobile)
    LaunchedEffect(webViewGeneration) {
        delay(18000)
        if (!isFirstFrameDrawn && loadError == null) {
            showWatchdog = true
        }
    }

    // Stream live QEMU framebuffer onto the 3D studio monitor (~6-8 FPS JPEG CanvasTexture)
    val isVncConnected = vncState is VncState.Connected
    LaunchedEffect(isVncConnected, isPageFinished, webView) {
        if (!isPageFinished) return@LaunchedEffect
        webView.evaluateJavascript("window.setQemuConnected && window.setQemuConnected($isVncConnected);", null)
        if (!isVncConnected) return@LaunchedEffect
        var lastSentVersion = -1L
        while (isActive) {
            val currentVersion = latestFrameVersion
            if (currentVersion != lastSentVersion) {
                lastSentVersion = currentVersion
                val dataUrl = withContext(Dispatchers.Default) {
                    var encoded: String? = null
                    vncClient.withBitmap { bmp ->
                        val scaled = Bitmap.createScaledBitmap(bmp, 640, 384, true)
                        val out = ByteArrayOutputStream(32 * 1024)
                        scaled.compress(Bitmap.CompressFormat.JPEG, 68, out)
                        if (scaled !== bmp) scaled.recycle()
                        encoded = "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                    }
                    encoded
                }
                if (dataUrl != null) {
                    webView.evaluateJavascript("window.updateMonitorFrame && window.updateMonitorFrame('$dataUrl');", null)
                }
            }
            delay(130)
        }
    }

    DisposableEffect(webView) {
        onDispose {
            runCatching {
                webView.stopLoading()
                webView.destroy()
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFEFEAF6)),
    ) {
        AndroidView(
            factory = { webView },
            modifier = Modifier.fillMaxSize(),
        )

        val overlayMessage = loadError ?: if (showWatchdog) {
            "Workbench stalled at: $stage"
        } else {
            null
        }
        overlayMessage?.let { msg ->
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Workbench Display Notice", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { reloadWith(WorkshopRenderMode.SAFE_3D) }) { Text("Safe 3D") }
                        OutlinedButton(onClick = { reloadWith(WorkshopRenderMode.STUDIO) }) { Text("Retry") }
                        OutlinedButton(onClick = onExit) { Text("Back") }
                    }
                }
            }
        }
    }
}
