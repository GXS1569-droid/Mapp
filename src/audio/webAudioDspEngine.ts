import {
  AudioEffectsState,
  EqualizerState,
  MAX_PARAMETRIC_BANDS,
  ParametricFilterType,
  TEN_BAND_FREQUENCIES,
  createDefaultEffectsState,
} from '../types/auralis';
import {
  GLOBAL_BASS_FREQ_HZ,
  GLOBAL_TREBLE_FREQ_HZ,
  computeGraphicEqQ,
} from './biquadMath';

export function mapFilterType(type: ParametricFilterType): BiquadFilterType {
  switch (type) {
    case 'LOW_SHELF':
      return 'lowshelf';
    case 'HIGH_SHELF':
      return 'highshelf';
    case 'LOW_PASS':
      return 'lowpass';
    case 'HIGH_PASS':
      return 'highpass';
    case 'BAND_PASS':
      return 'bandpass';
    case 'NOTCH':
      return 'notch';
    case 'PEAKING':
    default:
      return 'peaking';
  }
}

function finiteNum(value: number | undefined | null, fallback: number): number {
  return typeof value === 'number' && Number.isFinite(value) ? value : fallback;
}

function clampFinite(
  value: number | undefined | null,
  min: number,
  max: number,
  fallback: number
): number {
  const safe = finiteNum(value, fallback);
  return Math.min(Math.max(safe, min), max);
}

function safeSetTarget(
  param: AudioParam,
  value: number | undefined | null,
  startTime: number,
  timeConstant: number,
  fallback = 0
): void {
  const safeVal = finiteNum(value, fallback);
  const safeTime = finiteNum(startTime, 0);
  const safeTau = Math.max(0.001, finiteNum(timeConstant, 0.015));
  param.setTargetAtTime(safeVal, safeTime, safeTau);
}

function dbToLin(db: number | undefined | null): number {
  const safeDb = clampFinite(db, -60, 36, 0);
  const lin = Math.pow(10, safeDb / 20);
  return Number.isFinite(lin) ? lin : 1.0;
}

/**
 * Converts linear Q factor to the unit expected by Web Audio's `BiquadFilterNode.Q`:
 * - `lowpass` and `highpass` specify Q in dB (`20 * log10(Q_linear)`).
 * - `peaking`, `bandpass`, and `notch` specify linear Q.
 * - `lowshelf` and `highshelf` ignore Q in the W3C spec.
 */
function toWebAudioQ(type: ParametricFilterType, qLinear: number): number {
  const clampedQ = clampFinite(qLinear, 0.1, 20, 1.0);
  if (type === 'LOW_PASS' || type === 'HIGH_PASS') {
    return 20 * Math.log10(clampedQ);
  }
  return clampedQ;
}

export function mapWebAudioQ(type: ParametricFilterType, qLinear: number): number {
  return toWebAudioQ(type, qLinear);
}

/**
 * Generates a real stereo damped impulse response for Web Audio ConvolverNode
 * matching Room Size, Decay Time (s), and High-Frequency Damping.
 */
function buildReverbImpulseResponse(
  ctx: AudioContext,
  roomSize: number,
  decaySeconds: number,
  damping: number
): AudioBuffer {
  const sr = ctx.sampleRate;
  const clampedRoom = clampFinite(roomSize, 0.05, 1.0, 0.45);
  const clampedDecay = clampFinite(decaySeconds, 0.2, 6.0, 1.4);
  const clampedDamping = clampFinite(damping, 0.0, 1.0, 0.4);
  const length = Math.max(128, Math.floor(sr * clampedDecay));
  const buffer = ctx.createBuffer(2, length, sr);

  const sizeFactor = 0.65 + clampedRoom * 0.55;
  const dampCoeff = 0.15 + clampedDamping * 0.78;

  for (let ch = 0; ch < 2; ch++) {
    const data = buffer.getChannelData(ch);
    let lp = 0;
    // Deterministic PRNG per channel for repeatable stereo decorrelation
    let seed = ch === 0 ? 0x12345678 : 0x87654321;
    for (let i = 0; i < length; i++) {
      seed = (seed * 1664525 + 1013904223) >>> 0;
      const white = (seed / 0xffffffff) * 2 - 1;
      const t = i / length;
      const env = Math.pow(1 - t, 2.4 / sizeFactor) * Math.exp((-3.5 * t) / sizeFactor);
      lp = lp * dampCoeff + white * (1 - dampCoeff);
      data[i] = lp * env * 0.45;
    }
  }
  return buffer;
}

