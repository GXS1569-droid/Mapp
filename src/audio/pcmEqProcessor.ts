import { EqualizerState, ParametricFilterType } from '../types/auralis';
import {
  BiquadCoeffs,
  UNITY_COEFFS,
  buildGraphicBandPlan,
  computeBiquadCoefficients,
  estimateMaxPositiveBoostDb,
  isStableAndFiniteCoeffs,
  isUnityCoeffs,
} from './biquadMath';

const MAX_GRAPHIC_SLOTS = 16;
const MAX_PARAMETRIC_SLOTS = 16;
const GLOBAL_BASS_FREQ_HZ = 85;
const GLOBAL_TREBLE_FREQ_HZ = 9000;
const GLOBAL_SHELF_Q = Math.SQRT1_2;

const RAMP_DURATION_SEC = 0.008;
const HEADROOM_KNEE_START = 0.985;
const HEADROOM_CEILING = 0.998;
const HEADROOM_HOLD_SEC = 0.035;
const HEADROOM_ATTACK_SEC = 0.0015;
const HEADROOM_RELEASE_SEC = 0.4;

export interface EqDiagnostics {
  sampleRateHz: number;
  channelCount: number;
  activeLeftFilterCount: number;
  activeRightFilterCount: number;
  eqPreampDb: number;
  replayGainDb: number;
  outputPeakLinear: number;
  outputPeakDb: number;
  headroomReductionDb: number;
  clippedSampleCount: number;
  estimatedMaxBoostDb: number;
  recommendedPreampDb: number;
}

/**
 * Click-free smoothed Transposed Direct Form II biquad filter node
 * matching BiquadFilter.kt's SmoothedBiquadFilterNode 1:1.
 */
export class SmoothedBiquadFilterNode {
  private curB0 = 1;
  private curB1 = 0;
  private curB2 = 0;
  private curA1 = 0;
  private curA2 = 0;

  private tgtB0 = 1;
  private tgtB1 = 0;
  private tgtB2 = 0;
  private tgtA1 = 0;
  private tgtA2 = 0;

  private stepB0 = 0;
  private stepB1 = 0;
  private stepB2 = 0;
  private stepA1 = 0;
  private stepA2 = 0;

  private rampRemaining = 0;
  private settledUnity = true;

  private z1 = 0;
  private z2 = 0;

  get isBypassedSettled(): boolean {
    return this.settledUnity && this.rampRemaining === 0;
  }

  resetState(): void {
    this.z1 = 0;
    this.z2 = 0;
  }

  snapToUnity(): void {
    this.curB0 = 1; this.curB1 = 0; this.curB2 = 0; this.curA1 = 0; this.curA2 = 0;
    this.tgtB0 = 1; this.tgtB1 = 0; this.tgtB2 = 0; this.tgtA1 = 0; this.tgtA2 = 0;
    this.stepB0 = 0; this.stepB1 = 0; this.stepB2 = 0; this.stepA1 = 0; this.stepA2 = 0;
    this.rampRemaining = 0;
    this.settledUnity = true;
    this.z1 = 0;
    this.z2 = 0;
  }

  setTarget(coefficients: BiquadCoeffs, rampSamples: number): void {
    const safe = isStableAndFiniteCoeffs(coefficients) ? coefficients : UNITY_COEFFS;
    if (
      safe.b0 === this.tgtB0 &&
      safe.b1 === this.tgtB1 &&
      safe.b2 === this.tgtB2 &&
      safe.a1 === this.tgtA1 &&
      safe.a2 === this.tgtA2 &&
      (rampSamples > 0 || this.rampRemaining === 0)
    ) {
      return;
    }

    this.tgtB0 = safe.b0;
    this.tgtB1 = safe.b1;
    this.tgtB2 = safe.b2;
    this.tgtA1 = safe.a1;
    this.tgtA2 = safe.a2;

    if (rampSamples <= 1) {
      this.curB0 = this.tgtB0;
      this.curB1 = this.tgtB1;
      this.curB2 = this.tgtB2;
      this.curA1 = this.tgtA1;
      this.curA2 = this.tgtA2;
      this.stepB0 = 0; this.stepB1 = 0; this.stepB2 = 0; this.stepA1 = 0; this.stepA2 = 0;
      this.rampRemaining = 0;
      this.settledUnity = isUnityCoeffs(safe);
      if (this.settledUnity) {
        this.z1 = 0;
        this.z2 = 0;
      }
      return;
    }

    const inv = 1 / rampSamples;
    this.stepB0 = (this.tgtB0 - this.curB0) * inv;
    this.stepB1 = (this.tgtB1 - this.curB1) * inv;
    this.stepB2 = (this.tgtB2 - this.curB2) * inv;
    this.stepA1 = (this.tgtA1 - this.curA1) * inv;
    this.stepA2 = (this.tgtA2 - this.curA2) * inv;
    this.rampRemaining = rampSamples;
    this.settledUnity = false;
  }

