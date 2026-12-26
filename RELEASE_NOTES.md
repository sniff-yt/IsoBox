# IsoBox v1.0.0 — Multi-Arch Offline QEMU + M3 Expressive 3D Workbench

First open-source release of **IsoBox**, bundling offline multi-architecture QEMU 9.1.2 (`x86_64`, `PowerPC`, `ARM64`, `ARM`), a **48 kHz low-latency audio engine** inspired by **Vectras VM** & **Limbo PC Emulator**, live QMP hot-swapping, 4-stream parallel ISO downloads, and a light-mode **Material 3 Expressive 3D PC Workbench** with **14 Blender 4.0 models**.

### 📦 APK Specifications & Verification

| Field | Value |
|---|---|
| **File** | `IsoBox-debug.apk` |
| **Size** | **87.36 MB** (`91,602,938` bytes — well under `150 MB` target) |
| **Package ID** | `com.isobox.vm` |
| **Version** | `1.0.0` (`versionCode = 1`) |
| **Android** | Android 8.0+ (`minSdk 26`, `targetSdk 35`, `compileSdk 36`, `arm64-v8a`) |
| **SHA-256** | `b3b562294de16e6195073f094c5bca87cebd3bfb0c73285ae913ff951e66c249` |
| **Tests** | **`40 / 40` passing** (`IsoBoxCoreTests`: 8, `QemuCommandSuiteTest`: 32) |

### ✨ Highlights

- **Audio & Hardware Acceleration (Limbo + Vectras VM inspired)**:
  - Native **48 kHz stereo PCM** (`out.fixed-settings=on`) avoiding AudioFlinger resampling
  - `THREAD_PRIORITY_URGENT_AUDIO`, `4× minBuffer` aligned ring buffer, `PERFORMANCE_MODE_LOW_LATENCY`, drift catch-up, live **Mute / 50% / 100%** volume, and optional **5-band Clarity EQ**
  - Added **Crystal CS4231A** (`cs4231a`, auto-upgraded to `intel-hda` on ARM/PPC)
  - Multi-threaded TCG (`thread=multi`, `tb-size` up to `1024 MB`), `-overcommit mem-lock=off`, `detect-zeroes=on`, `aio=threads`, `cache=writeback`
- **Pre-installed offline QEMU 9.1.2-r1 overlay (`63.07 MB` bundled)**:
  - `qemu-system-x86_64`, `qemu-system-ppc`, `qemu-system-aarch64`, `qemu-system-arm`, and `qemu-img`
  - Host VirtIO & display modules (`virtio-vga`, `virtio-gpu`, `virtio-gpu-pci`, `qxl`), VirtIO ROMs, and EDK2 firmware (`x86_64`, `aarch64`, `arm`)
- **Material 3 Expressive 3D PC Workbench (High-Detail Hardware Pass)**:
  - Soft pastel M3 Expressive cyclorama studio backdrop, sculptural tonal forms, floating pill toolbar, and responsive mobile header
  - **14 high-detail Blender 4.0 `.glb` models**: finned rear I/O shroud + 12-phase VRM chokes/caps + LGA/AM5 socket ILM + 4× latched DDR5 DIMMs (`mb_heatsink.glb`), scalloped nickel CPU IHS + SMDs (`cpu_chip.glb`), 38-fin split vapor-chamber GPU + 4 copper pipes + 12VHPWR + dual swept fans (`gpu_rtx.glb`), 24-fin dual-bank tower cooler (`cooler_tower.glb`), grooved DDR5 RAM, ribbed NVMe, bolted 2.5" SATA SSD, modular PSU, and 11-blade fans
  - Upgraded chassis: top magnetic dust mesh, 7× rear PCIe slot covers, PSU shroud vents, 4× rubber grommets, front I/O (`USB-C`, `2× USB-A`, `2× 3.5mm audio`, physical Power/Reset), 5 chassis fans (3× front intake + rear + top)
  - Individually sleeved multi-strand **24-pin ATX**, **8-pin EPS**, **12VHPWR GPU**, and **SATA data** cables with tangent-aligned cable combs and molded plugs
  - Interactive **9-part PC Assembly** with CPU temp/fan RPM readout and live POST error diagnostics (`00 No CPU`, `53 No RAM`, `Thermal Alert`, `No Power`)
  - Recessed chamfered-bezel studio monitor with anti-glare sheen, dynamic backlight, and direct UV-mapped mouse control (`Mouse` / `Orbit`)
- **Live Hot-Swap, Parallel Store & Modem**:
  - QMP hot-swap while running (CD eject, Net ON/OFF, live RAM balloon, USB hot-plug, modem reset)
  - 4-stream parallel HTTP Range Store with **Servers** and **ARM / PPC** categories + live `MB/s` speed
  - Virtual 56K Hayes modem enabled by default across every OS/architecture

### ℹ️ Notes
- Full Windows guest `virtio-win.iso` (~836 MB) remains a 1-tap parallel download inside **Store** so the APK stays under 150 MB.
- Stock non-root Android restricts `/dev/kvm` and `/dev/dri/renderD128`; IsoBox probes them truthfully and automatically runs tuned multi-threaded TCG.
