import assert from 'node:assert/strict';
import test from 'node:test';
import {
  UNITY_BIQUAD_COEFFS,
  buildChannelCoefficients,
  computeBiquadCoefficients,
  computeEqResponseCurve,
  computeGraphicEqQ,
  magnitudeSquaredAt,
  type BiquadCoeffs,
} from '../src/audio/biquadMath.ts';
import {
  TEN_BAND_FREQUENCIES,
  createDefaultEqualizerState,
  type EqualizerState,
  type ParametricFilterType,
} from '../src/types/auralis.ts';

/**
 * Direct Form I 64-bit IEEE-754 biquad simulator matching Android `BiquadFilterNode`
 * for verifying time-domain sine response, THD, click-free smoothing, and stability.
 */
class DirectForm1Biquad {
  private x1 = 0;
  private x2 = 0;
  private y1 = 0;
  private y2 = 0;
  constructor(private readonly coeffs: BiquadCoeffs) {}

  processSample(input: number): number {
    const safeIn = Number.isFinite(input) ? input : 0;
    let y0 =
      this.coeffs.b0 * safeIn +
      this.coeffs.b1 * this.x1 +
      this.coeffs.b2 * this.x2 -
      this.coeffs.a1 * this.y1 -
      this.coeffs.a2 * this.y2;
    if (!Number.isFinite(y0)) {
      this.x1 = this.x2 = this.y1 = this.y2 = 0;
      return 0;
    }
    if (Math.abs(y0) < 1e-24) y0 = 0;
    this.x2 = this.x1;
    this.x1 = safeIn;
    this.y2 = this.y1;
    this.y1 = y0;
    return y0;
  }
}

function measureTimeDomainGainAndThd(
  coeffsList: BiquadCoeffs[],
  freqHz: number,
  sampleRateHz: number,
  frames = 16384
): { gainDb: number; thdRatio: number; peakOut: number } {
  const filters = coeffsList.map((c) => new DirectForm1Biquad(c));
  const amp = 0.25;
  const skip = frames / 2;
  let inSq = 0;
  let outSq = 0;
  let c2Sum = 0;
  let s2Sum = 0;
  let csSum = 0;
  let ycSum = 0;
  let ysSum = 0;
  let peakOut = 0;
  const count = frames - skip;

  for (let n = 0; n < frames; n++) {
    const angle = (2 * Math.PI * freqHz * n) / sampleRateHz;
    const cosA = Math.cos(angle);
    const sinA = Math.sin(angle);
    const x = amp * sinA;
    let y = x;
    for (const f of filters) y = f.processSample(y);
    assert.ok(Number.isFinite(y), `Non-finite output at sample ${n}`);
    if (n >= skip) {
      inSq += x * x;
      outSq += y * y;
      c2Sum += cosA * cosA;
      s2Sum += sinA * sinA;
      csSum += cosA * sinA;
      ycSum += y * cosA;
      ysSum += y * sinA;
      peakOut = Math.max(peakOut, Math.abs(y));
    }
  }

  const rmsIn = Math.sqrt(inSq / count);
  const rmsOut = Math.sqrt(outSq / count);
  const gainDb = 20 * Math.log10(Math.max(1e-12, rmsOut) / Math.max(1e-12, rmsIn));

  // Exact 2x2 least-squares projection onto cos(w*n), sin(w*n) — zero spectral leakage at any sample rate
  const det = c2Sum * s2Sum - csSum * csSum;
  const aCos = (ycSum * s2Sum - ysSum * csSum) / det;
  const aSin = (c2Sum * ysSum - csSum * ycSum) / det;
  const fundSqMean = (aCos * aCos * c2Sum + aSin * aSin * s2Sum + 2 * aCos * aSin * csSum) / count;
  const meanOutSq = outSq / count;
  const harmonicSqMean = Math.max(0, meanOutSq - fundSqMean);
  const thdRatio = Math.sqrt(harmonicSqMean) / Math.max(1e-12, Math.sqrt(fundSqMean));

  return { gainDb, thdRatio, peakOut };
}

test('Category A: Flat Graphic and Parametric EQ produce exact unity gain and zero harmonic distortion', () => {
  for (const sr of [44100, 48000, 96000]) {
    const graphicFlat: EqualizerState = {
      ...createDefaultEqualizerState(),
      enabled: true,
      topology: 'GRAPHIC',
    };
    const graphicCoeffs = buildChannelCoefficients(graphicFlat, 'LEFT_ONLY', sr);
    assert.equal(graphicCoeffs.length, 0);

    const curve = computeEqResponseCurve(graphicFlat, 64, sr);
    for (const pt of curve) {
      assert.ok(Math.abs(pt.leftGainDb) < 1e-6);
      assert.ok(Math.abs(pt.rightGainDb) < 1e-6);
    }

    const sim = measureTimeDomainGainAndThd([UNITY_BIQUAD_COEFFS], 1000, sr);
    assert.ok(Math.abs(sim.gainDb) < 1e-9, `Expected 0 dB unity gain, got ${sim.gainDb}`);
    assert.ok(sim.thdRatio < 1e-9, `Expected zero distortion on unity pass, got ${sim.thdRatio}`);
  }
});

