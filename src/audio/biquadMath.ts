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

const GRAPHIC_EQ_Q = Math.SQRT2;
const GLOBAL_BASS_FREQ_HZ = 85;
const GLOBAL_TREBLE_FREQ_HZ = 9000;
const GLOBAL_SHELF_Q = Math.SQRT1_2;

export function computeBiquadCoefficients(
  filterType: ParametricFilterType,
  frequencyHz: number,
  gainDb: number,
  qFactor: number,
  sampleRateHz: number = 48000
): BiquadCoeffs {
  const clampedFreq = Math.min(Math.max(frequencyHz, 10), sampleRateHz * 0.48);
  const clampedQ = Math.min(Math.max(qFactor, 0.1), 20);
  const w0 = (2 * Math.PI * clampedFreq) / sampleRateHz;
  const cosW0 = Math.cos(w0);
  const sinW0 = Math.sin(w0);
  const alpha = sinW0 / (2 * clampedQ);
  const aLin = Math.pow(10, gainDb / 40);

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

  return {
    b0: b0 / a0,
    b1: b1 / a0,
    b2: b2 / a0,
    a1: a1 / a0,
    a2: a2 / a0,
  };
}

export function magnitudeSquaredAt(
  c: BiquadCoeffs,
  frequencyHz: number,
  sampleRateHz: number = 48000
): number {
  const omega = (2 * Math.PI * frequencyHz) / sampleRateHz;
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
  return numMagSq / denMagSq;
}

function buildChannelCoefficients(
  state: EqualizerState,
  channel: EqChannelAssignment,
  sampleRateHz: number
): BiquadCoeffs[] {
  if (!state.enabled) return [];
  const coeffs: BiquadCoeffs[] = [];

  if (state.bassDb !== 0) {
    coeffs.push(
      computeBiquadCoefficients('LOW_SHELF', GLOBAL_BASS_FREQ_HZ, state.bassDb, GLOBAL_SHELF_Q, sampleRateHz)
    );
  }
  if (state.trebleDb !== 0) {
    coeffs.push(
      computeBiquadCoefficients('HIGH_SHELF', GLOBAL_TREBLE_FREQ_HZ, state.trebleDb, GLOBAL_SHELF_Q, sampleRateHz)
    );
  }

  if (state.topology === 'GRAPHIC') {
    for (const band of state.graphicBands) {
      if (band.gainDb !== 0) {
        coeffs.push(
          computeBiquadCoefficients('PEAKING', band.centerFrequencyHz, band.gainDb, GRAPHIC_EQ_Q, sampleRateHz)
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
  const preampOffset = state.enabled ? state.preampDb : 0;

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
