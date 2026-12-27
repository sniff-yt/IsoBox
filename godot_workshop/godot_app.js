(function () {
  const bridge = window.IsoBoxWorkshopBridge || null;
  const audio = window.WORKSHOP_AUDIO || null;

  const PARTS_META = [
    { key: 'cpu', name: 'Processor (CPU)', sub: 'AM5 scalloped nickel IHS · laser-etched', req: true },
    { key: 'cooler', name: 'CPU Tower Cooler', sub: 'Dual-bank fin stack · 6 copper heatpipes', req: true },
    { key: 'ram', name: 'Memory (2× DIMM)', sub: 'Dual-channel DDR5-6400', req: true },
    { key: 'nvme', name: 'NVMe M.2 SSD', sub: 'PCIe Gen4 copper-trimmed heatsink', req: false },
    { key: 'sata', name: '2.5" SATA SSD', sub: 'Secondary solid-state bay', req: false },
    { key: 'gpu', name: 'Graphics Card', sub: 'Hourglass vapor-chamber · 12VHPWR', req: false },
    { key: 'fans', name: 'Chassis Fans (×5)', sub: 'Swept airfoil intake & exhaust', req: false },
    { key: 'psu', name: 'Modular PSU', sub: '850W 80+ Gold · IEC C14 rear switch', req: true },
    { key: 'cables', name: 'Braided Cables', sub: '24-pin ATX, EPS, 12VHPWR & SATA', req: true },
  ];

  const state = {
    poweredOn: false,
    panelOpen: false,
    postError: '',
    activeTab: 'parts',
    qemuConnected: false,
    soundOn: true,
    hw: {
      vmName: 'Active VM',
      cpuCores: 4,
      ramMb: 4096,
      cpuModel: 'max',
      vgaAdapter: 'STD_VGA',
      audioAdapter: 'AUTO',
      networkAdapter: 'E1000E',
      storageBus: 'SATA_AHCI',
      isoName: 'No ISO attached',
      hasKvm: false,
      cpuOptions: [],
      vgaOptions: [],
      audioOptions: [],
      netOptions: [],
      storageOptions: [],
    },
    parts: { cpu: true, cooler: true, ram: true, nvme: true, sata: true, gpu: true, fans: true, psu: true, cables: true },
  };

  function el(id) { return document.getElementById(id); }
  function setHint(text) { const h = el('hint-line'); if (h) h.textContent = text; }

  function computePostError() {
    if (!state.parts.psu || !state.parts.cables) return 'No Power — PSU or braided cables missing';
    if (!state.parts.cpu) return 'POST 00 — No CPU detected in socket';
    if (!state.parts.ram) return 'POST 53 — No DDR5 memory detected';
    if (!state.parts.cooler) return 'Thermal Alert — CPU cooler missing';
    return '';
  }

  function updateProgressPill() {
    const count = PARTS_META.filter((p) => state.parts[p.key]).length;
    const pill = el('build-pill');
    if (pill) pill.textContent = `${count} / ${PARTS_META.length} Built`;
  }

  function syncGodotPower() {
    state.postError = state.poweredOn ? computePostError() : '';
    if (window.godotSetPower) window.godotSetPower(state.poweredOn, state.postError);
  }

  function renderDrawer() {
    const body = el('hw-body');
    if (!body) return;
    if (state.activeTab === 'parts') {
      const done = PARTS_META.filter((p) => state.parts[p.key]).length;
      const pct = Math.round((done / PARTS_META.length) * 100);
      const err = computePostError();
      const temp = state.poweredOn && !err ? (41 + Math.round((state.hw.cpuCores || 2) * 1.8)) : 26;
      const rpm = state.poweredOn && !err && state.parts.fans ? 1240 : 0;

      body.innerHTML = `
        <div class="meter-card">
          <div class="meter-top"><span>Assembly Progress</span><span>${done} / ${PARTS_META.length} (${pct}%)</span></div>
          <div class="meter-track"><div class="meter-fill" style="width:${pct}%"></div></div>
          <div style="font-size:11px;opacity:0.88;">${err ? '⚠ ' + err : '✓ All critical parts seated — ready for boot.'}</div>
        </div>
        <div class="telemetry-grid">
          <div class="tel-tile"><div class="tel-k">CPU TEMP</div><div class="tel-v">${temp} °C</div></div>
          <div class="tel-tile"><div class="tel-k">FAN RPM</div><div class="tel-v">${rpm} RPM</div></div>
        </div>
        <div class="part-list">
          ${PARTS_META.map((p) => {
            const on = !!state.parts[p.key];
            return `
              <button class="part-row" data-part="${p.key}">
                <div class="part-info"><div class="part-name">${p.name}</div><div class="part-spec">${p.sub}</div></div>
                <span class="part-badge ${on ? '' : (p.req ? 'req' : 'off')}">${on ? 'Installed' : (p.req ? 'Required' : 'Removed')}</span>
              </button>`;
          }).join('')}
        </div>`;

      body.querySelectorAll('.part-row').forEach((btn) => {
        btn.addEventListener('click', () => {
          const k = btn.dataset.part;
          state.parts[k] = !state.parts[k];
          if (audio && audio.playClick && state.soundOn) audio.playClick();
          if (window.godotSetPart) window.godotSetPart(k, state.parts[k]);
          updateProgressPill();
          syncGodotPower();
          renderDrawer();
          setHint(`${PARTS_META.find((x) => x.key === k).name} ${state.parts[k] ? 'installed' : 'removed'}.`);
        });
      });
    } else {
      const h = state.hw;
      const opt = (list, cur) => (list || []).map((o) => `<option value="${o.id}" ${o.id === cur ? 'selected' : ''}>${o.label}</option>`).join('');
      body.innerHTML = `
        <div class="hw-group">
          <div class="hw-label"><span>VM Profile</span><span class="hw-val">${h.vmName || 'Active VM'}</span></div>
        </div>
        <div class="hw-group"><div class="hw-label"><span>CPU Cores</span></div><input class="hw-select" id="in-cores" type="number" min="1" max="${h.hostCores || 16}" value="${h.cpuCores || 2}" /></div>
        <div class="hw-group"><div class="hw-label"><span>Memory (MB)</span></div><input class="hw-select" id="in-ram" type="number" min="1" max="${h.hostMaxRamMb || 16384}" value="${h.ramMb || 1024}" /></div>
        ${h.cpuOptions && h.cpuOptions.length ? `<div class="hw-group"><div class="hw-label"><span>CPU Model</span></div><select class="hw-select" id="in-cpu">${opt(h.cpuOptions, h.cpuModel)}</select></div>` : ''}
        ${h.vgaOptions && h.vgaOptions.length ? `<div class="hw-group"><div class="hw-label"><span>Display Adapter</span></div><select class="hw-select" id="in-vga">${opt(h.vgaOptions, h.vgaAdapter)}</select></div>` : ''}
        ${h.audioOptions && h.audioOptions.length ? `<div class="hw-group"><div class="hw-label"><span>Audio Device</span></div><select class="hw-select" id="in-audio">${opt(h.audioOptions, h.audioAdapter)}</select></div>` : ''}
        ${h.netOptions && h.netOptions.length ? `<div class="hw-group"><div class="hw-label"><span>Network Adapter</span></div><select class="hw-select" id="in-net">${opt(h.netOptions, h.networkAdapter)}</select></div>` : ''}
        ${h.storageOptions && h.storageOptions.length ? `<div class="hw-group"><div class="hw-label"><span>Storage Bus</span></div><select class="hw-select" id="in-bus">${opt(h.storageOptions, h.storageBus)}</select></div>` : ''}
        <button class="text-btn primary" style="width:100%;margin-top:8px;" id="btn-apply-hw">Apply to VM</button>`;
      const apply = el('btn-apply-hw');
      if (apply) {
        apply.addEventListener('click', () => {
          const payload = {
            cpuCores: Number(el('in-cores').value) || h.cpuCores,
            ramMb: Number(el('in-ram').value) || h.ramMb,
            cpuModel: el('in-cpu') ? el('in-cpu').value : h.cpuModel,
            vgaAdapter: el('in-vga') ? el('in-vga').value : h.vgaAdapter,
            audioAdapter: el('in-audio') ? el('in-audio').value : h.audioAdapter,
            networkAdapter: el('in-net') ? el('in-net').value : h.networkAdapter,
            storageBus: el('in-bus') ? el('in-bus').value : h.storageBus,
          };
          Object.assign(state.hw, payload);
          if (bridge && bridge.applyHardwareJson) bridge.applyHardwareJson(JSON.stringify(payload));
          setHint('VM hardware profile updated.');
        });
      }
    }
  }

  function setCamActive(id, preset) {
    document.querySelectorAll('.cam-btn').forEach((b) => b.classList.remove('active'));
    const btn = el(id);
    if (btn) btn.classList.add('active');
    if (window.godotSetCamera) window.godotSetCamera(preset, false);
    if (preset === 'case') {
      state.panelOpen = true;
      if (window.godotSetPanel) window.godotSetPanel(true);
    } else if (preset === 'desk') {
      state.panelOpen = false;
      if (window.godotSetPanel) window.godotSetPanel(false);
    }
  }

  function bindUi() {
    if (el('btn-exit')) el('btn-exit').addEventListener('click', () => { if (bridge && bridge.closeWorkshop) bridge.closeWorkshop(); });
    if (el('btn-build')) el('btn-build').addEventListener('click', () => {
      const d = el('hw-drawer');
      const open = d.classList.toggle('hidden') === false;
      if (open) { setCamActive('cam-case', 'case'); renderDrawer(); }
    });
    if (el('btn-hw-close')) el('btn-hw-close').addEventListener('click', () => el('hw-drawer').classList.add('hidden'));
    if (el('tab-parts')) el('tab-parts').addEventListener('click', () => { state.activeTab = 'parts'; el('tab-parts').classList.add('active'); el('tab-hw').classList.remove('active'); renderDrawer(); });
    if (el('tab-hw')) el('tab-hw').addEventListener('click', () => { state.activeTab = 'hw'; el('tab-hw').classList.add('active'); el('tab-parts').classList.remove('active'); renderDrawer(); });
    if (el('btn-panel')) el('btn-panel').addEventListener('click', () => {
      state.panelOpen = !state.panelOpen;
      if (window.godotSetPanel) window.godotSetPanel(state.panelOpen);
      setHint(state.panelOpen ? 'Tempered glass side panel removed.' : 'Tempered glass side panel closed.');
    });
    if (el('btn-sound')) el('btn-sound').addEventListener('click', () => {
      state.soundOn = !state.soundOn;
      el('icon-sound-on').classList.toggle('hidden', !state.soundOn);
      el('icon-sound-off').classList.toggle('hidden', state.soundOn);
    });
    if (el('btn-bios')) el('btn-bios').addEventListener('click', () => {
      const m = el('bios-modal');
      m.classList.remove('hidden');
      const err = computePostError();
      el('bios-body').innerHTML = `
        <p><strong>Engine:</strong> Godot 4.8-stable (WebGL2 Compatibility)</p>
        <p><strong>POST Status:</strong> ${err ? err : 'OK — All critical parts seated'}</p>
        <p><strong>VM:</strong> ${state.hw.vmName} · ${state.hw.cpuCores} cores · ${state.hw.ramMb} MB</p>
        <button class="apply-btn" id="btn-bios-boot">Send BIOS Setup Hotkeys (F2 / Del / Esc)</button>`;
      el('btn-bios-boot').addEventListener('click', () => { if (bridge && bridge.sendBiosHotkeys) bridge.sendBiosHotkeys(); m.classList.add('hidden'); });
    });
    if (el('btn-bios-close')) el('btn-bios-close').addEventListener('click', () => el('bios-modal').classList.add('hidden'));

    if (el('cam-desk')) el('cam-desk').addEventListener('click', () => setCamActive('cam-desk', 'desk'));
    if (el('cam-case')) el('cam-case').addEventListener('click', () => setCamActive('cam-case', 'case'));
    if (el('cam-screen')) el('cam-screen').addEventListener('click', () => setCamActive('cam-screen', 'monitor'));
    if (el('cam-rear')) el('cam-rear').addEventListener('click', () => setCamActive('cam-rear', 'rear'));
    if (el('btn-full-console')) el('btn-full-console').addEventListener('click', () => { if (bridge && bridge.openFullConsole) bridge.openFullConsole(); });

    if (el('kb-form')) el('kb-form').addEventListener('submit', (e) => {
      e.preventDefault();
      const v = el('kb-input').value;
      if (v && bridge && bridge.sendTextToVm) bridge.sendTextToVm(v);
      el('kb-input').value = '';
    });
    document.querySelectorAll('.kb-chip[data-ks]').forEach((b) => {
      b.addEventListener('click', () => { if (bridge && bridge.sendKeyTap) bridge.sendKeyTap(Number(b.dataset.ks)); });
    });
    if (el('kb-bios')) el('kb-bios').addEventListener('click', () => { if (bridge && bridge.sendBiosHotkeys) bridge.sendBiosHotkeys(); });
    if (el('kb-cad')) el('kb-cad').addEventListener('click', () => { if (bridge && bridge.sendCtrlAltDel) bridge.sendCtrlAltDel(); });
    if (el('kb-close')) el('kb-close').addEventListener('click', () => el('kb-bar').classList.add('hidden'));
  }

  // Called by Godot 4.8 raycast clicks on the 3D power/reset/panel/monitor/keyboard
  window.onGodotAction = function (action) {
    if (action === 'power') {
      state.poweredOn = !state.poweredOn;
      syncGodotPower();
      if (audio && audio.playPowerClick && state.soundOn) audio.playPowerClick();
      if (state.poweredOn && !state.postError && bridge && bridge.onPhysicalPower) {
        bridge.onPhysicalPower(true, JSON.stringify(state.hw));
      } else if (!state.poweredOn && bridge && bridge.onPhysicalPower) {
        bridge.onPhysicalPower(false, JSON.stringify(state.hw));
      }
      setHint(state.postError || (state.poweredOn ? 'Powering on active VM…' : 'System powered off.'));
    } else if (action === 'reset') {
      if (bridge && bridge.onPhysicalReset) bridge.onPhysicalReset();
      setHint('Hard reset sent.');
    } else if (action === 'panel') {
      state.panelOpen = !state.panelOpen;
      if (window.godotSetPanel) window.godotSetPanel(state.panelOpen);
      setHint(state.panelOpen ? 'Glass panel opened.' : 'Glass panel closed.');
    } else if (action === 'keyboard') {
      el('kb-bar').classList.toggle('hidden');
    } else if (action === 'monitor') {
      setCamActive('cam-screen', 'monitor');
    }
  };

  window.refreshRealVmState = function (jsonStr) {
    try {
      const data = typeof jsonStr === 'string' ? JSON.parse(jsonStr) : jsonStr;
      state.hw = Object.assign(state.hw, data);
      if (el('vm-name-label')) el('vm-name-label').textContent = state.hw.vmName || '';
      renderDrawer();
    } catch (_) {}
  };

  window.setQemuConnected = function (connected) {
    state.qemuConnected = !!connected;
    if (connected) {
      state.poweredOn = true;
      syncGodotPower();
      el('btn-full-console').classList.remove('hidden');
    }
  };

  window.updateMonitorFrame = function (dataUrl) {
    if (!dataUrl || !window.godotUpdateFrame) return;
    const idx = dataUrl.indexOf(',');
    window.godotUpdateFrame(idx >= 0 ? dataUrl.slice(idx + 1) : dataUrl);
  };

  function drawStandbyMonitor() {
    const c = document.createElement('canvas');
    c.width = 640; c.height = 380;
    const g = c.getContext('2d');
    const bg = g.createLinearGradient(0, 0, 640, 380);
    bg.addColorStop(0, '#1e1930');
    bg.addColorStop(1, '#100d18');
    g.fillStyle = bg; g.fillRect(0, 0, 640, 380);
    g.fillStyle = '#e8def8'; g.font = '700 28px -apple-system, sans-serif'; g.textAlign = 'center';
    g.fillText('IsoBox Studio', 320, 178);
    g.fillStyle = '#b4a5dc'; g.font = '500 14px -apple-system, sans-serif';
    g.fillText('Godot 4.8 WebGL2 · Press Power on PC case', 320, 212);
    window.updateMonitorFrame(c.toDataURL('image/jpeg', 0.9));
  }

  let standbyTries = 0;
  const standbyTimer = setInterval(() => {
    standbyTries++;
    if (window.godotUpdateFrame && !state.qemuConnected) {
      drawStandbyMonitor();
      clearInterval(standbyTimer);
    } else if (standbyTries > 60) clearInterval(standbyTimer);
  }, 250);

  bindUi();
  updateProgressPill();
  if (bridge && bridge.getRealVmStateJson) window.refreshRealVmState(bridge.getRealVmStateJson());
})();
