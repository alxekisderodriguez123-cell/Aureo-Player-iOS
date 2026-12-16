import { EqualizerConfig } from './types';
import { EQ_FREQUENCIES } from './data/catalog';

const BAND_HZ = [60, 170, 310, 600, 1000, 3000, 6000, 12000, 14000, 16000];

const SCALES: number[][] = [
  [220, 261.63, 293.66, 329.63, 392.0, 440.0, 523.25], // Night Dreams (Am9)
  [196.0, 246.94, 293.66, 329.63, 392.0, 493.88, 587.33], // Skyborn (Gmaj7)
  [174.61, 207.65, 261.63, 311.13, 349.23, 415.3, 523.25], // Neon Lights (Fm7)
  [164.81, 196.0, 246.94, 293.66, 329.63, 392.0, 493.88], // Beyond the Stars (Em7)
  [261.63, 311.13, 392.0, 466.16, 523.25, 622.25, 783.99], // Galaxy Ride (Cm9)
  [146.83, 174.61, 220.0, 261.63, 293.66, 349.23, 440.0], // Harbor Echoes (Dm7)
];

class LumaAudioEngine {
  private ctx: AudioContext | null = null;
  private analyser: AnalyserNode | null = null;
  private masterGain: GainNode | null = null;
  private eqFilters: BiquadFilterNode[] = [];
  private bassFilter: BiquadFilterNode | null = null;
  private dryGain: GainNode | null = null;
  private wetDelay: DelayNode | null = null;
  private wetGain: GainNode | null = null;

  private mediaEl: HTMLAudioElement | null = null;
  private mediaSource: MediaElementAudioSourceNode | null = null;
  private videoSourceMap = new WeakMap<HTMLVideoElement, MediaElementAudioSourceNode>();

  private synthTimer: number | null = null;
  private synthStep = 0;
  private synthSeed = 0;
  private synthPlaying = false;

  private freqData = new Uint8Array(512);
  private waveData = new Uint8Array(512);

  ensureGraph(): AudioContext {
    if (!this.ctx) {
      const AudioCtx = window.AudioContext || (window as unknown as { webkitAudioContext: typeof AudioContext }).webkitAudioContext;
      this.ctx = new AudioCtx();

      this.analyser = this.ctx.createAnalyser();
      this.analyser.fftSize = 1024;
      this.analyser.smoothingTimeConstant = 0.78;
      this.freqData = new Uint8Array(this.analyser.frequencyBinCount);
      this.waveData = new Uint8Array(this.analyser.fftSize);

      this.masterGain = this.ctx.createGain();
      this.masterGain.gain.value = 0.85;

      this.bassFilter = this.ctx.createBiquadFilter();
      this.bassFilter.type = 'lowshelf';
      this.bassFilter.frequency.value = 95;
      this.bassFilter.gain.value = 3;

      this.eqFilters = BAND_HZ.map((freq, idx) => {
        const filter = this.ctx!.createBiquadFilter();
        filter.type = idx === 0 ? 'lowshelf' : idx === EQ_FREQUENCIES.length - 1 ? 'highshelf' : 'peaking';
        filter.frequency.value = freq;
        filter.Q.value = 1.4;
        filter.gain.value = 0;
        return filter;
      });

      this.dryGain = this.ctx.createGain();
      this.dryGain.gain.value = 1;
      this.wetDelay = this.ctx.createDelay(0.1);
      this.wetDelay.delayTime.value = 0.018;
      this.wetGain = this.ctx.createGain();
      this.wetGain.gain.value = 0.15;

      // Chain: eqFilters -> bassFilter -> (dry + 3D delay wet) -> masterGain -> analyser -> destination
      for (let i = 0; i < this.eqFilters.length - 1; i++) {
        this.eqFilters[i].connect(this.eqFilters[i + 1]);
      }
      this.eqFilters[this.eqFilters.length - 1].connect(this.bassFilter);

      this.bassFilter.connect(this.dryGain);
      this.bassFilter.connect(this.wetDelay);
      this.wetDelay.connect(this.wetGain);

      this.dryGain.connect(this.masterGain);
      this.wetGain.connect(this.masterGain);

      this.masterGain.connect(this.analyser);
      this.analyser.connect(this.ctx.destination);
    }

    if (this.ctx.state === 'suspended') {
      void this.ctx.resume();
    }
    return this.ctx;
  }

  private getInputNode(): AudioNode {
    this.ensureGraph();
    return this.eqFilters[0];
  }

  attachAudioElement(audio: HTMLAudioElement) {
    const ctx = this.ensureGraph();
    if (this.mediaEl !== audio) {
      this.mediaEl = audio;
      this.mediaSource = ctx.createMediaElementSource(audio);
      this.mediaSource.connect(this.getInputNode());
    }
  }

  attachVideoElement(video: HTMLVideoElement) {
    const ctx = this.ensureGraph();
    if (!this.videoSourceMap.has(video)) {
      const src = ctx.createMediaElementSource(video);
      src.connect(this.getInputNode());
      this.videoSourceMap.set(video, src);
    }
  }

  setVolume(vol: number) {
    this.ensureGraph();
    if (this.masterGain && this.ctx) {
      this.masterGain.gain.setTargetAtTime(Math.max(0, Math.min(1, vol)), this.ctx.currentTime, 0.02);
    }
  }

