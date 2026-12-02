import {
  AudioEffectsState,
  EqualizerState,
  ParametricFilterType,
  createDefaultEffectsState,
} from '../types/auralis';
import { buildGraphicBandPlan } from './biquadMath';

const MAX_GRAPHIC_SLOTS = 16;
const MAX_PARAMETRIC_SLOTS = 16;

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

/**
 * Web Audio API BiquadFilterNode specifies Q in decibels (20 * log10(qLinear))
 * for 'lowpass' and 'highpass', whereas 'peaking', 'bandpass', and 'notch' use linear Q.
 */
export function mapWebAudioQ(type: ParametricFilterType, qLinear: number): number {
  const safeQ = clampFinite(qLinear, 0.1, 20, 1.0);
  if (type === 'LOW_PASS' || type === 'HIGH_PASS') {
    return 20 * Math.log10(safeQ);
  }
  return safeQ;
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
 * EQ (Preamp + Persistent Bass/Treble/Graphic/Parametric L/R BiquadFilterNode banks)
 * -> Effects Engine (Preamp -> Bass/Treble Shelves -> Channel Swap / Phase Invert / Mono /
 *    M-S Stereo Width / Crossfeed / Balance + L-R Trim -> DynamicsCompressorNode + Makeup ->
 *    Pre-Delay + ConvolverNode Algorithmic Reverb Wet/Dry -> Brickwall Limiter -> Output Gain ->
 *    DAC Safety Headroom Limiter -> Analyser).
 *
 * Zero node tear-down during live parameter adjustments eliminates audio clicks and pops.
 */
export class WebAudioDspEngine {
  private ctx: AudioContext | null = null;
  private attachedEl: HTMLAudioElement | null = null;
  private sourceNode: MediaElementAudioSourceNode | null = null;

  // Persistent EQ stage nodes (zero disconnect/recreate on live slider moves)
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
  private eqConfiguredOnce = false;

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

  // Compressor + Reverb + Limiter + Output + DAC Safety Headroom
  private compressor: DynamicsCompressorNode | null = null;
  private makeupGain: GainNode | null = null;
  private dryGain: GainNode | null = null;
  private reverbPreDelay: DelayNode | null = null;
  private convolver: ConvolverNode | null = null;
  private wetGain: GainNode | null = null;
  private mixBus: GainNode | null = null;
  private limiter: DynamicsCompressorNode | null = null;
  private outputGain: GainNode | null = null;
  private safetyLimiter: DynamicsCompressorNode | null = null;
  private analyser: AnalyserNode | null = null;

  private lastReverbSignature = '';

  private static initUnityPeaking(node: BiquadFilterNode, freq = 1000): BiquadFilterNode {
    node.type = 'peaking';
    node.frequency.value = freq;
    node.Q.value = 1.0;
    node.gain.value = 0;
    return node;
  }

  private static wireChannelSeries(
    splitter: ChannelSplitterNode,
    channelIndex: number,
    chain: BiquadFilterNode[],
    merger: ChannelMergerNode
  ): void {
    splitter.connect(chain[0], channelIndex);
    for (let i = 0; i < chain.length - 1; i++) {
      chain[i].connect(chain[i + 1]);
    }
    chain[chain.length - 1].connect(merger, 0, channelIndex);
  }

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

    this.eqBassL = ctx.createBiquadFilter();
    this.eqBassL.type = 'lowshelf';
    this.eqBassL.frequency.value = 85;
    this.eqBassL.gain.value = 0;

    this.eqBassR = ctx.createBiquadFilter();
    this.eqBassR.type = 'lowshelf';
    this.eqBassR.frequency.value = 85;
    this.eqBassR.gain.value = 0;

    this.eqTrebleL = ctx.createBiquadFilter();
    this.eqTrebleL.type = 'highshelf';
    this.eqTrebleL.frequency.value = 9000;
    this.eqTrebleL.gain.value = 0;

    this.eqTrebleR = ctx.createBiquadFilter();
    this.eqTrebleR.type = 'highshelf';
    this.eqTrebleR.frequency.value = 9000;
    this.eqTrebleR.gain.value = 0;

    this.eqGraphicL = Array.from({ length: MAX_GRAPHIC_SLOTS }, () =>
      WebAudioDspEngine.initUnityPeaking(ctx.createBiquadFilter())
    );
    this.eqGraphicR = Array.from({ length: MAX_GRAPHIC_SLOTS }, () =>
      WebAudioDspEngine.initUnityPeaking(ctx.createBiquadFilter())
    );
    this.eqParametricL = Array.from({ length: MAX_PARAMETRIC_SLOTS }, () =>
      WebAudioDspEngine.initUnityPeaking(ctx.createBiquadFilter())
    );
    this.eqParametricR = Array.from({ length: MAX_PARAMETRIC_SLOTS }, () =>
      WebAudioDspEngine.initUnityPeaking(ctx.createBiquadFilter())
    );

    const leftChain = [this.eqBassL, this.eqTrebleL, ...this.eqGraphicL, ...this.eqParametricL];
    const rightChain = [this.eqBassR, this.eqTrebleR, ...this.eqGraphicR, ...this.eqParametricR];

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
    this.crossfeedLpL.Q.value = -3.01; // 0.707 linear in dB
    this.crossfeedLpR = ctx.createBiquadFilter();
    this.crossfeedLpR.type = 'lowpass';
    this.crossfeedLpR.frequency.value = 700;
    this.crossfeedLpR.Q.value = -3.01;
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
    this.limiter = ctx.createDynamicsCompressor();
    this.outputGain = ctx.createGain();
    this.safetyLimiter = ctx.createDynamicsCompressor();
    this.safetyLimiter.threshold.value = -0.15;
    this.safetyLimiter.knee.value = 1.0;
    this.safetyLimiter.ratio.value = 20;
    this.safetyLimiter.attack.value = 0.001;
    this.safetyLimiter.release.value = 0.08;

    this.analyser = ctx.createAnalyser();
    this.analyser.fftSize = 1024;
    this.analyser.smoothingTimeConstant = 0.72;

    // Wire EQ input -> persistent L/R filter banks -> EQ merger
    this.sourceNode.connect(this.eqPreampGain);
    this.eqPreampGain.connect(this.eqSplitter);
    WebAudioDspEngine.wireChannelSeries(this.eqSplitter, 0, leftChain, this.eqMerger);
    WebAudioDspEngine.wireChannelSeries(this.eqSplitter, 1, rightChain, this.eqMerger);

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

    // Compressor -> Makeup -> Dry/Wet Reverb -> Limiter -> Output -> Safety Limiter -> Analyser -> Dest
    this.fxMerger.connect(this.compressor);
    this.compressor.connect(this.makeupGain);

    this.makeupGain.connect(this.dryGain);
    this.dryGain.connect(this.mixBus);

    this.makeupGain.connect(this.reverbPreDelay);
    this.reverbPreDelay.connect(this.convolver);
    this.convolver.connect(this.wetGain);
    this.wetGain.connect(this.mixBus);

    this.mixBus.connect(this.limiter);
    this.limiter.connect(this.outputGain);
    this.outputGain.connect(this.safetyLimiter);
    this.safetyLimiter.connect(this.analyser);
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

  private setNodeParams(
    node: BiquadFilterNode,
    type: ParametricFilterType,
    freqHz: number,
    qLinear: number,
    gainDb: number,
    now: number,
    tau: number
  ): void {
    const targetType = mapFilterType(type);
    if (node.type !== targetType) {
      node.type = targetType;
    }
    const maxFreq = Math.min(20000, (this.ctx?.sampleRate ?? 48000) * 0.49);
    const safeFreq = clampFinite(freqHz, 10, maxFreq, 1000);
    const safeQ = mapWebAudioQ(type, qLinear);
    const safeGain = clampFinite(gainDb, -30, 30, 0);

    if (!this.eqConfiguredOnce) {
      node.frequency.value = safeFreq;
      node.Q.value = safeQ;
      node.gain.value = safeGain;
    } else {
      safeSetTarget(node.frequency, safeFreq, now, tau, 1000);
      safeSetTarget(node.Q, safeQ, now, tau, 1.0);
      safeSetTarget(node.gain, safeGain, now, tau, 0);
    }
  }

  private applyEqStage(state: EqualizerState): void {
    if (
      !this.ctx ||
      !this.eqPreampGain ||
      !this.eqBassL ||
      !this.eqBassR ||
      !this.eqTrebleL ||
      !this.eqTrebleR
    ) {
      return;
    }
    const now = finiteNum(this.ctx.currentTime, 0);
    const tau = 0.015;
    const sr = finiteNum(this.ctx.sampleRate, 48000);

    if (!state.enabled) {
      safeSetTarget(this.eqPreampGain.gain, 1.0, now, tau, 1.0);
      safeSetTarget(this.eqBassL.gain, 0, now, tau, 0);
      safeSetTarget(this.eqBassR.gain, 0, now, tau, 0);
      safeSetTarget(this.eqTrebleL.gain, 0, now, tau, 0);
      safeSetTarget(this.eqTrebleR.gain, 0, now, tau, 0);
      for (let i = 0; i < MAX_GRAPHIC_SLOTS; i++) {
        this.setNodeParams(this.eqGraphicL[i], 'PEAKING', 1000, 1, 0, now, tau);
        this.setNodeParams(this.eqGraphicR[i], 'PEAKING', 1000, 1, 0, now, tau);
      }
      for (let i = 0; i < MAX_PARAMETRIC_SLOTS; i++) {
        this.setNodeParams(this.eqParametricL[i], 'PEAKING', 1000, 1, 0, now, tau);
        this.setNodeParams(this.eqParametricR[i], 'PEAKING', 1000, 1, 0, now, tau);
      }
      this.eqConfiguredOnce = true;
      return;
    }

    safeSetTarget(this.eqPreampGain.gain, dbToLin(state.preampDb), now, tau, 1.0);

    const bassDb = clampFinite(state.bassDb, -24, 24, 0);
    const trebleDb = clampFinite(state.trebleDb, -24, 24, 0);
    this.setNodeParams(this.eqBassL, 'LOW_SHELF', 85, Math.SQRT1_2, bassDb, now, tau);
    this.setNodeParams(this.eqBassR, 'LOW_SHELF', 85, Math.SQRT1_2, bassDb, now, tau);
    this.setNodeParams(this.eqTrebleL, 'HIGH_SHELF', 9000, Math.SQRT1_2, trebleDb, now, tau);
    this.setNodeParams(this.eqTrebleR, 'HIGH_SHELF', 9000, Math.SQRT1_2, trebleDb, now, tau);

    if (state.topology === 'GRAPHIC') {
      const plan = buildGraphicBandPlan(state, sr);
      const planBySlot = new Map(plan.map((p) => [p.bandIndex, p]));
      const bands = state.graphicBands ?? [];

      for (let i = 0; i < MAX_GRAPHIC_SLOTS; i++) {
        const band = bands[i];
        const slotIndex = band?.index ?? i;
        const p = planBySlot.get(slotIndex);
        if (p) {
          this.setNodeParams(this.eqGraphicL[i], 'PEAKING', p.frequencyHz, p.qFactor, p.solvedGainDb, now, tau);
          this.setNodeParams(this.eqGraphicR[i], 'PEAKING', p.frequencyHz, p.qFactor, p.solvedGainDb, now, tau);
        } else {
          const fallbackFreq = band?.centerFrequencyHz ?? 1000;
          this.setNodeParams(this.eqGraphicL[i], 'PEAKING', fallbackFreq, 1.4, 0, now, tau);
          this.setNodeParams(this.eqGraphicR[i], 'PEAKING', fallbackFreq, 1.4, 0, now, tau);
        }
      }
      for (let i = 0; i < MAX_PARAMETRIC_SLOTS; i++) {
        this.setNodeParams(this.eqParametricL[i], 'PEAKING', 1000, 1, 0, now, tau);
        this.setNodeParams(this.eqParametricR[i], 'PEAKING', 1000, 1, 0, now, tau);
      }
    } else {
      for (let i = 0; i < MAX_GRAPHIC_SLOTS; i++) {
        this.setNodeParams(this.eqGraphicL[i], 'PEAKING', 1000, 1, 0, now, tau);
        this.setNodeParams(this.eqGraphicR[i], 'PEAKING', 1000, 1, 0, now, tau);
      }
      const bands = state.parametricBands ?? [];
      for (let i = 0; i < MAX_PARAMETRIC_SLOTS; i++) {
        const band = bands[i];
        if (!band || !band.enabled) {
          this.setNodeParams(this.eqParametricL[i], 'PEAKING', 1000, 1, 0, now, tau);
          this.setNodeParams(this.eqParametricR[i], 'PEAKING', 1000, 1, 0, now, tau);
          continue;
        }
        const appliesLeft =
          state.stereoLinkEnabled ||
          band.channel === 'STEREO_LINKED' ||
          band.channel === 'LEFT_ONLY';
        const appliesRight =
          state.stereoLinkEnabled ||
          band.channel === 'STEREO_LINKED' ||
          band.channel === 'RIGHT_ONLY';

        if (appliesLeft) {
          this.setNodeParams(
            this.eqParametricL[i],
            band.filterType,
            band.frequencyHz,
            band.qFactor,
            band.gainDb,
            now,
            tau
          );
        } else {
          this.setNodeParams(this.eqParametricL[i], 'PEAKING', band.frequencyHz, 1, 0, now, tau);
        }

        if (appliesRight) {
          this.setNodeParams(
            this.eqParametricR[i],
            band.filterType,
            band.frequencyHz,
            band.qFactor,
            band.gainDb,
            now,
            tau
          );
        } else {
          this.setNodeParams(this.eqParametricR[i], 'PEAKING', band.frequencyHz, 1, 0, now, tau);
        }
      }
    }

    this.eqConfiguredOnce = true;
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

    // 3. M/S Stereo Width & Mono Sum + Crossfeed Direct-Path Compensation
    const width = !active
      ? 1.0
      : safeFx.monoSum
        ? 0.0
        : safeFx.stereoWidenerEnabled
          ? clampFinite(safeFx.stereoWidth, 0, 2.5, 1.0)
          : 1.0;

    const cfAmt =
      active && safeFx.crossfeedEnabled
        ? clampFinite(safeFx.crossfeedAmount, 0, 1, 0.35) * 0.35
        : 0;
    const directFactor = 1.0 - cfAmt * 0.5;
    const compensatedCfGain = directFactor > 1e-4 ? cfAmt / directFactor : 0;

    safeSetTarget(this.midSumL.gain, 0.5, now, 0.01, 0.5);
    safeSetTarget(this.midSumR.gain, 0.5, now, 0.01, 0.5);
    safeSetTarget(this.sideSumL.gain, 0.5, now, 0.01, 0.5);
    safeSetTarget(this.sideSumR.gain, -0.5, now, 0.01, -0.5);

    safeSetTarget(this.midBus.gain, 1.0, now, 0.01, 1.0);
    safeSetTarget(this.sideBus.gain, width, now, 0.01, 1.0);

    safeSetTarget(this.outFromMidL.gain, directFactor, now, 0.015, 1.0);
    safeSetTarget(this.outFromSideL.gain, directFactor, now, 0.015, 1.0);
    safeSetTarget(this.outFromMidR.gain, directFactor, now, 0.015, 1.0);
    safeSetTarget(this.outFromSideR.gain, -directFactor, now, 0.015, -1.0);

    // 4. Crossfeed
    safeSetTarget(this.crossfeedGainL.gain, compensatedCfGain, now, 0.015, 0);
    safeSetTarget(this.crossfeedGainR.gain, compensatedCfGain, now, 0.015, 0);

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
      safeSetTarget(this.compressor.knee, 0, now, 0.015, 0);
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

    // 8. Brickwall Limiter + Output Gain (plus persistent safetyLimiter downstream)
    if (active && safeFx.limiterEnabled) {
      safeSetTarget(
        this.limiter.threshold,
        clampFinite(safeFx.limiterCeilingDb, -24, 0, -0.3),
        now,
        0.01,
        -0.3
      );
      safeSetTarget(this.limiter.ratio, 20, now, 0.01, 20);
      safeSetTarget(this.limiter.knee, 1, now, 0.01, 1);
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
      safeSetTarget(this.limiter.knee, 0, now, 0.01, 0);
    }

    safeSetTarget(
      this.outputGain.gain,
      active ? dbToLin(safeFx.outputGainDb) : 1.0,
      now,
      0.015,
      1.0
    );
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

