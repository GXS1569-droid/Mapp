export type ControlMode = 'BASIC' | 'ADVANCED' | 'EXPERT';
export type ThemePreference = 'SYSTEM' | 'LIGHT' | 'DARK';
export type EqualizerTopology = 'GRAPHIC' | 'PARAMETRIC';
export type ParametricFilterType =
  | 'PEAKING'
  | 'LOW_SHELF'
  | 'HIGH_SHELF'
  | 'LOW_PASS'
  | 'HIGH_PASS'
  | 'BAND_PASS'
  | 'NOTCH';
export type EqChannelAssignment = 'STEREO_LINKED' | 'LEFT_ONLY' | 'RIGHT_ONLY';
export type ReverbPreset = 'NONE' | 'SMALL_ROOM' | 'STUDIO' | 'CONCERT_HALL' | 'PLATE' | 'CUSTOM';
export type CompressorDetectorMode = 'PEAK' | 'RMS';
export type AudioOutputRouting = 'AUTO' | 'AUDIO_TRACK' | 'AAUDIO';
export type VisualizerQuality = 'LOW' | 'MEDIUM' | 'HIGH' | 'ULTRA';
export type MilkDropCompatibilityStatus =
  | 'FULL_MILKDROP_CORE'
  | 'PARTIAL_SHADER_FALLBACK'
  | 'INCOMPATIBLE';
export type ScreenDestination =
  | 'dashboard'
  | 'player'
  | 'equalizer'
  | 'effects'
  | 'visualizer'
  | 'settings';

export interface GraphicEqBand {
  index: number;
  centerFrequencyHz: number;
  gainDb: number;
  enabled?: boolean;
}

export interface ParametricEqBand {
  id: string;
  enabled: boolean;
  frequencyHz: number;
  gainDb: number;
  qFactor: number;
  filterType: ParametricFilterType;
  channel: EqChannelAssignment;
}

export interface EqualizerState {
  enabled: boolean;
  topology: EqualizerTopology;
  preampDb: number;
  bassDb: number;
  trebleDb: number;
  gainRangeDb: number;
  stereoLinkEnabled: boolean;
  graphicBands: GraphicEqBand[];
  parametricBands: ParametricEqBand[];
  selectedParametricBandId: string;
  activePresetId: string | null;
}

export interface AudioEffectsState {
  effectsMasterEnabled: boolean;
  preampDb: number;
  outputGainDb: number;

  // Bass & Treble Enhancement
  bassBoostEnabled: boolean;
  bassBoostStrength: number;
  bassCenterFreqHz: number;
  trebleBoostEnabled: boolean;
  trebleBoostStrength: number;
  trebleCenterFreqHz: number;

  // Stereo & Channel Matrix
  stereoWidenerEnabled: boolean;
  stereoWidth: number;
  stereoBalance: number;
  leftChannelGainDb: number;
  rightChannelGainDb: number;
  swapChannels: boolean;
  invertLeftPhase: boolean;
  invertRightPhase: boolean;
  monoSum: boolean;
  crossfeedEnabled: boolean;
  crossfeedAmount: number;

  // Dynamics Compressor
  compressorEnabled: boolean;
  compressorThresholdDb: number;
  compressorRatio: number;
  compressorAttackMs: number;
  compressorReleaseMs: number;
  compressorKneeDb: number;
  compressorMakeupGainDb: number;
  compressorStereoLinked: boolean;
  compressorDetectorMode: CompressorDetectorMode;

  // Algorithmic Reverb
  reverbEnabled: boolean;
  reverbPreset: ReverbPreset;
  reverbRoomSize: number;
  reverbDecaySeconds: number;
  reverbDamping: number;
  reverbWetMix: number;
  reverbDryLevel: number;
  reverbPreDelayMs: number;

  // Limiter
  limiterEnabled: boolean;
  limiterCeilingDb: number;
  limiterReleaseMs: number;

  activeEffectPresetId: string | null;
}

export interface AudioPreset {
  id: string;
  name: string;
  isBuiltIn: boolean;
  equalizerState: EqualizerState;
  effectsState: AudioEffectsState;
}

