package com.isobox.vm.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.isobox.vm.IsoBoxApp
import com.isobox.vm.data.DeviceCapabilities
import com.isobox.vm.data.DiskFormat
import com.isobox.vm.data.IsoMetadata
import com.isobox.vm.data.LogEntry
import com.isobox.vm.data.LogLevel
import com.isobox.vm.data.RuntimeEnvironmentStatus
import com.isobox.vm.data.VirtualDiskInfo
import com.isobox.vm.data.VmConfig
import com.isobox.vm.data.VmPreset
import com.isobox.vm.data.VmStatus
import com.isobox.vm.engine.DeviceProbe
import com.isobox.vm.engine.IsoInspector
import com.isobox.vm.engine.QemuCommandBuilder
import com.isobox.vm.vnc.RfbClient
import com.isobox.vm.vnc.VncState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as IsoBoxApp
    private val repository = app.repository
    private val diskManager = app.diskManager
    val processManager = app.processManager
    val isoDownloader = app.isoDownloader
    val alpineManager = app.alpineManager
    val terminal = com.isobox.vm.engine.EmbeddedTerminal(app, alpineManager)
    val vncClient: RfbClient = processManager.vncClient

    val vms: StateFlow<List<VmConfig>> = repository.vms
    val activeVm: StateFlow<VmConfig?> = processManager.activeVm
    val vmStatus: StateFlow<VmStatus> = processManager.vmStatus
    val logs: StateFlow<List<LogEntry>> = processManager.logs
    val vncState: StateFlow<VncState> = vncClient.state
    val frameVersion: StateFlow<Long> = vncClient.frameVersion
    val downloadStates = isoDownloader.states
    val terminalLines = terminal.lines
    val terminalRunning = terminal.isRunning
    val terminalCwd = terminal.cwdLabel
    val terminalMode = terminal.mode
    val alpineStatus = terminal.alpineStatus

    private val _capabilities = MutableStateFlow(DeviceProbe.probe(application))
    val capabilities: StateFlow<DeviceCapabilities> = _capabilities.asStateFlow()

    private val _runtimeStatus = MutableStateFlow(DeviceProbe.inspectRuntimeEnvironment(application))
    val runtimeStatus: StateFlow<RuntimeEnvironmentStatus> = _runtimeStatus.asStateFlow()

    private val _disks = MutableStateFlow(diskManager.listDisks())
    val disks: StateFlow<List<VirtualDiskInfo>> = _disks.asStateFlow()

    val sharedFolderDir: File = alpineManager.sharedDir

    private val _sharedFiles = MutableStateFlow(listSharedFiles())
    val sharedFiles: StateFlow<List<File>> = _sharedFiles.asStateFlow()

    private val _inspectedIso = MutableStateFlow<IsoMetadata?>(null)
    val inspectedIso: StateFlow<IsoMetadata?> = _inspectedIso.asStateFlow()

    private val _isInspectingIso = MutableStateFlow(false)
    val isInspectingIso: StateFlow<Boolean> = _isInspectingIso.asStateFlow()

    private val _editingVm = MutableStateFlow<VmConfig?>(null)
    val editingVm: StateFlow<VmConfig?> = _editingVm.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    fun refreshEnvironment() {
        _capabilities.value = DeviceProbe.probe(app)
        _runtimeStatus.value = DeviceProbe.inspectRuntimeEnvironment(app)
        _disks.value = diskManager.listDisks()
        _sharedFiles.value = listSharedFiles()
    }

    private fun listSharedFiles(): List<File> {
        sharedFolderDir.mkdirs()
        return sharedFolderDir.listFiles()
            ?.filter { it.isFile }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()
    }

    fun addFileToSharedFolder(uri: Uri) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val meta = IsoInspector.inspectUri(app, uri)
                    val safeName = meta.displayName.replace(Regex("[^a-zA-Z0-9._ -]"), "_").ifBlank { "shared_${System.currentTimeMillis()}" }
                    val dest = File(sharedFolderDir, safeName)
                    app.contentResolver.openInputStream(uri)?.use { input ->
                        dest.outputStream().use { output -> input.copyTo(output, bufferSize = 65536) }
                    } ?: error("Unable to open selected file")
                    dest.name
                }
            }
            result.onSuccess { fileName ->
                _sharedFiles.value = listSharedFiles()
                _statusMessage.value = "Added $fileName to shared folder"
            }.onFailure { err ->
                _statusMessage.value = "Failed to copy file: ${err.message}"
            }
        }
    }

    fun deleteSharedFile(file: File) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { file.delete() }
            _sharedFiles.value = listSharedFiles()
        }
    }

    fun consumeStatusMessage() {
        _statusMessage.value = null
    }

    fun beginEditVm(vm: VmConfig?) {
        _editingVm.value = vm
        if (vm == null) _inspectedIso.value = null
    }

    fun inspectIsoUri(uri: Uri) {
        viewModelScope.launch {
            _isInspectingIso.value = true
            runCatching {
                app.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            val meta = withContext(Dispatchers.IO) {
                val inspected = IsoInspector.inspectUri(app, uri)
                val safeName = inspected.displayName.replace(Regex("[^a-zA-Z0-9._-]+"), "_").ifBlank { "boot_image.img" }
                val targetFile = File(alpineManager.isosDir, safeName).apply { parentFile?.mkdirs() }
                val imported = if (targetFile.exists() && targetFile.length() == inspected.sizeBytes && inspected.sizeBytes > 0L) {
                    targetFile
                } else {
                    processManager.log(LogLevel.INFO, "Import", "Importing $safeName into app storage…")
                    runCatching {
                        app.contentResolver.openInputStream(uri)?.use { input ->
                            targetFile.outputStream().use { output ->
                                input.copyTo(output, bufferSize = 256 * 1024)
                            }
                        }
                        if (targetFile.exists() && targetFile.length() > 0L) targetFile else null
                    }.getOrNull()
                }
                if (imported != null) {
                    inspected.copy(rawPathHint = imported.absolutePath)
                } else {
                    inspected
                }
            }
            _inspectedIso.value = meta
            _isInspectingIso.value = false
            processManager.log(
                LogLevel.INFO,
                "ISO",
                "Ready ${meta.displayName} → ${meta.rawPathHint.ifBlank { "unmapped" }} (${meta.detectedOs.label})",
            )
        }
    }

    fun createAndAttachDisk(
        name: String,
        sizeGb: Int,
        format: DiskFormat,
        onCreated: (VirtualDiskInfo) -> Unit = {},
    ) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { diskManager.createDisk(name, sizeGb, format) }
            }
            result.onSuccess { disk ->
                _disks.value = diskManager.listDisks()
                _statusMessage.value = "Created ${disk.name} (${disk.virtualSizeGb} GB ${disk.format.extension.uppercase()})"
                processManager.log(LogLevel.INFO, "Disk", "Created virtual disk ${disk.name} (${disk.virtualSizeGb} GB)")
                onCreated(disk)
            }.onFailure { err ->
                _statusMessage.value = "Disk creation failed: ${err.message}"
                processManager.log(LogLevel.ERROR, "Disk", "Failed to create disk: ${err.message}")
            }
        }
    }

    fun deleteDisk(disk: VirtualDiskInfo) {
        viewModelScope.launch(Dispatchers.IO) {
            diskManager.deleteDisk(disk.filePath)
            _disks.value = diskManager.listDisks()
        }
    }

    fun saveVm(vm: VmConfig) {
        repository.upsertVm(vm)
        _editingVm.value = null
        _statusMessage.value = "Saved VM '${vm.name}'"
        processManager.log(LogLevel.INFO, "Library", "Saved VM '${vm.name}' (${vm.preset.displayName})")
    }

    fun deleteVm(vm: VmConfig) {
        if (activeVm.value?.id == vm.id && vmStatus.value == VmStatus.RUNNING) {
            processManager.stopVm()
        }
        repository.deleteVm(vm.id)
        _statusMessage.value = "Removed '${vm.name}'"
    }

    fun startVm(vm: VmConfig) {
        repository.markStarted(vm.id)
        processManager.startVm(vm)
    }

    fun stopVm() {
        processManager.stopVm()
    }

    fun reconnectVnc() {
        processManager.reconnectVnc()
    }

    fun createQuickDemoVm(preset: VmPreset) {
        viewModelScope.launch {
            val diskName = "${QemuCommandBuilder.safeSlug(preset.shortLabel)}_disk"
            val disk = withContext(Dispatchers.IO) {
                diskManager.createDisk(diskName, preset.defaultDiskGb, DiskFormat.QCOW2)
            }
            _disks.value = diskManager.listDisks()
            val caps = _capabilities.value
            val vm = VmConfig(
                name = preset.displayName,
                preset = preset,
                ramMb = minOf(preset.defaultRamMb, caps.recommendedMaxRamMb),
                cpuCores = minOf(preset.defaultCores, caps.recommendedCores),
                diskPath = disk.filePath,
                diskFormat = DiskFormat.QCOW2,
                diskSizeGb = preset.defaultDiskGb,
                firmware = preset.defaultFirmware,
                machineType = preset.defaultMachine,
                cpuModel = preset.defaultCpu,
                enableTpm2 = preset.defaultTpm,
                enableSecureBoot = preset.defaultSecureBoot,
                storageBus = preset.defaultStorageBus,
                networkAdapter = preset.defaultNetworkAdapter,
                vgaAdapter = preset.defaultVga,
            )
            repository.upsertVm(vm)
            _statusMessage.value = "Created '${vm.name}' with ${disk.virtualSizeGb} GB QCOW2 disk"
        }
    }

    fun importRuntimeFile(uri: Uri, targetFileName: String, executable: Boolean = false) {
        viewModelScope.launch {
            val subDir = if (executable) "bin" else "firmware"
            val dest = File(app.filesDir, "qemu/$subDir/$targetFileName").apply {
                parentFile?.mkdirs()
            }
            _statusMessage.value = "Importing $targetFileName..."
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    app.contentResolver.openInputStream(uri)?.use { input ->
                        dest.outputStream().use { output -> input.copyTo(output, bufferSize = 65536) }
                    } ?: error("Unable to open selected file")
                    if (executable) dest.setExecutable(true, true)
                }
            }
            result.onSuccess {
                refreshEnvironment()
                _statusMessage.value = "Imported $targetFileName"
                processManager.log(LogLevel.INFO, "Engine", "Imported runtime asset: ${dest.name}")
            }.onFailure { err ->
                _statusMessage.value = "Import failed: ${err.message}"
                processManager.log(LogLevel.ERROR, "Engine", "Import failed for $targetFileName: ${err.message}")
            }
        }
    }

    fun buildCommandPreview(vm: VmConfig): String {
        val args = QemuCommandBuilder.buildArguments(
            vm = vm,
            env = _runtimeStatus.value,
            hasKvm = _capabilities.value.hasKvmAccess,
        )
        return QemuCommandBuilder.formatReadableCommand(args)
    }

    fun buildTermuxScript(vm: VmConfig): String {
        return QemuCommandBuilder.buildTermuxLaunchScript(
            vm = vm,
            env = _runtimeStatus.value,
            hasKvm = _capabilities.value.hasKvmAccess,
        )
    }

    fun startStoreDownload(entry: com.isobox.vm.data.StoreIsoEntry) {
        val url = entry.directDownloadUrl ?: return
        _statusMessage.value = "Downloading ${entry.name}…"
        isoDownloader.startDownload(entry.id, url, entry.fileName) { file ->
            refreshEnvironment()
            _statusMessage.value = "Saved ${file.name}"
            processManager.log(LogLevel.INFO, "Store", "Downloaded ${file.name} (${file.length()} bytes)")
        }
    }

    fun cancelStoreDownload(id: String) {
        isoDownloader.cancelDownload(id)
        _statusMessage.value = "Download cancelled"
    }

    fun beginCreateFromStoreIso(entry: com.isobox.vm.data.StoreIsoEntry, localPath: String) {
        val preset = entry.recommendedPreset
        val file = File(localPath)
        _editingVm.value = VmConfig(
            name = entry.name,
            preset = preset,
            isoDisplayName = entry.fileName,
            isoPathOverride = localPath,
            isoSizeBytes = if (file.exists()) file.length() else 0L,
            ramMb = minOf(entry.recommendedRamMb, _capabilities.value.recommendedMaxRamMb).coerceAtLeast(512),
            cpuCores = minOf(preset.defaultCores, _capabilities.value.recommendedCores).coerceAtLeast(1),
            diskSizeGb = entry.recommendedDiskGb,
            firmware = preset.defaultFirmware,
            machineType = preset.defaultMachine,
            cpuModel = preset.defaultCpu,
            enableTpm2 = preset.defaultTpm,
            storageBus = preset.defaultStorageBus,
            networkAdapter = preset.defaultNetworkAdapter,
            vgaAdapter = preset.defaultVga,
        )
    }

    fun clearLogs() = processManager.clearLogs()
}
