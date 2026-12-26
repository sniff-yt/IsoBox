// High-resolution procedural PBR CanvasTexture studio for realistic PC hardware surfaces
// Generates real albedo, bump, roughness, PCB silkscreen, brushed metal, honeycomb mesh,
// walnut/slate desk, stitched ESD mat, braided cables, rear I/O shield, network gear & live screens.
(function () {
  const cache = new Map();

  function mkCanvas(w, h) {
    const c = document.createElement('canvas');
    c.width = w;
    c.height = h;
    return c;
  }

  function texFrom(canvas, opts = {}) {
    const t = new THREE.CanvasTexture(canvas);
    t.encoding = opts.linear ? THREE.LinearEncoding : THREE.sRGBEncoding;
    t.anisotropy = opts.anisotropy || 4;
    if (opts.repeat) {
      t.wrapS = THREE.RepeatWrapping;
      t.wrapT = THREE.RepeatWrapping;
      t.repeat.set(opts.repeat[0], opts.repeat[1]);
    }
    t.needsUpdate = true;
    return t;
  }

  // Deterministic pseudo-random for crisp repeatable micro-detail
  function seeded(seed) {
    let s = seed >>> 0;
    return () => {
      s = (s * 1664525 + 1013904223) >>> 0;
      return s / 4294967296;
    };
  }

  function getWoodDesk() {
    if (cache.has('wood')) return cache.get('wood');
    const c = mkCanvas(512, 512);
    const g = c.getContext('2d');
    const b = mkCanvas(512, 512);
    const bg = b.getContext('2d');
    const rnd = seeded(101);

    // Rich dark walnut workbench top (warm contrast against cool steel & blue LEDs!)
    g.fillStyle = '#3b2b22';
    g.fillRect(0, 0, 512, 512);
    bg.fillStyle = '#808080';
    bg.fillRect(0, 0, 512, 512);

    // Plank seams
    for (let y = 0; y < 512; y += 128) {
      const shade = Math.floor((rnd() - 0.5) * 18);
      g.fillStyle = `rgb(${59 + shade},${43 + shade},${34 + shade})`;
      g.fillRect(0, y, 512, 128);
      g.fillStyle = 'rgba(15,10,8,0.55)';
      g.fillRect(0, y, 512, 2);
      bg.fillStyle = '#383838';
      bg.fillRect(0, y, 512, 2);
    }

    // Subtle wood grain fibers
    for (let i = 0; i < 650; i++) {
      const y = rnd() * 512;
      const alpha = 0.04 + rnd() * 0.09;
      g.strokeStyle = rnd() > 0.45 ? `rgba(22,14,10,${alpha})` : `rgba(110,80,62,${alpha})`;
      g.lineWidth = 0.8 + rnd() * 2.2;
      g.beginPath();
      g.moveTo(0, y);
      const wave = (rnd() - 0.5) * 14;
      g.bezierCurveTo(170, y + wave, 340, y - wave, 512, y);
      g.stroke();

      bg.strokeStyle = rnd() > 0.5 ? 'rgba(200,200,200,0.12)' : 'rgba(60,60,60,0.14)';
      bg.lineWidth = 1;
      bg.beginPath();
      bg.moveTo(0, y);
      bg.bezierCurveTo(170, y + wave, 340, y - wave, 512, y);
      bg.stroke();
    }

    const res = {
      map: texFrom(c, { repeat: [2.5, 1.4] }),
      bumpMap: texFrom(b, { linear: true, repeat: [2.5, 1.4] }),
    };
    cache.set('wood', res);
    return res;
  }

  function getEsdMat() {
    if (cache.has('esd')) return cache.get('esd');
    const c = mkCanvas(1024, 512);
    const g = c.getContext('2d');
    const rnd = seeded(202);

    g.fillStyle = '#182433';
    g.fillRect(0, 0, 1024, 512);

    // Fine rubber grain
    for (let i = 0; i < 3200; i++) {
      const v = 22 + Math.floor(rnd() * 20);
      g.fillStyle = `rgba(${v},${v + 12},${v + 24},0.28)`;
      g.fillRect(rnd() * 1024, rnd() * 512, 2, 2);
    }

    // Subtle technical grid + ruler markings
    g.strokeStyle = 'rgba(56,189,248,0.14)';
    g.lineWidth = 1;
    for (let x = 32; x < 992; x += 32) {
      g.beginPath(); g.moveTo(x, 24); g.lineTo(x, 488); g.stroke();
    }
    for (let y = 24; y < 488; y += 32) {
      g.beginPath(); g.moveTo(32, y); g.lineTo(992, y); g.stroke();
    }

    // Stitched border
    g.strokeStyle = '#38bdf8';
    g.lineWidth = 3;
    g.setLineDash([10, 6]);
    g.strokeRect(14, 14, 996, 484);
    g.setLineDash([]);

    // Screw organizer markings & ESD legend
    g.fillStyle = 'rgba(186,230,253,0.48)';
    g.font = 'bold 14px monospace';
    g.fillText('ISOBOX ESD WORKBENCH · 1MΩ GROUNDED', 38, 476);
    g.fillText('ATX / mATX / ITX', 840, 476);
    g.font = '11px monospace';
    for (let cm = 0; cm <= 90; cm += 10) {
      g.fillText(`${cm}`, 34 + cm * 10, 42);
    }

    const t = texFrom(c);
    cache.set('esd', t);
    return t;
  }

  function getBrushedMetal(baseHex = '#2a3340', key = 'dark') {
    const id = `brushed_${key}`;
    if (cache.has(id)) return cache.get(id);
    const c = mkCanvas(256, 256);
    const g = c.getContext('2d');
    const b = mkCanvas(256, 256);
    const bg = b.getContext('2d');
    const rnd = seeded(303 + key.length * 17);

    g.fillStyle = baseHex;
    g.fillRect(0, 0, 256, 256);
    bg.fillStyle = '#808080';
    bg.fillRect(0, 0, 256, 256);

    for (let i = 0; i < 900; i++) {
      const y = rnd() * 256;
      const bright = rnd() > 0.5;
      g.fillStyle = bright ? 'rgba(255,255,255,0.035)' : 'rgba(0,0,0,0.05)';
      g.fillRect(0, y, 256, 1);
      bg.fillStyle = bright ? 'rgba(255,255,255,0.16)' : 'rgba(0,0,0,0.16)';
      bg.fillRect(0, y, 256, 1);
    }

    const res = {
      map: texFrom(c, { repeat: [2, 2] }),
      bumpMap: texFrom(b, { linear: true, repeat: [2, 2] }),
    };
    cache.set(id, res);
    return res;
  }

  function getHoneycombMesh() {
    if (cache.has('mesh')) return cache.get('mesh');
    const c = mkCanvas(256, 256);
    const g = c.getContext('2d');
    const a = mkCanvas(256, 256);
    const ag = a.getContext('2d');

    g.fillStyle = '#202833';
    g.fillRect(0, 0, 256, 256);
    ag.fillStyle = '#ffffff';
    ag.fillRect(0, 0, 256, 256);

    const stepX = 16;
    const stepY = 14;
    for (let row = 0; row < 20; row++) {
      for (let col = 0; col < 18; col++) {
        const cx = col * stepX + (row % 2 ? stepX / 2 : 0);
        const cy = row * stepY;
        g.fillStyle = '#080b10';
        g.beginPath(); g.arc(cx, cy, 4.6, 0, Math.PI * 2); g.fill();
        ag.fillStyle = '#404040';
        ag.beginPath(); ag.arc(cx, cy, 4.4, 0, Math.PI * 2); ag.fill();
      }
    }

    const res = {
      map: texFrom(c, { repeat: [2, 3] }),
      bumpMap: texFrom(a, { linear: true, repeat: [2, 3] }),
    };
    cache.set('mesh', res);
    return res;
  }

  function getMotherboardPcb(mb) {
    const id = `pcb_${mb.id}`;
    if (cache.has(id)) return cache.get(id);
    const c = mkCanvas(512, 640);
    const g = c.getContext('2d');
    const b = mkCanvas(512, 640);
    const bg = b.getContext('2d');
    const rnd = seeded(mb.id.length * 91 + 77);

    const baseCol = '#' + mb.color.toString(16).padStart(6, '0');
    const accentHex = '#' + mb.accent.toString(16).padStart(6, '0');
    g.fillStyle = baseCol;
    g.fillRect(0, 0, 512, 640);
    bg.fillStyle = '#707070';
    bg.fillRect(0, 0, 512, 640);

    // Subtle PCB diagonal texture + copper trace buses
    g.strokeStyle = 'rgba(148,163,184,0.16)';
    g.lineWidth = 1.5;
    bg.strokeStyle = '#a0a0a0';
    bg.lineWidth = 1.5;
    for (let i = 0; i < 42; i++) {
      const y = 30 + i * 14;
      g.beginPath();
      g.moveTo(40, y);
      g.lineTo(140 + (i % 5) * 18, y);
      g.lineTo(190 + (i % 5) * 18, y + (rnd() > 0.5 ? 24 : -24));
      g.lineTo(440, y + (rnd() > 0.5 ? 24 : -24));
      g.stroke();
    }

    // Accent racing stripes & audio isolation line
    g.strokeStyle = accentHex;
    g.globalAlpha = 0.5;
    g.lineWidth = 2.5;
    g.beginPath(); g.moveTo(30, 460); g.lineTo(118, 460); g.lineTo(118, 620); g.stroke();
    g.globalAlpha = 1;

    // Tiny SMD capacitors & resistors grid
    for (let i = 0; i < 190; i++) {
      const x = 35 + rnd() * 440;
      const y = 35 + rnd() * 570;
      g.fillStyle = rnd() > 0.35 ? '#b45309' : '#cbd5e1';
      g.fillRect(x, y, 4, 2.5);
      bg.fillStyle = '#d0d0d0';
      bg.fillRect(x, y, 4, 2.5);
    }

    // 9 gold mounting holes
    [28, 256, 484].forEach((mx) => {
      [28, 320, 612].forEach((my) => {
        g.fillStyle = '#d97706';
        g.beginPath(); g.arc(mx, my, 10, 0, Math.PI * 2); g.fill();
        g.fillStyle = '#090d12';
        g.beginPath(); g.arc(mx, my, 5.5, 0, Math.PI * 2); g.fill();
      });
    });

    // Silkscreen labels matching real motherboards
    g.fillStyle = 'rgba(226,232,240,0.82)';
    g.font = 'bold 18px monospace';
    g.fillText(mb.maker.toUpperCase() + ' ' + mb.chipset, 165, 595);
    g.font = 'bold 11px monospace';
    g.fillText(mb.socket + ' · ' + mb.ramType, 185, 118);
    g.fillText('DIMM A1 A2 B1 B2', 330, 92);
    g.fillText('PCIEX16_1', 155, 368);
    g.fillText('M.2_1 GEN4', 175, 295);
    g.fillText('24-PIN ATX', 415, 252);
    g.fillText('CPU_PWR', 96, 48);
    g.fillText('JFP1', 428, 598);
    g.fillText('JAUD1', 48, 608);

    // Metallic audio capacitor bank
    for (let i = 0; i < 6; i++) {
      g.fillStyle = '#eab308';
      g.beginPath(); g.arc(58, 492 + i * 18, 6.5, 0, Math.PI * 2); g.fill();
      g.strokeStyle = '#78350f'; g.lineWidth = 1.2; g.stroke();
    }

    const res = {
      map: texFrom(c),
      bumpMap: texFrom(b, { linear: true }),
    };
    cache.set(id, res);
    return res;
  }

  function getFinStack() {
    if (cache.has('fins')) return cache.get('fins');
    const c = mkCanvas(256, 256);
    const g = c.getContext('2d');
    const b = mkCanvas(256, 256);
    const bg = b.getContext('2d');
    for (let y = 0; y < 256; y += 6) {
      g.fillStyle = '#b4c0cf';
      g.fillRect(0, y, 256, 3);
      g.fillStyle = '#1f2937';
      g.fillRect(0, y + 3, 256, 3);
      bg.fillStyle = '#e5e5e5';
      bg.fillRect(0, y, 256, 3);
      bg.fillStyle = '#202020';
      bg.fillRect(0, y + 3, 256, 3);
    }
    const res = { map: texFrom(c), bumpMap: texFrom(b, { linear: true }) };
    cache.set('fins', res);
    return res;
  }

  function getBraidedCable(hexColor) {
    const id = `braid_${hexColor}`;
    if (cache.has(id)) return cache.get(id);
    const c = mkCanvas(128, 128);
    const g = c.getContext('2d');
    g.fillStyle = '#' + hexColor.toString(16).padStart(6, '0');
    g.fillRect(0, 0, 128, 128);
    g.strokeStyle = 'rgba(255,255,255,0.16)';
    g.lineWidth = 5;
    for (let i = -128; i < 256; i += 16) {
      g.beginPath(); g.moveTo(i, 0); g.lineTo(i + 128, 128); g.stroke();
      g.strokeStyle = 'rgba(0,0,0,0.22)';
      g.beginPath(); g.moveTo(i + 128, 0); g.lineTo(i, 128); g.stroke();
      g.strokeStyle = 'rgba(255,255,255,0.16)';
    }
    const t = texFrom(c, { repeat: [6, 1] });
    cache.set(id, t);
    return t;
  }

  function getRearIoTexture() {
    if (cache.has('io')) return cache.get('io');
    const c = mkCanvas(128, 512);
    const g = c.getContext('2d');
    g.fillStyle = '#1f2630';
    g.fillRect(0, 0, 128, 512);
    // Display ports
    g.fillStyle = '#0a0d12'; g.fillRect(28, 28, 72, 22);
    g.fillStyle = '#0a0d12'; g.fillRect(28, 60, 72, 22);
    // USB 2.0 & 3.2 ports
    const usbColors = ['#334155', '#334155', '#2563eb', '#2563eb', '#dc2626', '#dc2626'];
    usbColors.forEach((col, i) => {
      g.fillStyle = col; g.fillRect(24, 108 + i * 34, 34, 22);
      g.fillStyle = col; g.fillRect(68, 108 + i * 34, 34, 22);
    });
    // RJ45 Gigabit LAN
    g.fillStyle = '#94a3b8'; g.fillRect(34, 326, 58, 44);
    g.fillStyle = '#090d12'; g.fillRect(42, 336, 42, 26);
    // Audio jacks
    const jacks = ['#22c55e', '#f43f5e', '#38bdf8', '#f59e0b', '#1e293b'];
    jacks.forEach((col, i) => {
      g.fillStyle = col;
      g.beginPath(); g.arc(42 + (i % 2) * 44, 405 + Math.floor(i / 2) * 34, 11, 0, Math.PI * 2); g.fill();
      g.fillStyle = '#05070a';
      g.beginPath(); g.arc(42 + (i % 2) * 44, 405 + Math.floor(i / 2) * 34, 5.5, 0, Math.PI * 2); g.fill();
    });
    const t = texFrom(c);
    cache.set('io', t);
    return t;
  }

  function getPostLedTexture(code, status) {
    const c = mkCanvas(128, 64);
    const g = c.getContext('2d');
    g.fillStyle = '#090d12';
    g.fillRect(0, 0, 128, 64);
    g.strokeStyle = '#334155';
    g.lineWidth = 4;
    g.strokeRect(2, 2, 124, 60);
    g.fillStyle = status === 'ERROR' ? '#ff4d4d' : (status === 'WARN' ? '#fbbf24' : (status === 'OK' ? '#34d399' : '#1e293b'));
    g.font = 'bold 42px monospace';
    g.textAlign = 'center';
    g.textBaseline = 'middle';
    g.fillText(code || '--', 64, 34);
    return texFrom(c);
  }

  function getAioLcdTexture(tempC, rpm, poweredOn) {
    const c = mkCanvas(256, 256);
    const g = c.getContext('2d');
    g.fillStyle = '#050910';
    g.fillRect(0, 0, 256, 256);
    if (!poweredOn) return texFrom(c);
    const col = tempC >= 85 ? '#f87171' : (tempC >= 68 ? '#fbbf24' : '#38bdf8');
    g.strokeStyle = '#1e293b'; g.lineWidth = 14;
    g.beginPath(); g.arc(128, 128, 102, 0, Math.PI * 2); g.stroke();
    g.strokeStyle = col; g.lineWidth = 14;
    const pct = Math.min(1, Math.max(0.1, tempC / 105));
    g.beginPath(); g.arc(128, 128, 102, -Math.PI / 2, -Math.PI / 2 + pct * Math.PI * 2); g.stroke();
    g.fillStyle = '#ffffff';
    g.font = 'bold 58px sans-serif';
    g.textAlign = 'center';
    g.fillText(`${tempC}°`, 128, 134);
    g.fillStyle = col;
    g.font = 'bold 20px monospace';
    g.fillText(`${rpm} RPM`, 128, 174);
    return texFrom(c);
  }

  // Draws crisp real-time BIOS / POST status onto the 3D Desk Monitor canvas!
  function drawMonitorPost(canvas, state, ENG) {
    const g = canvas.getContext('2d');
    const w = canvas.width;
    const h = canvas.height;
    if (!state.poweredOn) {
      g.fillStyle = '#070a0f';
      g.fillRect(0, 0, w, h);
      g.fillStyle = 'rgba(148,163,184,0.28)';
      g.font = 'bold 26px sans-serif';
      g.textAlign = 'center';
      g.fillText('NO SIGNAL — PRESS POWER', w / 2, h / 2);
      return;
    }
    if (!state.cables.cdp) {
      g.fillStyle = '#070a12';
      g.fillRect(0, 0, w, h);
      g.strokeStyle = '#38bdf8';
      g.lineWidth = 4;
      g.strokeRect(w / 2 - 190, h / 2 - 58, 380, 116);
      g.fillStyle = '#fbbf24';
      g.font = 'bold 30px monospace';
      g.textAlign = 'center';
      g.fillText('DP: NO CABLE', w / 2, h / 2 - 8);
      g.fillStyle = '#94a3b8';
      g.font = '18px monospace';
      g.fillText('Connect DisplayPort 1.4', w / 2, h / 2 + 28);
      return;
    }

    const post = state.post;
    const bg = post.status === 'ERROR' ? '#2c0b0e' : (post.status === 'WARN' ? '#261a07' : '#081b3a');
    const accent = post.status === 'ERROR' ? '#f87171' : (post.status === 'WARN' ? '#fbbf24' : '#38bdf8');
    g.fillStyle = bg;
    g.fillRect(0, 0, w, h);
    g.fillStyle = accent;
    g.fillRect(0, 0, w, 52);
    g.fillStyle = '#061120';
    g.font = 'bold 24px monospace';
    g.textAlign = 'left';
    g.fillText(`ISOBOX UEFI POST · CODE ${post.code} [${post.status}]`, 20, 34);

    const cpu = ENG.getPart(state.installed.cpu);
    const gpu = ENG.getPart(state.installed.gpu);
    const mb = ENG.getPart(state.installed.motherboard);
    const ramGb = (ENG.getPart(state.installed.ram1)?.capacityGb || 0) + (ENG.getPart(state.installed.ram2)?.capacityGb || 0);
    const net = ENG.evaluateNetwork(state);

    g.fillStyle = '#e6f2ff';
    g.font = '20px monospace';
    const lines = [
      `BOARD : ${mb ? mb.name : 'NOT DETECTED'}`,
      `CPU   : ${cpu ? cpu.name : 'MISSING'}  (${state.telemetry.cpuTemp} C)`,
      `RAM   : ${ramGb} GB ${mb ? mb.ramType : ''}  XMP:${state.bios.xmp ? 'ON' : 'OFF'}`,
      `GPU   : ${gpu ? gpu.name : (cpu?.hasIgpu ? 'Integrated' : 'MISSING')}  (${state.telemetry.gpuTemp} C)`,
      `NET   : ${net.mode}  IP ${net.ip}`,
      `PWR   : ${state.telemetry.watts}W  +12V:${state.telemetry.v12}V`,
      ``,
      `> ${post.message}`,
    ];
    lines.forEach((ln, i) => {
      g.fillStyle = i === lines.length - 1 ? accent : '#dbeafe';
      g.fillText(ln.slice(0, 48), 24, 96 + i * 32);
    });

    g.fillStyle = '#38bdf8';
    g.font = 'bold 18px monospace';
    g.fillText('[TAP MONITOR TO OPEN BIOS / BOOT REAL QEMU VM]', 24, h - 22);
  }

  window.WORKSHOP_TEXTURES = {
    getWoodDesk,
    getEsdMat,
    getBrushedMetal,
    getHoneycombMesh,
    getMotherboardPcb,
    getFinStack,
    getBraidedCable,
    getRearIoTexture,
    getPostLedTexture,
    getAioLcdTexture,
    drawMonitorPost,
  };
})();