export interface EffectPreset {
  id: string;
  name: string;
  isBuiltIn: boolean;
  effectsState: AudioEffectsState;
}

export interface MilkDropPresetInfo {
  id: string;
  name: string;
  author: string;
  collectionName: string;
  relativePath: string;
  rawMilk: string;
  isBuiltIn: boolean;
  isFavorite: boolean;
  compatibility: MilkDropCompatibilityStatus;
  compatibilityNote: string;
  importedAtEpochMs: number;
}

export interface MilkDropImportSummary {
  importedCount: number;
  partialCount: number;
  skippedCount: number;
  message: string;
}

export interface VisualizerState {
  enabled: boolean;
  targetFps: number;
  quality: VisualizerQuality;
  brightness: number;
  audioSensitivity: number;
  beatSensitivity: number;
  transitionDurationSec: number;
  autoSwitchEnabled: boolean;
  autoSwitchIntervalSec: number;
  activePresetId: string;
  presets: MilkDropPresetInfo[];
  lastImportSummary: MilkDropImportSummary | null;
}

export interface AuralisPreviewState {
  controlMode: ControlMode;
  themePreference: ThemePreference;
  gaplessPlayback: boolean;
  replayGainEnabled: boolean;
  keepScreenOnVisualizer: boolean;
  outputRouting: AudioOutputRouting;
  shuffleEnabled: boolean;
  repeatMode: 'OFF' | 'ALL' | 'ONE';
  equalizer: EqualizerState;
  effects: AudioEffectsState;
  visualizer: VisualizerState;
  presets: AudioPreset[];
  effectPresets: EffectPreset[];
}

export const TEN_BAND_FREQUENCIES = [
  31.25, 62.5, 125, 250, 500, 1000, 2000, 4000, 8000, 16000,
];

export const SUPPORTED_GAIN_RANGES = [6, 12, 15, 24] as const;
export const MAX_PARAMETRIC_BANDS = 12;

export const VISUALIZER_QUALITY_SCALES: Record<VisualizerQuality, { label: string; scale: number }> = {
  LOW: { label: 'Low (0.5x)', scale: 0.5 },
  MEDIUM: { label: 'Medium (0.75x)', scale: 0.75 },
  HIGH: { label: 'High (1.0x)', scale: 1.0 },
  ULTRA: { label: 'Ultra (1.25x)', scale: 1.25 },
};

