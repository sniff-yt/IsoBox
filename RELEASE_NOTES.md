# IsoBox v1.0.0 — Multi-Arch Offline QEMU + Godot 4.8 3D PC Simulator

First open-source release of **IsoBox**, bundling offline multi-architecture QEMU 9.1.2 (`x86_64`, `PowerPC`, `ARM64`, `ARM`), a **48 kHz low-latency audio engine** inspired by **Vectras VM** & **Limbo PC Emulator**, live QMP hot-swapping, 4-stream parallel ISO downloads, and a real **Godot 4.8-stable WebGL2 3D PC Simulator** using verified **MIT-licensed PC hardware GLBs** + **CC0 Poly Haven HDRI** + **ambientCG PBR maps**.

### 📦 APK Specifications & Verification

| Field | Value |
|---|---|
| **File** | `IsoBox-debug.apk` |
| **Size** | **115.64 MB** (`121,262,092` bytes — well under `210 MB` budget) |
| **Package ID** | `com.isobox.vm` |
| **Version** | `1.0.0` (`versionCode = 1`) |
| **Android** | Android 8.0+ (`minSdk 26`, `targetSdk 35`, `compileSdk 36`, `arm64-v8a`) |
| **SHA-256** | `94632c03f7e7b6740a277463a4560250ee7a97e3f395bf25d28de36b5729a071` |
| **Tests** | **`40 / 40` passing** (`IsoBoxCoreTests`: 8, `QemuCommandSuiteTest`: 32) |

### ✨ Highlights

- **Godot 4.8-stable 3D PC Simulator (WebGL2 Single-Threaded)**:
  - Embedded **Godot 4.8** engine (`GL Compatibility`, `ACES` tonemapping, `2× MSAA`, soft PCF shadows, subtle glow, `index.wasm` 10.47 MB zipped, `index.pck` 18.33 MB zipped) wrapped inside a light-mode **Material 3 Expressive** floating pill UI
  - Real **Poly Haven CC0** studio HDRI (`studio_small_09`) + **ambientCG CC0** 1K PBR sets (`Wood067` oiled walnut, `Metal046B` anodized charcoal, `Metal009` brushed steel)
  - Verified **MIT-licensed real-world PC hardware GLBs** (`Wissemm697/pc-builder`): ATX motherboard (`A1 A2 B1 B2`, `ATX_24P`, debug LEDs, AM5 ILM), scalloped `8 Cores | 16 Threads` AM5 CPU, tower cooler w/ wire clips & swept 7-blade fan, dual-fan flow-through GPU w/ exposed chrome heatpipes, `1TB` NVMe w/ QR code, DDR5 DIMMs, `750W 80+ GOLD` PSU, and 5× swept 120mm chassis fans
  - Custom Fractal North walnut front slats, Studio CNC aluminum monitor (live QEMU frames + oval stand hole), 65% CNC mechanical keyboard w/ brass knob, Subsurf ergonomic mouse, ceramic gateway, and braided charcoal/lavender cables
  - Interactive **9-part PC Assembly**, CPU temp/fan RPM readout, and live POST diagnostics (`00 No CPU`, `53 No RAM`, `Thermal Alert`, `No Power`)
- **Audio & Hardware Acceleration (Limbo + Vectras VM inspired)**:
  - Native **48 kHz stereo PCM** (`out.fixed-settings=on`), `THREAD_PRIORITY_URGENT_AUDIO`, `4× minBuffer` ring buffer, `PERFORMANCE_MODE_LOW_LATENCY`, drift catch-up, live **Mute / 50% / 100%** volume, and optional **5-band Clarity EQ**
  - Added **Crystal CS4231A** (`cs4231a`, auto-upgraded to `intel-hda` on ARM/PPC)
  - Multi-threaded TCG (`thread=multi`, `tb-size` up to `1024 MB`), `-overcommit mem-lock=off`, `detect-zeroes=on`, `aio=threads`, `cache=writeback`
- **Pre-installed offline QEMU 9.1.2-r1 overlay (`63.07 MB` bundled)**:
  - `qemu-system-x86_64`, `qemu-system-ppc`, `qemu-system-aarch64`, `qemu-system-arm`, `qemu-img`, VirtIO display modules, ROMs, and EDK2 firmware
- **Live Hot-Swap, Parallel Store & Modem**:
  - QMP hot-swap while running (CD eject, Net ON/OFF, live RAM balloon, USB hot-plug, modem reset)
  - 4-stream parallel HTTP Range Store with **Servers** and **ARM / PPC** categories + live `MB/s` speed
  - Virtual 56K Hayes modem enabled by default across every OS/architecture

### ℹ️ Notes
- Full Windows guest `virtio-win.iso` (~836 MB) remains a 1-tap parallel download inside **Store** so the APK stays well under 210 MB.
- Third-party 3D assets properly credited in `tools/references/CREDITS.md` (MIT `Wissemm697/pc-builder`, CC0 Poly Haven, CC0 ambientCG).