  processSample(input: number): number {
    if (this.settledUnity && this.rampRemaining === 0) {
      return Number.isFinite(input) ? input : 0;
    }

    if (this.rampRemaining > 0) {
      this.rampRemaining--;
      if (this.rampRemaining === 0) {
        this.curB0 = this.tgtB0;
        this.curB1 = this.tgtB1;
        this.curB2 = this.tgtB2;
        this.curA1 = this.tgtA1;
        this.curA2 = this.tgtA2;
        if (
          this.tgtB0 === 1 &&
          this.tgtB1 === 0 &&
          this.tgtB2 === 0 &&
          this.tgtA1 === 0 &&
          this.tgtA2 === 0
        ) {
          this.settledUnity = true;
          this.z1 = 0;
          this.z2 = 0;
          return Number.isFinite(input) ? input : 0;
        }
      } else {
        this.curB0 += this.stepB0;
        this.curB1 += this.stepB1;
        this.curB2 += this.stepB2;
        this.curA1 += this.stepA1;
        this.curA2 += this.stepA2;
      }
    }

    const x = Number.isFinite(input) ? input : 0;
    if (!Number.isFinite(this.z1) || !Number.isFinite(this.z2)) {
      this.z1 = 0;
      this.z2 = 0;
    }
    const out = this.curB0 * x + this.z1;
    let nextZ1 = this.curB1 * x - this.curA1 * out + this.z2;
    let nextZ2 = this.curB2 * x - this.curA2 * out;
    if (Math.abs(nextZ1) < 1e-18) nextZ1 = 0;
    if (Math.abs(nextZ2) < 1e-18) nextZ2 = 0;
    this.z1 = nextZ1;
    this.z2 = nextZ2;
    return Number.isFinite(out) ? out : 0;
  }
}

interface ParametricSlotSpec {
  id: string;
  coeff: BiquadCoeffs;
}

class ChannelFilterBank {
  readonly bass = new SmoothedBiquadFilterNode();
  readonly treble = new SmoothedBiquadFilterNode();
  readonly graphic = Array.from({ length: MAX_GRAPHIC_SLOTS }, () => new SmoothedBiquadFilterNode());
  readonly parametricIds: (string | null)[] = Array(MAX_PARAMETRIC_SLOTS).fill(null);
  readonly parametricNodes = Array.from({ length: MAX_PARAMETRIC_SLOTS }, () => new SmoothedBiquadFilterNode());
  readonly activeParametric: (SmoothedBiquadFilterNode | null)[] = Array(MAX_PARAMETRIC_SLOTS).fill(null);
  private readonly usedSlot = new Uint8Array(MAX_PARAMETRIC_SLOTS);
  activeParametricCount = 0;

  resetStatesOnly(): void {
    this.bass.resetState();
    this.treble.resetState();
    for (let i = 0; i < MAX_GRAPHIC_SLOTS; i++) this.graphic[i].resetState();
    for (let i = 0; i < MAX_PARAMETRIC_SLOTS; i++) this.parametricNodes[i].resetState();
  }

  snapAllToUnity(): void {
    this.bass.snapToUnity();
    this.treble.snapToUnity();
    for (let i = 0; i < MAX_GRAPHIC_SLOTS; i++) this.graphic[i].snapToUnity();
    for (let i = 0; i < MAX_PARAMETRIC_SLOTS; i++) {
      this.parametricNodes[i].snapToUnity();
      this.parametricIds[i] = null;
      this.activeParametric[i] = null;
    }
    this.activeParametricCount = 0;
  }