test('Category B: Graphic EQ Nyquist-prewarped Q preserves 16 kHz accuracy across 44.1 / 48 / 96 kHz', () => {
  for (const sr of [44100, 48000, 96000]) {
    for (const freq of TEN_BAND_FREQUENCIES) {
      const q = computeGraphicEqQ(freq, sr);
      assert.ok(Number.isFinite(q) && q >= 0.35 && q <= 2.0, `Unexpected Q=${q} at ${freq} Hz @ ${sr}`);

      const cPlus = computeBiquadCoefficients('PEAKING', freq, 6.0, q, sr);
      const gainPlus = 10 * Math.log10(magnitudeSquaredAt(cPlus, freq, sr));
      assert.ok(Math.abs(gainPlus - 6.0) < 0.05, `+6 dB target failed at ${freq}Hz@${sr}: ${gainPlus}`);

      const cMinus = computeBiquadCoefficients('PEAKING', freq, -6.0, q, sr);
      const gainMinus = 10 * Math.log10(magnitudeSquaredAt(cMinus, freq, sr));
      assert.ok(Math.abs(gainMinus + 6.0) < 0.05, `-6 dB target failed at ${freq}Hz@${sr}: ${gainMinus}`);

      if (freq === 125 || freq === 1000 || freq === 16000) {
        const sim = measureTimeDomainGainAndThd([cPlus], freq, sr);
        assert.ok(Math.abs(sim.gainDb - 6.0) < 0.25, `Time-domain gain mismatch @ ${freq}Hz/${sr}: ${sim.gainDb}`);
        assert.ok(sim.thdRatio < 1e-4, `Unexpected biquad THD @ ${freq}Hz/${sr}: ${sim.thdRatio}`);
      }
    }
  }
});

test('Category B: Graphic EQ disabled band is bypassed independently while remaining bands stay active', () => {
  const base = createDefaultEqualizerState();
  const state: EqualizerState = {
    ...base,
    enabled: true,
    topology: 'GRAPHIC',
    graphicBands: base.graphicBands.map((b) =>
      b.centerFrequencyHz === 1000
        ? { ...b, gainDb: 8.0, enabled: false }
        : b.centerFrequencyHz === 4000
          ? { ...b, gainDb: 5.0, enabled: true }
          : b
    ),
  };

  const coeffs = buildChannelCoefficients(state, 'LEFT_ONLY', 48000);
  assert.equal(coeffs.length, 1);

  const sim1k = measureTimeDomainGainAndThd(coeffs, 1000, 48000);
  const sim4k = measureTimeDomainGainAndThd(coeffs, 4000, 48000);
  assert.ok(Math.abs(sim1k.gainDb) < 0.5, `Disabled 1kHz band affected signal: ${sim1k.gainDb} dB`);
  assert.ok(sim4k.gainDb > 4.6 && sim4k.gainDb < 5.3, `Active 4kHz band mismatch: ${sim4k.gainDb} dB`);
});

test('Category B: Parametric EQ all 7 filter types and dual-mono channel routing', () => {
  const sr = 48000;
  const checks: Array<{
    type: ParametricFilterType;
    fc: number;
    gain: number;
    q: number;
    testFreq: number;
    expectMinDb: number;
    expectMaxDb: number;
  }> = [
    { type: 'PEAKING', fc: 1000, gain: 9, q: 2.5, testFreq: 1000, expectMinDb: 8.8, expectMaxDb: 9.2 },
    { type: 'LOW_SHELF', fc: 120, gain: 6, q: 0.707, testFreq: 30, expectMinDb: 5.7, expectMaxDb: 6.2 },
    { type: 'HIGH_SHELF', fc: 6000, gain: -6, q: 0.707, testFreq: 16000, expectMinDb: -6.2, expectMaxDb: -5.4 },
    { type: 'LOW_PASS', fc: 1000, gain: 0, q: 0.707, testFreq: 8000, expectMinDb: -120, expectMaxDb: -30 },
    { type: 'HIGH_PASS', fc: 1000, gain: 0, q: 0.707, testFreq: 100, expectMinDb: -120, expectMaxDb: -30 },
    { type: 'BAND_PASS', fc: 1000, gain: 0, q: 4.0, testFreq: 1000, expectMinDb: -0.2, expectMaxDb: 0.2 },
    { type: 'NOTCH', fc: 1000, gain: 0, q: 4.0, testFreq: 1000, expectMinDb: -300, expectMaxDb: -25 },
  ];

  for (const c of checks) {
    const coeffs = computeBiquadCoefficients(c.type, c.fc, c.gain, c.q, sr);
    const sim = measureTimeDomainGainAndThd([coeffs], c.testFreq, sr);
    assert.ok(
      sim.gainDb >= c.expectMinDb && sim.gainDb <= c.expectMaxDb,
      `${c.type} @ ${c.testFreq}Hz expected [${c.expectMinDb}, ${c.expectMaxDb}], got ${sim.gainDb}`
    );
  }

  // Dual-mono routing test
  const dualMonoState: EqualizerState = {
    ...createDefaultEqualizerState(),
    enabled: true,
    topology: 'PARAMETRIC',
    stereoLinkEnabled: false,
    parametricBands: [
      { id: 'l1', enabled: true, frequencyHz: 1000, gainDb: 6, qFactor: 1.5, filterType: 'PEAKING', channel: 'LEFT_ONLY' },
      { id: 'r1', enabled: true, frequencyHz: 1000, gainDb: -6, qFactor: 1.5, filterType: 'PEAKING', channel: 'RIGHT_ONLY' },
    ],
  };
  const leftCoeffs = buildChannelCoefficients(dualMonoState, 'LEFT_ONLY', sr);
  const rightCoeffs = buildChannelCoefficients(dualMonoState, 'RIGHT_ONLY', sr);
  assert.equal(leftCoeffs.length, 1);
  assert.equal(rightCoeffs.length, 1);
  assert.ok(10 * Math.log10(magnitudeSquaredAt(leftCoeffs[0], 1000, sr)) > 5.8);
  assert.ok(10 * Math.log10(magnitudeSquaredAt(rightCoeffs[0], 1000, sr)) < -5.8);
});

