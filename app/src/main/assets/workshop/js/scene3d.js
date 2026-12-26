// IsoBox Workbench — Material 3 Expressive 3D Studio + Advanced PC Assembly
// Airy pastel M3 Expressive cyclorama, 13 Blender 4.0 GLB models, interactive part
// install/remove, live POST diagnostics, physical Power/Reset buttons, recessed IPS
// monitor with anti-glare glass sheen, and UV-mapped live mouse control.
(function () {
  const RoundedBox = (w, h, d, s, r) =>
    THREE.RoundedBoxGeometry ? new THREE.RoundedBoxGeometry(w, h, d, s || 2, r || 0.03) : new THREE.BoxGeometry(w, h, d);

  class WorkbenchScene3D {
    constructor(canvas, stateRef, callbacks) {
      this.canvas = canvas;
      this.stateRef = stateRef;
      this.cb = callbacks || {};
      this.safeMode = /[?&]safemode=1/.test(window.location.search || '');
      this.reportedFirstFrame = false;
      this.glb = {};
      this.spinFans = [];
      this.interactiveMeshes = [];
      this.powerPressAnim = 0;
      this.resetPressAnim = 0;
      this.kbPressAnim = 0;
      this.mouseClickAnim = 0;
      this.partAnim = {};
      this.fanSpeedCur = 0;
      this.hasLiveQemuFrame = false;
      this.qemuConnected = false;
      this.lastLiveFrameTime = 0;
      this.mouseLock = false;
      this.mouseTargetPos = { x: 3.05, z: 1.08 };
      this.lastTapTime = 0;
      this.longPressTimer = null;
      this.longPressFired = false;

      this.scene = new THREE.Scene();
      this.scene.background = this.createM3ExpressiveBackdrop();
      this.scene.fog = new THREE.Fog(0xefeaf7, 18, 42);

      this.camera = new THREE.PerspectiveCamera(36, 1, 0.1, 80);
      this.renderer = this.createRendererSafely(canvas);
      this.renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, this.safeMode ? 1.5 : 2));
      this.renderer.shadowMap.enabled = !this.safeMode;
      this.renderer.shadowMap.type = THREE.PCFSoftShadowMap;
      this.renderer.outputEncoding = THREE.sRGBEncoding;
      this.renderer.toneMapping = this.safeMode ? THREE.NoToneMapping : THREE.ACESFilmicToneMapping;
      this.renderer.toneMappingExposure = this.safeMode ? 1.0 : 0.98;
      this.maxAniso = Math.min(4, (this.renderer.capabilities.getMaxAnisotropy && this.renderer.capabilities.getMaxAnisotropy()) || 4);

      if (!this.safeMode && THREE.RoomEnvironment && THREE.PMREMGenerator) {
        try {
          const pmrem = new THREE.PMREMGenerator(this.renderer);
          this.envTex = pmrem.fromScene(new THREE.RoomEnvironment(), 0.04).texture;
          this.scene.environment = this.envTex;
          pmrem.dispose();
        } catch (e) {
          this.envTex = null;
        }
      }

      canvas.addEventListener('webglcontextlost', (e) => {
        e.preventDefault();
        if (this.cb.onError) this.cb.onError('WebGL context lost');
      }, false);

      this.controls = new THREE.OrbitControls(this.camera, canvas);
      this.controls.enableDamping = true;
      this.controls.dampingFactor = 0.08;
      this.controls.minDistance = 2.0;
      this.controls.maxDistance = 28.0;
      this.controls.maxPolarAngle = Math.PI * 0.49;

      this.raycaster = new THREE.Raycaster();
      this.pointer = new THREE.Vector2();
      this.downPos = { x: 0, y: 0 };
      this.clock = new THREE.Clock();

      this.monitorCanvas = document.createElement('canvas');
      this.monitorCanvas.width = 640;
      this.monitorCanvas.height = 384;
      this.monitorTexture = new THREE.CanvasTexture(this.monitorCanvas);
      this.monitorTexture.encoding = THREE.sRGBEncoding;

      this.texLoader = new THREE.TextureLoader();
      this.pbrTex = this.loadRealPbrTextures();

      this.groups = {};
      this.initLights();
      this.initM3StudioRoom();
      this.initCaseAndButtons();
      this.initMonitorAndPeripherals();
      this.initEvents();
      this.resize();
      this.focusPreset('desk');
      this.sync(this.stateRef());
      this.loadBlenderModels();
      this.animate();
    }

    loadRealPbrTextures() {
      const loadTex = (url, opts = {}) => {
        const t = this.texLoader.load(url);
        t.encoding = opts.linear ? THREE.LinearEncoding : THREE.sRGBEncoding;
        t.anisotropy = this.maxAniso;
        t.wrapS = THREE.RepeatWrapping;
        t.wrapT = THREE.RepeatWrapping;
        if (opts.repeat) t.repeat.set(opts.repeat[0], opts.repeat[1]);
        if (opts.rotation) {
          t.center.set(0.5, 0.5);
          t.rotation = opts.rotation;
        }
        return t;
      };
      const loadBump = (url, repeat, rotation = 0) => {
        const t = loadTex(url, { linear: true, repeat, rotation });
        return t;
      };
      return {
        walnutDesk: loadTex('textures/walnut.jpg', { repeat: [1.6, 2.5], rotation: Math.PI / 2 }),
        walnutDeskBump: loadBump('textures/walnut.jpg', [1.6, 2.5], Math.PI / 2),
        walnutSlat: loadTex('textures/walnut.jpg', { repeat: [0.35, 1.8] }),
        walnutSlatBump: loadBump('textures/walnut.jpg', [0.35, 1.8]),
        woolFelt: loadTex('textures/wool_felt.jpg', { repeat: [4.0, 1.85] }),
        woolFeltBump: loadBump('textures/wool_felt.jpg', [4.0, 1.85]),
        gunmetal: loadTex('textures/brushed_gunmetal.jpg', { repeat: [2.2, 2.2] }),
        gunmetalBump: loadBump('textures/brushed_gunmetal.jpg', [2.2, 2.2]),
        mbPcb: loadTex('textures/mb_pcb.jpg'),
        mbBump: loadBump('textures/mb_bump.jpg'),
      };
    }

    createContactShadow(w, d, opacity = 0.52) {
      if (!this._shadowTexCache) this._shadowTexCache = new Map();
      const key = `${opacity.toFixed(2)}`;
      let tex = this._shadowTexCache.get(key);
      if (!tex) {
        const c = document.createElement('canvas');
        c.width = 256;
        c.height = 256;
        const g = c.getContext('2d');
        const grad = g.createRadialGradient(128, 128, 18, 128, 128, 122);
        grad.addColorStop(0.0, `rgba(12, 10, 18, ${opacity})`);
        grad.addColorStop(0.48, `rgba(12, 10, 18, ${(opacity * 0.58).toFixed(3)})`);
        grad.addColorStop(0.80, `rgba(12, 10, 18, ${(opacity * 0.16).toFixed(3)})`);
        grad.addColorStop(1.0, 'rgba(12, 10, 18, 0)');
        g.fillStyle = grad;
        g.fillRect(0, 0, 256, 256);
        tex = new THREE.CanvasTexture(c);
        this._shadowTexCache.set(key, tex);
      }
      const mesh = new THREE.Mesh(
        new THREE.PlaneGeometry(w, d),
        new THREE.MeshBasicMaterial({
          map: tex,
          transparent: true,
          depthWrite: false,
          polygonOffset: true,
          polygonOffsetFactor: -1,
        }),
      );
      mesh.rotation.x = -Math.PI / 2;
      return mesh;
    }

    createM3ExpressiveBackdrop() {
      const c = document.createElement('canvas');
      c.width = 1024;
      c.height = 1024;
      const g = c.getContext('2d');
      // Soft Material 3 Expressive tonal gradient sky (lavender -> cool mist -> warm blush)
      const base = g.createLinearGradient(0, 0, 1024, 1024);
      base.addColorStop(0.0, '#f5effc');
      base.addColorStop(0.45, '#eae2f8');
      base.addColorStop(1.0, '#dfe9fa');
      g.fillStyle = base;
      g.fillRect(0, 0, 1024, 1024);

      const drawPool = (x, y, r, color) => {
        const rad = g.createRadialGradient(x, y, r * 0.08, x, y, r);
        rad.addColorStop(0, color);
        rad.addColorStop(1, 'rgba(255,255,255,0)');
        g.fillStyle = rad;
        g.fillRect(0, 0, 1024, 1024);
      };
      drawPool(210, 220, 440, 'rgba(208, 188, 255, 0.55)'); // M3 primaryContainer
      drawPool(830, 310, 420, 'rgba(255, 206, 226, 0.45)'); // M3 tertiaryContainer
      drawPool(540, 820, 460, 'rgba(196, 218, 252, 0.45)'); // M3 secondaryContainer

      const tex = new THREE.CanvasTexture(c);
      tex.encoding = THREE.sRGBEncoding;
      return tex;
    }

    createRendererSafely(canvas) {
      const tries = [
        { canvas, antialias: !this.safeMode, alpha: false, preserveDrawingBuffer: true, powerPreference: 'default' },
        { canvas, antialias: false, preserveDrawingBuffer: true },
        { canvas, antialias: false },
      ];
      let lastErr = null;
      for (const opts of tries) {
        try {
          return new THREE.WebGLRenderer(opts);
        } catch (e) {
          lastErr = e;
        }
      }
      throw lastErr || new Error('WebGL unavailable');
    }

    initLights() {
      // Balanced 3-point industrial studio lighting: deep rich blacks + crisp specular rim highlights
      const hemi = new THREE.HemisphereLight(0xf6f3ff, 0x3b3548, this.safeMode ? 0.85 : 0.36);
      this.scene.add(hemi);

      const key = new THREE.DirectionalLight(0xfff4e6, this.safeMode ? 1.25 : 1.65);
      key.position.set(5.2, 9.6, 6.4);
      key.castShadow = !this.safeMode;
      key.shadow.mapSize.set(1024, 1024);
      key.shadow.radius = 2.4;
      key.shadow.bias = -0.0004;
      key.shadow.normalBias = 0.024;
      key.shadow.camera.left = -5.6;
      key.shadow.camera.right = 5.6;
      key.shadow.camera.top = 5.2;
      key.shadow.camera.bottom = -2.4;
      key.shadow.camera.near = 1;
      key.shadow.camera.far = 24;
      this.scene.add(key);

      const fill = new THREE.DirectionalLight(0xd9d2ff, this.safeMode ? 0.36 : 0.28);
      fill.position.set(-6.4, 4.0, 4.6);
      this.scene.add(fill);

      const rim = new THREE.DirectionalLight(0xffe6f2, 0.58);
      rim.position.set(-3.8, 5.4, -5.8);
      this.scene.add(rim);

      // Gentle interior inspection bounce (subtle when open, glowing lavender when powered ON)
      this.caseLight = new THREE.PointLight(0xeae2ff, 0, 5.0);
      this.caseLight.position.set(-1.15, 2.25, 0.30);
      this.scene.add(this.caseLight);

      // Subtle screen backlight glow spilling across wool-felt mat & keyboard
      this.screenLight = new THREE.PointLight(0xcfe0ff, 0, 4.8);
      this.screenLight.position.set(1.55, 1.72, 0.15);
      this.scene.add(this.screenLight);
    }

    makeRBox(w, h, d, color, metal = 0.35, rough = 0.45, radius = 0.025, extra = {}) {
      const mat = (extra && extra.isMaterial)
        ? extra
        : new THREE.MeshStandardMaterial({ color, metalness: metal, roughness: rough, ...extra });
      const m = new THREE.Mesh(RoundedBox(w, h, d, 2, radius), mat);
      m.castShadow = !this.safeMode;
      m.receiveShadow = !this.safeMode;
      return m;
    }

    tagInteractive(obj, kind, id, label) {
      obj.traverse((child) => {
        if (child.isMesh) {
          child.userData.pick = { kind, id, label };
          this.interactiveMeshes.push(child);
        }
      });
    }

    initM3StudioRoom() {
      // Real oiled American walnut solid-wood desktop (horizontal grain)
      const deskMat = new THREE.MeshStandardMaterial({
        map: this.pbrTex.walnutDesk,
        bumpMap: this.pbrTex.walnutDeskBump,
        bumpScale: 0.015,
        color: 0xe6d9cb,
        roughness: 0.62,
        metalness: 0.02,
        envMapIntensity: 0.12,
      });
      const desk = new THREE.Mesh(RoundedBox(14.8, 0.28, 6.8, 2, 0.045), deskMat);
      desk.position.set(0.35, -0.14, 0.2);
      desk.receiveShadow = !this.safeMode;
      this.scene.add(desk);

      // Rich charcoal-plum wool-felt desk pad (real tactile woven felt texture!)
      const feltMat = new THREE.MeshStandardMaterial({
        map: this.pbrTex.woolFelt,
        bumpMap: this.pbrTex.woolFeltBump,
        bumpScale: 0.016,
        color: 0x4b475a,
        roughness: 0.96,
        metalness: 0.0,
        envMapIntensity: 0.03,
      });
      const mat = this.makeRBox(8.7, 0.028, 3.95, 0x4b475a, 0.0, 0.96, 0.014, feltMat);
      mat.position.set(0.25, 0.014, 0.35);
      this.scene.add(mat);

      // Material 3 Expressive architectural backdrop shapes floating subtly behind the desk
      this.m3Shapes = new THREE.Group();
      const shapeLav = new THREE.MeshStandardMaterial({ color: 0xd9cef4, roughness: 0.90, metalness: 0.0, envMapIntensity: 0.05 });
      const shapeBlush = new THREE.MeshStandardMaterial({ color: 0xf4d4e4, roughness: 0.90, metalness: 0.0, envMapIntensity: 0.05 });
      const shapeBlue = new THREE.MeshStandardMaterial({ color: 0xcfe0f8, roughness: 0.90, metalness: 0.0, envMapIntensity: 0.05 });
      const shapeWhite = new THREE.MeshStandardMaterial({ color: 0xf8f5fc, roughness: 0.85, metalness: 0.0, envMapIntensity: 0.06 });

      // Soft M3 Expressive rounded pill arch behind the PC & monitor (deep z so Rear camera at z=-5.8 is unobstructed!)
      const arch = new THREE.Mesh(RoundedBox(6.0, 6.2, 0.35, 3, 2.1), shapeLav);
      arch.position.set(-3.4, 2.8, -7.8);
      arch.rotation.y = 0.14;
      const pill = new THREE.Mesh(RoundedBox(6.8, 3.1, 0.30, 3, 1.45), shapeWhite);
      pill.position.set(2.3, 2.4, -8.2);
      pill.rotation.z = -0.05;
      // Soft tertiaryContainer disc (right) & secondaryContainer orb (left-back)
      const disc = new THREE.Mesh(new THREE.CylinderGeometry(2.1, 2.1, 0.24, 36), shapeBlush);
      disc.rotation.x = Math.PI / 2;
      disc.position.set(6.0, 4.3, -8.6);
      const smallDisc = new THREE.Mesh(new THREE.CylinderGeometry(1.15, 1.15, 0.22, 28), shapeBlue);
      smallDisc.rotation.x = Math.PI / 2;
      smallDisc.position.set(-0.2, 5.2, -8.5);
      // Soft sculpted curved ribbon base behind the monitor
      const baseStrip = new THREE.Mesh(RoundedBox(19.0, 1.0, 0.35, 2, 0.44), shapeBlue);
      baseStrip.position.set(0.5, 0.45, -7.5);

      this.m3Shapes.add(arch, pill, disc, smallDisc, baseStrip);
      this.scene.add(this.m3Shapes);
    }

    initCaseAndButtons() {
      this.pcGroup = new THREE.Group();
      this.pcGroup.position.set(-2.25, 0.028, -0.35);
      this.scene.add(this.pcGroup);

      // Grounded soft ambient occlusion shadow beneath PC chassis & aluminum feet
      const caseAO = this.createContactShadow(2.65, 3.78, 0.56);
      caseAO.position.set(0.0, 0.002, 0.0);
      this.pcGroup.add(caseAO);

      // Real brushed gunmetal steel chassis finish (deep obsidian charcoal, NOT milky grey!)
      const frameMat = new THREE.MeshStandardMaterial({
        map: this.pbrTex.gunmetal,
        bumpMap: this.pbrTex.gunmetalBump,
        bumpScale: 0.008,
        color: 0xa2a2b0,
        metalness: 0.44,
        roughness: 0.42,
        envMapIntensity: 0.24,
      });
      const innerMat = new THREE.MeshStandardMaterial({
        map: this.pbrTex.gunmetal,
        bumpMap: this.pbrTex.gunmetalBump,
        bumpScale: 0.006,
        color: 0x6f6f7c,
        metalness: 0.30,
        roughness: 0.54,
        envMapIntensity: 0.14,
      });
      const alumMat = new THREE.MeshStandardMaterial({ color: 0xc2c7d1, metalness: 0.90, roughness: 0.22, envMapIntensity: 0.72 });

      // Machined aluminum feet with individual tight contact shadows
      [[-0.78, -1.25], [0.78, -1.25], [-0.78, 1.25], [0.78, 1.25]].forEach(([fx, fz]) => {
        const foot = new THREE.Mesh(new THREE.CylinderGeometry(0.14, 0.15, 0.12, 24), alumMat);
        foot.position.set(fx, 0.06, fz);
        foot.castShadow = !this.safeMode;
        const fAO = this.createContactShadow(0.46, 0.46, 0.62);
        fAO.position.set(fx, 0.003, fz);
        this.pcGroup.add(foot, fAO);
      });

      const bY = 0.12;
      this.baseY = bY;

      // Chassis shell (open right/+X side facing camera/monitor)
      const bottom = this.makeRBox(2.0, 0.08, 3.16, 0x2a2733, 0.44, 0.42, 0.025, frameMat);
      bottom.position.set(0, bY + 0.04, 0);
      const top = this.makeRBox(2.0, 0.09, 3.16, 0x2a2733, 0.44, 0.42, 0.025, frameMat);
      top.position.set(0, bY + 3.44, 0);
      const backWall = this.makeRBox(0.08, 3.44, 3.12, 0x1c1a24, 0.30, 0.54, 0.015, innerMat);
      backWall.position.set(-0.96, bY + 1.72, 0);
      const mbTray = this.makeRBox(0.04, 3.16, 2.7, 0x23202d, 0.32, 0.54, 0.01, innerMat);
      mbTray.position.set(-0.46, bY + 1.84, -0.08);
      const psuShroud = this.makeRBox(1.88, 0.72, 3.04, 0x23202d, 0.34, 0.50, 0.02, innerMat);
      psuShroud.position.set(0, bY + 0.42, 0);
      this.pcGroup.add(bottom, top, backWall, mbTray, psuShroud);

      // Rear wall framed with REAL cutouts for Motherboard I/O, Rear Exhaust Fan, GPU DP/HDMI Bracket, & PSU IEC!
      const rearParts = [
        // Left & right full-height vertical stiles
        [-0.73, bY + 1.72, 0.54, 3.44],
        [0.78, bY + 1.72, 0.44, 3.44],
        // Top header bar above rear fan & I/O
        [0.05, bY + 3.16, 1.02, 0.56],
        // Divider between PSU bay & PCIe bay
        [0.05, bY + 0.82, 1.02, 0.16],
        // Divider between GPU bracket & rear fan / I/O
        [0.05, bY + 1.86, 1.02, 0.14],
        // Narrow mullion separating MB rear I/O from rear exhaust fan
        [-0.12, bY + 2.40, 0.08, 0.96],
      ];
      rearParts.forEach(([rx, ry, rw, rh]) => {
        const rp = this.makeRBox(rw, rh, 0.09, 0x2a2733, 0.44, 0.42, 0.016, frameMat);
        rp.position.set(rx, ry, -1.54);
        this.pcGroup.add(rp);
      });
      // Rear ventilated unused PCIe slot covers below the GPU dual-slot bracket (4 covers)
      const slotMat = new THREE.MeshStandardMaterial({ color: 0x3b3c46, metalness: 0.78, roughness: 0.32, envMapIntensity: 0.35 });
      for (let s = 0; s < 4; s++) {
        const slot = new THREE.Mesh(new THREE.BoxGeometry(0.92, 0.085, 0.028), slotMat);
        slot.position.set(0.05, bY + 0.96 + s * 0.105, -1.53);
        this.pcGroup.add(slot);
      }
      // Subtle steel mesh guard bars over rear exhaust fan opening
      const rearFanX = 0.24;
      for (let g = 0; g < 6; g++) {
        const gy = bY + 2.04 + g * 0.125;
        const bar = new THREE.Mesh(new THREE.BoxGeometry(0.64, 0.014, 0.014), innerMat);
        bar.position.set(rearFanX, gy, -1.575);
        this.pcGroup.add(bar);
      }
      // Subtle dark brushed rear I/O shield surround framing motherboard USB/LAN/Audio bay
      const ioShield = this.makeRBox(0.32, 0.96, 0.024, 0x16171d, 0.55, 0.48, 0.006, innerMat);
      ioShield.position.set(-0.30, bY + 2.40, -1.515);
      this.pcGroup.add(ioShield);

      // Fractal-North-inspired real oiled American walnut beveled front slats (+Z)
      const frontBacking = this.makeRBox(1.94, 3.38, 0.06, 0x101014, 0.15, 0.85, 0.01,
        new THREE.MeshStandardMaterial({ color: 0x0e0e13, roughness: 0.88, metalness: 0.12, envMapIntensity: 0.06 }));
      frontBacking.position.set(0, bY + 1.72, 1.54);
      this.pcGroup.add(frontBacking);
      const slatTints = [0xe0cbb6, 0xcab096, 0xd8bfa6, 0xc3a68b, 0xdec8b2, 0xcbb095, 0xd9c2aa, 0xc4a88e, 0xdac4ad];
      for (let i = 0; i < 9; i++) {
        const sx = -0.80 + i * 0.20;
        const sMat = new THREE.MeshStandardMaterial({
          map: this.pbrTex.walnutSlat,
          bumpMap: this.pbrTex.walnutSlatBump,
          bumpScale: 0.014,
          color: slatTints[i % slatTints.length],
          metalness: 0.01,
          roughness: 0.64,
          envMapIntensity: 0.10,
        });
        const slat = new THREE.Mesh(RoundedBox(0.112, 3.22, 0.078, 2, 0.018), sMat);
        slat.position.set(sx, bY + 1.72, 1.60);
        slat.castShadow = !this.safeMode;
        slat.receiveShadow = !this.safeMode;
        this.pcGroup.add(slat);
      }

      // Top magnetic perforated dust-filter mesh panel
      const topMesh = new THREE.Mesh(
        RoundedBox(1.16, 0.016, 1.96, 1, 0.008),
        new THREE.MeshStandardMaterial({ color: 0x111116, metalness: 0.40, roughness: 0.68, envMapIntensity: 0.10 }),
      );
      topMesh.position.set(-0.08, bY + 3.492, -0.35);
      this.pcGroup.add(topMesh);
      for (let i = 0; i < 12; i++) {
        const bar = new THREE.Mesh(new THREE.BoxGeometry(1.06, 0.018, 0.022), innerMat);
        bar.position.set(-0.08, bY + 3.495, -1.20 + i * 0.155);
        this.pcGroup.add(bar);
      }

      // PSU shroud top ventilation slots (8 clean machined cutouts)
      const darkVentMat = new THREE.MeshStandardMaterial({ color: 0x0a0a0f, roughness: 0.9, metalness: 0.05 });
      for (let v = 0; v < 8; v++) {
        const slot = new THREE.Mesh(new THREE.BoxGeometry(0.055, 0.018, 0.78), darkVentMat);
        slot.position.set(-0.22 + v * 0.10, bY + 0.782, -0.58);
        this.pcGroup.add(slot);
      }

      // Rubber-grommeted cable management pass-through cutouts on motherboard tray
      const grommetMat = new THREE.MeshStandardMaterial({ color: 0x0c0c10, roughness: 0.90, metalness: 0.02, envMapIntensity: 0.04 });
      [
        [-0.43, bY + 2.12, 0.86, 0.04, 0.56, 0.22], // main 24-pin grommet
        [-0.43, bY + 1.32, 0.86, 0.04, 0.42, 0.20], // lower SATA / front-panel grommet
        [-0.43, bY + 2.98, -0.35, 0.04, 0.20, 0.44], // top EPS 8-pin grommet
        [0.08, bY + 0.782, 0.16, 0.36, 0.04, 0.20], // PSU shroud GPU power grommet
      ].forEach(([gx, gy, gz, gw, gh, gd]) => {
        const grom = this.makeRBox(gw, gh, gd, 0x0c0c10, 0.02, 0.90, 0.025, grommetMat);
        grom.position.set(gx, gy, gz);
        this.pcGroup.add(grom);
      });

      // PHYSICAL FRONT I/O PANEL ON TOP EDGE OF CASE (Power, Reset, USB-C, 2x USB-A SS, 2x 3.5mm Audio)
      const ioTrim = this.makeRBox(1.42, 0.026, 0.38, 0x262630, 0.65, 0.34, 0.014);
      ioTrim.position.set(0.18, bY + 3.49, 1.24);
      this.pcGroup.add(ioTrim);

      const portShellMat = new THREE.MeshStandardMaterial({ color: 0x0a0a0e, roughness: 0.65 });
      const usbBlueMat = new THREE.MeshStandardMaterial({ color: 0x2574d8, roughness: 0.45 });
      const usbc = this.makeRBox(0.11, 0.022, 0.042, 0x0a0a0e, 0.2, 0.6, 0.01, portShellMat);
      usbc.position.set(-0.08, bY + 3.505, 1.24);
      [-0.26, -0.42].forEach((ux) => {
        const ua = new THREE.Mesh(new THREE.BoxGeometry(0.125, 0.022, 0.056), portShellMat);
        ua.position.set(ux, bY + 3.505, 1.24);
        const tongue = new THREE.Mesh(new THREE.BoxGeometry(0.105, 0.014, 0.018), usbBlueMat);
        tongue.position.set(ux, bY + 3.510, 1.24);
        this.pcGroup.add(ua, tongue);
      });
      [0.06, 0.14].forEach((ax) => {
        const jack = new THREE.Mesh(new THREE.CylinderGeometry(0.022, 0.022, 0.024, 14), alumMat);
        jack.position.set(ax, bY + 3.505, 1.24);
        const hole = new THREE.Mesh(new THREE.CylinderGeometry(0.014, 0.014, 0.026, 12), portShellMat);
        hole.position.set(ax, bY + 3.506, 1.24);
        this.pcGroup.add(jack, hole);
      });

      // Recessed physical POWER button with M3 primary accent ring
      const pwrRing = new THREE.Mesh(
        new THREE.TorusGeometry(0.105, 0.017, 12, 28),
        new THREE.MeshBasicMaterial({ color: 0x8a72cc }),
      );
      pwrRing.rotation.x = Math.PI / 2;
      pwrRing.position.set(0.60, bY + 3.507, 1.24);
      this.pwrRingMat = pwrRing.material;
      this.pcGroup.add(pwrRing);

      this.powerBtnRestY = bY + 3.522;
      this.powerBtnMesh = new THREE.Mesh(
        new THREE.CylinderGeometry(0.088, 0.088, 0.056, 24),
        new THREE.MeshStandardMaterial({ color: 0xd8d3e6, metalness: 0.88, roughness: 0.18, envMapIntensity: 0.72 }),
      );
      this.powerBtnMesh.position.set(0.60, this.powerBtnRestY, 1.24);
      this.pcGroup.add(this.powerBtnMesh);
      const pwrHit = new THREE.Mesh(
        new THREE.CylinderGeometry(0.24, 0.24, 0.22, 16),
        new THREE.MeshBasicMaterial({ transparent: true, opacity: 0, depthWrite: false }),
      );
      pwrHit.position.set(0.60, bY + 3.54, 1.24);
      this.pcGroup.add(pwrHit);
      this.tagInteractive(this.powerBtnMesh, 'action', 'power', 'Power Button');
      this.tagInteractive(pwrHit, 'action', 'power', 'Power Button');

      // PHYSICAL RESET button
      this.resetBtnRestY = bY + 3.516;
      this.resetBtnMesh = new THREE.Mesh(
        new THREE.CylinderGeometry(0.044, 0.044, 0.045, 18),
        new THREE.MeshStandardMaterial({ color: 0xb7b1c8, metalness: 0.84, roughness: 0.22, envMapIntensity: 0.65 }),
      );
      this.resetBtnMesh.position.set(0.32, this.resetBtnRestY, 1.24);
      this.pcGroup.add(this.resetBtnMesh);
      const rstHit = new THREE.Mesh(
        new THREE.CylinderGeometry(0.14, 0.14, 0.20, 12),
        new THREE.MeshBasicMaterial({ transparent: true, opacity: 0, depthWrite: false }),
      );
      rstHit.position.set(0.32, bY + 3.53, 1.24);
      this.pcGroup.add(rstHit);
      this.tagInteractive(this.resetBtnMesh, 'action', 'reset', 'Reset Button');
      this.tagInteractive(rstHit, 'action', 'reset', 'Reset Button');

      // Removable lightly smoked tempered-glass side panel (low haze so interior blacks stay deep!)
      this.glassGroup = new THREE.Group();
      this.glassPanel = new THREE.Mesh(
        new THREE.BoxGeometry(0.028, 3.24, 3.04),
        new THREE.MeshStandardMaterial({
          color: 0xd9d6e8,
          transparent: true,
          opacity: 0.095,
          roughness: 0.06,
          metalness: 0.24,
          envMapIntensity: 0.55,
          depthWrite: false,
        }),
      );
      const trimTop = new THREE.Mesh(new THREE.BoxGeometry(0.044, 0.09, 3.08), frameMat);
      trimTop.position.y = 1.60;
      const trimBot = new THREE.Mesh(new THREE.BoxGeometry(0.044, 0.09, 3.08), frameMat);
      trimBot.position.y = -1.60;
      this.glassGroup.add(this.glassPanel, trimTop, trimBot);
      [[-1.44, -1.42], [1.44, -1.42], [-1.44, 1.42], [1.44, 1.42]].forEach(([sy, sz]) => {
        const sc = new THREE.Mesh(new THREE.CylinderGeometry(0.045, 0.045, 0.07, 16), alumMat);
        sc.rotation.z = Math.PI / 2;
        sc.position.set(0.035, sy, sz);
        this.glassGroup.add(sc);
      });
      this.glassGroup.position.set(0.99, bY + 1.74, 0);
      this.pcGroup.add(this.glassGroup);
      this.tagInteractive(this.glassPanel, 'action', 'panel', 'Glass Side Panel');

      // Internal component mount groups (individually toggleable in PC Builder!)
      ['mb', 'cpu', 'cooler', 'ram', 'nvme', 'sata', 'gpu', 'fans', 'psu', 'cables'].forEach((k) => {
        const g = new THREE.Group();
        this.pcGroup.add(g);
        this.groups[k] = g;
      });
    }

    initMonitorAndPeripherals() {
      // Minimalist studio monitor with 4-sided recessed chamfered bezel
      this.monGroup = new THREE.Group();
      this.monGroup.position.set(1.55, 0.028, -1.10);
      this.scene.add(this.monGroup);

      const monAO = this.createContactShadow(1.62, 1.12, 0.50);
      monAO.position.set(0, 0.002, 0.14);
      this.monGroup.add(monAO);

      this.monProcShell = new THREE.Group();
      const base = this.makeRBox(1.28, 0.038, 0.80, 0xc3c8d2, 0.88, 0.25, 0.015);
      base.position.set(0, 0.019, 0.14);
      const arm = this.makeRBox(0.28, 1.48, 0.065, 0xc3c8d2, 0.88, 0.25, 0.015);
      arm.position.set(0, 0.78, -0.24);
      const shell = this.makeRBox(3.48, 2.10, 0.10, 0xbec3cd, 0.88, 0.26, 0.025);
      shell.position.set(0, 1.78, -0.028);
      this.monProcShell.add(base, arm, shell);
      this.monGroup.add(this.monProcShell);

      // Recessed dark anodized bezel frame (deep obsidian physical cavity around IPS panel)
      const bezelMat = new THREE.MeshStandardMaterial({ color: 0x101015, metalness: 0.22, roughness: 0.36, envMapIntensity: 0.18 });
      const recessW = 3.24;
      const recessH = 1.90;
      const rimT = 0.075;
      const rimChin = 0.11;
      const rimD = 0.062;
      const bezelTop = this.makeRBox(recessW + rimT * 2, rimT, rimD, 0x101015, 0.22, 0.36, 0.008, bezelMat);
      bezelTop.position.set(0, 1.78 + recessH / 2 + rimT / 2, 0.062);
      const bezelBot = this.makeRBox(recessW + rimT * 2, rimChin, rimD, 0x101015, 0.22, 0.36, 0.008, bezelMat);
      bezelBot.position.set(0, 1.78 - recessH / 2 - rimChin / 2, 0.062);
      const bezelL = this.makeRBox(rimT, recessH, rimD, 0x101015, 0.22, 0.36, 0.008, bezelMat);
      bezelL.position.set(-(recessW / 2 + rimT / 2), 1.78, 0.062);
      const bezelR = this.makeRBox(rimT, recessH, rimD, 0x101015, 0.22, 0.36, 0.008, bezelMat);
      bezelR.position.set(recessW / 2 + rimT / 2, 1.78, 0.062);
      const innerWell = new THREE.Mesh(
        new THREE.PlaneGeometry(recessW + 0.02, recessH + 0.02),
        new THREE.MeshBasicMaterial({ color: 0x060608 }),
      );
      innerWell.position.set(0, 1.78, 0.052);
      this.monGroup.add(bezelTop, bezelBot, bezelL, bezelR, innerWell);

      // Chin power indicator LED
      this.monitorLed = new THREE.Mesh(
        new THREE.BoxGeometry(0.11, 0.015, 0.01),
        new THREE.MeshBasicMaterial({ color: 0x8a6d3b }),
      );
      this.monitorLed.position.set(1.22, 1.78 - recessH / 2 - rimChin * 0.52, 0.096);
      this.monGroup.add(this.monitorLed);

      // Recessed IPS LCD screen (clears monitor_shell.glb Mon_FrontBezel max z=0.048!)
      this.monitorScreenMat = new THREE.MeshStandardMaterial({
        map: this.monitorTexture,
        emissiveMap: this.monitorTexture,
        emissive: new THREE.Color(0xffffff),
        emissiveIntensity: 0.78,
        roughness: 0.28,
        metalness: 0.04,
        envMapIntensity: 0.10,
      });
      this.monitorScreenMesh = new THREE.Mesh(new THREE.PlaneGeometry(recessW, recessH), this.monitorScreenMat);
      this.monitorScreenMesh.position.set(0, 1.78, 0.058);
      this.monGroup.add(this.monitorScreenMesh);
      this.tagInteractive(this.monitorScreenMesh, 'action', 'monitor', 'Monitor');

      // Lightweight anti-glare cover glass sheen
      const coverGlass = new THREE.Mesh(
        new THREE.PlaneGeometry(recessW + 0.01, recessH + 0.01),
        new THREE.MeshStandardMaterial({
          color: 0xf0ecff,
          transparent: true,
          opacity: 0.05,
          roughness: 0.08,
          metalness: 0.26,
          envMapIntensity: 0.42,
          depthWrite: false,
        }),
      );
      coverGlass.position.set(0, 1.78, 0.076);
      this.monGroup.add(coverGlass);

      // Sculpted 65% mechanical keyboard + soft contact shadow
      this.kbGroup = new THREE.Group();
      this.kbGroup.position.set(1.20, 0.028, 1.05);
      this.scene.add(this.kbGroup);
      const kbAO = this.createContactShadow(3.04, 1.18, 0.54);
      kbAO.position.set(0, 0.002, 0.03);
      this.kbGroup.add(kbAO);
      this.kbProc = this.makeRBox(2.50, 0.11, 0.88, 0x262630, 0.6, 0.36, 0.02);
      this.kbProc.position.y = 0.06;
      this.kbGroup.add(this.kbProc);
      this.tagInteractive(this.kbProc, 'action', 'keyboard', 'Keyboard');

      // Sculpted ergonomic wireless mouse + gliding contact shadow
      this.mouseGroup = new THREE.Group();
      this.mouseGroup.position.set(3.05, 0.028, 1.08);
      this.scene.add(this.mouseGroup);
      const mouseAO = this.createContactShadow(0.84, 1.26, 0.50);
      mouseAO.position.set(0, 0.002, 0.02);
      this.mouseGroup.add(mouseAO);
      this.mouseProc = this.makeRBox(0.56, 0.24, 0.92, 0x22222c, 0.2, 0.48, 0.09);
      this.mouseProc.position.y = 0.12;
      this.mouseGroup.add(this.mouseProc);
      this.tagInteractive(this.mouseProc, 'action', 'mouse', 'Mouse');

      // Matte studio gateway/router + soft contact shadow
      this.routerGroup = new THREE.Group();
      this.routerGroup.position.set(3.75, 0.028, -1.15);
      this.scene.add(this.routerGroup);
      const routerAO = this.createContactShadow(1.12, 0.80, 0.46);
      routerAO.position.set(0, 0.002, 0.02);
      this.routerGroup.add(routerAO);
      this.routerProc = this.makeRBox(0.82, 0.34, 0.54, 0xf2eef8, 0.06, 0.42, 0.06);
      this.routerProc.position.y = 0.17;
      this.routerGroup.add(this.routerProc);
      this.routerLed = new THREE.Mesh(
        new THREE.BoxGeometry(0.18, 0.015, 0.016),
        new THREE.MeshBasicMaterial({ color: 0x8d86a0 }),
      );
      this.routerLed.position.set(0, 0.173, 0.274);
      this.routerGroup.add(this.routerLed);
      this.tagInteractive(this.routerProc, 'action', 'router', 'Network Gateway');

      // Clean DisplayPort cable routed from GPU DisplayPort port #2 through monitor stand oval pass-through!
      const curve = new THREE.CatmullRomCurve3([
        new THREE.Vector3(-2.15, 1.763, -1.80),
        new THREE.Vector3(-1.35, 1.15, -2.25),
        new THREE.Vector3(0.45, 0.42, -2.02),
        new THREE.Vector3(1.55, 0.508, -1.48),
        new THREE.Vector3(1.55, 0.52, -1.28),
        new THREE.Vector3(1.55, 1.52, -1.18),
      ]);
      const dpCable = new THREE.Mesh(
        new THREE.TubeGeometry(curve, 32, 0.024, 8, false),
        new THREE.MeshStandardMaterial({ color: 0x1a1922, roughness: 0.72, metalness: 0.08, envMapIntensity: 0.10 }),
      );
      const dpPlug = new THREE.Mesh(
        RoundedBox(0.082, 0.044, 0.12, 1, 0.008),
        new THREE.MeshStandardMaterial({ color: 0x14141a, roughness: 0.52, metalness: 0.18 }),
      );
      dpPlug.position.set(-2.15, 1.763, -1.83);
      this.scene.add(dpCable, dpPlug);
    }

    loadBlenderModels() {
      if (!THREE.GLTFLoader) return;
      const loader = new THREE.GLTFLoader();
      const assets = [
        ['gpu', 'models/gpu_rtx.glb'],
        ['cooler', 'models/cooler_tower.glb'],
        ['ram', 'models/ram_ddr5.glb'],
        ['nvme', 'models/nvme_ssd.glb'],
        ['sata', 'models/sata_ssd.glb'],
        ['cpu', 'models/cpu_chip.glb'],
        ['mb_hs', 'models/mb_heatsink.glb'],
        ['fan', 'models/case_fan.glb'],
        ['psu', 'models/psu.glb'],
        ['monitor', 'models/monitor_shell.glb'],
        ['keyboard', 'models/keyboard.glb'],
        ['mouse', 'models/mouse.glb'],
        ['router', 'models/router_wifi6e.glb'],
      ];
      assets.forEach(([key, url]) => {
        loader.load(
          url,
          (gltf) => {
            gltf.scene.traverse((obj) => {
              if (obj.isMesh) {
                const nm = obj.name || '';
                const isMicro = /^(PwrPin|SensePin|SMD_|FPanel_|CapBase_|CapDome_|BP_Screw|IOVent_|SSD_Bolt|Key_|WireClip_|NVMe_Pins|RAM_Pins|PortTongue_|IEC_Pin)/.test(nm);
                obj.castShadow = !this.safeMode && !isMicro;
                obj.receiveShadow = !this.safeMode;
                const mats = Array.isArray(obj.material) ? obj.material : [obj.material];
                mats.forEach((m) => {
                  if (!m) return;
                  if (m.map) m.map.anisotropy = this.maxAniso;
                  if (m.isMeshStandardMaterial) {
                    if (m.metalness > 0.85) m.envMapIntensity = 0.78;
                    else if (m.metalness > 0.5) m.envMapIntensity = 0.46;
                    else m.envMapIntensity = 0.15;
                  }
                });
                if (key === 'gpu' && obj.name === 'GPU_PCIe') obj.visible = false;
              }
            });
            this.glb[key] = gltf.scene;
            if (key === 'monitor') {
              this.monProcShell.visible = false;
              this.monGroup.add(gltf.scene.clone());
            } else if (key === 'keyboard') {
              this.kbProc.visible = false;
              const m = gltf.scene.clone();
              this.tagInteractive(m, 'action', 'keyboard', 'Keyboard');
              this.kbGroup.add(m);
            } else if (key === 'mouse') {
              this.mouseProc.visible = false;
              const m = gltf.scene.clone();
              this.tagInteractive(m, 'action', 'mouse', 'Mouse');
              this.mouseGroup.add(m);
            } else if (key === 'router') {
              this.routerProc.visible = false;
              const m = gltf.scene.clone();
              this.tagInteractive(m, 'action', 'router', 'Network Gateway');
              this.routerGroup.add(m);
            } else {
              this.sync(this.stateRef());
            }
          },
          undefined,
          () => {},
        );
      });
    }

    clearGroup(g) {
      while (g.children.length > 0) g.remove(g.children.pop());
    }

    drawCable(group, pts, radius, color) {
      const curve = new THREE.CatmullRomCurve3(pts.map((p) => new THREE.Vector3(p[0], p[1], p[2])));
      const braid = window.WORKSHOP_TEXTURES ? window.WORKSHOP_TEXTURES.getBraidedCable(color) : null;
      const m = new THREE.Mesh(
        new THREE.TubeGeometry(curve, 14, radius, 6, false),
        new THREE.MeshStandardMaterial({
          map: braid || null,
          color: braid ? 0xffffff : color,
          roughness: 0.78,
          metalness: 0.08,
          envMapIntensity: 0.14,
        }),
      );
      m.castShadow = !this.safeMode;
      group.add(m);
    }

    drawCableBundle(group, basePts, strands, spreadVec, radius, colors, combTs = [0.32, 0.68], plugStart = null, plugEnd = null) {
      const combMat = new THREE.MeshStandardMaterial({ color: 0x252430, metalness: 0.78, roughness: 0.28, envMapIntensity: 0.45 });
      const plugMat = new THREE.MeshStandardMaterial({ color: 0x101015, roughness: 0.54, metalness: 0.18, envMapIntensity: 0.14 });
      const centerCurve = new THREE.CatmullRomCurve3(basePts.map((p) => new THREE.Vector3(p[0], p[1], p[2])));
      const spreadDir = new THREE.Vector3(spreadVec[0], spreadVec[1], spreadVec[2]);
      const halfSpan = spreadDir.length();
      const spreadUnit = halfSpan > 1e-5 ? spreadDir.clone().normalize() : new THREE.Vector3(0, 1, 0);

      for (let i = 0; i < strands; i++) {
        const t = strands === 1 ? 0 : (i / (strands - 1) - 0.5) * 2;
        const shifted = basePts.map((p) => [
          p[0] + spreadVec[0] * t,
          p[1] + spreadVec[1] * t,
          p[2] + spreadVec[2] * t,
        ]);
        const c = colors[i % colors.length];
        this.drawCable(group, shifted, radius, c);
      }
      // Orthonormal tangent-aligned cable combs hugging the parallel strands at any bend angle
      const combWidth = halfSpan * 2.0 + radius * 3.0;
      const combHeight = radius * 2.85;
      const combDepth = radius * 2.1;
      combTs.forEach((u) => {
        const pos = centerCurve.getPoint(u);
        const tan = centerCurve.getTangent(u).normalize();
        const side = spreadUnit.clone().addScaledVector(tan, -spreadUnit.dot(tan));
        if (side.lengthSq() < 1e-5) side.set(0, 1, 0);
        side.normalize();
        const norm = new THREE.Vector3().crossVectors(side, tan).normalize();
        const basis = new THREE.Matrix4().makeBasis(side, norm, tan);
        const comb = new THREE.Mesh(RoundedBox(combWidth, combHeight, combDepth, 1, 0.006), combMat);
        comb.position.copy(pos);
        comb.quaternion.setFromRotationMatrix(basis);
        group.add(comb);
      });
      if (plugStart) {
        const p = new THREE.Mesh(RoundedBox(plugStart[0], plugStart[1], plugStart[2], 1, 0.01), plugMat);
        p.position.set(basePts[0][0], basePts[0][1], basePts[0][2]);
        group.add(p);
      }
      if (plugEnd) {
        const last = basePts[basePts.length - 1];
        const p = new THREE.Mesh(RoundedBox(plugEnd[0], plugEnd[1], plugEnd[2], 1, 0.01), plugMat);
        p.position.set(last[0], last[1], last[2]);
        group.add(p);
      }
    }

    drawScreenVignette(g, w, h) {
      const grad = g.createRadialGradient(w / 2, h / 2, Math.min(w, h) * 0.34, w / 2, h / 2, Math.max(w, h) * 0.72);
      grad.addColorStop(0, 'rgba(0,0,0,0)');
      grad.addColorStop(1, 'rgba(0,0,0,0.30)');
      g.fillStyle = grad;
      g.fillRect(0, 0, w, h);
    }

    drawMinimalMonitorScreen(state) {
      const g = this.monitorCanvas.getContext('2d');
      const w = this.monitorCanvas.width;
      const h = this.monitorCanvas.height;
      const bg = g.createLinearGradient(0, 0, w, h);
      if (state.postError) {
        bg.addColorStop(0, '#2a121b');
        bg.addColorStop(1, '#180c12');
      } else if (state.poweredOn) {
        bg.addColorStop(0, '#1e1930');
        bg.addColorStop(1, '#131624');
      } else {
        bg.addColorStop(0, '#12101a');
        bg.addColorStop(1, '#09080d');
      }
      g.fillStyle = bg;
      g.fillRect(0, 0, w, h);

      if (state.postError) {
        g.fillStyle = '#ffb4ab';
        g.font = '700 22px -apple-system, sans-serif';
        g.textAlign = 'center';
        g.fillText('POST ERROR', w / 2, h / 2 - 22);
        g.fillStyle = '#f5e6e8';
        g.font = '500 16px -apple-system, sans-serif';
        g.fillText(state.postError, w / 2, h / 2 + 12);
        g.fillStyle = '#cbbdc2';
        g.font = '13px -apple-system, sans-serif';
        g.fillText('Open Build → Assembly to install missing hardware', w / 2, h / 2 + 44);
        g.textAlign = 'left';
        this.drawScreenVignette(g, w, h);
        this.monitorTexture.needsUpdate = true;
        return;
      }

      if (!state.poweredOn) {
        g.fillStyle = '#a59cb8';
        g.font = '500 17px -apple-system, sans-serif';
        g.textAlign = 'center';
        g.fillText('No Signal — press Power on PC case', w / 2, h / 2 + 6);
        g.textAlign = 'left';
        this.drawScreenVignette(g, w, h);
        this.monitorTexture.needsUpdate = true;
        return;
      }

      const hw = state.hw || {};
      g.fillStyle = '#f3eeff';
      g.font = '700 22px -apple-system, sans-serif';
      g.fillText(hw.vmName || 'IsoBox VM', 42, 66);

      g.fillStyle = '#b4a5dc';
      g.font = '13px ui-monospace, monospace';
      g.fillText('QEMU 9.1.2-r1 · Waiting for guest display…', 42, 94);

      g.strokeStyle = 'rgba(208,188,255,0.22)';
      g.lineWidth = 1;
      g.beginPath(); g.moveTo(42, 118); g.lineTo(w - 42, 118); g.stroke();

      const rows = [
        ['CPU', `${hw.cpuModel || 'max'} (${hw.cpuCores || 2} cores)`],
        ['Memory', `${hw.ramMb || 1024} MB`],
        ['Graphics', hw.vgaAdapter || 'STD_VGA'],
        ['Audio', `${hw.audioAdapter || 'AUTO'} · 48 kHz`],
        ['Network', hw.networkAdapter || 'E1000E'],
        ['Storage', `${hw.storageBus || 'SATA_AHCI'} · ${hw.isoName || 'No ISO'}`],
        ['Accel', hw.hasKvm ? 'KVM Hardware' : 'Multi-thread TCG'],
      ];
      rows.forEach(([k, v], i) => {
        const y = 156 + i * 28;
        g.fillStyle = '#9a8eb8';
        g.font = '13px ui-monospace, monospace';
        g.fillText(k, 42, y);
        g.fillStyle = '#ede8f7';
        g.fillText(String(v).slice(0, 38), 160, y);
      });
      this.drawScreenVignette(g, w, h);
      this.monitorTexture.needsUpdate = true;
    }

    sync(state) {
      const bY = this.baseY;
      const parts = state.parts || {};
      this.spinFans = [];
      Object.values(this.groups).forEach((g) => this.clearGroup(g));

      // Motherboard matte PCB slab + razor-sharp pixel-aligned 2048x2048 mb_pcb.jpg face
      const mbSlab = new THREE.Mesh(
        RoundedBox(0.056, 2.04, 1.72, 1, 0.012),
        new THREE.MeshStandardMaterial({ color: 0x101115, roughness: 0.65, metalness: 0.16, envMapIntensity: 0.12 }),
      );
      mbSlab.position.set(-0.41, bY + 1.88, -0.06);
      mbSlab.castShadow = !this.safeMode;
      mbSlab.receiveShadow = !this.safeMode;
      const mbFace = new THREE.Mesh(
        new THREE.PlaneGeometry(1.72, 2.04),
        new THREE.MeshStandardMaterial({
          map: this.pbrTex.mbPcb,
          bumpMap: this.pbrTex.mbBump,
          bumpScale: 0.018,
          color: 0xffffff,
          roughness: 0.56,
          metalness: 0.14,
          envMapIntensity: 0.14,
        }),
      );
      mbFace.rotation.y = Math.PI / 2;
      mbFace.position.set(-0.381, bY + 1.88, -0.06);
      mbFace.receiveShadow = !this.safeMode;
      this.groups.mb.add(mbSlab, mbFace);
      if (this.glb.mb_hs) {
        const hs = this.glb.mb_hs.clone();
        hs.position.set(-0.38, bY + 1.88, -0.06);
        this.groups.mb.add(hs);
      }

      // Sculpted CPU chip seated inside socket (clearly visible when cooler is removed!)
      if (parts.cpu !== false && this.glb.cpu) {
        const cpu = this.glb.cpu.clone();
        cpu.position.set(-0.365, bY + 2.34, -0.22);
        this.groups.cpu.add(cpu);
      }

      // DeepCool AK620-inspired matte-black CPU cooler tower
      if (parts.cooler !== false && this.glb.cooler) {
        const c = this.glb.cooler.clone();
        c.position.set(-0.36, bY + 2.34, -0.22);
        c.traverse((o) => { if (o.name && o.name.startsWith('FanRotor_')) this.spinFans.push(o); });
        this.groups.cooler.add(c);
      }

      // Low-profile sculpted DDR5 RAM sticks snapped accurately into DIMM A2 & B2 sockets
      if (parts.ram !== false && this.glb.ram) {
        [0.232, 0.376].forEach((rz) => {
          const r = this.glb.ram.clone();
          r.position.set(-0.382, bY + 2.34, rz);
          this.groups.ram.add(r);
        });
      }

      // Ribbed NVMe SSD proud of motherboard PCB face
      if (parts.nvme !== false && this.glb.nvme) {
        const nv = this.glb.nvme.clone();
        nv.position.set(-0.376, bY + 1.86, -0.06);
        this.groups.nvme.add(nv);
      }

      // 2.5" SATA SSD seated flush on PSU shroud deck (gold SATA pins facing motherboard at -X!)
      if (parts.sata !== false && this.glb.sata) {
        const ss = this.glb.sata.clone();
        ss.rotation.order = 'YXZ';
        ss.rotation.set(0, -Math.PI / 2, Math.PI / 2);
        ss.position.set(0.32, bY + 0.785, 0.68);
        this.groups.sata.add(ss);
      }

      // Founders/ProArt-style sculpted GPU (glass-facing 12VHPWR socket + LED badge!)
      if (parts.gpu !== false && this.glb.gpu) {
        const gpu = this.glb.gpu.clone();
        gpu.rotation.y = Math.PI;
        gpu.position.set(0.02, bY + 1.54, -0.45);
        gpu.traverse((o) => {
          if (o.name && o.name.startsWith('FanRotor_')) {
            o.userData.spinAxis = 'y';
            this.spinFans.push(o);
          }
        });
        this.groups.gpu.add(gpu);
      }

      // Chassis fans: rear exhaust (aligned with framed cutout bay) + top exhaust + 3x front intake
      if (parts.fans !== false && this.glb.fan) {
        const rearFan = this.glb.fan.clone();
        rearFan.rotation.x = Math.PI / 2;
        rearFan.scale.setScalar(0.88);
        rearFan.position.set(0.24, bY + 2.38, -1.43);
        rearFan.traverse((o) => { if (o.name && o.name.startsWith('FanRotor_')) { o.userData.spinAxis = 'y'; this.spinFans.push(o); } });
        const topFan = this.glb.fan.clone();
        topFan.rotation.set(0, 0, 0);
        topFan.position.set(-0.04, bY + 3.33, -0.35);
        topFan.traverse((o) => { if (o.name && o.name.startsWith('FanRotor_')) { o.userData.spinAxis = 'y'; this.spinFans.push(o); } });
        this.groups.fans.add(rearFan, topFan);
        [1.40, 2.30, 3.05].forEach((fy) => {
          const ff = this.glb.fan.clone();
          ff.rotation.x = Math.PI / 2;
          ff.position.set(0.02, bY + fy, 1.42);
          ff.traverse((o) => { if (o.name && o.name.startsWith('FanRotor_')) { o.userData.spinAxis = 'y'; this.spinFans.push(o); } });
          this.groups.fans.add(ff);
        });
      }

      // Minimal modular ATX 3.0 850W PSU (IEC inlet + red rocker switch visible in rear cutout!)
      if (parts.psu !== false && this.glb.psu) {
        const p = this.glb.psu.clone();
        p.position.set(-0.08, bY + 0.42, -0.96);
        this.groups.psu.add(p);
      }

      // Rich dark-obsidian & slate combed braided cable bundles + molded plugs + SATA data ribbon
      if (parts.cables !== false) {
        this.drawCableBundle(
          this.groups.cables,
          [[-0.33, bY + 2.10, 0.70], [-0.18, bY + 2.10, 0.76], [-0.21, bY + 2.10, 0.84], [-0.42, bY + 2.10, 0.86]],
          6, [0, 0.16, 0], 0.0135,
          [0x191822, 0x2c293a, 0x191822, 0x514280, 0x191822, 0x2c293a],
          [0.44],
          [0.068, 0.44, 0.085],
          null,
        );
        this.drawCableBundle(
          this.groups.cables,
          [[-0.34, bY + 2.76, -0.48], [-0.28, bY + 2.94, -0.47], [-0.36, bY + 3.00, -0.42], [-0.43, bY + 2.98, -0.35]],
          4, [0, 0, 0.06], 0.014,
          [0x191822, 0x2c293a, 0x191822, 0x2c293a],
          [0.48],
          [0.062, 0.062, 0.19],
          null,
        );
        // 12VHPWR 16-pin GPU power plugging cleanly into the glass-facing GPU_PwrSocket at (0.40, bY+1.485, 0.00)!
        this.drawCableBundle(
          this.groups.cables,
          [[0.415, bY + 1.485, 0.00], [0.465, bY + 1.24, 0.11], [0.28, bY + 0.96, 0.16], [0.08, bY + 0.78, 0.16]],
          4, [0, 0, 0.056], 0.014,
          [0x191822, 0x4b3d7a, 0x191822, 0x5d4c91],
          [0.34, 0.66],
          [0.070, 0.072, 0.165],
          null,
        );
        this.drawCable(
          this.groups.cables,
          [[-0.32, bY + 1.38, 0.70], [-0.24, bY + 1.08, 0.73], [-0.14, bY + 0.84, 0.70], [-0.01, bY + 0.80, 0.68]],
          0.019, 0x191822,
        );
        const sataPlug = new THREE.Mesh(
          RoundedBox(0.065, 0.042, 0.11, 1, 0.008),
          new THREE.MeshStandardMaterial({ color: 0x101015, roughness: 0.56, metalness: 0.15 }),
        );
        sataPlug.position.set(-0.02, bY + 0.80, 0.68);
        this.groups.cables.add(sataPlug);
      }

      // Status LEDs & lights (subtle studio inspection light when glass side panel is open)
      this.pwrRingMat.color.setHex(state.postError ? 0xd95f59 : (state.poweredOn ? 0x6750a4 : 0x9b92b5));
      this.caseLight.intensity = state.poweredOn && !state.postError ? 1.65 : (state.sidePanelOpen ? 0.55 : 0.0);
      if (this.screenLight) this.screenLight.intensity = state.poweredOn ? 0.62 : 0.0;
      if (this.monitorScreenMat) this.monitorScreenMat.emissiveIntensity = state.poweredOn ? 0.88 : 0.25;
      if (this.monitorLed) this.monitorLed.material.color.setHex(state.postError ? 0xd95f59 : (state.poweredOn ? 0x7a63cc : 0xa5834a));
      const netOn = state.hw && state.hw.networkAdapter !== 'NONE';
      this.routerLed.material.color.setHex(state.poweredOn && netOn ? 0x2ca165 : 0x8d86a0);

      const qemuFresh = this.hasLiveQemuFrame && (this.qemuConnected || (Date.now() - this.lastLiveFrameTime) < 4000);
      if (!qemuFresh) {
        this.drawMinimalMonitorScreen(state);
      }
    }

    updateMonitorFrame(dataUrl) {
      if (!dataUrl) return;
      const img = new Image();
      img.onload = () => {
        const g = this.monitorCanvas.getContext('2d');
        g.drawImage(img, 0, 0, this.monitorCanvas.width, this.monitorCanvas.height);
        this.drawScreenVignette(g, this.monitorCanvas.width, this.monitorCanvas.height);
        this.monitorTexture.needsUpdate = true;
        this.hasLiveQemuFrame = true;
        this.lastLiveFrameTime = Date.now();
      };
      img.src = dataUrl;
    }

    setQemuConnected(connected) {
      this.qemuConnected = Boolean(connected);
      if (!this.qemuConnected) {
        this.hasLiveQemuFrame = false;
        this.sync(this.stateRef());
      }
    }

    setMouseLock(enabled) {
      this.mouseLock = Boolean(enabled);
      this.controls.enabled = !this.mouseLock;
    }

    triggerPowerAnim() { this.powerPressAnim = 1.0; }
    triggerResetAnim() { this.resetPressAnim = 1.0; }
    triggerKeyAnim() { this.kbPressAnim = 1.0; }
    triggerMouseAnim() { this.mouseClickAnim = 1.0; }
    triggerPartSnap(partKey) { this.partAnim[partKey] = 1.0; }

    raycastMonitorUv(clientX, clientY) {
      if (!this.monitorScreenMesh) return null;
      const rect = this.canvas.getBoundingClientRect();
      this.pointer.x = ((clientX - rect.left) / rect.width) * 2 - 1;
      this.pointer.y = -((clientY - rect.top) / rect.height) * 2 + 1;
      this.raycaster.setFromCamera(this.pointer, this.camera);
      const hits = this.raycaster.intersectObject(this.monitorScreenMesh, false);
      if (hits.length > 0 && hits[0].uv) {
        return { x: Math.min(1, Math.max(0, hits[0].uv.x)), y: Math.min(1, Math.max(0, 1 - hits[0].uv.y)) };
      }
      return null;
    }

    initEvents() {
      window.addEventListener('resize', () => this.resize());
      if (typeof ResizeObserver !== 'undefined' && this.canvas.parentElement) {
        this.ro = new ResizeObserver(() => this.resize());
        this.ro.observe(this.canvas.parentElement);
      }

      this.canvas.addEventListener('pointerdown', (e) => {
        this.downPos = { x: e.clientX, y: e.clientY };
        this.longPressFired = false;
        const uv = this.raycastMonitorUv(e.clientX, e.clientY);
        if (uv && this.mouseLock) {
          this.mouseTargetPos = { x: 2.75 + uv.x * 0.62, z: 0.80 + uv.y * 0.56 };
          if (this.cb.onMonitorMouseMove) this.cb.onMonitorMouseMove(uv.x, uv.y);
          clearTimeout(this.longPressTimer);
          this.longPressTimer = setTimeout(() => {
            this.longPressFired = true;
            this.triggerMouseAnim();
            if (this.cb.onMonitorRightClick) this.cb.onMonitorRightClick(uv.x, uv.y);
          }, 520);
        }
      });

      this.canvas.addEventListener('pointermove', (e) => {
        if (!this.mouseLock) return;
        const uv = this.raycastMonitorUv(e.clientX, e.clientY);
        if (uv) {
          this.mouseTargetPos = { x: 2.75 + uv.x * 0.62, z: 0.80 + uv.y * 0.56 };
          if (this.cb.onMonitorMouseMove) this.cb.onMonitorMouseMove(uv.x, uv.y);
        }
      });

      this.canvas.addEventListener('contextmenu', (e) => {
        const uv = this.raycastMonitorUv(e.clientX, e.clientY);
        if (uv && this.mouseLock) {
          e.preventDefault();
          this.triggerMouseAnim();
          if (this.cb.onMonitorRightClick) this.cb.onMonitorRightClick(uv.x, uv.y);
        }
      });

      this.canvas.addEventListener('pointerup', (e) => {
        clearTimeout(this.longPressTimer);
        if (this.longPressFired) return;
        const moved = Math.hypot(e.clientX - this.downPos.x, e.clientY - this.downPos.y);
        if (this.mouseLock) {
          const uv = this.raycastMonitorUv(e.clientX, e.clientY);
          if (uv && moved <= 14) {
            this.triggerMouseAnim();
            const now = Date.now();
            if (now - this.lastTapTime < 340) {
              this.lastTapTime = 0;
              if (this.cb.onMonitorDoubleClick) this.cb.onMonitorDoubleClick(uv.x, uv.y);
            } else {
              this.lastTapTime = now;
              if (this.cb.onMonitorClick) this.cb.onMonitorClick(uv.x, uv.y);
            }
            return;
          }
        }
        if (moved > 8) return;
        const rect = this.canvas.getBoundingClientRect();
        this.pointer.x = ((e.clientX - rect.left) / rect.width) * 2 - 1;
        this.pointer.y = -((e.clientY - rect.top) / rect.height) * 2 + 1;
        this.raycaster.setFromCamera(this.pointer, this.camera);
        const hits = this.raycaster.intersectObjects(this.interactiveMeshes, false);
        if (hits.length > 0 && this.cb.onPick) {
          this.cb.onPick(hits[0].object.userData.pick);
        }
      });
    }

    resize() {
      const parent = this.canvas.parentElement;
      if (!parent) return;
      const w = parent.clientWidth || window.innerWidth || 360;
      const h = parent.clientHeight || window.innerHeight || 480;
      if (w <= 0 || h <= 0) return;
      this.camera.aspect = w / h;
      this.camera.updateProjectionMatrix();
      this.renderer.setSize(w, h, false);
    }

    focusPreset(name) {
      const portrait = this.camera.aspect < 0.85;
      if (name === 'case') {
        this.camera.position.set(portrait ? 2.1 : 1.45, 2.38, portrait ? 3.2 : 1.72);
        this.controls.target.set(-2.25, 1.85, -0.35);
      } else if (name === 'screen') {
        this.camera.position.set(1.55, 1.82, portrait ? 4.9 : 2.35);
        this.controls.target.set(1.55, 1.78, -1.10);
      } else if (name === 'rear') {
        this.camera.position.set(-2.2, 2.5, -5.8);
        this.controls.target.set(-0.6, 1.6, -0.6);
      } else {
        const aspect = Math.max(0.36, this.camera.aspect || 1);
        const zDist = portrait ? Math.min(25.5, 10.6 / aspect) : 7.9;
        const yDist = portrait ? 4.8 + zDist * 0.14 : 4.15;
        this.camera.position.set(portrait ? 0.55 : 1.9, yDist, zDist);
        this.controls.target.set(0.35, portrait ? 1.3 : 1.52, -0.05);
      }
      this.controls.update();
    }

    animate() {
      requestAnimationFrame(() => this.animate());
      const dt = Math.min(this.clock.getDelta(), 0.05);
      const st = this.stateRef();

      this.glassGroup.visible = !st.sidePanelOpen;

      if (this.powerPressAnim > 0) this.powerPressAnim = Math.max(0, this.powerPressAnim - dt * 5.5);
      this.powerBtnMesh.position.y = this.powerBtnRestY - Math.sin(this.powerPressAnim * Math.PI) * 0.036;

      if (this.resetPressAnim > 0) this.resetPressAnim = Math.max(0, this.resetPressAnim - dt * 6.0);
      this.resetBtnMesh.position.y = this.resetBtnRestY - Math.sin(this.resetPressAnim * Math.PI) * 0.028;

      if (this.kbPressAnim > 0) this.kbPressAnim = Math.max(0, this.kbPressAnim - dt * 9.0);
      this.kbGroup.position.y = 0.028 - Math.sin(this.kbPressAnim * Math.PI) * 0.018;

      if (this.mouseClickAnim > 0) this.mouseClickAnim = Math.max(0, this.mouseClickAnim - dt * 9.0);
      this.mouseGroup.position.y = 0.028 - Math.sin(this.mouseClickAnim * Math.PI) * 0.012;

      // Smooth slide/snap animation when installing any PC component
      Object.keys(this.partAnim).forEach((k) => {
        if (this.partAnim[k] > 0) {
          this.partAnim[k] = Math.max(0, this.partAnim[k] - dt * 3.8);
          if (this.groups[k]) this.groups[k].position.x = this.partAnim[k] * 0.42;
        }
      });

      // Gently glide the 3D wireless mouse across the felt mat synced to live pointer movement
      if (this.mouseTargetPos) {
        this.mouseGroup.position.x += (this.mouseTargetPos.x - this.mouseGroup.position.x) * Math.min(1, dt * 10);
        this.mouseGroup.position.z += (this.mouseTargetPos.z - this.mouseGroup.position.z) * Math.min(1, dt * 10);
      }

      // Spin fans smoothly when powered ON with no POST failure
      const targetSpeed = st.poweredOn && !st.postError ? 11.5 : 0.0;
      this.fanSpeedCur += (targetSpeed - this.fanSpeedCur) * dt * (st.poweredOn ? 1.8 : 0.9);
      if (this.fanSpeedCur > 0.05) {
        this.spinFans.forEach((f) => {
          const axis = f.userData && f.userData.spinAxis ? f.userData.spinAxis : 'z';
          f.rotation[axis] += dt * this.fanSpeedCur;
        });
      }

      if (this.controls.enabled) this.controls.update();
      this.renderer.render(this.scene, this.camera);

      if (!this.reportedFirstFrame) {
        this.reportedFirstFrame = true;
        if (window.IsoBoxWorkshopBridge && window.IsoBoxWorkshopBridge.reportStage) {
          window.IsoBoxWorkshopBridge.reportStage('firstFrame');
        }
      }
    }
  }

  window.WorkbenchScene3D = WorkbenchScene3D;
})();