  syncTargets(
    enabled: boolean,
    isGraphic: boolean,
    bassCoeff: BiquadCoeffs,
    trebleCoeff: BiquadCoeffs,
    graphicSlots: BiquadCoeffs[],
    specs: ParametricSlotSpec[],
    rampSamples: number
  ): void {
    this.bass.setTarget(bassCoeff, rampSamples);
    this.treble.setTarget(trebleCoeff, rampSamples);

    for (let i = 0; i < MAX_GRAPHIC_SLOTS; i++) {
      const target = enabled && isGraphic ? graphicSlots[i] : UNITY_COEFFS;
      this.graphic[i].setTarget(target, rampSamples);
    }

    this.usedSlot.fill(0);
    this.activeParametricCount = 0;
    const specCount = Math.min(specs.length, MAX_PARAMETRIC_SLOTS);

    if (enabled && !isGraphic) {
      for (let i = 0; i < specCount; i++) {
        const spec = specs[i];
        let slotIdx = -1;
        for (let s = 0; s < MAX_PARAMETRIC_SLOTS; s++) {
          if (this.parametricIds[s] === spec.id) {
            slotIdx = s;
            break;
          }
        }
        if (slotIdx < 0) {
          for (let s = 0; s < MAX_PARAMETRIC_SLOTS; s++) {
            if (this.parametricIds[s] === null) {
              slotIdx = s;
              break;
            }
          }
        }
        if (slotIdx < 0) {
          for (let s = 0; s < MAX_PARAMETRIC_SLOTS; s++) {
            if (this.usedSlot[s] === 0 && this.parametricNodes[s].isBypassedSettled) {
              slotIdx = s;
              break;
            }
          }
        }
        if (slotIdx < 0) {
          for (let s = 0; s < MAX_PARAMETRIC_SLOTS; s++) {
            if (this.usedSlot[s] === 0) {
              slotIdx = s;
              this.parametricNodes[s].resetState();
              break;
            }
          }
        }
        if (slotIdx >= 0) {
          this.usedSlot[slotIdx] = 1;
          this.parametricIds[slotIdx] = spec.id;
          this.parametricNodes[slotIdx].setTarget(spec.coeff, rampSamples);
          this.activeParametric[this.activeParametricCount++] = this.parametricNodes[slotIdx];
        }
      }
    }

    for (let s = 0; s < MAX_PARAMETRIC_SLOTS; s++) {
      if (this.usedSlot[s] === 0) {
        if (!this.parametricNodes[s].isBypassedSettled) {
          this.parametricNodes[s].setTarget(UNITY_COEFFS, rampSamples);
          this.activeParametric[this.activeParametricCount++] = this.parametricNodes[s];
        } else {
          this.parametricIds[s] = null;
        }
      }
    }
  }

  isAllSettledUnity(): boolean {
    if (!this.bass.isBypassedSettled || !this.treble.isBypassedSettled) return false;
    for (let i = 0; i < MAX_GRAPHIC_SLOTS; i++) {
      if (!this.graphic[i].isBypassedSettled) return false;
    }
    for (let i = 0; i < this.activeParametricCount; i++) {
      const node = this.activeParametric[i];
      if (node && !node.isBypassedSettled) return false;
    }
    return true;
  }

  processSample(input: number): number {
    let value = this.bass.processSample(input);
    value = this.treble.processSample(value);
    for (let i = 0; i < MAX_GRAPHIC_SLOTS; i++) {
      const node = this.graphic[i];
      if (!node.isBypassedSettled) {
        value = node.processSample(value);
      }
    }
    for (let i = 0; i < this.activeParametricCount; i++) {
      const node = this.activeParametric[i];
      if (node && !node.isBypassedSettled) {
        value = node.processSample(value);
      }
    }
    return value;
  }
}

interface Snapshot {
  version: number;
  enabled: boolean;
  sampleRateHz: number;
  channelCount: number;
  isGraphic: boolean;
  eqPreampDb: number;
  replayGainDb: number;
  targetPreampLinear: number;
  bassCoeff: BiquadCoeffs;
  trebleCoeff: BiquadCoeffs;
  graphicSlots: BiquadCoeffs[];
  parametricLeft: ParametricSlotSpec[];
  parametricRight: ParametricSlotSpec[];
  activeLeftFilterCount: number;
  activeRightFilterCount: number;
  estimatedMaxBoostDb: number;
  recommendedPreampDb: number;
}

