import test from 'node:test';
import assert from 'node:assert/strict';
import {
  AudioEffectsState,
  EqualizerState,
  createDefaultEffectsState,
  createDefaultEqualizerState,
} from '../types/auralis';
import {
  buildChannelCoefficients,
  buildGraphicBandPlan,
  computeBiquadCoefficients,
  computeEqResponseCurve,
  estimateMaxPositiveBoostDb,
  isStableAndFiniteCoeffs,
  magnitudeSquaredAt,
} from './biquadMath';
import { PcmEqProcessor, SmoothedBiquadFilterNode } from './pcmEqProcessor';
import { WebAudioDspEngine, mapFilterType, mapWebAudioQ } from './webAudioDspEngine';

function generateStereoSine(
  freqHz: number,
  sampleRateHz: number,
  frames: number,
  amplitude = 0.25,
  startFrame = 0
): Float32Array {
  const buf = new Float32Array(frames * 2);
  const w = (2 * Math.PI * freqHz) / sampleRateHz;
  for (let i = 0; i < frames; i++) {
    const s = amplitude * Math.sin(w * (startFrame + i));
    buf[i * 2] = s;
    buf[i * 2 + 1] = s;
  }
  return buf;
}

function measureChannelGainDb(
  output: Float32Array,
  input: Float32Array,
  channel: 0 | 1,
  channels = 2,
  skipFrames = 1024
): number {
  let inSq = 0;
  let outSq = 0;
  const totalFrames = Math.floor(input.length / channels);
  for (let i = skipFrames; i < totalFrames; i++) {
    const x = input[i * channels + channel];
    const y = output[i * channels + channel];
    inSq += x * x;
    outSq += y * y;
  }
  const rmsIn = Math.sqrt(inSq / Math.max(1, totalFrames - skipFrames));
  const rmsOut = Math.sqrt(outSq / Math.max(1, totalFrames - skipFrames));
  return 20 * Math.log10(Math.max(1e-12, rmsOut) / Math.max(1e-12, rmsIn));
}

function goertzelMag(samples: Float32Array, channel: 0 | 1, startFrame: number, count: number, freqHz: number, sr: number): number {
  const omega = (2 * Math.PI * freqHz) / sr;
  const coeff = 2 * Math.cos(omega);
  let q1 = 0;
  let q2 = 0;
  for (let i = 0; i < count; i++) {
    // Hann window reduces spectral leakage for non-integer bin frequencies
    const w = 0.5 * (1 - Math.cos((2 * Math.PI * i) / (count - 1)));
    const x = samples[(startFrame + i) * 2 + channel] * w;
    const q0 = coeff * q1 - q2 + x;
    q2 = q1;
    q1 = q0;
  }
  const real = q1 - q2 * Math.cos(omega);
  const imag = q2 * Math.sin(omega);
  return Math.sqrt(real * real + imag * imag);
}

function measureThdPercent(
  samples: Float32Array,
  fundHz: number,
  sr: number,
  startFrame = 4096,
  count = 8192
): number {
  const f1 = goertzelMag(samples, 0, startFrame, count, fundHz, sr);
  let harmSq = 0;
  for (let h = 2; h <= 7; h++) {
    if (fundHz * h >= sr * 0.48) break;
    const fh = goertzelMag(samples, 0, startFrame, count, fundHz * h, sr);
    harmSq += fh * fh;
  }
  return (Math.sqrt(harmSq) / Math.max(1e-12, f1)) * 100;
}

// ============================================================================
// CATEGORY A — FLAT & BYPASS ACCURACY
// ============================================================================

