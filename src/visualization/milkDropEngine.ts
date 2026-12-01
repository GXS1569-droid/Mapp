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
  waveR: number;
  waveG: number;
  waveB: number;
  waveX: number;
  waveY: number;
  warpAnimSpeed: number;
  warpScale: number;
  zoom: number;
  rot: number;
  cx: number;
  cy: number;
  dx: number;
  dy: number;
  warp: number;
  sx: number;
  sy: number;
  darkenCenter: boolean;
  brighten: boolean;
  darken: boolean;
  invert: boolean;
  solarize: boolean;
  videoEchoAlpha: number;
  videoEchoZoom: number;
  videoEchoOrientation: number;
  motionVectorsAlpha: number;
  outerBorderAlpha: number;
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

function numOr(raw: string | undefined, def: number): number {
  if (raw === undefined) return def;
  const parsed = Number.parseFloat(raw);
  return Number.isFinite(parsed) ? parsed : def;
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
  if (!rawContent || !rawContent.trim()) return [];

  const beginRegex = /^=+\s*BEGIN\s+PRESET:\s*(.+?)\s*=+$/i;
  const endRegex = /^=+\s*END\s+PRESET:\s*(.+?)\s*=+$/i;

  const lines = rawContent.split(/\r?\n/);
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
      rawMilk: rawContent,
      fromContainer: false,
    },
  ];
}