export const BUILT_IN_MILKDROP_RAW: { id: string; rawMilk: string }[] = [
  {
    id: 'milk_builtin_cyan_tunnel',
    rawMilk: `[preset00]
name=Auralis Cyan Tunnel
author=Auralis Audio Labs
fDecay=0.975
fGammaAdj=1.35
fWaveAlpha=0.92
fWaveScale=1.15
nWaveMode=0
wave_r=0.34
wave_g=0.80
wave_b=0.95
zoom=1.035
rot=0.014
cx=0.5
cy=0.5
warp=0.18
per_frame_1=zoom = zoom + 0.032 * bass;
per_frame_2=rot = rot + 0.025 * sin(time * 0.65) + 0.015 * treb;
per_frame_3=wave_r = 0.28 + 0.35 * treb;
per_frame_4=wave_g = 0.72 + 0.22 * sin(time * 0.8);
per_frame_5=wave_b = 0.90 + 0.10 * cos(time * 0.5);
shapecode_0_enabled=1
shapecode_0_sides=32
shapecode_0_rad=0.22
shapecode_0_r=0.34
shapecode_0_g=0.80
shapecode_0_b=0.95
shapecode_0_a=0.45`,
  },
  {
    id: 'milk_builtin_solaris_warp',
    rawMilk: `[preset00]
name=Solaris Beat Warp
author=Auralis Audio Labs
fDecay=0.968
fGammaAdj=1.45
fWaveAlpha=0.95
fWaveScale=1.25
nWaveMode=2
wave_r=0.95
wave_g=0.68
wave_b=0.30
zoom=1.02
rot=-0.018
warp=0.32
bDarkenCenter=1
per_frame_1=zoom = 1.01 + 0.055 * max(0, bass_att - 0.35);
per_frame_2=rot = -0.02 * cos(time * 0.9) + 0.022 * mid;
per_frame_3=dx = 0.008 * sin(time * 1.1);
per_frame_4=dy = 0.008 * cos(time * 0.9);
per_frame_5=wave_r = 0.92 + 0.08 * bass;
per_frame_6=wave_g = 0.45 + 0.45 * mid;
per_frame_7=wave_b = 0.20 + 0.55 * treb;
shapecode_0_enabled=1
shapecode_0_sides=6
shapecode_0_rad=0.28
shapecode_0_r=0.95
shapecode_0_g=0.70
shapecode_0_b=0.35
shapecode_0_a=0.55`,
  },
  {
    id: 'milk_builtin_bass_scope',
    rawMilk: `[preset00]
name=Deep Bass Oscilloscope
author=Auralis Audio Labs
fDecay=0.952
fGammaAdj=1.25
fWaveAlpha=1.0
fWaveScale=1.45
nWaveMode=6
wave_r=0.40
wave_g=0.95
wave_b=0.72
zoom=0.992
rot=0.004
warp=0.06
per_frame_1=zoom = 0.985 + 0.04 * bass;
per_frame_2=wave_y = 0.5 + 0.06 * sin(time * 1.5);
per_frame_3=wave_g = 0.78 + 0.22 * bass;
per_frame_4=wave_b = 0.55 + 0.40 * treb;`,
  },
  {
    id: 'milk_builtin_chromatic_spiral',
    rawMilk: `[preset00]
name=Chromatic Spiral Drift
author=Auralis Audio Labs
fDecay=0.982
fGammaAdj=1.30
fWaveAlpha=0.88
fWaveScale=1.10
nWaveMode=1
wave_r=0.85
wave_g=0.38
wave_b=0.95
zoom=1.028
rot=0.032
warp=0.24
per_frame_1=q1 = sin(time * 0.42);
per_frame_2=rot = 0.028 * q1 + 0.02 * treb_att;
per_frame_3=zoom = 1.022 + 0.03 * mid_att;
per_frame_4=wave_r = 0.5 + 0.5 * sin(time * 0.7);
per_frame_5=wave_g = 0.5 + 0.5 * sin(time * 0.9 + 2.1);
per_frame_6=wave_b = 0.5 + 0.5 * sin(time * 1.1 + 4.2);
shapecode_0_enabled=1
shapecode_0_sides=4
shapecode_0_rad=0.18
shapecode_0_r=0.85
shapecode_0_g=0.38
shapecode_0_b=0.95
shapecode_0_a=0.40`,
  },
  {
    id: 'milk_builtin_harmonic_matrix',
    rawMilk: `[preset00]
name=Harmonic Matrix Pulse
author=Auralis Audio Labs
fDecay=0.960
fGammaAdj=1.40
fWaveAlpha=0.90
fWaveScale=1.30
nWaveMode=4
wave_r=0.35
wave_g=0.88
wave_b=1.0
zoom=1.015
rot=0.0
sx=1.01
sy=0.992
warp=0.14
per_frame_1=sx = 1.0 + 0.025 * bass * sin(time);
per_frame_2=sy = 1.0 + 0.025 * mid * cos(time);
per_frame_3=dx = 0.004 * cos(time * 2.0) * treb;
per_frame_4=dy = 0.004 * sin(time * 2.0) * bass;
wavecode_0_enabled=1
wavecode_0_samples=256
wavecode_0_r=0.95
wavecode_0_g=0.72
wavecode_0_b=0.36
wavecode_0_a=0.65`,
  },
  {
    id: 'milk_builtin_ambient_nebula',
    rawMilk: `[preset00]
name=Ambient Nebula Drift
author=Auralis Audio Labs
fDecay=0.986
fGammaAdj=1.22
fWaveAlpha=0.76
fWaveScale=0.95
nWaveMode=0
wave_r=0.48
wave_g=0.72
wave_b=0.96
zoom=1.012
rot=0.008
warp=0.28
bDarkenCenter=1
per_frame_1=zoom = 1.008 + 0.018 * bass_att;
per_frame_2=rot = 0.006 * sin(time * 0.3);
per_frame_3=cx = 0.5 + 0.08 * sin(time * 0.25);
per_frame_4=cy = 0.5 + 0.08 * cos(time * 0.31);
per_frame_5=wave_r = 0.42 + 0.25 * treb_att;
per_frame_6=wave_g = 0.65 + 0.25 * mid_att;
per_frame_7=wave_b = 0.92;`,
  },
];

