import {
  MilkDropCompatibilityStatus,
  VISUALIZER_QUALITY_SCALES,
  VisualizerQuality,
} from '../types/auralis';

export interface ExtractedMilkDropEntry {
  fileName: string;
  fallbackName: string;
  rawMilk: string;
  fromContainer: boolean;
}

export interface MilkDropShaderCompositeHints {
  hasMirrorX: boolean;
  hasEdgeGlow: boolean;
  edgeGain: number;
  hasKaleidoscope: boolean;
  kaleidoscopeFins: number;
  desaturateAmount: number;
  outputMultiplier: number;
  outputBias: number;
  swizzleBgr: boolean;
}

export interface ParsedCustomWave {
  index: number;
  enabled: boolean;
  samples: number;
  sep: number;
  spectrum: boolean;
  useDots: boolean;
  drawThick: boolean;
  additive: boolean;
  scaling: number;
  smoothing: number;
  r: number;
  g: number;
  b: number;
  a: number;
  initEquations: string[];
  perFrameEquations: string[];
  perPointEquations: string[];
}

export interface ParsedCustomShape {
  index: number;
  enabled: boolean;
  sides: number;
  additive: boolean;
  thickOutline: boolean;
  textured: boolean;
  numInst: number;
  radius: number;
  ang: number;
  x: number;
  y: number;
  r: number;
  g: number;
  b: number;
  a: number;
  r2: number;
  g2: number;
  b2: number;
  a2: number;
  borderR: number;
  borderG: number;
  borderB: number;
  borderA: number;
  initEquations: string[];
  perFrameEquations: string[];
}

export interface ParsedMilkDropPreset {
  name: string;
  author: string;
  decay: number;
  gammaAdj: number;
  waveAlpha: number;
  waveScale: number;
  waveMode: number;
  waveDots: boolean;
  waveThick: boolean;
  additiveWaves: boolean;
  modWaveAlphaByVolume: boolean;
  modWaveAlphaStart: number;
  modWaveAlphaEnd: number;
  maximizeWaveColor: boolean;
  waveParam: number;
  waveSmoothing: number;
  waveR: number;
  waveG: number;
  waveB: number;
  waveX: number;
  waveY: number;
  warpAnimSpeed: number;
  warpScale: number;
  zoomExp: number;
  zoom: number;
  rot: number;
  cx: number;
  cy: number;
  dx: number;
  dy: number;
  warp: number;
  sx: number;
  sy: number;
  texWrap: boolean;
  darkenCenter: boolean;
  brighten: boolean;
  darken: boolean;
  invert: boolean;
  solarize: boolean;
  videoEchoAlpha: number;
  videoEchoZoom: number;
  videoEchoOrientation: number;
  motionVectorsX: number;
  motionVectorsY: number;
  mvDx: number;
  mvDy: number;
  mvL: number;
  mvR: number;
  mvG: number;
  mvB: number;
  motionVectorsAlpha: number;
  obSize: number;
  obR: number;
  obG: number;
  obB: number;
  outerBorderAlpha: number;
  ibSize: number;
  ibR: number;
  ibG: number;
  ibB: number;
  innerBorderAlpha: number;
  initEquations: string[];
  perFrameEquations: string[];
  perPixelEquations: string[];
  warpShaderLines: string[];
  compShaderLines: string[];
  customWaves: ParsedCustomWave[];
  customShapes: ParsedCustomShape[];
  hasHlslShaders: boolean;
  hasPerPixelEquations: boolean;
  shaderHints: MilkDropShaderCompositeHints;
  missingTextureRefs: string[];
  supportedFeatures: string[];
  partialFeatures: string[];
  unsupportedFeatures: string[];
  compatibility: MilkDropCompatibilityStatus;
  compatibilityNote: string;
}

function clamp(v: number, min: number, max: number): number {
  if (!Number.isFinite(v)) return min;
  return Math.min(Math.max(v, min), max);
}

function finiteOr(v: number, def: number): number {
  return Number.isFinite(v) ? v : def;
}

function numOr(raw: string | undefined, def: number): number {
  if (raw === undefined) return def;
  const parsed = Number.parseFloat(raw.trim());
  return Number.isFinite(parsed) ? parsed : def;
}

function boolOr(raw: string | undefined, def = false): boolean {
  if (raw === undefined) return def;
  const trimmed = raw.trim().toLowerCase();
  if (trimmed === 'true') return true;
  if (trimmed === 'false') return false;
  const parsed = Number.parseFloat(trimmed);
  return Number.isFinite(parsed) ? Math.abs(parsed) >= 0.5 : def;
}

/**
 * Splits a multi-preset `.txt` container (delimited by
 * `===== BEGIN PRESET: <filename> =====` / `===== END PRESET: <filename> =====`)
 * into independent preset definitions while preserving each preset's original
 * parameters, equations, comments, and shader sections byte-for-byte.
 * Single `.milk` files without container markers are returned as a single entry.
 */
export function splitMilkDropCollection(
  rawContent: string,
  sourceFileName = 'preset.milk'
): ExtractedMilkDropEntry[] {
  const normalized = rawContent.replace(/^\uFEFF/, '');
  if (!normalized || !normalized.trim()) return [];

  const beginRegex = /^=+\s*BEGIN\s+PRESET:\s*(.+?)\s*=+$/i;
  const endRegex = /^=+\s*END\s+PRESET:\s*(.+?)\s*=+$/i;

  const lines = normalized.split(/\r?\n/);
  const extracted: ExtractedMilkDropEntry[] = [];
  let currentFileName: string | null = null;
  let buffer: string[] = [];
  let sawMarker = false;

  for (const line of lines) {
    const trimmed = line.trim();
    const beginMatch = trimmed.match(beginRegex);
    if (beginMatch) {
      sawMarker = true;
      if (currentFileName !== null && buffer.some((l) => l.trim().length > 0)) {
        const body = buffer.join('\n').trim();
        extracted.push({
          fileName: currentFileName,
          fallbackName: currentFileName.replace(/\.milk$/i, '') || 'Imported Preset',
          rawMilk: body,
          fromContainer: true,
        });
      }
      currentFileName = beginMatch[1].trim() || 'Imported.milk';
      buffer = [];
      continue;
    }

    const endMatch = trimmed.match(endRegex);
    if (endMatch && currentFileName !== null) {
      const body = buffer.join('\n').trim();
      if (body.length > 0) {
        extracted.push({
          fileName: currentFileName,
          fallbackName: currentFileName.replace(/\.milk$/i, '') || 'Imported Preset',
          rawMilk: body,
          fromContainer: true,
        });
      }
      currentFileName = null;
      buffer = [];
      continue;
    }

    if (currentFileName !== null) {
      buffer.push(line);
    }
  }

  if (currentFileName !== null && buffer.some((l) => l.trim().length > 0)) {
    const body = buffer.join('\n').trim();
    extracted.push({
      fileName: currentFileName,
      fallbackName: currentFileName.replace(/\.milk$/i, '') || 'Imported Preset',
      rawMilk: body,
      fromContainer: true,
    });
  }

  if (sawMarker) {
    return extracted;
  }

  return [
    {
      fileName: sourceFileName,
      fallbackName: sourceFileName.replace(/\.(milk|txt)$/i, '') || 'Imported Preset',
      rawMilk: normalized,
      fromContainer: false,
    },
  ];
}