test('Category C & E: Smooth coefficient interpolation remains click-free and pole-stable mid-ramp', () => {
  const sr = 48000;
  const start = UNITY_BIQUAD_COEFFS;
  const target = computeBiquadCoefficients('PEAKING', 1000, 12.0, 2.0, sr);
  const rampSamples = 192;

  let b0 = start.b0, b1 = start.b1, b2 = start.b2, a1 = start.a1, a2 = start.a2;
  const sb0 = (target.b0 - b0) / rampSamples;
  const sb1 = (target.b1 - b1) / rampSamples;
  const sb2 = (target.b2 - b2) / rampSamples;
  const sa1 = (target.a1 - a1) / rampSamples;
  const sa2 = (target.a2 - a2) / rampSamples;

  let x1 = 0, x2 = 0, y1 = 0, y2 = 0;
  let prevY = 0;
  let maxJump = 0;

  // Warm up 512 samples at unity, then linearly interpolate coefficients over 192 samples
  for (let n = 0; n < 1024; n++) {
    const x = 0.25 * Math.sin((2 * Math.PI * 1000 * n) / sr);
    if (n >= 512 && n < 512 + rampSamples) {
      b0 += sb0; b1 += sb1; b2 += sb2; a1 += sa1; a2 += sa2;
      // Verify convex Jury-Marden pole stability at every intermediate ramp step
      assert.ok(Math.abs(a2) < 1.0 && Math.abs(a1) < 1.0 + a2, `Intermediate ramp pole unstable at step ${n}`);
    } else if (n === 512 + rampSamples) {
      b0 = target.b0; b1 = target.b1; b2 = target.b2; a1 = target.a1; a2 = target.a2;
    }
    const y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2;
    assert.ok(Number.isFinite(y));
    if (n > 0) maxJump = Math.max(maxJump, Math.abs(y - prevY));
    prevY = y;
    x2 = x1; x1 = x;
    y2 = y1; y1 = y;
  }

  assert.ok(maxJump < 0.15, `Excessive click jump during live +12 dB ramp: ${maxJump}`);
});

test('Category D: Parameter validation, NaN/Inf sanitization, and Jury-Marden pole stability', () => {
  const cases: Array<[ParametricFilterType, number, number, number, number]> = [
    ['PEAKING', Number.NaN, Number.POSITIVE_INFINITY, Number.NaN, 48000],
    ['PEAKING', 1000, 6, 1, Number.NaN],
    ['PEAKING', 1000, 6, 1, -48000],
    ['PEAKING', 19950, 24, 20, 44100],
    ['LOW_PASS', 15, 0, 18, 192000],
    ['HIGH_SHELF', 18000, 18, 0.2, 48000],
    ['NOTCH', 22000, 0, 15, 44100],
  ];

  for (const [type, f, g, q, sr] of cases) {
    const c = computeBiquadCoefficients(type, f, g, q, sr);
    for (const val of [c.b0, c.b1, c.b2, c.a1, c.a2]) {
      assert.ok(Number.isFinite(val), `Non-finite coeff for ${type}`);
    }
    assert.ok(Math.abs(c.a2) < 1.0, `Pole a2 unstable: ${c.a2}`);
    assert.ok(Math.abs(c.a1) < 1.0 + c.a2, `Pole a1 unstable: a1=${c.a1}, a2=${c.a2}`);
  }

  // Dirty PCM samples with NaN/Inf recover cleanly without poisoning filter history
  const filter = new DirectForm1Biquad(computeBiquadCoefficients('PEAKING', 1000, 6, 1.4, 48000));
  for (let i = 0; i < 1000; i++) {
    const raw = i === 50 ? Number.NaN : i === 51 ? Number.POSITIVE_INFINITY : 0.3 * Math.sin(i * 0.1);
    const out = filter.processSample(raw);
    assert.ok(Number.isFinite(out), `Filter output poisoned at sample ${i}`);
  }
});