export function createBuiltInMilkDropPresets(): MilkDropPresetInfo[] {
  return BUILT_IN_MILKDROP_RAW.map((entry) => {
    const nameMatch = entry.rawMilk.match(/^name=(.+)$/m);
    const authorMatch = entry.rawMilk.match(/^author=(.+)$/m);
    return {
      id: entry.id,
      name: nameMatch?.[1]?.trim() ?? entry.id,
      author: authorMatch?.[1]?.trim() ?? 'Auralis Audio Labs',
      collectionName: 'Auralis Built-in',
      relativePath: `${entry.id}.milk`,
      rawMilk: entry.rawMilk,
      isBuiltIn: true,
      isFavorite: false,
      compatibility: 'FULL_MILKDROP_CORE',
      compatibilityNote: 'Core .milk parameters, waveforms & per-frame equations',
      importedAtEpochMs: 0,
    };
  });
}

export function createDefaultVisualizerState(): VisualizerState {
  const presets = createBuiltInMilkDropPresets();
  return {
    enabled: true,
    targetFps: 60,
    quality: 'HIGH',
    brightness: 1.0,
    audioSensitivity: 1.0,
    beatSensitivity: 1.0,
    transitionDurationSec: 2.0,
    autoSwitchEnabled: false,
    autoSwitchIntervalSec: 25,
    activePresetId: presets[0].id,
    presets,
    lastImportSummary: null,
  };
}

export function applyReverbPresetDefaults(
  current: AudioEffectsState,
  preset: ReverbPreset
): AudioEffectsState {
  switch (preset) {
    case 'NONE':
      return { ...current, reverbPreset: 'NONE', reverbEnabled: false, activeEffectPresetId: null };
    case 'SMALL_ROOM':
      return {
        ...current,
        reverbPreset: 'SMALL_ROOM',
        reverbEnabled: true,
        reverbRoomSize: 0.28,
        reverbDecaySeconds: 0.8,
        reverbDamping: 0.55,
        reverbWetMix: 0.18,
        reverbDryLevel: 0.92,
        reverbPreDelayMs: 8,
        activeEffectPresetId: null,
      };
    case 'STUDIO':
      return {
        ...current,
        reverbPreset: 'STUDIO',
        reverbEnabled: true,
        reverbRoomSize: 0.48,
        reverbDecaySeconds: 1.4,
        reverbDamping: 0.42,
        reverbWetMix: 0.24,
        reverbDryLevel: 0.9,
        reverbPreDelayMs: 14,
        activeEffectPresetId: null,
      };
    case 'CONCERT_HALL':
      return {
        ...current,
        reverbPreset: 'CONCERT_HALL',
        reverbEnabled: true,
        reverbRoomSize: 0.85,
        reverbDecaySeconds: 3.1,
        reverbDamping: 0.3,
        reverbWetMix: 0.34,
        reverbDryLevel: 0.85,
        reverbPreDelayMs: 28,
        activeEffectPresetId: null,
      };
    case 'PLATE':
      return {
        ...current,
        reverbPreset: 'PLATE',
        reverbEnabled: true,
        reverbRoomSize: 0.62,
        reverbDecaySeconds: 2.0,
        reverbDamping: 0.22,
        reverbWetMix: 0.28,
        reverbDryLevel: 0.88,
        reverbPreDelayMs: 4,
        activeEffectPresetId: null,
      };
    case 'CUSTOM':
    default:
      return {
        ...current,
        reverbPreset: 'CUSTOM',
        reverbEnabled: true,
        activeEffectPresetId: null,
      };
  }
}

