package com.isobox.vm

import com.isobox.vm.data.BootFirmware
import com.isobox.vm.data.DetectedOsFamily
import com.isobox.vm.data.DiskFormat
import com.isobox.vm.data.NetworkAdapter
import com.isobox.vm.data.PerformanceProfile
import com.isobox.vm.data.RuntimeEnvironmentStatus
import com.isobox.vm.data.StorageBus
import com.isobox.vm.data.VgaAdapter
import com.isobox.vm.data.VmConfig
import com.isobox.vm.data.VmExecutionMode
import com.isobox.vm.data.VmPreset
import com.isobox.vm.engine.DiskManager
import com.isobox.vm.engine.IsoInspector
import com.isobox.vm.engine.QemuCommandBuilder
import com.isobox.vm.vnc.RfbClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.RandomAccessFile
import java.nio.charset.StandardCharsets

class IsoBoxCoreTests {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun qcow2V3HeaderIsValid() {
        val file = tempFolder.newFile("win11.qcow2")
        val virtualBytes = 40L * DiskManager.GIB
        DiskManager.createQcow2V3Image(file, virtualBytes)

        assertTrue(DiskManager.isValidQcow2(file))
        assertEquals(virtualBytes, DiskManager.readQcow2VirtualSize(file))

        RandomAccessFile(file, "r").use { raf ->
            assertEquals(DiskManager.QCOW2_MAGIC, raf.readInt())
            assertEquals(3, raf.readInt()) // version 3
            raf.seek(20L)
            assertEquals(16, raf.readInt()) // cluster_bits = 16 (64 KiB)
            assertEquals(virtualBytes, raf.readLong()) // virtual size
            raf.seek(48L)
            val refcountTableOffset = raf.readLong()
            assertEquals(DiskManager.QCOW2_CLUSTER_SIZE.toLong(), refcountTableOffset)
            raf.seek(96L)
            assertEquals(4, raf.readInt()) // refcount_order = 4 (16-bit)
            assertEquals(DiskManager.QCOW2_HEADER_V3_LENGTH, raf.readInt())
        }
    }

    @Test
    fun sparseRawImageHasExpectedSize() {
        val file = tempFolder.newFile("android17.img")
        val virtualBytes = 2L * DiskManager.GIB
        DiskManager.createSparseRawImage(file, virtualBytes)
        assertEquals(virtualBytes, file.length())
        assertFalse(DiskManager.isValidQcow2(file))
    }

    @Test
    fun isoInspectorParsesPvdAndElTorito() {
        val sector = 2048
        val region = ByteArray(sector * 3)

        // Sector 0 in region (ISO sector 16): Primary Volume Descriptor
        region[0] = 1
        "CD001".toByteArray(StandardCharsets.US_ASCII).copyInto(region, 1)
        "WIN11_X64".toByteArray(StandardCharsets.US_ASCII).copyInto(region, 8)
        "CCCOMA_X64FRE_EN-US_DV9".toByteArray(StandardCharsets.US_ASCII).copyInto(region, 40)
        "MICROSOFT CORPORATION".toByteArray(StandardCharsets.US_ASCII).copyInto(region, 318)

        // Sector 1 in region (ISO sector 17): El Torito Boot Record
        region[sector] = 0
        "CD001".toByteArray(StandardCharsets.US_ASCII).copyInto(region, sector + 1)
        "EL TORITO SPECIFICATION".toByteArray(StandardCharsets.US_ASCII).copyInto(region, sector + 7)

        // Sector 2: Terminator
        region[sector * 2] = 255.toByte()
        "CD001".toByteArray(StandardCharsets.US_ASCII).copyInto(region, sector * 2 + 1)

        val meta = IsoInspector.parseIsoDescriptors(
            uriString = "content://test/win11.iso",
            displayName = "Win11_24H2_English_x64.iso",
            sizeBytes = 5_800_000_000L,
            descriptorRegion = region,
        )

        assertTrue(meta.isIso9660Valid)
        assertTrue(meta.isElToritoBootable)
        assertTrue(meta.likelyUefiCapable)
        assertEquals("CCCOMA_X64FRE_EN-US_DV9", meta.volumeId)
        assertEquals(DetectedOsFamily.WINDOWS_11, meta.detectedOs)
    }

