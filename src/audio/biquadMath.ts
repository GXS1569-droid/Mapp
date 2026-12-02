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

export interface GraphicBandPlan {
  bandIndex: number;
  frequencyHz: number;
  qFactor: number;
  solvedGainDb: number;
  coefficients: BiquadCoeffs;
}

export const UNITY_COEFFS: BiquadCoeffs = { b0: 1, b1: 0, b2: 0, a1: 0, a2: 0 };

const GRAPHIC_BW_OCTAVES = 1.05;
const GLOBAL_BASS_FREQ_HZ = 85;
const GLOBAL_TREBLE_FREQ_HZ = 9000;
const GLOBAL_SHELF_Q = Math.SQRT1_2;

export function isUnityCoeffs(c: BiquadCoeffs): boolean {
  return c.b0 === 1 && c.b1 === 0 && c.b2 === 0 && c.a1 === 0 && c.a2 === 0;
}

export function isStableAndFiniteCoeffs(c: BiquadCoeffs): boolean {
  if (
    !Number.isFinite(c.b0) ||
    !Number.isFinite(c.b1) ||
    !Number.isFinite(c.b2) ||
    !Number.isFinite(c.a1) ||
    !Number.isFinite(c.a2)
  ) {
    return false;
  }
  return Math.abs(c.a2) < 1 - 1e-9 && Math.abs(c.a1) < 1 + c.a2 - 1e-9;
}

export function computeGraphicBandQ(
  frequencyHz: number,
  sampleRateHz: number = 48000,
  bwOctaves: number = GRAPHIC_BW_OCTAVES
): number {
  if (!Number.isFinite(frequencyHz) || !Number.isFinite(sampleRateHz) || sampleRateHz < 1000) {
    return Math.SQRT2;
  }
  const maxFreq = Math.min(20000, sampleRateHz * 0.495);
  const clampedFreq = Math.min(Math.max(frequencyHz, 10), maxFreq);
  const w0 = (2 * Math.PI * clampedFreq) / sampleRateHz;
  const sinW0 = Math.max(1e-6, Math.sin(w0));
  const qEff = 1 / (2 * Math.sinh((Math.LN2 / 2) * bwOctaves * (w0 / sinW0)));
  return Number.isFinite(qEff) ? Math.min(Math.max(qEff, 0.1), 20) : Math.SQRT2;
}