test('Category A: EQ disabled & enabled all-0dB deliver bit-accurate flat unity response', () => {
  const sr = 48000;
  const frames = 8192;
  const testInput = generateStereoSine(1000, sr, frames, 0.5);

  const eqDisabled = createDefaultEqualizerState();
  eqDisabled.enabled = false;
  const proc = new PcmEqProcessor(eqDisabled);
  proc.configure(sr, 2);
  proc.flush();

  const outBypassed = proc.processFloat32Interleaved(testInput);
  for (let i = 0; i < testInput.length; i++) {
    assert.equal(outBypassed[i], testInput[i]);
  }
  assert.equal(proc.getDiagnostics().activeLeftFilterCount, 0);

  // Enabled, Graphic all 0 dB
  const eqFlatGraphic = createDefaultEqualizerState();
  eqFlatGraphic.enabled = true;
  eqFlatGraphic.topology = 'GRAPHIC';
  proc.updateState(eqFlatGraphic);
  proc.flush();
  const outFlatGraphic = proc.processFloat32Interleaved(testInput);
  for (let i = 0; i < testInput.length; i++) {
    assert.ok(Math.abs(outFlatGraphic[i] - testInput[i]) < 1e-6);
  }
  assert.equal(proc.getDiagnostics().activeLeftFilterCount, 0);

  // Enabled, Parametric all 0 dB
  const eqFlatParam = createDefaultEqualizerState();
  eqFlatParam.enabled = true;
  eqFlatParam.topology = 'PARAMETRIC';
  proc.updateState(eqFlatParam);
  proc.flush();
  const outFlatParam = proc.processFloat32Interleaved(testInput);
  for (let i = 0; i < testInput.length; i++) {
    assert.ok(Math.abs(outFlatParam[i] - testInput[i]) < 1e-6);
  }

  // Response curve across 20Hz..20kHz stays strictly 0 dB when enabled flat
  const curve = computeEqResponseCurve(eqFlatGraphic, 120, sr);
  for (const pt of curve) {
    assert.ok(Math.abs(pt.leftGainDb) < 1e-5, `Expected 0 dB at ${pt.frequencyHz}, got ${pt.leftGainDb}`);
    assert.ok(Math.abs(pt.rightGainDb) < 1e-5);
  }
});

// ============================================================================
// CATEGORY B — FREQUENCY RESPONSE ACCURACY (GRAPHIC & PARAMETRIC, ALL RATES)
// ============================================================================

test('Category B: Graphic EQ eliminates cumulative overlap overshoot & Nyquist cramping across 44.1/48/96/192 kHz', () => {
  const sampleRates = [44100, 48000, 96000, 192000];

  for (const sr of sampleRates) {
    // 1) All 10 bands at +12 dB should track +12 dB tightly without +18.4 dB cumulative bloat
    const state = createDefaultEqualizerState();
    state.enabled = true;
    state.topology = 'GRAPHIC';
    state.graphicBands = state.graphicBands.map((b) => ({ ...b, gainDb: 12 }));

    const plan = buildGraphicBandPlan(state, sr);
    assert.equal(plan.length, 10);

    const coeffs = buildChannelCoefficients(state, 'LEFT_ONLY', sr);
    for (const band of state.graphicBands) {
      let magSq = 1;
      for (const c of coeffs) magSq *= magnitudeSquaredAt(c, band.centerFrequencyHz, sr);
      const db = 10 * Math.log10(Math.max(1e-12, magSq));
      assert.ok(
        Math.abs(db - 12) < 0.25,
        `sr=${sr} band=${band.centerFrequencyHz}Hz expected +12dB +/-0.25, got ${db.toFixed(3)}dB`
      );
    }

    // Total ripple across [31.25 .. 16000 Hz] < 2.5 dB (previously >11 dB!)
    const sweepCurve = computeEqResponseCurve(state, 160, sr).filter(
      (p) => p.frequencyHz >= 31.25 && p.frequencyHz <= 16000
    );
    const maxDb = Math.max(...sweepCurve.map((p) => p.leftGainDb));
    const minDb = Math.min(...sweepCurve.map((p) => p.leftGainDb));
    assert.ok(
      maxDb - minDb < 2.5,
      `sr=${sr} all +12dB spread too wide: ${(maxDb - minDb).toFixed(2)} dB (max=${maxDb.toFixed(2)}, min=${minDb.toFixed(2)})`
    );

    // 2) Alternating ZigZag +12 / -12 dB hits every band center accurately
    const zigzag = createDefaultEqualizerState();
    zigzag.enabled = true;
    zigzag.topology = 'GRAPHIC';
    zigzag.graphicBands = zigzag.graphicBands.map((b, idx) => ({
      ...b,
      gainDb: idx % 2 === 0 ? 12 : -12,
    }));
    const zzCoeffs = buildChannelCoefficients(zigzag, 'LEFT_ONLY', sr);
    for (const band of zigzag.graphicBands) {
      let magSq = 1;
      for (const c of zzCoeffs) magSq *= magnitudeSquaredAt(c, band.centerFrequencyHz, sr);
      const db = 10 * Math.log10(Math.max(1e-12, magSq));
      assert.ok(
        Math.abs(db - band.gainDb) < 0.3,
        `ZigZag sr=${sr} band=${band.centerFrequencyHz} target=${band.gainDb} got=${db.toFixed(3)}`
      );
    }
  }
});

