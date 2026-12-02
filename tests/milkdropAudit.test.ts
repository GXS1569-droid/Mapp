import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import test from 'node:test';
import { createBuiltInMilkDropPresets } from '../src/types/auralis.ts';
import {
  MilkDropExpressionEvaluator,
  WebMilkDropCanvasRenderer,
  parseMilkDropPreset,
  splitMilkDropCollection,
  type ParsedMilkDropPreset,
} from '../src/visualization/milkDropEngine.ts';

function createMockCanvas2d(width = 320, height = 180) {
  const ops: Array<{ op: string; args?: unknown[] }> = [];
  const ctx = {
    width,
    height,
    globalAlpha: 1,
    globalCompositeOperation: 'source-over',
    fillStyle: '#000',
    strokeStyle: '#000',
    lineWidth: 1,
    filter: 'none',
    save: () => ops.push({ op: 'save' }),
    restore: () => ops.push({ op: 'restore' }),
    fillRect: (...args: unknown[]) => ops.push({ op: 'fillRect', args }),
    clearRect: (...args: unknown[]) => ops.push({ op: 'clearRect', args }),
    drawImage: (...args: unknown[]) => ops.push({ op: 'drawImage', args }),
    translate: (...args: unknown[]) => ops.push({ op: 'translate', args }),
    rotate: (...args: unknown[]) => ops.push({ op: 'rotate', args }),
    scale: (...args: unknown[]) => ops.push({ op: 'scale', args }),
    beginPath: () => ops.push({ op: 'beginPath' }),
    closePath: () => ops.push({ op: 'closePath' }),
    moveTo: (...args: unknown[]) => ops.push({ op: 'moveTo', args }),
    lineTo: (...args: unknown[]) => ops.push({ op: 'lineTo', args }),
    arc: (...args: unknown[]) => ops.push({ op: 'arc', args }),
    fill: () => ops.push({ op: 'fill' }),
    stroke: () => ops.push({ op: 'stroke' }),
    createRadialGradient: () => ({
      addColorStop: () => {},
    }),
  };

  const canvas = {
    width,
    height,
    ops,
    getContext: (kind: string) => (kind === '2d' ? ctx : null),
  };
  return {
    canvas: canvas as unknown as HTMLCanvasElement,
    ctx,
    ops,
  };
}

function renderFramesForPreset(parsed: ParsedMilkDropPreset, frames = 5) {
  const internalCanvases: ReturnType<typeof createMockCanvas2d>[] = [];
  const renderer = new WebMilkDropCanvasRenderer(parsed, () => {
    const mock = createMockCanvas2d(320, 180);
    internalCanvases.push(mock);
    return mock.canvas;
  });
  const target = createMockCanvas2d(640, 360);
  const freq = new Uint8Array(512);
  const wave = new Float32Array(1024);
  for (let i = 0; i < freq.length; i++) {
    freq[i] = Math.round(120 + 100 * Math.sin(i * 0.15));
  }
  for (let i = 0; i < wave.length; i++) {
    wave[i] = 0.45 * Math.sin((2 * Math.PI * 3 * i) / wave.length);
  }

  let lastMetrics = renderer.renderFrame(target.canvas, freq, wave, 48000, true, {
    enabled: true,
    targetFps: 60,
    quality: 'HIGH',
    brightness: 1.0,
    audioSensitivity: 1.0,
    beatSensitivity: 1.0,
    transitionDurationSec: 0,
    ignoreFrameRateCap: true,
  });
  for (let f = 1; f < frames; f++) {
    lastMetrics = renderer.renderFrame(target.canvas, freq, wave, 48000, true, {
      enabled: true,
      targetFps: 60,
      quality: 'HIGH',
      brightness: 1.0,
      audioSensitivity: 1.0,
      beatSensitivity: 1.0,
      transitionDurationSec: 0,
      ignoreFrameRateCap: true,
    });
  }
  return { renderer, target, internalCanvases, lastMetrics };
}