export function createDefaultEqualizerState(): EqualizerState {
  return {
    enabled: true,
    topology: 'PARAMETRIC',
    preampDb: 0,
    bassDb: 0,
    trebleDb: 0,
    gainRangeDb: 15,
    stereoLinkEnabled: true,
    graphicBands: TEN_BAND_FREQUENCIES.map((freq, index) => ({
      index,
      centerFrequencyHz: freq,
      gainDb: 0,
    })),
    parametricBands: [
      { id: 'peq_1', enabled: true, frequencyHz: 60, gainDb: 0, qFactor: 0.71, filterType: 'LOW_SHELF', channel: 'STEREO_LINKED' },
      { id: 'peq_2', enabled: true, frequencyHz: 220, gainDb: 0, qFactor: 1.2, filterType: 'PEAKING', channel: 'STEREO_LINKED' },
      { id: 'peq_3', enabled: true, frequencyHz: 1000, gainDb: 0, qFactor: 1.0, filterType: 'PEAKING', channel: 'STEREO_LINKED' },
      { id: 'peq_4', enabled: true, frequencyHz: 4200, gainDb: 0, qFactor: 1.4, filterType: 'PEAKING', channel: 'STEREO_LINKED' },
      { id: 'peq_5', enabled: true, frequencyHz: 11500, gainDb: 0, qFactor: 0.71, filterType: 'HIGH_SHELF', channel: 'STEREO_LINKED' },
    ],
    selectedParametricBandId: 'peq_1',
    activePresetId: 'builtin_flat',
  };
}

export function createDefaultEffectsState(): AudioEffectsState {
  return {
    effectsMasterEnabled: false,
    preampDb: 0,
    outputGainDb: 0,
    bassBoostEnabled: false,
    bassBoostStrength: 0,
    bassCenterFreqHz: 85,
    trebleBoostEnabled: false,
    trebleBoostStrength: 0,
    trebleCenterFreqHz: 9500,
    stereoWidenerEnabled: false,
    stereoWidth: 1.0,
    stereoBalance: 0,
    leftChannelGainDb: 0,
    rightChannelGainDb: 0,
    swapChannels: false,
    invertLeftPhase: false,
    invertRightPhase: false,
    monoSum: false,
    crossfeedEnabled: false,
    crossfeedAmount: 0.35,
    compressorEnabled: false,
    compressorThresholdDb: -18,
    compressorRatio: 3.0,
    compressorAttackMs: 10,
    compressorReleaseMs: 150,
    compressorKneeDb: 6,
    compressorMakeupGainDb: 0,
    compressorStereoLinked: true,
    compressorDetectorMode: 'RMS',
    reverbEnabled: false,
    reverbPreset: 'NONE',
    reverbRoomSize: 0.45,
    reverbDecaySeconds: 1.4,
    reverbDamping: 0.4,
    reverbWetMix: 0.25,
    reverbDryLevel: 0.9,
    reverbPreDelayMs: 14,
    limiterEnabled: true,
    limiterCeilingDb: -0.3,
    limiterReleaseMs: 50,
    activeEffectPresetId: 'fx_builtin_bypass',
  };
}

