# IsoBox v1.0.0 — Multi-Arch Offline QEMU + 3D PC Workbench

First open-source release of **IsoBox**, bringing offline multi-architecture QEMU emulation (`x86_64`, `PowerPC`, `ARM64`, `ARM`), live hardware hot-swapping, parallel ISO downloads, and a minimal Blender + Three.js 3D PC Workbench to Android.

### 📦 Download & Verification

| Field | Value |
|---|---|
| **File** | `IsoBox-debug.apk` |
| **Size** | **86.76 MB** (`< 150 MB` target) |
| **Package ID** | `com.isobox.vm` |
| **Version** | `1.0.0` (`versionCode = 1`) |
| **Android** | Android 8.0+ (`minSdk 26`, `targetSdk 35`, `compileSdk 36`, `arm64-v8a`) |
| **SHA-256** | `73d558626bf613b9ea1e5ecd4ef98629099c3539d9ed5510ddc815219ed2ea0b` |
| **Tests** | `39 / 39` passing (`IsoBoxCoreTests`: 8, `QemuCommandSuiteTest`: 31) |

### ✨ What's Included

- **Pre-installed offline QEMU 9.1.2-r1 overlay (`63.07 MB` bundled)**:
  - `qemu-system-x86_64`, `qemu-system-ppc`, `qemu-system-aarch64`, `qemu-system-arm`, and `qemu-img` (zero missing shared libraries)
  - VirtIO & display host modules (`virtio-vga`, `virtio-gpu`, `virtio-gpu-pci`, `qxl`), VirtIO ROMs, and EDK2 firmware (`x86_64`, `aarch64`, `arm`)
- **Multi-Arch Support & Modern Speed**:
  - `x86_64` (`q35` / `pc`), `PowerPC` (`mac99,via=pmu`), `ARM64` (`virt` + `edk2-aarch64`), `ARM` (`virt`)
  - Multi-threaded TCG (`thread=multi`) with dynamic `tb-size` scaling up to `1024 MB`
  - **Use device specs for CPU & GPU** quick-fill in VM creation
- **Live Hot-Swap (while OS is running)**:
  - Eject/swap CD ISO, toggle network link (`ON` / `OFF`), live-resize RAM via `virtio-balloon-pci`, hot-plug USB drives, and reset the virtual 56K Hayes modem (`COM1`)
- **4-Stream Parallel ISO Store & Server/ARM/PPC OSes**:
  - Segmented HTTP Range downloader with live `MB/s` readout and automatic single-stream resume fallback
  - Added **Servers** (`AlmaLinux`, `Alpine Virt`, `Debian`, `Fedora Server`, `NetBSD`, `OpenBSD`, `Oracle Linux`, `TrueNAS SCALE`) and **ARM / PPC** (`Alpine ARM64`, `Debian ARM64`, `Ubuntu Server ARM64`, `Adélie PPC`, `Void PPC`)
- **Upgraded 3D PC Workbench**:
  - Recessed 4-sided chamfered monitor bezel, subtle anti-glare cover glass sheen, dynamic screen backlight, and chin status LED
  - Live UV-mapped **mouse support directly on the 3D monitor** (move, tap, double-tap, long-press right-click) via the `Mouse` / `Orbit` toggle
  - Real-time Web Audio API foley & physical top Power/Reset buttons wired straight to QEMU
- **Modem & Input**:
  - Virtual 56K Hayes modem enabled by default on every OS/architecture
  - Built-in in-app display (`My Keyboard` + `IsoBox Keyboard`, double-click `2×`, right-click, fullscreen landscape)

### ℹ️ Notes
- Full Windows guest `virtio-win.iso` (~836 MB) is kept as a 1-tap parallel download inside **Store** so the APK remains well under 150 MB.
- Stock non-root Android restricts `/dev/kvm` and `/dev/dri/renderD128`; IsoBox probes them truthfully and uses tuned multi-threaded TCG automatically.