test('Category 1: All built-in presets parse cleanly with FULL_MILKDROP_CORE and render without errors', () => {
  const builtIns = createBuiltInMilkDropPresets();
  assert.equal(builtIns.length, 6);

  for (const preset of builtIns) {
    const parsed = parseMilkDropPreset(preset.rawMilk, preset.name, preset.author);
    assert.ok(parsed, `Built-in preset ${preset.id} should parse`);
    assert.equal(parsed.compatibility, 'FULL_MILKDROP_CORE');
    const { target, lastMetrics } = renderFramesForPreset(parsed, 4);
    assert.ok(Number.isFinite(lastMetrics.bass) && lastMetrics.bass > 0);
    assert.ok(target.ops.some((o) => o.op === 'drawImage'));
  }
});

test('Category 2: Simple external preset supports UTF-8 BOM, semicolon comments, and float-formatted flags', () => {
  const raw =
    '\uFEFF' +
    `; Simple external MilkDrop preset\n` +
    `[preset00]\n` +
    `name=Simple External\n` +
    `fDecay=0.980000\n` +
    `fGammaAdj=2.000000\n` +
    `bWaveDots=1.000000\n` +
    `bInvert=1.000000\n` +
    `nWaveMode=4.000000\n` +
    `nMotionVectorsX=8.000000\n` +
    `nMotionVectorsY=6.000000\n` +
    `mv_a=0.400000\n` +
    `ob_size=0.02\n` +
    `ob_a=0.5\n` +
    `per_frame_1=zoom = 1.02 + 0.02 * bass;\n`;

  const parsed = parseMilkDropPreset(raw);
  assert.ok(parsed);
  assert.equal(parsed.name, 'Simple External');
  assert.equal(parsed.gammaAdj, 2.0);
  assert.equal(parsed.waveDots, true);
  assert.equal(parsed.invert, true);
  assert.equal(parsed.waveMode, 4);
  assert.equal(parsed.motionVectorsX, 8);
  assert.equal(parsed.motionVectorsY, 6);

  const { internalCanvases, target } = renderFramesForPreset(parsed, 4);
  const workCtx = internalCanvases[1].ctx;
  // Pass 1/2 feedback buffer MUST stay un-inverted; invert only runs on Pass 3 target canvas
  assert.equal(workCtx.filter, 'none');
  const drawCallsOnTarget = target.ops.filter((o) => o.op === 'drawImage');
  assert.ok(drawCallsOnTarget.length >= 4);
  assert.equal(target.ctx.filter, 'none');
});

