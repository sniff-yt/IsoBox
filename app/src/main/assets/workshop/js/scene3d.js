// IsoBox Workbench — Minimal Studio 3D Scene (Three.js r147 + Blender 4.0 GLB models)
// Calm matte industrial design, physical depressible Power/Reset buttons, real sculpted
// mechanical keyboard & wireless mouse on a felt desk mat, live QEMU display on studio monitor.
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
      this.fanSpeedCur = 0;
      this.hasLiveQemuFrame = false;
      this.qemuConnected = false;
      this.lastLiveFrameTime = 0;

      this.scene = new THREE.Scene();
      this.scene.background = new THREE.Color(0x111214);

      this.camera = new THREE.PerspectiveCamera(36, 1, 0.1, 80);
      this.renderer = this.createRendererSafely(canvas);
      this.renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, this.safeMode ? 1.5 : 2));
      this.renderer.shadowMap.enabled = !this.safeMode;
      this.renderer.shadowMap.type = THREE.PCFSoftShadowMap;
      this.renderer.outputEncoding = THREE.sRGBEncoding;
      this.renderer.toneMapping = this.safeMode ? THREE.NoToneMapping : THREE.ACESFilmicToneMapping;
      this.renderer.toneMappingExposure = this.safeMode ? 1.0 : 0.66;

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

      // Live monitor canvas (projects QEMU frames or calm minimal standby/POST readout)
      this.monitorCanvas = document.createElement('canvas');
      this.monitorCanvas.width = 640;
      this.monitorCanvas.height = 384;
      this.monitorTexture = new THREE.CanvasTexture(this.monitorCanvas);
      this.monitorTexture.encoding = THREE.sRGBEncoding;

      this.groups = {};
      this.initLights();
      this.initStudioDesk();
      this.initCaseAndButtons();
      this.initMonitorAndPeripherals();
      this.initEvents();
      this.resize();
      this.focusPreset('desk');
      this.sync(this.stateRef());
      this.loadBlenderModels();
      this.animate();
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
      // Editorial studio photography lighting — rich shadows, warm key, subtle fill
      const hemi = new THREE.HemisphereLight(0xf3efe9, 0x1a1714, this.safeMode ? 1.0 : 0.42);
      this.scene.add(hemi);

      const key = new THREE.DirectionalLight(0xfff1de, this.safeMode ? 1.3 : 1.45);
      key.position.set(5.0, 9.5, 6.2);
      key.castShadow = !this.safeMode;
      key.shadow.mapSize.set(1024, 1024);
      key.shadow.bias = -0.0005;
      key.shadow.camera.left = -7.5;
      key.shadow.camera.right = 7.5;
      key.shadow.camera.top = 6.5;
      key.shadow.camera.bottom = -3.5;
      key.shadow.camera.near = 1;
      key.shadow.camera.far = 22;
      this.scene.add(key);

      const fill = new THREE.DirectionalLight(0xc9d4e3, this.safeMode ? 0.55 : 0.28);
      fill.position.set(-6.0, 3.8, 4.5);
      this.scene.add(fill);

      const rim = new THREE.DirectionalLight(0xf5e8d8, 0.32);
      rim.position.set(-4.0, 5.2, -5.0);
      this.scene.add(rim);

      // Gentle warm-white interior case illumination when powered ON
      this.caseLight = new THREE.PointLight(0xf5eee4, 0, 4.8);
      this.caseLight.position.set(-1.35, 2.15, 0.35);
      this.scene.add(this.caseLight);

      // Realistic monitor screen backlight spilling soft cool glow onto the felt mat & keyboard
      this.screenLight = new THREE.PointLight(0xcfe0ff, 0, 5.2);
      this.screenLight.position.set(1.55, 1.72, 0.15);
      this.scene.add(this.screenLight);

      // Subtle warm desk ambient pool so oak grain and peripherals have realistic depth
      const deskPool = new THREE.PointLight(0xffe6c4, this.safeMode ? 0.12 : 0.22, 7.5);
      deskPool.position.set(1.25, 2.85, 1.65);
      this.scene.add(deskPool);
    }

    makeRBox(w, h, d, color, metal = 0.4, rough = 0.45, radius = 0.025, extra = {}) {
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

    initStudioDesk() {
      // Warm matte oak/walnut solid wood desktop
      const wood = window.WORKSHOP_TEXTURES ? window.WORKSHOP_TEXTURES.getWoodDesk() : null;
      const deskMat = new THREE.MeshStandardMaterial({
        map: wood ? wood.map : null,
        bumpMap: wood ? wood.bumpMap : null,
        bumpScale: 0.02,
        color: wood ? 0x9b7e63 : 0x4b3828,
        roughness: 0.72,
        metalness: 0.02,
        envMapIntensity: 0.14,
      });
      const desk = new THREE.Mesh(RoundedBox(14.6, 0.26, 6.8, 2, 0.03), deskMat);
      desk.position.set(0.35, -0.13, 0.2);
      desk.receiveShadow = !this.safeMode;
      this.scene.add(desk);

      // Soft matte dark-charcoal wool-felt desk pad
      const mat = this.makeRBox(8.6, 0.026, 3.9, 0x0f1114, 0.0, 0.96, 0.012, { envMapIntensity: 0.04 });
      mat.position.set(0.25, 0.013, 0.35);
      this.scene.add(mat);

      // Rich matte charcoal studio wall
      const wall = new THREE.Mesh(
        new THREE.BoxGeometry(22, 10.5, 0.2),
        new THREE.MeshStandardMaterial({ color: 0x15171b, roughness: 0.96, metalness: 0.0, envMapIntensity: 0.04 }),
      );
      wall.position.set(0.35, 4.9, -3.15);
      wall.receiveShadow = !this.safeMode;
      this.scene.add(wall);
    }

    initCaseAndButtons() {
      this.pcGroup = new THREE.Group();
      this.pcGroup.position.set(-2.25, 0.026, -0.35);
      this.scene.add(this.pcGroup);

      const frameMat = new THREE.MeshStandardMaterial({ color: 0x15171a, metalness: 0.62, roughness: 0.42, envMapIntensity: 0.25 });
      const innerMat = new THREE.MeshStandardMaterial({ color: 0x101215, metalness: 0.4, roughness: 0.58, envMapIntensity: 0.15 });
      const woodSlatMat = new THREE.MeshStandardMaterial({ color: 0x4f3520, metalness: 0.02, roughness: 0.72, envMapIntensity: 0.12 });
      const alumMat = new THREE.MeshStandardMaterial({ color: 0x9aa0a8, metalness: 0.88, roughness: 0.26, envMapIntensity: 0.5 });

      // Machined aluminum feet
      [[-0.78, -1.25], [0.78, -1.25], [-0.78, 1.25], [0.78, 1.25]].forEach(([fx, fz]) => {
        const foot = new THREE.Mesh(new THREE.CylinderGeometry(0.14, 0.15, 0.12, 20), alumMat);
        foot.position.set(fx, 0.06, fz);
        this.pcGroup.add(foot);
      });

      const bY = 0.12;
      this.baseY = bY;

      // Chassis shell (open right/+X side facing camera/monitor)
      const bottom = this.makeRBox(2.0, 0.08, 3.16, 0x15171a, 0.6, 0.42, 0.025, frameMat);
      bottom.position.set(0, bY + 0.04, 0);
      const top = this.makeRBox(2.0, 0.09, 3.16, 0x15171a, 0.6, 0.42, 0.025, frameMat);
      top.position.set(0, bY + 3.44, 0);
      const rear = this.makeRBox(2.0, 3.44, 0.09, 0x15171a, 0.6, 0.42, 0.025, frameMat);
      rear.position.set(0, bY + 1.72, -1.54);
      const backWall = this.makeRBox(0.08, 3.44, 3.12, 0x101215, 0.4, 0.58, 0.015, innerMat);
      backWall.position.set(-0.96, bY + 1.72, 0);
      const mbTray = this.makeRBox(0.04, 3.16, 2.7, 0x131519, 0.45, 0.52, 0.01, { envMapIntensity: 0.15 });
      mbTray.position.set(-0.46, bY + 1.84, -0.08);
      const psuShroud = this.makeRBox(1.88, 0.72, 3.04, 0x131519, 0.5, 0.50, 0.02, { envMapIntensity: 0.18 });
      psuShroud.position.set(0, bY + 0.42, 0);
      this.pcGroup.add(bottom, top, rear, backWall, mbTray, psuShroud);

      // Minimal Fractal-North-inspired walnut vertical slats on front panel (+Z)
      const frontBacking = this.makeRBox(1.94, 3.38, 0.06, 0x111317, 0.2, 0.8, 0.01);
      frontBacking.position.set(0, bY + 1.72, 1.54);
      this.pcGroup.add(frontBacking);
      for (let i = 0; i < 9; i++) {
        const sx = -0.80 + i * 0.20;
        const slat = new THREE.Mesh(RoundedBox(0.11, 3.22, 0.075, 1, 0.016), woodSlatMat);
        slat.position.set(sx, bY + 1.72, 1.60);
        slat.castShadow = !this.safeMode;
        slat.receiveShadow = !this.safeMode;
        this.pcGroup.add(slat);
      }

      // ─── PHYSICAL FRONT I/O PANEL ON TOP EDGE OF CASE ─────────────────────
      const ioTrim = this.makeRBox(1.18, 0.025, 0.36, 0x14161a, 0.5, 0.5, 0.01);
      ioTrim.position.set(0.28, bY + 3.49, 1.24);
      this.pcGroup.add(ioTrim);

      // Recessed brushed-aluminum PHYSICAL POWER BUTTON (tap to boot / power off real VM!)
      const pwrRing = new THREE.Mesh(
        new THREE.TorusGeometry(0.105, 0.016, 12, 28),
        new THREE.MeshBasicMaterial({ color: 0x565a62 }),
      );
      pwrRing.rotation.x = Math.PI / 2;
      pwrRing.position.set(0.56, bY + 3.506, 1.24);
      this.pwrRingMat = pwrRing.material;
      this.pcGroup.add(pwrRing);

      this.powerBtnRestY = bY + 3.52;
      this.powerBtnMesh = new THREE.Mesh(
        new THREE.CylinderGeometry(0.088, 0.088, 0.055, 24),
        new THREE.MeshStandardMaterial({ color: 0xbfc5cd, metalness: 0.9, roughness: 0.22 }),
      );
      this.powerBtnMesh.position.set(0.56, this.powerBtnRestY, 1.24);
      this.pcGroup.add(this.powerBtnMesh);
      // Generous invisible tap hitbox around the physical button so it's effortless on phones!
      const pwrHit = new THREE.Mesh(
        new THREE.CylinderGeometry(0.24, 0.24, 0.22, 16),
        new THREE.MeshBasicMaterial({ transparent: true, opacity: 0, depthWrite: false }),
      );
      pwrHit.position.set(0.56, bY + 3.54, 1.24);
      this.pcGroup.add(pwrHit);
      this.tagInteractive(this.powerBtnMesh, 'action', 'power', 'Power Button');
      this.tagInteractive(pwrHit, 'action', 'power', 'Power Button');

      // PHYSICAL RESET BUTTON (smaller brushed button right beside Power)
      this.resetBtnRestY = bY + 3.515;
      this.resetBtnMesh = new THREE.Mesh(
        new THREE.CylinderGeometry(0.044, 0.044, 0.045, 18),
        new THREE.MeshStandardMaterial({ color: 0x9aa0a8, metalness: 0.88, roughness: 0.26 }),
      );
      this.resetBtnMesh.position.set(0.26, this.resetBtnRestY, 1.24);
      this.pcGroup.add(this.resetBtnMesh);
      const rstHit = new THREE.Mesh(
        new THREE.CylinderGeometry(0.14, 0.14, 0.20, 12),
        new THREE.MeshBasicMaterial({ transparent: true, opacity: 0, depthWrite: false }),
      );
      rstHit.position.set(0.26, bY + 3.53, 1.24);
      this.pcGroup.add(rstHit);
      this.tagInteractive(this.resetBtnMesh, 'action', 'reset', 'Reset Button');
      this.tagInteractive(rstHit, 'action', 'reset', 'Reset Button');

      // Subtle front USB-C & USB-A port details
      const portMat = new THREE.MeshStandardMaterial({ color: 0x090a0c, roughness: 0.7 });
      const usbc = new THREE.Mesh(RoundedBox(0.10, 0.02, 0.04, 1, 0.008), portMat);
      usbc.position.set(0.02, bY + 3.505, 1.24);
      const usba = new THREE.Mesh(new THREE.BoxGeometry(0.13, 0.02, 0.055), portMat);
      usba.position.set(-0.18, bY + 3.505, 1.24);
      this.pcGroup.add(usbc, usba);

      // Removable lightly tinted tempered-glass side panel
      this.glassGroup = new THREE.Group();
      this.glassPanel = new THREE.Mesh(
        new THREE.BoxGeometry(0.032, 3.24, 3.04),
        new THREE.MeshPhysicalMaterial({
          color: 0xdce4ee,
          transparent: true,
          opacity: 0.10,
          roughness: 0.08,
          metalness: 0.1,
          depthWrite: false,
        }),
      );
      const trimTop = new THREE.Mesh(new THREE.BoxGeometry(0.042, 0.09, 3.08), frameMat);
      trimTop.position.y = 1.60;
      const trimBot = new THREE.Mesh(new THREE.BoxGeometry(0.042, 0.09, 3.08), frameMat);
      trimBot.position.y = -1.60;
      this.glassGroup.add(this.glassPanel, trimTop, trimBot);
      // Corner thumbscrews
      [[-1.44, -1.42], [1.44, -1.42], [-1.44, 1.42], [1.44, 1.42]].forEach(([sy, sz]) => {
        const sc = new THREE.Mesh(new THREE.CylinderGeometry(0.045, 0.045, 0.07, 14), alumMat);
        sc.rotation.z = Math.PI / 2;
        sc.position.set(0.035, sy, sz);
        this.glassGroup.add(sc);
      });
      this.glassGroup.position.set(0.99, bY + 1.74, 0);
      this.pcGroup.add(this.glassGroup);
      this.tagInteractive(this.glassPanel, 'action', 'panel', 'Glass Side Panel');

      // Internal component mount groups
      ['mb', 'cooler', 'ram', 'nvme', 'gpu', 'psu', 'cables'].forEach((k) => {
        const g = new THREE.Group();
        this.pcGroup.add(g);
        this.groups[k] = g;
      });
    }

    initMonitorAndPeripherals() {
      // Minimalist studio monitor positioned right beside the PC case
      this.monGroup = new THREE.Group();
      this.monGroup.position.set(1.55, 0.026, -1.10);
      this.scene.add(this.monGroup);

      this.monProcShell = new THREE.Group();
      const base = this.makeRBox(1.28, 0.038, 0.80, 0xb0b6be, 0.9, 0.25, 0.015);
      base.position.set(0, 0.019, 0.14);
      const arm = this.makeRBox(0.28, 1.48, 0.065, 0xb0b6be, 0.9, 0.25, 0.015);
      arm.position.set(0, 0.78, -0.24);
      const shell = this.makeRBox(3.48, 2.10, 0.10, 0xa8aeb6, 0.88, 0.26, 0.025);
      shell.position.set(0, 1.78, -0.028);
      this.monProcShell.add(base, arm, shell);
      this.monGroup.add(this.monProcShell);

      // Deep matte-black 4-sided recessed bezel frame so the display sits INSIDE the monitor, never like a sticker
      const bezelMat = new THREE.MeshStandardMaterial({ color: 0x0d0e11, metalness: 0.22, roughness: 0.42, envMapIntensity: 0.18 });
      const recessW = 3.24;
      const recessH = 1.90;
      const rimT = 0.075;
      const rimChin = 0.11;
      const rimD = 0.062;
      const bezelTop = this.makeRBox(recessW + rimT * 2, rimT, rimD, 0x0d0e11, 0.22, 0.42, 0.008, bezelMat);
      bezelTop.position.set(0, 1.78 + recessH / 2 + rimT / 2, 0.062);
      const bezelBot = this.makeRBox(recessW + rimT * 2, rimChin, rimD, 0x0d0e11, 0.22, 0.42, 0.008, bezelMat);
      bezelBot.position.set(0, 1.78 - recessH / 2 - rimChin / 2, 0.062);
      const bezelL = this.makeRBox(rimT, recessH, rimD, 0x0d0e11, 0.22, 0.42, 0.008, bezelMat);
      bezelL.position.set(-(recessW / 2 + rimT / 2), 1.78, 0.062);
      const bezelR = this.makeRBox(rimT, recessH, rimD, 0x0d0e11, 0.22, 0.42, 0.008, bezelMat);
      bezelR.position.set(recessW / 2 + rimT / 2, 1.78, 0.062);
      // Dark inner well behind the IPS panel (clears monitor_shell.glb Mon_FrontBezel front face at z=0.049)
      const innerWell = new THREE.Mesh(
        new THREE.PlaneGeometry(recessW + 0.02, recessH + 0.02),
        new THREE.MeshBasicMaterial({ color: 0x060708 }),
      );
      innerWell.position.set(0, 1.78, 0.052);
      this.monGroup.add(bezelTop, bezelBot, bezelL, bezelR, innerWell);

      // Subtle chin power indicator LED
      this.monitorLed = new THREE.Mesh(
        new THREE.BoxGeometry(0.11, 0.014, 0.01),
        new THREE.MeshBasicMaterial({ color: 0x8a6d3b }),
      );
      this.monitorLed.position.set(1.22, 1.78 - recessH / 2 - rimChin * 0.52, 0.096);
      this.monGroup.add(this.monitorLed);

      // Recessed IPS LCD screen (uses MeshStandardMaterial with subtle emissive map so it reacts softly to studio light)
      this.monitorScreenMat = new THREE.MeshStandardMaterial({
        map: this.monitorTexture,
        emissiveMap: this.monitorTexture,
        emissive: new THREE.Color(0xffffff),
        emissiveIntensity: 0.72,
        roughness: 0.32,
        metalness: 0.05,
        envMapIntensity: 0.12,
      });
      this.monitorScreenMesh = new THREE.Mesh(new THREE.PlaneGeometry(recessW, recessH), this.monitorScreenMat);
      this.monitorScreenMesh.position.set(0, 1.78, 0.058);
      this.monGroup.add(this.monitorScreenMesh);
      this.tagInteractive(this.monitorScreenMesh, 'action', 'monitor', 'Monitor');

      // Subtle anti-glare cover glass catching real studio room highlights (gives physical recessed depth!)
      const coverGlass = new THREE.Mesh(
        new THREE.PlaneGeometry(recessW + 0.01, recessH + 0.01),
        new THREE.MeshStandardMaterial({
          color: 0xe6edf7,
          transparent: true,
          opacity: 0.06,
          roughness: 0.10,
          metalness: 0.28,
          envMapIntensity: 0.45,
          depthWrite: false,
        }),
      );
      coverGlass.position.set(0, 1.78, 0.076);
      this.monGroup.add(coverGlass);

      // Sculpted 65% mechanical keyboard on felt mat in front of monitor
      this.kbGroup = new THREE.Group();
      this.kbGroup.position.set(1.20, 0.026, 1.05);
      this.scene.add(this.kbGroup);
      this.kbProc = this.makeRBox(2.50, 0.11, 0.88, 0x2a2d33, 0.7, 0.36, 0.02);
      this.kbProc.position.y = 0.06;
      this.kbGroup.add(this.kbProc);
      this.tagInteractive(this.kbProc, 'action', 'keyboard', 'Keyboard');

      // Sculpted wireless ergonomic mouse next to the keyboard
      this.mouseGroup = new THREE.Group();
      this.mouseGroup.position.set(3.05, 0.026, 1.08);
      this.scene.add(this.mouseGroup);
      this.mouseProc = this.makeRBox(0.56, 0.24, 0.92, 0x24262b, 0.2, 0.5, 0.09);
      this.mouseProc.position.y = 0.12;
      this.mouseGroup.add(this.mouseProc);
      this.tagInteractive(this.mouseProc, 'action', 'mouse', 'Mouse');

      // Minimalist matte gateway/router tucked subtly behind right corner of desk
      this.routerGroup = new THREE.Group();
      this.routerGroup.position.set(3.75, 0.026, -1.15);
      this.scene.add(this.routerGroup);
      this.routerProc = this.makeRBox(0.82, 0.34, 0.54, 0xd8d8d4, 0.08, 0.45, 0.06);
      this.routerProc.position.y = 0.17;
      this.routerGroup.add(this.routerProc);
      this.routerLed = new THREE.Mesh(
        new THREE.SphereGeometry(0.025, 10, 10),
        new THREE.MeshBasicMaterial({ color: 0x55585e }),
      );
      this.routerLed.position.set(0, 0.17, 0.28);
      this.routerGroup.add(this.routerLed);
      this.tagInteractive(this.routerProc, 'action', 'router', 'Network Gateway');

      // Clean DisplayPort cable running from PC rear to Monitor back
      const curve = new THREE.CatmullRomCurve3([
        new THREE.Vector3(-2.15, 1.68, -1.92),
        new THREE.Vector3(-1.1, 0.95, -2.25),
        new THREE.Vector3(0.45, 0.65, -2.05),
        new THREE.Vector3(1.55, 1.25, -1.35),
      ]);
      const dpCable = new THREE.Mesh(
        new THREE.TubeGeometry(curve, 24, 0.03, 8, false),
        new THREE.MeshStandardMaterial({ color: 0x16181c, roughness: 0.82, envMapIntensity: 0.1 }),
      );
      this.scene.add(dpCable);
    }

    loadBlenderModels() {
      if (!THREE.GLTFLoader) return;
      const loader = new THREE.GLTFLoader();
      const assets = [
        ['gpu', 'models/gpu_rtx.glb'],
        ['cooler', 'models/cooler_tower.glb'],
        ['ram', 'models/ram_ddr5.glb'],
        ['nvme', 'models/nvme_ssd.glb'],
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
                obj.castShadow = !this.safeMode;
                obj.receiveShadow = !this.safeMode;
                if (obj.material && obj.material.isMeshStandardMaterial) {
                  obj.material.envMapIntensity = (obj.material.metalness > 0.7) ? 0.48 : 0.14;
                }
                if (key === 'gpu' && obj.name === 'GPU_PCIe') obj.visible = false;
              }
            });
            this.glb[key] = gltf.scene;
            if (key === 'monitor') {
              this.monProcShell.visible = false;
              const m = gltf.scene.clone();
              this.monGroup.add(m);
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
      const m = new THREE.Mesh(
        new THREE.TubeGeometry(curve, 18, radius, 8, false),
        new THREE.MeshStandardMaterial({ color, roughness: 0.85, metalness: 0.04, envMapIntensity: 0.1 }),
      );
      group.add(m);
    }

    drawScreenVignette(g, w, h) {
      const grad = g.createRadialGradient(w / 2, h / 2, Math.min(w, h) * 0.34, w / 2, h / 2, Math.max(w, h) * 0.72);
      grad.addColorStop(0, 'rgba(0,0,0,0)');
      grad.addColorStop(1, 'rgba(0,0,0,0.34)');
      g.fillStyle = grad;
      g.fillRect(0, 0, w, h);
      g.strokeStyle = 'rgba(0,0,0,0.55)';
      g.lineWidth = 6;
      g.strokeRect(3, 3, w - 6, h - 6);
    }

    drawMinimalMonitorScreen(state) {
      const g = this.monitorCanvas.getContext('2d');
      const w = this.monitorCanvas.width;
      const h = this.monitorCanvas.height;
      const bg = g.createLinearGradient(0, 0, 0, h);
      if (state.poweredOn) {
        bg.addColorStop(0, '#14171c');
        bg.addColorStop(1, '#0d0f13');
      } else {
        bg.addColorStop(0, '#0a0b0e');
        bg.addColorStop(1, '#060709');
      }
      g.fillStyle = bg;
      g.fillRect(0, 0, w, h);

      if (!state.poweredOn) {
        g.fillStyle = '#6f7580';
        g.font = '500 17px -apple-system, sans-serif';
        g.textAlign = 'center';
        g.fillText('No Signal — press Power on PC case', w / 2, h / 2 + 6);
        g.textAlign = 'left';
        this.drawScreenVignette(g, w, h);
        this.monitorTexture.needsUpdate = true;
        return;
      }

      const hw = state.hw || {};
      g.fillStyle = '#eef0f4';
      g.font = '600 22px -apple-system, sans-serif';
      g.fillText(hw.vmName || 'IsoBox VM', 42, 68);

      g.fillStyle = '#8b909a';
      g.font = '13px ui-monospace, monospace';
      g.fillText('Waiting for guest display output…', 42, 98);

      g.strokeStyle = 'rgba(255,255,255,0.12)';
      g.lineWidth = 1;
      g.beginPath(); g.moveTo(42, 122); g.lineTo(w - 42, 122); g.stroke();

      const rows = [
        ['CPU', `${hw.cpuModel || 'max'} (${hw.cpuCores || 2} cores)`],
        ['Memory', `${hw.ramMb || 1024} MB`],
        ['Graphics', hw.vgaAdapter || 'STD_VGA'],
        ['Audio', hw.audioAdapter || 'AUTO'],
        ['Network', hw.networkAdapter || 'E1000E'],
        ['Storage', `${hw.storageBus || 'SATA_AHCI'} · ${hw.isoName || 'No ISO'}`],
        ['Accel', hw.hasKvm ? 'KVM Hardware' : 'Multi-thread TCG'],
      ];
      rows.forEach(([k, v], i) => {
        const y = 160 + i * 28;
        g.fillStyle = '#6f7580';
        g.font = '13px ui-monospace, monospace';
        g.fillText(k, 42, y);
        g.fillStyle = '#d8dbe0';
        g.fillText(String(v).slice(0, 38), 160, y);
      });
      this.drawScreenVignette(g, w, h);
      this.monitorTexture.needsUpdate = true;
    }

    sync(state) {
      const bY = this.baseY;
      this.spinFans = [];
      Object.values(this.groups).forEach((g) => this.clearGroup(g));

      // Matte ATX motherboard PCB
      const mbTex = window.WORKSHOP_TEXTURES
        ? window.WORKSHOP_TEXTURES.getMotherboardPcb({ id: 'atx_min', name: 'ATX', maker: 'IsoBox', chipset: 'Q35', form: 'ATX', color: 0x1a1d22, accent: 0x6b7280, socket: 'x86_64', ramType: 'DDR' })
        : null;
      const mb = new THREE.Mesh(
        RoundedBox(0.06, 2.04, 1.72, 1, 0.015),
        new THREE.MeshStandardMaterial({
          map: mbTex ? mbTex.map : null,
          bumpMap: mbTex ? mbTex.bumpMap : null,
          bumpScale: 0.015,
          color: mbTex ? 0xcfd3d8 : 0x1a1d22,
          roughness: 0.56,
          metalness: 0.18,
          envMapIntensity: 0.15,
        }),
      );
      mb.position.set(-0.41, bY + 1.88, -0.06);
      this.groups.mb.add(mb);

      // Matte-black CPU cooler tower (Blender GLB)
      if (this.glb.cooler) {
        const c = this.glb.cooler.clone();
        c.position.set(-0.36, bY + 2.34, -0.22);
        c.traverse((o) => { if (o.name && o.name.startsWith('FanRotor_')) this.spinFans.push(o); });
        this.groups.cooler.add(c);
      }

      // Low-profile DDR5 RAM sticks (Blender GLB)
      if (this.glb.ram) {
        [0.24, 0.40].forEach((rz) => {
          const r = this.glb.ram.clone();
          r.position.set(-0.39, bY + 2.34, rz);
          this.groups.ram.add(r);
        });
      }

      // Ribbed NVMe SSD (Blender GLB)
      if (this.glb.nvme) {
        const nv = this.glb.nvme.clone();
        nv.position.set(-0.39, bY + 1.86, -0.06);
        this.groups.nvme.add(nv);
      }

      // Founders-style minimal GPU (Blender GLB)
      if (this.glb.gpu) {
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

      // Minimal modular PSU (Blender GLB)
      if (this.glb.psu) {
        const p = this.glb.psu.clone();
        p.position.set(-0.08, bY + 0.42, -0.96);
        this.groups.psu.add(p);
      }

      // Clean non-clipping matte braided cables routed cleanly over the PSU shroud
      this.drawCable(this.groups.cables, [[-0.28, bY + 2.02, 0.72], [-0.14, bY + 1.85, 0.90], [-0.18, bY + 1.12, 0.92], [-0.22, bY + 0.76, 0.78]], 0.042, 0x1a1c20);
      this.drawCable(this.groups.cables, [[-0.36, bY + 2.86, -0.58], [-0.40, bY + 2.98, -0.98], [-0.42, bY + 2.15, -1.16], [-0.42, bY + 0.76, -1.12]], 0.030, 0x1a1c20);
      this.drawCable(this.groups.cables, [[0.20, bY + 1.48, -0.02], [0.34, bY + 1.24, 0.14], [0.24, bY + 0.92, 0.18], [0.14, bY + 0.76, 0.12]], 0.034, 0x1a1c20);

      // Update power ring LED, interior task light, screen backlight, chin LED, and gateway LED
      this.pwrRingMat.color.setHex(state.poweredOn ? 0xf2f0eb : 0x5c616b);
      this.caseLight.intensity = state.poweredOn ? 1.55 : 0.0;
      if (this.screenLight) this.screenLight.intensity = state.poweredOn ? 0.78 : 0.0;
      if (this.monitorScreenMat) this.monitorScreenMat.emissiveIntensity = state.poweredOn ? 0.85 : 0.22;
      if (this.monitorLed) this.monitorLed.material.color.setHex(state.poweredOn ? 0xe6edf7 : 0x8a6d3b);
      const netOn = state.hw && state.hw.networkAdapter !== 'NONE';
      this.routerLed.material.color.setHex(state.poweredOn && netOn ? 0x5bb98c : 0x4f535b);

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
      this.mouseLock = false;
      this.mouseTargetPos = { x: 3.05, z: 1.08 };
      this.lastTapTime = 0;
      this.longPressTimer = null;
      this.longPressFired = false;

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
        this.camera.position.set(portrait ? 2.2 : 1.5, 2.35, portrait ? 3.2 : 1.65);
        this.controls.target.set(-2.25, 1.85, -0.35);
      } else if (name === 'screen') {
        this.camera.position.set(1.55, 1.82, portrait ? 4.9 : 2.35);
        this.controls.target.set(1.55, 1.78, -1.10);
      } else if (name === 'rear') {
        this.camera.position.set(-2.2, 2.5, -5.8);
        this.controls.target.set(-0.6, 1.6, -0.6);
      } else {
        // Compute exact distance from viewport aspect so the entire desk fits cleanly on any phone!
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

      // Smooth glass panel open/close
      this.glassGroup.visible = !st.sidePanelOpen;

      // Physical button travel animations
      if (this.powerPressAnim > 0) this.powerPressAnim = Math.max(0, this.powerPressAnim - dt * 5.5);
      this.powerBtnMesh.position.y = this.powerBtnRestY - Math.sin(this.powerPressAnim * Math.PI) * 0.036;

      if (this.resetPressAnim > 0) this.resetPressAnim = Math.max(0, this.resetPressAnim - dt * 6.0);
      this.resetBtnMesh.position.y = this.resetBtnRestY - Math.sin(this.resetPressAnim * Math.PI) * 0.028;

      if (this.kbPressAnim > 0) this.kbPressAnim = Math.max(0, this.kbPressAnim - dt * 9.0);
      this.kbGroup.position.y = 0.026 - Math.sin(this.kbPressAnim * Math.PI) * 0.018;

      if (this.mouseClickAnim > 0) this.mouseClickAnim = Math.max(0, this.mouseClickAnim - dt * 9.0);
      this.mouseGroup.position.y = 0.026 - Math.sin(this.mouseClickAnim * Math.PI) * 0.012;

      // Gently glide the 3D wireless mouse across the felt mat synced to live pointer movement
      if (this.mouseTargetPos) {
        this.mouseGroup.position.x += (this.mouseTargetPos.x - this.mouseGroup.position.x) * Math.min(1, dt * 10);
        this.mouseGroup.position.z += (this.mouseTargetPos.z - this.mouseGroup.position.z) * Math.min(1, dt * 10);
      }

      // Smooth realistic fan ramp-up & coast-down synced with Web Audio!
      const targetSpeed = st.poweredOn ? 11.5 : 0.0;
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
