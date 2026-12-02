import { EqChannelAssignment, EqualizerState, ParametricFilterType } from '../types/auralis';

export interface BiquadCoeffs {
  b0: number;
  b1: number;
  b2: number;
  a1: number;
  a2: number;
}

export interface FrequencyResponsePoint {
  frequencyHz: number;
  leftGainDb: number;
  rightGainDb: number;
  selectedBandGainDb: number;
}

export const UNITY_BIQUAD_COEFFS: BiquadCoeffs = {
  b0: 1,
  b1: 0,
  b2: 0,
  a1: 0,
  a2: 0,
};

export const UNITY_COEFFS: BiquadCoeffs = UNITY_BIQUAD_COEFFS;

export function isUnityCoeffs(c: BiquadCoeffs): boolean {
  return c.b0 === 1 && c.b1 === 0 && c.b2 === 0 && c.a1 === 0 && c.a2 === 0;
}

export function isStableAndFiniteCoeffs(c: BiquadCoeffs): boolean {
  return (
    Number.isFinite(c.b0) &&
    Number.isFinite(c.b1) &&
    Number.isFinite(c.b2) &&
    Number.isFinite(c.a1) &&
    Number.isFinite(c.a2) &&
    Math.abs(c.a2) < 1.0 &&
    Math.abs(c.a1) < 1.0 + c.a2
  );
}

const GRAPHIC_EQ_Q = Math.SQRT2;
const GRAPHIC_EQ_BW_OCTAVES = 1.0;
export const GLOBAL_BASS_FREQ_HZ = 85;
export const GLOBAL_TREBLE_FREQ_HZ = 9000;
export const GLOBAL_SHELF_Q = Math.SQRT1_2;

/**
 * Computes the Nyquist-compensated RBJ Q factor for a 1-octave Graphic EQ band so
 * high-frequency bands (8 kHz, 16 kHz) preserve consistent octave width across
 * 44.1 kHz, 48 kHz, 96 kHz, and 192 kHz sample rates.
 */
export function computeGraphicEqQ(
  centerFrequencyHz: number,
  sampleRateHz: number = 48000
): number {
  if (!Number.isFinite(sampleRateHz) || sampleRateHz <= 0 || !Number.isFinite(centerFrequencyHz)) {
    return GRAPHIC_EQ_Q;
  }
  const sr = Math.max(1000, sampleRateHz);
  const minFreq = Math.min(10, sr * 0.25);
  const clampedFreq = Math.min(Math.max(centerFrequencyHz, minFreq), sr * 0.48);
  const w0 = (2 * Math.PI * clampedFreq) / sr;
  const sinW0 = Math.sin(w0);
  if (sinW0 <= 1e-6) return GRAPHIC_EQ_Q;
  const sinhArg = (Math.LN2 / 2) * GRAPHIC_EQ_BW_OCTAVES * (w0 / sinW0);
  const sinhTerm = Math.sinh(sinhArg);
  if (!Number.isFinite(sinhTerm) || sinhTerm <= 1e-6) return GRAPHIC_EQ_Q;
  const q = 1 / (2 * sinhTerm);
  return Math.min(Math.max(q, 0.35), 2.0);
}

