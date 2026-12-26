package com.isobox.vm

import com.isobox.vm.data.BootFirmware
import com.isobox.vm.data.DiskFormat
import com.isobox.vm.data.NetworkAdapter
import com.isobox.vm.data.PerformanceProfile
import com.isobox.vm.data.RuntimeEnvironmentStatus
import com.isobox.vm.data.SharedFolderMode
import com.isobox.vm.data.StorageBus
import com.isobox.vm.data.VgaAdapter
import com.isobox.vm.data.VmConfig
import com.isobox.vm.data.VmExecutionMode
import com.isobox.vm.data.VmPreset
import com.isobox.vm.engine.DiskManager
import com.isobox.vm.engine.QemuCommandBuilder
import com.isobox.vm.vnc.X11Keysyms
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.ServerSocket
import java.util.concurrent.TimeUnit

class QemuCommandSuiteTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun testEnv(
        qemuBin: String = "/usr/bin/qemu-system-x86_64",
        ovmfCode: String = "/firmware/OVMF_CODE.fd",
        ovmfVars: String = "/firmware/OVMF_VARS.fd",
    ) = RuntimeEnvironmentStatus(
        qemuBinaryPath = qemuBin,
        qemuBinaryReady = true,
        ovmfCodePath = ovmfCode,
        ovmfCodeReady = true,
        ovmfVarsTemplatePath = ovmfVars,
        ovmfVarsReady = true,
        swtpmPath = "/usr/bin/swtpm",
        swtpmReady = true,
        virtioIsoPath = "/firmware/virtio-win.iso",
        virtioIsoReady = true,
    )

    private fun argValueAfter(args: List<String>, flag: String): String? {
        val idx = args.indexOf(flag)
        return if (idx >= 0 && idx + 1 < args.size) args[idx + 1] else null
    }

    private fun findFreePort(): Int = ServerSocket(0).use { it.localPort }

    // -------------------------------------------------------------------------
    // Unit tests: QEMU flag invariants & compatibility
    // -------------------------------------------------------------------------

    @Test
    fun neverCombinesMachineAccelWithSeparateAccelFlag() {
        val env = testEnv()
        for (preset in VmPreset.entries) {
            for (profile in PerformanceProfile.entries) {
                for (hasKvm in listOf(false, true)) {
                    val vm = VmConfig(
                        name = "Test ${preset.name}",
                        preset = preset,
                        performanceProfile = profile,
                        isoPathOverride = "/isos/test.iso",
                        diskPath = "/disks/test.qcow2",
                    )
                    val args = QemuCommandBuilder.buildArguments(
                        vm = vm,
                        env = env,
                        hasKvm = hasKvm,
                        displaySocketPath = "/run/display.sock",
                    )
                    val machine = argValueAfter(args, "-machine") ?: ""
                    val accel = argValueAfter(args, "-accel") ?: ""
                    assertFalse(
                        "Machine flag must not include accel= for $preset/$profile/kvm=$hasKvm: $machine",
                        machine.contains("accel="),
                    )
                    assertTrue(
                        "Separate -accel flag must be present for $preset/$profile/kvm=$hasKvm",
                        accel.isNotBlank(),
                    )
                    if (hasKvm) {
                        assertEquals("kvm", accel)
                    } else {
                        assertTrue("Expected TCG accel, got: $accel", accel.startsWith("tcg"))
                    }
                }
            }
        }
    }

    @Test
    fun usbFatSharedFolderUsesSnapshotOverlayToPreventReadOnlyCrash() {
        val env = testEnv()
        for (mode in listOf(SharedFolderMode.USB_FAT, SharedFolderMode.BOTH)) {
            val vm = VmConfig(
                name = "Shared Test",
                enableSharedFolder = true,
                sharedFolderMode = mode,
                isoPathOverride = "/isos/alpine.iso",
            )
            val args = QemuCommandBuilder.buildArguments(
                vm = vm,
                env = env,
                hasKvm = false,
                sharedFolderGuestPath = "/shared",
            )
            val driveArg = args.firstOrNull { it.contains("id=shareddisk") } ?: ""
            assertTrue("Expected fat:ro:/shared drive for $mode, got: $driveArg", driveArg.startsWith("file=fat:ro:/shared,"))
            assertTrue(
                "Expected snapshot=on for usb-storage compatibility ($mode), got: $driveArg",
                driveArg.contains("snapshot=on"),
            )
            assertTrue("Expected usb-storage device for $mode", args.contains("usb-storage,drive=shareddisk"))
        }
    }

    @Test
    fun usbFatAddsXhciControllerEvenWhenUsbTabletDisabled() {
        val vm = VmConfig(
            name = "No Tablet",
            enableUsbTablet = false,
            enableSharedFolder = true,
            sharedFolderMode = SharedFolderMode.USB_FAT,
            isoPathOverride = "/isos/alpine.iso",
        )
        val args = QemuCommandBuilder.buildArguments(
            vm = vm,
            env = testEnv(),
            hasKvm = false,
            sharedFolderGuestPath = "/shared",
        )
        assertTrue("Expected -usb flag", args.contains("-usb"))
        assertTrue("Expected qemu-xhci controller", args.contains("qemu-xhci"))
        assertFalse("Did not expect usb-tablet", args.contains("usb-tablet"))
        assertTrue("Expected usb-storage attached", args.contains("usb-storage,drive=shareddisk"))
    }

    @Test
    fun virtio9pAndDisabledSharedFolderEmitCorrectArgs() {
        val env = testEnv()

        val vm9p = VmConfig(
            name = "9p Test",
            enableSharedFolder = true,
            sharedFolderMode = SharedFolderMode.VIRTIO_9P,
            isoPathOverride = "/isos/linux.iso",
        )
        val args9p = QemuCommandBuilder.buildArguments(vm9p, env, hasKvm = false, sharedFolderGuestPath = "/shared")
        assertTrue(args9p.any { it.contains("local,id=fsdev0,path=/shared,security_model=none") })
        assertTrue(args9p.contains("virtio-9p-pci,fsdev=fsdev0,mount_tag=shared"))
        assertFalse(args9p.any { it.contains("id=shareddisk") })

        val vmOff = vm9p.copy(enableSharedFolder = false)
        val argsOff = QemuCommandBuilder.buildArguments(vmOff, env, hasKvm = false, sharedFolderGuestPath = "/shared")
        assertFalse(argsOff.any { it.contains("shareddisk") })
        assertFalse(argsOff.any { it.contains("virtio-9p-pci") })
        assertFalse(argsOff.any { it.contains("fsdev0") })
    }

    @Test
    fun presetsDefaultToSafeStdVgaForAlpineCompatibility() {
        assertEquals(VgaAdapter.STD_VGA, VmPreset.ANDROID_17_PC.defaultVga)
        assertEquals(VgaAdapter.STD_VGA, VmPreset.LINUX_MODERN.defaultVga)
    }

    @Test
    fun storageBusesEmitExpectedDeviceTopology() {
        val env = testEnv()

        val sataVm = VmConfig(
            name = "SATA",
            storageBus = StorageBus.SATA_AHCI,
            diskPath = "/disks/os.qcow2",
            diskFormat = DiskFormat.QCOW2,
            isoPathOverride = "/isos/install.iso",
            secondaryIsoPath = "/firmware/virtio-win.iso",
        )
        val sataArgs = QemuCommandBuilder.buildArguments(sataVm, env, hasKvm = false)
        assertTrue(sataArgs.contains("ide-hd,bus=ide.0,drive=osdisk"))
        assertTrue(sataArgs.contains("ide-cd,bus=ide.1,drive=installiso"))
        assertTrue(sataArgs.contains("ide-cd,bus=ide.2,drive=driveriso"))

        val scsiVm = sataVm.copy(storageBus = StorageBus.VIRTIO_SCSI)
        val scsiArgs = QemuCommandBuilder.buildArguments(scsiVm, env, hasKvm = false)
        assertTrue(scsiArgs.contains("virtio-scsi-pci,id=scsi0"))
        assertTrue(scsiArgs.contains("scsi-hd,bus=scsi0.0,drive=osdisk"))
        assertTrue(scsiArgs.contains("scsi-cd,bus=scsi0.0,drive=installiso"))
        assertTrue(scsiArgs.contains("scsi-cd,bus=scsi0.0,drive=driveriso"))

        val ideVm = sataVm.copy(storageBus = StorageBus.IDE)
        val ideArgs = QemuCommandBuilder.buildArguments(ideVm, env, hasKvm = false)
        assertEquals("/disks/os.qcow2", argValueAfter(ideArgs, "-hda"))
        assertEquals("/isos/install.iso", argValueAfter(ideArgs, "-cdrom"))
        assertTrue(ideArgs.any { it.contains("file=/firmware/virtio-win.iso") && it.contains("index=3") })
    }

    @Test
    fun clampsOutOfRangeResourcesSafely() {
        val env = testEnv()
        val lowVm = VmConfig(name = "Low", ramMb = 0, cpuCores = 0, tbCacheMb = 4)
        val lowArgs = QemuCommandBuilder.buildArguments(lowVm, env, hasKvm = false)
        assertEquals("1M", argValueAfter(lowArgs, "-m"))
        assertEquals("cores=1,threads=1,sockets=1", argValueAfter(lowArgs, "-smp"))
        assertTrue(argValueAfter(lowArgs, "-accel")!!.contains("tb-size="))

        val highVm = VmConfig(name = "High", ramMb = 999_999, cpuCores = 128, tbCacheMb = 8192)
        val highArgs = QemuCommandBuilder.buildArguments(highVm, env, hasKvm = false)
        assertEquals("32768M", argValueAfter(highArgs, "-m"))
        assertEquals("cores=16,threads=1,sockets=1", argValueAfter(highArgs, "-smp"))
        assertEquals("tcg,thread=multi,tb-size=1024", argValueAfter(highArgs, "-accel"))
    }

    @Test
    fun firmwareBootOrderNetworkDisplayAndExtraArgs() {
        val env = testEnv()
        val biosVm = VmConfig(
            name = "Legacy BIOS",
            firmware = BootFirmware.LEGACY_BIOS,
            bootFromIsoFirst = false,
            networkAdapter = NetworkAdapter.NONE,
            vgaAdapter = VgaAdapter.RAMFB,
            enableAudio = false,
            enableAllDrivers = false,
            enableTpm2 = false,
            enableSharedFolder = false,
            extraArgs = "-global \"driver=cfi.pflash01,property=secure,value=off\" -name 'Test Box'",
        )
        val args = QemuCommandBuilder.buildArguments(biosVm, env, hasKvm = false)
        assertFalse(args.any { it.contains("if=pflash") })
        assertEquals("order=cd,menu=on", argValueAfter(args, "-boot"))
        assertEquals("none", argValueAfter(args, "-nic"))
        assertEquals("none", argValueAfter(args, "-vga"))
        assertTrue(args.contains("ramfb"))
        assertFalse(args.contains("-audiodev"))
        assertFalse(args.contains("virtio-balloon-pci"))
        assertFalse(args.contains("tpm-tis,tpmdev=tpm0"))
        assertEquals("driver=cfi.pflash01,property=secure,value=off", argValueAfter(args, "-global"))
        assertEquals("Test Box", argValueAfter(args, "-name"))
    }

    @Test
    fun safeSlugAndReadableCommandHandleEdgeCases() {
        assertEquals("alpine_linux_standard", QemuCommandBuilder.safeSlug("Alpine Linux (Standard)"))
        assertEquals("android_17_x86_64", QemuCommandBuilder.safeSlug("Android 17 (x86_64)"))
        assertEquals("vm", QemuCommandBuilder.safeSlug("!!!   "))
        assertEquals("", QemuCommandBuilder.formatReadableCommand(emptyList()))

        val formatted = QemuCommandBuilder.formatReadableCommand(
            listOf("qemu-system-x86_64", "-name", "My VM", "-m", "1024M"),
        )
        assertTrue(formatted.contains("'My VM'"))
        assertTrue(formatted.contains("-m 1024M"))
    }

    @Test
    fun vmConfigSharedFolderJsonRoundTrip() {
        val original = VmConfig(
            name = "Alpine Linux (Standard)",
            preset = VmPreset.LINUX_MODERN,
            executionMode = VmExecutionMode.LOCAL_BINARY,
            enableSharedFolder = true,
            sharedFolderPath = "/data/user/0/com.isobox.vm/files/shared",
            sharedFolderMode = SharedFolderMode.USB_FAT,
            vgaAdapter = VgaAdapter.STD_VGA,
        )
        val restored = VmConfig.fromJson(original.toJson())
        assertEquals(original.enableSharedFolder, restored.enableSharedFolder)
        assertEquals(original.sharedFolderPath, restored.sharedFolderPath)
        assertEquals(original.sharedFolderMode, restored.sharedFolderMode)
        assertEquals(original.vgaAdapter, restored.vgaAdapter)
        assertEquals(original.executionMode, restored.executionMode)
    }

    @Test
    fun tpmOmittedInLocalBinaryWithoutSocketAndIncludedWhenProvided() {
        val env = testEnv()
        val vm = VmConfig(
            name = "Win11 Local",
            preset = VmPreset.WINDOWS_11,
            executionMode = VmExecutionMode.LOCAL_BINARY,
            enableTpm2 = true,
        )
        val noSockArgs = QemuCommandBuilder.buildArguments(vm, env, hasKvm = false)
        assertFalse("Must not emit literal \$TMPDIR in LOCAL_BINARY mode", noSockArgs.any { it.contains("\$TMPDIR") })
        assertFalse("Must not emit tpm-tis without a socket path", noSockArgs.contains("tpm-tis,tpmdev=tpm0"))

        val withSockArgs = QemuCommandBuilder.buildArguments(vm, env, hasKvm = false, tpmSocketPath = "/tmp/tpm.sock")
        assertTrue(withSockArgs.contains("tpm-tis,tpmdev=tpm0"))
        assertTrue(withSockArgs.any { it.contains("/tmp/tpm.sock") })
    }

    @Test
    fun x11KeysymsCoverAllPcKeys() {
        val specialKeys = listOf(
            X11Keysyms.BACKSPACE,
            X11Keysyms.TAB,
            X11Keysyms.RETURN,
            X11Keysyms.PAUSE,
            X11Keysyms.SCROLL_LOCK,
            X11Keysyms.ESCAPE,
            X11Keysyms.DELETE,
            X11Keysyms.HOME,
            X11Keysyms.LEFT,
            X11Keysyms.UP,
            X11Keysyms.RIGHT,
            X11Keysyms.DOWN,
            X11Keysyms.PAGE_UP,
            X11Keysyms.PAGE_DOWN,
            X11Keysyms.END,
            X11Keysyms.PRINT_SCREEN,
            X11Keysyms.INSERT,
            X11Keysyms.MENU,
            X11Keysyms.NUM_LOCK,
            X11Keysyms.F1,
            X11Keysyms.F2,
            X11Keysyms.F3,
            X11Keysyms.F4,
            X11Keysyms.F5,
            X11Keysyms.F6,
            X11Keysyms.F7,
            X11Keysyms.F8,
            X11Keysyms.F9,
            X11Keysyms.F10,
            X11Keysyms.F11,
            X11Keysyms.F12,
            X11Keysyms.SHIFT_L,
            X11Keysyms.SHIFT_R,
            X11Keysyms.CONTROL_L,
            X11Keysyms.CONTROL_R,
            X11Keysyms.CAPS_LOCK,
            X11Keysyms.ALT_L,
            X11Keysyms.ALT_R,
            X11Keysyms.SUPER_L,
            X11Keysyms.SUPER_R,
        )
        assertEquals("All special PC keysyms must be unique", specialKeys.size, specialKeys.toSet().size)
        specialKeys.forEach { assertNotEquals(0, it) }
        assertEquals('a'.code, X11Keysyms.fromChar('a'))
        assertEquals('Z'.code, X11Keysyms.fromChar('Z'))
        assertEquals(' '.code, X11Keysyms.fromChar(' '))
        assertEquals(X11Keysyms.RETURN, X11Keysyms.fromChar('\n'))
        assertEquals(X11Keysyms.TAB, X11Keysyms.fromChar('\t'))
        assertEquals(X11Keysyms.BACKSPACE, X11Keysyms.fromChar('\b'))
        assertEquals(0x010000E9, X11Keysyms.fromChar('é'))
    }

    // -------------------------------------------------------------------------
    // Real qemu-system-x86_64 integration smoke tests (run whenever QEMU exists)
    // -------------------------------------------------------------------------

    private fun qemuAvailable(): Boolean =
        File("/usr/bin/qemu-system-x86_64").canExecute() &&
            File("/usr/share/OVMF/OVMF_CODE_4M.fd").exists() &&
            File("/usr/share/OVMF/OVMF_VARS_4M.fd").exists()

    private fun assertQemuStaysAlive(label: String, args: List<String>) {
        val process = ProcessBuilder(args).redirectErrorStream(true).start()
        val exitedEarly = process.waitFor(1500, TimeUnit.MILLISECONDS)
        if (exitedEarly) {
            val output = process.inputStream.bufferedReader().readText()
            val code = process.exitValue()
            throw AssertionError("QEMU [$label] exited early with code $code:\nCommand: ${args.joinToString(" ")}\nOutput:\n$output")
        }
        process.destroyForcibly()
        process.waitFor(3, TimeUnit.SECONDS)
    }

    private fun realEnv(varsCopy: File) = testEnv(
        qemuBin = "/usr/bin/qemu-system-x86_64",
        ovmfCode = "/usr/share/OVMF/OVMF_CODE_4M.fd",
        ovmfVars = varsCopy.absolutePath,
    )

    @Test
    fun realQemuAcceptsAlpineStandardProfileWithEmptySharedFolder() {
        assumeTrue("qemu-system-x86_64 / OVMF not installed on host", qemuAvailable())

        val sharedEmpty = tempFolder.newFolder("shared_empty")
        val runDir = tempFolder.newFolder("run_alpine_empty")
        val varsCopy = tempFolder.newFile("vars_empty.fd")
        File("/usr/share/OVMF/OVMF_VARS_4M.fd").copyTo(varsCopy, overwrite = true)
        val iso = tempFolder.newFile("alpine.iso").apply { writeBytes(ByteArray(2048 * 16)) }

        val vm = VmConfig(
            name = "Alpine Linux (Standard)",
            preset = VmPreset.LINUX_MODERN,
            executionMode = VmExecutionMode.LOCAL_BINARY,
            isoPathOverride = iso.absolutePath,
            storageBus = StorageBus.VIRTIO_SCSI,
            networkAdapter = NetworkAdapter.VIRTIO_NET,
            vgaAdapter = VgaAdapter.STD_VGA,
            ramMb = 1024,
            cpuCores = 2,
            enableAudio = true,
            enableAllDrivers = true,
            enableUsbTablet = true,
            enableSharedFolder = true,
            sharedFolderMode = SharedFolderMode.USB_FAT,
            qmpPort = findFreePort(),
        )
        val args = QemuCommandBuilder.buildArguments(
            vm = vm,
            env = realEnv(varsCopy),
            hasKvm = false,
            perVmOvmfVarsPath = varsCopy.absolutePath,
            displaySocketPath = File(runDir, "display.sock").absolutePath,
            sharedFolderGuestPath = sharedEmpty.absolutePath,
        )
        assertQemuStaysAlive("Alpine empty shared", args)
    }

    @Test
    fun realQemuAcceptsPopulatedSharedFolderAndPureKotlinQcow2Disk() {
        assumeTrue("qemu-system-x86_64 / OVMF not installed on host", qemuAvailable())

        val sharedDir = tempFolder.newFolder("shared_files")
        File(sharedDir, "hello.txt").writeText("IsoBox shared folder test")
        val runDir = tempFolder.newFolder("run_alpine_full")
        val varsCopy = tempFolder.newFile("vars_full.fd")
        File("/usr/share/OVMF/OVMF_VARS_4M.fd").copyTo(varsCopy, overwrite = true)
        val iso = tempFolder.newFile("alpine_full.iso").apply { writeBytes(ByteArray(2048 * 16)) }
        val qcow2 = tempFolder.newFile("disk.qcow2")
        DiskManager.createQcow2V3Image(qcow2, 20L * DiskManager.GIB)

        val vm = VmConfig(
            name = "Alpine Full",
            preset = VmPreset.LINUX_MODERN,
            executionMode = VmExecutionMode.LOCAL_BINARY,
            isoPathOverride = iso.absolutePath,
            diskPath = qcow2.absolutePath,
            diskFormat = DiskFormat.QCOW2,
            storageBus = StorageBus.VIRTIO_SCSI,
            networkAdapter = NetworkAdapter.VIRTIO_NET,
            vgaAdapter = VgaAdapter.STD_VGA,
            ramMb = 1024,
            cpuCores = 2,
            enableAudio = true,
            enableAllDrivers = true,
            enableUsbTablet = true,
            enableSharedFolder = true,
            sharedFolderMode = SharedFolderMode.USB_FAT,
            qmpPort = findFreePort(),
        )
        val args = QemuCommandBuilder.buildArguments(
            vm = vm,
            env = realEnv(varsCopy),
            hasKvm = false,
            perVmOvmfVarsPath = varsCopy.absolutePath,
            displaySocketPath = File(runDir, "display.sock").absolutePath,
            sharedFolderGuestPath = sharedDir.absolutePath,
        )
        assertQemuStaysAlive("Alpine full QCOW2 + shared files", args)
    }

    @Test
    fun realQemuAcceptsSataAhciWithTwoIsosAndE1000e() {
        assumeTrue("qemu-system-x86_64 / OVMF not installed on host", qemuAvailable())

        val sharedDir = tempFolder.newFolder("shared_sata")
        val runDir = tempFolder.newFolder("run_sata")
        val varsCopy = tempFolder.newFile("vars_sata.fd")
        File("/usr/share/OVMF/OVMF_VARS_4M.fd").copyTo(varsCopy, overwrite = true)
        val iso = tempFolder.newFile("win10.iso").apply { writeBytes(ByteArray(2048 * 16)) }
        val driverIso = tempFolder.newFile("virtio-win.iso").apply { writeBytes(ByteArray(2048 * 16)) }
        val qcow2 = tempFolder.newFile("win10.qcow2")
        DiskManager.createQcow2V3Image(qcow2, 40L * DiskManager.GIB)

        val vm = VmConfig(
            name = "Windows 10 SATA",
            preset = VmPreset.WINDOWS_10,
            executionMode = VmExecutionMode.LOCAL_BINARY,
            isoPathOverride = iso.absolutePath,
            secondaryIsoPath = driverIso.absolutePath,
            diskPath = qcow2.absolutePath,
            diskFormat = DiskFormat.QCOW2,
            storageBus = StorageBus.SATA_AHCI,
            networkAdapter = NetworkAdapter.E1000E,
            vgaAdapter = VgaAdapter.STD_VGA,
            ramMb = 1024,
            cpuCores = 2,
            enableTpm2 = false,
            enableSharedFolder = true,
            sharedFolderMode = SharedFolderMode.USB_FAT,
            qmpPort = findFreePort(),
        )
        val args = QemuCommandBuilder.buildArguments(
            vm = vm,
            env = realEnv(varsCopy),
            hasKvm = false,
            perVmOvmfVarsPath = varsCopy.absolutePath,
            displaySocketPath = File(runDir, "display.sock").absolutePath,
            sharedFolderGuestPath = sharedDir.absolutePath,
        )
        assertQemuStaysAlive("SATA AHCI + 2 ISOs + E1000E", args)
    }

    @Test
    fun realQemuAcceptsLegacyBiosIdeAndNoTabletSharedUsb() {
        assumeTrue("qemu-system-x86_64 / OVMF not installed on host", qemuAvailable())

        val sharedDir = tempFolder.newFolder("shared_bios")
        val runDir = tempFolder.newFolder("run_bios")
        val varsCopy = tempFolder.newFile("vars_bios.fd")
        val iso = tempFolder.newFile("legacy.iso").apply { writeBytes(ByteArray(2048 * 16)) }
        val raw = tempFolder.newFile("legacy.img")
        DiskManager.createSparseRawImage(raw, 256L * 1024 * 1024)

        val vm = VmConfig(
            name = "Legacy IDE",
            preset = VmPreset.WINDOWS_LEGACY,
            executionMode = VmExecutionMode.LOCAL_BINARY,
            firmware = BootFirmware.LEGACY_BIOS,
            isoPathOverride = iso.absolutePath,
            diskPath = raw.absolutePath,
            diskFormat = DiskFormat.RAW,
            storageBus = StorageBus.IDE,
            networkAdapter = NetworkAdapter.RTL8139,
            vgaAdapter = VgaAdapter.STD_VGA,
            ramMb = 512,
            cpuCores = 1,
            enableUsbTablet = false,
            enableSharedFolder = true,
            sharedFolderMode = SharedFolderMode.USB_FAT,
            qmpPort = findFreePort(),
        )
        val args = QemuCommandBuilder.buildArguments(
            vm = vm,
            env = realEnv(varsCopy),
            hasKvm = false,
            displaySocketPath = File(runDir, "display.sock").absolutePath,
            sharedFolderGuestPath = sharedDir.absolutePath,
        )
        assertQemuStaysAlive("Legacy BIOS IDE + RTL8139 + USB shared without tablet", args)
    }

    @Test
    fun realQemuAcceptsRamfbAndNoNetwork() {
        assumeTrue("qemu-system-x86_64 / OVMF not installed on host", qemuAvailable())

        val runDir = tempFolder.newFolder("run_ramfb")
        val varsCopy = tempFolder.newFile("vars_ramfb.fd")
        File("/usr/share/OVMF/OVMF_VARS_4M.fd").copyTo(varsCopy, overwrite = true)

        val vm = VmConfig(
            name = "RAMFB Minimal",
            executionMode = VmExecutionMode.LOCAL_BINARY,
            storageBus = StorageBus.VIRTIO_SCSI,
            networkAdapter = NetworkAdapter.NONE,
            vgaAdapter = VgaAdapter.RAMFB,
            ramMb = 512,
            cpuCores = 1,
            enableAudio = false,
            enableAllDrivers = false,
            enableSharedFolder = false,
            qmpPort = findFreePort(),
        )
        val args = QemuCommandBuilder.buildArguments(
            vm = vm,
            env = realEnv(varsCopy),
            hasKvm = false,
            perVmOvmfVarsPath = varsCopy.absolutePath,
            displaySocketPath = File(runDir, "display.sock").absolutePath,
        )
        assertQemuStaysAlive("RAMFB + no network", args)
    }

    @Test
    fun realQemuSnapshotSucceedsWithValidTmpDirAndFailsWithMissingTmpDir() {
        assumeTrue("qemu-system-x86_64 / OVMF not installed on host", qemuAvailable())

        val sharedDir = tempFolder.newFolder("shared_tmpdir")
        val tmpDir = tempFolder.newFolder("guest_tmp")
        val runDir = tempFolder.newFolder("run_tmpdir")
        val varsCopy = tempFolder.newFile("vars_tmpdir.fd")
        File("/usr/share/OVMF/OVMF_VARS_4M.fd").copyTo(varsCopy, overwrite = true)

        val vm = VmConfig(
            name = "TmpDir Test",
            executionMode = VmExecutionMode.LOCAL_BINARY,
            storageBus = StorageBus.VIRTIO_SCSI,
            networkAdapter = NetworkAdapter.VIRTIO_NET,
            vgaAdapter = VgaAdapter.STD_VGA,
            ramMb = 512,
            cpuCores = 1,
            enableTpm2 = false,
            enableSharedFolder = true,
            sharedFolderMode = SharedFolderMode.USB_FAT,
            qmpPort = findFreePort(),
        )
        val args = QemuCommandBuilder.buildArguments(
            vm = vm,
            env = realEnv(varsCopy),
            hasKvm = false,
            perVmOvmfVarsPath = varsCopy.absolutePath,
            displaySocketPath = File(runDir, "display.sock").absolutePath,
            sharedFolderGuestPath = sharedDir.absolutePath,
        )

        // Confirm missing TMPDIR reproduces the Android PRoot error
        val badProc = ProcessBuilder(args).redirectErrorStream(true).apply {
            environment()["TMPDIR"] = "/nonexistent/data/user/0/com.isobox.vm/cache"
        }.start()
        assertTrue("Expected QEMU to fail when TMPDIR does not exist", badProc.waitFor(5, TimeUnit.SECONDS))
        val badOutput = badProc.inputStream.bufferedReader().readText()
        assertTrue("Expected temporary file error, got: $badOutput", badOutput.contains("Could not open temporary file"))

        // Confirm valid TMPDIR (/tmp-equivalent) stays alive cleanly
        val goodProc = ProcessBuilder(args).redirectErrorStream(true).apply {
            environment()["TMPDIR"] = tmpDir.absolutePath
            environment()["TMP"] = tmpDir.absolutePath
            environment()["TEMP"] = tmpDir.absolutePath
        }.start()
        val exitedEarly = goodProc.waitFor(1500, TimeUnit.MILLISECONDS)
        if (exitedEarly) {
            val out = goodProc.inputStream.bufferedReader().readText()
            throw AssertionError("QEMU exited early even with valid TMPDIR:\n$out")
        }
        goodProc.destroyForcibly()
        goodProc.waitFor(3, TimeUnit.SECONDS)
    }

    @Test
    fun bootToBiosExtendsSplashTimeAndRoundTripsJson() {
        val vm = VmConfig(name = "BIOS Test", bootToBios = true, bootFromIsoFirst = true)
        val restored = VmConfig.fromJson(vm.toJson())
        assertTrue(restored.bootToBios)

        val args = QemuCommandBuilder.buildArguments(restored, testEnv(), hasKvm = false)
        assertEquals("order=dc,menu=on,splash-time=10000", argValueAfter(args, "-boot"))

        val normalArgs = QemuCommandBuilder.buildArguments(vm.copy(bootToBios = false), testEnv(), hasKvm = false)
        assertEquals("order=dc,menu=on", argValueAfter(normalArgs, "-boot"))
    }

    @Test
    fun cpuModelsAreUniqueAndAcceptedByRealQemu() {
        val models = com.isobox.vm.data.CpuModels.options
        assertTrue("Expected 20+ Limbo-style CPUs, got ${models.size}", models.size >= 24)
        assertEquals(models.size, models.map { it.qemuId }.toSet().size)

        assumeTrue("qemu-system-x86_64 / OVMF not installed on host", qemuAvailable())
        val varsCopy = tempFolder.newFile("vars_cpu.fd")
        File("/usr/share/OVMF/OVMF_VARS_4M.fd").copyTo(varsCopy, overwrite = true)

        listOf("max", "qemu64", "qemu32", "Nehalem", "SandyBridge", "IvyBridge", "Haswell", "Broadwell", "Skylake-Client", "EPYC", "core2duo", "pentium3").forEach { cpu ->
            val runDir = tempFolder.newFolder("run_cpu_$cpu")
            val vm = VmConfig(
                name = "CPU $cpu",
                cpuModel = cpu,
                firmware = BootFirmware.LEGACY_BIOS,
                vgaAdapter = VgaAdapter.STD_VGA,
                ramMb = 512,
                cpuCores = 1,
                enableTpm2 = false,
                enableSharedFolder = false,
                enableAudio = false,
                enableAllDrivers = false,
                bootToBios = (cpu == "Haswell"),
                qmpPort = findFreePort(),
            )
            val args = QemuCommandBuilder.buildArguments(
                vm = vm,
                env = realEnv(varsCopy),
                hasKvm = false,
                displaySocketPath = File(runDir, "display.sock").absolutePath,
            )
            assertQemuStaysAlive("CPU=$cpu", args)
        }
    }

    @Test
    fun allGpuAdaptersEmitExpectedQemuFlags() {
        val env = testEnv()
        assertEquals(10, VgaAdapter.entries.size)
        assertEquals("std", argValueAfter(QemuCommandBuilder.buildArguments(VmConfig(name = "g", vgaAdapter = VgaAdapter.STD_VGA), env, false), "-vga"))
        assertEquals("virtio", argValueAfter(QemuCommandBuilder.buildArguments(VmConfig(name = "g", vgaAdapter = VgaAdapter.VIRTIO_VGA), env, false), "-vga"))
        val virglArgs = QemuCommandBuilder.buildArguments(VmConfig(name = "g", vgaAdapter = VgaAdapter.VIRTIO_GL), env, false)
        assertEquals("none", argValueAfter(virglArgs, "-vga"))
        assertTrue(virglArgs.contains("virtio-vga-gl"))
        assertEquals("egl-headless", argValueAfter(virglArgs, "-display"))
        assertEquals("qxl", argValueAfter(QemuCommandBuilder.buildArguments(VmConfig(name = "g", vgaAdapter = VgaAdapter.QXL), env, false), "-vga"))
        assertEquals("vmware", argValueAfter(QemuCommandBuilder.buildArguments(VmConfig(name = "g", vgaAdapter = VgaAdapter.VMWARE_SVGA), env, false), "-vga"))
        assertEquals("cirrus", argValueAfter(QemuCommandBuilder.buildArguments(VmConfig(name = "g", vgaAdapter = VgaAdapter.CIRRUS), env, false), "-vga"))
        assertEquals("none", argValueAfter(QemuCommandBuilder.buildArguments(VmConfig(name = "g", vgaAdapter = VgaAdapter.NONE), env, false), "-vga"))

        val ramfbArgs = QemuCommandBuilder.buildArguments(VmConfig(name = "g", vgaAdapter = VgaAdapter.RAMFB), env, false)
        assertEquals("none", argValueAfter(ramfbArgs, "-vga"))
        assertTrue(ramfbArgs.contains("ramfb"))

        val bochsArgs = QemuCommandBuilder.buildArguments(VmConfig(name = "g", vgaAdapter = VgaAdapter.BOCHS_DISPLAY), env, false)
        assertEquals("none", argValueAfter(bochsArgs, "-vga"))
        assertTrue(bochsArgs.contains("bochs-display"))

        val atiArgs = QemuCommandBuilder.buildArguments(VmConfig(name = "g", vgaAdapter = VgaAdapter.ATI_VGA), env, false)
        assertEquals("none", argValueAfter(atiArgs, "-vga"))
        assertTrue(atiArgs.contains("ati-vga"))
    }

    @Test
    fun detectImageFormatAndOpticalHelpersWorkForAllExtensions() {
        assertTrue(QemuCommandBuilder.isOpticalIso("/isos/ubuntu.iso"))
        assertTrue(QemuCommandBuilder.isOpticalIso(""))
        assertFalse(QemuCommandBuilder.isOpticalIso("/isos/haiku.img"))
        assertFalse(QemuCommandBuilder.isOpticalIso("/disks/win.qcow2"))

        assertEquals("qcow2", QemuCommandBuilder.detectImageFormat("disk.qcow2"))
        assertEquals("vmdk", QemuCommandBuilder.detectImageFormat("vm.VMDK"))
        assertEquals("vdi", QemuCommandBuilder.detectImageFormat("vbox.vdi"))
        assertEquals("vhdx", QemuCommandBuilder.detectImageFormat("hyperv.vhdx"))
        assertEquals("vpc", QemuCommandBuilder.detectImageFormat("old.vhd"))
        assertEquals("raw", QemuCommandBuilder.detectImageFormat("boot.img"))
        assertEquals("raw", QemuCommandBuilder.detectImageFormat("dos.flp"))
        assertEquals("raw", QemuCommandBuilder.detectImageFormat("floppy.ima"))
    }

    @Test
    fun floppyRemovablesAndImgBootEmitValidArgsWithoutDuplicateXhci() {
        val env = testEnv()
        val vm = VmConfig(
            name = "Floppy & USB",
            isoPathOverride = "/isos/freedos.img",
            floppyAPath = "/isos/boot_a.img",
            floppyBPath = "/isos/drivers_b.flp",
            usbRemovablePath = "/isos/usb_stick.img",
            bootOrderMode = com.isobox.vm.data.BootOrderMode.FLOPPY_FIRST,
            enableUsbTablet = true,
            enableSharedFolder = true,
            sharedFolderMode = SharedFolderMode.USB_FAT,
        )
        val restored = VmConfig.fromJson(vm.toJson())
        assertEquals(vm.floppyAPath, restored.floppyAPath)
        assertEquals(vm.floppyBPath, restored.floppyBPath)
        assertEquals(vm.usbRemovablePath, restored.usbRemovablePath)
        assertEquals(vm.bootOrderMode, restored.bootOrderMode)

        val args = QemuCommandBuilder.buildArguments(restored, env, hasKvm = false, sharedFolderGuestPath = "/shared")
        assertEquals("/isos/boot_a.img", argValueAfter(args, "-fda"))
        assertEquals("/isos/drivers_b.flp", argValueAfter(args, "-fdb"))
        assertEquals("order=acd,menu=on", argValueAfter(args, "-boot"))
        assertTrue(args.any { it.contains("file=/isos/freedos.img") && it.contains("id=bootimg") })
        assertTrue(args.any { it.contains("file=/isos/usb_stick.img") && it.contains("id=usbrem0") })
        assertTrue(args.any { it.contains("usb-storage,drive=usbrem0,removable=on") })
        assertEquals(1, args.count { it == "qemu-xhci" })
    }

    @Test
    fun realQemuAcceptsFloppyRemovableAndBootableImg() {
        assumeTrue("qemu-system-x86_64 / OVMF not installed on host", qemuAvailable())
        val runDir = tempFolder.newFolder("run_floppy_usb")
        val varsCopy = tempFolder.newFile("vars_floppy.fd")
        val floppyA = tempFolder.newFile("floppy_a.img").apply { writeBytes(ByteArray(1474560)) }
        val usbImg = tempFolder.newFile("usb_boot.img").apply { writeBytes(ByteArray(2 * 1024 * 1024)) }
        val bootImg = tempFolder.newFile("os_boot.img").apply { writeBytes(ByteArray(4 * 1024 * 1024)) }

        val vm = VmConfig(
            name = "Floppy USB Boot",
            firmware = BootFirmware.LEGACY_BIOS,
            storageBus = StorageBus.SATA_AHCI,
            isoPathOverride = bootImg.absolutePath,
            floppyAPath = floppyA.absolutePath,
            usbRemovablePath = usbImg.absolutePath,
            bootOrderMode = com.isobox.vm.data.BootOrderMode.FLOPPY_FIRST,
            bootToBios = true,
            vgaAdapter = VgaAdapter.STD_VGA,
            ramMb = 512,
            cpuCores = 1,
            enableTpm2 = false,
            enableSharedFolder = false,
            enableAudio = false,
            enableAllDrivers = false,
            qmpPort = findFreePort(),
        )
        val args = QemuCommandBuilder.buildArguments(
            vm = vm,
            env = realEnv(varsCopy),
            hasKvm = false,
            displaySocketPath = File(runDir, "display.sock").absolutePath,
        )
        assertQemuStaysAlive("Floppy A + USB removable + .img boot + BIOS splash", args)
    }

    @Test
    fun osDetectionMatchesRetroAndModernPresets() {
        assertEquals(
            com.isobox.vm.data.DetectedOsFamily.WINDOWS_95,
            com.isobox.vm.engine.IsoInspector.classifyOs("Windows95c_p9x-0.9.91.img", "", "", ""),
        )
        assertEquals(
            com.isobox.vm.data.DetectedOsFamily.WINDOWS_98,
            com.isobox.vm.engine.IsoInspector.classifyOs("Win98SE.iso", "", "", ""),
        )
        assertEquals(
            com.isobox.vm.data.DetectedOsFamily.MS_DOS,
            com.isobox.vm.engine.IsoInspector.classifyOs("FreeDOS-1.3.img", "", "", ""),
        )
        assertEquals(
            com.isobox.vm.data.DetectedOsFamily.WINDOWS_XP,
            com.isobox.vm.engine.IsoInspector.classifyOs("en_windows_xp_pro_sp3.iso", "", "", ""),
        )
        assertEquals(
            com.isobox.vm.data.DetectedOsFamily.WINDOWS_7,
            com.isobox.vm.engine.IsoInspector.classifyOs("Windows7_Ultimate_x64.iso", "", "", ""),
        )
        assertEquals(
            com.isobox.vm.data.DetectedOsFamily.ANDROID_X86,
            com.isobox.vm.engine.IsoInspector.classifyOs("Bliss-v17-x86_64.iso", "", "", ""),
        )
        assertEquals(
            com.isobox.vm.data.DetectedOsFamily.LINUX,
            com.isobox.vm.engine.IsoInspector.classifyOs("alpine-standard-3.25.0-x86_64.iso", "", "", ""),
        )

        assertEquals(64, VmPreset.WINDOWS_95.defaultRamMb)
        assertEquals(BootFirmware.LEGACY_BIOS, VmPreset.WINDOWS_95.defaultFirmware)
        assertEquals("pentium", VmPreset.WINDOWS_95.defaultCpu)
        assertEquals(VgaAdapter.CIRRUS, VmPreset.WINDOWS_95.defaultVga)
        assertEquals(NetworkAdapter.NE2K_ISA, VmPreset.WINDOWS_95.defaultNetworkAdapter)
        assertEquals(16, VmPreset.FREE_DOS.defaultRamMb)
        assertEquals("486", VmPreset.FREE_DOS.defaultCpu)
    }

    @Test
    fun audioAndNetworkAdaptersCoverAllOsEras() {
        val env = testEnv()
        assertEquals(com.isobox.vm.data.AudioAdapter.SB16, QemuCommandBuilder.resolveDefaultAudio(VmPreset.FREE_DOS))
        assertEquals(com.isobox.vm.data.AudioAdapter.SB16, QemuCommandBuilder.resolveDefaultAudio(VmPreset.WINDOWS_95))
        assertEquals(com.isobox.vm.data.AudioAdapter.ES1370, QemuCommandBuilder.resolveDefaultAudio(VmPreset.WINDOWS_98))
        assertEquals(com.isobox.vm.data.AudioAdapter.AC97, QemuCommandBuilder.resolveDefaultAudio(VmPreset.WINDOWS_XP))
        assertEquals(com.isobox.vm.data.AudioAdapter.INTEL_HDA, QemuCommandBuilder.resolveDefaultAudio(VmPreset.WINDOWS_11))

        val win95Vm = VmConfig(
            name = "Win95",
            preset = VmPreset.WINDOWS_95,
            networkAdapter = NetworkAdapter.NE2K_ISA,
            audioAdapter = com.isobox.vm.data.AudioAdapter.AUTO,
            ramMb = 64,
            cpuCores = 1,
            firmware = BootFirmware.LEGACY_BIOS,
            machineType = "pc",
            cpuModel = "pentium",
            vgaAdapter = VgaAdapter.CIRRUS,
            enableTpm2 = false,
            enableSharedFolder = false,
            enableAllDrivers = false,
        )
        val restored = VmConfig.fromJson(win95Vm.toJson())
        assertEquals(com.isobox.vm.data.AudioAdapter.AUTO, restored.audioAdapter)
        assertEquals(NetworkAdapter.NE2K_ISA, restored.networkAdapter)

        val args95 = QemuCommandBuilder.buildArguments(restored, env, hasKvm = false)
        assertTrue(args95.contains("sb16,audiodev=snd0"))
        assertTrue(args95.contains("ne2k_isa,netdev=net0"))
        assertEquals("64M", argValueAfter(args95, "-m"))

        val xpVm = win95Vm.copy(
            name = "WinXP",
            preset = VmPreset.WINDOWS_XP,
            networkAdapter = NetworkAdapter.PCNET,
            audioAdapter = com.isobox.vm.data.AudioAdapter.AC97,
            ramMb = 512,
            cpuModel = "pentium3",
        )
        val argsXp = QemuCommandBuilder.buildArguments(xpVm, env, hasKvm = false)
        assertTrue(argsXp.contains("AC97,audiodev=snd0"))
        assertTrue(argsXp.contains("pcnet,netdev=net0"))

        val models = com.isobox.vm.data.CpuModels.options.map { it.qemuId }
        assertTrue(models.contains("EPYC-Rome"))
        assertTrue(models.contains("EPYC-Genoa"))
        assertTrue(models.contains("SapphireRapids"))
    }

    @Test
    fun virtualModemRespondsToStandardHayesAtCommands() {
        val state = com.isobox.vm.engine.VirtualModemServer.ModemState()
        assertEquals("OK", com.isobox.vm.engine.VirtualModemServer.processAtCommand("AT", state).verboseText)
        assertEquals("OK", com.isobox.vm.engine.VirtualModemServer.processAtCommand("ATZ", state).verboseText)
        assertEquals("OK", com.isobox.vm.engine.VirtualModemServer.processAtCommand("AT&F", state).verboseText)
        assertTrue(com.isobox.vm.engine.VirtualModemServer.processAtCommand("ATI", state).verboseText.contains("IsoBox"))

        val echoOff = com.isobox.vm.engine.VirtualModemServer.processAtCommand("ATE0", state)
        assertEquals("OK", echoOff.verboseText)
        assertFalse(state.echoOn)

        val dial = com.isobox.vm.engine.VirtualModemServer.processAtCommand("ATDT5551234", state)
        assertEquals("CONNECT 57600", dial.verboseText)
        assertEquals("5551234", dial.dialNumber)
        assertTrue(state.online)

        assertEquals("OK", com.isobox.vm.engine.VirtualModemServer.processAtCommand("ATH", state).verboseText)
        assertFalse(state.online)
    }

    @Test
    fun win95UsesPs2KeyboardWavAudioAndCom1ModemInRealQemu() {
        val env = testEnv()
        val vm = VmConfig(
            name = "Win95 Full",
            preset = VmPreset.WINDOWS_95,
            firmware = BootFirmware.LEGACY_BIOS,
            machineType = "pc",
            cpuModel = "pentium",
            vgaAdapter = VgaAdapter.CIRRUS,
            networkAdapter = NetworkAdapter.NE2K_ISA,
            audioAdapter = com.isobox.vm.data.AudioAdapter.AUTO,
            enableAudio = true,
            enableModem = true,
            enableUsbTablet = true, // Must still stay PS/2 on Win95!
            enableTpm2 = false,
            enableSharedFolder = false,
            enableAllDrivers = false,
            ramMb = 64,
            cpuCores = 1,
        )
        val restored = VmConfig.fromJson(vm.toJson())
        assertTrue(restored.enableModem)

        val args = QemuCommandBuilder.buildArguments(
            vm = restored,
            env = env,
            hasKvm = false,
            audioWavPath = "/run/audio_test.wav",
            modemSocketPath = "/run/modem_test.sock",
        )
        assertFalse("Win95 must NOT attach usb-kbd so PS/2 keyboard works", args.contains("usb-kbd"))
        assertFalse("Win95 must NOT attach usb-tablet", args.contains("usb-tablet"))
        assertTrue(args.any { it.startsWith("wav,id=snd0,path=/run/audio_test.wav") })
        assertTrue(args.contains("sb16,audiodev=snd0"))
        assertTrue(args.contains("ne2k_isa,netdev=net0"))
        assertTrue(args.any { it.contains("path=/run/modem_test.sock") && it.contains("id=modem0") })
        assertTrue(args.contains("chardev:modem0"))

        assumeTrue("qemu-system-x86_64 / OVMF not installed on host", qemuAvailable())
        val runDir = tempFolder.newFolder("run_win95_full")
        val varsCopy = tempFolder.newFile("vars_w95.fd")
        val realArgs = QemuCommandBuilder.buildArguments(
            vm = restored.copy(qmpPort = findFreePort()),
            env = realEnv(varsCopy),
            hasKvm = false,
            displaySocketPath = File(runDir, "display.sock").absolutePath,
            audioWavPath = File(runDir, "audio.wav").absolutePath,
            modemSocketPath = File(runDir, "modem.sock").absolutePath,
        )
        assertQemuStaysAlive("Win95 PS/2 + SB16 wav + NE2K_ISA + COM1 modem", realArgs)
    }

    @Test
    fun legacyPs2DetectionCatchesWin95EvenUnderWindows10PresetAndUsesUsKeymap() {
        val env = testEnv()
        val mislabeledWin95 = VmConfig(
            name = "Windows 11",
            preset = VmPreset.WINDOWS_10, // User's exact saved preset from log!
            isoDisplayName = "Windows95c_p9x-0.9.91.img",
            isoPathOverride = "/isos/Windows95c_p9x-0.9.91.img",
            enableUsbTablet = true,
            enableSharedFolder = false,
            enableAudio = true,
            enableAllDrivers = false,
            enableTpm2 = false,
        )
        assertTrue(QemuCommandBuilder.isLegacyPs2Os(mislabeledWin95))

        val args = QemuCommandBuilder.buildArguments(mislabeledWin95, env, hasKvm = false)
        assertFalse("Must NEVER attach usb-kbd so PS/2 i8042 receives typing", args.contains("usb-kbd"))
        assertFalse("Must skip usb-tablet for Win95 even under WINDOWS_10 preset", args.contains("usb-tablet"))
        assertEquals("en-us", argValueAfter(args, "-k"))

        // Modern OS still gets usb-tablet for cursor sync, but no usb-kbd
        val win11 = VmConfig(name = "Win11", preset = VmPreset.WINDOWS_11, enableUsbTablet = true)
        val win11Args = QemuCommandBuilder.buildArguments(win11, env, hasKvm = false)
        assertTrue(win11Args.contains("usb-tablet"))
        assertFalse(win11Args.contains("usb-kbd"))
        assertEquals("en-us", argValueAfter(win11Args, "-k"))
    }

    @Test
    fun displayKeyMapperTranslatesSpecialAndPrintableKeys() {
        assertEquals(com.isobox.vm.vnc.X11Keysyms.RETURN, com.isobox.vm.vnc.DisplayKeyMapper.toX11Keysym(66, 0))
        assertEquals(com.isobox.vm.vnc.X11Keysyms.BACKSPACE, com.isobox.vm.vnc.DisplayKeyMapper.toX11Keysym(67, 0))
        assertEquals(com.isobox.vm.vnc.X11Keysyms.ESCAPE, com.isobox.vm.vnc.DisplayKeyMapper.toX11Keysym(111, 0))
        assertEquals(com.isobox.vm.vnc.X11Keysyms.TAB, com.isobox.vm.vnc.DisplayKeyMapper.toX11Keysym(61, 0))
        assertEquals(com.isobox.vm.vnc.X11Keysyms.F1, com.isobox.vm.vnc.DisplayKeyMapper.toX11Keysym(131, 0))
        assertEquals(com.isobox.vm.vnc.X11Keysyms.F12, com.isobox.vm.vnc.DisplayKeyMapper.toX11Keysym(142, 0))
        assertEquals('a'.code, com.isobox.vm.vnc.DisplayKeyMapper.toX11Keysym(29, 'a'.code))
        assertEquals('Z'.code, com.isobox.vm.vnc.DisplayKeyMapper.toX11Keysym(54, 'Z'.code))
        assertTrue(com.isobox.vm.vnc.DisplayKeyMapper.needsShift('A'))
        assertTrue(com.isobox.vm.vnc.DisplayKeyMapper.needsShift('@'))
        assertFalse(com.isobox.vm.vnc.DisplayKeyMapper.needsShift('a'))
    }

    @Test
    fun multiArchPowerPcArm64ArmAndModemDefaultGenerateValidFlags() {
        val env = testEnv()

        // Default enableModem is now true across every OS
        val defaultVm = VmConfig(name = "Default Check")
        assertTrue("Expected modem enabled by default", defaultVm.enableModem)
        assertEquals(com.isobox.vm.data.TargetArch.X86_64, defaultVm.arch)

        // PowerPC mac99
        val ppcVm = VmConfig(
            name = "Adelie PPC",
            arch = com.isobox.vm.data.TargetArch.POWERPC,
            isoPathOverride = "/isos/adelie-ppc.iso",
            ramMb = 1024,
            enableAllDrivers = true,
            enableSharedFolder = false,
            enableAudio = true,
        )
        val ppcArgs = QemuCommandBuilder.buildArguments(
            vm = ppcVm,
            env = env,
            hasKvm = false,
            modemSocketPath = "/run/modem_ppc.sock",
        )
        assertEquals("/usr/bin/qemu-system-ppc", ppcArgs.first())
        assertEquals("mac99,via=pmu", argValueAfter(ppcArgs, "-machine"))
        assertEquals("g4", argValueAfter(ppcArgs, "-cpu"))
        assertEquals("std", argValueAfter(ppcArgs, "-vga"))
        assertTrue(ppcArgs.contains("usb-kbd"))
        assertTrue(ppcArgs.contains("usb-tablet"))
        assertFalse("PPC mac99 must not pass x86 OVMF pflash", ppcArgs.any { it.contains("if=pflash") })
        assertTrue("PPC must still support serial modem", ppcArgs.contains("chardev:modem0"))

        // ARM64 virt
        val arm64Vm = VmConfig(
            name = "Ubuntu ARM64",
            arch = com.isobox.vm.data.TargetArch.ARM64,
            firmware = BootFirmware.UEFI_OVMF,
            storageBus = StorageBus.SATA_AHCI, // must auto-switch to virtio-scsi
            vgaAdapter = VgaAdapter.STD_VGA, // must auto-switch to virtio-gpu-pci
            isoPathOverride = "/isos/ubuntu-arm64.iso",
            ramMb = 2048,
            enableSharedFolder = false,
        )
        val arm64Args = QemuCommandBuilder.buildArguments(
            vm = arm64Vm,
            env = env,
            hasKvm = false,
            modemSocketPath = "/run/modem_arm64.sock",
        )
        assertEquals("/usr/bin/qemu-system-aarch64", arm64Args.first())
        assertEquals("virt", argValueAfter(arm64Args, "-machine"))
        assertEquals("cortex-a72", argValueAfter(arm64Args, "-cpu"))
        assertEquals("/usr/share/qemu/edk2-aarch64-code.fd", argValueAfter(arm64Args, "-bios"))
        assertTrue(arm64Args.contains("virtio-scsi-pci,id=scsi0"))
        assertTrue(arm64Args.contains("virtio-gpu-pci"))
        assertFalse("ARM64 virt must never pass -vga std", arm64Args.contains("-vga"))
        assertTrue(arm64Args.contains("usb-kbd"))
        assertTrue(arm64Args.contains("chardev:modem0"))
        assertEquals("tcg,thread=multi,tb-size=1024", argValueAfter(arm64Args, "-accel"))

        // ARM 32-bit virt
        val armVm = VmConfig(
            name = "Debian ARM",
            arch = com.isobox.vm.data.TargetArch.ARM,
            isoPathOverride = "/isos/debian-arm.iso",
            ramMb = 512,
            enableSharedFolder = false,
        )
        val armArgs = QemuCommandBuilder.buildArguments(vm = armVm, env = env, hasKvm = false)
        assertEquals("/usr/bin/qemu-system-arm", armArgs.first())
        assertEquals("virt", argValueAfter(armArgs, "-machine"))
        assertEquals("cortex-a15", argValueAfter(armArgs, "-cpu"))
        assertTrue(armArgs.contains("virtio-gpu-pci"))
        assertEquals("tcg,thread=multi,tb-size=512", argValueAfter(armArgs, "-accel"))

        // Round-trip JSON persistence for arch & useDeviceSpecs
        val roundTrip = VmConfig.fromJson(arm64Vm.copy(useDeviceSpecs = true).toJson())
        assertEquals(com.isobox.vm.data.TargetArch.ARM64, roundTrip.arch)
        assertTrue(roundTrip.useDeviceSpecs)
        assertTrue(roundTrip.enableModem)
    }

    @Test
    fun vectrasAndLimboAudioAndAccelUpgradesApplySafely() {
        val env = testEnv()
        val vm = VmConfig(
            name = "Tuned Win95",
            preset = VmPreset.WINDOWS_95,
            diskPath = "/disks/win95.qcow2",
            storageBus = StorageBus.SATA_AHCI,
            audioAdapter = com.isobox.vm.data.AudioAdapter.CS4231A,
            ramMb = 128,
            enableAudio = true,
        )
        val args = QemuCommandBuilder.buildArguments(
            vm = vm,
            env = env,
            hasKvm = false,
            audioWavPath = "/run/audio_w95.wav",
        )
        assertEquals("mem-lock=off", argValueAfter(args, "-overcommit"))
        assertTrue(args.any { it.contains("detect-zeroes=on") && it.contains("id=osdisk") })
        assertTrue(args.any { it.contains("out.frequency=48000") && it.contains("out.fixed-settings=on") })
        assertTrue(args.contains("cs4231a,audiodev=snd0"))

        // Non-x86 auto-upgrades CS4231A to Intel HDA
        val armVm = vm.copy(arch = com.isobox.vm.data.TargetArch.ARM64)
        val armArgs = QemuCommandBuilder.buildArguments(armVm, env, hasKvm = false, audioWavPath = "/run/audio_arm.wav")
        assertFalse(armArgs.contains("cs4231a,audiodev=snd0"))
        assertTrue(armArgs.contains("hda-duplex,audiodev=snd0"))
    }
}