/**
 * Real-time Web Audio API DSP graph chaining:
 * EQ (Persistent Stereo Bank: Preamp -> Bass/Treble -> 10-Band Graphic -> 12-Band Parametric)
 * -> Effects Engine (Preamp -> Bass/Treble Shelves -> Channel Swap / Phase Invert / Mono /
 *    M-S Stereo Width / Crossfeed / Balance + L-R Trim -> DynamicsCompressorNode + Makeup ->
 *    Pre-Delay + ConvolverNode Algorithmic Reverb Wet/Dry -> Output Gain -> Brickwall Limiter).
 *
 * Zero node destruction on live EQ updates (glitch-free `setTargetAtTime` ramping) and
 * transparent output ceiling protection even when Effects Master is bypassed.
 */
export class WebAudioDspEngine {
  private ctx: AudioContext | null = null;
  private attachedEl: HTMLAudioElement | null = null;
  private sourceNode: MediaElementAudioSourceNode | null = null;

  // Persistent EQ stage
  private eqPreampGain: GainNode | null = null;
  private eqSplitter: ChannelSplitterNode | null = null;
  private eqMerger: ChannelMergerNode | null = null;
  private eqBassL: BiquadFilterNode | null = null;
  private eqBassR: BiquadFilterNode | null = null;
  private eqTrebleL: BiquadFilterNode | null = null;
  private eqTrebleR: BiquadFilterNode | null = null;
  private eqGraphicL: BiquadFilterNode[] = [];
  private eqGraphicR: BiquadFilterNode[] = [];
  private eqParametricL: BiquadFilterNode[] = [];
  private eqParametricR: BiquadFilterNode[] = [];

  // Effects stage
  private fxPreampGain: GainNode | null = null;
  private fxBassShelf: BiquadFilterNode | null = null;
  private fxTrebleShelf: BiquadFilterNode | null = null;

  // Stereo matrix stage
  private fxSplitter: ChannelSplitterNode | null = null;
  private swapLL: GainNode | null = null;
  private swapRL: GainNode | null = null;
  private swapLR: GainNode | null = null;
  private swapRR: GainNode | null = null;
  private preSumL: GainNode | null = null;
  private preSumR: GainNode | null = null;
  private midSumL: GainNode | null = null;
  private midSumR: GainNode | null = null;
  private sideSumL: GainNode | null = null;
  private sideSumR: GainNode | null = null;
  private midBus: GainNode | null = null;
  private sideBus: GainNode | null = null;
  private outFromMidL: GainNode | null = null;
  private outFromSideL: GainNode | null = null;
  private outFromMidR: GainNode | null = null;
  private outFromSideR: GainNode | null = null;
  private crossfeedLpL: BiquadFilterNode | null = null;
  private crossfeedLpR: BiquadFilterNode | null = null;
  private crossfeedGainL: GainNode | null = null;
  private crossfeedGainR: GainNode | null = null;
  private trimGainL: GainNode | null = null;
  private trimGainR: GainNode | null = null;
  private fxMerger: ChannelMergerNode | null = null;

  // Compressor + Reverb + Output Gain + Brickwall Limiter
  private compressor: DynamicsCompressorNode | null = null;
  private makeupGain: GainNode | null = null;
  private dryGain: GainNode | null = null;
  private reverbPreDelay: DelayNode | null = null;
  private convolver: ConvolverNode | null = null;
  private wetGain: GainNode | null = null;
  private mixBus: GainNode | null = null;
  private outputGain: GainNode | null = null;
  private limiter: DynamicsCompressorNode | null = null;
  private analyser: AnalyserNode | null = null;

  private lastReverbSignature = '';