export function computeBiquadCoefficients(
  filterType: ParametricFilterType,
  frequencyHz: number,
  gainDb: number,
  qFactor: number,
  sampleRateHz: number = 48000
): BiquadCoeffs {
  if (!Number.isFinite(sampleRateHz) || sampleRateHz <= 0) {
    return UNITY_BIQUAD_COEFFS;
  }
  const sr = Math.max(1000, sampleRateHz);
  const minFreq = Math.min(10, sr * 0.25);
  const maxFreq = sr * 0.48;
  const clampedFreq = Number.isFinite(frequencyHz)
    ? Math.min(Math.max(frequencyHz, minFreq), maxFreq)
    : 1000;
  const clampedQ = Number.isFinite(qFactor) ? Math.min(Math.max(qFactor, 0.1), 20) : 1.0;
  const clampedGainDb = Number.isFinite(gainDb) ? Math.min(Math.max(gainDb, -30), 30) : 0;

  if (
    (filterType === 'PEAKING' || filterType === 'LOW_SHELF' || filterType === 'HIGH_SHELF') &&
    Math.abs(clampedGainDb) < 1e-6
  ) {
    return UNITY_BIQUAD_COEFFS;
  }

  const w0 = (2 * Math.PI * clampedFreq) / sr;
  const cosW0 = Math.cos(w0);
  const sinW0 = Math.sin(w0);
  const alpha = sinW0 / (2 * clampedQ);
  const aLin = Math.pow(10, clampedGainDb / 40);
  if (!Number.isFinite(alpha) || !Number.isFinite(aLin) || aLin <= 1e-9) {
    return UNITY_BIQUAD_COEFFS;
  }

  let b0 = 1, b1 = 0, b2 = 0, a0 = 1, a1 = 0, a2 = 0;

  switch (filterType) {
    case 'PEAKING':
      b0 = 1 + alpha * aLin;
      b1 = -2 * cosW0;
      b2 = 1 - alpha * aLin;
      a0 = 1 + alpha / aLin;
      a1 = -2 * cosW0;
      a2 = 1 - alpha / aLin;
      break;
    case 'LOW_SHELF': {
      const twoSqrtAAlpha = 2 * Math.sqrt(aLin) * alpha;
      b0 = aLin * ((aLin + 1) - (aLin - 1) * cosW0 + twoSqrtAAlpha);
      b1 = 2 * aLin * ((aLin - 1) - (aLin + 1) * cosW0);
      b2 = aLin * ((aLin + 1) - (aLin - 1) * cosW0 - twoSqrtAAlpha);
      a0 = (aLin + 1) + (aLin - 1) * cosW0 + twoSqrtAAlpha;
      a1 = -2 * ((aLin - 1) + (aLin + 1) * cosW0);
      a2 = (aLin + 1) + (aLin - 1) * cosW0 - twoSqrtAAlpha;
      break;
    }
    case 'HIGH_SHELF': {
      const twoSqrtAAlpha = 2 * Math.sqrt(aLin) * alpha;
      b0 = aLin * ((aLin + 1) + (aLin - 1) * cosW0 + twoSqrtAAlpha);
      b1 = -2 * aLin * ((aLin - 1) + (aLin + 1) * cosW0);
      b2 = aLin * ((aLin + 1) + (aLin - 1) * cosW0 - twoSqrtAAlpha);
      a0 = (aLin + 1) - (aLin - 1) * cosW0 + twoSqrtAAlpha;
      a1 = 2 * ((aLin - 1) - (aLin + 1) * cosW0);
      a2 = (aLin + 1) - (aLin - 1) * cosW0 - twoSqrtAAlpha;
      break;
    }
    case 'LOW_PASS':
      b0 = (1 - cosW0) / 2;
      b1 = 1 - cosW0;
      b2 = (1 - cosW0) / 2;
      a0 = 1 + alpha;
      a1 = -2 * cosW0;
      a2 = 1 - alpha;
      break;
    case 'HIGH_PASS':
      b0 = (1 + cosW0) / 2;
      b1 = -(1 + cosW0);
      b2 = (1 + cosW0) / 2;
      a0 = 1 + alpha;
      a1 = -2 * cosW0;
      a2 = 1 - alpha;
      break;
    case 'BAND_PASS':
      b0 = alpha;
      b1 = 0;
      b2 = -alpha;
      a0 = 1 + alpha;
      a1 = -2 * cosW0;
      a2 = 1 - alpha;
      break;
    case 'NOTCH':
      b0 = 1;
      b1 = -2 * cosW0;
      b2 = 1;
      a0 = 1 + alpha;
      a1 = -2 * cosW0;
      a2 = 1 - alpha;
      break;
  }

  if (!Number.isFinite(a0) || Math.abs(a0) <= 1e-12) {
    return UNITY_BIQUAD_COEFFS;
  }
  const invA0 = 1 / a0;
  const b0n = b0 * invA0;
  const b1n = b1 * invA0;
  const b2n = b2 * invA0;
  const a1n = a1 * invA0;
  const a2n = a2 * invA0;

  if (
    !Number.isFinite(b0n) ||
    !Number.isFinite(b1n) ||
    !Number.isFinite(b2n) ||
    !Number.isFinite(a1n) ||
    !Number.isFinite(a2n)
  ) {
    return UNITY_BIQUAD_COEFFS;
  }
  if (Math.abs(a2n) >= 1.0 || Math.abs(a1n) >= 1.0 + a2n) {
    return UNITY_BIQUAD_COEFFS;
  }

  return { b0: b0n, b1: b1n, b2: b2n, a1: a1n, a2: a2n };
}

