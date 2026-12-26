// IsoBox Workbench — Real Host & QEMU Hardware Model
// Zero fake prices or fantasy parts — mirrors IsoBox's actual VmConfig, DeviceCapabilities,
// CpuModels, VgaAdapter, AudioAdapter, NetworkAdapter, and StorageBus.
(function () {
  const FALLBACK_STATE = {
    vmName: 'Active VM',
    preset: 'LINUX_MODERN',
    isoName: 'No ISO attached',
    diskName: 'Virtual disk',
    cpuCores: 2,
    hostCores: 8,
    ramMb: 1024,
    hostTotalRamMb: 8192,
    hostMaxRamMb: 4096,
    hasKvm: false,
    hasDri: false,
    hasVirgl: false,
    cpuModel: 'max',
    vgaAdapter: 'STD_VGA',
    audioAdapter: 'AUTO',
    networkAdapter: 'E1000E',
    storageBus: 'SATA_AHCI',
    enableModem: false,
    enableAudio: true,
    enableSharedFolder: true,
    deviceModel: 'Preview Browser',
    cpuOptions: [
      { id: 'max', label: 'Auto (Max)' },
      { id: 'Haswell', label: 'Intel Core (Haswell)' },
      { id: 'Broadwell', label: 'Intel Core (Broadwell)' },
      { id: 'Skylake-Client', label: 'Intel Core (Skylake)' },
      { id: 'EPYC', label: 'AMD EPYC' },
      { id: 'qemu64', label: 'QEMU 64-bit' },
      { id: 'pentium2', label: 'Pentium II (Win 95/98)' },
      { id: '486', label: 'Intel 486 (DOS/Win 95)' },
    ],
    vgaOptions: [
      { id: 'STD_VGA', label: 'Standard VGA' },
      { id: 'VIRTIO_VGA', label: 'VirtIO GPU' },
      { id: 'VIRTIO_GL', label: 'VirtIO 3D (VirGL GL)' },
      { id: 'QXL', label: 'QXL' },
      { id: 'VMWARE_SVGA', label: 'VMware SVGA' },
      { id: 'CIRRUS', label: 'Cirrus Logic' },
      { id: 'ATI_VGA', label: 'ATI Radeon VGA' },
      { id: 'RAMFB', label: 'UEFI GOP (ramfb)' },
      { id: 'BOCHS_DISPLAY', label: 'Bochs Display' },
    ],
    audioOptions: [
      { id: 'AUTO', label: 'Auto (Best for OS)' },
      { id: 'INTEL_HDA', label: 'Intel HD Audio' },
      { id: 'AC97', label: 'Intel AC97 (Win XP/7)' },
      { id: 'ES1370', label: 'Ensoniq ES1370 (Win 98)' },
      { id: 'SB16', label: 'Sound Blaster 16 (DOS/95)' },
      { id: 'ADLIB', label: 'AdLib FM (Retro)' },
      { id: 'NONE', label: 'Disabled' },
    ],
    netOptions: [
      { id: 'E1000E', label: 'Intel e1000e' },
      { id: 'E1000', label: 'Intel e1000' },
      { id: 'VIRTIO_NET', label: 'VirtIO Net' },
      { id: 'RTL8139', label: 'Realtek RTL8139' },
      { id: 'NE2K_ISA', label: 'NE2000 ISA (Win 95)' },
      { id: 'NE2K_PCI', label: 'NE2000 PCI' },
      { id: 'PCNET', label: 'AMD PCnet (Win 95/XP)' },
      { id: 'NONE', label: 'Disabled' },
    ],
    storageOptions: [
      { id: 'SATA_AHCI', label: 'SATA AHCI' },
      { id: 'VIRTIO_SCSI', label: 'VirtIO SCSI' },
      { id: 'IDE', label: 'IDE (Legacy)' },
    ],
  };

  function loadInitialRealState() {
    if (window.IsoBoxWorkshopBridge && window.IsoBoxWorkshopBridge.getRealVmStateJson) {
      try {
        const parsed = JSON.parse(window.IsoBoxWorkshopBridge.getRealVmStateJson());
        if (parsed && typeof parsed === 'object') {
          return Object.assign({}, FALLBACK_STATE, parsed);
        }
      } catch (e) {}
    }
    return Object.assign({}, FALLBACK_STATE);
  }

  window.REAL_HARDWARE = {
    FALLBACK_STATE,
    loadInitialRealState,
  };
})();
