// Core simulation engine: compatibility checker, assembly rules, POST/BIOS, networking, telemetry, benchmark & persistence
(function () {
  const CAT = window.WORKSHOP_CATALOG;
  const byId = Object.fromEntries(CAT.parts.map((p) => [p.id, p]));

  function defaultState() {
    return {
      mode: 'guided', // free | guided | troubleshoot | repair | network | benchmark | challenge
      sidePanelOpen: true,
      backPanelOpen: false,
      socketLeverOpen: false,
      cpuAligned: true,
      cablesManaged: false,
      thermalView: false,
      esdStrapOn: true,
      activeTool: null,
      poweredOn: false,
      selectedPartId: 'mb_z790_atx',
      selectedCategory: 'all',
      bottomView: 'tray', // tray | console
      challengeIdx: 0,
      challengeTimeLeft: 300,
      activeFault: null,
      bios: {
        xmp: false,
        bootOrder: 'NVMe SSD > SATA SSD > HDD > USB',
        fanMode: 'Balanced',
        virtualization: true,
        dns: '1.1.1.1',
        dhcp: true,
        staticIp: '192.168.1.10',
      },
      installed: {
        motherboard: null,
        cpu: null,
        paste: null,
        cooler: null,
        radiator: null,
        ram1: null,
        ram2: null,
        nvme: null,
        sata_ssd: null,
        hdd: null,
        gpu: null,
        psu: null,
        fans: 'fan_pack',
        rgb_hub: null,
        pcie2: null,
        pcie3: null,
        cmos: 'cmos_bat',
      },
      network: {
        ont: true,
        modem: true,
        router: true,
        switch: true,
        ap: true,
        pc2: true,
        wifiEnabled: true,
      },
      cables: {
        c24pin: false,
        c8cpu: false,
        cgpu: false,
        csatadata: false,
        csatapwr: false,
        cfpanel: false,
        cusb3: false,
        caudio: false,
        cfan: true,
        crgb: false,
        cdp: false,
        cethpc: false,
        cfiber: true,
        cethwan: true,
        cethsw: true,
      },
      faults: {
        shortCircuit: false,
        dustLevel: 0.15,
        psuFault: false,
        wifiConnected: false,
      },
      post: {
        status: 'OFF', // OFF | OK | WARN | ERROR
        code: '--',
        beep: 'None',
        message: 'Press Power to run POST diagnostics.',
        leds: { cpu: 'off', dram: 'off', vga: 'off', boot: 'off' },
        issues: [],
      },
      telemetry: {
        cpuTemp: 28,
        gpuTemp: 27,
        fanRpm: 0,
        watts: 0,
        v12: 0,
        v5: 0,
        v33: 0,
        score: 0,
      },
      logs: [],
    };
  }

  function loadReferenceBuild(state) {
    state.sidePanelOpen = true;
    state.socketLeverOpen = false;
    state.cpuAligned = true;
    state.cablesManaged = true;
    state.faults.shortCircuit = false;
    state.faults.dustLevel = 0.08;
    state.faults.psuFault = false;
    state.installed = {
      motherboard: 'mb_z790_atx',
      cpu: 'cpu_i9_14900k',
      paste: 'paste_nth2',
      cooler: 'cool_aio360',
      radiator: null,
      ram1: 'ram_ddr5_32a',
      ram2: 'ram_ddr5_32b',
      nvme: 'ssd_nvme_2tb',
      sata_ssd: 'ssd_sata_1tb',
      hdd: null,
      gpu: 'gpu_rtx4070s',
      psu: 'psu_1000w',
      fans: 'fan_pack',
      rgb_hub: 'rgb_hub',
      pcie2: 'pcie_wifi',
      pcie3: null,
      cmos: 'cmos_bat',
    };
    Object.keys(state.cables).forEach((k) => { state.cables[k] = true; });
    state.cables.csatadata = true;
    state.cables.csatapwr = true;
  }

  function getPart(id) {
    return id ? byId[id] || null : null;
  }

  function estimateWattage(state) {
    const cpu = getPart(state.installed.cpu);
    const gpu = getPart(state.installed.gpu);
    const mb = getPart(state.installed.motherboard);
    if (!mb) return 0;
    let w = 65; // MB + RAM + fans + drives baseline
    if (cpu) w += cpu.tdpW || 95;
    if (gpu) w += gpu.tdpW || 150;
    if (state.installed.cooler === 'cool_aio360') w += 18;
    if (state.installed.radiator) w += 22;
    if (state.installed.rgb_hub) w += 10;
    return w;
  }

  function totalBuildPrice(state) {
    let sum = 0;
    Object.values(state.installed).forEach((id) => {
      const p = getPart(id);
      if (p && p.price) sum += p.price;
    });
    return sum;
  }

  function checkCompatibility(state) {
    const issues = [];
    const mb = getPart(state.installed.motherboard);
    const cpu = getPart(state.installed.cpu);
    const r1 = getPart(state.installed.ram1);
    const r2 = getPart(state.installed.ram2);
    const gpu = getPart(state.installed.gpu);
    const psu = getPart(state.installed.psu);
    const nvme = getPart(state.installed.nvme);
    const cooler = getPart(state.installed.cooler);

    if (cpu && mb && cpu.socket !== mb.socket) {
      issues.push({ level: 'err', msg: `Socket mismatch: ${cpu.name} (${cpu.socket}) does not fit ${mb.name} (${mb.socket}).` });
    }
    if (r1 && mb && r1.ramType !== mb.ramType) {
      issues.push({ level: 'err', msg: `RAM mismatch: ${r1.name} (${r1.ramType}) incompatible with ${mb.name} (${mb.ramType}).` });
    }
    if (r2 && mb && r2.ramType !== mb.ramType) {
      issues.push({ level: 'err', msg: `RAM mismatch: ${r2.name} (${r2.ramType}) incompatible with ${mb.name} (${mb.ramType}).` });
    }
    if (nvme && mb && mb.m2Slots === 0) {
      issues.push({ level: 'err', msg: `${mb.name} has 0 M.2 NVMe slots. Use a SATA SSD/HDD instead.` });
    }
    if (gpu && gpu.lengthMm > 360) {
      issues.push({ level: 'err', msg: `${gpu.name} exceeds 360mm case GPU clearance.` });
    }
    if (cooler && cooler.heightMm && cooler.heightMm > 170) {
      issues.push({ level: 'err', msg: `${cooler.name} exceeds 170mm cooler clearance.` });
    }
    const loadW = estimateWattage(state);
    if (psu && psu.wattage < loadW + 40) {
      issues.push({ level: 'warn', msg: `PSU headroom low: ${loadW}W est. draw on ${psu.wattage}W PSU (risk of benchmark crashes).` });
    }
    if (gpu && psu && gpu.powerConnector === '12VHPWR' && !psu.has12Vhpwr) {
      issues.push({ level: 'warn', msg: `${psu.name} lacks native 12VHPWR connector for ${gpu.name}.` });
    }
    if (mb && cpu && cooler && !state.installed.paste) {
      issues.push({ level: 'warn', msg: 'No thermal paste applied! CPU will overheat rapidly under load.' });
    }
    if (mb && cpu && !state.cpuAligned) {
      issues.push({ level: 'err', msg: 'CPU triangle indicator is misaligned in the socket!' });
    }
    if (state.faults.shortCircuit) {
      issues.push({ level: 'err', msg: 'Short circuit detected on motherboard standoff! Use Multimeter to clear.' });
    }
    if (state.faults.dustLevel > 0.6) {
      issues.push({ level: 'warn', msg: 'Heavy dust buildup blocking airflow. Use Compressed Air Duster.' });
    }
    if (!state.esdStrapOn) {
      issues.push({ level: 'warn', msg: 'Anti-static wrist strap not attached (ESD risk while handling parts).' });
    }
    return issues;
  }

  function evaluateNetwork(state) {
    const n = state.network;
    const c = state.cables;
    const hasWifiCard = Boolean(state.installed.pcie2 === 'pcie_wifi');
    const ontOk = n.ont;
    const modemLink = ontOk && n.modem && c.cfiber;
    const routerWan = modemLink && n.router && c.cethwan;
    const switchLink = routerWan && n.switch && c.cethsw;
    const pcWired = Boolean(state.installed.motherboard) && switchLink && c.cethpc;
    const pcWifi = Boolean(state.installed.motherboard) && hasWifiCard && routerWan && n.wifiEnabled;
    const lanOnly = Boolean(state.installed.motherboard) && n.switch && n.pc2 && c.cethpc;
    const internetOk = pcWired || pcWifi;
    const pcIp = (pcWired || pcWifi)
      ? (state.bios.dhcp ? '192.168.1.10' : state.bios.staticIp)
      : (lanOnly ? '169.254.44.12 (APIPA)' : 'Disconnected');
    return {
      ontOk,
      modemLink,
      routerWan,
      switchLink,
      pcWired,
      pcWifi,
      lanOnly,
      internetOk,
      gateway: routerWan ? '192.168.1.1' : 'Unreachable',
      dns: internetOk ? state.bios.dns : 'Failed',
      ip: pcIp,
      mode: pcWired ? 'Ethernet 1 Gbps' : (pcWifi ? 'Wi-Fi 6E (AX)' : (lanOnly ? 'LAN Only' : 'Offline')),
    };
  }

  function runPost(state) {
    const issues = checkCompatibility(state);
    const mb = getPart(state.installed.motherboard);
    const cpu = getPart(state.installed.cpu);
    const ram = getPart(state.installed.ram1) || getPart(state.installed.ram2);
    const gpu = getPart(state.installed.gpu);
    const psu = getPart(state.installed.psu);
    const hasStorage = Boolean(state.installed.nvme || (state.installed.sata_ssd && state.cables.csatadata && state.cables.csatapwr) || (state.installed.hdd && state.cables.csatadata && state.cables.csatapwr));
    const leds = { cpu: 'off', dram: 'off', vga: 'off', boot: 'off' };

    if (!mb || !psu || !state.cables.c24pin) {
      return { status: 'ERROR', code: '--', beep: 'Silence', message: 'No power to motherboard (check PSU & 24-pin ATX cable).', leds, issues };
    }
    if (!state.cables.cfpanel) {
      return { status: 'ERROR', code: '--', beep: 'Silence', message: 'Front-panel PWR_SW header not connected (JFP1).', leds, issues };
    }
    if (state.faults.shortCircuit) {
      return { status: 'ERROR', code: 'SC', beep: 'PSU Click (Trip)', message: 'SHORT CIRCUIT protection tripped! Use Multimeter to inspect standoffs.', leds: { cpu: 'err', dram: 'err', vga: 'err', boot: 'err' }, issues };
    }
    if (state.faults.psuFault) {
      return { status: 'ERROR', code: 'P0', beep: 'Click / No Spin', message: 'PSU failed load test! Run PSU Tester and replace PSU.', leds, issues };
    }
    if (!cpu || !state.cpuAligned || !state.cables.c8cpu || (cpu.socket !== mb.socket)) {
      leds.cpu = 'err';
      return { status: 'ERROR', code: '00', beep: '5 Short Beeps', message: !state.cables.c8cpu ? 'Missing 8-pin EPS CPU power cable!' : (!cpu ? 'No CPU installed!' : 'CPU socket mismatch or misaligned!'), leds, issues };
    }
    leds.cpu = 'ok';

    if (!ram || ram.ramType !== mb.ramType) {
      leds.dram = 'warn';
      return { status: 'ERROR', code: '55', beep: '3 Long Beeps', message: !ram ? 'No RAM detected in DIMM slots (A2/B2)!' : `Incompatible RAM type (${ram.ramType} vs ${mb.ramType}).`, leds, issues };
    }
    leds.dram = 'ok';

    const needsGpuPower = gpu && gpu.powerConnector && gpu.powerConnector !== 'none';
    if (!gpu && !cpu.hasIgpu) {
      leds.vga = 'err';
      return { status: 'ERROR', code: 'd6', beep: '1 Long, 2 Short', message: 'No GPU installed and CPU has no integrated graphics!', leds, issues };
    }
    if (needsGpuPower && !state.cables.cgpu) {
      leds.vga = 'err';
      return { status: 'ERROR', code: 'd7', beep: '1 Long, 3 Short', message: `GPU power cable (${gpu.powerConnector}) disconnected — No Display!`, leds, issues };
    }
    if (!state.cables.cdp) {
      leds.vga = 'warn';
      leds.boot = 'ok';
      return { status: 'WARN', code: 'A0', beep: '1 Short (OK)', message: 'POST passed, but DisplayPort cable is unplugged (Monitor: No Signal).', leds, issues };
    }
    leds.vga = 'ok';

    const estW = estimateWattage(state);
    if (psu.wattage < estW) {
      return { status: 'ERROR', code: 'OP', beep: 'Sudden Shutoff', message: `PSU Over-Power! ${estW}W load exceeded ${psu.wattage}W PSU capacity.`, leds, issues };
    }

    if (!state.installed.cooler) {
      return { status: 'ERROR', code: 'OH', beep: 'Continuous Siren', message: 'CRITICAL: No CPU cooler mounted! Instant thermal shutdown (105°C).', leds: { cpu: 'err', dram: 'ok', vga: 'ok', boot: 'off' }, issues };
    }

    if (!state.installed.cmos) {
      leds.boot = 'warn';
      return { status: 'WARN', code: 'C1', beep: '2 Short Beeps', message: 'CMOS Checksum Bad (CR2032 battery missing). Press F1 to enter BIOS.', leds, issues };
    }

    if (!hasStorage) {
      leds.boot = 'warn';
      return { status: 'WARN', code: '99', beep: '1 Short Beep', message: 'No bootable storage device detected (install NVMe or connect SATA cables).', leds, issues };
    }
    leds.boot = 'ok';

    if (!state.installed.paste) {
      return { status: 'WARN', code: 'TH', beep: '1 Short + Thermal Warn', message: 'Booted to BIOS, but CPU is overheating (96°C) — apply Thermal Paste!', leds, issues };
    }

    return { status: 'OK', code: 'AA', beep: '1 Short (Healthy)', message: 'POST passed! All devices detected — ready for BIOS / OS boot.', leds, issues };
  }

  function updateTelemetry(state) {
    if (!state.poweredOn || state.post.status === 'ERROR') {
      state.telemetry = {
        cpuTemp: Math.round(26 + state.faults.dustLevel * 4),
        gpuTemp: Math.round(25 + state.faults.dustLevel * 3),
        fanRpm: state.post.status === 'ERROR' && state.post.code !== '--' && state.post.code !== 'SC' ? 950 : 0,
        watts: state.post.status === 'ERROR' && state.post.code !== '--' ? 35 : 0,
        v12: state.post.status === 'ERROR' && state.post.code !== '--' ? 11.98 : 0,
        v5: state.post.status === 'ERROR' && state.post.code !== '--' ? 5.01 : 0,
        v33: state.post.status === 'ERROR' && state.post.code !== '--' ? 3.31 : 0,
        score: 0,
      };
      return;
    }
    const cpu = getPart(state.installed.cpu);
    const gpu = getPart(state.installed.gpu);
    const cooler = getPart(state.installed.cooler);
    const ramGb = (getPart(state.installed.ram1)?.capacityGb || 0) + (getPart(state.installed.ram2)?.capacityGb || 0);
    const pastePenalty = state.installed.paste ? 0 : 42;
    const dustPenalty = state.faults.dustLevel * 18;
    const cablePenalty = state.cablesManaged ? 0 : 6;
    const coolerFactor = cooler ? (cooler.coolerType === 'aio' ? 0.72 : (cooler.maxTdpW >= 250 ? 0.85 : 1.0)) : 1.6;
    const baseCpu = 30 + ((cpu?.tdpW || 65) * 0.17 * coolerFactor) + pastePenalty + dustPenalty + cablePenalty;
    const baseGpu = 31 + ((gpu?.tdpW || 60) * 0.11) + dustPenalty * 0.7 + cablePenalty * 0.8;
    const xmpBoost = state.bios.xmp ? 1.06 : 1.0;
    const nvmeBoost = state.installed.nvme ? 1.08 : 1.0;
    const rawScore = (((cpu?.score || 20) * 0.48) + ((gpu?.score || 12) * 0.52)) * xmpBoost * nvmeBoost * (ramGb >= 32 ? 1.05 : 0.96);

    state.telemetry = {
      cpuTemp: Math.min(104, Math.round(baseCpu + (Math.random() * 2 - 1))),
      gpuTemp: Math.min(95, Math.round(baseGpu + (Math.random() * 2 - 1))),
      fanRpm: state.bios.fanMode === 'Silent' ? 880 : (state.bios.fanMode === 'Turbo' ? 2150 : 1380),
      watts: Math.round(estimateWattage(state) * (0.45 + (state.mode === 'benchmark' ? 0.48 : 0.12))),
      v12: Number((12.02 - (estimateWattage(state) / 3000) + Math.random() * 0.04).toFixed(2)),
      v5: Number((5.01 + Math.random() * 0.02).toFixed(2)),
      v33: Number((3.31 + Math.random() * 0.02).toFixed(2)),
      score: Math.round(rawScore),
    };
  }

  function guidedProgress(state) {
    const checks = {
      panel_open: state.sidePanelOpen,
      motherboard: Boolean(state.installed.motherboard),
      cpu: Boolean(state.installed.cpu) && state.cpuAligned,
      paste: Boolean(state.installed.paste),
      cooler: Boolean(state.installed.cooler),
      ram: Boolean(state.installed.ram1 || state.installed.ram2),
      storage: Boolean(state.installed.nvme || state.installed.sata_ssd || state.installed.hdd),
      gpu: Boolean(state.installed.gpu),
      psu: Boolean(state.installed.psu),
      cables_core: state.cables.c24pin && state.cables.c8cpu && state.cables.cfpanel && (state.cables.cgpu || getPart(state.installed.gpu)?.powerConnector === 'none'),
      cable_manage: state.cablesManaged,
      network: evaluateNetwork(state).internetOk,
      boot: state.poweredOn && state.post.status === 'OK',
    };
    const doneCount = Object.values(checks).filter(Boolean).length;
    return { checks, doneCount, total: CAT.guidedSteps.length, pct: Math.round((doneCount / CAT.guidedSteps.length) * 100) };
  }

  function runPing(state, host) {
    const net = evaluateNetwork(state);
    const h = (host || '8.8.8.8').trim();
    if (!state.installed.motherboard) return [`Ping failed: No PC motherboard installed.`];
    if (h === '127.0.0.1' || h === 'localhost') return [`Pinging ${h} with 32 bytes: Reply <1ms TTL=128`];
    if (h === '192.168.1.22') {
      return net.lanOnly || net.pcWired || net.pcWifi
        ? [`Pinging 192.168.1.22: Reply time=1ms TTL=64`, `Pinging 192.168.1.22: Reply time=<1ms TTL=64`, `Packets: Sent=2, Received=2, Lost=0 (0%)`]
        : [`Request timed out. Check Switch & PC Ethernet/Wi-Fi connection.`];
    }
    if (h === '192.168.1.1') {
      return net.routerWan || (net.switchLink && state.cables.cethsw)
        ? [`Pinging 192.168.1.1 (Gateway): Reply time=2ms TTL=64`, `Packets: Sent=1, Received=1, Lost=0`]
        : [`Destination host unreachable (Gateway 192.168.1.1). Check Router & LAN cables.`];
    }
    if (!net.internetOk) {
      const reason = !state.cables.cfiber ? 'Fiber ONT -> Modem link down'
        : !state.cables.cethwan ? 'Modem -> Router WAN cable unplugged'
        : !state.cables.cethsw ? 'Router -> Switch uplink unplugged'
        : 'PC Ethernet / Wi-Fi not connected';
      return [`Ping ${h} failed: ${reason}.`, `Use Networking view to diagnose the broken hop.`];
    }
    return [
      `Resolving ${h} via DNS ${net.dns}... OK`,
      `Reply from ${h}: bytes=32 time=${11 + Math.floor(Math.random() * 6)}ms TTL=57`,
      `Reply from ${h}: bytes=32 time=${10 + Math.floor(Math.random() * 5)}ms TTL=57`,
      `Connection healthy (${net.mode} · IP ${net.ip})`,
    ];
  }

  window.WORKSHOP_ENGINE = {
    defaultState,
    loadReferenceBuild,
    getPart,
    estimateWattage,
    totalBuildPrice,
    checkCompatibility,
    evaluateNetwork,
    runPost,
    updateTelemetry,
    guidedProgress,
    runPing,
  };
})();