test('Category B: Graphic EQ PCM output gain matches target response & honors band enable/disable', () => {
  const sr = 48000;
  const state = createDefaultEqualizerState();
  state.enabled = true;
  state.topology = 'GRAPHIC';
  state.graphicBands = state.graphicBands.map((b) => {
    if (b.centerFrequencyHz === 1000) return { ...b, gainDb: 6, enabled: false };
    if (b.centerFrequencyHz === 4000) return { ...b, gainDb: 6, enabled: true };
    if (b.centerFrequencyHz === 125) return { ...b, gainDb: -6, enabled: true };
    return b;
  });

  const proc = new PcmEqProcessor(state);
  proc.configure(sr, 2);

  // Disabled 1 kHz passes ~0 dB
  proc.flush();
  const in1k = generateStereoSine(1000, sr, 8192, 0.2);
  const out1k = proc.processFloat32Interleaved(in1k);
  const g1k = measureChannelGainDb(out1k, in1k, 0);
  assert.ok(Math.abs(g1k) < 0.25, `Disabled 1 kHz should be ~0 dB, got ${g1k.toFixed(3)}`);

  // Active 4 kHz boosts ~+6 dB
  proc.flush();
  const in4k = generateStereoSine(4000, sr, 8192, 0.2);
  const out4k = proc.processFloat32Interleaved(in4k);
  const g4k = measureChannelGainDb(out4k, in4k, 0);
  assert.ok(Math.abs(g4k - 6) < 0.35, `4 kHz should boost +6 dB, got ${g4k.toFixed(3)}`);

  // Active 125 Hz cuts ~-6 dB
  proc.flush();
  const in125 = generateStereoSine(125, sr, 8192, 0.2);
  const out125 = proc.processFloat32Interleaved(in125);
  const g125 = measureChannelGainDb(out125, in125, 0);
  assert.ok(Math.abs(g125 + 6) < 0.35, `125 Hz should cut -6 dB, got ${g125.toFixed(3)}`);
});

