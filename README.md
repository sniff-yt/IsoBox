<div align="center">

# IsoBox

**Run `x86_64`, `PowerPC`, `ARM64`, and `ARM` operating systems directly on Android — no root, no Termux, no external VNC app.**

[![Platform](https://img.shields.io/badge/Android-8.0%2B%20(API%2026–36)-3DDC84?logo=android&logoColor=white)](app/build.gradle.kts)
[![Kotlin](https://img.shields.io/badge/Kotlin-Compose%20M3%20Expressive-7F52FF?logo=kotlin&logoColor=white)](app/build.gradle.kts)
[![QEMU](https://img.shields.io/badge/QEMU-9.1.2--r1%20Multi--Arch-FF6600)](app/src/main/assets/alpine/qemu-overlay.tgz)
[![Audio](https://img.shields.io/badge/Audio-48%20kHz%20Low--Latency%20PCM-0EA5E9)](app/src/main/java/com/isobox/vm/engine/WavAudioPlayer.kt)
[![3D Workbench](https://img.shields.io/badge/3D%20Studio-Three.js%20%2B%2014%20Blender%20GLBs-6750A4)](tools/blender/generate_workshop_models.py)
[![APK Size](https://img.shields.io/badge/APK-89.80%20MB%20Offline--Ready-2563EB)](#specifications)
[![Tests](https://img.shields.io/badge/Tests-40%2F40%20Passing-16A34A)](#testing)
[![License](https://img.shields.io/badge/License-MIT-black)](LICENSE)

[**Download Latest Release →**](https://github.com/sniff-yt/IsoBox/releases/latest) · [**Report an Issue**](https://github.com/sniff-yt/IsoBox/issues) · [**Build from Source**](#build-from-source)

</div>

---

IsoBox bundles **QEMU 9.1.2-r1 (`x86_64`, `ppc`, `aarch64`, `arm`)**, **VirtIO host display modules & ROMs**, **EDK2/OVMF UEFI firmware**, **Alpine Linux 3.21.3 (`aarch64`)**, and **PRoot** inside a single **89.80 MB** Android APK. It pairs a tuned, non-root Android virtualization engine with a light-mode **Material 3 Expressive** interface and an interactive **Blender 4.0 + Three.js PBR 3D PC Workbench**.

## Screenshots — Material 3 Expressive 3D PC Workbench

<p align="center">
  <img src="docs/workbench-desk.png" alt="IsoBox Walnut & Obsidian M3 Expressive Workbench Desk View" width="49%" />
  <img src="docs/workbench-build.png" alt="IsoBox Detailed PC Interior, GPU Heatpipes & Braided Cables" width="49%" />
</p>
<p align="center">
  <img src="docs/workbench-socket.png" alt="Laser-Etched AM5 CPU, 12-Phase VRM & Copper Bridge Heatpipe" width="49%" />
  <img src="docs/workbench-rear.png" alt="Rear Chassis Cutouts, DisplayPort Pass-Through & PSU Switch" width="49%" />
</p>
<p align="center">
  <img src="docs/workbench-periph.png" alt="65% CNC Mechanical Keyboard & Subsurf Ergonomic Mouse" width="49%" />
  <img src="docs/workbench-monitor.png" alt="Recessed Chamfered-Bezel Studio Monitor" width="49%" />
</p>
<p align="center">
  <img src="docs/workbench-mobile.png" alt="IsoBox Workbench Portrait Mobile Layout" width="215" />
</p>

## Why IsoBox? (Compared to Limbo & Vectras VM)

We studied the open-source implementations of **Limbo PC Emulator** (`limboemu/limbo`) and **Vectras VM** (`xoureldeen/Vectras-VM-Android`) and combined the best proven Android QEMU techniques with a clean modern architecture:

| Capability | Classic Limbo | Vectras VM | **IsoBox** |
|---|---|---|---|
| **Bundled Multi-Arch QEMU** | Separate APK per arch | Requires online bootstrap | **`x86_64`, `ppc`, `aarch64`, `arm` + `qemu-img` offline inside 89.80 MB APK** |
| **Audio Pipeline** | Legacy `-soundhw` / SDL | `-audiodev wav` 48 kHz + `AudioTrack` (`4× minBuf`) | **`48 kHz` fixed-settings PCM (`out.fixed-settings=on`), `4×` ring buffer, `THREAD_PRIORITY_URGENT_AUDIO`, `LOW_LATENCY`, drift catch-up, live volume & 5-band Clarity EQ** |
| **Legacy Audio Cards** | Basic | `hda-duplex`, `ac97`, `es1370`, `sb16`, `cs4231a`, `adlib` | **Full set incl. `cs4231a` (auto-upgraded to `intel-hda` on ARM/PPC)** |
| **TCG & Memory Stability** | Single-thread / legacy `-tb-size` | MTTCG on 64-bit | **`-accel tcg,thread=multi,tb-size=…` (scales to `1024 MB`), `-overcommit mem-lock=off`, `detect-zeroes=on`, `aio=threads`, `cache=writeback`** |
| **Display Transport** | External/legacy VNC | VNC / X11 | **Private Unix-socket RFB pipe (no open ports), `My Keyboard` + `IsoBox Keyboard`, `2×` double-click, fullscreen landscape** |
| **Live Hot-Swap (QMP)** | Limited | Manual | **CD eject/swap, Net Link ON/OFF, `virtio-balloon-pci` live RAM, USB hot-plug, 56K modem reset** |
| **ISO Downloader** | Manual browser | Manual / single-stream | **Built-in A–Z Store + 4-stream parallel HTTP Range (`MB/s` live readout, resume fallback)** |
| **Interactive 3D PC Builder** | — | — | **Material 3 Expressive pastel studio, 14 Blender 4.0 `.glb` parts, physical Power/Reset, Web Audio foley, live POST checks, UV mouse on monitor** |

## Key Features

### Multi-Architecture Offline Engine
- Pre-installed **QEMU 9.1.2-r1**: `qemu-system-x86_64`, `qemu-system-ppc`, `qemu-system-aarch64`, `qemu-system-arm`, and `qemu-img` (verified zero missing `DT_NEEDED` shared libraries).
- One-tap **Use device specs for CPU & GPU** fills optimal core count, memory budget, and display adapter from real device probing.
- Dynamic multi-threaded TCG translation-block cache scaling (`256 MB` → `512 MB` → `1024 MB` for ≥ 2 GB guests) plus `-overcommit mem-lock=off` to prevent Android memory-lock failures.

### Upgraded 48 kHz Low-Latency Audio
- Outputs native **48 kHz 16-bit stereo PCM** with `out.fixed-settings=on` directly into Android's native `AudioFlinger` mixer rate — avoiding continuous software resampling.
- Runs on `Process.THREAD_PRIORITY_URGENT_AUDIO` with a `4× minBuffer` aligned ring buffer, `PERFORMANCE_MODE_LOW_LATENCY` (graceful fallback on older OEMs), automatic drift catch-up (`> 0.68s` lag), live **Mute / 50% / 100%** volume chips, and an optional **Clarity EQ** boost right inside the running VM sheet.

### Material 3 Expressive 3D PC Workbench (Sculpted PBR)
- Airy light-mode **Material 3 Expressive** pastel cyclorama with sculptural backdrop forms, oiled **American walnut** desktop & slats, dark slate-lavender **wool felt** desk pad, deep obsidian **brushed gunmetal** chassis, grounded radial contact shadows, `ACESFilmic` studio lighting (`exposure 0.98`), floating pill dock, and responsive mobile header (verified zero clipping on `390×844` portrait).
- **14 sculpted Blender 4.0 `.glb` models** (`136` batched draw calls, `~59k` tris, packed UV decal atlases) + 5 seamless **PBR textures** (`walnut.jpg`, `wool_felt.jpg`, `brushed_gunmetal.jpg`, pixel-aligned 2048×2048 `mb_pcb.jpg` + `mb_bump.jpg`):
  - **Motherboard (`mb_heatsink.glb`)**: stepped faceted rear I/O shroud, curved copper VRM bridge heatpipe, 12-phase rounded ferrite chokes & indigo-banded solid caps, multi-piece AM5 steel ILM + curved tension lever, 4× keyed DDR5 DIMM slots, steel-armored PCIe x16 slot, angular chipset heatsink, CR2032 CMOS clip, and stacked rear I/O ports.
  - **CPU (`cpu_chip.glb`)**: scalloped 8-wing brushed-nickel AM5 IHS with laser-etched `ISOBOX` top & SMD capacitor arrays.
  - **GPU (`gpu_rtx.glb`)**: hourglass titanium-gunmetal unibody, 42-fin vapor-chamber stack, 4 NURBS-swept copper heatpipes, vented flow-through `ISOBOX RTX` backplate, glass-facing recessed 12VHPWR 16-pin socket w/ gold pins, dual-slot perforated DP/HDMI bracket, and twin curved airfoil 11-blade fans.
  - **Cooler, Memory, Storage & PSU**: `ISOBOX D620` 26-fin tower cooler w/ 6 curved copper U-loop pipes & 12 hex caps, `DDR5-6400` RAM w/ frosted top diffuser, `ISOBOX PRO 2TB` NVMe heatsink, `ISOBOX EVO 2TB` SATA SSD, `ISOBOX PRIME 850W` PSU w/ IEC C14 & red rocker switch, and twisted airfoil 11-blade fans.
  - **Peripherals & Rear Routing**: Studio CNC aluminum monitor w/ Boolean oval stand cable hole (DP cable routes straight from GPU port #2), 6° CNC 65% keyboard w/ brass rear weight + 66 dished legend keycaps + rotary knob, Subsurf ergonomic mouse w/ thumb buttons, ceramic gateway, and framed rear chassis cutouts.
- **Interactive 9-Part PC Assembly**: physically remove or snap back **CPU**, **Tower Cooler**, **DDR5 RAM**, **NVMe SSD**, **2.5" SATA SSD**, **GPU**, **Chassis Fans (×5)**, **Modular PSU**, and **Braided Power Cables** with smooth slide-in animations, **Assembly Progress %**, **CPU Temp**, and **Fan RPM** readouts.
- **Live POST Diagnostics**: press the physical Power button on top of the PC case with a required part missing to trigger real POST errors (`00 No CPU`, `53 No RAM`, `Thermal Alert`, `No Power`) and BIOS beep codes.
- **Recessed Studio Monitor & Direct UV Mouse**: 4-sided chamfered bezel cavity, anti-glare cover glass sheen, chin status LED, dynamic backlight spilling onto the felt mat, and live UV-mapped mouse tracking/clicking/double-clicking/right-clicking straight onto QEMU.

### Built-In Store, Hot-Swap & Peripherals
- **4-Stream Parallel ISO Store**: A–Z catalog with **Windows**, **Linux**, **Android x86**, **Servers** (`AlmaLinux`, `Alpine Virt`, `Debian`, `Fedora Server`, `NetBSD`, `OpenBSD`, `Oracle Linux`, `TrueNAS SCALE`), **ARM / PPC** (`Alpine ARM64`, `Debian ARM64`, `Ubuntu Server ARM64`, `Adélie PPC`, `Void PPC`), and **Drivers**.
- **Live QMP Hot-Swap**: while an OS runs, eject CD/ISO media, toggle the virtual NIC link (`ON` / `OFF`), live-resize RAM via `virtio-balloon-pci`, hot-plug USB images, or reset the virtual Hayes 56K modem.
- **Virtual 56K Hayes Modem**: enabled by default on `COM1` / primary UART across all supported architectures.
- **Shared Folder & Storage**: USB FAT snapshot overlay or VirtIO-9P; boot `.iso`, `.img`, `.raw`, `.qcow2`, `.vmdk`, `.vdi`, `.vhd`, `.vhdx`, plus floppy `A:`/`B:` (x86) and removable USB drives.

## Multi-Architecture Matrix

| Architecture | QEMU Binary | Machine | Default CPU | Display | Firmware | Storage | Modem |
|---|---|---|---|---|---|---|---|
| **`x86_64`** | `qemu-system-x86_64` | `q35` / `pc` | `max` (`host` w/ KVM) | `std` / `virtio` / `qxl` / `vmware` / `ati-vga` / `cirrus` | OVMF UEFI / SeaBIOS | SATA AHCI / VirtIO-SCSI / IDE | `COM1` |
| **`PowerPC`** | `qemu-system-ppc` | `mac99,via=pmu` | `g4` | `std` / `ramfb` | Built-in OpenBIOS | IDE / VirtIO-SCSI | Serial UART |
| **`ARM64`** | `qemu-system-aarch64` | `virt` | `cortex-a72` | `virtio-gpu-pci` / `ramfb` | `edk2-aarch64-code.fd` | VirtIO-SCSI | PL011 UART |
| **`ARM`** | `qemu-system-arm` | `virt` | `cortex-a15` | `virtio-gpu-pci` / `ramfb` | Kernel / UEFI | VirtIO-SCSI | PL011 UART |

## Audio Compatibility Guide

| OS Era | Recommended Adapter | Notes |
|---|---|---|
| Windows 10 / 11, Linux, Android x86 | `Intel HD Audio` (`intel-hda` + `hda-duplex`) | Best out-of-box driver support |
| Windows XP / Vista / 7 | `Intel AC97` (`AC97`) | Clean built-in driver compatibility |
| Windows 98 / ME | `Ensoniq ES1370` (`ES1370`) | Stable PCI audio |
| Windows 95 / MS-DOS | `Sound Blaster 16` (`sb16`) or `Crystal CS4231A` (`cs4231a`) | Auto-upgraded to `intel-hda` on ARM/PPC |
| Retro DOS Games | `AdLib FM` (`adlib`) | Classic OPL2 FM synthesis |

## Architecture

```mermaid
flowchart LR
    UI["Jetpack Compose UI\n(M3 Expressive · 5 Tabs)"] --> VM["VmProcessManager\n& Foreground Service"]
    WB["M3 Expressive 3D Workbench\n(Three.js r147 · 14 Blender GLBs)"] -->|"JS Bridge (Power, Reset,\nKeys, UV Mouse)"| VM
    VM --> PROOT["PRoot + Alpine Linux 3.21.3\n(aarch64)"]
    PROOT --> QEMU["QEMU 9.1.2-r1\nx86_64 | ppc | aarch64 | arm"]
    QEMU -->|"Unix Socket (RFB)"| DISP["DisplayScreen\n& 3D Monitor"]
    QEMU -->|"TCP QMP (Live Hot-Swap)"| VM
    QEMU -->|"48 kHz WAV Pipe"| AUDIO["WavAudioPlayer\n(URGENT_AUDIO · 4x Buffer · EQ)"]
    QEMU -->|"Serial Socket"| MODEM["VirtualModemServer (56K)"]
```

## Specifications

| Spec | Value |
|---|---|
| **Package ID** | `com.isobox.vm` |
| **Version** | `1.0.0` (`versionCode = 1`) |
| **APK Size** | **89.80 MB** (`94,160,272` bytes, uncompressed `.tgz` / `.glb` assets) |
| **APK SHA-256** | `524683099eec8442b730c3de18bd6290667cc64806cf89cfcee237c0e7675ffc` |
| **Android Support** | Android 8.0+ (`minSdk = 26`, `targetSdk = 35`, `compileSdk = 36`) |
| **Host ABI** | `arm64-v8a` (bundled PRoot + Alpine Linux 3.21.3 `aarch64`) |
| **Bundled QEMU** | `9.1.2-r1` (`x86_64`, `ppc`, `aarch64`, `arm`, `qemu-img`) |
| **Bundled Firmware** | `edk2-x86_64-code.fd`, `edk2-x86_64-secure-code.fd`, `edk2-aarch64-code.fd`, `edk2-arm-code.fd`, VirtIO/QXL/ATI/Bochs ROMs |
| **Bundled Display Modules** | `hw-display-virtio-vga.so`, `hw-display-virtio-gpu.so`, `hw-display-virtio-gpu-pci.so`, `hw-display-qxl.so` |
| **Audio Engine** | 48 kHz / 16-bit / Stereo PCM, `4×` buffer, `URGENT_AUDIO`, optional 5-band Clarity EQ |
| **UI Stack** | Jetpack Compose BOM `2025.06.00`, Material 3 Expressive (`1.4.0-alpha18`), `graphics-shapes` |
| **3D Studio** | Three.js `r147` (offline) + 14 Blender `4.0.2` `.glb` models + Web Audio API foley |
| **ISO Downloader** | 4-stream parallel HTTP Range (`RandomAccessFile`, 128 KB buffers, resume fallback) |
| **RAM Range** | `1 MB` (MS-DOS / Win 95) up to device-safe max (up to `32 GB` cap) |
| **Storage Formats** | `.iso`, `.img`, `.raw`, `.qcow2`, `.vmdk`, `.vdi`, `.vhd`, `.vhdx`, `.ima`, `.flp`, `.vfd` |
| **Unit Tests** | **`40 / 40` passing** (`IsoBoxCoreTests`: 8, `QemuCommandSuiteTest`: 32) |

## Hardware Limits & Transparency

- **KVM & VirGL on non-root Android**: Stock non-root Android kernels block `/dev/kvm` and `/dev/dri/renderD128` for standard apps. IsoBox probes those nodes truthfully in **Settings / Engine** and automatically runs tuned multi-threaded TCG (`thread=multi`, `tb-size` up to `1024 MB`, `-overcommit mem-lock=off`) when unavailable.
- **`virtio-win.iso`**: The full official Windows guest VirtIO driver ISO is ~836 MB, so it cannot fit inside a 150 MB APK. All host-side QEMU VirtIO modules and ROMs are bundled offline; `virtio-win.iso` stays available as a 1-tap parallel download in the **Store** tab.
- **No preloaded copyrighted OS images**: IsoBox ships no proprietary Windows or Android images. Download free/open-source ISOs from the Store or attach your own legal `.iso` / `.img` / `.qcow2` files.

## Troubleshooting FAQ

- **Windows 95 / DOS keyboard doesn't respond**: IsoBox automatically detects legacy OSes (`isLegacyPs2Os`) and keeps `usb-kbd`/`usb-tablet` detached so QEMU's PS/2 `i8042` controller handles input cleanly with `-k en-us`.
- **Audio crackles on a slower phone**: Set **Performance profile** to `Performance` (`thread=multi`), verify the guest uses a matching driver (`AC97` for XP, `SB16`/`CS4231A` for Win 95), and try toggling **Clarity EQ** off.
- **Booting into UEFI/BIOS setup**: Open the running VM session sheet → **Boot into BIOS / Boot menu** (extends splash window to 10s and sends `Esc`/`F2`/`F12` bursts).
- **Scoped storage `.img` error**: Re-pick your image through the in-app picker so IsoBox imports it into internal `/isos/`.

## Project Structure

```text
IsoBox/
├── app/src/main/
│   ├── assets/
│   │   ├── alpine/          # Alpine 3.21.3 minirootfs + qemu-overlay.tgz (multi-arch QEMU 9.1.2)
│   │   └── workshop/        # M3 Expressive Three.js r147 studio, audio foley, CSS, 14 Blender .glb models
│   └── java/com/isobox/vm/
│       ├── data/            # Models, TargetArch, AudioAdapter (incl. CS4231A), IsoCatalog
│       ├── engine/          # QemuCommandBuilder, QmpClient, IsoDownloader, AlpineRootfsManager,
│       │                    # WavAudioPlayer (48 kHz + EQ), VirtualModemServer, DeviceProbe, DiskManager
│       ├── service/         # VmProcessManager, VmRuntimeService (Foreground Service)
│       ├── vnc/             # Pure-Kotlin RfbClient (Unix socket & TCP), DisplayKeyMapper, X11Keysyms
│       └── ui/              # Material 3 Expressive screens (VMs, Store, Display, Terminal, Settings,
│                            # CreateVm, WorkshopScreen)
├── app/src/test/            # 40 JUnit tests (flag invariants, multi-arch, audio/accel tuning, smoke tests)
├── docs/                    # Verified Workbench screenshots (desk, builder, monitor, mobile)
└── tools/blender/           # Blender 4.0.2 Python generator for all minimal studio .glb models
```

## Build from Source

### Prerequisites
- JDK **17**
- Android SDK **36** (Build Tools & Platform Tools)
- Gradle **8.8+**

```bash
# Run all 40 unit tests
gradle --no-daemon testDebugUnitTest

# Build debug APK (output: app/build/outputs/apk/debug/app-debug.apk)
gradle --no-daemon assembleDebug
```

### Regenerating 3D Models & PBR Textures (Blender 4.0+ & Pillow)

```bash
python3 tools/blender/generate_textures.py
blender --background --python tools/blender/generate_workshop_models.py
```

## Roadmap
- [ ] Optional **AAudio / Oboe** native C++ audio sink for sub-25 ms output
- [ ] Interactive **3D cable-routing drag handles** & thermal camera overlay inside the Workbench
- [ ] Multi-disk snapshot manager & quick export/import of VM profiles
- [ ] Optional hardware **VirGL / Turnip** guide for rooted & custom-kernel devices

## Contributing

Contributions, bug reports, and pull requests are welcome!
1. Fork this repository and create a feature branch.
2. Run `gradle --no-daemon testDebugUnitTest` to verify all 40 tests pass.
3. Open a Pull Request describing what you changed and how you tested it.

## License

Released under the [MIT License](LICENSE). Third-party open-source components (QEMU, Alpine Linux, PRoot, EDK2, Three.js) remain subject to their respective licenses. Inspired by engineering patterns from [Limbo PC Emulator](https://github.com/limboemu/limbo) and [Vectras VM](https://github.com/xoureldeen/Vectras-VM-Android).