export function parseMilkDropPreset(
  rawContent: string,
  fallbackName = 'Imported Preset',
  fallbackAuthor = 'Unknown'
): ParsedMilkDropPreset | null {
  const stripped = rawContent.replace(/^\uFEFF/, '');
  if (!stripped || !stripped.trim()) return null;

  const lines = stripped
    .split(/\r?\n/)
    .map((l) => l.trim())
    .filter((l) => l.length > 0 && !l.startsWith('//') && !l.startsWith('#') && !l.startsWith(';'));

  const hasHeader = lines.some(
    (l) =>
      /^\[preset/i.test(l) ||
      /^MILKDROP_PRESET_VERSION=/i.test(l) ||
      /^fDecay=/i.test(l) ||
      /^fGammaAdj=/i.test(l) ||
      /^zoom=/i.test(l) ||
      /^nWaveMode=/i.test(l) ||
      /^per_frame_/i.test(l) ||
      /^per_pixel_/i.test(l) ||
      /^wavecode_/i.test(l) ||
      /^shapecode_/i.test(l)
  );
  if (!hasHeader) return null;

  const scalars: Record<string, string> = {};
  const initEq: [number, string][] = [];
  const frameEq: [number, string][] = [];
  const pixelEq: [number, string][] = [];
  const warpLines: [number, string][] = [];
  const compLines: [number, string][] = [];

  const waveInitEq: [number, string][][] = [[], [], [], []];
  const waveFrameEq: [number, string][][] = [[], [], [], []];
  const wavePointEq: [number, string][][] = [[], [], [], []];
  const shapeInitEq: [number, string][][] = [[], [], [], []];
  const shapeFrameEq: [number, string][][] = [[], [], [], []];

  const textureRefs = new Set<string>();
  const shaderBuiltinRefs = new Set<string>();

  for (const line of lines) {
    if (line.startsWith('[')) continue;
    const eqIdx = line.indexOf('=');
    if (eqIdx <= 0) continue;

    const key = line.slice(0, eqIdx).trim();
    const value = line.slice(eqIdx + 1).trim();
    const lower = key.toLowerCase();

    const waveMatch = lower.match(/^wave_([0-3])_(init|per_frame|per_point)_?(\d+)$/);
    const shapeMatch = lower.match(/^shape_([0-3])_(init|per_frame)_?(\d+)$/);

    if (lower.startsWith('per_frame_init_')) {
      const idx = Number.parseInt(lower.slice('per_frame_init_'.length), 10);
      if (value) initEq.push([Number.isFinite(idx) ? idx : initEq.length, value]);
    } else if (lower.startsWith('per_frame_')) {
      const idx = Number.parseInt(lower.slice('per_frame_'.length), 10);
      if (value) frameEq.push([Number.isFinite(idx) ? idx : frameEq.length, value]);
    } else if (lower.startsWith('per_pixel_')) {
      const idx = Number.parseInt(lower.slice('per_pixel_'.length), 10);
      if (value) pixelEq.push([Number.isFinite(idx) ? idx : pixelEq.length, value]);
    } else if (lower.startsWith('warp_')) {
      const idx = Number.parseInt(lower.slice('warp_'.length), 10);
      if (value) warpLines.push([Number.isFinite(idx) ? idx : warpLines.length, value]);
      inspectShaderLine(value, textureRefs, shaderBuiltinRefs);
    } else if (lower.startsWith('comp_')) {
      const idx = Number.parseInt(lower.slice('comp_'.length), 10);
      if (value) compLines.push([Number.isFinite(idx) ? idx : compLines.length, value]);
      inspectShaderLine(value, textureRefs, shaderBuiltinRefs);
    } else if (waveMatch) {
      const wIdx = Number.parseInt(waveMatch[1], 10);
      const section = waveMatch[2];
      const lineNum = Number.parseInt(waveMatch[3], 10);
      if (value) {
        if (section === 'init') waveInitEq[wIdx].push([lineNum, value]);
        else if (section === 'per_frame') waveFrameEq[wIdx].push([lineNum, value]);
        else if (section === 'per_point') wavePointEq[wIdx].push([lineNum, value]);
      }
    } else if (shapeMatch) {
      const sIdx = Number.parseInt(shapeMatch[1], 10);
      const section = shapeMatch[2];
      const lineNum = Number.parseInt(shapeMatch[3], 10);
      if (value) {
        if (section === 'init') shapeInitEq[sIdx].push([lineNum, value]);
        else shapeFrameEq[sIdx].push([lineNum, value]);
      }
    } else {
      scalars[lower] = value;
    }
  }

  const sortEq = (arr: [number, string][]): string[] =>
    arr.sort((a, b) => a[0] - b[0]).map((e) => e[1]);

  const customWaves: ParsedCustomWave[] = [];
  const customShapes: ParsedCustomShape[] = [];
  for (let idx = 0; idx <= 3; idx++) {
    if (boolOr(scalars[`wavecode_${idx}_enabled`], false)) {
      customWaves.push({
        index: idx,
        enabled: true,
        samples: clamp(Math.round(numOr(scalars[`wavecode_${idx}_samples`], 512)), 2, 1024),
        sep: clamp(Math.round(numOr(scalars[`wavecode_${idx}_sep`], 0)), 0, 256),
        spectrum: boolOr(scalars[`wavecode_${idx}_bspectrum`], false),
        useDots: boolOr(scalars[`wavecode_${idx}_busedots`], false),
        drawThick: boolOr(scalars[`wavecode_${idx}_bdrawthick`], false),
        additive: boolOr(scalars[`wavecode_${idx}_badditive`], false),
        scaling: numOr(scalars[`wavecode_${idx}_scaling`], 1.0),
        smoothing: clamp(numOr(scalars[`wavecode_${idx}_smoothing`], 0.5), 0, 0.99),
        r: numOr(scalars[`wavecode_${idx}_r`], 1.0),
        g: numOr(scalars[`wavecode_${idx}_g`], 1.0),
        b: numOr(scalars[`wavecode_${idx}_b`], 1.0),
        a: numOr(scalars[`wavecode_${idx}_a`], 1.0),
        initEquations: sortEq(waveInitEq[idx]),
        perFrameEquations: sortEq(waveFrameEq[idx]),
        perPointEquations: sortEq(wavePointEq[idx]),
      });
    }
    if (boolOr(scalars[`shapecode_${idx}_enabled`], false)) {
      customShapes.push({
        index: idx,
        enabled: true,
        sides: clamp(Math.round(numOr(scalars[`shapecode_${idx}_sides`], 4)), 3, 100),
        additive: boolOr(scalars[`shapecode_${idx}_additive`], false),
        thickOutline: boolOr(scalars[`shapecode_${idx}_thickoutline`], false),
        textured: boolOr(scalars[`shapecode_${idx}_textured`], false),
        numInst: clamp(Math.round(numOr(scalars[`shapecode_${idx}_num_inst`], 1)), 1, 128),
        radius: numOr(scalars[`shapecode_${idx}_rad`], 0.1),
        ang: numOr(scalars[`shapecode_${idx}_ang`], 0),
        x: numOr(scalars[`shapecode_${idx}_x`], 0.5),
        y: numOr(scalars[`shapecode_${idx}_y`], 0.5),
        r: numOr(scalars[`shapecode_${idx}_r`], 1.0),
        g: numOr(scalars[`shapecode_${idx}_g`], 0.0),
        b: numOr(scalars[`shapecode_${idx}_b`], 0.0),
        a: numOr(scalars[`shapecode_${idx}_a`], 1.0),
        r2: numOr(scalars[`shapecode_${idx}_r2`], 0.0),
        g2: numOr(scalars[`shapecode_${idx}_g2`], 1.0),
        b2: numOr(scalars[`shapecode_${idx}_b2`], 0.0),
        a2: numOr(scalars[`shapecode_${idx}_a2`], 0.0),
        borderR: numOr(scalars[`shapecode_${idx}_border_r`], 1.0),
        borderG: numOr(scalars[`shapecode_${idx}_border_g`], 1.0),
        borderB: numOr(scalars[`shapecode_${idx}_border_b`], 1.0),
        borderA: numOr(scalars[`shapecode_${idx}_border_a`], 0.1),
        initEquations: sortEq(shapeInitEq[idx]),
        perFrameEquations: sortEq(shapeFrameEq[idx]),
      });
    }
  }

  const perFrameSorted = sortEq(frameEq);
  const perInitSorted = sortEq(initEq);
  const perPixelSorted = sortEq(pixelEq);
  const warpShaderSorted = sortEq(warpLines);
  const compShaderSorted = sortEq(compLines);

  const waveMode = clamp(Math.round(numOr(scalars.nwavemode, 0)), 0, 7);
  const waveDots = boolOr(scalars.bwavedots, false);
  const waveThick = boolOr(scalars.bwavethick, false);
  const additiveWaves = boolOr(scalars.badditivewaves, false);
  const modWaveAlphaByVolume = boolOr(scalars.bmodwavealphabyvolume, false);
  const maximizeWaveColor = boolOr(scalars.bmaximizewavecolor, false);
  const texWrap = boolOr(scalars.btexwrap, true);
  const darkenCenter = boolOr(scalars.bdarkencenter, false);
  const brighten = boolOr(scalars.bbrighten, false);
  const darken = boolOr(scalars.bdarken, false);
  const invert = boolOr(scalars.binvert, false);
  const solarize = boolOr(scalars.bsolarize, false);

  const videoEchoAlpha = numOr(scalars.fvideoechoalpha, 0);
  const videoEchoZoom = numOr(scalars.fvideoechozoom, 1.0);
  const videoEchoOrientation = clamp(Math.round(numOr(scalars.nvideoechoorientation, 0)), 0, 3);

  const motionVectorsX = numOr(scalars.nmotionvectorsx, 12);
  const motionVectorsY = numOr(scalars.nmotionvectorsy, 9);
  const mvDx = numOr(scalars.mv_dx, 0);
  const mvDy = numOr(scalars.mv_dy, 0);
  const mvL = numOr(scalars.mv_l, 0.9);
  const mvR = numOr(scalars.mv_r, 1);
  const mvG = numOr(scalars.mv_g, 1);
  const mvB = numOr(scalars.mv_b, 1);
  const motionVectorsAlpha = numOr(scalars.mv_a, 0);

  const obSize = numOr(scalars.ob_size, 0.01);
  const obR = numOr(scalars.ob_r, 0);
  const obG = numOr(scalars.ob_g, 0);
  const obB = numOr(scalars.ob_b, 0);
  const outerBorderAlpha = numOr(scalars.ob_a, 0);

  const ibSize = numOr(scalars.ib_size, 0.01);
  const ibR = numOr(scalars.ib_r, 0.25);
  const ibG = numOr(scalars.ib_g, 0.25);
  const ibB = numOr(scalars.ib_b, 0.25);
  const innerBorderAlpha = numOr(scalars.ib_a, 0);

  const usesMotionVectors =
    motionVectorsAlpha > 0.001 || perFrameSorted.some((l) => /\bmv_a\s*=/.test(l.toLowerCase()));
  const hasTexturedShapes = customShapes.some((s) => s.textured);
  const hasCustomWaveEq = customWaves.some(
    (w) => w.initEquations.length + w.perFrameEquations.length + w.perPointEquations.length > 0
  );
  const hasCustomShapeEq = customShapes.some(
    (s) => s.initEquations.length + s.perFrameEquations.length > 0
  );
  const hasHlslShaders = warpShaderSorted.length > 0 || compShaderSorted.length > 0;
  const shaderHints = extractShaderHints(warpShaderSorted, compShaderSorted);

  const supportedFeatures: string[] = ['Core warp/zoom/rot/decay feedback & single-pass color grading'];
  if (perFrameSorted.length > 0 || perInitSorted.length > 0) {
    supportedFeatures.push(
      `Per-frame EEL equations (${perFrameSorted.length} frame, ${perInitSorted.length} init)`
    );
  }
  if (perPixelSorted.length > 0) {
    supportedFeatures.push(`Per-pixel EEL equations (${perPixelSorted.length} lines) on deformed warp mesh`);
  }
  supportedFeatures.push(
    `Main waveform (mode ${waveMode}${waveDots ? ', dots' : ''}${waveThick ? ', thick' : ''}${
      additiveWaves ? ', additive' : ''
    })`
  );
  if (customWaves.length > 0) {
    supportedFeatures.push(
      `Custom waves (${customWaves.length} active${hasCustomWaveEq ? ' with init/per-frame/per-point EEL' : ''})`
    );
  }
  if (customShapes.length > 0) {
    supportedFeatures.push(
      `Custom shapes (${customShapes.length} active${hasCustomShapeEq ? ' with init/per-frame EEL' : ''})`
    );
  }
  if (videoEchoAlpha > 0.001) {
    supportedFeatures.push(
      `Video echo overlay (alpha=${videoEchoAlpha.toFixed(2)}, orientation=${videoEchoOrientation})`
    );
  }
  if (usesMotionVectors) {
    supportedFeatures.push('Motion vectors overlay');
  }
  if (outerBorderAlpha > 0.001 || innerBorderAlpha > 0.001) {
    supportedFeatures.push('Outer/inner preset borders');
  }
  if (brighten || darken || invert || solarize) {
    const modes: string[] = [];
    if (brighten) modes.push('brighten');
    if (darken) modes.push('darken');
    if (invert) modes.push('invert');
    if (solarize) modes.push('solarize');
    supportedFeatures.push(`Post-process color modes (${modes.join(', ')})`);
  }

  const partialFeatures: string[] = [];
  if (warpShaderSorted.length > 0) {
    partialFeatures.push(
      `HLSL warp_ PS2 shader (${warpShaderSorted.length} lines) -> Canvas/GLSL feedback warp approximation`
    );
  }
  if (compShaderSorted.length > 0) {
    partialFeatures.push(
      `HLSL comp_ PS2 shader (${compShaderSorted.length} lines) -> composite shader fallback`
    );
  }
  if (hasTexturedShapes) {
    partialFeatures.push('Textured custom shapes (shapecode_textured=1) -> untextured gradient fill/outline fallback');
  }

  const unsupportedFeatures: string[] = [];
  if (shaderBuiltinRefs.has('GetBlur')) {
    unsupportedFeatures.push('Full multi-pass HLSL blur pyramid (GetBlur1/GetBlur2/GetBlur3)');
  }
  if (shaderBuiltinRefs.has('sampler_noise')) {
    unsupportedFeatures.push('HLSL noise samplers (sampler_noise_lq/mq/hq) omitted in fallback');
  }
  if (textureRefs.size > 0) {
    unsupportedFeatures.push(`External preset textures (${Array.from(textureRefs).join(', ')})`);
  }

  const notes: string[] = [...partialFeatures, ...unsupportedFeatures];
  const compatibility: MilkDropCompatibilityStatus =
    notes.length > 0 ? 'PARTIAL_SHADER_FALLBACK' : 'FULL_MILKDROP_CORE';

  return {
    name: scalars.name?.trim() || fallbackName,
    author: scalars.author?.trim() || fallbackAuthor,
    decay: numOr(scalars.fdecay, 0.98),
    gammaAdj: numOr(scalars.fgammaadj, 1.0),
    waveAlpha: numOr(scalars.fwavealpha, 0.85),
    waveScale: numOr(scalars.fwavescale, 1.0),
    waveMode,
    waveDots,
    waveThick,
    additiveWaves,
    modWaveAlphaByVolume,
    modWaveAlphaStart: numOr(scalars.fmodwavealphastart, 0.75),
    modWaveAlphaEnd: numOr(scalars.fmodwavealpharend, 0.95),
    maximizeWaveColor,
    waveParam: numOr(scalars.fwaveparam, 0.0),
    waveSmoothing: numOr(scalars.fwavesmoothing, 0.75),
    waveR: numOr(scalars.wave_r, 0.34),
    waveG: numOr(scalars.wave_g, 0.8),
    waveB: numOr(scalars.wave_b, 0.95),
    waveX: numOr(scalars.wave_x, 0.5),
    waveY: numOr(scalars.wave_y, 0.5),
    warpAnimSpeed: numOr(scalars.fwarpanimspeed, 1.0),
    warpScale: numOr(scalars.fwarpscale, 1.33),
    zoomExp: numOr(scalars.fzoomexponent, 1.0),
    zoom: numOr(scalars.zoom, 1.01),
    rot: numOr(scalars.rot, 0.0),
    cx: numOr(scalars.cx, 0.5),
    cy: numOr(scalars.cy, 0.5),
    dx: numOr(scalars.dx, 0.0),
    dy: numOr(scalars.dy, 0.0),
    warp: numOr(scalars.warp, 0.01),
    sx: numOr(scalars.sx, 1.0),
    sy: numOr(scalars.sy, 1.0),
    texWrap,
    darkenCenter,
    brighten,
    darken,
    invert,
    solarize,
    videoEchoAlpha,
    videoEchoZoom,
    videoEchoOrientation,
    motionVectorsX,
    motionVectorsY,
    mvDx,
    mvDy,
    mvL,
    mvR,
    mvG,
    mvB,
    motionVectorsAlpha,
    obSize,
    obR,
    obG,
    obB,
    outerBorderAlpha,
    ibSize,
    ibR,
    ibG,
    ibB,
    innerBorderAlpha,
    initEquations: perInitSorted,
    perFrameEquations: perFrameSorted,
    perPixelEquations: perPixelSorted,
    warpShaderLines: warpShaderSorted,
    compShaderLines: compShaderSorted,
    customWaves,
    customShapes,
    hasHlslShaders,
    hasPerPixelEquations: perPixelSorted.length > 0,
    shaderHints,
    missingTextureRefs: Array.from(textureRefs),
    supportedFeatures,
    partialFeatures,
    unsupportedFeatures,
    compatibility,
    compatibilityNote:
      notes.length === 0
        ? 'Core .milk parameters, waveforms, shapes & equations'
        : notes.join(' · '),
  };
}

function extractShaderHints(
  warpLines: string[],
  compLines: string[]
): MilkDropShaderCompositeHints {
  const warpSrc = warpLines.map((l) => l.replace(/^`/, '').split('//')[0]).join('\n');
  const compSrc = compLines.map((l) => l.replace(/^`/, '').split('//')[0]).join('\n');
  const compLower = compSrc.toLowerCase();
  const warpLower = warpSrc.toLowerCase();

  const hasMirrorX = compLower.includes('1-uv.x') || compLower.includes('1.0-uv.x');
  const hasEdgeGlow = compLower.includes('abs(') && /GetBlur[123]\s*\(/i.test(compSrc);
  const edgeGain = hasEdgeGlow ? 2.2 : 1.0;
  const hasKaleidoscope =
    (compLower.includes('fins') || compLower.includes('ang2')) && compLower.includes('frac(');
  const kaleidoscopeFins = hasKaleidoscope ? 5 : 0;
  const swizzleBgr = compLower.includes('.zyx') || compLower.includes('.bgr');
  const desaturateAmount =
    warpLower.includes('lum(') && warpLower.includes('lerp(') ? 0.08 : 0.0;

  let outputMultiplier = 1.0;
  let outputBias = 0.0;
  if (compLower.includes('ret *= 1.333') || compLower.includes('ret*=1.333')) {
    outputMultiplier = 1.25;
  } else if (compLower.includes('ret = ret*2-0.3') || compLower.includes('ret*2-0.3')) {
    outputMultiplier = 1.35;
    outputBias = -0.1;
  }

  return {
    hasMirrorX,
    hasEdgeGlow,
    edgeGain,
    hasKaleidoscope,
    kaleidoscopeFins,
    desaturateAmount,
    outputMultiplier,
    outputBias,
    swizzleBgr,
  };
}

function inspectShaderLine(
  value: string,
  textureRefs: Set<string>,
  shaderBuiltinRefs: Set<string>
): void {
  if (/GetBlur[123]\s*\(/i.test(value)) {
    shaderBuiltinRefs.add('GetBlur');
  }
  const matches = value.matchAll(/sampler_([A-Za-z0-9_]+)/g);
  for (const match of matches) {
    const tex = match[1];
    if (tex.startsWith('noise_')) {
      shaderBuiltinRefs.add('sampler_noise');
    } else if (!['main', 'fc_main', 'pw_main', 'pc_main'].includes(tex)) {
      textureRefs.add(tex);
    }
  }
}

// ============================================================================
// Pre-compiled EEL2 Expression AST (scientific notation, /* */, assign, megabuf, per_pixel)
// ============================================================================

type ExprNode =
  | { kind: 'num'; v: number }
  | { kind: 'var'; name: string }
  | { kind: 'assign'; target: string; value: ExprNode }
  | { kind: 'mem_assign'; isGlobal: boolean; indexExpr: ExprNode; value: ExprNode }
  | { kind: 'unary'; op: '-' | '+' | '!'; right: ExprNode }
  | { kind: 'bin'; op: string; left: ExprNode; right: ExprNode }
  | { kind: 'call'; fn: string; args: ExprNode[] };

export type CompiledStatement = ExprNode;

class AstCompiler {
  private pos = 0;
  constructor(private readonly src: string) {}

  compile(): ExprNode {
    return this.parseAssignment();
  }

  private skipWs(): void {
    while (this.pos < this.src.length && /\s/.test(this.src[this.pos])) this.pos++;
  }

  private match(ch: string): boolean {
    this.skipWs();
    if (this.pos < this.src.length && this.src[this.pos] === ch) {
      this.pos++;
      return true;
    }
    return false;
  }

  private matchAssignEquals(): boolean {
    this.skipWs();
    if (this.pos < this.src.length && this.src[this.pos] === '=') {
      const next = this.pos + 1 < this.src.length ? this.src[this.pos + 1] : ' ';
      if (next !== '=') {
        this.pos++;
        return true;
      }
    }
    return false;
  }

  private matchTwo(two: string): boolean {
    this.skipWs();
    if (this.src.slice(this.pos, this.pos + 2) === two) {
      this.pos += 2;
      return true;
    }
    return false;
  }

  private parseAssignment(): ExprNode {
    const left = this.parseOr();
    if (
      (left.kind === 'var' ||
        (left.kind === 'call' && (left.fn === 'megabuf' || left.fn === 'gmegabuf'))) &&
      this.matchAssignEquals()
    ) {
      const value = this.parseAssignment();
      if (left.kind === 'var') {
        return { kind: 'assign', target: left.name, value };
      }
      return {
        kind: 'mem_assign',
        isGlobal: left.fn === 'gmegabuf',
        indexExpr: left.args[0] ?? { kind: 'num', v: 0 },
        value,
      };
    }
    return left;
  }

  private parseOr(): ExprNode {
    let left = this.parseAnd();
    while (this.matchTwo('||') || this.match('|')) {
      left = { kind: 'bin', op: '||', left, right: this.parseAnd() };
    }
    return left;
  }

  private parseAnd(): ExprNode {
    let left = this.parseComparison();
    while (this.matchTwo('&&') || this.match('&')) {
      left = { kind: 'bin', op: '&&', left, right: this.parseComparison() };
    }
    return left;
  }

  private parseComparison(): ExprNode {
    let left = this.parseAdditive();
    while (true) {
      if (this.matchTwo('==')) left = { kind: 'bin', op: '==', left, right: this.parseAdditive() };
      else if (this.matchTwo('!=')) left = { kind: 'bin', op: '!=', left, right: this.parseAdditive() };
      else if (this.matchTwo('<=')) left = { kind: 'bin', op: '<=', left, right: this.parseAdditive() };
      else if (this.matchTwo('>=')) left = { kind: 'bin', op: '>=', left, right: this.parseAdditive() };
      else if (this.match('<')) left = { kind: 'bin', op: '<', left, right: this.parseAdditive() };
      else if (this.match('>')) left = { kind: 'bin', op: '>', left, right: this.parseAdditive() };
      else return left;
    }
  }

  private parseAdditive(): ExprNode {
    let left = this.parseMultiplicative();
    while (true) {
      if (this.match('+')) left = { kind: 'bin', op: '+', left, right: this.parseMultiplicative() };
      else if (this.match('-')) left = { kind: 'bin', op: '-', left, right: this.parseMultiplicative() };
      else return left;
    }
  }

  private parseMultiplicative(): ExprNode {
    let left = this.parsePower();
    while (true) {
      if (this.match('*')) left = { kind: 'bin', op: '*', left, right: this.parsePower() };
      else if (this.match('/')) left = { kind: 'bin', op: '/', left, right: this.parsePower() };
      else if (this.match('%')) left = { kind: 'bin', op: '%', left, right: this.parsePower() };
      else return left;
    }
  }

  private parsePower(): ExprNode {
    const base = this.parseUnary();
    if (this.match('^')) {
      return { kind: 'bin', op: '^', left: base, right: this.parsePower() };
    }
    return base;
  }

  private parseUnary(): ExprNode {
    if (this.match('-')) return { kind: 'unary', op: '-', right: this.parseUnary() };
    if (this.match('+')) return { kind: 'unary', op: '+', right: this.parseUnary() };
    if (this.match('!')) return { kind: 'unary', op: '!', right: this.parseUnary() };
    return this.parsePrimary();
  }

  private parsePrimary(): ExprNode {
    this.skipWs();
    if (this.pos >= this.src.length) return { kind: 'num', v: 0 };

    if (this.match('(')) {
      const v = this.parseAssignment();
      this.match(')');
      return v;
    }

    const ch = this.src[this.pos];
    if (/[0-9.]/.test(ch)) {
      const start = this.pos;
      while (this.pos < this.src.length && /[0-9.]/.test(this.src[this.pos])) this.pos++;
      if (this.pos < this.src.length && (this.src[this.pos] === 'e' || this.src[this.pos] === 'E')) {
        const expPos = this.pos;
        let look = this.pos + 1;
        if (look < this.src.length && (this.src[look] === '+' || this.src[look] === '-')) look++;
        if (look < this.src.length && /[0-9]/.test(this.src[look])) {
          while (look < this.src.length && /[0-9]/.test(this.src[look])) look++;
          this.pos = look;
        } else {
          this.pos = expPos;
        }
      }
      const parsed = Number.parseFloat(this.src.slice(start, this.pos));
      return { kind: 'num', v: Number.isFinite(parsed) ? parsed : 0 };
    }

    if (/[A-Za-z_]/.test(ch)) {
      const start = this.pos;
      while (this.pos < this.src.length && /[A-Za-z0-9_]/.test(this.src[this.pos])) this.pos++;
      const ident = this.src.slice(start, this.pos).toLowerCase();
      this.skipWs();
      if (this.src[this.pos] === '(') {
        this.pos++;
        const args: ExprNode[] = [];
        this.skipWs();
        if (this.pos < this.src.length && this.src[this.pos] !== ')') {
          args.push(this.parseAssignment());
          while (this.match(',')) {
            args.push(this.parseAssignment());
          }
        }
        this.match(')');
        return { kind: 'call', fn: ident, args };
      }
      return { kind: 'var', name: ident };
    }

    this.pos++;
    return { kind: 'num', v: 0 };
  }
}

function stripEelComments(lines: string[]): string {
  const joined = lines.join('\n');
  let out = '';
  let i = 0;
  while (i < joined.length) {
    if (joined[i] === '/' && joined[i + 1] === '/') {
      while (i < joined.length && joined[i] !== '\n') i++;
    } else if (joined[i] === '/' && joined[i + 1] === '*') {
      i += 2;
      while (i + 1 < joined.length && !(joined[i] === '*' && joined[i + 1] === '/')) i++;
      i = Math.min(joined.length, i + 2);
      out += ' ';
    } else {
      out += joined[i];
      i++;
    }
  }
  return out;
}

export function compileEelBlock(lines: string[]): CompiledStatement[] {
  if (lines.length === 0) return [];
  const stripped = stripEelComments(lines);
  const compiled: CompiledStatement[] = [];
  for (const rawStmt of stripped.split(/[;\n]/)) {
    const trimmed = rawStmt.trim();
    if (!trimmed) continue;
    compiled.push(new AstCompiler(trimmed).compile());
  }
  return compiled;
}

interface MegabufState {
  megabuf: Float64Array | null;
  gmegabuf: Float64Array | null;
}

function readMegabuf(mem: MegabufState | undefined, isGlobal: boolean, idxRaw: number): number {
  const idx = Math.trunc(idxRaw);
  if (!mem || idx < 0 || idx >= 65536) return 0;
  const arr = isGlobal ? mem.gmegabuf : mem.megabuf;
  return arr ? arr[idx] : 0;
}

function writeMegabuf(
  mem: MegabufState | undefined,
  isGlobal: boolean,
  idxRaw: number,
  val: number
): number {
  const idx = Math.trunc(idxRaw);
  if (!mem || idx < 0 || idx >= 65536 || !Number.isFinite(val)) return val;
  if (isGlobal) {
    if (!mem.gmegabuf) mem.gmegabuf = new Float64Array(65536);
    const c = clamp(val, -1e6, 1e6);
    mem.gmegabuf[idx] = c;
    return c;
  }
  if (!mem.megabuf) mem.megabuf = new Float64Array(65536);
  const c = clamp(val, -1e6, 1e6);
  mem.megabuf[idx] = c;
  return c;
}

function evalNode(node: ExprNode, vars: Record<string, number>, mem?: MegabufState): number {
  switch (node.kind) {
    case 'num':
      return node.v;
    case 'var':
      return vars[node.name] ?? 0;
    case 'assign': {
      const v = evalNode(node.value, vars, mem);
      if (Number.isFinite(v)) {
        const c = clamp(v, -1e6, 1e6);
        vars[node.target] = c;
        return c;
      }
      return vars[node.target] ?? 0;
    }
    case 'mem_assign': {
      const idx = evalNode(node.indexExpr, vars, mem);
      const v = evalNode(node.value, vars, mem);
      return writeMegabuf(mem, node.isGlobal, idx, v);
    }
    case 'unary': {
      const r = evalNode(node.right, vars, mem);
      if (node.op === '-') return -r;
      if (node.op === '!') return r === 0 ? 1 : 0;
      return r;
    }
    case 'bin': {
      const l = evalNode(node.left, vars, mem);
      const r = evalNode(node.right, vars, mem);
      switch (node.op) {
        case '+':
          return l + r;
        case '-':
          return l - r;
        case '*':
          return l * r;
        case '/':
          return Math.abs(r) < 1e-12 ? 0 : l / r;
        case '%': {
          const d = Math.trunc(r);
          return d === 0 ? 0 : Math.trunc(l) % d;
        }
        case '^': {
          const v = Math.pow(l, r);
          return Number.isFinite(v) ? v : 0;
        }
        case '||':
          return l !== 0 || r !== 0 ? 1 : 0;
        case '&&':
          return l !== 0 && r !== 0 ? 1 : 0;
        case '==':
          return Math.abs(l - r) < 1e-9 ? 1 : 0;
        case '!=':
          return Math.abs(l - r) >= 1e-9 ? 1 : 0;
        case '<=':
          return l <= r ? 1 : 0;
        case '>=':
          return l >= r ? 1 : 0;
        case '<':
          return l < r ? 1 : 0;
        case '>':
          return l > r ? 1 : 0;
        default:
          return 0;
      }
    }
    case 'call': {
      if (node.fn === 'if') {
        const cond = node.args.length > 0 ? evalNode(node.args[0], vars, mem) : 0;
        if (Math.abs(cond) > 1e-9) {
          return node.args.length > 1 ? evalNode(node.args[1], vars, mem) : 0;
        }
        return node.args.length > 2 ? evalNode(node.args[2], vars, mem) : 0;
      }
      if (node.fn === 'exec2') {
        if (node.args.length > 0) evalNode(node.args[0], vars, mem);
        return node.args.length > 1 ? evalNode(node.args[1], vars, mem) : 0;
      }
      if (node.fn === 'exec3') {
        if (node.args.length > 0) evalNode(node.args[0], vars, mem);
        if (node.args.length > 1) evalNode(node.args[1], vars, mem);
        return node.args.length > 2 ? evalNode(node.args[2], vars, mem) : 0;
      }
      if (node.fn === 'assign') {
        if (node.args.length < 2) return 0;
        const val = evalNode(node.args[1], vars, mem);
        const dest = node.args[0];
        if (dest.kind === 'var') {
          if (Number.isFinite(val)) {
            const c = clamp(val, -1e6, 1e6);
            vars[dest.name] = c;
            return c;
          }
          return 0;
        }
        if (dest.kind === 'call' && (dest.fn === 'megabuf' || dest.fn === 'gmegabuf')) {
          const idx = dest.args.length > 0 ? evalNode(dest.args[0], vars, mem) : 0;
          return writeMegabuf(mem, dest.fn === 'gmegabuf', idx, val);
        }
        return val;
      }
      if (node.fn === 'megabuf') {
        const idx = node.args.length > 0 ? evalNode(node.args[0], vars, mem) : 0;
        return readMegabuf(mem, false, idx);
      }
      if (node.fn === 'gmegabuf') {
        const idx = node.args.length > 0 ? evalNode(node.args[0], vars, mem) : 0;
        return readMegabuf(mem, true, idx);
      }

      const a = node.args.length > 0 ? evalNode(node.args[0], vars, mem) : 0;
      const b = node.args.length > 1 ? evalNode(node.args[1], vars, mem) : 0;
      const c = node.args.length > 2 ? evalNode(node.args[2], vars, mem) : 0;
      switch (node.fn) {
        case 'sin':
          return Math.sin(a);
        case 'cos':
          return Math.cos(a);
        case 'tan':
          return clamp(Math.tan(a), -1e4, 1e4);
        case 'asin':
          return Math.asin(clamp(a, -1, 1));
        case 'acos':
          return Math.acos(clamp(a, -1, 1));
        case 'atan':
          return Math.atan(a);
        case 'atan2':
          return Math.atan2(a, b);
        case 'abs':
          return Math.abs(a);
        case 'sqrt':
          return a <= 0 ? 0 : Math.sqrt(a);
        case 'sqr':
          return a * a;
        case 'pow': {
          const v = Math.pow(a, b);
          return Number.isFinite(v) ? v : 0;
        }
        case 'exp':
          return Math.exp(clamp(a, -20, 20));
        case 'log':
          return a <= 1e-9 ? 0 : Math.log(a);
        case 'log10':
          return a <= 1e-9 ? 0 : Math.log10(a);
        case 'sigmoid': {
          const denom = 1 + Math.exp(clamp(-a * b, -20, 20));
          return denom === 0 ? 0 : 1 / denom;
        }
        case 'min':
          return Math.min(a, b);
        case 'max':
          return Math.max(a, b);
        case 'clamp':
          return clamp(a, Math.min(b, c), Math.max(b, c));
        case 'int':
        case 'floor':
          return Math.floor(a);
        case 'ceil':
          return Math.ceil(a);
        case 'sign':
          return Math.sign(a);
        case 'bor':
          return a !== 0 || b !== 0 ? 1 : 0;
        case 'band':
          return a !== 0 && b !== 0 ? 1 : 0;
        case 'bnot':
          return a === 0 ? 1 : 0;
        case 'bitor':
          return (Math.trunc(a) | Math.trunc(b));
        case 'bitand':
          return (Math.trunc(a) & Math.trunc(b));
        case 'equal':
          return Math.abs(a - b) < 1e-9 ? 1 : 0;
        case 'above':
          return a > b ? 1 : 0;
        case 'below':
          return a < b ? 1 : 0;
        case 'rand':
          return a <= 0 ? 0 : Math.random() * a;
        default:
          return 0;
      }
    }
  }
}

export function executeCompiledBlock(
  statements: CompiledStatement[],
  vars: Record<string, number>,
  mem?: MegabufState
): void {
  for (let i = 0; i < statements.length; i++) {
    evalNode(statements[i], vars, mem);
  }
}

interface CompiledCustomWaveRuntime {
  wave: ParsedCustomWave;
  vars: Record<string, number>;
  initStmts: CompiledStatement[];
  perFrameStmts: CompiledStatement[];
  perPointStmts: CompiledStatement[];
  smoothedSamples: Float32Array;
}

interface CompiledCustomShapeRuntime {
  shape: ParsedCustomShape;
  vars: Record<string, number>;
  perFrameStmts: CompiledStatement[];
}

export class MilkDropExpressionEvaluator {
  vars: Record<string, number> = {};
  private mem: MegabufState = { megabuf: null, gmegabuf: null };
  private initStmts: CompiledStatement[] = [];
  private frameStmts: CompiledStatement[] = [];
  private pixelStmts: CompiledStatement[] = [];
  private waveRuntimes: CompiledCustomWaveRuntime[] = [];
  private shapeRuntimes: CompiledCustomShapeRuntime[] = [];

  private frameZoom = 1.0;
  private frameZoomExp = 1.0;
  private frameRot = 0.0;
  private frameCx = 0.5;
  private frameCy = 0.5;
  private frameDx = 0.0;
  private frameDy = 0.0;
  private frameSx = 1.0;
  private frameSy = 1.0;
  private frameWarp = 0.0;
  private pixelScratchVars: Record<string, number> = {};

  get hasPerPixelEquations(): boolean {
    return this.pixelStmts.length > 0;
  }

  private seedPresetVars(preset: ParsedMilkDropPreset, target: Record<string, number>): void {
    target.decay = preset.decay;
    target.gamma = preset.gammaAdj;
    target.wave_a = preset.waveAlpha;
    target.wave_scale = preset.waveScale;
    target.wave_mode = preset.waveMode;
    target.wave_mystery = preset.waveParam;
    target.wave_dots = preset.waveDots ? 1 : 0;
    target.wave_thick = preset.waveThick ? 1 : 0;
    target.wave_additive = preset.additiveWaves ? 1 : 0;
    target.wave_r = preset.waveR;
    target.wave_g = preset.waveG;
    target.wave_b = preset.waveB;
    target.wave_x = preset.waveX;
    target.wave_y = preset.waveY;
    target.zoom = preset.zoom;
    target.zoomexp = preset.zoomExp;
    target.rot = preset.rot;
    target.cx = preset.cx;
    target.cy = preset.cy;
    target.dx = preset.dx;
    target.dy = preset.dy;
    target.warp = preset.warp;
    target.sx = preset.sx;
    target.sy = preset.sy;
    target.darken_center = preset.darkenCenter ? 1 : 0;
    target.brighten = preset.brighten ? 1 : 0;
    target.darken = preset.darken ? 1 : 0;
    target.invert = preset.invert ? 1 : 0;
    target.solarize = preset.solarize ? 1 : 0;
    target.echo_alpha = preset.videoEchoAlpha;
    target.echo_zoom = preset.videoEchoZoom;
    target.echo_orient = preset.videoEchoOrientation;
    target.mv_x = preset.motionVectorsX;
    target.mv_y = preset.motionVectorsY;
    target.mv_dx = preset.mvDx;
    target.mv_dy = preset.mvDy;
    target.mv_l = preset.mvL;
    target.mv_r = preset.mvR;
    target.mv_g = preset.mvG;
    target.mv_b = preset.mvB;
    target.mv_a = preset.motionVectorsAlpha;
    target.ob_size = preset.obSize;
    target.ob_r = preset.obR;
    target.ob_g = preset.obG;
    target.ob_b = preset.obB;
    target.ob_a = preset.outerBorderAlpha;
    target.ib_size = preset.ibSize;
    target.ib_r = preset.ibR;
    target.ib_g = preset.ibG;
    target.ib_b = preset.ibB;
    target.ib_a = preset.innerBorderAlpha;
  }

  reset(preset: ParsedMilkDropPreset): void {
    this.vars = { pi: Math.PI, e: Math.E };
    this.mem = { megabuf: null, gmegabuf: null };
    this.seedPresetVars(preset, this.vars);
    for (let i = 1; i <= 32; i++) {
      this.vars[`q${i}`] = 0;
    }

    this.initStmts = compileEelBlock(preset.initEquations);
    this.frameStmts = compileEelBlock(preset.perFrameEquations);
    this.pixelStmts = compileEelBlock(preset.perPixelEquations);
    executeCompiledBlock(this.initStmts, this.vars, this.mem);

    this.waveRuntimes = preset.customWaves.map((w) => {
      const wVars: Record<string, number> = {
        pi: Math.PI,
        e: Math.E,
        r: w.r,
        g: w.g,
        b: w.b,
        a: w.a,
      };
      for (let t = 1; t <= 8; t++) wVars[`t${t}`] = 0;
      const initStmts = compileEelBlock(w.initEquations);
      executeCompiledBlock(initStmts, wVars, this.mem);
      return {
        wave: w,
        vars: wVars,
        initStmts,
        perFrameStmts: compileEelBlock(w.perFrameEquations),
        perPointStmts: compileEelBlock(w.perPointEquations),
        smoothedSamples: new Float32Array(1024),
      };
    });

    this.shapeRuntimes = preset.customShapes.map((s) => {
      const sVars: Record<string, number> = {
        pi: Math.PI,
        e: Math.E,
        num_inst: s.numInst,
        instance: 0,
      };
      for (let t = 1; t <= 8; t++) sVars[`t${t}`] = 0;
      const initStmts = compileEelBlock(s.initEquations);
      executeCompiledBlock(initStmts, sVars, this.mem);
      return {
        shape: s,
        vars: sVars,
        perFrameStmts: compileEelBlock(s.perFrameEquations),
      };
    });
  }

  evaluateFrame(
    preset: ParsedMilkDropPreset,
    timeSec: number,
    frameCount: number,
    fps: number,
    bass: number,
    mid: number,
    treb: number,
    bassAtt: number,
    midAtt: number,
    trebAtt: number
  ): void {
    this.seedPresetVars(preset, this.vars);

    this.vars.time = timeSec;
    this.vars.frame = frameCount;
    this.vars.fps = fps;
    this.vars.bass = bass;
    this.vars.mid = mid;
    this.vars.treb = treb;
    this.vars.bass_att = bassAtt;
    this.vars.mid_att = midAtt;
    this.vars.treb_att = trebAtt;

    executeCompiledBlock(this.frameStmts, this.vars, this.mem);

    this.frameZoom = finiteOr(this.vars.zoom, preset.zoom);
    this.frameZoomExp = finiteOr(this.vars.zoomexp, preset.zoomExp);
    this.frameRot = finiteOr(this.vars.rot, preset.rot);
    this.frameCx = finiteOr(this.vars.cx, preset.cx);
    this.frameCy = finiteOr(this.vars.cy, preset.cy);
    this.frameDx = finiteOr(this.vars.dx, preset.dx);
    this.frameDy = finiteOr(this.vars.dy, preset.dy);
    this.frameSx = finiteOr(this.vars.sx, preset.sx);
    this.frameSy = finiteOr(this.vars.sy, preset.sy);
    this.frameWarp = finiteOr(this.vars.warp, preset.warp);
  }

  beginPerPixelPass(): void {
    this.pixelScratchVars = { ...this.vars };
  }

  evaluatePerPixel(
    x: number,
    y: number,
    rad: number,
    ang: number,
    outParams: Float64Array
  ): void {
    const pv = this.pixelScratchVars;
    pv.x = x;
    pv.y = y;
    pv.rad = rad;
    pv.ang = ang;
    pv.zoom = this.frameZoom;
    pv.zoomexp = this.frameZoomExp;
    pv.rot = this.frameRot;
    pv.cx = this.frameCx;
    pv.cy = this.frameCy;
    pv.dx = this.frameDx;
    pv.dy = this.frameDy;
    pv.sx = this.frameSx;
    pv.sy = this.frameSy;
    pv.warp = this.frameWarp;

    executeCompiledBlock(this.pixelStmts, pv, this.mem);

    outParams[0] = finiteOr(pv.zoom, this.frameZoom);
    outParams[1] = finiteOr(pv.zoomexp, this.frameZoomExp);
    outParams[2] = finiteOr(pv.rot, this.frameRot);
    outParams[3] = finiteOr(pv.cx, this.frameCx);
    outParams[4] = finiteOr(pv.cy, this.frameCy);
    outParams[5] = finiteOr(pv.dx, this.frameDx);
    outParams[6] = finiteOr(pv.dy, this.frameDy);
    outParams[7] = finiteOr(pv.sx, this.frameSx);
    outParams[8] = finiteOr(pv.sy, this.frameSy);
    outParams[9] = finiteOr(pv.warp, this.frameWarp);
  }

  evaluateCustomShape(
    index: number,
    instance = 0
  ): {
    x: number;
    y: number;
    radius: number;
    ang: number;
    r: number;
    g: number;
    b: number;
    a: number;
    r2: number;
    g2: number;
    b2: number;
    a2: number;
    borderR: number;
    borderG: number;
    borderB: number;
    borderA: number;
    sides: number;
    additive: boolean;
    thickOutline: boolean;
  } | null {
    const rt = this.shapeRuntimes.find((item) => item.shape.index === index);
    if (!rt) return null;
    const s = rt.shape;
    const sv = rt.vars;
    for (let q = 1; q <= 32; q++) sv[`q${q}`] = this.vars[`q${q}`] ?? 0;
    sv.time = this.vars.time ?? 0;
    sv.frame = this.vars.frame ?? 0;
    sv.fps = this.vars.fps ?? 60;
    sv.bass = this.vars.bass ?? 0;
    sv.mid = this.vars.mid ?? 0;
    sv.treb = this.vars.treb ?? 0;
    sv.bass_att = this.vars.bass_att ?? 0;
    sv.mid_att = this.vars.mid_att ?? 0;
    sv.treb_att = this.vars.treb_att ?? 0;
    sv.num_inst = s.numInst;
    sv.instance = instance;
    sv.x = s.x;
    sv.y = s.y;
    sv.rad = s.radius;
    sv.ang = s.ang;
    sv.r = s.r;
    sv.g = s.g;
    sv.b = s.b;
    sv.a = s.a;
    sv.r2 = s.r2;
    sv.g2 = s.g2;
    sv.b2 = s.b2;
    sv.a2 = s.a2;
    sv.border_r = s.borderR;
    sv.border_g = s.borderG;
    sv.border_b = s.borderB;
    sv.border_a = s.borderA;
    sv.sides = s.sides;
    sv.additive = s.additive ? 1 : 0;
    sv.thick = s.thickOutline ? 1 : 0;
    sv.textured = s.textured ? 1 : 0;
    executeCompiledBlock(rt.perFrameStmts, sv, this.mem);
    return {
      x: clamp(sv.x, -0.5, 1.5),
      y: clamp(sv.y, -0.5, 1.5),
      radius: clamp(sv.rad, 0.002, 2.5),
      ang: finiteOr(sv.ang, s.ang),
      r: clamp(sv.r, 0, 1),
      g: clamp(sv.g, 0, 1),
      b: clamp(sv.b, 0, 1),
      a: clamp(sv.a, 0, 1),
      r2: clamp(sv.r2, 0, 1),
      g2: clamp(sv.g2, 0, 1),
      b2: clamp(sv.b2, 0, 1),
      a2: clamp(sv.a2, 0, 1),
      borderR: clamp(sv.border_r, 0, 1),
      borderG: clamp(sv.border_g, 0, 1),
      borderB: clamp(sv.border_b, 0, 1),
      borderA: clamp(sv.border_a, 0, 1),
      sides: clamp(Math.round(sv.sides), 3, 100),
      additive: (sv.additive ?? 0) >= 0.5,
      thickOutline: (sv.thick ?? 0) >= 0.5,
    };
  }

  evaluateCustomWavePoints(
    index: number,
    waveFloats: Float32Array,
    maxPoints = 256,
    freqBytes?: Uint8Array
  ): { x: number; y: number; r: number; g: number; b: number; a: number }[] | null {
    const rt = this.waveRuntimes.find((item) => item.wave.index === index);
    if (!rt) return null;
    const w = rt.wave;
    const wv = rt.vars;
    for (let q = 1; q <= 32; q++) wv[`q${q}`] = this.vars[`q${q}`] ?? 0;
    wv.time = this.vars.time ?? 0;
    wv.frame = this.vars.frame ?? 0;
    wv.fps = this.vars.fps ?? 60;
    wv.bass = this.vars.bass ?? 0;
    wv.mid = this.vars.mid ?? 0;
    wv.treb = this.vars.treb ?? 0;
    wv.bass_att = this.vars.bass_att ?? 0;
    wv.mid_att = this.vars.mid_att ?? 0;
    wv.treb_att = this.vars.treb_att ?? 0;
    wv.r = w.r;
    wv.g = w.g;
    wv.b = w.b;
    wv.a = w.a;
    wv.samples = w.samples;

    executeCompiledBlock(rt.perFrameStmts, wv, this.mem);
    if (rt.perPointStmts.length === 0) return null;

    const dynSamples = Number.isFinite(wv.samples) ? Math.round(wv.samples) : w.samples;
    const count = clamp(dynSamples, 2, maxPoints);
    const out: { x: number; y: number; r: number; g: number; b: number; a: number }[] = [];
    const baseR = wv.r;
    const baseG = wv.g;
    const baseB = wv.b;
    const baseA = wv.a;
    const smooth = clamp(w.smoothing, 0, 0.99);
    const sep = clamp(w.sep, 0, Math.max(0, waveFloats.length - 1));

    for (let i = 0; i < count; i++) {
      const sampleT = count <= 1 ? 0 : i / (count - 1);
      let raw1 = 0;
      let raw2 = 0;
      if (w.spectrum && freqBytes && freqBytes.length > 0) {
        const fIdx = Math.min(freqBytes.length - 1, Math.floor(sampleT * (freqBytes.length - 1)));
        raw1 = ((freqBytes[fIdx] ?? 0) / 255) * w.scaling;
        raw2 = raw1;
      } else {
        const sIdx = Math.min(waveFloats.length - 1, Math.floor(sampleT * (waveFloats.length - 1)));
        const sIdx2 = Math.min(waveFloats.length - 1, sIdx + sep);
        raw1 = (waveFloats[sIdx] ?? 0) * w.scaling;
        raw2 = (waveFloats[sIdx2] ?? 0) * w.scaling;
      }

      let v1 = raw1;
      if (smooth > 0.001) {
        const blended = rt.smoothedSamples[i] * smooth + raw1 * (1 - smooth);
        rt.smoothedSamples[i] = blended;
        v1 = blended;
      }

      wv.sample = sampleT;
      wv.value1 = v1;
      wv.value2 = raw2;
      wv.x = sampleT;
      wv.y = 0.5 + v1 * 0.25;
      wv.r = baseR;
      wv.g = baseG;
      wv.b = baseB;
      wv.a = baseA;

      executeCompiledBlock(rt.perPointStmts, wv, this.mem);

      out.push({
        x: clamp(wv.x, -1.0, 2.0),
        y: clamp(wv.y, -1.0, 2.0),
        r: clamp(wv.r, 0, 1),
        g: clamp(wv.g, 0, 1),
        b: clamp(wv.b, 0, 1),
        a: clamp(wv.a, 0, 1),
      });
    }
    return out;
  }

  evaluateBlock(lines: string[]): void {
    executeCompiledBlock(compileEelBlock(lines), this.vars, this.mem);
  }
}

export interface AudioBandMetrics {
  bass: number;
  mid: number;
  treb: number;
  bassAtt: number;
  midAtt: number;
  trebAtt: number;
  rms: number;
}

export function analyzeFrequencyBands(
  freqBytes: Uint8Array,
  waveFloats: Float32Array,
  sampleRate: number,
  audioSensitivity: number,
  beatSensitivity: number,
  previous: AudioBandMetrics,
  isActive: boolean
): AudioBandMetrics {
  if (!isActive) {
    return {
      bass: previous.bass * 0.84,
      mid: previous.mid * 0.84,
      treb: previous.treb * 0.84,
      bassAtt: previous.bassAtt * 0.9,
      midAtt: previous.midAtt * 0.9,
      trebAtt: previous.trebAtt * 0.9,
      rms: 0,
    };
  }

  const binHz = sampleRate / (freqBytes.length * 2);
  let bassSum = 0;
  let bassCount = 0;
  let midSum = 0;
  let midCount = 0;
  let trebSum = 0;
  let trebCount = 0;

  for (let i = 1; i < freqBytes.length; i++) {
    const f = i * binHz;
    const norm = freqBytes[i] / 255;
    if (f < 250) {
      bassSum += norm;
      bassCount++;
    } else if (f < 2500) {
      midSum += norm;
      midCount++;
    } else if (f <= 16000) {
      trebSum += norm;
      trebCount++;
    }
  }

  let sumSq = 0;
  for (let i = 0; i < waveFloats.length; i++) {
    sumSq += waveFloats[i] * waveFloats[i];
  }
  const rms = Math.sqrt(sumSq / Math.max(1, waveFloats.length));

  const rawBass = clamp((bassSum / Math.max(1, bassCount)) * 1.9 * audioSensitivity * beatSensitivity, 0, 2.5);
  const rawMid = clamp((midSum / Math.max(1, midCount)) * 1.9 * audioSensitivity, 0, 2.5);
  const rawTreb = clamp((trebSum / Math.max(1, trebCount)) * 2.1 * audioSensitivity, 0, 2.5);

  const bass = rawBass > previous.bass ? previous.bass * 0.35 + rawBass * 0.65 : previous.bass * 0.78 + rawBass * 0.22;
  const mid = rawMid > previous.mid ? previous.mid * 0.4 + rawMid * 0.6 : previous.mid * 0.8 + rawMid * 0.2;
  const treb = rawTreb > previous.treb ? previous.treb * 0.35 + rawTreb * 0.65 : previous.treb * 0.78 + rawTreb * 0.22;

  return {
    bass,
    mid,
    treb,
    bassAtt: previous.bassAtt * 0.94 + bass * 0.06,
    midAtt: previous.midAtt * 0.94 + mid * 0.06,
    trebAtt: previous.trebAtt * 0.94 + treb * 0.06,
    rms: clamp(rms * audioSensitivity, 0, 1.5),
  };
}

export class WebMilkDropCanvasRenderer {
  private prevCanvas: HTMLCanvasElement;
  private workCanvas: HTMLCanvasElement;
  private currentPreset: ParsedMilkDropPreset;
  private previousPreset: ParsedMilkDropPreset | null = null;
  private transitionStartMs = 0;
  private transitionDurationSec = 2.0;

  public readonly evaluator = new MilkDropExpressionEvaluator();
  private prevEvaluator = new MilkDropExpressionEvaluator();
  private perPixelScratch = new Float64Array(10);
  private metrics: AudioBandMetrics = {
    bass: 0,
    mid: 0,
    treb: 0,
    bassAtt: 0,
    midAtt: 0,
    trebAtt: 0,
    rms: 0,
  };

  private startTimeMs = performance.now();
  private frameCount = 0;
  private lastDrawMs = 0;
  private fpsCounter = 0;
  private fpsWindowStart = performance.now();
  public measuredFps = 60;

  private touchX = 0.5;
  private touchY = 0.5;
  private touchPressed = false;
  private touchEnergy = 0;

  constructor(
    initialPreset: ParsedMilkDropPreset,
    canvasFactory?: () => HTMLCanvasElement
  ) {
    const createCanvas = canvasFactory ?? (() => document.createElement('canvas'));
    this.prevCanvas = createCanvas();
    this.workCanvas = createCanvas();
    this.currentPreset = initialPreset;
    this.evaluator.reset(initialPreset);
  }

  setPreset(preset: ParsedMilkDropPreset, transitionDurationSec: number): void {
    this.transitionDurationSec = transitionDurationSec;
    if (transitionDurationSec > 0.05) {
      this.previousPreset = this.currentPreset;
      this.prevEvaluator.reset(this.currentPreset);
      this.prevEvaluator.vars = { ...this.evaluator.vars };
      this.transitionStartMs = performance.now();
    } else {
      this.previousPreset = null;
    }
    this.currentPreset = preset;
    this.evaluator.reset(preset);
  }

  setTouch(nx: number, ny: number, pressed: boolean): void {
    this.touchX = clamp(nx, 0, 1);
    this.touchY = clamp(ny, 0, 1);
    this.touchPressed = pressed;
    if (pressed) this.touchEnergy = 1.0;
  }

  renderFrame(
    targetCanvas: HTMLCanvasElement,
    freqBytes: Uint8Array,
    waveFloats: Float32Array,
    sampleRate: number,
    isActiveAudio: boolean,
    opts: {
      enabled: boolean;
      targetFps: number;
      quality: VisualizerQuality;
      brightness: number;
      audioSensitivity: number;
      beatSensitivity: number;
      transitionDurationSec: number;
      ignoreFrameRateCap?: boolean;
    }
  ): AudioBandMetrics {
    const now = performance.now();
    const minInterval = 1000 / clamp(opts.targetFps, 30, 120);
    if (!opts.ignoreFrameRateCap && now - this.lastDrawMs < minInterval * 0.9) {
      return this.metrics;
    }
    this.lastDrawMs = now;

    const targetCtx = targetCanvas.getContext('2d');
    if (!targetCtx) return this.metrics;

    const scale = VISUALIZER_QUALITY_SCALES[opts.quality].scale;
    const w = Math.max(160, Math.round(targetCanvas.width * Math.min(scale, 1.0)));
    const h = Math.max(120, Math.round(targetCanvas.height * Math.min(scale, 1.0)));

    if (this.prevCanvas.width !== w || this.prevCanvas.height !== h) {
      this.prevCanvas.width = w;
      this.prevCanvas.height = h;
      this.workCanvas.width = w;
      this.workCanvas.height = h;
      const pCtx = this.prevCanvas.getContext('2d');
      if (pCtx) {
        pCtx.fillStyle = '#070a0f';
        pCtx.fillRect(0, 0, w, h);
      }
    }

    if (!opts.enabled) {
      targetCtx.fillStyle = '#070a0f';
      targetCtx.fillRect(0, 0, targetCanvas.width, targetCanvas.height);
      return this.metrics;
    }

    this.fpsCounter++;
    if (now - this.fpsWindowStart >= 500) {
      this.measuredFps = clamp(
        Math.round((this.fpsCounter * 1000) / Math.max(1, now - this.fpsWindowStart)),
        1,
        240
      );
      this.fpsCounter = 0;
      this.fpsWindowStart = now;
    }

    this.frameCount++;
    const timeSec = (now - this.startTimeMs) / 1000;

    this.metrics = analyzeFrequencyBands(
      freqBytes,
      waveFloats,
      sampleRate,
      opts.audioSensitivity,
      opts.beatSensitivity,
      this.metrics,
      isActiveAudio
    );

    this.evaluator.evaluateFrame(
      this.currentPreset,
      timeSec,
      this.frameCount,
      Math.max(15, this.measuredFps),
      this.metrics.bass,
      this.metrics.mid,
      this.metrics.treb,
      this.metrics.bassAtt,
      this.metrics.midAtt,
      this.metrics.trebAtt
    );

    let blendT = 1.0;
    if (this.previousPreset && this.transitionDurationSec > 0.05) {
      const progress = (now - this.transitionStartMs) / 1000 / this.transitionDurationSec;
      if (progress >= 1) {
        this.previousPreset = null;
      } else {
        blendT = clamp(progress, 0, 1);
        this.prevEvaluator.evaluateFrame(
          this.previousPreset,
          timeSec,
          this.frameCount,
          Math.max(15, this.measuredFps),
          this.metrics.bass,
          this.metrics.mid,
          this.metrics.treb,
          this.metrics.bassAtt,
          this.metrics.midAtt,
          this.metrics.trebAtt
        );
      }
    }

    const v = (name: string, def: number): number => {
      const cur = Number.isFinite(this.evaluator.vars[name]) ? this.evaluator.vars[name] : def;
      if (this.previousPreset && blendT < 1) {
        const prev = Number.isFinite(this.prevEvaluator.vars[name])
          ? this.prevEvaluator.vars[name]
          : def;
        return prev + (cur - prev) * blendT;
      }
      return cur;
    };

    const zoom = clamp(v('zoom', this.currentPreset.zoom), 0.25, 4.0);
    const rot = clamp(v('rot', this.currentPreset.rot), -3.14, 3.14);
    const cx = clamp(v('cx', this.currentPreset.cx), -1.0, 2.0) * w;
    const cy = clamp(v('cy', this.currentPreset.cy), -1.0, 2.0) * h;
    const dx = clamp(v('dx', this.currentPreset.dx), -0.5, 0.5) * w;
    const dy = clamp(v('dy', this.currentPreset.dy), -0.5, 0.5) * h;
    const sx = clamp(v('sx', this.currentPreset.sx), 0.25, 4.0);
    const sy = clamp(v('sy', this.currentPreset.sy), 0.25, 4.0);
    const decay = clamp(v('decay', this.currentPreset.decay), 0.2, 0.999);
    const gammaAdj = clamp(v('gamma', this.currentPreset.gammaAdj), 0.3, 4.0);
    const darkenCenter = (this.evaluator.vars.darken_center ?? (this.currentPreset.darkenCenter ? 1 : 0)) >= 0.5;
    const brighten = (this.evaluator.vars.brighten ?? (this.currentPreset.brighten ? 1 : 0)) >= 0.5;
    const darken = (this.evaluator.vars.darken ?? (this.currentPreset.darken ? 1 : 0)) >= 0.5;
    const invert = (this.evaluator.vars.invert ?? (this.currentPreset.invert ? 1 : 0)) >= 0.5;
    const solarize = (this.evaluator.vars.solarize ?? (this.currentPreset.solarize ? 1 : 0)) >= 0.5;
    const echoAlpha = clamp(v('echo_alpha', this.currentPreset.videoEchoAlpha), 0, 1);
    const echoZoom = clamp(v('echo_zoom', this.currentPreset.videoEchoZoom), 0.25, 4.0);
    const echoOrient = clamp(
      Math.round(this.evaluator.vars.echo_orient ?? this.currentPreset.videoEchoOrientation),
      0,
      3
    );

    const waveMode = clamp(
      Math.round(this.evaluator.vars.wave_mode ?? this.currentPreset.waveMode),
      0,
      7
    );
    const waveMystery = v('wave_mystery', this.currentPreset.waveParam);
    const waveDots = (this.evaluator.vars.wave_dots ?? (this.currentPreset.waveDots ? 1 : 0)) >= 0.5;
    const waveThick = (this.evaluator.vars.wave_thick ?? (this.currentPreset.waveThick ? 1 : 0)) >= 0.5;
    const waveAdditive = (this.evaluator.vars.wave_additive ?? (this.currentPreset.additiveWaves ? 1 : 0)) >= 0.5;
    const waveR = Math.round(clamp(v('wave_r', this.currentPreset.waveR), 0, 1) * 255);
    const waveG = Math.round(clamp(v('wave_g', this.currentPreset.waveG), 0, 1) * 255);
    const waveB = Math.round(clamp(v('wave_b', this.currentPreset.waveB), 0, 1) * 255);
    let waveA = clamp(v('wave_a', this.currentPreset.waveAlpha), 0, 1);
    if (this.currentPreset.modWaveAlphaByVolume) {
      const span = Math.max(0.05, this.currentPreset.modWaveAlphaEnd - this.currentPreset.modWaveAlphaStart);
      const volScale = clamp((this.metrics.rms * 2.2 - this.currentPreset.modWaveAlphaStart) / span, 0.15, 1);
      waveA *= volScale;
    }
    const rawWaveScale = clamp(v('wave_scale', this.currentPreset.waveScale), 0.005, 32.0);
    const effectiveWaveScale = Math.min(rawWaveScale, 6.0) * (0.65 + opts.audioSensitivity * 0.55);
    const waveX = clamp(v('wave_x', this.currentPreset.waveX), -0.5, 1.5) * w;
    const waveY = clamp(v('wave_y', this.currentPreset.waveY), -0.5, 1.5) * h;

    if (!this.touchPressed) {
      this.touchEnergy *= 0.9;
    }

    const workCtx = this.workCanvas.getContext('2d');
    const prevCtx = this.prevCanvas.getContext('2d');
    if (!workCtx || !prevCtx) return this.metrics;

    // 1. Feedback warp pass (pure feedback decay + warp only; post-filters never feed back)
    workCtx.save();
    workCtx.fillStyle = '#070a0f';
    workCtx.fillRect(0, 0, w, h);
    workCtx.globalAlpha = decay;

    if (this.evaluator.hasPerPixelEquations) {
      this.drawPerPixelWarpCanvas(workCtx, w, h, timeSec);
    } else {
      workCtx.translate(cx + dx, cy + dy);
      workCtx.rotate(rot);
      workCtx.scale(zoom * sx, zoom * sy);
      workCtx.translate(-cx, -cy);
      workCtx.drawImage(this.prevCanvas, 0, 0);
    }
    workCtx.restore();

    if (darkenCenter) {
      const grad = workCtx.createRadialGradient(w / 2, h / 2, 4, w / 2, h / 2, w * 0.35);
      grad.addColorStop(0, 'rgba(0,0,0,0.24)');
      grad.addColorStop(1, 'rgba(0,0,0,0)');
      workCtx.fillStyle = grad;
      workCtx.fillRect(0, 0, w, h);
    }

    if (this.touchEnergy > 0.02) {
      const tx = this.touchX * w;
      const ty = this.touchY * h;
      const rGrad = workCtx.createRadialGradient(tx, ty, 2, tx, ty, 58 * this.touchEnergy);
      rGrad.addColorStop(0, `rgba(86, 204, 242, ${0.42 * this.touchEnergy})`);
      rGrad.addColorStop(1, 'rgba(86, 204, 242, 0)');
      workCtx.fillStyle = rGrad;
      workCtx.beginPath();
      workCtx.arc(tx, ty, 58 * this.touchEnergy, 0, Math.PI * 2);
      workCtx.fill();
    }

    // 2a. Outer & Inner Borders
    this.drawBorderCanvas(
      workCtx,
      w,
      h,
      v('ob_size', this.currentPreset.obSize),
      v('ob_r', this.currentPreset.obR),
      v('ob_g', this.currentPreset.obG),
      v('ob_b', this.currentPreset.obB),
      v('ob_a', this.currentPreset.outerBorderAlpha),
      false
    );
    this.drawBorderCanvas(
      workCtx,
      w,
      h,
      v('ib_size', this.currentPreset.ibSize),
      v('ib_r', this.currentPreset.ibR),
      v('ib_g', this.currentPreset.ibG),
      v('ib_b', this.currentPreset.ibB),
      v('ib_a', this.currentPreset.innerBorderAlpha),
      true
    );

    // 2b. Motion Vectors (only draw when mv_a > 0 AND both mv_x/mv_y > 0)
    const mvA = clamp(v('mv_a', this.currentPreset.motionVectorsAlpha), 0, 1);
    const mvX = Math.min(64, Math.round(v('mv_x', this.currentPreset.motionVectorsX)));
    const mvY = Math.min(48, Math.round(v('mv_y', this.currentPreset.motionVectorsY)));
    if (mvA > 0.002 && mvX > 0 && mvY > 0) {
      const mvDx = v('mv_dx', this.currentPreset.mvDx);
      const mvDy = v('mv_dy', this.currentPreset.mvDy);
      const mvL = clamp(v('mv_l', this.currentPreset.mvL), 0, 5);
      const mvR = Math.round(clamp(v('mv_r', this.currentPreset.mvR), 0, 1) * 255);
      const mvG = Math.round(clamp(v('mv_g', this.currentPreset.mvG), 0, 1) * 255);
      const mvB = Math.round(clamp(v('mv_b', this.currentPreset.mvB), 0, 1) * 255);

      workCtx.save();
      workCtx.strokeStyle = `rgba(${mvR}, ${mvG}, ${mvB}, ${mvA})`;
      workCtx.lineWidth = 1.5;
      workCtx.beginPath();
      const c = Math.cos(rot);
      const s = Math.sin(rot);
      const invZ = 1 / Math.max(0.25, zoom);
      const cxNorm = cx / w;
      const cyNorm = cy / h;
      const dxNorm = dx / w;
      const dyNorm = dy / h;
      for (let iy = 0; iy < mvY; iy++) {
        const ny = (iy + 0.5) / mvY + mvDy;
        for (let ix = 0; ix < mvX; ix++) {
          const nx = (ix + 0.5) / mvX + mvDx;
          const px = (nx - cxNorm) * invZ;
          const py = (ny - cyNorm) * invZ;
          const wx = px * c - py * s + cxNorm - dxNorm;
          const wy = px * s + py * c + cyNorm - dyNorm;
          const x0 = nx * w;
          const y0 = ny * h;
          workCtx.moveTo(x0, y0);
          workCtx.lineTo(x0 + (wx - nx) * w * mvL, y0 + (wy - ny) * h * mvL);
        }
      }
      workCtx.stroke();
      workCtx.restore();
    }

    // 2c. Custom Shapes (instanced fill radial gradient + border, exact angle & radius)
    const minDim = Math.min(w, h);
    for (const shape of this.currentPreset.customShapes) {
      if (!shape.enabled) continue;
      const instances = clamp(shape.numInst, 1, 64);
      for (let inst = 0; inst < instances; inst++) {
        const dyn = this.evaluator.evaluateCustomShape(shape.index, inst);
        if (!dyn) continue;
        const rad = dyn.radius * minDim * 0.5;
        const scx = dyn.x * w;
        const scy = (1 - dyn.y) * h;

        workCtx.save();
        if (dyn.additive) workCtx.globalCompositeOperation = 'lighter';
        workCtx.beginPath();
        for (let i = 0; i <= dyn.sides; i++) {
          const ang = (i / dyn.sides) * Math.PI * 2 + dyn.ang;
          const px = scx + Math.cos(ang) * rad;
          const py = scy - Math.sin(ang) * rad;
          if (i === 0) workCtx.moveTo(px, py);
          else workCtx.lineTo(px, py);
        }
        workCtx.closePath();

        if (dyn.a > 0.002 || dyn.a2 > 0.002) {
          const grad = workCtx.createRadialGradient(scx, scy, 0, scx, scy, Math.max(1, rad));
          grad.addColorStop(
            0,
            `rgba(${Math.round(dyn.r * 255)}, ${Math.round(dyn.g * 255)}, ${Math.round(dyn.b * 255)}, ${dyn.a})`
          );
          grad.addColorStop(
            1,
            `rgba(${Math.round(dyn.r2 * 255)}, ${Math.round(dyn.g2 * 255)}, ${Math.round(dyn.b2 * 255)}, ${dyn.a2})`
          );
          workCtx.fillStyle = grad;
          workCtx.fill();
        }

        if (dyn.borderA > 0.002) {
          workCtx.strokeStyle = `rgba(${Math.round(dyn.borderR * 255)}, ${Math.round(dyn.borderG * 255)}, ${Math.round(dyn.borderB * 255)}, ${dyn.borderA})`;
          workCtx.lineWidth = dyn.thickOutline ? 3.0 : 1.6;
          workCtx.stroke();
        }
        workCtx.restore();
      }
    }

    // 3. Primary MilkDrop Waveform
    if (waveA > 0.002) {
      this.drawWave(
        workCtx,
        w,
        h,
        waveFloats,
        waveMode,
        waveMystery,
        effectiveWaveScale,
        waveX,
        waveY,
        `rgba(${waveR}, ${waveG}, ${waveB}, ${waveA})`,
        timeSec,
        {
          dots: waveDots,
          thick: waveThick,
          additive: waveAdditive,
        }
      );
    }

    // 4. Custom Waves (supports bSpectrum, sep, smoothing, and zero-alpha gap skipping)
    for (const cw of this.currentPreset.customWaves) {
      if (!cw.enabled) continue;
      const points = this.evaluator.evaluateCustomWavePoints(cw.index, waveFloats, 512, freqBytes);
      if (points && points.length > 0) {
        workCtx.save();
        if (cw.additive) workCtx.globalCompositeOperation = 'lighter';
        if (cw.useDots) {
          const dotSize = cw.drawThick ? 3.2 : 1.8;
          for (let i = 0; i < points.length; i++) {
            const pt = points[i];
            if (pt.a <= 0.003) continue;
            workCtx.fillStyle = `rgba(${Math.round(pt.r * 255)}, ${Math.round(pt.g * 255)}, ${Math.round(pt.b * 255)}, ${pt.a})`;
            workCtx.fillRect(pt.x * w - dotSize * 0.5, (1 - pt.y) * h - dotSize * 0.5, dotSize, dotSize);
          }
        } else {
          workCtx.lineWidth = cw.drawThick ? 2.6 : 1.6;
          for (let i = 1; i < points.length; i++) {
            const prev = points[i - 1];
            const cur = points[i];
            if (prev.a <= 0.003 || cur.a <= 0.003) continue;
            workCtx.beginPath();
            workCtx.moveTo(prev.x * w, (1 - prev.y) * h);
            workCtx.lineTo(cur.x * w, (1 - cur.y) * h);
            const segA = (prev.a + cur.a) * 0.5;
            workCtx.strokeStyle = `rgba(${Math.round(cur.r * 255)}, ${Math.round(cur.g * 255)}, ${Math.round(cur.b * 255)}, ${segA})`;
            workCtx.stroke();
          }
        }
        workCtx.restore();
      } else {
        this.drawWave(
          workCtx,
          w,
          h,
          waveFloats,
          (cw.index + 2) % 7,
          0,
          effectiveWaveScale * 0.85,
          w / 2,
          h / 2,
          `rgba(${Math.round(clamp(cw.r, 0, 1) * 255)}, ${Math.round(clamp(cw.g, 0, 1) * 255)}, ${Math.round(clamp(cw.b, 0, 1) * 255)}, ${clamp(cw.a, 0, 1)})`,
          timeSec + cw.index,
          { dots: cw.useDots, thick: cw.drawThick, additive: cw.additive }
        );
      }
    }

    // Copy un-graded work buffer to prevCanvas for clean next-frame feedback
    prevCtx.clearRect(0, 0, w, h);
    prevCtx.drawImage(this.workCanvas, 0, 0);

    // 5. Final Screen Composite Pass (Video Echo, HLSL comp hints, gammaAdj, brighten/darken/invert/solarize, brightness)
    targetCtx.save();
    targetCtx.clearRect(0, 0, targetCanvas.width, targetCanvas.height);

    const gammaGain = gammaAdj > 1.0 ? 1 + (gammaAdj - 1) * 0.25 : Math.pow(gammaAdj, 0.5);
    const brightGain = brighten ? 1.18 : darken ? 0.82 : 1.0;
    const compGain = this.currentPreset.shaderHints.outputMultiplier;
    const totalBrightPct = Math.round(clamp(opts.brightness * gammaGain * brightGain * compGain, 0.25, 2.5) * 100);
    const filterParts = [`brightness(${totalBrightPct}%)`];
    if (invert) filterParts.push('invert(100%)');
    if (this.currentPreset.shaderHints.hasEdgeGlow) filterParts.push('contrast(135%)');
    targetCtx.filter = filterParts.join(' ');
    targetCtx.drawImage(this.workCanvas, 0, 0, targetCanvas.width, targetCanvas.height);
    targetCtx.filter = 'none';

    if (this.currentPreset.shaderHints.hasMirrorX) {
      targetCtx.save();
      targetCtx.globalAlpha = 0.55;
      targetCtx.globalCompositeOperation = 'screen';
      targetCtx.translate(targetCanvas.width, 0);
      targetCtx.scale(-1, 1);
      targetCtx.drawImage(this.workCanvas, 0, 0, targetCanvas.width, targetCanvas.height);
      targetCtx.restore();
    }

    if (echoAlpha > 0.002) {
      targetCtx.save();
      targetCtx.globalAlpha = echoAlpha * 0.75;
      targetCtx.globalCompositeOperation = 'lighter';
      targetCtx.translate(targetCanvas.width * 0.5, targetCanvas.height * 0.5);
      const sxFlip = echoOrient === 1 || echoOrient === 3 ? -1 : 1;
      const syFlip = echoOrient === 2 || echoOrient === 3 ? -1 : 1;
      targetCtx.scale(echoZoom * sxFlip, echoZoom * syFlip);
      targetCtx.translate(-targetCanvas.width * 0.5, -targetCanvas.height * 0.5);
      targetCtx.drawImage(this.workCanvas, 0, 0, targetCanvas.width, targetCanvas.height);
      targetCtx.restore();
    }

    if (solarize) {
      targetCtx.save();
      targetCtx.globalCompositeOperation = 'difference';
      targetCtx.fillStyle = 'rgba(128, 128, 128, 0.65)';
      targetCtx.fillRect(0, 0, targetCanvas.width, targetCanvas.height);
      targetCtx.restore();
    }

    targetCtx.restore();

    return this.metrics;
  }

  private drawPerPixelWarpCanvas(
    workCtx: CanvasRenderingContext2D,
    w: number,
    h: number,
    timeSec: number
  ): void {
    const cols = 12;
    const rows = 9;
    const cellW = w / cols;
    const cellH = h / rows;
    const aspect = h / Math.max(1, w);
    this.evaluator.beginPerPixelPass();

    for (let r = 0; r < rows; r++) {
      for (let c = 0; c < cols; c++) {
        const xNorm = (c + 0.5) / cols;
        const yNorm = (r + 0.5) / rows;
        const dxC = xNorm - 0.5;
        const dyC = (yNorm - 0.5) * aspect;
        const rad = Math.hypot(dxC, dyC) * 2.0;
        const ang = Math.atan2(dyC, dxC);

        this.evaluator.evaluatePerPixel(xNorm, yNorm, rad, ang, this.perPixelScratch);
        const pZoom = clamp(this.perPixelScratch[0], 0.25, 4.0);
        const pZoomExp = clamp(this.perPixelScratch[1], 0.1, 8.0);
        const pRot = clamp(this.perPixelScratch[2], -3.14, 3.14);
        const pCx = clamp(this.perPixelScratch[3], -1.0, 2.0);
        const pCy = clamp(this.perPixelScratch[4], -1.0, 2.0);
        const pDx = clamp(this.perPixelScratch[5], -0.5, 0.5);
        const pDy = clamp(this.perPixelScratch[6], -0.5, 0.5);
        const pSx = clamp(this.perPixelScratch[7], 0.25, 4.0);
        const pSy = clamp(this.perPixelScratch[8], 0.25, 4.0);
        const pWarp = clamp(this.perPixelScratch[9], 0, 4.0);

        const effZoom = Math.pow(pZoom, Math.pow(pZoomExp, rad * 2.0 - 1.0));
        const invZoom = 1 / Math.max(0.25, effZoom);
        const px = ((xNorm - pCx) / Math.max(0.25, pSx)) * invZoom;
        const py = ((yNorm - pCy) / Math.max(0.25, pSy)) * invZoom;
        const cosR = Math.cos(pRot);
        const sinR = Math.sin(pRot);
        let srcNormX = px * cosR - py * sinR + pCx - pDx;
        let srcNormY = px * sinR + py * cosR + pCy - pDy;
        if (pWarp > 0.0001) {
          const t = timeSec * this.currentPreset.warpAnimSpeed * 0.45;
          const ws = this.currentPreset.warpScale * 4.0;
          srcNormX += Math.sin(srcNormY * ws + t) * Math.cos(srcNormX * ws * 0.7 - t * 0.8) * (pWarp * 0.012);
          srcNormY += Math.cos(srcNormX * ws - t * 0.9) * Math.sin(srcNormY * ws * 0.7 + t * 0.7) * (pWarp * 0.012);
        }

        const srcW = clamp(cellW * invZoom * 1.15, 4, w);
        const srcH = clamp(cellH * invZoom * 1.15, 4, h);
        const sxPx = clamp(srcNormX * w - srcW * 0.5, 0, w - srcW);
        const syPx = clamp(srcNormY * h - srcH * 0.5, 0, h - srcH);
        workCtx.drawImage(
          this.prevCanvas,
          sxPx,
          syPx,
          srcW,
          srcH,
          c * cellW,
          r * cellH,
          cellW + 0.75,
          cellH + 0.75
        );
      }
    }
  }

  private drawBorderCanvas(
    ctx: CanvasRenderingContext2D,
    w: number,
    h: number,
    size: number,
    r: number,
    g: number,
    b: number,
    a: number,
    isInner: boolean
  ): void {
    const alpha = clamp(a, 0, 1);
    const sz = clamp(size, 0, 0.5);
    if (alpha <= 0.002 || sz <= 0.0005) return;
    const thickX = Math.max(1, sz * w);
    const thickY = Math.max(1, sz * h);
    const padX = isInner ? w * 0.02 : 0;
    const padY = isInner ? h * 0.02 : 0;
    ctx.save();
    ctx.fillStyle = `rgba(${Math.round(clamp(r, 0, 1) * 255)}, ${Math.round(clamp(g, 0, 1) * 255)}, ${Math.round(clamp(b, 0, 1) * 255)}, ${alpha})`;
    ctx.fillRect(padX, padY, w - padX * 2, thickY);
    ctx.fillRect(padX, h - padY - thickY, w - padX * 2, thickY);
    ctx.fillRect(padX, padY + thickY, thickX, h - (padY + thickY) * 2);
    ctx.fillRect(w - padX - thickX, padY + thickY, thickX, h - (padY + thickY) * 2);
    ctx.restore();
  }

  private drawWave(
    ctx: CanvasRenderingContext2D,
    w: number,
    h: number,
    waveFloats: Float32Array,
    mode: number,
    waveMystery: number,
    waveScale: number,
    cx: number,
    cy: number,
    strokeStyle: string,
    timeSec: number,
    style: { dots: boolean; thick: boolean; additive: boolean }
  ): void {
    const count = 256;
    const step = Math.max(1, Math.floor(waveFloats.length / count));
    const minDim = Math.min(w, h);

    ctx.save();
    if (style.additive) {
      ctx.globalCompositeOperation = 'lighter';
    }
    ctx.strokeStyle = strokeStyle;
    ctx.fillStyle = strokeStyle;
    ctx.lineWidth = style.thick ? 3.2 : 2.0;

    if (!style.dots) {
      ctx.beginPath();
    }

    const dotSize = style.thick ? 3.2 : 2.0;
    for (let i = 0; i < count; i++) {
      const idx = Math.min(waveFloats.length - 1, i * step);
      const sample = (waveFloats[idx] ?? 0) * waveScale;
      const t = i / (count - 1);
      let x = 0;
      let y = 0;

      if (mode === 0) {
        const theta = t * Math.PI * 2 + timeSec * 0.25 + waveMystery * 1.5;
        const r = minDim * clamp(0.24 + sample * 0.16, 0.04, 0.48);
        x = cx + Math.cos(theta) * r;
        y = cy + Math.sin(theta) * r;
      } else if (mode === 1) {
        const idx2 = (idx + 64) % waveFloats.length;
        const s2 = (waveFloats[idx2] ?? 0) * waveScale;
        x = cx + clamp(sample * 0.35, -0.45, 0.45) * w;
        y = cy + clamp(s2 * 0.35, -0.45, 0.45) * h;
      } else if (mode === 2) {
        const theta = t * Math.PI * 2 * (1 + Math.abs(waveMystery));
        const r = minDim * clamp(0.18 + Math.abs(sample) * 0.28, 0.04, 0.48);
        x = cx + Math.cos(theta) * r;
        y = cy + Math.sin(theta) * r;
      } else if (mode === 3) {
        x = w * (0.04 + t * 0.92);
        y = cy + sample * h * 0.3 + (t - 0.5) * waveMystery * h * 0.2;
      } else if (mode === 4) {
        x = w * (0.06 + t * 0.88);
        y = cy + sample * h * 0.28 + Math.sin(t * 6.28 + timeSec + waveMystery * 3.14) * h * 0.03;
      } else if (mode === 5) {
        const idx2 = (idx + 96) % waveFloats.length;
        const s2 = (waveFloats[idx2] ?? 0) * waveScale;
        const theta = t * Math.PI * 4 + timeSec * 0.35 + waveMystery * 2.0;
        const rad = minDim * clamp(0.14 + Math.abs(sample + s2) * 0.2, 0.04, 0.46);
        x = cx + Math.cos(theta) * rad;
        y = cy + Math.sin(theta) * rad;
      } else {
        x = w * (0.04 + t * 0.92);
        y = cy + sample * h * 0.32;
      }

      if (style.dots) {
        ctx.fillRect(x - dotSize * 0.5, y - dotSize * 0.5, dotSize, dotSize);
      } else if (i === 0) {
        ctx.moveTo(x, y);
      } else {
        ctx.lineTo(x, y);
      }
    }

    if (!style.dots) {
      ctx.stroke();
    }
    ctx.restore();
  }
}
