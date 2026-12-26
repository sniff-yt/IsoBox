// IsoBox Workbench — Real-Time Web Audio Foley & Acoustic Engine
// Synthesizes crisp physical tactile sounds with zero external audio files:
//   - Physical power button click (dual microswitch transient + chassis thump)
//   - Reset switch click (higher crisp tact switch)
//   - Motherboard piezo POST beep & error beep codes
//   - Continuous fan airflow whoosh + dual-bearing hum scaled smoothly to live RPM
//   - Mechanical PBT keyboard clack (randomized per keypress)
//   - Omron-style mouse microswitch click / double-click
//   - Component seat / RAM latch / GPU PCIe / glass panel slide / cable plug
//   - Subtle SSD/HDD activity tick
(function () {
  class WorkshopAudio {
    constructor() {
      this.ctx = null;
      this.master = null;
      this.muted = false;
      this.fanGain = null;
      this.fanFilter = null;
      this.bearingOsc = null;
      this.bearingGain = null;
      this.noiseBuf = null;
      this.currentFanLevel = 0;
    }

    ensure() {
      if (this.muted) return null;
      if (!this.ctx) {
        const AC = window.AudioContext || window.webkitAudioContext;
        if (!AC) return null;
        this.ctx = new AC();
        this.master = this.ctx.createGain();
        this.master.gain.value = 0.72;
        this.master.connect(this.ctx.destination);
        this.noiseBuf = this._makeNoiseBuffer(2.0);
        this._initFanLoop();
      }
      if (this.ctx.state === 'suspended') {
        this.ctx.resume().catch(() => {});
      }
      return this.ctx;
    }

    setMuted(m) {
      this.muted = Boolean(m);
      if (this.master && this.ctx) {
        this.master.gain.setTargetAtTime(this.muted ? 0 : 0.72, this.ctx.currentTime, 0.04);
      }
    }

    toggleMute() {
      this.setMuted(!this.muted);
      return this.muted;
    }

    _makeNoiseBuffer(seconds) {
      const len = Math.floor(this.ctx.sampleRate * seconds);
      const buf = this.ctx.createBuffer(1, len, this.ctx.sampleRate);
      const d = buf.getChannelData(0);
      let b0 = 0, b1 = 0, b2 = 0;
      for (let i = 0; i < len; i++) {
        const white = Math.random() * 2 - 1;
        // Soft pink/brown tilt for realistic airflow
        b0 = 0.997 * b0 + white * 0.029;
        b1 = 0.985 * b1 + white * 0.032;
        b2 = 0.950 * b2 + white * 0.048;
        d[i] = Math.max(-1, Math.min(1, (b0 + b1 + b2 + white * 0.08) * 1.8));
      }
      return buf;
    }

    _initFanLoop() {
      const src = this.ctx.createBufferSource();
      src.buffer = this.noiseBuf;
      src.loop = true;

      this.fanFilter = this.ctx.createBiquadFilter();
      this.fanFilter.type = 'bandpass';
      this.fanFilter.frequency.value = 340;
      this.fanFilter.Q.value = 0.85;

      this.fanGain = this.ctx.createGain();
      this.fanGain.gain.value = 0.0;

      src.connect(this.fanFilter);
      this.fanFilter.connect(this.fanGain);
      this.fanGain.connect(this.master);
      src.start();

      // Subtle PWM motor bearing hum
      this.bearingOsc = this.ctx.createOscillator();
      this.bearingOsc.type = 'triangle';
      this.bearingOsc.frequency.value = 84;
      this.bearingGain = this.ctx.createGain();
      this.bearingGain.gain.value = 0.0;
      const bFilter = this.ctx.createBiquadFilter();
      bFilter.type = 'lowpass';
      bFilter.frequency.value = 180;
      this.bearingOsc.connect(bFilter);
      bFilter.connect(this.bearingGain);
      this.bearingGain.connect(this.master);
      this.bearingOsc.start();
    }

    // Smoothly ramp fan acoustics (0 = off, 0.35 = quiet idle, 0.85 = full load/turbo)
    setFanLevel(level) {
      this.currentFanLevel = Math.max(0, Math.min(1, level));
      if (!this.ctx || !this.fanGain || !this.fanFilter) return;
      const t = this.ctx.currentTime;
      const tc = level > 0.05 ? 0.55 : 0.95; // faster spin-up, gradual coast-down
      this.fanGain.gain.setTargetAtTime(this.currentFanLevel * 0.22, t, tc);
      this.fanFilter.frequency.setTargetAtTime(220 + this.currentFanLevel * 620, t, tc);
      this.bearingGain.gain.setTargetAtTime(this.currentFanLevel * 0.032, t, tc);
      this.bearingOsc.frequency.setTargetAtTime(64 + this.currentFanLevel * 58, t, tc);
    }

    _clickBurst(freq, dur, gainVal, delaySec = 0, q = 3.0) {
      const ctx = this.ensure();
      if (!ctx) return;
      const t = ctx.currentTime + delaySec;
      const src = ctx.createBufferSource();
      src.buffer = this.noiseBuf;
      const f = ctx.createBiquadFilter();
      f.type = 'bandpass';
      f.frequency.value = freq;
      f.Q.value = q;
      const g = ctx.createGain();
      g.gain.setValueAtTime(0.0001, t);
      g.gain.linearRampToValueAtTime(gainVal, t + 0.002);
      g.gain.exponentialRampToValueAtTime(0.0001, t + dur);
      src.connect(f);
      f.connect(g);
      g.connect(this.master);
      src.start(t, Math.random() * 0.8, dur + 0.02);
    }

    _tone(freq, dur, gainVal, type = 'triangle', delaySec = 0) {
      const ctx = this.ensure();
      if (!ctx) return;
      const t = ctx.currentTime + delaySec;
      const osc = ctx.createOscillator();
      osc.type = type;
      osc.frequency.setValueAtTime(freq, t);
      const g = ctx.createGain();
      g.gain.setValueAtTime(0.0001, t);
      g.gain.linearRampToValueAtTime(gainVal, t + 0.004);
      g.gain.exponentialRampToValueAtTime(0.0001, t + dur);
      osc.connect(g);
      g.connect(this.master);
      osc.start(t);
      osc.stop(t + dur + 0.02);
    }

    // Physical PC case power button (press snap + chassis thud + spring release)
    playPowerButton(turningOn) {
      this._clickBurst(1800, 0.035, 0.55, 0, 2.2);
      this._tone(turningOn ? 112 : 84, 0.065, 0.22, 'sine', 0.004);
      this._clickBurst(2600, 0.022, 0.34, 0.075, 2.8);
      if (turningOn) {
        // Initial brief power relay click inside PSU
        this._clickBurst(950, 0.018, 0.28, 0.19, 3.6);
      }
    }

    // Smaller tactile reset button snap
    playResetButton() {
      this._clickBurst(2800, 0.024, 0.42, 0, 3.2);
      this._clickBurst(3400, 0.016, 0.24, 0.055, 3.8);
    }

    // Authentic motherboard piezo speaker POST beep (single short OK or error code)
    playPostBeep(status) {
      if (status === 'OK') {
        this._tone(920, 0.095, 0.11, 'square', 0.55);
      } else {
        // Error: 1 long + 2 short
        this._tone(820, 0.28, 0.11, 'square', 0.45);
        this._tone(820, 0.09, 0.11, 'square', 0.85);
        this._tone(820, 0.09, 0.11, 'square', 1.02);
      }
    }

    // Mechanical PBT keyboard keystroke (randomized thock)
    playKeyClack() {
      const r = 0.86 + Math.random() * 0.28;
      this._clickBurst(2100 * r, 0.026, 0.38, 0, 2.1);
      this._tone(215 * r, 0.032, 0.10, 'triangle', 0);
      this._clickBurst(3100 * r, 0.016, 0.16, 0.038, 2.6);
    }

    // Omron-style mouse microswitch click
    playMouseClick(isDouble = false) {
      this._clickBurst(2450, 0.018, 0.36, 0, 3.0);
      this._clickBurst(3200, 0.012, 0.18, 0.028, 3.5);
      if (isDouble) {
        this._clickBurst(2500, 0.018, 0.34, 0.11, 3.0);
        this._clickBurst(3250, 0.012, 0.16, 0.138, 3.5);
      }
    }

    // Side glass panel slide / metallic latch
    playGlassPanel(opening) {
      this._clickBurst(opening ? 1300 : 880, 0.09, 0.24, 0, 1.4);
      this._tone(opening ? 140 : 95, 0.08, 0.15, 'sine', 0.03);
    }

    // Installing / removing hardware (CPU / RAM / GPU / SSD / Network / Cable)
    playInstall(kind) {
      if (kind === 'ram' || kind === 'pcie') {
        this._clickBurst(1600, 0.028, 0.36, 0, 2.6);
        this._clickBurst(2300, 0.022, 0.28, 0.06, 3.2);
      } else {
        this._tone(160, 0.055, 0.16, 'sine', 0);
        this._clickBurst(1900, 0.025, 0.32, 0.015, 2.5);
      }
    }

    // Soft monitor relay click
    playMonitorClick() {
      this._clickBurst(1550, 0.02, 0.25, 0, 3.2);
    }

    // Soft HDD / disk seek tick
    playDiskTick() {
      this._clickBurst(980, 0.014, 0.09, 0, 4.0);
    }
  }

  window.WORKSHOP_AUDIO = new WorkshopAudio();
})();