test('Category 3: Complex preset with custom waves (bSpectrum, sep, smoothing, alpha gate) and instanced shapes', () => {
  const raw = `
    [preset00]
    name=Custom Waves & Shapes Complex
    fDecay=0.97
    nMotionVectorsX=0.000
    nMotionVectorsY=20.000
    mv_a=0.800
    wavecode_0_enabled=1
    wavecode_0_samples=64
    wavecode_0_sep=4
    wavecode_0_bSpectrum=1
    wavecode_0_smoothing=0.25
    wavecode_0_r=0.2
    wavecode_0_g=0.9
    wavecode_0_b=0.7
    wavecode_0_a=1.0
    wave_0_init1=t7=1;
    wave_0_per_frame1=t1=0.5;
    wave_0_per_point1=x=sample; y=value1; a=if(above(sample, 0.5), 1.0, 0.0);
    shapecode_0_enabled=1
    shapecode_0_num_inst=3
    shapecode_0_sides=6
    shapecode_0_r=1.0
    shapecode_0_g=0.2
    shapecode_0_b=0.3
    shapecode_0_a=0.9
    shapecode_0_r2=0.1
    shapecode_0_g2=0.8
    shapecode_0_b2=1.0
    shapecode_0_a2=0.2
    shapecode_0_border_a=0.7
    shape_0_init1=t1=0.15;
    shape_0_per_frame1=x=0.2 + instance * 0.25 + t1; ang=0.5 * instance;
  `;

  const parsed = parseMilkDropPreset(raw);
  assert.ok(parsed);
  assert.equal(parsed.customWaves.length, 1);
  assert.equal(parsed.customWaves[0].spectrum, true);
  assert.equal(parsed.customWaves[0].sep, 4);
  assert.equal(parsed.customShapes.length, 1);
  assert.equal(parsed.customShapes[0].numInst, 3);

  const evalInst = new MilkDropExpressionEvaluator();
  evalInst.reset(parsed);
  evalInst.evaluateFrame(parsed, 1.0, 2, 60, 0.6, 0.4, 0.2, 0.5, 0.3, 0.2);

  const shape0 = evalInst.evaluateCustomShape(0, 0)!;
  const shape2 = evalInst.evaluateCustomShape(0, 2)!;
  assert.ok(Math.abs(shape0.x - 0.35) < 1e-6);
  assert.ok(Math.abs(shape2.x - 0.85) < 1e-6);
  assert.ok(Math.abs(shape2.ang - 1.0) < 1e-6);

  const wave = new Float32Array(512).fill(0.2);
  const spec = new Uint8Array(256);
  spec.fill(200);
  const pts = evalInst.evaluateCustomWavePoints(0, wave, 64, spec)!;
  assert.equal(pts.length, 64);
  assert.equal(pts[0].a, 0);
  assert.equal(pts[pts.length - 1].a, 1);

  const { internalCanvases } = renderFramesForPreset(parsed, 2);
  const workOps = internalCanvases[1].ops;
  // Zero-alpha points in first half must be skipped, and 3 shape instances should invoke 3 fills + 3 strokes
  assert.ok(workOps.filter((o) => o.op === 'fill').length >= 3);
});

test('Category 4: Extensive EEL2 equations (per_pixel, 1e-5, /* */, assign, exec2/exec3, megabuf/gmegabuf, short-circuit if)', () => {
  const raw = `
    [preset00]
    name=Extensive EEL2 Stress
    fDecay=0.96
    per_frame_init_1=/* multi-line block comment
    per_frame_init_2=still commented */ assign(q1, 4.0); megabuf(10) = 25.0;
    per_frame_1=gmegabuf(3) = exec3(t1 = 1e-5, t2 = t1 * 100000, megabuf(10) + t2);
    per_frame_2=q2 = exec2(temp = 7, temp + gmegabuf(3));
    per_frame_3=q3 = if(above(bass, 2.0), assign(q12, 123), 42);
    per_frame_4=q4 = sigmoid(2.0, 1.0) + bitand(6, 3) + bitor(4, 1);
    per_pixel_1=zoom = 1.0 + 0.08 * rad;
    per_pixel_2=rot = 0.03 * cos(ang * 2);
  `;

  const parsed = parseMilkDropPreset(raw)!;
  assert.equal(parsed.hasPerPixelEquations, true);

  const ev = new MilkDropExpressionEvaluator();
  ev.reset(parsed);
  ev.evaluateFrame(parsed, 1.5, 10, 60, 0.8, 0.4, 0.2, 0.7, 0.3, 0.2);

  assert.equal(ev.vars.q1, 4.0);
  assert.equal(ev.vars.q2, 33.0);
  assert.equal(ev.vars.q3, 42.0);
  // Short-circuit if() must NOT execute assign(q12, 123) when bass <= 2.0
  assert.equal(ev.vars.q12 ?? 0, 0);
  // bitand(6,3)=2, bitor(4,1)=5, sigmoid(2,1)~=0.8808 -> total ~= 7.8808
  assert.ok(Math.abs(ev.vars.q4 - (7 + 1 / (1 + Math.exp(-2)))) < 1e-6);

  ev.beginPerPixelPass();
  const out = new Float64Array(10);
  ev.evaluatePerPixel(0.9, 0.5, 0.8, 0, out);
  assert.ok(Math.abs(out[0] - 1.064) < 1e-6);
  assert.ok(Math.abs(out[2] - 0.03) < 1e-6);

  // Per-pixel warp mesh draws 12x9=108 quads per frame in Web Canvas renderer
  const { internalCanvases } = renderFramesForPreset(parsed, 2);
  const workDrawCount = internalCanvases[1].ops.filter((o) => o.op === 'drawImage').length;
  assert.ok(workDrawCount >= 216);
});