  rampGain(fromVol: number, toVol: number, durationSec: number) {
    this.ensureGraph();
    if (!this.masterGain || !this.ctx) return;
    const now = this.ctx.currentTime;
    const clampedFrom = Math.max(0.001, Math.min(1, fromVol));
    const clampedTo = Math.max(0.001, Math.min(1, toVol));
    this.masterGain.gain.cancelScheduledValues(now);
    this.masterGain.gain.setValueAtTime(clampedFrom, now);
    this.masterGain.gain.linearRampToValueAtTime(clampedTo, now + Math.max(0.08, durationSec));
  }

  applyEqualizer(config: EqualizerConfig) {
    if (!this.ctx) return;
    const now = this.ctx.currentTime;
    this.eqFilters.forEach((filter, idx) => {
      const target = config.enabled ? (config.bandsDb[idx] ?? 0) : 0;
      filter.gain.setTargetAtTime(target, now, 0.03);
    });
    if (this.bassFilter) {
      const bassDb = config.enabled ? (config.bassBoost / 100) * 10 : 0;
      this.bassFilter.gain.setTargetAtTime(bassDb, now, 0.03);
    }
    if (this.wetGain) {
      const wetAmt = config.enabled ? (config.effect3D / 100) * 0.42 : 0;
      this.wetGain.gain.setTargetAtTime(wetAmt, now, 0.03);
    }
  }

  startSynth(seed: number) {
    this.stopSynth();
    this.ensureGraph();
    this.synthSeed = seed % SCALES.length;
    this.synthPlaying = true;
    this.playSynthTick();
    this.synthTimer = window.setInterval(() => {
      if (this.synthPlaying) {
        this.playSynthTick();
      }
    }, 460);
  }

  stopSynth() {
    this.synthPlaying = false;
    if (this.synthTimer !== null) {
      clearInterval(this.synthTimer);
      this.synthTimer = null;
    }
  }

  private playSynthTick() {
    if (!this.ctx) return;
    const now = this.ctx.currentTime;
    const scale = SCALES[this.synthSeed];
    const input = this.getInputNode();

    // Melodic glass pluck every step
    const noteFreq = scale[(this.synthStep * 2 + (this.synthStep % 3)) % scale.length];
    const osc = this.ctx.createOscillator();
    const gain = this.ctx.createGain();
    osc.type = this.synthStep % 4 === 0 ? 'triangle' : 'sine';
    osc.frequency.setValueAtTime(noteFreq, now);
    gain.gain.setValueAtTime(0.001, now);
    gain.gain.exponentialRampToValueAtTime(0.14, now + 0.03);
    gain.gain.exponentialRampToValueAtTime(0.001, now + 0.44);
    osc.connect(gain);
    gain.connect(input);
    osc.start(now);
    osc.stop(now + 0.45);

    // Warm sub bass + pad chord every 4 steps
    if (this.synthStep % 4 === 0) {
      const root = scale[(this.synthStep / 4) % 4] * 0.5;
      const bassOsc = this.ctx.createOscillator();
      const bassGain = this.ctx.createGain();
      bassOsc.type = 'sine';
      bassOsc.frequency.setValueAtTime(root, now);
      bassGain.gain.setValueAtTime(0.001, now);
      bassGain.gain.exponentialRampToValueAtTime(0.24, now + 0.06);
      bassGain.gain.exponentialRampToValueAtTime(0.001, now + 1.65);
      bassOsc.connect(bassGain);
      bassGain.connect(input);
      bassOsc.start(now);
      bassOsc.stop(now + 1.7);

      // Soft shimmer fifth
      const fifthOsc = this.ctx.createOscillator();
      const fifthGain = this.ctx.createGain();
      fifthOsc.type = 'triangle';
      fifthOsc.frequency.setValueAtTime(root * 3, now);
      fifthGain.gain.setValueAtTime(0.001, now);
      fifthGain.gain.exponentialRampToValueAtTime(0.06, now + 0.25);
      fifthGain.gain.exponentialRampToValueAtTime(0.001, now + 1.75);
      fifthOsc.connect(fifthGain);
      fifthGain.connect(input);
      fifthOsc.start(now);
      fifthOsc.stop(now + 1.8);
    }

    this.synthStep++;
  }

  sampleVisualizer(): { spectrum: number[]; waveform: number[] } {
    if (!this.analyser) {
      return {
        spectrum: new Array(32).fill(0),
        waveform: new Array(64).fill(0),
      };
    }

    this.analyser.getByteFrequencyData(this.freqData);
    this.analyser.getByteTimeDomainData(this.waveData);

    const bands = 32;
    const spectrum = new Array<number>(bands);
    const usableBins = Math.min(220, this.freqData.length);
    for (let i = 0; i < bands; i++) {
      const start = Math.floor((i / bands) * usableBins);
      const end = Math.max(start + 1, Math.floor(((i + 1) / bands) * usableBins));
      let sum = 0;
      for (let k = start; k < end; k++) {
        sum += this.freqData[k];
      }
      spectrum[i] = Math.min(1, sum / ((end - start) * 255));
    }

    const waveSamples = 64;
    const waveform = new Array<number>(waveSamples);
    const step = Math.floor(this.waveData.length / waveSamples);
    for (let i = 0; i < waveSamples; i++) {
      waveform[i] = (this.waveData[i * step] - 128) / 128;
    }

    return { spectrum, waveform };
  }
}

export const audioEngine = new LumaAudioEngine();
