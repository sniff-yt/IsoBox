# IsoBox v1.0.0 — Multi-Arch Offline QEMU + M3 Expressive 3D Workbench

First open-source release of **IsoBox**, bundling offline multi-architecture QEMU 9.1.2 (`x86_64`, `PowerPC`, `ARM64`, `ARM`), a **48 kHz low-latency audio engine** inspired by **Vectras VM** & **Limbo PC Emulator**, live QMP hot-swapping, 4-stream parallel ISO downloads, and a light-mode **Material 3 Expressive 3D PC Workbench** with **14 Blender 4.0 models**.

### 📦 APK Specifications & Verification

| Field | Value |
|---|---|
| **File** | `IsoBox-debug.apk` |
| **Size** | **89.80 MB** (`94,160,272` bytes — well under `150 MB` target) |
| **Package ID** | `com.isobox.vm` |
| **Version** | `1.0.0` (`versionCode = 1`) |
| **Android** | Android 8.0+ (`minSdk 26`, `targetSdk 35`, `compileSdk 36`, `arm64-v8a`) |
| **SHA-256** | `524683099eec8442b730c3de18bd6290667cc64806cf89cfcee237c0e7675ffc` |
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
- **Material 3 Expressive 3D PC Workbench (Sculpted PBR Overhaul)**:
  - Seamless 1024×1024 **PBR textures**: oiled American **walnut** slats & desk, slate-lavender **wool felt** mat, obsidian **brushed gunmetal** chassis, plus pixel-aligned 2048×2048 **`mb_pcb.jpg` + `mb_bump.jpg`**
  - **14 sculpted Blender 4.0 `.glb` models** (`136` batched draw calls, `59k` tris, packed high-res decal atlases): hourglass RTX-style GPU (42 fins + NURBS copper pipes + glass-facing 12VHPWR + DP/HDMI bracket), `ISOBOX D620` cooler w/ 6 U-loop pipes, curved copper VRM bridge + 12-phase chokes + AM5 ILM lever + 4× keyed DDR5 DIMMs, `DDR5-6400` RAM, `ISOBOX PRO 2TB` NVMe, `ISOBOX EVO 2TB` SATA SSD, `ISOBOX PRIME 850W` PSU, twisted airfoil 11-blade fans
  - Studio aluminum monitor w/ Boolean oval stand cable hole (DP cable routes straight from GPU port #2), 6° CNC 65% keyboard w/ 66 dished legend keycaps + brass knob, Subsurf ergonomic mouse w/ thumb buttons, ceramic gateway
  - Balanced `ACESFilmic` studio lighting (`exposure 0.98`) + grounded radial contact shadows + open rear chassis cutouts + 5 chassis fans + combed braided ATX/EPS/12VHPWR/SATA cables
  - Interactive **9-part PC Assembly** with CPU temp/fan RPM readout and live POST error diagnostics (`00 No CPU`, `53 No RAM`, `Thermal Alert`, `No Power`)
  - Recessed chamfered-bezel studio monitor with anti-glare sheen, dynamic backlight, and direct UV-mapped mouse control (`Mouse` / `Orbit`)
- **Live Hot-Swap, Parallel Store & Modem**:
  - QMP hot-swap while running (CD eject, Net ON/OFF, live RAM balloon, USB hot-plug, modem reset)
  - 4-stream parallel HTTP Range Store with **Servers** and **ARM / PPC** categories + live `MB/s` speed
  - Virtual 56K Hayes modem enabled by default across every OS/architecture

### ℹ️ Notes
- Full Windows guest `virtio-win.iso` (~836 MB) remains a 1-tap parallel download inside **Store** so the APK stays under 150 MB.
- Stock non-root Android restricts `/dev/kvm` and `/dev/dri/renderD128`; IsoBox probes them truthfully and automatically runs tuned multi-threaded TCG.