/**
 * Deterministic software PCM EQ processor mirroring Android's `AuralisEqAudioProcessor.kt`
 * for automated DSP verification across frequency response, headroom, stability, and concurrency.
 */
export class PcmEqProcessor {
  private versionCounter = 1;
  private appliedVersion = -1;
  private sampleRateHz = 48000;
  private channelCount = 2;
  private currentState: EqualizerState;
  private replayGainOffsetDb = 0;
  private snapshot: Snapshot;

  private readonly leftBank = new ChannelFilterBank();
  private readonly rightBank = new ChannelFilterBank();

  private currentPreampLinear = 1;
  private targetPreampLinear = 1;
  private stepPreampLinear = 0;
  private preampRampRemaining = 0;
  private samplesProcessedSinceFlush = 0;

  private headroomGain = 1;
  private headroomHoldSamples = 0;
  private cachedSampleRateForTiming = -1;
  private holdLengthSamples = 1680;
  private headroomAttackCoeff = 0.986;
  private headroomReleaseCoeff = 0.99994;

  private lastOutputPeakLinear = 0;
  private lastHeadroomReductionDb = 0;
  private clippedSampleCount = 0;

  constructor(initialState: EqualizerState) {
    this.currentState = initialState;
    this.snapshot = this.buildSnapshot();
  }

  configure(sampleRateHz: number, channelCount: number): boolean {
    if (!Number.isFinite(sampleRateHz) || sampleRateHz <= 0 || channelCount < 1 || channelCount > 2) {
      return false;
    }
    this.sampleRateHz = Math.max(8000, sampleRateHz);
    this.channelCount = channelCount;
    this.snapshot = this.buildSnapshot();
    return true;
  }

  flush(): void {
    this.leftBank.resetStatesOnly();
    this.rightBank.resetStatesOnly();
    this.samplesProcessedSinceFlush = 0;
    this.appliedVersion = -1;
    this.preampRampRemaining = 0;
    this.headroomGain = 1;
    this.headroomHoldSamples = 0;
    this.lastOutputPeakLinear = 0;
    this.lastHeadroomReductionDb = 0;
  }

  reset(): void {
    this.leftBank.snapAllToUnity();
    this.rightBank.snapAllToUnity();
    this.samplesProcessedSinceFlush = 0;
    this.appliedVersion = -1;
    this.currentPreampLinear = 1;
    this.targetPreampLinear = 1;
    this.stepPreampLinear = 0;
    this.preampRampRemaining = 0;
    this.headroomGain = 1;
    this.headroomHoldSamples = 0;
    this.lastOutputPeakLinear = 0;
    this.lastHeadroomReductionDb = 0;
    this.clippedSampleCount = 0;
  }

  updateState(state: EqualizerState): void {
    this.currentState = state;
    this.snapshot = this.buildSnapshot();
  }

  setReplayGainDb(gainDb: number): void {
    this.replayGainOffsetDb = Number.isFinite(gainDb) ? Math.min(Math.max(gainDb, -18), 12) : 0;
    this.snapshot = this.buildSnapshot();
  }

  getDiagnostics(): EqDiagnostics {
    const peak = this.lastOutputPeakLinear;
    const peakDb = peak > 1e-6 ? 20 * Math.log10(peak) : -120;
    return {
      sampleRateHz: Math.round(this.snapshot.sampleRateHz),
      channelCount: this.snapshot.channelCount,
      activeLeftFilterCount: this.snapshot.activeLeftFilterCount,
      activeRightFilterCount: this.snapshot.activeRightFilterCount,
      eqPreampDb: this.snapshot.eqPreampDb,
      replayGainDb: this.snapshot.replayGainDb,
      outputPeakLinear: peak,
      outputPeakDb: peakDb,
      headroomReductionDb: this.lastHeadroomReductionDb,
      clippedSampleCount: this.clippedSampleCount,
      estimatedMaxBoostDb: this.snapshot.estimatedMaxBoostDb,
      recommendedPreampDb: this.snapshot.recommendedPreampDb,
    };
  }

