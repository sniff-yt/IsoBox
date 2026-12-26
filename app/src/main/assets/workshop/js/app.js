// IsoBox Workbench Controller
// Wires physical 3D desk controls (Power button, Reset button, Side panel, Keyboard, Mouse, Monitor)
// + realistic Web Audio foley + real IsoBox VM/host hardware directly to QEMU.
(function () {
  const AUD = window.WORKSHOP_AUDIO;
  const RH = window.REAL_HARDWARE;
  const $ = (id) => document.getElementById(id);

  const state = {
    poweredOn: false,
    sidePanelOpen: false,
    activeCam: 'desk',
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
    state.poweredOn = !state.poweredOn;

    if (state.poweredOn) {
      AUD.setFanLevel(0.42);
      AUD.playPostBeep('OK');
      setHint('Booting ' + (state.hw.vmName || 'VM') + ' — tap the keyboard or monitor to use.');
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
    } else {
      AUD.setFanLevel(0.0);
      setHint('Powered off. Press the power button on top of the PC case to boot.');
      bridgeCall('onPhysicalPower', false, '{}');
    }
    if (scene3d) scene3d.sync(state);
  }

  function onPhysicalResetButton() {
    AUD.playResetButton();
    if (scene3d) scene3d.triggerResetAnim();
    if (!state.poweredOn) {
      setHint('System is off — press Power first.');
      return;
    }
    AUD.playPostBeep('OK');
    setHint('Restarting ' + (state.hw.vmName || 'VM') + '…');
    bridgeCall('onPhysicalReset');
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

  function renderHardwareDrawer() {
    const body = $('hw-body');
    if (!body) return;
    const hw = state.hw;
    const optHtml = (list, cur) =>
      list.map((o) => `<option value="${o.id}" ${o.id === cur ? 'selected' : ''}>${o.label}</option>`).join('');

    body.innerHTML = `
      <div class="hw-note">
        Real host &amp; VM hardware from IsoBox.<br/>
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
        <label class="hw-label"><span>Audio Card</span></label>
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
        <input class="hw-toggle" type="checkbox" id="hw-modem" ${hw.enableModem ? 'checked' : ''} />
      </div>

      <div class="hw-note">
        Boot media: <strong>${hw.isoName || 'None'}</strong><br/>
        Disk: <strong>${hw.diskName || 'None'}</strong><br/>
        Changes apply the next time you press the PC power button.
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
    $('bios-body').innerHTML = [
      ['VM Name', hw.vmName],
      ['Preset', hw.preset],
      ['Boot Media', hw.isoName || 'None'],
      ['CPU', `${hw.cpuModel} · ${hw.cpuCores} core(s)`],
      ['Memory', `${hw.ramMb} MB (host max ${hw.hostMaxRamMb} MB)`],
      ['Graphics', hw.vgaAdapter],
      ['Audio', hw.audioAdapter],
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

  // Called by Android host to push live QEMU frames onto the 3D monitor
  window.updateMonitorFrame = function (dataUrl) {
    if (scene3d && scene3d.updateMonitorFrame) scene3d.updateMonitorFrame(dataUrl);
  };

  window.setQemuConnected = function (connected) {
    state.poweredOn = Boolean(connected) ? true : state.poweredOn;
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
      if (!$('hw-drawer').classList.contains('hidden')) renderHardwareDrawer();
      if (scene3d) scene3d.sync(state);
    } catch (e) {}
  };

  function init() {
    reportStage('domReady');
    $('vm-name-label').textContent = state.hw.vmName || '';

    // Minimal top bar controls
    $('btn-exit').onclick = () => bridgeCall('closeWorkshop');
    $('btn-rotate').onclick = () => bridgeCall('toggleLandscape');
    $('btn-hardware').onclick = () => {
      AUD.playMonitorClick();
      const d = $('hw-drawer');
      d.classList.toggle('hidden');
      if (!d.classList.contains('hidden')) renderHardwareDrawer();
    };
    $('btn-hw-close').onclick = () => $('hw-drawer').classList.add('hidden');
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

    // Camera strip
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

    // Interactive desk keyboard bar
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

    // Defer WebGL init slightly so minimal chrome paints instantly on Android WebView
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
              setHint(state.sidePanelOpen ? 'Side panel removed.' : 'Side panel closed.');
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
              $('hw-drawer').classList.remove('hidden');
              renderHardwareDrawer();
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
