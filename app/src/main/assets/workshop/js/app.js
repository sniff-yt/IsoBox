// IsoBox Workbench Controller — Material 3 Expressive PC Builder + Real QEMU Wiring
(function () {
  const AUD = window.WORKSHOP_AUDIO;
  const RH = window.REAL_HARDWARE;
  const $ = (id) => document.getElementById(id);

  const PARTS = [
    { key: 'cpu', name: 'Processor (CPU)', spec: 'Socket mount · brushed nickel IHS', required: true, sound: 'cpu' },
    { key: 'cooler', name: 'CPU Tower Cooler', spec: 'Fin stack + 120 mm PWM fan', required: true, sound: 'cooler' },
    { key: 'ram', name: 'Memory (2× DIMM)', spec: 'Dual-channel anodized DDR5', required: true, sound: 'ram' },
    { key: 'nvme', name: 'NVMe M.2 SSD', spec: 'PCIe Gen4 graphite heatsink', required: false, sound: 'ram' },
    { key: 'sata', name: '2.5" SATA SSD', spec: 'Secondary solid-state bay', required: false, sound: 'ram' },
    { key: 'gpu', name: 'Graphics Card (GPU)', spec: 'Dual-fan anodized shroud', required: false, sound: 'pcie' },
    { key: 'fans', name: 'Chassis Fans (×2)', spec: 'Rear + top 120 mm exhaust', required: false, sound: 'cooler' },
    { key: 'psu', name: 'Modular PSU', spec: 'ATX shroud supply unit', required: true, sound: 'pcie' },
    { key: 'cables', name: 'Braided Power Cables', spec: '24-pin ATX · 8-pin EPS · PCIe', required: true, sound: 'cable' },
  ];

  const state = {
    poweredOn: false,
    sidePanelOpen: false,
    activeCam: 'desk',
    drawerTab: 'parts',
    mouseLock: false,
    postError: null,
    parts: PARTS.reduce((acc, p) => { acc[p.key] = true; return acc; }, {}),
    hw: RH.loadInitialRealState(),
  };

  let scene3d = null;

  function reportStage(stage) {
    if (window.IsoBoxWorkshopBridge && window.IsoBoxWorkshopBridge.reportStage) {
      window.IsoBoxWorkshopBridge.reportStage(stage);
    }
  }

  function setHint(text) {
    const h = $('hint-line');
    if (h) h.textContent = text;
  }

  function bridgeCall(fn, ...args) {
    const b = window.IsoBoxWorkshopBridge;
    if (b && typeof b[fn] === 'function') {
      return b[fn](...args);
    }
    return undefined;
  }

  function builtCount() {
    return PARTS.filter((p) => state.parts[p.key]).length;
  }

  function updateBuildPill() {
    const pill = $('build-pill');
    if (pill) pill.textContent = `${builtCount()} / ${PARTS.length} Built`;
  }

  function checkPostError() {
    if (!state.parts.psu) return 'No Power — PSU is not installed';
    if (!state.parts.cables) return 'No Power — ATX power cables disconnected';
    if (!state.parts.cpu) return 'POST Code 00 — CPU not detected';
    if (!state.parts.ram) return 'POST Code 53 — No RAM detected';
    if (!state.parts.cooler) return 'Thermal Alert — CPU cooler missing';
    return null;
  }

  function syncHardwareToHost() {
    bridgeCall('applyHardwareJson', JSON.stringify({
      ramMb: state.hw.ramMb,
      cpuCores: state.hw.cpuCores,
      cpuModel: state.hw.cpuModel,
      vgaAdapter: state.hw.vgaAdapter,
      audioAdapter: state.hw.audioAdapter,
      networkAdapter: state.hw.networkAdapter,
      storageBus: state.hw.storageBus,
      enableModem: state.hw.enableModem,
      enableAudio: state.hw.audioAdapter !== 'NONE',
    }));
  }

  function onPhysicalPowerButton() {
    AUD.playPowerButton(!state.poweredOn);
    if (scene3d) scene3d.triggerPowerAnim();

    if (!state.poweredOn) {
      const err = checkPostError();
      state.postError = err;
      state.poweredOn = true;
      if (err) {
        AUD.playPostBeep('ERROR');
        AUD.setFanLevel(0.18);
        setHint(err);
      } else {
        AUD.setFanLevel(0.42);
        AUD.playPostBeep('OK');
        setHint('Booting ' + (state.hw.vmName || 'VM') + ' — tap Monitor + Mouse to interact.');
        bridgeCall('onPhysicalPower', true, JSON.stringify({
          ramMb: state.hw.ramMb,
          cpuCores: state.hw.cpuCores,
          cpuModel: state.hw.cpuModel,
          vgaAdapter: state.hw.vgaAdapter,
          audioAdapter: state.hw.audioAdapter,
          networkAdapter: state.hw.networkAdapter,
          storageBus: state.hw.storageBus,
          enableModem: state.hw.enableModem,
          enableAudio: state.hw.audioAdapter !== 'NONE',
        }));
      }
    } else {
      state.poweredOn = false;
      state.postError = null;
      AUD.setFanLevel(0.0);
      setHint('Powered off. Press the physical power button on top of the PC case to boot.');
      bridgeCall('onPhysicalPower', false, '{}');
    }
    if (scene3d) scene3d.sync(state);
    if (!$('hw-drawer').classList.contains('hidden')) renderDrawer();
  }

  function onPhysicalResetButton() {
    AUD.playResetButton();
    if (scene3d) scene3d.triggerResetAnim();
    if (!state.poweredOn) {
      setHint('System is off — press Power first.');
      return;
    }
    const err = checkPostError();
    state.postError = err;
    AUD.playPostBeep(err ? 'ERROR' : 'OK');
    if (err) setHint(err);
    else {
      setHint('Restarting ' + (state.hw.vmName || 'VM') + '…');
      bridgeCall('onPhysicalReset');
    }
    if (scene3d) scene3d.sync(state);
  }

  function setMouseLock(enabled) {
    state.mouseLock = Boolean(enabled);
    if (scene3d && scene3d.setMouseLock) scene3d.setMouseLock(state.mouseLock);
    const ml = $('btn-mouse-lock');
    if (ml) {
      ml.classList.toggle('active', state.mouseLock);
      ml.textContent = state.mouseLock ? 'Orbit' : 'Mouse';
    }
    if (state.mouseLock) {
      setHint('Mouse active on monitor — tap, double-tap, or hold for right-click.');
    }
  }

  function setCamera(name) {
    state.activeCam = name;
    document.querySelectorAll('.cam-btn[id^="cam-"]').forEach((b) => b.classList.remove('active'));
    const active = $('cam-' + name);
    if (active) active.classList.add('active');
    if (scene3d) scene3d.focusPreset(name);
    const onScreen = name === 'screen';
    const fc = $('btn-full-console');
    if (fc) fc.classList.toggle('hidden', !onScreen);
    const ml = $('btn-mouse-lock');
    if (ml) ml.classList.toggle('hidden', !onScreen);
    if (!onScreen && state.mouseLock) setMouseLock(false);
    else if (onScreen && scene3d && scene3d.hasLiveQemuFrame) setMouseLock(true);
  }

  function renderDrawer() {
    $('tab-parts').classList.toggle('active', state.drawerTab === 'parts');
    $('tab-hw').classList.toggle('active', state.drawerTab === 'hw');
    if (state.drawerTab === 'parts') renderPartsTab();
    else renderHardwareTab();
  }

  function renderPartsTab() {
    const body = $('hw-body');
    if (!body) return;
    const count = builtCount();
    const pct = Math.round((count / PARTS.length) * 100);
    const postErr = checkPostError();
    const temp = state.poweredOn && !postErr ? (state.parts.cooler ? 42 + (state.hw.cpuCores || 2) * 2 : 96) : 26;
    const rpm = state.poweredOn && !postErr ? (state.parts.fans ? 1180 : 840) : 0;

    body.innerHTML = `
      <div class="meter-card">
        <div class="meter-top">
          <span>Assembly Progress</span>
          <span>${count} / ${PARTS.length} (${pct}%)</span>
        </div>
        <div class="meter-track"><div class="meter-fill" style="width:${pct}%"></div></div>
        <div style="font-size:11px;font-weight:500;">${postErr ? '⚠ ' + postErr : '✓ All critical parts seated — ready for boot.'}</div>
      </div>

      <div class="telemetry-grid">
        <div class="tel-tile"><div class="tel-k">CPU Temp</div><div class="tel-v">${temp} °C</div></div>
        <div class="tel-tile"><div class="tel-k">Fan RPM</div><div class="tel-v">${rpm} RPM</div></div>
      </div>

      <div class="part-list">
        ${PARTS.map((p) => {
          const on = Boolean(state.parts[p.key]);
          const cls = on ? '' : (p.required ? 'req' : 'off');
          const lbl = on ? 'Installed' : (p.required ? 'Required' : 'Removed');
          return `
            <div class="part-row" data-part="${p.key}">
              <div class="part-info">
                <span class="part-name">${p.name}</span>
                <span class="part-spec">${p.spec}</span>
              </div>
              <span class="part-badge ${cls}">${lbl}</span>
            </div>`;
        }).join('')}
      </div>

      <div class="hw-note">
        Tap any component above to physically remove or snap it back inside the PC case.
        Try powering on with RAM or CPU removed to trigger real POST diagnostics.
      </div>
    `;

    body.querySelectorAll('.part-row').forEach((row) => {
      row.onclick = () => {
        const key = row.dataset.part;
        const meta = PARTS.find((p) => p.key === key);
        state.sidePanelOpen = true;
        state.parts[key] = !state.parts[key];
        AUD.playInstall(meta ? meta.sound : 'ram');
        if (scene3d) {
          if (state.parts[key]) scene3d.triggerPartSnap(key);
          state.postError = state.poweredOn ? checkPostError() : null;
          scene3d.sync(state);
        }
        setCamera('case');
        updateBuildPill();
        setHint(`${meta ? meta.name : key} ${state.parts[key] ? 'installed' : 'removed'}.`);
        renderPartsTab();
      };
    });
  }

  function renderHardwareTab() {
    const body = $('hw-body');
    if (!body) return;
    const hw = state.hw;
    const optHtml = (list, cur) =>
      list.map((o) => `<option value="${o.id}" ${o.id === cur ? 'selected' : ''}>${o.label}</option>`).join('');

    body.innerHTML = `
      <div class="hw-note">
        <strong>${hw.deviceModel}</strong> · ${hw.hostCores} cores · ${(hw.hostTotalRamMb / 1024).toFixed(1)} GB RAM<br/>
        <span class="hw-status"><span class="dot ${hw.hasKvm ? 'ok' : 'warn'}"></span>${hw.hasKvm ? 'KVM hardware accel' : 'Multi-thread TCG (non-root)'}</span><br/>
        <span class="hw-status"><span class="dot ${hw.hasVirgl ? 'ok' : 'warn'}"></span>${hw.hasVirgl ? 'VirGL 3D active' : 'No host /dev/dri GPU'}</span>
      </div>

      <div class="hw-group">
        <label class="hw-label"><span>CPU Model</span></label>
        <select class="hw-select" id="hw-cpu">${optHtml(hw.cpuOptions, hw.cpuModel)}</select>
      </div>

      <div class="hw-group">
        <label class="hw-label"><span>CPU Cores</span><span class="hw-val" id="hw-cores-v">${hw.cpuCores}</span></label>
        <input class="hw-range" type="range" id="hw-cores" min="1" max="${Math.max(1, hw.hostCores)}" step="1" value="${hw.cpuCores}" />
      </div>

      <div class="hw-group">
        <label class="hw-label"><span>Memory (RAM)</span><span class="hw-val" id="hw-ram-v">${hw.ramMb} MB</span></label>
        <input class="hw-range" type="range" id="hw-ram" min="64" max="${Math.max(512, hw.hostMaxRamMb)}" step="64" value="${Math.min(hw.ramMb, hw.hostMaxRamMb)}" />
      </div>

      <div class="hw-group">
        <label class="hw-label"><span>Graphics Adapter</span></label>
        <select class="hw-select" id="hw-vga">${optHtml(hw.vgaOptions, hw.vgaAdapter)}</select>
      </div>

      <div class="hw-group">
        <label class="hw-label"><span>Audio Card (48 kHz)</span></label>
        <select class="hw-select" id="hw-audio">${optHtml(hw.audioOptions, hw.audioAdapter)}</select>
      </div>

      <div class="hw-group">
        <label class="hw-label"><span>Network Adapter</span></label>
        <select class="hw-select" id="hw-net">${optHtml(hw.netOptions, hw.networkAdapter)}</select>
      </div>

      <div class="hw-group">
        <label class="hw-label"><span>Storage Bus</span></label>
        <select class="hw-select" id="hw-bus">${optHtml(hw.storageOptions, hw.storageBus)}</select>
      </div>

      <div class="hw-row">
        <span>Virtual 56K Modem (COM1)</span>
        <input type="checkbox" id="hw-modem" ${hw.enableModem ? 'checked' : ''} />
      </div>

      <div class="hw-note">
        Boot media: <strong>${hw.isoName || 'None'}</strong><br/>
        Disk: <strong>${hw.diskName || 'None'}</strong><br/>
        Changes apply next time you press the physical power button.
      </div>
    `;

    const bindSel = (id, key) => {
      const el = $(id);
      if (el) el.onchange = () => {
        AUD.playInstall(key === 'vgaAdapter' ? 'pcie' : 'ram');
        state.hw[key] = el.value;
        syncHardwareToHost();
        if (scene3d) scene3d.sync(state);
      };
    };
    bindSel('hw-cpu', 'cpuModel');
    bindSel('hw-vga', 'vgaAdapter');
    bindSel('hw-audio', 'audioAdapter');
    bindSel('hw-net', 'networkAdapter');
    bindSel('hw-bus', 'storageBus');

    $('hw-cores').oninput = (e) => {
      state.hw.cpuCores = parseInt(e.target.value, 10) || 1;
      $('hw-cores-v').textContent = state.hw.cpuCores;
      syncHardwareToHost();
      if (scene3d) scene3d.sync(state);
    };
    $('hw-ram').oninput = (e) => {
      state.hw.ramMb = parseInt(e.target.value, 10) || 512;
      $('hw-ram-v').textContent = state.hw.ramMb + ' MB';
      syncHardwareToHost();
      if (scene3d) scene3d.sync(state);
    };
    $('hw-modem').onchange = (e) => {
      AUD.playInstall('cable');
      state.hw.enableModem = Boolean(e.target.checked);
      syncHardwareToHost();
    };
  }

  function openBiosModal() {
    AUD.playMonitorClick();
    const hw = state.hw;
    const postErr = checkPostError();
    $('bios-body').innerHTML = [
      ['POST Status', postErr ? 'ERROR: ' + postErr : 'PASS (0x00)'],
      ['Assembly', `${builtCount()} / ${PARTS.length} components seated`],
      ['VM Name', hw.vmName],
      ['Preset', hw.preset],
      ['Boot Media', hw.isoName || 'None'],
      ['CPU', `${hw.cpuModel} · ${hw.cpuCores} core(s)`],
      ['Memory', `${hw.ramMb} MB (host max ${hw.hostMaxRamMb} MB)`],
      ['Graphics', hw.vgaAdapter],
      ['Audio', `${hw.audioAdapter} · 48 kHz low-latency`],
      ['Network', hw.networkAdapter],
      ['Storage Bus', hw.storageBus],
      ['56K Modem', hw.enableModem ? 'Enabled (COM1)' : 'Disabled'],
      ['Acceleration', hw.hasKvm ? 'KVM (/dev/kvm)' : 'Multi-thread TCG'],
      ['Host Device', hw.deviceModel],
    ].map(([k, v]) => `<div class="kv"><span>${k}</span><span>${v}</span></div>`).join('');
    $('bios-modal').classList.remove('hidden');
  }

  function toggleKeyboardBar(forceOpen) {
    const kb = $('kb-bar');
    if (!kb) return;
    const open = forceOpen !== undefined ? forceOpen : kb.classList.contains('hidden');
    kb.classList.toggle('hidden', !open);
    if (open) {
      setCamera('screen');
      setTimeout(() => { const inp = $('kb-input'); if (inp) inp.focus(); }, 180);
    }
  }

  window.updateMonitorFrame = function (dataUrl) {
    if (scene3d && scene3d.updateMonitorFrame) scene3d.updateMonitorFrame(dataUrl);
  };

  window.setQemuConnected = function (connected) {
    state.poweredOn = Boolean(connected) ? true : state.poweredOn;
    if (connected) state.postError = null;
    if (scene3d && scene3d.setQemuConnected) scene3d.setQemuConnected(connected);
    if (connected) {
      AUD.setFanLevel(0.45);
      if (scene3d) scene3d.sync(state);
      setHint('Running live — tap Mouse to control the cursor directly on the screen.');
    }
  };

  window.refreshRealVmState = function (jsonStr) {
    try {
      const parsed = JSON.parse(jsonStr);
      state.hw = Object.assign({}, state.hw, parsed);
      $('vm-name-label').textContent = state.hw.vmName || '';
      if (!$('hw-drawer').classList.contains('hidden')) renderDrawer();
      if (scene3d) scene3d.sync(state);
    } catch (e) {}
  };

  function init() {
    reportStage('domReady');
    $('vm-name-label').textContent = state.hw.vmName || '';
    updateBuildPill();

    $('btn-exit').onclick = () => bridgeCall('closeWorkshop');
    $('btn-rotate').onclick = () => bridgeCall('toggleLandscape');
    $('btn-build').onclick = () => {
      AUD.playMonitorClick();
      const d = $('hw-drawer');
      d.classList.toggle('hidden');
      if (!d.classList.contains('hidden')) renderDrawer();
    };
    $('btn-hw-close').onclick = () => $('hw-drawer').classList.add('hidden');
    $('tab-parts').onclick = () => { state.drawerTab = 'parts'; renderDrawer(); };
    $('tab-hw').onclick = () => { state.drawerTab = 'hw'; renderDrawer(); };
    $('btn-bios').onclick = openBiosModal;
    $('btn-bios-close').onclick = () => $('bios-modal').classList.add('hidden');
    $('btn-sound').onclick = () => {
      const muted = AUD.toggleMute();
      const on = $('icon-sound-on');
      const off = $('icon-sound-off');
      if (on) on.classList.toggle('hidden', muted);
      if (off) off.classList.toggle('hidden', !muted);
      if (!muted) AUD.playMonitorClick();
    };

    $('cam-desk').onclick = () => setCamera('desk');
    $('cam-case').onclick = () => setCamera('case');
    $('cam-screen').onclick = () => setCamera('screen');
    $('cam-rear').onclick = () => setCamera('rear');
    $('btn-mouse-lock').onclick = () => {
      AUD.playMonitorClick();
      setMouseLock(!state.mouseLock);
    };
    $('btn-full-console').onclick = () => {
      AUD.playMouseClick(false);
      bridgeCall('openFullConsole');
    };

    document.querySelectorAll('.kb-chip[data-ks]').forEach((btn) => {
      btn.onclick = () => {
        AUD.playKeyClack();
        if (scene3d) scene3d.triggerKeyAnim();
        bridgeCall('sendKeyTap', parseInt(btn.dataset.ks, 10));
      };
    });
    $('kb-bios').onclick = () => { AUD.playKeyClack(); bridgeCall('sendBiosHotkeys'); };
    $('kb-cad').onclick = () => { AUD.playKeyClack(); bridgeCall('sendCtrlAltDel'); };
    $('kb-close').onclick = () => toggleKeyboardBar(false);
    $('kb-form').onsubmit = (e) => {
      e.preventDefault();
      const inp = $('kb-input');
      const val = inp.value;
      AUD.playKeyClack();
      if (scene3d) scene3d.triggerKeyAnim();
      bridgeCall('sendTextToVm', val + '\n');
      inp.value = '';
    };
    $('kb-input').addEventListener('keydown', () => {
      AUD.playKeyClack();
      if (scene3d) scene3d.triggerKeyAnim();
    });

    setTimeout(() => {
      reportStage('webglStarting');
      try {
        scene3d = new window.WorkbenchScene3D($('scene-canvas'), () => state, {
          onMonitorMouseMove: (nx, ny) => {
            const now = Date.now();
            if (!window._lastMoveTs || now - window._lastMoveTs > 35) {
              window._lastMoveTs = now;
              bridgeCall('sendMouseMove', nx, ny);
            }
          },
          onMonitorClick: (nx, ny) => {
            AUD.playMouseClick(false);
            bridgeCall('sendMouseClick', nx, ny);
          },
          onMonitorDoubleClick: (nx, ny) => {
            AUD.playMouseClick(false);
            setTimeout(() => AUD.playMouseClick(false), 75);
            bridgeCall('sendMouseDoubleClick', nx, ny);
          },
          onMonitorRightClick: (nx, ny) => {
            AUD.playMouseClick(true);
            bridgeCall('sendMouseRightClick', nx, ny);
          },
          onPick: (pick) => {
            if (!pick) return;
            if (pick.id === 'power') onPhysicalPowerButton();
            else if (pick.id === 'reset') onPhysicalResetButton();
            else if (pick.id === 'panel') {
              state.sidePanelOpen = !state.sidePanelOpen;
              AUD.playGlassPanel(state.sidePanelOpen);
              setHint(state.sidePanelOpen ? 'Side panel removed — open Build to swap parts.' : 'Side panel closed.');
            } else if (pick.id === 'keyboard') {
              AUD.playKeyClack();
              scene3d.triggerKeyAnim();
              toggleKeyboardBar(true);
            } else if (pick.id === 'mouse') {
              AUD.playMouseClick(false);
              scene3d.triggerMouseAnim();
              setCamera('screen');
              setMouseLock(true);
            } else if (pick.id === 'monitor') {
              AUD.playMonitorClick();
              setCamera('screen');
              setMouseLock(Boolean(scene3d.hasLiveQemuFrame));
              if (!scene3d.hasLiveQemuFrame) {
                setHint('Tap "Mouse" to interact or press Power on the PC case to boot.');
              }
            } else if (pick.id === 'router') {
              AUD.playInstall('cable');
              state.drawerTab = 'hw';
              $('hw-drawer').classList.remove('hidden');
              renderDrawer();
            }
          },
          onError: (msg) => bridgeCall('reportError', msg),
        });
        reportStage('webglReady');
        bridgeCall('reportReady');
      } catch (err) {
        const msg = err && err.message ? err.message : String(err);
        setHint('3D unavailable: ' + msg);
        bridgeCall('reportError', msg);
      }
    }, 60);
  }

  window.addEventListener('DOMContentLoaded', init);
})();
