<div align="center">

# IsoBox

**Run `x86_64`, `PowerPC`, `ARM64`, and `ARM` operating systems directly on Android — no root, no Termux, no external VNC app.**

[![Platform](https://img.shields.io/badge/Android-8.0%2B%20(API%2026–36)-3DDC84?logo=android&logoColor=white)](app/build.gradle.kts)
[![Kotlin](https://img.shields.io/badge/Kotlin-Compose%20M3%20Expressive-7F52FF?logo=kotlin&logoColor=white)](app/build.gradle.kts)
[![QEMU](https://img.shields.io/badge/QEMU-9.1.2--r1%20Multi--Arch-FF6600)](app/src/main/assets/alpine/qemu-overlay.tgz)
[![APK Size](https://img.shields.io/badge/APK-86.76%20MB%20Offline--Ready-2563EB)](#specifications)
[![Tests](https://img.shields.io/badge/Tests-39%2F39%20Passing-16A34A)](#testing)
[![License](https://img.shields.io/badge/License-MIT-black)](LICENSE)

</div>

---

IsoBox bundles **QEMU 9.1.2-r1 (`x86_64`, `ppc`, `aarch64`, `arm`)**, **VirtIO host display modules & ROMs**, **EDK2/OVMF UEFI firmware**, **Alpine Linux 3.21.3 (`aarch64`)**, and **PRoot** inside a single **86.76 MB** Android APK — wrapped in a light-mode **Material 3 Expressive** interface plus a minimal **Blender 4.0 + Three.js 3D PC Workbench**.

## Screenshots — 3D PC Workbench

<p align="center">
  <img src="docs/workbench-desk.png" alt="IsoBox 3D Workbench Desk View" width="49%" />
  <img src="docs/workbench-monitor.png" alt="IsoBox 3D Recessed Monitor View" width="49%" />
</p>
<p align="center">
  <img src="docs/workbench-mobile.png" alt="IsoBox 3D Workbench Portrait Mobile View" width="240" />
</p>

## Highlights

- **Multi-Architecture Offline Engine**: Pre-installed `qemu-system-x86_64`, `qemu-system-ppc` (`mac99,via=pmu`), `qemu-system-aarch64` (`virt`), `qemu-system-arm` (`virt`), and `qemu-img` — zero downloads required to start booting after install.
- **Tuned Modern Emulation**: Multi-threaded TCG (`thread=multi`) with dynamic translation-block cache scaling (`tb-size` up to `1024 MB` for ≥ 2 GB RAM guests), `aio=threads`, `cache=writeback`, and one-tap **Use device specs for CPU & GPU**.
- **Built-In In-App Display & Input**: Private Unix-socket display pipe (zero open TCP ports, no external VNC viewer needed), landscape fullscreen mode, double-click (`2×`) & right-click support, and a toggle between **My Keyboard** (Android system IME) and **IsoBox Keyboard** (full PC layout with `Ctrl`/`Alt`/`Shift`/`Win`, `F1–F12`, navigation cluster, `C+A+Del`, and `BIOS` burst hotkeys).
- **Live QMP Hot-Swap**: While an OS is running, eject CD/ISO media, toggle the virtual network link (`ON` / `OFF`), live-resize guest RAM via `virtio-balloon-pci`, hot-plug USB images, or reset the virtual Hayes 56K modem (`COM1`).
- **4-Stream Parallel ISO Store**: Built-in A–Z catalog covering **Windows**, **Linux**, **Android x86**, **Servers** (`AlmaLinux`, `Alpine Virt`, `Debian`, `Fedora Server`, `NetBSD`, `OpenBSD`, `Oracle Linux`, `TrueNAS SCALE`), **ARM64 / PowerPC** (`Alpine ARM64`, `Debian ARM64`, `Ubuntu Server ARM64`, `Adélie PPC`, `Void PPC`), and **Drivers** — powered by segmented HTTP Range downloads with live `MB/s` speed and single-stream resume fallback.
- **Shared Folder & Universal Peripherals**: Expose host phone files to the guest via USB FAT snapshot overlay or VirtIO-9P, boot `.iso`, `.img`, `.raw`, `.qcow2`, `.vhd`, `.vhdx`, `.vmdk`, `.vdi`, plus floppy `A:`/`B:` drives (x86) and removable USB storage.
- **Minimal 3D PC Workbench**: Matte walnut-slat tower, recessed chamfered-bezel studio monitor with anti-glare cover glass sheen and dynamic backlight, Blender-modeled aluminum mechanical keyboard and wireless mouse, physical depressible top **Power / Reset** buttons, real-time Web Audio API foley (button clicks, fan ramp-up, POST beep, key clacks, mouse clicks), and live UV-mapped mouse control directly on the 3D monitor.
- **Virtual 56K Hayes Modem & Audio**: Serial modem (`COM1` / primary UART) enabled by default across all supported architectures, plus era-matched audio (`Intel HDA`, `AC97`, `ES1370`, `Sound Blaster 16`, `AdLib`) streamed via Android `AudioTrack`.
- **Integrated Alpine Linux Terminal**: Inspect downloaded ISOs, manage disks, or run `apk` packages directly inside the bundled Alpine 3.21.3 rootfs.

## Architecture

```mermaid
flowchart LR
    UI["Jetpack Compose UI\n(M3 Expressive + 5 Tabs)"] --> VM["VmProcessManager\n& Foreground Service"]
    WB["3D Workbench\n(Three.js + Blender GLB)"] -->|"JS Bridge (Power, Reset,\nKeys, UV Mouse)"| VM
    VM --> PROOT["PRoot + Alpine Linux 3.21.3\n(aarch64)"]
    PROOT --> QEMU["QEMU 9.1.2-r1\nx86_64 | ppc | aarch64 | arm"]
    QEMU -->|"Unix Socket (RFB)"| DISP["DisplayScreen\n& 3D Monitor"]
    QEMU -->|"TCP QMP (Live Hot-Swap)"| VM
    QEMU -->|"WAV Pipe"| AUDIO["WavAudioPlayer"]
    QEMU -->|"Serial Socket"| MODEM["VirtualModemServer (56K)"]
```

## Specifications

| Spec | Value |
|---|---|
| **Package ID** | `com.isobox.vm` |
| **Version** | `1.0.0` (`versionCode = 1`) |
| **APK Size** | **86.76 MB** (`90,969,493` bytes, uncompressed `.tgz` / `.glb` assets) |
| **Android Support** | Android 8.0+ (`minSdk = 26`, `targetSdk = 35`, `compileSdk = 36`) |
| **Host ABI** | `arm64-v8a` (bundled PRoot + Alpine Linux 3.21.3 `aarch64`) |
| **Bundled QEMU** | `9.1.2-r1` (`x86_64`, `ppc`, `aarch64`, `arm`, `qemu-img`) |
| **Bundled Firmware** | `edk2-x86_64-code.fd`, `edk2-x86_64-secure-code.fd`, `edk2-aarch64-code.fd`, `edk2-arm-code.fd`, VirtIO/QXL/ATI/Bochs ROMs |
| **Bundled Display Modules** | `hw-display-virtio-vga.so`, `hw-display-virtio-gpu.so`, `hw-display-virtio-gpu-pci.so`, `hw-display-qxl.so` |
| **UI Stack** | Jetpack Compose BOM `2025.06.00`, Material 3 Expressive (`1.4.0-alpha18`), `graphics-shapes` |
| **3D Engine** | Three.js `r147` (offline bundled) + Blender `4.0.2` `.glb` assets + Web Audio API foley |
| **ISO Downloader** | 4-stream parallel HTTP Range (`RandomAccessFile`, 128 KB buffers, automatic fallback) |
| **RAM Range** | `1 MB` (MS-DOS / Win 95) up to device-safe max (up to `32 GB` cap) |
| **Storage Formats** | `.iso`, `.img`, `.raw`, `.qcow2`, `.vmdk`, `.vdi`, `.vhd`, `.vhdx`, `.ima`, `.flp`, `.vfd` |
| **Unit Tests** | `39 / 39` passing (`IsoBoxCoreTests` + `QemuCommandSuiteTest`) |

## Project Structure

```text
IsoBox/
├── app/src/main/
│   ├── assets/
│   │   ├── alpine/          # Alpine 3.21.3 minirootfs + qemu-overlay.tgz (multi-arch QEMU 9.1.2)
│   │   └── workshop/        # Offline Three.js r147 scene, audio foley, CSS, Blender .glb models
│   └── java/com/isobox/vm/
│       ├── data/            # Models, TargetArch, IsoCatalog (Windows/Linux/Servers/ARM/PPC)
│       ├── engine/          # QemuCommandBuilder, QmpClient, IsoDownloader, AlpineRootfsManager,
│       │                    # VirtualModemServer, WavAudioPlayer, DeviceProbe, DiskManager
│       ├── service/         # VmProcessManager, VmRuntimeService (Android Foreground Service)
│       ├── vnc/             # Pure-Kotlin RfbClient (Unix socket & TCP), DisplayKeyMapper, X11Keysyms
│       └── ui/              # M3 Expressive screens (VMs, Store, Display, Terminal, Settings,
│                            # CreateVm, WorkshopScreen)
├── app/src/test/            # 39 JUnit tests (flag invariants, multi-arch, live host smoke tests)
└── tools/blender/           # Blender 4.0.2 Python generator for minimal studio .glb assets
```

## Hardware Limits & Transparency

- **KVM & VirGL on non-root Android**: Stock non-root Android kernels do not expose `/dev/kvm` or `/dev/dri/renderD128` to regular apps. IsoBox probes these nodes truthfully in **Settings / Engine** and automatically runs tuned multi-threaded TCG (`thread=multi`, `tb-size` up to `1024 MB`) when unavailable.
- **`virtio-win.iso`**: The full official Windows guest VirtIO driver ISO is ~836 MB, so it cannot fit inside a 150 MB APK. All host-side QEMU VirtIO modules and ROMs are bundled offline; `virtio-win.iso` is available as a 1-tap parallel download inside the **Store** tab.
- **No preloaded copyrighted OS images**: IsoBox ships no proprietary Windows or Android images. Download official free/open-source ISOs from the Store or attach your own legal `.iso` / `.img` / `.qcow2` files.

## Build from Source

### Prerequisites
- JDK **17**
- Android SDK **36** (Build Tools & Platform Tools)
- Gradle **8.8+**

### Build & Test

```bash
# Run all unit tests
gradle --no-daemon testDebugUnitTest

# Build debug APK
gradle --no-daemon assembleDebug
```

Output APK: `app/build/outputs/apk/debug/app-debug.apk`

## Testing

The test suite (`39` tests) covers:
- QEMU command invariants across all presets, profiles, and architectures (`x86_64`, `PowerPC`, `ARM64`, `ARM`)
- Shared folder snapshot safety (`fat:ro:/shared,snapshot=on` and `virtio-9p-pci`)
- Legacy PS/2 detection (ensures Windows 95 / DOS receive reliable keyboard input even if saved under another preset)
- Storage bus routing (`SATA_AHCI`, `VIRTIO_SCSI`, `IDE`), floppy/USB media, and dynamic TCG `tb-size` scaling
- JSON round-trip persistence for `VmConfig` (`arch`, `useDeviceSpecs`, `enableModem`)
- `DisplayKeyMapper` special & printable X11 keysym translation
- Optional live `qemu-system-x86_64` boot smoke tests when QEMU/OVMF are present on the host

## Regenerating 3D Models

All minimal studio hardware models in `app/src/main/assets/workshop/models/` are generated programmatically via Blender 4.0+:

```bash
blender --background --python tools/blender/generate_workshop_models.py
```

## Contributing

Contributions, bug reports, and pull requests are welcome!
1. Fork the repository and create a feature branch.
2. Make your changes and run `gradle --no-daemon testDebugUnitTest`.
3. Open a Pull Request describing what you improved and how you tested it.

## License

Released under the [MIT License](LICENSE). Third-party components (QEMU, Alpine Linux, PRoot, EDK2, Three.js) remain subject to their respective open-source licenses.