  attachMediaElement(audioEl: HTMLAudioElement): void {
    if (!this.ctx) {
      this.ctx = new AudioContext();
    }
    if (this.attachedEl === audioEl && this.sourceNode) return;
    if (this.sourceNode) return; // MediaElementAudioSourceNode can only be created once per element

    this.attachedEl = audioEl;
    const ctx = this.ctx;

    this.sourceNode = ctx.createMediaElementSource(audioEl);
    this.eqPreampGain = ctx.createGain();
    this.eqSplitter = ctx.createChannelSplitter(2);
    this.eqMerger = ctx.createChannelMerger(2);

    // Persistent EQ chain per channel (Bass -> Treble -> 10 Graphic -> 12 Parametric)
    this.eqBassL = ctx.createBiquadFilter();
    this.eqBassL.type = 'lowshelf';
    this.eqBassL.frequency.value = GLOBAL_BASS_FREQ_HZ;
    this.eqBassL.gain.value = 0;

    this.eqBassR = ctx.createBiquadFilter();
    this.eqBassR.type = 'lowshelf';
    this.eqBassR.frequency.value = GLOBAL_BASS_FREQ_HZ;
    this.eqBassR.gain.value = 0;

    this.eqTrebleL = ctx.createBiquadFilter();
    this.eqTrebleL.type = 'highshelf';
    this.eqTrebleL.frequency.value = GLOBAL_TREBLE_FREQ_HZ;
    this.eqTrebleL.gain.value = 0;

    this.eqTrebleR = ctx.createBiquadFilter();
    this.eqTrebleR.type = 'highshelf';
    this.eqTrebleR.frequency.value = GLOBAL_TREBLE_FREQ_HZ;
    this.eqTrebleR.gain.value = 0;

    this.eqGraphicL = TEN_BAND_FREQUENCIES.map((freq) => {
      const f = ctx.createBiquadFilter();
      f.type = 'peaking';
      f.frequency.value = freq;
      f.Q.value = computeGraphicEqQ(freq, ctx.sampleRate);
      f.gain.value = 0;
      return f;
    });
    this.eqGraphicR = TEN_BAND_FREQUENCIES.map((freq) => {
      const f = ctx.createBiquadFilter();
      f.type = 'peaking';
      f.frequency.value = freq;
      f.Q.value = computeGraphicEqQ(freq, ctx.sampleRate);
      f.gain.value = 0;
      return f;
    });

    this.eqParametricL = Array.from({ length: MAX_PARAMETRIC_BANDS }, () => {
      const f = ctx.createBiquadFilter();
      f.type = 'peaking';
      f.frequency.value = 1000;
      f.Q.value = 1.0;
      f.gain.value = 0;
      return f;
    });
    this.eqParametricR = Array.from({ length: MAX_PARAMETRIC_BANDS }, () => {
      const f = ctx.createBiquadFilter();
      f.type = 'peaking';
      f.frequency.value = 1000;
      f.Q.value = 1.0;
      f.gain.value = 0;
      return f;
    });

    const leftChain: AudioNode[] = [
      this.eqBassL,
      this.eqTrebleL,
      ...this.eqGraphicL,
      ...this.eqParametricL,
    ];
    const rightChain: AudioNode[] = [
      this.eqBassR,
      this.eqTrebleR,
      ...this.eqGraphicR,
      ...this.eqParametricR,
    ];

    this.sourceNode.connect(this.eqPreampGain);
    this.eqPreampGain.connect(this.eqSplitter);

    this.eqSplitter.connect(leftChain[0], 0);
    for (let i = 0; i < leftChain.length - 1; i++) {
      leftChain[i].connect(leftChain[i + 1]);
    }
    leftChain[leftChain.length - 1].connect(this.eqMerger, 0, 0);

    this.eqSplitter.connect(rightChain[0], 1);
    for (let i = 0; i < rightChain.length - 1; i++) {
      rightChain[i].connect(rightChain[i + 1]);
    }
    rightChain[rightChain.length - 1].connect(this.eqMerger, 0, 1);

    // Effects front-end + stereo matrix
    this.fxPreampGain = ctx.createGain();
    this.fxBassShelf = ctx.createBiquadFilter();
    this.fxBassShelf.type = 'lowshelf';
    this.fxTrebleShelf = ctx.createBiquadFilter();
    this.fxTrebleShelf.type = 'highshelf';

    this.fxSplitter = ctx.createChannelSplitter(2);
    this.swapLL = ctx.createGain();
    this.swapRL = ctx.createGain();
    this.swapLR = ctx.createGain();
    this.swapRR = ctx.createGain();
    this.preSumL = ctx.createGain();
    this.preSumR = ctx.createGain();

    this.midSumL = ctx.createGain();
    this.midSumR = ctx.createGain();
    this.sideSumL = ctx.createGain();
    this.sideSumR = ctx.createGain();
    this.midBus = ctx.createGain();
    this.sideBus = ctx.createGain();
    this.outFromMidL = ctx.createGain();
    this.outFromSideL = ctx.createGain();
    this.outFromMidR = ctx.createGain();
    this.outFromSideR = ctx.createGain();

    this.crossfeedLpL = ctx.createBiquadFilter();
    this.crossfeedLpL.type = 'lowpass';
    this.crossfeedLpL.frequency.value = 700;
    this.crossfeedLpR = ctx.createBiquadFilter();
    this.crossfeedLpR.type = 'lowpass';
    this.crossfeedLpR.frequency.value = 700;
    this.crossfeedGainL = ctx.createGain();
    this.crossfeedGainR = ctx.createGain();

    this.trimGainL = ctx.createGain();
    this.trimGainR = ctx.createGain();
    this.fxMerger = ctx.createChannelMerger(2);

    this.compressor = ctx.createDynamicsCompressor();
    this.makeupGain = ctx.createGain();
    this.dryGain = ctx.createGain();
    this.reverbPreDelay = ctx.createDelay(0.25);
    this.convolver = ctx.createConvolver();
    this.wetGain = ctx.createGain();
    this.mixBus = ctx.createGain();
    this.outputGain = ctx.createGain();
    this.limiter = ctx.createDynamicsCompressor();
    this.analyser = ctx.createAnalyser();
    this.analyser.fftSize = 1024;
    this.analyser.smoothingTimeConstant = 0.72;

    // Wire EQ Merger -> Effects Front-end -> Stereo Matrix
    this.eqMerger.connect(this.fxPreampGain);
    this.fxPreampGain.connect(this.fxBassShelf);
    this.fxBassShelf.connect(this.fxTrebleShelf);
    this.fxTrebleShelf.connect(this.fxSplitter);

    // Swap + Phase stage
    this.fxSplitter.connect(this.swapLL, 0);
    this.fxSplitter.connect(this.swapRL, 1);
    this.fxSplitter.connect(this.swapLR, 0);
    this.fxSplitter.connect(this.swapRR, 1);
    this.swapLL.connect(this.preSumL);
    this.swapRL.connect(this.preSumL);
    this.swapLR.connect(this.preSumR);
    this.swapRR.connect(this.preSumR);

    // Mid-Side Matrix
    this.preSumL.connect(this.midSumL);
    this.preSumR.connect(this.midSumR);
    this.midSumL.connect(this.midBus);
    this.midSumR.connect(this.midBus);

    this.preSumL.connect(this.sideSumL);
    this.preSumR.connect(this.sideSumR);
    this.sideSumL.connect(this.sideBus);
    this.sideSumR.connect(this.sideBus);

    this.midBus.connect(this.outFromMidL);
    this.sideBus.connect(this.outFromSideL);
    this.midBus.connect(this.outFromMidR);
    this.sideBus.connect(this.outFromSideR);

    // Sum back to L/R trim + crossfeed
    this.outFromMidL.connect(this.trimGainL);
    this.outFromSideL.connect(this.trimGainL);
    this.outFromMidR.connect(this.trimGainR);
    this.outFromSideR.connect(this.trimGainR);

    // Crossfeed lowpassed opposite channel bleed
    this.outFromMidR.connect(this.crossfeedLpL);
    this.outFromSideR.connect(this.crossfeedLpL);
    this.crossfeedLpL.connect(this.crossfeedGainL);
    this.crossfeedGainL.connect(this.trimGainL);

    this.outFromMidL.connect(this.crossfeedLpR);
    this.outFromSideL.connect(this.crossfeedLpR);
    this.crossfeedLpR.connect(this.crossfeedGainR);
    this.crossfeedGainR.connect(this.trimGainR);

    this.trimGainL.connect(this.fxMerger, 0, 0);
    this.trimGainR.connect(this.fxMerger, 0, 1);

    // Compressor -> Makeup -> Dry/Wet Reverb -> Output Gain -> Brickwall Limiter -> Analyser -> Destination
    this.fxMerger.connect(this.compressor);
    this.compressor.connect(this.makeupGain);

    this.makeupGain.connect(this.dryGain);
    this.dryGain.connect(this.mixBus);

    this.makeupGain.connect(this.reverbPreDelay);
    this.reverbPreDelay.connect(this.convolver);
    this.convolver.connect(this.wetGain);
    this.wetGain.connect(this.mixBus);

    this.mixBus.connect(this.outputGain);
    this.outputGain.connect(this.limiter);
    this.limiter.connect(this.analyser);
    this.analyser.connect(ctx.destination);
  }