export function computeBiquadCoefficients(
  filterType: ParametricFilterType,
  frequencyHz: number,
  gainDb: number,
  qFactor: number,
  sampleRateHz: number = 48000
): BiquadCoeffs {
  if (!Number.isFinite(sampleRateHz) || sampleRateHz < 1000) return UNITY_COEFFS;
  if (!Number.isFinite(frequencyHz) || !Number.isFinite(gainDb) || !Number.isFinite(qFactor)) {
    return UNITY_COEFFS;
  }

  const maxFreq = Math.min(20000, sampleRateHz * 0.495);
  const clampedFreq = Math.min(Math.max(frequencyHz, 10), Math.max(10, maxFreq));
  const clampedQ = Math.min(Math.max(qFactor, 0.1), 20);
  const clampedGainDb = Math.min(Math.max(gainDb, -36), 36);

  if (
    (filterType === 'PEAKING' || filterType === 'LOW_SHELF' || filterType === 'HIGH_SHELF') &&
    Math.abs(clampedGainDb) < 1e-6
  ) {
    return UNITY_COEFFS;
  }

  const w0 = (2 * Math.PI * clampedFreq) / sampleRateHz;
  const cosW0 = Math.cos(w0);
  const sinW0 = Math.sin(w0);
  const alpha = sinW0 / (2 * clampedQ);
  const aLin = Math.pow(10, clampedGainDb / 40);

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

  if (!Number.isFinite(a0) || Math.abs(a0) < 1e-12) return UNITY_COEFFS;
  const coeffs: BiquadCoeffs = {
    b0: b0 / a0,
    b1: b1 / a0,
    b2: b2 / a0,
    a1: a1 / a0,
    a2: a2 / a0,
  };
  return isStableAndFiniteCoeffs(coeffs) ? coeffs : UNITY_COEFFS;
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

function solveLinearSystem(A: number[][], b: number[]): number[] {
  const n = b.length;
  const aug = A.map((row, r) => [...row, b[r]]);
  for (let i = 0; i < n; i++) {
    let maxRow = i;
    let maxVal = Math.abs(aug[i][i]);
    for (let r = i + 1; r < n; r++) {
      const v = Math.abs(aug[r][i]);
      if (v > maxVal) {
        maxVal = v;
        maxRow = r;
      }
    }
    if (maxRow !== i) {
      [aug[i], aug[maxRow]] = [aug[maxRow], aug[i]];
    }
    const pivot = aug[i][i];
    if (!Number.isFinite(pivot) || Math.abs(pivot) < 1e-9) continue;
    for (let c = i; c <= n; c++) aug[i][c] /= pivot;
    for (let r = 0; r < n; r++) {
      if (r === i) continue;
      const factor = aug[r][i];
      if (factor === 0) continue;
      for (let c = i; c <= n; c++) aug[r][c] -= factor * aug[i][c];
    }
  }
  return aug.map((row, i) => (Number.isFinite(row[n]) ? row[n] : b[i]));
}

export function buildGraphicBandPlan(
  state: EqualizerState,
  sampleRateHz: number = 48000
): GraphicBandPlan[] {
  if (!state.enabled || !Number.isFinite(sampleRateHz) || sampleRateHz < 1000) return [];
  const activeBands = (state.graphicBands ?? []).filter(
    (b) => b.enabled !== false && Number.isFinite(b.gainDb) && Math.abs(b.gainDb) > 1e-4
  );
  if (activeBands.length === 0) return [];

  const n = activeBands.length;
  const maxFreq = Math.min(20000, sampleRateHz * 0.495);
  const freqs = activeBands.map((b) =>
    Number.isFinite(b.centerFrequencyHz) ? Math.min(Math.max(b.centerFrequencyHz, 10), maxFreq) : 1000
  );
  const targets = activeBands.map((b) => Math.min(Math.max(b.gainDb, -24), 24));
  const qs = freqs.map((f) => computeGraphicBandQ(f, sampleRateHz, GRAPHIC_BW_OCTAVES));

  if (n === 1) {
    return [
      {
        bandIndex: activeBands[0].index,
        frequencyHz: freqs[0],
        qFactor: qs[0],
        solvedGainDb: targets[0],
        coefficients: computeBiquadCoefficients('PEAKING', freqs[0], targets[0], qs[0], sampleRateHz),
      },
    ];
  }

  const M = freqs.map((fi, i) =>
    freqs.map((fj, j) => {
      if (i === j) return 1.0;
      const probe = Math.abs(targets[j]) >= 0.5 ? targets[j] : 6.0;
      const c = computeBiquadCoefficients('PEAKING', fj, probe, qs[j], sampleRateHz);
      return (10 * Math.log10(Math.max(1e-12, magnitudeSquaredAt(c, fi, sampleRateHz)))) / probe;
    })
  );

  let solved = solveLinearSystem(M, targets).map((g, k) =>
    Number.isFinite(g) ? Math.min(Math.max(g, -30), 30) : targets[k]
  );

  for (let iter = 0; iter < 2; iter++) {
    const stepCoeffs = freqs.map((f, j) =>
      computeBiquadCoefficients('PEAKING', f, solved[j], qs[j], sampleRateHz)
    );
    const err = freqs.map((f, i) => {
      let magSq = 1;
      for (const c of stepCoeffs) magSq *= magnitudeSquaredAt(c, f, sampleRateHz);
      return targets[i] - 10 * Math.log10(Math.max(1e-12, magSq));
    });
    const delta = solveLinearSystem(M, err);
    solved = solved.map((g, j) => {
      const next = g + (Number.isFinite(delta[j]) ? delta[j] : 0);
      return Math.min(Math.max(next, -30), 30);
    });
  }

  return activeBands.map((b, j) => ({
    bandIndex: b.index,
    frequencyHz: freqs[j],
    qFactor: qs[j],
    solvedGainDb: solved[j],
    coefficients: computeBiquadCoefficients('PEAKING', freqs[j], solved[j], qs[j], sampleRateHz),
  }));
}

export function buildChannelCoefficients(
  state: EqualizerState,
  channel: EqChannelAssignment,
  sampleRateHz: number
): BiquadCoeffs[] {
  if (!state.enabled || !Number.isFinite(sampleRateHz) || sampleRateHz < 1000) return [];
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
    for (const plan of buildGraphicBandPlan(state, sampleRateHz)) {
      coeffs.push(plan.coefficients);
    }
  } else {
    for (const band of state.parametricBands ?? []) {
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

export function estimateMaxPositiveBoostDb(
  state: EqualizerState,
  sampleRateHz: number = 48000
): number {
  if (!state.enabled) return 0;
  const leftCoeffs = buildChannelCoefficients(state, 'LEFT_ONLY', sampleRateHz);
  const rightCoeffs = buildChannelCoefficients(state, 'RIGHT_ONLY', sampleRateHz);
  if (leftCoeffs.length === 0 && rightCoeffs.length === 0) return 0;

  const minLog = Math.log(20);
  const maxFreq = Math.min(20000, sampleRateHz * 0.49);
  const maxLog = Math.log(Math.max(21, maxFreq));
  let maxBoost = 0;
  const steps = 64;
  for (let i = 0; i < steps; i++) {
    const freq = Math.exp(minLog + (i / (steps - 1)) * (maxLog - minLog));
    let lSq = 1;
    for (const c of leftCoeffs) lSq *= magnitudeSquaredAt(c, freq, sampleRateHz);
    let rSq = 1;
    for (const c of rightCoeffs) rSq *= magnitudeSquaredAt(c, freq, sampleRateHz);
    const db = 10 * Math.log10(Math.max(1e-12, Math.max(lSq, rSq)));
    if (db > maxBoost) maxBoost = db;
  }
  return maxBoost;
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