    @Test
    fun qemuCommandBuilderConfiguresWindows11AndAndroid17WithFullDrivers() {
        val env = RuntimeEnvironmentStatus(
            qemuBinaryPath = "/data/user/0/com.isobox.vm/files/qemu/bin/qemu-system-x86_64",
            qemuBinaryReady = true,
            ovmfCodePath = "/fw/OVMF_CODE.fd",
            ovmfCodeReady = true,
            ovmfVarsTemplatePath = "/fw/OVMF_VARS.fd",
            ovmfVarsReady = true,
            swtpmPath = "/bin/swtpm",
            swtpmReady = true,
            virtioIsoPath = "/fw/virtio-win.iso",
            virtioIsoReady = true,
        )

        val win11 = VmConfig(
            name = "Windows 11 Pro",
            preset = VmPreset.WINDOWS_11,
            executionMode = VmExecutionMode.LOCAL_BINARY,
            isoPathOverride = "/sdcard/Download/win11.iso",
            diskPath = "/disks/win11.qcow2",
            diskFormat = DiskFormat.QCOW2,
            ramMb = 4096,
            cpuCores = 4,
            firmware = BootFirmware.UEFI_OVMF,
            enableTpm2 = true,
            storageBus = StorageBus.SATA_AHCI,
            networkAdapter = NetworkAdapter.E1000E,
            vgaAdapter = VgaAdapter.STD_VGA,
            performanceProfile = PerformanceProfile.TURBO_MAX,
            enableAudio = true,
            enableAllDrivers = true,
        )

        val winArgs = QemuCommandBuilder.buildArguments(
            vm = win11,
            env = env,
            hasKvm = false,
            tpmSocketPath = "/tmp/isobox_tpm_win11.sock",
            displaySocketPath = "/data/user/0/com.isobox.vm/files/qemu/run/display_test.sock",
        )
        assertTrue(winArgs.contains("q35"))
        assertTrue(winArgs.contains("tcg,thread=multi,tb-size=1024"))
        assertTrue(winArgs.contains("tpm-tis,tpmdev=tpm0"))
        assertTrue(winArgs.contains("intel-hda"))
        assertTrue(winArgs.contains("virtio-balloon-pci"))
        assertTrue(winArgs.contains("virtio-rng-pci"))
        assertTrue(winArgs.contains("usb-tablet"))
        assertTrue(winArgs.any { it.contains("aio=threads") })
        assertTrue(winArgs.contains("unix:/data/user/0/com.isobox.vm/files/qemu/run/display_test.sock"))

        val android17 = VmConfig(
            name = "Android 17 PC",
            preset = VmPreset.ANDROID_17_PC,
            executionMode = VmExecutionMode.TERMUX_BRIDGE,
            isoPathOverride = "/sdcard/Download/android-17-pc.iso",
            cloudIsoUrl = "https://example.com/android-17-pc.iso",
            diskPath = "/disks/a17.qcow2",
            enableTpm2 = false,
            storageBus = StorageBus.VIRTIO_SCSI,
            networkAdapter = NetworkAdapter.VIRTIO_NET,
            vgaAdapter = VgaAdapter.VIRTIO_VGA,
        )
        val script = QemuCommandBuilder.buildTermuxLaunchScript(android17, env, hasKvm = true)
        assertTrue(script.contains("curl -L -C -"))
        assertTrue(script.contains("-machine q35"))
        assertTrue(script.contains("-accel kvm"))
        assertTrue(script.contains("virtio-scsi-pci"))
        assertTrue(script.contains("virtio-net-pci"))
    }

    @Test
    fun vmConfigJsonRoundTripPreservesAllFields() {
        val original = VmConfig(
            name = "Android 17 PC",
            preset = VmPreset.ANDROID_17_PC,
            cloudIsoUrl = "https://platform.lightning.ai/file.iso",
            performanceProfile = PerformanceProfile.TURBO_MAX,
            enableAudio = true,
            enableAllDrivers = true,
            ramMb = 4096,
            cpuCores = 4,
        )
        val restored = VmConfig.fromJson(original.toJson())
        assertEquals(original.name, restored.name)
        assertEquals(original.preset, restored.preset)
        assertEquals(original.cloudIsoUrl, restored.cloudIsoUrl)
        assertEquals(original.performanceProfile, restored.performanceProfile)
        assertEquals(original.enableAudio, restored.enableAudio)
        assertEquals(original.enableAllDrivers, restored.enableAllDrivers)
    }

    @Test
    fun vncDesAuthReversesKeyBitsAndEncrypts16Bytes() {
        assertEquals(0x80.toByte(), RfbClient.reverseBits(0x01.toByte()))
        assertEquals(0x55.toByte(), RfbClient.reverseBits(0xAA.toByte()))
        val challenge = ByteArray(16) { it.toByte() }
        val response = RfbClient.encryptVncChallenge(challenge, "secret123")
        assertEquals(16, response.size)
    }

    @Test
    fun isoCatalogIsSortedAlphabeticallyWithValidUrls() {
        val entries = com.isobox.vm.data.IsoCatalog.entries
        assertTrue(entries.size >= 20)
        val ids = entries.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        val namesLower = entries.map { it.name.lowercase() }
        assertEquals(namesLower.sorted(), namesLower)
        entries.forEach { entry ->
            assertTrue(entry.officialPageUrl.startsWith("http://") || entry.officialPageUrl.startsWith("https://"))
            entry.directDownloadUrl?.let { url ->
                assertTrue(url.startsWith("http://") || url.startsWith("https://"))
            }
        }
    }

    @Test
    fun alpineMinirootfsExtractsCleanly() {
        val assetFile = java.io.File("src/main/assets/${com.isobox.vm.engine.AlpineRootfsManager.ASSET_PATH}")
        assertTrue("Expected bundled Alpine tarball at ${assetFile.absolutePath}", assetFile.exists())
        val dest = tempFolder.newFolder("alpine_root")
        assetFile.inputStream().use { input ->
            com.isobox.vm.engine.AlpineRootfsManager.extractTarGz(input, dest)
        }
        val release = java.io.File(dest, "etc/alpine-release")
        assertTrue("etc/alpine-release should exist after extraction", release.exists())
        assertEquals("3.21.3", release.readText().trim())
        assertTrue("bin/busybox should exist", java.io.File(dest, "bin/busybox").exists())
        assertTrue("etc/os-release should exist", java.io.File(dest, "etc/os-release").exists())
    }
}