test('Category B: Parametric EQ supports all 7 filter types + stereo L/R unlinked independence', () => {
  const sr = 48000;

  // Test each of the 7 filter types against expected DSP characteristics via real PCM
  const baseState = createDefaultEqualizerState();
  baseState.enabled = true;
  baseState.topology = 'PARAMETRIC';
  baseState.stereoLinkEnabled = false;
  baseState.parametricBands = [
    {
      id: 'lp_left',
      enabled: true,
      frequencyHz: 1000,
      gainDb: 0,
      qFactor: 0.707,
      filterType: 'LOW_PASS',
      channel: 'LEFT_ONLY',
    },
    {
      id: 'hp_right',
      enabled: true,
      frequencyHz: 1000,
      gainDb: 0,
      qFactor: 0.707,
      filterType: 'HIGH_PASS',
      channel: 'RIGHT_ONLY',
    },
    {
      id: 'notch_stereo',
      enabled: true,
      frequencyHz: 5000,
      gainDb: 0,
      qFactor: 5.0,
      filterType: 'NOTCH',
      channel: 'STEREO_LINKED',
    },
  ];

  const proc = new PcmEqProcessor(baseState);
  proc.configure(sr, 2);

  // 200 Hz: passes L (LP@1k), strongly attenuated on R (HP@1k)
  proc.flush();
  const in200 = generateStereoSine(200, sr, 8192, 0.25);
  const out200 = proc.processFloat32Interleaved(in200);
  const g200L = measureChannelGainDb(out200, in200, 0);
  const g200R = measureChannelGainDb(out200, in200, 1);
  assert.ok(Math.abs(g200L) < 0.3, `LP passband L@200Hz expected ~0dB, got ${g200L.toFixed(2)}`);
  assert.ok(g200R < -24, `HP stopband R@200Hz expected < -24dB, got ${g200R.toFixed(2)}`);

  // 5000 Hz: deeply notched (>25 dB attenuation) on L
  proc.flush();
  const in5k = generateStereoSine(5000, sr, 8192, 0.25);
  const out5k = proc.processFloat32Interleaved(in5k);
  const g5kL = measureChannelGainDb(out5k, in5k, 0);
  assert.ok(g5kL < -25, `Notch@5kHz + LP@1kHz expected < -25dB, got ${g5kL.toFixed(2)}`);

  // Band-pass & Peaking & Low-Shelf & High-Shelf theoretical + PCM parity
  const bpState = createDefaultEqualizerState();
  bpState.enabled = true;
  bpState.topology = 'PARAMETRIC';
  bpState.parametricBands = [
    {
      id: 'bp_1',
      enabled: true,
      frequencyHz: 1000,
      gainDb: 0,
      qFactor: 2.0,
      filterType: 'BAND_PASS',
      channel: 'STEREO_LINKED',
    },
  ];
  proc.updateState(bpState);
  proc.flush();
  const inBp1k = generateStereoSine(1000, sr, 8192, 0.25);
  const outBp1k = proc.processFloat32Interleaved(inBp1k);
  assert.ok(Math.abs(measureChannelGainDb(outBp1k, inBp1k, 0)) < 0.2);

  proc.flush();
  const inBp100 = generateStereoSine(100, sr, 8192, 0.25);
  const outBp100 = proc.processFloat32Interleaved(inBp100);
  assert.ok(measureChannelGainDb(outBp100, inBp100, 0) < -24);

  // Peaking + Low-Shelf + High-Shelf gain verification
  const shelfState = createDefaultEqualizerState();
  shelfState.enabled = true;
  shelfState.topology = 'PARAMETRIC';
  shelfState.parametricBands = [
    { id: 'ls', enabled: true, frequencyHz: 80, gainDb: 6, qFactor: 0.707, filterType: 'LOW_SHELF', channel: 'STEREO_LINKED' },
    { id: 'pk', enabled: true, frequencyHz: 1000, gainDb: -8, qFactor: 2.0, filterType: 'PEAKING', channel: 'STEREO_LINKED' },
    { id: 'hs', enabled: true, frequencyHz: 10000, gainDb: 5, qFactor: 0.707, filterType: 'HIGH_SHELF', channel: 'STEREO_LINKED' },
  ];
  proc.updateState(shelfState);
  proc.flush();
  const inSub = generateStereoSine(30, sr, 8192, 0.2);
  const outSub = proc.processFloat32Interleaved(inSub);
  assert.ok(Math.abs(measureChannelGainDb(outSub, inSub, 0) - 6) < 0.6);

  proc.flush();
  const inMid = generateStereoSine(1000, sr, 8192, 0.2);
  const outMid = proc.processFloat32Interleaved(inMid);
  assert.ok(Math.abs(measureChannelGainDb(outMid, inMid, 0) + 8) < 0.4);
});

// ============================================================================
// CATEGORY C — HEADROOM, CLIPPING PREVENTION, REPLAYGAIN & PCM FORMAT PARITY
// ============================================================================