export function parseMilkDropPreset(
  rawContent: string,
  fallbackName = 'Imported Preset',
  fallbackAuthor = 'Unknown'
): ParsedMilkDropPreset | null {
  if (!rawContent || !rawContent.trim()) return null;

  const lines = rawContent
    .split(/\r?\n/)
    .map((l) => l.trim())
    .filter((l) => l.length > 0 && !l.startsWith('//') && !l.startsWith('#'));

  const hasHeader = lines.some(
    (l) =>
      /^\[preset/i.test(l) ||
      /^fDecay=/i.test(l) ||
      /^zoom=/i.test(l) ||
      /^nWaveMode=/i.test(l) ||
      /^per_frame_/i.test(l)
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

    const waveMatch = lower.match(/^wave_([0-3])_(init|per_frame|per_point)(\d+)$/);
    const shapeMatch = lower.match(/^shape_([0-3])_per_frame(\d+)$/);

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
      const lineNum = Number.parseInt(shapeMatch[2], 10);
      if (value) shapeFrameEq[sIdx].push([lineNum, value]);
    } else {
      scalars[lower] = value;
    }
  }

  const sortEq = (arr: [number, string][]): string[] =>
    arr.sort((a, b) => a[0] - b[0]).map((e) => e[1]);

  const customWaves: ParsedCustomWave[] = [];
  const customShapes: ParsedCustomShape[] = [];
  for (let idx = 0; idx <= 3; idx++) {
    if (numOr(scalars[`wavecode_${idx}_enabled`], 0) >= 0.5) {
      customWaves.push({
        index: idx,
        enabled: true,
        samples: clamp(Math.round(numOr(scalars[`wavecode_${idx}_samples`], 256)), 16, 512),
        sep: clamp(Math.round(numOr(scalars[`wavecode_${idx}_sep`], 0)), 0, 256),
        spectrum: Math.round(numOr(scalars[`wavecode_${idx}_bspectrum`], 0)) !== 0,
        useDots: Math.round(numOr(scalars[`wavecode_${idx}_busedots`], 0)) !== 0,
        drawThick: Math.round(numOr(scalars[`wavecode_${idx}_bdrawthick`], 0)) !== 0,
        additive: Math.round(numOr(scalars[`wavecode_${idx}_badditive`], 0)) !== 0,
        scaling: clamp(numOr(scalars[`wavecode_${idx}_scaling`], 1.0), 0.05, 16.0),
        smoothing: clamp(numOr(scalars[`wavecode_${idx}_smoothing`], 0.5), 0, 0.99),
        r: clamp(numOr(scalars[`wavecode_${idx}_r`], 0.9), 0, 1),
        g: clamp(numOr(scalars[`wavecode_${idx}_g`], 0.9), 0, 1),
        b: clamp(numOr(scalars[`wavecode_${idx}_b`], 0.9), 0, 1),
        a: clamp(numOr(scalars[`wavecode_${idx}_a`], 0.8), 0, 1),
        initEquations: sortEq(waveInitEq[idx]),
        perFrameEquations: sortEq(waveFrameEq[idx]),
        perPointEquations: sortEq(wavePointEq[idx]),
      });
    }
    if (numOr(scalars[`shapecode_${idx}_enabled`], 0) >= 0.5) {
      customShapes.push({
        index: idx,
        enabled: true,
        sides: clamp(Math.round(numOr(scalars[`shapecode_${idx}_sides`], 16)), 3, 100),
        additive: Math.round(numOr(scalars[`shapecode_${idx}_additive`], 0)) !== 0,
        thickOutline: Math.round(numOr(scalars[`shapecode_${idx}_thickoutline`], 0)) !== 0,
        textured: Math.round(numOr(scalars[`shapecode_${idx}_textured`], 0)) !== 0,
        numInst: clamp(Math.round(numOr(scalars[`shapecode_${idx}_num_inst`], 1)), 1, 64),
        radius: clamp(numOr(scalars[`shapecode_${idx}_rad`], 0.25), 0.01, 2.0),
        ang: numOr(scalars[`shapecode_${idx}_ang`], 0),
        x: clamp(numOr(scalars[`shapecode_${idx}_x`], 0.5), 0, 1),
        y: clamp(numOr(scalars[`shapecode_${idx}_y`], 0.5), 0, 1),
        r: clamp(numOr(scalars[`shapecode_${idx}_r`], 0.3), 0, 1),
        g: clamp(numOr(scalars[`shapecode_${idx}_g`], 0.8), 0, 1),
        b: clamp(numOr(scalars[`shapecode_${idx}_b`], 1.0), 0, 1),
        a: clamp(numOr(scalars[`shapecode_${idx}_a`], 0.6), 0, 1),
        r2: clamp(numOr(scalars[`shapecode_${idx}_r2`], 0.0), 0, 1),
        g2: clamp(numOr(scalars[`shapecode_${idx}_g2`], 0.0), 0, 1),
        b2: clamp(numOr(scalars[`shapecode_${idx}_b2`], 0.0), 0, 1),
        a2: clamp(numOr(scalars[`shapecode_${idx}_a2`], 0.0), 0, 1),
        borderR: clamp(numOr(scalars[`shapecode_${idx}_border_r`], 1.0), 0, 1),
        borderG: clamp(numOr(scalars[`shapecode_${idx}_border_g`], 1.0), 0, 1),
        borderB: clamp(numOr(scalars[`shapecode_${idx}_border_b`], 1.0), 0, 1),
        borderA: clamp(numOr(scalars[`shapecode_${idx}_border_a`], 0.0), 0, 1),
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
  const waveDots = Math.round(numOr(scalars.bwavedots, 0)) !== 0;
  const waveThick = Math.round(numOr(scalars.bwavethick, 0)) !== 0;
  const additiveWaves = Math.round(numOr(scalars.badditivewaves, 0)) !== 0;
  const modWaveAlphaByVolume = Math.round(numOr(scalars.bmodwavealphabyvolume, 0)) !== 0;
  const brighten = Math.round(numOr(scalars.bbrighten, 0)) !== 0;
  const darken = Math.round(numOr(scalars.bdarken, 0)) !== 0;
  const videoEchoAlpha = clamp(numOr(scalars.fvideoechoalpha, 0), 0, 1);
  const videoEchoZoom = clamp(numOr(scalars.fvideoechozoom, 1.0), 0.25, 4.0);
  const videoEchoOrientation = clamp(Math.round(numOr(scalars.nvideoechoorientation, 0)), 0, 3);
  const motionVectorsAlpha = clamp(numOr(scalars.mv_a, 0), 0, 1);
  const outerBorderAlpha = clamp(numOr(scalars.ob_a, 0), 0, 1);
  const innerBorderAlpha = clamp(numOr(scalars.ib_a, 0), 0, 1);

  const usesMotionVectors =
    motionVectorsAlpha > 0.001 || perFrameSorted.some((l) => /\bmv_a\s*=/.test(l.toLowerCase()));
  const hasTexturedShapes = customShapes.some((s) => s.textured);
  const hasCustomWaveEq = customWaves.some(
    (w) => w.initEquations.length + w.perFrameEquations.length + w.perPointEquations.length > 0
  );
  const hasCustomShapeEq = customShapes.some((s) => s.perFrameEquations.length > 0);
  const hasHlslShaders = warpShaderSorted.length > 0 || compShaderSorted.length > 0;

  const supportedFeatures: string[] = ['Core warp/zoom/rot/decay feedback & color grading'];
  if (perFrameSorted.length > 0 || perInitSorted.length > 0) {
    supportedFeatures.push(
      `Per-frame EEL equations (${perFrameSorted.length} frame, ${perInitSorted.length} init)`
    );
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
      `Custom shapes (${customShapes.length} active${hasCustomShapeEq ? ' with per-frame EEL' : ''})`
    );
  }

  const partialFeatures: string[] = [];
  if (warpShaderSorted.length > 0) {
    partialFeatures.push(
      `HLSL warp_ PS2 shader (${warpShaderSorted.length} lines) -> GLSL/Canvas feedback warp approximation`
    );
  }
  if (compShaderSorted.length > 0) {
    partialFeatures.push(
      `HLSL comp_ PS2 shader (${compShaderSorted.length} lines) -> standard gamma/composite fallback`
    );
  }
  if (perPixelSorted.length > 0) {
    partialFeatures.push(
      `Per-pixel equations (${perPixelSorted.length} lines) -> uniform warp approximation`
    );
  }
  if (hasTexturedShapes) {
    partialFeatures.push('Textured custom shapes (shapecode_textured=1) -> untextured gradient fill/outline');
  }
  if (darken) {
    partialFeatures.push('bDarken=1 -> approximated via gamma/decay scaling');
  }

  const unsupportedFeatures: string[] = [];
  if (shaderBuiltinRefs.has('GetBlur')) {
    unsupportedFeatures.push('Multi-tap shader blur (GetBlur1/GetBlur2) not available in feedback fallback');
  }
  if (shaderBuiltinRefs.has('sampler_noise')) {
    unsupportedFeatures.push('HLSL noise samplers (sampler_noise_lq/mq/hq) ignored without HLSL transpiler');
  }
  if (textureRefs.size > 0) {
    unsupportedFeatures.push(`External preset textures (${Array.from(textureRefs).join(', ')})`);
  }
  if (videoEchoAlpha > 0.001) {
    unsupportedFeatures.push(
      `Video echo overlay (fVideoEchoAlpha=${videoEchoAlpha.toFixed(2)}, orientation=${videoEchoOrientation})`
    );
  }
  if (usesMotionVectors) {
    unsupportedFeatures.push('Motion vectors overlay (mv_a / nMotionVectorsX/Y)');
  }
  if (outerBorderAlpha > 0.001 || innerBorderAlpha > 0.001) {
    unsupportedFeatures.push('Preset borders (ob_a / ib_a)');
  }
  if (brighten) {
    unsupportedFeatures.push('bBrighten=1 post-filter');
  }

  const notes: string[] = [...partialFeatures, ...unsupportedFeatures];
  const compatibility: MilkDropCompatibilityStatus =
    partialFeatures.length > 0 || unsupportedFeatures.length > 0
      ? 'PARTIAL_SHADER_FALLBACK'
      : 'FULL_MILKDROP_CORE';

  return {
    name: scalars.name?.trim() || fallbackName,
    author: scalars.author?.trim() || fallbackAuthor,
    decay: clamp(numOr(scalars.fdecay, 0.98), 0.5, 1.0),
    gammaAdj: clamp(numOr(scalars.fgammaadj, 1.0), 0.4, 3.0),
    waveAlpha: clamp(numOr(scalars.fwavealpha, 0.85), 0, 100.0),
    waveScale: clamp(numOr(scalars.fwavescale, 1.0), 0.005, 32.0),
    waveMode,
    waveDots,
    waveThick,
    additiveWaves,
    modWaveAlphaByVolume,
    modWaveAlphaStart: clamp(numOr(scalars.fmodwavealphastart, 0.75), 0, 4.0),
    modWaveAlphaEnd: clamp(numOr(scalars.fmodwavealphaend, 0.95), 0, 4.0),
    waveR: clamp(numOr(scalars.wave_r, 0.34), 0, 1.5),
    waveG: clamp(numOr(scalars.wave_g, 0.8), 0, 1.5),
    waveB: clamp(numOr(scalars.wave_b, 0.95), 0, 1.5),
    waveX: clamp(numOr(scalars.wave_x, 0.5), 0, 1),
    waveY: clamp(numOr(scalars.wave_y, 0.5), 0, 1),
    warpAnimSpeed: clamp(numOr(scalars.fwarpanimspeed, 1.0), 0.1, 8.0),
    warpScale: clamp(numOr(scalars.fwarpscale, 1.33), 0.1, 8.0),
    zoom: clamp(numOr(scalars.zoom, 1.01), 0.75, 1.35),
    rot: clamp(numOr(scalars.rot, 0.0), -0.4, 0.4),
    cx: clamp(numOr(scalars.cx, 0.5), -0.5, 1.5),
    cy: clamp(numOr(scalars.cy, 0.5), -0.5, 1.5),
    dx: clamp(numOr(scalars.dx, 0.0), -0.25, 0.25),
    dy: clamp(numOr(scalars.dy, 0.0), -0.25, 0.25),
    warp: clamp(numOr(scalars.warp, 0.01), 0, 2.0),
    sx: clamp(numOr(scalars.sx, 1.0), 0.75, 1.35),
    sy: clamp(numOr(scalars.sy, 1.0), 0.75, 1.35),
    darkenCenter: Math.round(numOr(scalars.bdarkencenter, 0)) !== 0,
    brighten,
    darken,
    invert: Math.round(numOr(scalars.binvert, 0)) !== 0,
    solarize: Math.round(numOr(scalars.bsolarize, 0)) !== 0,
    videoEchoAlpha,
    videoEchoZoom,
    videoEchoOrientation,
    motionVectorsAlpha,
    outerBorderAlpha,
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
    missingTextureRefs: Array.from(textureRefs),
    supportedFeatures,
    partialFeatures,
    unsupportedFeatures,
    compatibility,
    compatibilityNote:
      notes.length === 0
        ? 'Core .milk parameters, waveforms & per-frame equations'
        : notes.join(' · '),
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
// Pre-compiled EEL Expression AST (fast enough for 4x512 wave_per_point/frame)
// ============================================================================

type ExprNode =
  | { kind: 'num'; v: number }
  | { kind: 'var'; name: string }
  | { kind: 'unary'; op: '-' | '+' | '!'; right: ExprNode }
  | { kind: 'bin'; op: string; left: ExprNode; right: ExprNode }
  | { kind: 'call'; fn: string; args: ExprNode[] };

export interface CompiledStatement {
  target: string;
  expr: ExprNode;
}

class AstCompiler {
  private pos = 0;
  constructor(private readonly src: string) {}

  compile(): ExprNode {
    return this.parseOr();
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

  private matchTwo(two: string): boolean {
    this.skipWs();
    if (this.src.slice(this.pos, this.pos + 2) === two) {
      this.pos += 2;
      return true;
    }
    return false;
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
      const v = this.parseOr();
      this.match(')');
      return v;
    }

    const ch = this.src[this.pos];
    if (/[0-9.]/.test(ch)) {
      const start = this.pos;
      while (this.pos < this.src.length && /[0-9.]/.test(this.src[this.pos])) this.pos++;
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
          args.push(this.parseOr());
          while (this.match(',')) {
            args.push(this.parseOr());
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

function findAssignIndex(stmt: string): number {
  for (let i = 0; i < stmt.length; i++) {
    if (stmt[i] === '=') {
      const prev = i > 0 ? stmt[i - 1] : ' ';
      const next = i + 1 < stmt.length ? stmt[i + 1] : ' ';
      if (prev !== '!' && prev !== '<' && prev !== '>' && prev !== '=' && next !== '=') {
        return i;
      }
    }
  }
  return -1;
}

export function compileEelBlock(lines: string[]): CompiledStatement[] {
  const compiled: CompiledStatement[] = [];
  for (const line of lines) {
    const cleaned = line.split('//')[0].trim();
    if (!cleaned) continue;
    for (const stmt of cleaned.split(';')) {
      const trimmed = stmt.trim();
      if (!trimmed) continue;
      const eqIdx = findAssignIndex(trimmed);
      if (eqIdx > 0) {
        const target = trimmed.slice(0, eqIdx).trim().toLowerCase();
        const rhs = trimmed.slice(eqIdx + 1).trim();
        if (target && rhs) {
          compiled.push({ target, expr: new AstCompiler(rhs).compile() });
        }
      }
    }
  }
  return compiled;
}

function evalNode(node: ExprNode, vars: Record<string, number>): number {
  switch (node.kind) {
    case 'num':
      return node.v;
    case 'var':
      return vars[node.name] ?? 0;
    case 'unary': {
      const r = evalNode(node.right, vars);
      if (node.op === '-') return -r;
      if (node.op === '!') return r === 0 ? 1 : 0;
      return r;
    }
    case 'bin': {
      const l = evalNode(node.left, vars);
      const r = evalNode(node.right, vars);
      switch (node.op) {
        case '+':
          return l + r;
        case '-':
          return l - r;
        case '*':
          return l * r;
        case '/':
          return Math.abs(r) < 1e-9 ? 0 : l / r;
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
      const a = node.args.length > 0 ? evalNode(node.args[0], vars) : 0;
      const b = node.args.length > 1 ? evalNode(node.args[1], vars) : 0;
      const c = node.args.length > 2 ? evalNode(node.args[2], vars) : 0;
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
        case 'min':
          return Math.min(a, b);
        case 'max':
          return Math.max(a, b);
        case 'clamp':
          return clamp(a, Math.min(b, c), Math.max(b, c));
        case 'int':
          return Math.floor(a);
        case 'sign':
          return Math.sign(a);
        case 'if':
          return Math.abs(a) > 1e-9 ? b : c;
        case 'bor':
          return a !== 0 || b !== 0 ? 1 : 0;
        case 'band':
          return a !== 0 && b !== 0 ? 1 : 0;
        case 'bnot':
          return a === 0 ? 1 : 0;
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
  vars: Record<string, number>
): void {
  for (let i = 0; i < statements.length; i++) {
    const st = statements[i];
    const val = evalNode(st.expr, vars);
    if (Number.isFinite(val)) {
      vars[st.target] = clamp(val, -1e6, 1e6);
    }
  }
}

interface CompiledCustomWaveRuntime {
  wave: ParsedCustomWave;
  vars: Record<string, number>;
  initStmts: CompiledStatement[];
  perFrameStmts: CompiledStatement[];
  perPointStmts: CompiledStatement[];
}

interface CompiledCustomShapeRuntime {
  shape: ParsedCustomShape;
  vars: Record<string, number>;
  perFrameStmts: CompiledStatement[];
}

export class MilkDropExpressionEvaluator {
  vars: Record<string, number> = {};
  private initStmts: CompiledStatement[] = [];
  private frameStmts: CompiledStatement[] = [];
  private waveRuntimes: CompiledCustomWaveRuntime[] = [];
  private shapeRuntimes: CompiledCustomShapeRuntime[] = [];

  reset(preset: ParsedMilkDropPreset): void {
    this.vars = {
      decay: preset.decay,
      gamma: preset.gammaAdj,
      wave_a: preset.waveAlpha,
      wave_scale: preset.waveScale,
      wave_mode: preset.waveMode,
      wave_r: preset.waveR,
      wave_g: preset.waveG,
      wave_b: preset.waveB,
      wave_x: preset.waveX,
      wave_y: preset.waveY,
      wave_mystery: 0,
      zoom: preset.zoom,
      rot: preset.rot,
      cx: preset.cx,
      cy: preset.cy,
      dx: preset.dx,
      dy: preset.dy,
      warp: preset.warp,
      sx: preset.sx,
      sy: preset.sy,
      mv_a: preset.motionVectorsAlpha,
      mv_r: 1,
      mv_g: 1,
      mv_b: 1,
      pi: Math.PI,
    };
    for (let i = 1; i <= 32; i++) {
      this.vars[`q${i}`] = 0;
    }

    this.initStmts = compileEelBlock(preset.initEquations);
    this.frameStmts = compileEelBlock(preset.perFrameEquations);
    executeCompiledBlock(this.initStmts, this.vars);

    this.waveRuntimes = preset.customWaves.map((w) => {
      const wVars: Record<string, number> = {
        pi: Math.PI,
        r: w.r,
        g: w.g,
        b: w.b,
        a: w.a,
      };
      for (let t = 1; t <= 8; t++) wVars[`t${t}`] = 0;
      const initStmts = compileEelBlock(w.initEquations);
      executeCompiledBlock(initStmts, wVars);
      return {
        wave: w,
        vars: wVars,
        initStmts,
        perFrameStmts: compileEelBlock(w.perFrameEquations),
        perPointStmts: compileEelBlock(w.perPointEquations),
      };
    });

    this.shapeRuntimes = preset.customShapes.map((s) => ({
      shape: s,
      vars: { pi: Math.PI },
      perFrameStmts: compileEelBlock(s.perFrameEquations),
    }));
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
    this.vars.decay = preset.decay;
    this.vars.wave_a = preset.waveAlpha;
    this.vars.wave_r = preset.waveR;
    this.vars.wave_g = preset.waveG;
    this.vars.wave_b = preset.waveB;
    this.vars.wave_x = preset.waveX;
    this.vars.wave_y = preset.waveY;
    this.vars.zoom = preset.zoom;
    this.vars.rot = preset.rot;
    this.vars.cx = preset.cx;
    this.vars.cy = preset.cy;
    this.vars.dx = preset.dx;
    this.vars.dy = preset.dy;
    this.vars.warp = preset.warp;
    this.vars.sx = preset.sx;
    this.vars.sy = preset.sy;

    this.vars.time = timeSec;
    this.vars.frame = frameCount;
    this.vars.fps = fps;
    this.vars.bass = bass;
    this.vars.mid = mid;
    this.vars.treb = treb;
    this.vars.bass_att = bassAtt;
    this.vars.mid_att = midAtt;
    this.vars.treb_att = trebAtt;

    executeCompiledBlock(this.frameStmts, this.vars);
  }

  evaluateCustomShape(index: number): {
    x: number;
    y: number;
    radius: number;
    ang: number;
    r: number;
    g: number;
    b: number;
    a: number;
    sides: number;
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
    sv.sides = s.sides;
    executeCompiledBlock(rt.perFrameStmts, sv);
    return {
      x: clamp(sv.x, -0.5, 1.5),
      y: clamp(sv.y, -0.5, 1.5),
      radius: clamp(sv.rad, 0.01, 2.0),
      ang: Number.isFinite(sv.ang) ? sv.ang : s.ang,
      r: clamp(sv.r, 0, 1),
      g: clamp(sv.g, 0, 1),
      b: clamp(sv.b, 0, 1),
      a: clamp(sv.a, 0, 1),
      sides: clamp(Math.round(sv.sides), 3, 100),
    };
  }

  evaluateCustomWavePoints(
    index: number,
    waveFloats: Float32Array,
    maxPoints = 256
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

    executeCompiledBlock(rt.perFrameStmts, wv);
    if (rt.perPointStmts.length === 0) return null;

    const count = Math.min(w.samples, maxPoints);
    const out: { x: number; y: number; r: number; g: number; b: number; a: number }[] = [];
    const baseR = wv.r;
    const baseG = wv.g;
    const baseB = wv.b;
    const baseA = wv.a;

    for (let i = 0; i < count; i++) {
      const sampleT = count <= 1 ? 0 : i / (count - 1);
      const sIdx = Math.min(waveFloats.length - 1, Math.floor(sampleT * (waveFloats.length - 1)));
      const sVal = (waveFloats[sIdx] ?? 0) * w.scaling;
      wv.sample = sampleT;
      wv.value1 = sVal;
      wv.value2 = sVal;
      wv.x = sampleT;
      wv.y = 0.5 + sVal * 0.25;
      wv.r = baseR;
      wv.g = baseG;
      wv.b = baseB;
      wv.a = baseA;

      executeCompiledBlock(rt.perPointStmts, wv);

      out.push({
        x: clamp(wv.x, -0.5, 1.5),
        y: clamp(wv.y, -0.5, 1.5),
        r: clamp(wv.r, 0, 1),
        g: clamp(wv.g, 0, 1),
        b: clamp(wv.b, 0, 1),
        a: clamp(wv.a, 0, 1),
      });
    }
    return out;
  }

  evaluateBlock(lines: string[]): void {
    executeCompiledBlock(compileEelBlock(lines), this.vars);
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

    const zoom = clamp(v('zoom', this.currentPreset.zoom), 0.75, 1.35);
    const rot = clamp(v('rot', this.currentPreset.rot), -0.4, 0.4);
    const cx = clamp(v('cx', this.currentPreset.cx), -0.5, 1.5) * w;
    const cy = clamp(v('cy', this.currentPreset.cy), -0.5, 1.5) * h;
    const dx = clamp(v('dx', this.currentPreset.dx), -0.25, 0.25) * w;
    const dy = clamp(v('dy', this.currentPreset.dy), -0.25, 0.25) * h;
    const sx = clamp(v('sx', this.currentPreset.sx), 0.75, 1.35);
    const sy = clamp(v('sy', this.currentPreset.sy), 0.75, 1.35);
    const decay = clamp(v('decay', this.currentPreset.decay), 0.5, 0.998);
    const waveR = Math.round(clamp(v('wave_r', this.currentPreset.waveR) * opts.brightness, 0, 1) * 255);
    const waveG = Math.round(clamp(v('wave_g', this.currentPreset.waveG) * opts.brightness, 0, 1) * 255);
    const waveB = Math.round(clamp(v('wave_b', this.currentPreset.waveB) * opts.brightness, 0, 1) * 255);
    let waveA = clamp(v('wave_a', this.currentPreset.waveAlpha), 0, 1);
    if (this.currentPreset.modWaveAlphaByVolume) {
      const span = Math.max(0.05, this.currentPreset.modWaveAlphaEnd - this.currentPreset.modWaveAlphaStart);
      const volScale = clamp((this.metrics.rms * 2.2 - this.currentPreset.modWaveAlphaStart) / span, 0.15, 1);
      waveA *= volScale;
    }
    const rawWaveScale = clamp(v('wave_scale', this.currentPreset.waveScale), 0.005, 32.0);
    const effectiveWaveScale = Math.min(rawWaveScale, 4.5) * (0.65 + opts.audioSensitivity * 0.55);
    const waveX = clamp(v('wave_x', this.currentPreset.waveX), 0, 1) * w;
    const waveY = clamp(v('wave_y', this.currentPreset.waveY), 0, 1) * h;

    if (!this.touchPressed) {
      this.touchEnergy *= 0.9;
    }

    const workCtx = this.workCanvas.getContext('2d');
    const prevCtx = this.prevCanvas.getContext('2d');
    if (!workCtx || !prevCtx) return this.metrics;

    // 1. Feedback warp pass
    workCtx.save();
    workCtx.fillStyle = '#070a0f';
    workCtx.fillRect(0, 0, w, h);
    workCtx.globalAlpha = decay;
    workCtx.translate(cx + dx, cy + dy);
    workCtx.rotate(rot);
    workCtx.scale(zoom * sx, zoom * sy);
    workCtx.translate(-cx, -cy);
    workCtx.drawImage(this.prevCanvas, 0, 0);
    workCtx.restore();

    if (this.currentPreset.darkenCenter) {
      const grad = workCtx.createRadialGradient(w / 2, h / 2, 4, w / 2, h / 2, w * 0.35);
      grad.addColorStop(0, 'rgba(0,0,0,0.22)');
      grad.addColorStop(1, 'rgba(0,0,0,0)');
      workCtx.fillStyle = grad;
      workCtx.fillRect(0, 0, w, h);
    }

    // Touch ripple glow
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

    // 2. Custom Shapes (evaluating shape_M_per_frame equations when present)
    for (const shape of this.currentPreset.customShapes) {
      if (!shape.enabled) continue;
      const dyn = this.evaluator.evaluateCustomShape(shape.index);
      const sxNorm = dyn ? dyn.x : shape.x;
      const syNorm = dyn ? dyn.y : shape.y;
      const sRad = dyn ? dyn.radius : shape.radius;
      const sAng = dyn ? dyn.ang : shape.ang;
      const sr = dyn ? dyn.r : shape.r;
      const sg = dyn ? dyn.g : shape.g;
      const sb = dyn ? dyn.b : shape.b;
      const sa = dyn ? dyn.a : shape.a;
      const sides = dyn ? dyn.sides : shape.sides;

      const rad = sRad * Math.min(w, h) * 0.5 * (1 + this.metrics.bass * 0.25);
      const scx = sxNorm * w;
      const scy = (1 - syNorm) * h;

      workCtx.save();
      if (shape.additive) workCtx.globalCompositeOperation = 'lighter';
      workCtx.beginPath();
      for (let i = 0; i <= sides; i++) {
        const ang = (i / sides) * Math.PI * 2 + sAng + timeSec * 0.2;
        const px = scx + Math.cos(ang) * rad;
        const py = scy + Math.sin(ang) * rad;
        if (i === 0) workCtx.moveTo(px, py);
        else workCtx.lineTo(px, py);
      }
      workCtx.strokeStyle = `rgba(${Math.round(sr * 255)}, ${Math.round(sg * 255)}, ${Math.round(sb * 255)}, ${sa})`;
      workCtx.lineWidth = shape.thickOutline ? 3.0 : 1.8;
      workCtx.stroke();
      workCtx.restore();
    }

    // 3. MilkDrop Primary Waveform (supports additive, dots, thick, and mode 5)
    if (waveA > 0.002) {
      this.drawWave(
        workCtx,
        w,
        h,
        waveFloats,
        this.currentPreset.waveMode,
        effectiveWaveScale,
        waveX,
        waveY,
        `rgba(${waveR}, ${waveG}, ${waveB}, ${waveA})`,
        timeSec,
        {
          dots: this.currentPreset.waveDots,
          thick: this.currentPreset.waveThick,
          additive: this.currentPreset.additiveWaves,
        }
      );
    }

    // 4. Custom Waves (executes wave_M_init / per_frame / per_point EEL when present)
    for (const cw of this.currentPreset.customWaves) {
      if (!cw.enabled) continue;
      const points = this.evaluator.evaluateCustomWavePoints(cw.index, waveFloats, 256);
      if (points && points.length > 0) {
        workCtx.save();
        if (cw.additive) workCtx.globalCompositeOperation = 'lighter';
        if (cw.useDots) {
          const dotSize = cw.drawThick ? 3.0 : 1.8;
          for (let i = 0; i < points.length; i++) {
            const pt = points[i];
            if (pt.a <= 0.01) continue;
            workCtx.fillStyle = `rgba(${Math.round(pt.r * 255)}, ${Math.round(pt.g * 255)}, ${Math.round(pt.b * 255)}, ${pt.a})`;
            workCtx.fillRect(pt.x * w - dotSize * 0.5, (1 - pt.y) * h - dotSize * 0.5, dotSize, dotSize);
          }
        } else {
          workCtx.lineWidth = cw.drawThick ? 2.6 : 1.6;
          for (let i = 1; i < points.length; i++) {
            const prev = points[i - 1];
            const cur = points[i];
            if (cur.a <= 0.01 && prev.a <= 0.01) continue;
            workCtx.beginPath();
            workCtx.moveTo(prev.x * w, (1 - prev.y) * h);
            workCtx.lineTo(cur.x * w, (1 - cur.y) * h);
            workCtx.strokeStyle = `rgba(${Math.round(cur.r * 255)}, ${Math.round(cur.g * 255)}, ${Math.round(cur.b * 255)}, ${cur.a})`;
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
          effectiveWaveScale * 0.85,
          w / 2,
          h / 2,
          `rgba(${Math.round(cw.r * 255)}, ${Math.round(cw.g * 255)}, ${Math.round(cw.b * 255)}, ${cw.a})`,
          timeSec + cw.index,
          { dots: cw.useDots, thick: cw.drawThick, additive: cw.additive }
        );
      }
    }

    // Copy work -> prev & blit to targetCanvas
    prevCtx.clearRect(0, 0, w, h);
    prevCtx.drawImage(this.workCanvas, 0, 0);

    targetCtx.save();
    const brightPct = Math.round(clamp(opts.brightness, 0.4, 1.6) * 100);
    const filterParts = [`brightness(${brightPct}%)`];
    if (this.currentPreset.invert) filterParts.push('invert(100%)');
    targetCtx.filter = filterParts.join(' ');
    targetCtx.drawImage(this.workCanvas, 0, 0, targetCanvas.width, targetCanvas.height);
    targetCtx.restore();

    return this.metrics;
  }

  private drawWave(
    ctx: CanvasRenderingContext2D,
    w: number,
    h: number,
    waveFloats: Float32Array,
    mode: number,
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
        const theta = t * Math.PI * 2 + timeSec * 0.25;
        const r = minDim * clamp(0.24 + sample * 0.16, 0.04, 0.48);
        x = cx + Math.cos(theta) * r;
        y = cy + Math.sin(theta) * r;
      } else if (mode === 1) {
        const idx2 = (idx + 64) % waveFloats.length;
        const s2 = (waveFloats[idx2] ?? 0) * waveScale;
        x = cx + clamp(sample * 0.35, -0.45, 0.45) * w;
        y = cy + clamp(s2 * 0.35, -0.45, 0.45) * h;
      } else if (mode === 2) {
        const theta = t * Math.PI * 2;
        const r = minDim * clamp(0.18 + Math.abs(sample) * 0.28, 0.04, 0.48);
        x = cx + Math.cos(theta) * r;
        y = cy + Math.sin(theta) * r;
      } else if (mode === 4) {
        x = w * (0.06 + t * 0.88);
        y = cy + sample * h * 0.28 + Math.sin(t * 6.28 + timeSec) * h * 0.03;
      } else if (mode === 5) {
        // MilkDrop Mode 5: Centered double spiral / spectrum cloud
        const idx2 = (idx + 96) % waveFloats.length;
        const s2 = (waveFloats[idx2] ?? 0) * waveScale;
        const theta = t * Math.PI * 4 + timeSec * 0.35;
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