  async resumeIfSuspended(): Promise<void> {
    if (this.ctx && this.ctx.state === 'suspended') {
      await this.ctx.resume();
    }
  }

  applyChainState(eq: EqualizerState, fx: AudioEffectsState = createDefaultEffectsState()): void {
    this.applyEqStage(eq);
    this.applyEffectsStage(fx);
  }

  private setNodeBypassed(node: BiquadFilterNode, now: number): void {
    if (node.type !== 'peaking') {
      node.type = 'peaking';
      node.Q.setValueAtTime(1.0, now);
    }
    safeSetTarget(node.gain, 0, now, 0.012, 0);
  }

  private applyEqStage(state: EqualizerState): void {
    if (!this.ctx || !this.eqPreampGain || !this.eqBassL || !this.eqBassR || !this.eqTrebleL || !this.eqTrebleR) {
      return;
    }
    const now = finiteNum(this.ctx.currentTime, 0);
    const sr = Math.max(8000, finiteNum(this.ctx.sampleRate, 48000));
    const maxFreq = Math.min(20000, sr * 0.48);

    const enabled = Boolean(state.enabled);
    safeSetTarget(this.eqPreampGain.gain, enabled ? dbToLin(state.preampDb) : 1.0, now, 0.015, 1.0);

    const bassDb = enabled ? clampFinite(state.bassDb, -24, 24, 0) : 0;
    const trebleDb = enabled ? clampFinite(state.trebleDb, -24, 24, 0) : 0;
    safeSetTarget(this.eqBassL.gain, bassDb, now, 0.015, 0);
    safeSetTarget(this.eqBassR.gain, bassDb, now, 0.015, 0);
    safeSetTarget(this.eqTrebleL.gain, trebleDb, now, 0.015, 0);
    safeSetTarget(this.eqTrebleR.gain, trebleDb, now, 0.015, 0);

    // Graphic EQ slots (persistent nodes, smooth gain ramping)
    const graphicActive = enabled && state.topology === 'GRAPHIC';
    const graphicBands = state.graphicBands ?? [];
    for (let i = 0; i < this.eqGraphicL.length; i++) {
      const nodeL = this.eqGraphicL[i];
      const nodeR = this.eqGraphicR[i];
      const band = graphicBands[i];
      if (graphicActive && band && band.enabled !== false) {
        const freq = clampFinite(band.centerFrequencyHz, 20, maxFreq, TEN_BAND_FREQUENCIES[i] ?? 1000);
        const qVal = computeGraphicEqQ(freq, sr);
        const gDb = clampFinite(band.gainDb, -24, 24, 0);
        safeSetTarget(nodeL.frequency, freq, now, 0.015, freq);
        safeSetTarget(nodeR.frequency, freq, now, 0.015, freq);
        safeSetTarget(nodeL.Q, qVal, now, 0.015, qVal);
        safeSetTarget(nodeR.Q, qVal, now, 0.015, qVal);
        safeSetTarget(nodeL.gain, gDb, now, 0.015, 0);
        safeSetTarget(nodeR.gain, gDb, now, 0.015, 0);
      } else {
        safeSetTarget(nodeL.gain, 0, now, 0.012, 0);
        safeSetTarget(nodeR.gain, 0, now, 0.012, 0);
      }
    }

    // Parametric EQ slots (persistent nodes, W3C Q units corrected for lowpass/highpass)
    const paramActive = enabled && state.topology === 'PARAMETRIC';
    const paramBands = state.parametricBands ?? [];
    for (let i = 0; i < this.eqParametricL.length; i++) {
      const nodeL = this.eqParametricL[i];
      const nodeR = this.eqParametricR[i];
      const band = paramBands[i];

      if (!paramActive || !band || !band.enabled) {
        this.setNodeBypassed(nodeL, now);
        this.setNodeBypassed(nodeR, now);
        continue;
      }

      const webType = mapFilterType(band.filterType);
      const freq = clampFinite(band.frequencyHz, 20, maxFreq, 1000);
      const qVal = toWebAudioQ(band.filterType, band.qFactor);
      const gDb = clampFinite(band.gainDb, -24, 24, 0);

      const applyLeft =
        state.stereoLinkEnabled || band.channel === 'STEREO_LINKED' || band.channel === 'LEFT_ONLY';
      const applyRight =
        state.stereoLinkEnabled || band.channel === 'STEREO_LINKED' || band.channel === 'RIGHT_ONLY';

      if (applyLeft) {
        if (nodeL.type !== webType) nodeL.type = webType;
        safeSetTarget(nodeL.frequency, freq, now, 0.015, freq);
        safeSetTarget(nodeL.Q, qVal, now, 0.015, qVal);
        safeSetTarget(nodeL.gain, gDb, now, 0.015, 0);
      } else {
        this.setNodeBypassed(nodeL, now);
      }

      if (applyRight) {
        if (nodeR.type !== webType) nodeR.type = webType;
        safeSetTarget(nodeR.frequency, freq, now, 0.015, freq);
        safeSetTarget(nodeR.Q, qVal, now, 0.015, qVal);
        safeSetTarget(nodeR.gain, gDb, now, 0.015, 0);
      } else {
        this.setNodeBypassed(nodeR, now);
      }
    }
  }