export function createDefaultEffectPresets(): EffectPreset[] {
  const base = createDefaultEffectsState();
  return [
    {
      id: 'fx_builtin_bypass',
      name: 'Reference Bypass',
      isBuiltIn: true,
      effectsState: { ...base, activeEffectPresetId: 'fx_builtin_bypass' },
    },
    {
      id: 'fx_builtin_warm_lounge',
      name: 'Warm Analog Lounge',
      isBuiltIn: true,
      effectsState: {
        ...base,
        effectsMasterEnabled: true,
        preampDb: -1.0,
        bassBoostEnabled: true,
        bassBoostStrength: 0.35,
        bassCenterFreqHz: 80,
        trebleBoostEnabled: true,
        trebleBoostStrength: 0.2,
        trebleCenterFreqHz: 10500,
        compressorEnabled: true,
        compressorThresholdDb: -16,
        compressorRatio: 2.2,
        compressorAttackMs: 18,
        compressorReleaseMs: 180,
        compressorKneeDb: 8,
        compressorMakeupGainDb: 1.5,
        compressorDetectorMode: 'RMS',
        reverbEnabled: true,
        reverbPreset: 'SMALL_ROOM',
        reverbRoomSize: 0.32,
        reverbDecaySeconds: 0.9,
        reverbDamping: 0.55,
        reverbWetMix: 0.16,
        reverbDryLevel: 0.92,
        reverbPreDelayMs: 10,
        activeEffectPresetId: 'fx_builtin_warm_lounge',
      },
    },
    {
      id: 'fx_builtin_concert_space',
      name: 'Wide Concert Space',
      isBuiltIn: true,
      effectsState: {
        ...base,
        effectsMasterEnabled: true,
        preampDb: -1.5,
        stereoWidenerEnabled: true,
        stereoWidth: 1.4,
        reverbEnabled: true,
        reverbPreset: 'CONCERT_HALL',
        reverbRoomSize: 0.82,
        reverbDecaySeconds: 2.8,
        reverbDamping: 0.35,
        reverbWetMix: 0.32,
        reverbDryLevel: 0.85,
        reverbPreDelayMs: 26,
        limiterCeilingDb: -0.5,
        activeEffectPresetId: 'fx_builtin_concert_space',
      },
    },
    {
      id: 'fx_builtin_broadcast_punch',
      name: 'Broadcast Punch',
      isBuiltIn: true,
      effectsState: {
        ...base,
        effectsMasterEnabled: true,
        bassBoostEnabled: true,
        bassBoostStrength: 0.25,
        trebleBoostEnabled: true,
        trebleBoostStrength: 0.28,
        compressorEnabled: true,
        compressorThresholdDb: -20,
        compressorRatio: 4.2,
        compressorAttackMs: 5,
        compressorReleaseMs: 110,
        compressorKneeDb: 4,
        compressorMakeupGainDb: 4.0,
        compressorDetectorMode: 'PEAK',
        limiterCeilingDb: -0.2,
        limiterReleaseMs: 35,
        activeEffectPresetId: 'fx_builtin_broadcast_punch',
      },
    },
    {
      id: 'fx_builtin_late_night',
      name: 'Late Night Crossfeed',
      isBuiltIn: true,
      effectsState: {
        ...base,
        effectsMasterEnabled: true,
        crossfeedEnabled: true,
        crossfeedAmount: 0.45,
        stereoWidenerEnabled: true,
        stereoWidth: 0.9,
        compressorEnabled: true,
        compressorThresholdDb: -24,
        compressorRatio: 3.2,
        compressorAttackMs: 12,
        compressorReleaseMs: 220,
        compressorKneeDb: 10,
        compressorMakeupGainDb: 3.0,
        compressorDetectorMode: 'RMS',
        limiterCeilingDb: -1.0,
        activeEffectPresetId: 'fx_builtin_late_night',
      },
    },
  ];
}