  private buildSnapshot(): Snapshot {
    const sr = Math.max(8000, this.sampleRateHz);
    const s = this.currentState;
    const eqPreampDb =
      s.enabled && Number.isFinite(s.preampDb) ? Math.min(Math.max(s.preampDb, -24), 24) : 0;
    const rgDb = Number.isFinite(this.replayGainOffsetDb)
      ? Math.min(Math.max(this.replayGainOffsetDb, -18), 12)
      : 0;
    const preampLinear = Math.pow(10, (eqPreampDb + rgDb) / 20);

    const bassCoeff =
      s.enabled && Number.isFinite(s.bassDb) && Math.abs(s.bassDb) > 1e-4
        ? computeBiquadCoefficients('LOW_SHELF', GLOBAL_BASS_FREQ_HZ, s.bassDb, GLOBAL_SHELF_Q, sr)
        : UNITY_COEFFS;

    const trebleCoeff =
      s.enabled && Number.isFinite(s.trebleDb) && Math.abs(s.trebleDb) > 1e-4
        ? computeBiquadCoefficients('HIGH_SHELF', GLOBAL_TREBLE_FREQ_HZ, s.trebleDb, GLOBAL_SHELF_Q, sr)
        : UNITY_COEFFS;

    const graphicSlots = Array(MAX_GRAPHIC_SLOTS).fill(UNITY_COEFFS) as BiquadCoeffs[];
    let activeGraphicCount = 0;
    const isGraphic = s.topology === 'GRAPHIC';
    if (s.enabled && isGraphic) {
      const plan = buildGraphicBandPlan(s, sr);
      for (const p of plan) {
        if (p.bandIndex >= 0 && p.bandIndex < MAX_GRAPHIC_SLOTS && !isUnityCoeffs(p.coefficients)) {
          graphicSlots[p.bandIndex] = p.coefficients;
          activeGraphicCount++;
        }
      }
    }

    const parametricLeft: ParametricSlotSpec[] = [];
    const parametricRight: ParametricSlotSpec[] = [];
    if (s.enabled && !isGraphic) {
      for (const band of s.parametricBands ?? []) {
        if (!band.enabled) continue;
        const coeff = computeBiquadCoefficients(
          band.filterType as ParametricFilterType,
          band.frequencyHz,
          band.gainDb,
          band.qFactor,
          sr
        );
        const appliesLeft =
          s.stereoLinkEnabled || band.channel === 'STEREO_LINKED' || band.channel === 'LEFT_ONLY';
        const appliesRight =
          s.stereoLinkEnabled || band.channel === 'STEREO_LINKED' || band.channel === 'RIGHT_ONLY';
        if (appliesLeft) parametricLeft.push({ id: band.id, coeff });
        if (appliesRight) parametricRight.push({ id: band.id, coeff });
      }
    }

    const globalActive = (isUnityCoeffs(bassCoeff) ? 0 : 1) + (isUnityCoeffs(trebleCoeff) ? 0 : 1);
    const activeLeftFilterCount = !s.enabled
      ? 0
      : isGraphic
        ? globalActive + activeGraphicCount
        : globalActive + parametricLeft.length;
    const activeRightFilterCount = !s.enabled
      ? 0
      : isGraphic
        ? globalActive + activeGraphicCount
        : globalActive + parametricRight.length;

    const maxBoostDb = estimateMaxPositiveBoostDb(s, sr);
    const recommendedPreampDb = maxBoostDb > 0.1 ? -maxBoostDb : 0;

    return {
      version: this.versionCounter++,
      enabled: s.enabled,
      sampleRateHz: sr,
      channelCount: this.channelCount,
      isGraphic,
      eqPreampDb,
      replayGainDb: rgDb,
      targetPreampLinear: Number.isFinite(preampLinear) ? preampLinear : 1,
      bassCoeff,
      trebleCoeff,
      graphicSlots,
      parametricLeft,
      parametricRight,
      activeLeftFilterCount,
      activeRightFilterCount,
      estimatedMaxBoostDb: maxBoostDb,
      recommendedPreampDb,
    };
  }