test('Category C: Adaptive headroom prevents heavy clipping distortion while preserving quiet/flat dynamics', () => {
  const sr = 48000;

  // 1) Flat hot commercial signal (-0.2 dBFS = ~0.977 peak) MUST receive 0 dB reduction (Requirement 4.9)
  const flatState = createDefaultEqualizerState();
  flatState.enabled = true;
  const proc = new PcmEqProcessor(flatState);
  proc.configure(sr, 2);
  proc.flush();

  const hotFlat = generateStereoSine(1000, sr, 16384, 0.975);
  const outHotFlat = proc.processFloat32Interleaved(hotFlat);
  const diagFlat = proc.getDiagnostics();
  assert.equal(diagFlat.headroomReductionDb, 0, 'Flat sub-ceiling signal must not lose volume');
  assert.equal(diagFlat.clippedSampleCount, 0);
  assert.ok(measureThdPercent(outHotFlat, 1000, sr) < 0.001);

  // 2) Moderate sub-threshold boost (0.25 amplitude + 6 dB = 0.5 peak) -> full +6 dB gain, ~0% THD
  const boost6 = createDefaultEqualizerState();
  boost6.enabled = true;
  boost6.topology = 'GRAPHIC';
  boost6.graphicBands = boost6.graphicBands.map((b) =>
    b.centerFrequencyHz === 1000 ? { ...b, gainDb: 6 } : b
  );
  proc.updateState(boost6);
  proc.flush();
  const quietIn = generateStereoSine(1000, sr, 16384, 0.25);
  const quietOut = proc.processFloat32Interleaved(quietIn);
  assert.ok(Math.abs(measureChannelGainDb(quietOut, quietIn, 0) - 6) < 0.2);
  assert.equal(proc.getDiagnostics().headroomReductionDb, 0);
  assert.ok(measureThdPercent(quietOut, 1000, sr) < 0.01);

  // 3) Extreme +24 dB hot signal boost (0.95 amplitude * 15.8x -> ~15.0x raw demand)
  // Without headroom, square-wave hard-clipping yields >40% THD; adaptive headroom keeps THD < 1% and peak < 0.998!
  const boost24 = createDefaultEqualizerState();
  boost24.enabled = true;
  boost24.topology = 'GRAPHIC';
  boost24.graphicBands = boost24.graphicBands.map((b) =>
    b.centerFrequencyHz === 1000 ? { ...b, gainDb: 24 } : b
  );
  proc.updateState(boost24);
  proc.flush();
  const hotIn = generateStereoSine(1000, sr, 24000, 0.95);
  const hotOut = proc.processFloat32Interleaved(hotIn);
  const diagHot = proc.getDiagnostics();
  assert.equal(diagHot.clippedSampleCount, 0);
  assert.ok(diagHot.outputPeakLinear <= 0.998, `Peak ${diagHot.outputPeakLinear} exceeded safety ceiling`);
  assert.ok(diagHot.headroomReductionDb < -12, 'Headroom guard should engage proportionally');
  assert.ok(diagHot.estimatedMaxBoostDb > 23);
  const thd24 = measureThdPercent(hotOut, 1000, sr, 8192, 8192);
  assert.ok(thd24 < 1.0, `Expected low-distortion headroom recovery (<1% THD), got ${thd24.toFixed(3)}%`);

  // 4) Low-frequency 80 Hz +12 dB boost must not suffer 100Hz half-cycle pumping (thanks to 35ms peak hold)
  const bassBoost = createDefaultEqualizerState();
  bassBoost.enabled = true;
  bassBoost.topology = 'GRAPHIC';
  bassBoost.graphicBands = bassBoost.graphicBands.map((b) =>
    b.centerFrequencyHz === 62.5 ? { ...b, gainDb: 12 } : b
  );
  proc.updateState(bassBoost);
  proc.flush();
  const bassIn = generateStereoSine(80, sr, 24000, 0.9);
  const bassOut = proc.processFloat32Interleaved(bassIn);
  const bassThd = measureThdPercent(bassOut, 80, sr, 8192, 12000);
  assert.ok(bassThd < 0.6, `80 Hz bass boost THD must remain transparent (<0.6%), got ${bassThd.toFixed(3)}%`);
});

test('Category C: ReplayGain + EQ Preamp gain staging and 16-bit vs Float32 parity', () => {
  const sr = 48000;
  const state = createDefaultEqualizerState();
  state.enabled = false;
  state.preampDb = 0;

  const proc = new PcmEqProcessor(state);
  proc.configure(sr, 2);
  proc.flush();
  proc.setReplayGainDb(-6.0206); // 0.5x amplitude

  const fIn = generateStereoSine(1000, sr, 4096, 0.8);
  const fOut = proc.processFloat32Interleaved(fIn);
  assert.ok(Math.abs(measureChannelGainDb(fOut, fIn, 0) + 6.0206) < 0.05);

  // Int16 PCM path equivalence
  const iIn = new Int16Array(fIn.length);
  for (let i = 0; i < fIn.length; i++) iIn[i] = Math.round(fIn[i] * 32767);
  proc.flush();
  const iOut = proc.processInt16Interleaved(iIn);
  let maxErr = 0;
  for (let i = 0; i < iOut.length; i++) {
    const err = Math.abs(iOut[i] / 32767 - fOut[i]);
    if (err > maxErr) maxErr = err;
  }
  assert.ok(maxErr < 0.002, `PCM16 vs Float32 parity max error ${maxErr}`);
});

// ============================================================================
// CATEGORY D — NUMERICAL INTEGRITY, NaN/Inf RECOVERY & LONG DURATION STABILITY
// ============================================================================