export function createInitialPreviewState(): AuralisPreviewState {
  const flatEq = createDefaultEqualizerState();
  flatEq.enabled = false;
  flatEq.topology = 'GRAPHIC';
  flatEq.activePresetId = 'builtin_flat';
  const flatFx = createDefaultEffectsState();

  const warmEq = createDefaultEqualizerState();
  warmEq.enabled = true;
  warmEq.topology = 'GRAPHIC';
  warmEq.preampDb = -1.5;
  warmEq.bassDb = 1.5;
  warmEq.trebleDb = 0.5;
  warmEq.graphicBands = warmEq.graphicBands.map((b, idx) => ({
    ...b,
    gainDb: idx === 0 ? 2.5 : idx === 1 ? 2.0 : idx === 2 ? 1.0 : idx === 7 ? -0.5 : idx === 8 ? 1.0 : 0,
  }));
  warmEq.activePresetId = 'builtin_warm_studio';

  const warmFx = {
    ...createDefaultEffectsState(),
    effectsMasterEnabled: true,
    crossfeedEnabled: true,
    crossfeedAmount: 0.25,
  };

  const vocalEq = createDefaultEqualizerState();
  vocalEq.enabled = true;
  vocalEq.topology = 'PARAMETRIC';
  vocalEq.preampDb = -1.0;
  vocalEq.parametricBands = [
    { id: 'peq_1', enabled: true, frequencyHz: 80, gainDb: -1.5, qFactor: 0.71, filterType: 'LOW_SHELF', channel: 'STEREO_LINKED' },
    { id: 'peq_2', enabled: true, frequencyHz: 260, gainDb: -1.0, qFactor: 1.3, filterType: 'PEAKING', channel: 'STEREO_LINKED' },
    { id: 'peq_3', enabled: true, frequencyHz: 2400, gainDb: 3.0, qFactor: 1.1, filterType: 'PEAKING', channel: 'STEREO_LINKED' },
    { id: 'peq_4', enabled: true, frequencyHz: 6500, gainDb: 1.5, qFactor: 1.6, filterType: 'PEAKING', channel: 'STEREO_LINKED' },
    { id: 'peq_5', enabled: true, frequencyHz: 12000, gainDb: 1.0, qFactor: 0.71, filterType: 'HIGH_SHELF', channel: 'STEREO_LINKED' },
  ];
  vocalEq.activePresetId = 'builtin_vocal_presence';

  const bassAirEq = createDefaultEqualizerState();
  bassAirEq.enabled = true;
  bassAirEq.topology = 'PARAMETRIC';
  bassAirEq.preampDb = -2.5;
  bassAirEq.bassDb = 2.0;
  bassAirEq.trebleDb = 1.5;
  bassAirEq.parametricBands = [
    { id: 'peq_1', enabled: true, frequencyHz: 55, gainDb: 3.5, qFactor: 0.8, filterType: 'LOW_SHELF', channel: 'STEREO_LINKED' },
    { id: 'peq_2', enabled: true, frequencyHz: 320, gainDb: -1.5, qFactor: 1.1, filterType: 'PEAKING', channel: 'STEREO_LINKED' },
    { id: 'peq_3', enabled: true, frequencyHz: 1000, gainDb: 0.0, qFactor: 1.0, filterType: 'PEAKING', channel: 'STEREO_LINKED' },
    { id: 'peq_4', enabled: true, frequencyHz: 4800, gainDb: 1.0, qFactor: 1.4, filterType: 'PEAKING', channel: 'STEREO_LINKED' },
    { id: 'peq_5', enabled: true, frequencyHz: 13000, gainDb: 2.5, qFactor: 0.71, filterType: 'HIGH_SHELF', channel: 'STEREO_LINKED' },
  ];
  bassAirEq.activePresetId = 'builtin_bass_air';

  return {
    controlMode: 'EXPERT',
    themePreference: 'DARK',
    gaplessPlayback: true,
    replayGainEnabled: false,
    keepScreenOnVisualizer: true,
    outputRouting: 'AUTO',
    shuffleEnabled: false,
    repeatMode: 'OFF',
    equalizer: createDefaultEqualizerState(),
    effects: createDefaultEffectsState(),
    visualizer: createDefaultVisualizerState(),
    presets: [
      {
        id: 'builtin_flat',
        name: 'Reference Flat',
        isBuiltIn: true,
        equalizerState: flatEq,
        effectsState: flatFx,
      },
      {
        id: 'builtin_warm_studio',
        name: 'Warm Studio',
        isBuiltIn: true,
        equalizerState: warmEq,
        effectsState: warmFx,
      },
      {
        id: 'builtin_vocal_presence',
        name: 'Parametric Vocal Focus',
        isBuiltIn: true,
        equalizerState: vocalEq,
        effectsState: flatFx,
      },
      {
        id: 'builtin_bass_air',
        name: 'Sub-Bass & Air',
        isBuiltIn: true,
        equalizerState: bassAirEq,
        effectsState: flatFx,
      },
    ],
    effectPresets: createDefaultEffectPresets(),
  };
}