  private updateHeadroomTiming(sr: number): void {
    if (sr === this.cachedSampleRateForTiming) return;
    this.cachedSampleRateForTiming = sr;
    this.holdLengthSamples = Math.max(1, Math.round(HEADROOM_HOLD_SEC * sr));
    this.headroomAttackCoeff = Math.exp(-1 / (HEADROOM_ATTACK_SEC * sr));
    this.headroomReleaseCoeff = Math.exp(-1 / (HEADROOM_RELEASE_SEC * sr));
  }

  private syncSnapshotIfNeeded(): Snapshot {
    const snap = this.snapshot;
    if (snap.version === this.appliedVersion) return snap;

    this.updateHeadroomTiming(snap.sampleRateHz);
    const snapImmediate = this.samplesProcessedSinceFlush === 0;
    const rampSamples = snapImmediate ? 0 : Math.max(1, Math.round(RAMP_DURATION_SEC * snap.sampleRateHz));

    this.leftBank.syncTargets(
      snap.enabled,
      snap.isGraphic,
      snap.bassCoeff,
      snap.trebleCoeff,
      snap.graphicSlots,
      snap.parametricLeft,
      rampSamples
    );
    this.rightBank.syncTargets(
      snap.enabled,
      snap.isGraphic,
      snap.bassCoeff,
      snap.trebleCoeff,
      snap.graphicSlots,
      snap.parametricRight,
      rampSamples
    );

    this.targetPreampLinear = snap.targetPreampLinear;
    if (snapImmediate) {
      this.currentPreampLinear = this.targetPreampLinear;
      this.stepPreampLinear = 0;
      this.preampRampRemaining = 0;
    } else if (Math.abs(this.targetPreampLinear - this.currentPreampLinear) > 1e-9) {
      this.stepPreampLinear = (this.targetPreampLinear - this.currentPreampLinear) / rampSamples;
      this.preampRampRemaining = rampSamples;
    } else {
      this.currentPreampLinear = this.targetPreampLinear;
      this.stepPreampLinear = 0;
      this.preampRampRemaining = 0;
    }

    this.appliedVersion = snap.version;
    return snap;
  }

  private nextPreamp(): number {
    if (this.preampRampRemaining > 0) {
      this.preampRampRemaining--;
      if (this.preampRampRemaining === 0) {
        this.currentPreampLinear = this.targetPreampLinear;
      } else {
        this.currentPreampLinear += this.stepPreampLinear;
      }
    }
    return this.currentPreampLinear;
  }

  private softLimitC1(x: number): number {
    const ax = Math.abs(x);
    if (ax <= HEADROOM_KNEE_START) return x;
    const headroom = HEADROOM_CEILING - HEADROOM_KNEE_START;
    const excess = (ax - HEADROOM_KNEE_START) / headroom;
    const shaped = HEADROOM_KNEE_START + headroom * (excess / (1 + excess));
    return x >= 0 ? shaped : -shaped;
  }

  private applyAdaptiveHeadroom(rawL: number, rawR: number): [number, number] {
    const absPeak = Math.max(Math.abs(rawL), Math.abs(rawR));
    if (!Number.isFinite(absPeak)) return [0, 0];

    const postPeak = absPeak * this.headroomGain;
    if (postPeak > HEADROOM_KNEE_START) {
      const desired = (HEADROOM_KNEE_START * 0.995) / Math.max(absPeak, 1e-9);
      if (desired < this.headroomGain) {
        this.headroomGain =
          this.headroomAttackCoeff * this.headroomGain + (1 - this.headroomAttackCoeff) * desired;
      }
      this.headroomHoldSamples = this.holdLengthSamples;
    } else if (this.headroomHoldSamples > 0) {
      this.headroomHoldSamples--;
    } else if (this.headroomGain < 1) {
      this.headroomGain =
        this.headroomReleaseCoeff * this.headroomGain + (1 - this.headroomReleaseCoeff) * 1;
      if (this.headroomGain > 0.999999) this.headroomGain = 1;
    }

    return [this.softLimitC1(rawL * this.headroomGain), this.softLimitC1(rawR * this.headroomGain)];
  }