export function magnitudeSquaredAt(
  c: BiquadCoeffs,
  frequencyHz: number,
  sampleRateHz: number = 48000
): number {
  if (!Number.isFinite(frequencyHz) || !Number.isFinite(sampleRateHz) || sampleRateHz <= 0) {
    return 1;
  }
  const clampedFreq = Math.min(Math.max(frequencyHz, 0), sampleRateHz * 0.5);
  const omega = (2 * Math.PI * clampedFreq) / sampleRateHz;
  const cosW = Math.cos(omega);
  const sinW = Math.sin(omega);
  const cos2W = Math.cos(2 * omega);
  const sin2W = Math.sin(2 * omega);

  const numRe = c.b0 + c.b1 * cosW + c.b2 * cos2W;
  const numIm = -(c.b1 * sinW + c.b2 * sin2W);
  const denRe = 1 + c.a1 * cosW + c.a2 * cos2W;
  const denIm = -(c.a1 * sinW + c.a2 * sin2W);

  const numMagSq = numRe * numRe + numIm * numIm;
  const denMagSq = Math.max(1e-18, denRe * denRe + denIm * denIm);
  const magSq = numMagSq / denMagSq;
  return Number.isFinite(magSq) ? magSq : 1;
}

export function buildChannelCoefficients(
  state: EqualizerState,
  channel: EqChannelAssignment,
  sampleRateHz: number
): BiquadCoeffs[] {
  if (!state.enabled || !Number.isFinite(sampleRateHz) || sampleRateHz <= 0) return [];
  const coeffs: BiquadCoeffs[] = [];

  if (Number.isFinite(state.bassDb) && Math.abs(state.bassDb) > 1e-4) {
    coeffs.push(
      computeBiquadCoefficients('LOW_SHELF', GLOBAL_BASS_FREQ_HZ, state.bassDb, GLOBAL_SHELF_Q, sampleRateHz)
    );
  }
  if (Number.isFinite(state.trebleDb) && Math.abs(state.trebleDb) > 1e-4) {
    coeffs.push(
      computeBiquadCoefficients('HIGH_SHELF', GLOBAL_TREBLE_FREQ_HZ, state.trebleDb, GLOBAL_SHELF_Q, sampleRateHz)
    );
  }

  if (state.topology === 'GRAPHIC') {
    for (const band of state.graphicBands) {
      if (band.enabled !== false && Number.isFinite(band.gainDb) && Math.abs(band.gainDb) > 1e-4) {
        coeffs.push(
          computeBiquadCoefficients(
            'PEAKING',
            band.centerFrequencyHz,
            band.gainDb,
            computeGraphicEqQ(band.centerFrequencyHz, sampleRateHz),
            sampleRateHz
          )
        );
      }
    }
  } else {
    for (const band of state.parametricBands) {
      if (!band.enabled) continue;
      const applies =
        state.stereoLinkEnabled ||
        band.channel === 'STEREO_LINKED' ||
        band.channel === channel;
      if (applies) {
        coeffs.push(
          computeBiquadCoefficients(band.filterType, band.frequencyHz, band.gainDb, band.qFactor, sampleRateHz)
        );
      }
    }
  }
  return coeffs;
}