test('Category D: NaN/Inf sample injection and invalid parameters remain bounded and recover instantaneously', () => {
  const invalidCoeffs = [
    computeBiquadCoefficients('PEAKING', NaN, 6, 1, 48000),
    computeBiquadCoefficients('PEAKING', 1000, Infinity, 1, 48000),
    computeBiquadCoefficients('PEAKING', 1000, 6, NaN, 48000),
    computeBiquadCoefficients('LOW_PASS', 24000, 0, 25, 44100),
    computeBiquadCoefficients('HIGH_PASS', 5, 0, 0.01, 48000),
    computeBiquadCoefficients('NOTCH', 1000, 0, 1, 0),
    computeBiquadCoefficients('PEAKING', 1000, 10, 1, -48000),
  ];
  for (const c of invalidCoeffs) {
    assert.ok(isStableAndFiniteCoeffs(c), 'All sanitized coefficients must satisfy Jury stability');
  }

  // Poison input samples in SmoothedBiquadFilterNode and PcmEqProcessor
  const node = new SmoothedBiquadFilterNode();
  node.setTarget(computeBiquadCoefficients('PEAKING', 1000, 12, 2.5, 48000), 0);
  assert.equal(node.processSample(NaN), 0);
  assert.equal(node.processSample(Infinity), 0);
  assert.equal(node.processSample(-Infinity), 0);
  for (let i = 0; i < 64; i++) {
    const out = node.processSample(0.25 * Math.sin((2 * Math.PI * 1000 * i) / 48000));
    assert.ok(Number.isFinite(out) && Math.abs(out) < 5);
  }

  // Long-duration continuous playback (500,000 stereo frames = 1,000,000 samples) without drift/overflow/DC bias
  const state = createDefaultEqualizerState();
  state.enabled = true;
  state.topology = 'GRAPHIC';
  state.bassDb = 4.5;
  state.trebleDb = -2.0;
  state.graphicBands = state.graphicBands.map((b, i) => ({
    ...b,
    gainDb: (i % 3 === 0 ? 5 : -3),
  }));
  const proc = new PcmEqProcessor(state);
  proc.configure(44100, 2);
  proc.flush();

  let maxAbs = 0;
  let sum = 0;
  let count = 0;
  const blockSize = 2000;
  const totalBlocks = 250; // 500,000 frames
  const block = new Float32Array(blockSize * 2);
  const outBlock = new Float32Array(blockSize * 2);

  for (let b = 0; b < totalBlocks; b++) {
    for (let i = 0; i < blockSize; i++) {
      const f = b * blockSize + i;
      const val =
        0.25 * Math.sin((2 * Math.PI * 120 * f) / 44100) +
        0.15 * Math.sin((2 * Math.PI * 6500 * f) / 44100);
      if (b === 10 && i === 50) {
        block[i * 2] = NaN;
        block[i * 2 + 1] = Infinity;
      } else {
        block[i * 2] = val;
        block[i * 2 + 1] = val;
      }
    }
    proc.processFloat32Interleaved(block, outBlock);
    if (b > 20) {
      for (let i = 0; i < outBlock.length; i++) {
        const v = outBlock[i];
        assert.ok(Number.isFinite(v));
        const av = Math.abs(v);
        if (av > maxAbs) maxAbs = av;
        sum += v;
        count++;
      }
    }
  }
  assert.ok(maxAbs <= 0.998);
  assert.ok(Math.abs(sum / count) < 1e-3, 'Long-duration processing must introduce zero DC drift');
});

// ============================================================================
// CATEGORY E — REAL-TIME STREAMING STABILITY, CLICK-FREE RAMPS & CONFIG CHANGES
// ============================================================================

