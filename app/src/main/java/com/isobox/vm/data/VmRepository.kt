package com.isobox.vm.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import java.io.File

/**
 * Persists VM configurations in app-private storage as JSON so the project stays
 * fast to build and resilient across upgrades without annotation-processing overhead.
 */
class VmRepository(private val context: Context) {

    private val storeFile = File(context.filesDir, "vms.json")
    private val _vms = MutableStateFlow<List<VmConfig>>(emptyList())
    val vms: StateFlow<List<VmConfig>> = _vms.asStateFlow()

    init {
        val loaded = loadFromDisk()
        if (loaded.isEmpty() && !storeFile.exists()) {
            val preloaded = listOf(createPreloadedAndroid17Vm())
            _vms.value = preloaded
            saveToDisk(preloaded)
        } else {
            _vms.value = loaded
        }
    }

    private fun createPreloadedAndroid17Vm(): VmConfig = VmConfig(
        id = "preloaded-android-17-pc",
        name = "Android 17 (x86_64)",
        preset = VmPreset.ANDROID_17_PC,
        executionMode = VmExecutionMode.LOCAL_BINARY,
        isoDisplayName = "android-17-x86_64-pc.iso",
        isoPathOverride = "/sdcard/Download/android-17-x86_64-pc.iso",
        cloudIsoUrl = "",
        secondaryIsoPath = "/sdcard/Download/virtio-win.iso",
        diskFormat = DiskFormat.QCOW2,
        diskSizeGb = 32,
        ramMb = 4096,
        cpuCores = 4,
        machineType = "q35",
        cpuModel = "max",
        performanceProfile = PerformanceProfile.TURBO_MAX,
        useMultiThreadTcg = true,
        tbCacheMb = PerformanceProfile.TURBO_MAX.tbCacheMb,
        preferKvmIfAvailable = true,
        firmware = BootFirmware.UEFI_OVMF,
        enableTpm2 = false,
        enableSecureBoot = false,
        bootFromIsoFirst = true,
        storageBus = StorageBus.VIRTIO_SCSI,
        networkAdapter = NetworkAdapter.VIRTIO_NET,
        vgaAdapter = VgaAdapter.STD_VGA,
        enableUsbTablet = true,
        enableAudio = true,
        enableAllDrivers = true,
        enableSharedFolder = true,
    )

    fun getVm(id: String): VmConfig? = _vms.value.firstOrNull { it.id == id }

    fun upsertVm(vm: VmConfig) {
        val current = _vms.value.toMutableList()
        val index = current.indexOfFirst { it.id == vm.id }
        if (index >= 0) {
            current[index] = vm
        } else {
            current.add(0, vm)
        }
        _vms.value = current
        saveToDisk(current)
    }

    fun deleteVm(id: String) {
        val updated = _vms.value.filterNot { it.id == id }
        _vms.value = updated
        saveToDisk(updated)
    }

    fun markStarted(id: String) {
        val existing = getVm(id) ?: return
        upsertVm(existing.copy(lastStartedAtMs = System.currentTimeMillis()))
    }

    private fun loadFromDisk(): List<VmConfig> {
        if (!storeFile.exists()) return emptyList()
        return runCatching {
            val raw = storeFile.readText(Charsets.UTF_8)
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    add(VmConfig.fromJson(arr.getJSONObject(i)))
                }
            }
        }.getOrElse { emptyList() }
    }

    private fun saveToDisk(list: List<VmConfig>) {
        runCatching {
            val arr = JSONArray()
            list.forEach { arr.put(it.toJson()) }
            val temp = File(context.filesDir, "vms.json.tmp")
            temp.writeText(arr.toString(2), Charsets.UTF_8)
            if (storeFile.exists()) storeFile.delete()
            temp.renameTo(storeFile)
        }
    }
}