export function computeEqResponseCurve(
  state: EqualizerState,
  pointCount: number = 120,
  sampleRateHz: number = 48000
): FrequencyResponsePoint[] {
  const leftCoeffs = buildChannelCoefficients(state, 'LEFT_ONLY', sampleRateHz);
  const rightCoeffs = buildChannelCoefficients(state, 'RIGHT_ONLY', sampleRateHz);

  const selectedBand = state.parametricBands.find((b) => b.id === state.selectedParametricBandId);
  const selectedCoeff =
    state.enabled && state.topology === 'PARAMETRIC' && selectedBand && selectedBand.enabled
      ? computeBiquadCoefficients(
          selectedBand.filterType,
          selectedBand.frequencyHz,
          selectedBand.gainDb,
          selectedBand.qFactor,
          sampleRateHz
        )
      : null;

  const minLog = Math.log(20);
  const maxLog = Math.log(20000);
  const preampOffset = state.enabled && Number.isFinite(state.preampDb) ? state.preampDb : 0;

  const points: FrequencyResponsePoint[] = [];
  for (let i = 0; i < pointCount; i++) {
    const ratio = i / Math.max(1, pointCount - 1);
    const freq = Math.exp(minLog + ratio * (maxLog - minLog));

    let leftMagSq = 1;
    for (const c of leftCoeffs) leftMagSq *= magnitudeSquaredAt(c, freq, sampleRateHz);

    let rightMagSq = 1;
    for (const c of rightCoeffs) rightMagSq *= magnitudeSquaredAt(c, freq, sampleRateHz);

    const leftGainDb = 10 * Math.log10(Math.max(1e-12, leftMagSq)) + preampOffset;
    const rightGainDb = 10 * Math.log10(Math.max(1e-12, rightMagSq)) + preampOffset;
    const selectedBandGainDb = selectedCoeff
      ? 10 * Math.log10(Math.max(1e-12, magnitudeSquaredAt(selectedCoeff, freq, sampleRateHz)))
      : 0;

    points.push({
      frequencyHz: freq,
      leftGainDb,
      rightGainDb,
      selectedBandGainDb,
    });
  }
  return points;
}

export interface GraphicBandPlanEntry {
  bandIndex: number;
  centerFrequencyHz: number;
  gainDb: number;
  coefficients: BiquadCoeffs;
}

export function buildGraphicBandPlan(
  state: EqualizerState,
  sampleRateHz: number = 48000
): GraphicBandPlanEntry[] {
  if (!Number.isFinite(sampleRateHz) || sampleRateHz <= 0) return [];
  return (state.graphicBands ?? []).map((band, idx) => {
    const bandIndex = Number.isInteger(band.index) ? band.index : idx;
    const isActive =
      state.enabled &&
      band.enabled !== false &&
      Number.isFinite(band.gainDb) &&
      Math.abs(band.gainDb) > 1e-4;
    const coefficients = isActive
      ? computeBiquadCoefficients(
          'PEAKING',
          band.centerFrequencyHz,
          band.gainDb,
          computeGraphicEqQ(band.centerFrequencyHz, sampleRateHz),
          sampleRateHz
        )
      : UNITY_BIQUAD_COEFFS;
    return {
      bandIndex,
      centerFrequencyHz: band.centerFrequencyHz,
      gainDb: band.gainDb,
      coefficients,
    };
  });
}

export function estimateMaxPositiveBoostDb(
  state: EqualizerState,
  sampleRateHz: number = 48000
): number {
  if (!state.enabled) return 0;
  const curve = computeEqResponseCurve({ ...state, preampDb: 0 }, 120, sampleRateHz);
  let maxDb = 0;
  for (const pt of curve) {
    if (pt.leftGainDb > maxDb) maxDb = pt.leftGainDb;
    if (pt.rightGainDb > maxDb) maxDb = pt.rightGainDb;
  }
  return maxDb;
}