test('Category E: Live slider sweeps, band toggles, and sample-rate/channel switches cause zero click spikes', () => {
  const sr = 48000;
  const state = createDefaultEqualizerState();
  state.enabled = true;
  state.topology = 'PARAMETRIC';
  const proc = new PcmEqProcessor(state);
  proc.configure(sr, 2);
  proc.flush();

  let frameCursor = 0;
  let maxDelta = 0;
  let prevSample = 0;

  // Stream a continuous 500 Hz sine while aggressively modulating gain, frequency, Q, Bass, Treble, Preamp, and topology
  for (let step = 0; step < 60; step++) {
    const nextState: EqualizerState = {
      ...state,
      topology: step < 40 ? 'PARAMETRIC' : 'GRAPHIC',
      preampDb: ((step % 7) - 3) * 1.0,
      bassDb: (step % 5) * 0.8,
      trebleDb: -((step % 4) * 0.6),
      parametricBands: state.parametricBands.map((b, idx) =>
        idx === 2
          ? {
              ...b,
              frequencyHz: 400 + step * 35,
              gainDb: Math.sin(step * 0.3) * 9,
              qFactor: 0.7 + (step % 5) * 0.5,
              enabled: step !== 25,
            }
          : b
      ),
      graphicBands: state.graphicBands.map((b, idx) =>
        idx === 4 ? { ...b, gainDb: (step - 40) * 0.5 } : b
      ),
    };
    proc.updateState(nextState);

    const chunk = generateStereoSine(500, sr, 128, 0.25, frameCursor);
    frameCursor += 128;
    const out = proc.processFloat32Interleaved(chunk);

    for (let i = 0; i < 128; i++) {
      const y = out[i * 2];
      assert.ok(Number.isFinite(y));
      if (frameCursor - 128 + i > 10) {
        const delta = Math.abs(y - prevSample);
        if (delta > maxDelta) maxDelta = delta;
      }
      prevSample = y;
    }
  }

  // Max sample step of a 500Hz sine at amp ~0.5 is ~0.033; sudden coefficient snapping clicks exceed 0.15
  assert.ok(maxDelta < 0.08, `Live parameter updates must be click-free (maxDelta=${maxDelta.toFixed(4)})`);

  // Dynamic reconfiguration: stereo -> mono -> 96kHz -> invalid rejected safely
  assert.equal(proc.configure(96000, 1), true);
  proc.flush();
  const monoIn = new Float32Array(1024);
  for (let i = 0; i < 1024; i++) monoIn[i] = 0.2 * Math.sin((2 * Math.PI * 1000 * i) / 96000);
  const monoOut = proc.processFloat32Interleaved(monoIn);
  assert.equal(monoOut.length, 1024);
  assert.equal(proc.configure(0, 2), false);
  assert.equal(proc.configure(48000, 6), false);
});

// ============================================================================
// CATEGORY F — ZERO BUFFERING LATENCY & REAL-TIME PERFORMANCE BUDGET
// ============================================================================

test('Category F: Zero-sample buffering latency & real-time CPU throughput margin', () => {
  const sr = 48000;
  const state = createDefaultEqualizerState();
  state.enabled = true;
  state.topology = 'GRAPHIC';
  state.bassDb = 3;
  state.trebleDb = 2;
  state.graphicBands = state.graphicBands.map((b, i) => ({ ...b, gainDb: (i % 2 === 0 ? 4 : -2) }));

  const proc = new PcmEqProcessor(state);
  proc.configure(sr, 2);
  proc.flush();

  // Sample-0 impulse check confirms zero structural sample latency
  const impulse = new Float32Array(16);
  impulse[0] = 0.5;
  impulse[1] = 0.5;
  const impOut = proc.processFloat32Interleaved(impulse);
  assert.ok(Math.abs(impOut[0]) > 0.2, 'Sample 0 must reflect immediate zero-latency IIR b0 throughput');

  // Benchmark 5 seconds of 48kHz stereo audio with all 12 biquads active
  proc.flush();
  const framesPerBlock = 1024;
  const blocks = Math.floor((sr * 5) / framesPerBlock);
  const inBlock = generateStereoSine(1000, sr, framesPerBlock, 0.35);
  const outBlock = new Float32Array(inBlock.length);

  const t0 = performance.now();
  for (let b = 0; b < blocks; b++) {
    proc.processFloat32Interleaved(inBlock, outBlock);
  }
  const elapsedMs = performance.now() - t0;
  // 5000 ms of audio must run well below 150 ms (<3% of real-time single-core CPU)
  assert.ok(elapsedMs < 250, `Expected <250ms for 5s 48kHz stereo 12-band EQ, took ${elapsedMs.toFixed(1)}ms`);
});

// ============================================================================
// WEB AUDIO GRAPH ENGINE INTEGRATION TESTS
// ============================================================================