  private applyEffectsStage(fx: AudioEffectsState): void {
    if (
      !this.ctx ||
      !this.fxPreampGain ||
      !this.fxBassShelf ||
      !this.fxTrebleShelf ||
      !this.swapLL ||
      !this.swapRL ||
      !this.swapLR ||
      !this.swapRR ||
      !this.midSumL ||
      !this.midSumR ||
      !this.sideSumL ||
      !this.sideSumR ||
      !this.midBus ||
      !this.sideBus ||
      !this.outFromMidL ||
      !this.outFromSideL ||
      !this.outFromMidR ||
      !this.outFromSideR ||
      !this.crossfeedGainL ||
      !this.crossfeedGainR ||
      !this.trimGainL ||
      !this.trimGainR ||
      !this.compressor ||
      !this.makeupGain ||
      !this.dryGain ||
      !this.reverbPreDelay ||
      !this.convolver ||
      !this.wetGain ||
      !this.limiter ||
      !this.outputGain
    ) {
      return;
    }

    const safeFx = { ...createDefaultEffectsState(), ...fx };
    const now = finiteNum(this.ctx.currentTime, 0);
    const active = Boolean(safeFx.effectsMasterEnabled);

    // 1. Preamp + Tone Shelves
    safeSetTarget(this.fxPreampGain.gain, active ? dbToLin(safeFx.preampDb) : 1.0, now, 0.015, 1.0);
    safeSetTarget(
      this.fxBassShelf.frequency,
      clampFinite(safeFx.bassCenterFreqHz, 20, 500, 85),
      now,
      0.015,
      85
    );
    safeSetTarget(
      this.fxBassShelf.gain,
      active && safeFx.bassBoostEnabled
        ? clampFinite(safeFx.bassBoostStrength, 0, 1, 0) * 12
        : 0,
      now,
      0.015,
      0
    );
    safeSetTarget(
      this.fxTrebleShelf.frequency,
      clampFinite(safeFx.trebleCenterFreqHz, 2000, 20000, 9500),
      now,
      0.015,
      9500
    );
    safeSetTarget(
      this.fxTrebleShelf.gain,
      active && safeFx.trebleBoostEnabled
        ? clampFinite(safeFx.trebleBoostStrength, 0, 1, 0) * 12
        : 0,
      now,
      0.015,
      0
    );

    // 2. Swap + Phase Invert
    const phaseL = active && safeFx.invertLeftPhase ? -1 : 1;
    const phaseR = active && safeFx.invertRightPhase ? -1 : 1;
    const swap = active && Boolean(safeFx.swapChannels);
    safeSetTarget(this.swapLL.gain, swap ? 0 : phaseL, now, 0.01, 1);
    safeSetTarget(this.swapRL.gain, swap ? phaseL : 0, now, 0.01, 0);
    safeSetTarget(this.swapLR.gain, swap ? phaseR : 0, now, 0.01, 0);
    safeSetTarget(this.swapRR.gain, swap ? 0 : phaseR, now, 0.01, 1);

    // 3. M/S Stereo Width & Mono Sum
    const width = !active
      ? 1.0
      : safeFx.monoSum
        ? 0.0
        : safeFx.stereoWidenerEnabled
          ? clampFinite(safeFx.stereoWidth, 0, 2.5, 1.0)
          : 1.0;

    safeSetTarget(this.midSumL.gain, 0.5, now, 0.01, 0.5);
    safeSetTarget(this.midSumR.gain, 0.5, now, 0.01, 0.5);
    safeSetTarget(this.sideSumL.gain, 0.5, now, 0.01, 0.5);
    safeSetTarget(this.sideSumR.gain, -0.5, now, 0.01, -0.5);

    safeSetTarget(this.midBus.gain, 1.0, now, 0.01, 1.0);
    safeSetTarget(this.sideBus.gain, width, now, 0.01, 1.0);

    safeSetTarget(this.outFromMidL.gain, 1.0, now, 0.01, 1.0);
    safeSetTarget(this.outFromSideL.gain, 1.0, now, 0.01, 1.0);
    safeSetTarget(this.outFromMidR.gain, 1.0, now, 0.01, 1.0);
    safeSetTarget(this.outFromSideR.gain, -1.0, now, 0.01, -1.0);

    // 4. Crossfeed
    const cfAmt =
      active && safeFx.crossfeedEnabled
        ? clampFinite(safeFx.crossfeedAmount, 0, 1, 0.35) * 0.35
        : 0;
    safeSetTarget(this.crossfeedGainL.gain, cfAmt, now, 0.015, 0);
    safeSetTarget(this.crossfeedGainR.gain, cfAmt, now, 0.015, 0);

    // 5. Balance + Per-channel trim
    const stereoBalance = clampFinite(safeFx.stereoBalance, -1, 1, 0);
    const balL = active ? Math.min(1.0, 1.0 - stereoBalance) : 1.0;
    const balR = active ? Math.min(1.0, 1.0 + stereoBalance) : 1.0;
    const trimL = active ? dbToLin(safeFx.leftChannelGainDb) : 1.0;
    const trimR = active ? dbToLin(safeFx.rightChannelGainDb) : 1.0;
    safeSetTarget(this.trimGainL.gain, balL * trimL, now, 0.015, 1.0);
    safeSetTarget(this.trimGainR.gain, balR * trimR, now, 0.015, 1.0);

    // 6. Dynamics Compressor
    if (active && safeFx.compressorEnabled) {
      safeSetTarget(
        this.compressor.threshold,
        clampFinite(safeFx.compressorThresholdDb, -60, 0, -18),
        now,
        0.015,
        -18
      );
      safeSetTarget(
        this.compressor.ratio,
        clampFinite(safeFx.compressorRatio, 1, 20, 3.0),
        now,
        0.015,
        3.0
      );
      safeSetTarget(
        this.compressor.attack,
        clampFinite(safeFx.compressorAttackMs, 0, 1000, 10) / 1000,
        now,
        0.015,
        0.01
      );
      safeSetTarget(
        this.compressor.release,
        clampFinite(safeFx.compressorReleaseMs, 10, 1000, 150) / 1000,
        now,
        0.015,
        0.15
      );
      safeSetTarget(
        this.compressor.knee,
        clampFinite(safeFx.compressorKneeDb, 0, 40, 6),
        now,
        0.015,
        6
      );
      safeSetTarget(this.makeupGain.gain, dbToLin(safeFx.compressorMakeupGainDb), now, 0.015, 1.0);
    } else {
      safeSetTarget(this.compressor.threshold, 0, now, 0.015, 0);
      safeSetTarget(this.compressor.ratio, 1, now, 0.015, 1);
      safeSetTarget(this.makeupGain.gain, 1.0, now, 0.015, 1.0);
    }

    // 7. Algorithmic Convolver Reverb
    const wetMix = clampFinite(safeFx.reverbWetMix, 0, 1, 0.25);
    const roomSize = clampFinite(safeFx.reverbRoomSize, 0.05, 1, 0.45);
    const decaySec = clampFinite(safeFx.reverbDecaySeconds, 0.2, 6.0, 1.4);
    const damping = clampFinite(safeFx.reverbDamping, 0, 1, 0.4);
    if (active && safeFx.reverbEnabled && wetMix > 0) {
      safeSetTarget(
        this.reverbPreDelay.delayTime,
        clampFinite(safeFx.reverbPreDelayMs, 0, 250, 14) / 1000,
        now,
        0.015,
        0.014
      );
      safeSetTarget(
        this.dryGain.gain,
        clampFinite(safeFx.reverbDryLevel, 0, 1.5, 0.9),
        now,
        0.015,
        0.9
      );
      safeSetTarget(this.wetGain.gain, wetMix * 0.65, now, 0.015, 0);

      const sig = `${roomSize.toFixed(2)}_${decaySec.toFixed(2)}_${damping.toFixed(2)}`;
      if (sig !== this.lastReverbSignature) {
        this.lastReverbSignature = sig;
        this.convolver.buffer = buildReverbImpulseResponse(
          this.ctx,
          roomSize,
          decaySec,
          damping
        );
      }
    } else {
      safeSetTarget(this.dryGain.gain, 1.0, now, 0.015, 1.0);
      safeSetTarget(this.wetGain.gain, 0.0, now, 0.015, 0.0);
    }

    // 8. Output Gain BEFORE Brickwall Limiter so limiter ceiling protects final output
    safeSetTarget(
      this.outputGain.gain,
      active ? dbToLin(safeFx.outputGainDb) : 1.0,
      now,
      0.015,
      1.0
    );

    if (safeFx.limiterEnabled) {
      const ceilingDb = active
        ? clampFinite(safeFx.limiterCeilingDb, -24, -0.1, -0.3)
        : -0.2;
      safeSetTarget(this.limiter.threshold, ceilingDb, now, 0.01, ceilingDb);
      safeSetTarget(this.limiter.ratio, 20, now, 0.01, 20);
      safeSetTarget(this.limiter.knee, 0, now, 0.01, 0);
      safeSetTarget(this.limiter.attack, 0.001, now, 0.01, 0.001);
      safeSetTarget(
        this.limiter.release,
        clampFinite(safeFx.limiterReleaseMs, 5, 1000, 50) / 1000,
        now,
        0.01,
        0.05
      );
    } else {
      safeSetTarget(this.limiter.threshold, 0, now, 0.01, 0);
      safeSetTarget(this.limiter.ratio, 1, now, 0.01, 1);
    }
  }

  get isInitialized(): boolean {
    return this.ctx !== null && this.sourceNode !== null;
  }

  getAnalysisSnapshot(
    freqBytesOut: Uint8Array<ArrayBuffer>,
    waveFloatsOut: Float32Array<ArrayBuffer>
  ): { sampleRate: number; isActive: boolean } {
    if (!this.analyser || !this.ctx || !this.attachedEl || this.attachedEl.paused) {
      freqBytesOut.fill(0);
      waveFloatsOut.fill(0);
      return { sampleRate: this.ctx?.sampleRate ?? 48000, isActive: false };
    }
    this.analyser.getByteFrequencyData(freqBytesOut);
    this.analyser.getFloatTimeDomainData(waveFloatsOut);
    return { sampleRate: this.ctx.sampleRate, isActive: true };
  }
}

export const sharedWebAudioDspEngine = new WebAudioDspEngine();