  processFloat32Interleaved(input: Float32Array, output?: Float32Array): Float32Array {
    const out = output && output.length === input.length ? output : new Float32Array(input.length);
    const snap = this.syncSnapshotIfNeeded();
    const channels = this.channelCount;

    const leftAllUnity = this.leftBank.isAllSettledUnity();
    const rightAllUnity = this.rightBank.isAllSettledUnity();
    const preampSettledUnity =
      this.preampRampRemaining === 0 && Math.abs(this.currentPreampLinear - 1) < 1e-9;

    if (!snap.enabled && leftAllUnity && rightAllUnity && preampSettledUnity) {
      out.set(input);
      return out;
    }

    let bufferPeak = 0;
    let minHeadroomGain = this.headroomGain;

    for (let i = 0; i + channels <= input.length; i += channels) {
      const preamp = this.nextPreamp();
      const rawL = input[i];
      const rawR = channels === 2 ? input[i + 1] : rawL;

      const inL = Number.isFinite(rawL) ? rawL * preamp : 0;
      const inR = Number.isFinite(rawR) ? rawR * preamp : 0;

      const filtL = leftAllUnity ? inL : this.leftBank.processSample(inL);
      const filtR = channels === 2 ? (rightAllUnity ? inR : this.rightBank.processSample(inR)) : filtL;

      const [safeL, safeR] = this.applyAdaptiveHeadroom(filtL, filtR);
      if (this.headroomGain < minHeadroomGain) minHeadroomGain = this.headroomGain;

      const peak = Math.max(Math.abs(safeL), Math.abs(safeR));
      if (peak > bufferPeak) bufferPeak = peak;
      if (peak > 1) this.clippedSampleCount++;

      out[i] = Number.isFinite(safeL) ? safeL : 0;
      if (channels === 2) {
        out[i + 1] = Number.isFinite(safeR) ? safeR : 0;
      }
      this.samplesProcessedSinceFlush++;
    }

    this.lastOutputPeakLinear = bufferPeak;
    this.lastHeadroomReductionDb =
      minHeadroomGain < 0.9999 ? 20 * Math.log10(Math.max(1e-6, minHeadroomGain)) : 0;
    return out;
  }

  processInt16Interleaved(input: Int16Array, output?: Int16Array): Int16Array {
    const out = output && output.length === input.length ? output : new Int16Array(input.length);
    const snap = this.syncSnapshotIfNeeded();
    const channels = this.channelCount;

    const leftAllUnity = this.leftBank.isAllSettledUnity();
    const rightAllUnity = this.rightBank.isAllSettledUnity();
    const preampSettledUnity =
      this.preampRampRemaining === 0 && Math.abs(this.currentPreampLinear - 1) < 1e-9;

    if (!snap.enabled && leftAllUnity && rightAllUnity && preampSettledUnity) {
      out.set(input);
      return out;
    }

    let bufferPeak = 0;
    let minHeadroomGain = this.headroomGain;

    for (let i = 0; i + channels <= input.length; i += channels) {
      const preamp = this.nextPreamp();
      const rawL = input[i] / 32768;
      const rawR = channels === 2 ? input[i + 1] / 32768 : rawL;

      const inL = rawL * preamp;
      const inR = rawR * preamp;

      const filtL = leftAllUnity ? inL : this.leftBank.processSample(inL);
      const filtR = channels === 2 ? (rightAllUnity ? inR : this.rightBank.processSample(inR)) : filtL;

      const [safeL, safeR] = this.applyAdaptiveHeadroom(filtL, filtR);
      if (this.headroomGain < minHeadroomGain) minHeadroomGain = this.headroomGain;

      const peak = Math.max(Math.abs(safeL), Math.abs(safeR));
      if (peak > bufferPeak) bufferPeak = peak;
      if (peak > 1) this.clippedSampleCount++;

      const clampedL = Math.min(Math.max(Number.isFinite(safeL) ? safeL : 0, -1), 1);
      out[i] = Math.min(Math.max(Math.round(clampedL * 32767), -32768), 32767);
      if (channels === 2) {
        const clampedR = Math.min(Math.max(Number.isFinite(safeR) ? safeR : 0, -1), 1);
        out[i + 1] = Math.min(Math.max(Math.round(clampedR * 32767), -32768), 32767);
      }
      this.samplesProcessedSinceFlush++;
    }

    this.lastOutputPeakLinear = bufferPeak;
    this.lastHeadroomReductionDb =
      minHeadroomGain < 0.9999 ? 20 * Math.log10(Math.max(1e-6, minHeadroomGain)) : 0;
    return out;
  }
}