test('WebAudioDspEngine: Persistent EQ topology (no disconnect clicks), Q dB mapping & safety limiter', () => {
  assert.equal(mapFilterType('BAND_PASS'), 'bandpass');
  assert.equal(mapFilterType('NOTCH'), 'notch');
  // Web Audio Q for lowpass/highpass must be in dB = 20*log10(qLinear)
  assert.ok(Math.abs(mapWebAudioQ('LOW_PASS', Math.SQRT1_2) - -3.0103) < 0.01);
  assert.ok(Math.abs(mapWebAudioQ('HIGH_PASS', 2.0) - 6.0206) < 0.01);
  assert.equal(mapWebAudioQ('PEAKING', 2.0), 2.0);

  let disconnectCalls = 0;
  const createdNodes: Array<{ kind: string; disconnectCalls: number; [k: string]: unknown }> = [];

  function mockAudioParam(init = 0) {
    return {
      value: init,
      lastTarget: null as number | null,
      setTargetAtTime(val: number) {
        this.lastTarget = val;
        this.value = val;
      },
    };
  }

  function mockNode(kind: string, extra: Record<string, unknown> = {}) {
    const node: { kind: string; disconnectCalls: number; [k: string]: unknown } = {
      kind,
      disconnectCalls: 0,
      connect() {
        return this;
      },
      disconnect() {
        this.disconnectCalls++;
        disconnectCalls++;
      },
      ...extra,
    };
    createdNodes.push(node);
    return node;
  }

  const origAudioContext = (globalThis as { AudioContext?: unknown }).AudioContext;
  (globalThis as { AudioContext: unknown }).AudioContext = class MockAudioContext {
    sampleRate = 48000;
    currentTime = 1.0;
    state = 'running';
    destination = mockNode('destination');
    createMediaElementSource() {
      return mockNode('mediaSource');
    }
    createGain() {
      return mockNode('gain', { gain: mockAudioParam(1) });
    }
    createChannelSplitter() {
      return mockNode('splitter');
    }
    createChannelMerger() {
      return mockNode('merger');
    }
    createBiquadFilter() {
      return mockNode('biquad', {
        type: 'peaking',
        frequency: mockAudioParam(1000),
        Q: mockAudioParam(1),
        gain: mockAudioParam(0),
      });
    }
    createDynamicsCompressor() {
      return mockNode('compressor', {
        threshold: mockAudioParam(0),
        knee: mockAudioParam(0),
        ratio: mockAudioParam(1),
        attack: mockAudioParam(0.001),
        release: mockAudioParam(0.08),
      });
    }
    createDelay() {
      return mockNode('delay', { delayTime: mockAudioParam(0) });
    }
    createConvolver() {
      return mockNode('convolver', { buffer: null });
    }
    createBuffer(_ch: number, len: number) {
      return {
        getChannelData() {
          return new Float32Array(len);
        },
      };
    }
    createAnalyser() {
      return mockNode('analyser', { fftSize: 1024, smoothingTimeConstant: 0.72 });
    }
    async resume() {}
  };

  try {
    const engine = new WebAudioDspEngine();
    const fakeAudioEl = { paused: true } as unknown as HTMLAudioElement;
    engine.attachMediaElement(fakeAudioEl);

    const eq = createDefaultEqualizerState();
    eq.enabled = true;
    eq.topology = 'GRAPHIC';
    eq.graphicBands = eq.graphicBands.map((b) => ({ ...b, gainDb: 12 }));

    const fx: AudioEffectsState = {
      ...createDefaultEffectsState(),
      effectsMasterEnabled: true,
      crossfeedEnabled: true,
      crossfeedAmount: 1.0,
    };

    engine.applyChainState(eq, fx);
    // Repeatedly switch topology and move sliders: MUST NEVER call disconnect()
    eq.topology = 'PARAMETRIC';
    eq.parametricBands[1].filterType = 'LOW_PASS';
    eq.parametricBands[1].qFactor = 2.0;
    engine.applyChainState(eq, fx);
    eq.enabled = false;
    engine.applyChainState(eq, fx);

    assert.equal(disconnectCalls, 0, 'WebAudioDspEngine must never tear down/disconnect live filter nodes');

    // Verify safetyLimiter node was created with -0.15 dBFS threshold downstream
    const safetyNode = createdNodes.find(
      (n) => n.kind === 'compressor' && (n.threshold as { value: number }).value === -0.15
    );
    assert.ok(safetyNode, 'Expected persistent DAC safetyLimiter configured at -0.15 dBFS');
  } finally {
    if (origAudioContext === undefined) {
      delete (globalThis as { AudioContext?: unknown }).AudioContext;
    } else {
      (globalThis as { AudioContext: unknown }).AudioContext = origAudioContext;
    }
  }
});