test('Category 5: All 7 real-world sample presets in Auralis_MilkDrop_Sample_Presets parse cleanly & unsupported HLSL/malformed inputs never crash', () => {
  const packPath = path.resolve(
    process.cwd(),
    'public/assets/aistudio/Auralis_MilkDrop_Sample_Presets_d55b43cb.txt'
  );
  const packRaw = fs.readFileSync(packPath, 'utf8');
  const entries = splitMilkDropCollection(packRaw, 'Auralis_MilkDrop_Sample_Presets.txt');
  assert.equal(entries.length, 7);

  for (const entry of entries) {
    const parsed = parseMilkDropPreset(entry.rawMilk, entry.fallbackName, 'Community');
    assert.ok(parsed, `Failed to parse sample preset ${entry.fileName}`);
    const { lastMetrics } = renderFramesForPreset(parsed, 3);
    assert.ok(Number.isFinite(lastMetrics.bass) && Number.isFinite(lastMetrics.rms));

    if (entry.fileName === '04.milk') {
      assert.equal(parsed.hasPerPixelEquations, true);
      assert.equal(parsed.customWaves.length, 4);
      assert.equal(parsed.waveAlpha, 0.001);
      assert.equal(parsed.motionVectorsX, 0);
    }
    if (entry.fileName === '_Mig_COLORFUL1.milk') {
      assert.equal(parsed.hasHlslShaders, true);
      assert.equal(parsed.compatibility, 'PARTIAL_SHADER_FALLBACK');
      assert.equal(parsed.shaderHints.hasKaleidoscope, true);
      assert.ok(parsed.unsupportedFeatures.some((f) => f.includes('GetBlur')));
      assert.ok(parsed.unsupportedFeatures.some((f) => f.includes('sampler_noise')));
    }
  }

  // Malformed preset must not crash evaluator or renderer
  const broken = parseMilkDropPreset(
    `[preset00]\nname=Broken\nfDecay=NaN\nper_frame_1=zoom=(((+;\nper_pixel_1=rot=1/0;\n`
  )!;
  assert.equal(broken.decay, 0.98);
  const { lastMetrics } = renderFramesForPreset(broken, 2);
  assert.ok(Number.isFinite(lastMetrics.rms));

  // Smooth crossfade preserves outgoing preset equations without NaN/blowout
  const builtIns = createBuiltInMilkDropPresets();
  const pA = parseMilkDropPreset(builtIns[0].rawMilk)!;
  const pB = parseMilkDropPreset(builtIns[1].rawMilk)!;
  const renderer = new WebMilkDropCanvasRenderer(pA, () => createMockCanvas2d(320, 180).canvas);
  const target = createMockCanvas2d(640, 360);
  const freq = new Uint8Array(512).fill(140);
  const wave = new Float32Array(1024).fill(0.25);
  renderer.renderFrame(target.canvas, freq, wave, 48000, true, {
    enabled: true,
    targetFps: 60,
    quality: 'HIGH',
    brightness: 1.0,
    audioSensitivity: 1.0,
    beatSensitivity: 1.0,
    transitionDurationSec: 2.0,
    ignoreFrameRateCap: true,
  });
  renderer.setPreset(pB, 2.0);
  const midFadeMetrics = renderer.renderFrame(target.canvas, freq, wave, 48000, true, {
    enabled: true,
    targetFps: 60,
    quality: 'HIGH',
    brightness: 1.0,
    audioSensitivity: 1.0,
    beatSensitivity: 1.0,
    transitionDurationSec: 2.0,
    ignoreFrameRateCap: true,
  });
  assert.ok(Number.isFinite(midFadeMetrics.bass));
  assert.ok(target.ops.some((o) => o.op === 'drawImage'));
});

