import React, { useState } from 'react';
import {
  Activity,
  AudioWaveform,
  Home,
  Music2,
  Pause,
  Play,
  Repeat,
  Settings,
  Shuffle,
  SkipBack,
  SkipForward,
  Sliders,
} from 'lucide-react';
import {
  AudioOutputRouting,
  AudioPreset,
  AuralisPreviewState,
  CompressorDetectorMode,
  ControlMode,
  EffectPreset,
  EqChannelAssignment,
  EqualizerTopology,
  MAX_PARAMETRIC_BANDS,
  ParametricFilterType,
  ReverbPreset,
  SUPPORTED_GAIN_RANGES,
  ScreenDestination,
  ThemePreference,
  applyReverbPresetDefaults,
  createDefaultEffectsState,
} from '../types/auralis';
import { InteractiveEqGraph } from './InteractiveEqGraph';
import { RotaryKnob } from './RotaryKnob';

interface AndroidPhonePreviewProps {
  state: AuralisPreviewState;
  activeScreen: ScreenDestination;
  isDarkPreview: boolean;
  onNavigate: (dest: ScreenDestination) => void;
  onSelectControlMode: (mode: ControlMode) => void;
  onSelectThemePreference: (pref: ThemePreference) => void;
  onUpdateState: React.Dispatch<React.SetStateAction<AuralisPreviewState>>;
}

function formatFreq(hz: number): string {
  if (hz >= 1000) {
    const khz = hz / 1000;
    return `${Number.isInteger(khz) ? khz : khz.toFixed(1)} kHz`;
  }
  return `${Math.round(hz)} Hz`;
}

function formatDb(val: number): string {
  const rounded = Math.round(val * 10) / 10;
  return rounded > 0 ? `+${rounded.toFixed(1)}` : rounded.toFixed(1);
}

export const AndroidPhonePreview: React.FC<AndroidPhonePreviewProps> = ({
  state,
  activeScreen,
  isDarkPreview,
  onNavigate,
  onSelectControlMode,
  onSelectThemePreference,
  onUpdateState,
}) => {
  const [presetNameInput, setPresetNameInput] = useState('');

  const modeLabel =
    state.controlMode === 'BASIC'
      ? 'Basic'
      : state.controlMode === 'ADVANCED'
        ? 'Advanced'
        : 'Expert';

  const navItems: { id: ScreenDestination; label: string; icon: React.ReactNode }[] = [
    { id: 'dashboard', label: 'Home', icon: <Home className="w-4 h-4" /> },
    { id: 'player', label: 'Player', icon: <Music2 className="w-4 h-4" /> },
    { id: 'equalizer', label: 'EQ', icon: <Sliders className="w-4 h-4" /> },
    { id: 'effects', label: 'Effects', icon: <AudioWaveform className="w-4 h-4" /> },
    { id: 'visualizer', label: 'Visuals', icon: <Activity className="w-4 h-4" /> },
    { id: 'settings', label: 'Settings', icon: <Settings className="w-4 h-4" /> },
  ];

  const applyPreset = (preset: AudioPreset) => {
    onUpdateState((prev) => ({
      ...prev,
      equalizer: {
        ...preset.equalizerState,
        graphicBands: preset.equalizerState.graphicBands.map((b) => ({ ...b })),
        parametricBands: preset.equalizerState.parametricBands.map((b) => ({ ...b })),
        activePresetId: preset.id,
      },
      effects: { ...preset.effectsState },
    }));
  };

  const saveCustomPreset = () => {
    const trimmed = presetNameInput.trim();
    if (!trimmed) return;
    const id = `custom_${Date.now()}`;
    const newPreset: AudioPreset = {
      id,
      name: trimmed,
      isBuiltIn: false,
      equalizerState: {
        ...state.equalizer,
        graphicBands: state.equalizer.graphicBands.map((b) => ({ ...b })),
        parametricBands: state.equalizer.parametricBands.map((b) => ({ ...b })),
        activePresetId: id,
      },
      effectsState: { ...state.effects },
    };
    onUpdateState((prev) => ({
      ...prev,
      presets: [newPreset, ...prev.presets],
      equalizer: { ...prev.equalizer, activePresetId: id },
    }));
    setPresetNameInput('');
  };

  const surfaceBg = isDarkPreview ? 'bg-[#0B0F14] text-[#E6EDF5]' : 'bg-[#F6F8FA] text-[#10161D]';
  const cardBg = isDarkPreview
    ? 'bg-[#121820] border-[#324052]/70'
    : 'bg-white border-[#C5D0DC]/80';
  const variantBg = isDarkPreview
    ? 'bg-[#1B2430] border-[#324052]'
    : 'bg-[#E9EFF5] border-[#C5D0DC]';
  const mutedText = isDarkPreview ? 'text-[#9BA8B8]' : 'text-[#4D5A68]';
  const accentText = isDarkPreview ? 'text-[#56CCF2]' : 'text-[#006788]';
  const accentBtn = isDarkPreview
    ? 'bg-[#56CCF2] text-[#002736]'
    : 'bg-[#006788] text-white';

  return (
    <div
      className={`w-full max-w-[420px] mx-auto rounded-[28px] border shadow-sm overflow-hidden flex flex-col ${
        isDarkPreview ? 'border-[#324052] bg-[#0B0F14]' : 'border-slate-300 bg-[#F6F8FA]'
      }`}
    >
      {/* Android Compose TopAppBar */}
      <div
        className={`px-4 py-3.5 border-b flex items-center justify-between ${
          isDarkPreview ? 'bg-[#121820] border-[#324052]/60' : 'bg-white border-slate-200'
        }`}
      >
        <span className={`font-display text-base font-semibold ${isDarkPreview ? 'text-[#E6EDF5]' : 'text-[#10161D]'}`}>
          Auralis · {modeLabel}
        </span>
        <span className={`font-mono text-[11px] ${mutedText}`}>
          API 26–36
        </span>
      </div>

      {/* Screen Body */}
      <div className={`flex-1 min-h-[540px] max-h-[620px] overflow-y-auto p-4 space-y-3.5 ${surfaceBg}`}>
        {activeScreen === 'dashboard' && (
          <>
            <div>
              <h2 className="font-display text-xl font-semibold">Auralis Studio</h2>
              <p className={`text-xs mt-0.5 ${mutedText}`}>
                Milestone 1 Foundation · Shared Compose, Room &amp; DataStore State
              </p>
            </div>

            <div className={`p-3.5 rounded-2xl border ${cardBg}`}>
              <div className="flex items-center justify-between mb-2">
                <span className="text-sm font-medium">Control Mode</span>
                <span className={`font-mono text-[11px] ${accentText}`}>Shared Engine State</span>
              </div>
              <div className={`grid grid-cols-3 gap-1 p-1 rounded-xl ${variantBg}`}>
                {(['BASIC', 'ADVANCED', 'EXPERT'] as ControlMode[]).map((mode) => (
                  <button
                    key={mode}
                    type="button"
                    onClick={() => onSelectControlMode(mode)}
                    className={`min-h-[36px] rounded-lg text-xs font-medium transition-colors ${
                      state.controlMode === mode
                        ? accentBtn
                        : `${mutedText} hover:opacity-80`
                    }`}
                  >
                    {mode === 'BASIC' ? 'Basic' : mode === 'ADVANCED' ? 'Advanced' : 'Expert'}
                  </button>
                ))}
              </div>
              <p className={`text-xs mt-2 ${mutedText}`}>
                Switching modes keeps all EQ gains, parametric bands, effects, and presets intact.
              </p>
            </div>

            <div className={`p-3.5 rounded-2xl border ${variantBg}`}>
              <div className="flex items-center justify-between gap-2">
                <span className="text-xs font-semibold">Milestone 1 Scope Notice</span>
                <span className={`font-mono text-[11px] ${isDarkPreview ? 'text-[#F0B45A]' : 'text-[#8C5300]'}`}>
                  Foundation Ready
                </span>
              </div>
              <p className={`text-xs mt-1 leading-relaxed ${mutedText}`}>
                Navigation, Material 3 themes, Room presets, and DataStore preferences are active. Audio decoding, native DSP, and MilkDrop rendering are interface-defined only.
              </p>
            </div>

            <div className={`p-3.5 rounded-2xl border space-y-2.5 ${cardBg}`}>
              <h3 className="text-sm font-semibold">Modules &amp; Readiness</h3>
              {[
                { dest: 'player' as ScreenDestination, title: 'Music Player', status: 'Media3 Ready', note: 'ExoPlayer + SAF audio queue wired to DSP & Visualizer' },
                { dest: 'equalizer' as ScreenDestination, title: 'Graphic & Parametric EQ', status: 'DSP Ready', note: 'AuralisEqAudioProcessor (10-band / 12-band PEQ)' },
                { dest: 'effects' as ScreenDestination, title: 'Audio Effects Engine', status: 'DSP Ready', note: 'Compressor, Reverb, M/S Width, Crossfeed & Limiter' },
                { dest: 'visualizer' as ScreenDestination, title: 'MilkDrop Visualization', status: 'GLES 3.0 Ready', note: 'AuralisMilkDropGlRenderer + .milk parser + SAF import' },
                { dest: 'settings' as ScreenDestination, title: 'Preset Manager & Settings', status: 'Foundation Ready', note: 'Room v4 & DataStore preferences wired' },
              ].map((row) => (
                <button
                  key={row.dest}
                  type="button"
                  onClick={() => onNavigate(row.dest)}
                  className={`w-full text-left py-2 border-t first:border-t-0 transition-opacity hover:opacity-80 ${
                    isDarkPreview ? 'border-[#324052]/50' : 'border-slate-200'
                  }`}
                >
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-xs font-semibold">{row.title}</span>
                    <span className={`font-mono text-[10px] ${accentText}`}>{row.status}</span>
                  </div>
                  <p className={`text-[11px] mt-0.5 ${mutedText}`}>{row.note}</p>
                </button>
              ))}
            </div>
          </>
        )}

        {activeScreen === 'player' && (
          <>
            <div className={`p-3.5 rounded-2xl border ${variantBg}`}>
              <div className="flex items-center justify-between">
                <span className="text-xs font-semibold">Media3 Playback Backend</span>
                <span className={`font-mono text-[10px] ${isDarkPreview ? 'text-[#F0B45A]' : 'text-[#8C5300]'}`}>
                  Not Yet Connected
                </span>
              </div>
              <p className={`text-xs mt-1 ${mutedText}`}>
                PlaybackController interface is defined. Real Media3 ExoPlayer &amp; MediaStore scanning arrive in Milestone 2.
              </p>
            </div>

            <div className={`p-4 rounded-2xl border ${cardBg}`}>
              <div className={`aspect-[1.45] rounded-xl flex flex-col items-center justify-center p-4 text-center ${variantBg}`}>
                <Music2 className={`w-9 h-9 mb-2 ${mutedText}`} />
                <p className="text-sm font-medium">No Media Loaded</p>
                <p className={`text-xs mt-0.5 ${mutedText}`}>Local MediaStore scanner pending Milestone 2</p>
              </div>
              <div className="mt-4">
                <input type="range" disabled value={0} max={100} className="w-full opacity-40" />
                <div className={`flex justify-between font-mono text-[11px] tabular-nums mt-1 ${mutedText}`}>
                  <span>00:00</span>
                  <span>00:00</span>
                </div>
              </div>
              <div className="mt-3 flex items-center justify-around">
                <button
                  type="button"
                  onClick={() => onUpdateState((p) => ({ ...p, shuffleEnabled: !p.shuffleEnabled }))}
                  className={`p-2 rounded-lg ${state.shuffleEnabled ? accentText : mutedText}`}
                  aria-label="Toggle shuffle"
                >
                  <Shuffle className="w-4 h-4" />
                </button>
                <button type="button" disabled className={`p-2 opacity-40 ${mutedText}`} aria-label="Previous">
                  <SkipBack className="w-4 h-4" />
                </button>
                <button
                  type="button"
                  disabled
                  title="Media3 playback not yet connected"
                  className={`w-11 h-11 rounded-full flex items-center justify-center opacity-50 ${accentBtn}`}
                  aria-label="Play disabled until Media3 connected"
                >
                  {false ? <Pause className="w-5 h-5" /> : <Play className="w-5 h-5" />}
                </button>
                <button type="button" disabled className={`p-2 opacity-40 ${mutedText}`} aria-label="Next">
                  <SkipForward className="w-4 h-4" />
                </button>
                <button
                  type="button"
                  onClick={() =>
                    onUpdateState((p) => ({
                      ...p,
                      repeatMode: p.repeatMode === 'OFF' ? 'ALL' : p.repeatMode === 'ALL' ? 'ONE' : 'OFF',
                    }))
                  }
                  className={`p-2 rounded-lg text-xs font-mono ${state.repeatMode !== 'OFF' ? accentText : mutedText}`}
                  aria-label="Cycle repeat"
                >
                  <Repeat className="w-4 h-4 inline" /> {state.repeatMode !== 'OFF' ? state.repeatMode : ''}
                </button>
              </div>
            </div>

            {state.controlMode !== 'BASIC' && (
              <div className={`p-3.5 rounded-2xl border ${cardBg}`}>
                <p className="text-xs font-semibold">Signal Path ({modeLabel} View)</p>
                <p className={`text-xs mt-1 ${mutedText}`}>
                  Equalizer: {state.equalizer.enabled ? `Enabled (${state.equalizer.topology})` : 'Bypassed'} · Effects:{' '}
                  {state.effects.effectsMasterEnabled ? 'Enabled' : 'Bypassed'} · Output: {state.outputRouting}
                </p>
              </div>
            )}
          </>
        )}

        {activeScreen === 'equalizer' && (
          <>
            <div className={`p-3.5 rounded-2xl border ${cardBg}`}>
              <div className="flex items-center justify-between">
                <div>
                  <p className="text-sm font-medium">Equalizer</p>
                  <p className={`text-[11px] ${mutedText}`}>
                    Preset: {state.presets.find((p) => p.id === state.equalizer.activePresetId)?.name ?? 'Custom / Modified'}
                  </p>
                </div>
                <button
                  type="button"
                  onClick={() =>
                    onUpdateState((p) => ({
                      ...p,
                      equalizer: { ...p.equalizer, enabled: !p.equalizer.enabled },
                    }))
                  }
                  className={`px-3 py-1.5 rounded-lg text-xs font-medium ${
                    state.equalizer.enabled ? accentBtn : `${variantBg} ${mutedText}`
                  }`}
                >
                  {state.equalizer.enabled ? 'Enabled' : 'Bypassed'}
                </button>
              </div>

              <div className={`grid grid-cols-2 gap-1 p-1 rounded-xl mt-3 ${variantBg}`}>
                {(['GRAPHIC', 'PARAMETRIC'] as EqualizerTopology[]).map((topo) => (
                  <button
                    key={topo}
                    type="button"
                    onClick={() =>
                      onUpdateState((p) => ({
                        ...p,
                        equalizer: { ...p.equalizer, topology: topo },
                      }))
                    }
                    className={`py-1.5 rounded-lg text-xs font-medium ${
                      state.equalizer.topology === topo ? accentBtn : mutedText
                    }`}
                  >
                    {topo === 'GRAPHIC' ? 'Graphic EQ' : 'Parametric EQ'}
                  </button>
                ))}
              </div>

              <div className="mt-3">
                <InteractiveEqGraph
                  equalizer={state.equalizer}
                  isDark={isDarkPreview}
                  height={165}
                  onSelectParametricBand={(bandId) =>
                    onUpdateState((p) => ({
                      ...p,
                      equalizer: { ...p.equalizer, selectedParametricBandId: bandId },
                    }))
                  }
                  onMoveParametricBand={(bandId, freq, gain) =>
                    onUpdateState((p) => ({
                      ...p,
                      equalizer: {
                        ...p.equalizer,
                        activePresetId: null,
                        parametricBands: p.equalizer.parametricBands.map((b) =>
                          b.id === bandId
                            ? {
                                ...b,
                                frequencyHz: Math.round(freq),
                                gainDb: Math.round(gain * 10) / 10,
                              }
                            : b
                        ),
                      },
                    }))
                  }
                />
              </div>

              {/* Global Rotary Tone Controls */}
              <div className="mt-3 flex items-center justify-around">
                {state.controlMode !== 'BASIC' && (
                  <RotaryKnob
                    label="Preamp"
                    value={state.equalizer.preampDb}
                    min={-12}
                    max={12}
                    defaultValue={0}
                    size={58}
                    formattedValue={`${formatDb(state.equalizer.preampDb)} dB`}
                    isDark={isDarkPreview}
                    onChange={(val) =>
                      onUpdateState((p) => ({
                        ...p,
                        equalizer: { ...p.equalizer, preampDb: Math.round(val * 10) / 10, activePresetId: null },
                      }))
                    }
                  />
                )}
                <RotaryKnob
                  label="Bass"
                  value={state.equalizer.bassDb}
                  min={-12}
                  max={12}
                  defaultValue={0}
                  size={58}
                  formattedValue={`${formatDb(state.equalizer.bassDb)} dB`}
                  isDark={isDarkPreview}
                  onChange={(val) =>
                    onUpdateState((p) => ({
                      ...p,
                      equalizer: { ...p.equalizer, bassDb: Math.round(val * 10) / 10, activePresetId: null },
                    }))
                  }
                />
                <RotaryKnob
                  label="Treble"
                  value={state.equalizer.trebleDb}
                  min={-12}
                  max={12}
                  defaultValue={0}
                  size={58}
                  formattedValue={`${formatDb(state.equalizer.trebleDb)} dB`}
                  isDark={isDarkPreview}
                  onChange={(val) =>
                    onUpdateState((p) => ({
                      ...p,
                      equalizer: { ...p.equalizer, trebleDb: Math.round(val * 10) / 10, activePresetId: null },
                    }))
                  }
                />
              </div>

              {state.controlMode !== 'BASIC' && (
                <div className={`grid grid-cols-4 gap-1 p-1 rounded-xl mt-3 ${variantBg}`}>
                  {SUPPORTED_GAIN_RANGES.map((r) => (
                    <button
                      key={r}
                      type="button"
                      onClick={() =>
                        onUpdateState((p) => ({
                          ...p,
                          equalizer: {
                            ...p.equalizer,
                            gainRangeDb: r,
                            graphicBands: p.equalizer.graphicBands.map((b) => ({
                              ...b,
                              gainDb: Math.min(Math.max(b.gainDb, -r), r),
                            })),
                            parametricBands: p.equalizer.parametricBands.map((b) => ({
                              ...b,
                              gainDb: Math.min(Math.max(b.gainDb, -r), r),
                            })),
                          },
                        }))
                      }
                      className={`py-1 rounded-lg text-[10px] font-mono ${
                        state.equalizer.gainRangeDb === r ? accentBtn : mutedText
                      }`}
                    >
                      ±{r} dB
                    </button>
                  ))}
                </div>
              )}
            </div>

            <div className={`p-3.5 rounded-2xl border space-y-2.5 ${cardBg}`}>
              {state.equalizer.topology === 'PARAMETRIC' ? (
                <>
                  <div className="flex items-center justify-between gap-2">
                    <p className="text-xs font-semibold">
                      Parametric ({state.equalizer.parametricBands.length}/{MAX_PARAMETRIC_BANDS})
                    </p>
                    <div className="flex items-center gap-1.5">
                      <button
                        type="button"
                        onClick={() =>
                          onUpdateState((p) => ({
                            ...p,
                            equalizer: {
                              ...p.equalizer,
                              stereoLinkEnabled: !p.equalizer.stereoLinkEnabled,
                            },
                          }))
                        }
                        className={`px-2 py-1 rounded-md text-[10px] font-mono border ${variantBg}`}
                      >
                        {state.equalizer.stereoLinkEnabled ? 'L+R Linked' : 'Dual L/R'}
                      </button>
                      {state.controlMode !== 'BASIC' && (
                        <button
                          type="button"
                          disabled={state.equalizer.parametricBands.length >= MAX_PARAMETRIC_BANDS}
                          onClick={() => {
                            const newId = `peq_${Date.now()}`;
                            onUpdateState((p) => ({
                              ...p,
                              equalizer: {
                                ...p.equalizer,
                                activePresetId: null,
                                selectedParametricBandId: newId,
                                parametricBands: [
                                  ...p.equalizer.parametricBands,
                                  {
                                    id: newId,
                                    enabled: true,
                                    frequencyHz: 1000,
                                    gainDb: 0,
                                    qFactor: 1.0,
                                    filterType: 'PEAKING',
                                    channel: 'STEREO_LINKED',
                                  },
                                ],
                              },
                            }));
                          }}
                          className={`px-2 py-1 rounded-md text-[10px] font-medium ${accentBtn}`}
                        >
                          + Band
                        </button>
                      )}
                    </div>
                  </div>

                  <div className="flex gap-1.5 overflow-x-auto pb-1">
                    {state.equalizer.parametricBands.map((band, idx) => {
                      const selected = band.id === state.equalizer.selectedParametricBandId;
                      return (
                        <button
                          key={band.id}
                          type="button"
                          onClick={() =>
                            onUpdateState((p) => ({
                              ...p,
                              equalizer: { ...p.equalizer, selectedParametricBandId: band.id },
                            }))
                          }
                          className={`px-2.5 py-1 rounded-lg text-[10px] font-mono whitespace-nowrap shrink-0 border ${
                            selected ? accentBtn : variantBg
                          } ${!band.enabled ? 'opacity-50' : ''}`}
                        >
                          B{idx + 1} · {formatFreq(band.frequencyHz)}
                        </button>
                      );
                    })}
                  </div>

                  {(() => {
                    const band =
                      state.equalizer.parametricBands.find(
                        (b) => b.id === state.equalizer.selectedParametricBandId
                      ) ?? state.equalizer.parametricBands[0];
                    if (!band) return null;
                    return (
                      <div className="space-y-2.5 pt-1">
                        <div className="flex items-center justify-between text-xs">
                          <label className="inline-flex items-center gap-1.5">
                            <input
                              type="checkbox"
                              checked={band.enabled}
                              onChange={(e) =>
                                onUpdateState((p) => ({
                                  ...p,
                                  equalizer: {
                                    ...p.equalizer,
                                    activePresetId: null,
                                    parametricBands: p.equalizer.parametricBands.map((b) =>
                                      b.id === band.id ? { ...b, enabled: e.target.checked } : b
                                    ),
                                  },
                                }))
                              }
                            />
                            <span>Band Active</span>
                          </label>
                          {state.equalizer.parametricBands.length > 1 && state.controlMode !== 'BASIC' && (
                            <button
                              type="button"
                              onClick={() =>
                                onUpdateState((p) => {
                                  const rem = p.equalizer.parametricBands.filter((b) => b.id !== band.id);
                                  return {
                                    ...p,
                                    equalizer: {
                                      ...p.equalizer,
                                      activePresetId: null,
                                      parametricBands: rem,
                                      selectedParametricBandId: rem[0]?.id ?? '',
                                    },
                                  };
                                })
                              }
                              className="text-[11px] text-rose-500"
                            >
                              Remove
                            </button>
                          )}
                        </div>

                        <div className="flex items-center justify-around">
                          <RotaryKnob
                            label="Freq"
                            value={band.frequencyHz}
                            min={20}
                            max={20000}
                            defaultValue={1000}
                            logarithmic
                            size={58}
                            formattedValue={formatFreq(band.frequencyHz)}
                            isDark={isDarkPreview}
                            onChange={(freq) =>
                              onUpdateState((p) => ({
                                ...p,
                                equalizer: {
                                  ...p.equalizer,
                                  activePresetId: null,
                                  parametricBands: p.equalizer.parametricBands.map((b) =>
                                    b.id === band.id ? { ...b, frequencyHz: Math.round(freq) } : b
                                  ),
                                },
                              }))
                            }
                          />
                          <RotaryKnob
                            label="Gain"
                            value={band.gainDb}
                            min={-state.equalizer.gainRangeDb}
                            max={state.equalizer.gainRangeDb}
                            defaultValue={0}
                            size={58}
                            formattedValue={`${formatDb(band.gainDb)} dB`}
                            isDark={isDarkPreview}
                            onChange={(gain) =>
                              onUpdateState((p) => ({
                                ...p,
                                equalizer: {
                                  ...p.equalizer,
                                  activePresetId: null,
                                  parametricBands: p.equalizer.parametricBands.map((b) =>
                                    b.id === band.id
                                      ? { ...b, gainDb: Math.round(gain * 10) / 10 }
                                      : b
                                  ),
                                },
                              }))
                            }
                          />
                          <RotaryKnob
                            label="Q"
                            value={band.qFactor}
                            min={0.2}
                            max={12}
                            defaultValue={1.0}
                            size={58}
                            formattedValue={band.qFactor.toFixed(2)}
                            isDark={isDarkPreview}
                            onChange={(q) =>
                              onUpdateState((p) => ({
                                ...p,
                                equalizer: {
                                  ...p.equalizer,
                                  activePresetId: null,
                                  parametricBands: p.equalizer.parametricBands.map((b) =>
                                    b.id === band.id
                                      ? { ...b, qFactor: Math.round(q * 100) / 100 }
                                      : b
                                  ),
                                },
                              }))
                            }
                          />
                        </div>

                        <div className="flex gap-1 overflow-x-auto pb-1">
                          {(
                            ['PEAKING', 'LOW_SHELF', 'HIGH_SHELF', 'LOW_PASS', 'HIGH_PASS', 'BAND_PASS', 'NOTCH'] as ParametricFilterType[]
                          ).map((ft) => (
                            <button
                              key={ft}
                              type="button"
                              onClick={() =>
                                onUpdateState((p) => ({
                                  ...p,
                                  equalizer: {
                                    ...p.equalizer,
                                    activePresetId: null,
                                    parametricBands: p.equalizer.parametricBands.map((b) =>
                                      b.id === band.id ? { ...b, filterType: ft } : b
                                    ),
                                  },
                                }))
                              }
                              className={`px-2 py-1 rounded-md text-[10px] whitespace-nowrap shrink-0 border ${
                                band.filterType === ft ? accentBtn : variantBg
                              }`}
                            >
                              {ft.replace('_', ' ')}
                            </button>
                          ))}
                        </div>

                        {!state.equalizer.stereoLinkEnabled && (
                          <div className={`grid grid-cols-3 gap-1 p-1 rounded-xl ${variantBg}`}>
                            {(['STEREO_LINKED', 'LEFT_ONLY', 'RIGHT_ONLY'] as EqChannelAssignment[]).map((ch) => (
                              <button
                                key={ch}
                                type="button"
                                onClick={() =>
                                  onUpdateState((p) => ({
                                    ...p,
                                    equalizer: {
                                      ...p.equalizer,
                                      activePresetId: null,
                                      parametricBands: p.equalizer.parametricBands.map((b) =>
                                        b.id === band.id ? { ...b, channel: ch } : b
                                      ),
                                    },
                                  }))
                                }
                                className={`py-1 rounded-lg text-[10px] font-medium ${
                                  band.channel === ch ? accentBtn : mutedText
                                }`}
                              >
                                {ch === 'STEREO_LINKED' ? 'L+R' : ch === 'LEFT_ONLY' ? 'Left' : 'Right'}
                              </button>
                            ))}
                          </div>
                        )}
                      </div>
                    );
                  })()}
                </>
              ) : (
                <>
                  <p className="text-xs font-semibold">
                    {state.controlMode === 'BASIC'
                      ? 'Graphic Equalizer (5-Band Basic View)'
                      : 'Graphic Equalizer (10-Band Full View)'}
                  </p>
                  {(state.controlMode === 'BASIC'
                    ? state.equalizer.graphicBands.filter((_, i) => i % 2 === 0)
                    : state.equalizer.graphicBands
                  ).map((band) => (
                    <div key={band.index} className="space-y-0.5">
                      <div className="flex justify-between text-xs">
                        <span>{formatFreq(band.centerFrequencyHz)}</span>
                        <span className={`font-mono tabular-nums ${accentText}`}>
                          {formatDb(band.gainDb)} dB
                        </span>
                      </div>
                      <input
                        type="range"
                        min={-state.equalizer.gainRangeDb}
                        max={state.equalizer.gainRangeDb}
                        step={0.5}
                        value={band.gainDb}
                        onChange={(e) => {
                          const val = parseFloat(e.target.value);
                          onUpdateState((p) => ({
                            ...p,
                            equalizer: {
                              ...p.equalizer,
                              activePresetId: null,
                              graphicBands: p.equalizer.graphicBands.map((b) =>
                                b.index === band.index ? { ...b, gainDb: val } : b
                              ),
                            },
                          }));
                        }}
                        className="w-full accent-sky-500"
                      />
                    </div>
                  ))}
                </>
              )}

              <button
                type="button"
                onClick={() =>
                  onUpdateState((p) => ({
                    ...p,
                    equalizer: {
                      ...p.equalizer,
                      preampDb: 0,
                      bassDb: 0,
                      trebleDb: 0,
                      activePresetId: null,
                      graphicBands: p.equalizer.graphicBands.map((b) => ({ ...b, gainDb: 0 })),
                      parametricBands: p.equalizer.parametricBands.map((b) => ({ ...b, gainDb: 0 })),
                    },
                  }))
                }
                className={`w-full py-2 rounded-xl border text-xs font-medium mt-2 ${variantBg}`}
              >
                Reset Equalizer to Flat
              </button>
            </div>

            <div className={`p-3.5 rounded-2xl border space-y-2.5 ${cardBg}`}>
              <p className="text-xs font-semibold">Preset Manager</p>
              <div className="flex gap-2">
                <input
                  type="text"
                  value={presetNameInput}
                  onChange={(e) => setPresetNameInput(e.target.value)}
                  placeholder="New preset name..."
                  className={`flex-1 px-3 py-1.5 rounded-lg border text-xs bg-transparent ${
                    isDarkPreview ? 'border-[#324052]' : 'border-slate-300'
                  }`}
                />
                <button
                  type="button"
                  onClick={saveCustomPreset}
                  className={`px-3 py-1.5 rounded-lg text-xs font-medium ${accentBtn}`}
                >
                  Save
                </button>
              </div>
              <div className="space-y-1.5">
                {state.presets.map((preset) => (
                  <div key={preset.id} className="flex items-center justify-between gap-2 py-1">
                    <div className="min-w-0 flex-1">
                      <p className="text-xs font-medium truncate">{preset.name}</p>
                      <p className={`text-[10px] ${mutedText}`}>
                        {preset.equalizerState.topology === 'PARAMETRIC' ? 'Parametric' : 'Graphic'} ·{' '}
                        {preset.isBuiltIn ? 'Built-in' : 'Custom'}
                      </p>
                    </div>
                    <div className="flex items-center gap-1">
                      {!preset.isBuiltIn && (
                        <button
                          type="button"
                          onClick={() =>
                            onUpdateState((p) => ({
                              ...p,
                              presets: p.presets.filter((item) => item.id !== preset.id),
                            }))
                          }
                          className="px-2 py-1 rounded-lg text-[10px] text-rose-500"
                        >
                          Delete
                        </button>
                      )}
                      <button
                        type="button"
                        onClick={() => applyPreset(preset)}
                        className={`px-2.5 py-1 rounded-lg border text-xs ${variantBg}`}
                      >
                        Apply
                      </button>
                    </div>
                  </div>
                ))}
              </div>
            </div>
          </>
        )}

        {activeScreen === 'effects' && (
          <>
            <div className={`p-3.5 rounded-2xl border ${variantBg}`}>
              <div className="flex items-center justify-between">
                <span className="text-xs font-semibold">Audio Effects Engine</span>
                <span className={`font-mono text-[10px] ${accentText}`}>
                  PCM DSP Ready
                </span>
              </div>
              <p className={`text-xs mt-1 ${mutedText}`}>
                AuralisEffectsAudioProcessor &amp; DynamicsProcessing share state across Basic/Advanced/Expert. ExoPlayer playback wiring pending Milestone 2.
              </p>
            </div>

            <div className={`p-3.5 rounded-2xl border space-y-3 ${cardBg}`}>
              <div className="flex items-center justify-between">
                <div>
                  <span className="text-sm font-medium">Effects Master</span>
                  <p className={`text-[11px] ${mutedText}`}>
                    {state.effectPresets.find((p) => p.id === state.effects.activeEffectPresetId)?.name ?? 'Custom Chain'}
                  </p>
                </div>
                <button
                  type="button"
                  onClick={() =>
                    onUpdateState((p) => ({
                      ...p,
                      effects: { ...p.effects, effectsMasterEnabled: !p.effects.effectsMasterEnabled },
                    }))
                  }
                  className={`px-3 py-1.5 rounded-lg text-xs font-medium ${
                    state.effects.effectsMasterEnabled ? accentBtn : `${variantBg} ${mutedText}`
                  }`}
                >
                  {state.effects.effectsMasterEnabled ? 'Enabled' : 'Bypassed'}
                </button>
              </div>
              {state.controlMode !== 'BASIC' && (
                <div className="flex justify-around pt-1">
                  <RotaryKnob
                    label="Preamp"
                    value={state.effects.preampDb}
                    min={-12}
                    max={12}
                    defaultValue={0}
                    size={54}
                    formattedValue={`${formatDb(state.effects.preampDb)} dB`}
                    isDark={isDarkPreview}
                    onChange={(v) =>
                      onUpdateState((p) => ({
                        ...p,
                        effects: { ...p.effects, preampDb: Math.round(v * 10) / 10, activeEffectPresetId: null },
                      }))
                    }
                  />
                  <RotaryKnob
                    label="Output"
                    value={state.effects.outputGainDb}
                    min={-24}
                    max={12}
                    defaultValue={0}
                    size={54}
                    formattedValue={`${formatDb(state.effects.outputGainDb)} dB`}
                    isDark={isDarkPreview}
                    onChange={(v) =>
                      onUpdateState((p) => ({
                        ...p,
                        effects: { ...p.effects, outputGainDb: Math.round(v * 10) / 10, activeEffectPresetId: null },
                      }))
                    }
                  />
                </div>
              )}
            </div>

            <div className={`p-3.5 rounded-2xl border space-y-3 ${cardBg}`}>
              <p className="text-xs font-semibold">Tone Enhancement</p>
              <div className="space-y-1">
                <div className="flex items-center justify-between text-xs">
                  <span>
                    Bass Boost ({Math.round(state.effects.bassBoostStrength * 100)}%)
                    {state.controlMode === 'EXPERT' ? ` · ${Math.round(state.effects.bassCenterFreqHz)} Hz` : ''}
                  </span>
                  <input
                    type="checkbox"
                    checked={state.effects.bassBoostEnabled}
                    onChange={(e) =>
                      onUpdateState((p) => ({
                        ...p,
                        effects: { ...p.effects, bassBoostEnabled: e.target.checked, activeEffectPresetId: null },
                      }))
                    }
                  />
                </div>
                <input
                  type="range"
                  min={0}
                  max={1}
                  step={0.05}
                  disabled={!state.effects.bassBoostEnabled}
                  value={state.effects.bassBoostStrength}
                  onChange={(e) => {
                    const val = parseFloat(e.target.value);
                    onUpdateState((p) => ({
                      ...p,
                      effects: { ...p.effects, bassBoostStrength: val, activeEffectPresetId: null },
                    }));
                  }}
                  className="w-full accent-sky-500"
                />
              </div>

              <div className="space-y-1">
                <div className="flex items-center justify-between text-xs">
                  <span>
                    Treble Clarity ({Math.round(state.effects.trebleBoostStrength * 100)}%)
                    {state.controlMode === 'EXPERT' ? ` · ${(state.effects.trebleCenterFreqHz / 1000).toFixed(1)}k` : ''}
                  </span>
                  <input
                    type="checkbox"
                    checked={state.effects.trebleBoostEnabled}
                    onChange={(e) =>
                      onUpdateState((p) => ({
                        ...p,
                        effects: { ...p.effects, trebleBoostEnabled: e.target.checked, activeEffectPresetId: null },
                      }))
                    }
                  />
                </div>
                <input
                  type="range"
                  min={0}
                  max={1}
                  step={0.05}
                  disabled={!state.effects.trebleBoostEnabled}
                  value={state.effects.trebleBoostStrength}
                  onChange={(e) => {
                    const val = parseFloat(e.target.value);
                    onUpdateState((p) => ({
                      ...p,
                      effects: { ...p.effects, trebleBoostStrength: val, activeEffectPresetId: null },
                    }));
                  }}
                  className="w-full accent-sky-500"
                />
              </div>
            </div>

            <div className={`p-3.5 rounded-2xl border space-y-2.5 ${cardBg}`}>
              <div className="flex items-center justify-between text-xs">
                <span className="font-semibold">Stereo Field ({state.effects.stereoWidth.toFixed(2)}x)</span>
                <input
                  type="checkbox"
                  checked={state.effects.stereoWidenerEnabled}
                  onChange={(e) =>
                    onUpdateState((p) => ({
                      ...p,
                      effects: { ...p.effects, stereoWidenerEnabled: e.target.checked, activeEffectPresetId: null },
                    }))
                  }
                />
              </div>
              <input
                type="range"
                min={0}
                max={2}
                step={0.05}
                disabled={!state.effects.stereoWidenerEnabled}
                value={state.effects.stereoWidth}
                onChange={(e) => {
                  const val = parseFloat(e.target.value);
                  onUpdateState((p) => ({
                    ...p,
                    effects: { ...p.effects, stereoWidth: val, activeEffectPresetId: null },
                  }));
                }}
                className="w-full accent-sky-500"
              />
              <div className="flex justify-between text-xs">
                <span>Balance</span>
                <span className={`font-mono ${accentText}`}>
                  {Math.abs(state.effects.stereoBalance) < 0.04
                    ? 'Center'
                    : state.effects.stereoBalance < 0
                      ? `L ${Math.round(-state.effects.stereoBalance * 100)}%`
                      : `R ${Math.round(state.effects.stereoBalance * 100)}%`}
                </span>
              </div>
              <input
                type="range"
                min={-1}
                max={1}
                step={0.05}
                value={state.effects.stereoBalance}
                onChange={(e) => {
                  const val = parseFloat(e.target.value);
                  onUpdateState((p) => ({
                    ...p,
                    effects: { ...p.effects, stereoBalance: val, activeEffectPresetId: null },
                  }));
                }}
                className="w-full accent-sky-500"
              />
              {state.controlMode !== 'BASIC' && (
                <div className="flex items-center justify-between text-xs pt-1">
                  <span>Crossfeed ({Math.round(state.effects.crossfeedAmount * 100)}%)</span>
                  <input
                    type="checkbox"
                    checked={state.effects.crossfeedEnabled}
                    onChange={(e) =>
                      onUpdateState((p) => ({
                        ...p,
                        effects: { ...p.effects, crossfeedEnabled: e.target.checked, activeEffectPresetId: null },
                      }))
                    }
                  />
                </div>
              )}
              {state.controlMode === 'EXPERT' && (
                <div className="flex flex-wrap gap-1 pt-1">
                  {[
                    { key: 'swapChannels' as const, label: 'Swap L/R' },
                    { key: 'invertLeftPhase' as const, label: 'Inv L Ø' },
                    { key: 'invertRightPhase' as const, label: 'Inv R Ø' },
                    { key: 'monoSum' as const, label: 'Mono' },
                  ].map((flag) => (
                    <button
                      key={flag.key}
                      type="button"
                      onClick={() =>
                        onUpdateState((p) => ({
                          ...p,
                          effects: { ...p.effects, [flag.key]: !p.effects[flag.key], activeEffectPresetId: null },
                        }))
                      }
                      className={`px-2 py-1 rounded-md border text-[10px] ${
                        state.effects[flag.key] ? accentBtn : variantBg
                      }`}
                    >
                      {flag.label}
                    </button>
                  ))}
                </div>
              )}
            </div>

            <div className={`p-3.5 rounded-2xl border space-y-2.5 ${cardBg}`}>
              <div className="flex items-center justify-between text-xs">
                <span className="font-semibold">Dynamics Compressor</span>
                <input
                  type="checkbox"
                  checked={state.effects.compressorEnabled}
                  onChange={(e) =>
                    onUpdateState((p) => ({
                      ...p,
                      effects: { ...p.effects, compressorEnabled: e.target.checked, activeEffectPresetId: null },
                    }))
                  }
                />
              </div>
              {state.controlMode !== 'BASIC' && (
                <div className="flex justify-around">
                  <RotaryKnob
                    label="Thresh"
                    value={state.effects.compressorThresholdDb}
                    min={-48}
                    max={0}
                    defaultValue={-18}
                    size={52}
                    formattedValue={`${Math.round(state.effects.compressorThresholdDb)}dB`}
                    isDark={isDarkPreview}
                    onChange={(v) =>
                      onUpdateState((p) => ({
                        ...p,
                        effects: { ...p.effects, compressorThresholdDb: Math.round(v * 10) / 10, activeEffectPresetId: null },
                      }))
                    }
                  />
                  <RotaryKnob
                    label="Ratio"
                    value={state.effects.compressorRatio}
                    min={1}
                    max={20}
                    defaultValue={3}
                    size={52}
                    formattedValue={`${state.effects.compressorRatio.toFixed(1)}:1`}
                    isDark={isDarkPreview}
                    onChange={(v) =>
                      onUpdateState((p) => ({
                        ...p,
                        effects: { ...p.effects, compressorRatio: Math.round(v * 10) / 10, activeEffectPresetId: null },
                      }))
                    }
                  />
                  <RotaryKnob
                    label="Makeup"
                    value={state.effects.compressorMakeupGainDb}
                    min={-6}
                    max={24}
                    defaultValue={0}
                    size={52}
                    formattedValue={`${formatDb(state.effects.compressorMakeupGainDb)}`}
                    isDark={isDarkPreview}
                    onChange={(v) =>
                      onUpdateState((p) => ({
                        ...p,
                        effects: { ...p.effects, compressorMakeupGainDb: Math.round(v * 10) / 10, activeEffectPresetId: null },
                      }))
                    }
                  />
                </div>
              )}
              {state.controlMode === 'EXPERT' && (
                <div className="flex items-center justify-between text-[10px] pt-1">
                  <div className="flex gap-1">
                    {(['PEAK', 'RMS'] as CompressorDetectorMode[]).map((det) => (
                      <button
                        key={det}
                        type="button"
                        onClick={() =>
                          onUpdateState((p) => ({
                            ...p,
                            effects: { ...p.effects, compressorDetectorMode: det, activeEffectPresetId: null },
                          }))
                        }
                        className={`px-2 py-0.5 rounded border ${
                          state.effects.compressorDetectorMode === det ? accentBtn : variantBg
                        }`}
                      >
                        {det}
                      </button>
                    ))}
                  </div>
                  <button
                    type="button"
                    onClick={() =>
                      onUpdateState((p) => ({
                        ...p,
                        effects: { ...p.effects, compressorStereoLinked: !p.effects.compressorStereoLinked, activeEffectPresetId: null },
                      }))
                    }
                    className={`px-2 py-0.5 rounded border ${variantBg}`}
                  >
                    {state.effects.compressorStereoLinked ? 'Linked' : 'Dual-Mono'}
                  </button>
                </div>
              )}
            </div>

            <div className={`p-3.5 rounded-2xl border space-y-2.5 ${cardBg}`}>
              <div className="flex items-center justify-between text-xs">
                <span className="font-semibold">Algorithmic Reverb</span>
                <input
                  type="checkbox"
                  checked={state.effects.reverbEnabled}
                  onChange={(e) =>
                    onUpdateState((p) => ({
                      ...p,
                      effects: { ...p.effects, reverbEnabled: e.target.checked, activeEffectPresetId: null },
                    }))
                  }
                />
              </div>
              <div className="grid grid-cols-3 gap-1">
                {(['NONE', 'SMALL_ROOM', 'STUDIO', 'CONCERT_HALL', 'PLATE', 'CUSTOM'] as ReverbPreset[]).map((rev) => (
                  <button
                    key={rev}
                    type="button"
                    onClick={() =>
                      onUpdateState((p) => ({
                        ...p,
                        effects: applyReverbPresetDefaults(p.effects, rev),
                      }))
                    }
                    className={`py-1 px-1.5 rounded-lg border text-[10px] truncate ${
                      state.effects.reverbPreset === rev ? accentBtn : variantBg
                    }`}
                  >
                    {rev.replace('_', ' ')}
                  </button>
                ))}
              </div>
              {state.controlMode !== 'BASIC' && (
                <div className="text-[11px] font-mono flex justify-between pt-1">
                  <span>Wet {Math.round(state.effects.reverbWetMix * 100)}% · Dry {Math.round(state.effects.reverbDryLevel * 100)}%</span>
                  <span>{state.effects.reverbDecaySeconds.toFixed(1)}s · {Math.round(state.effects.reverbPreDelayMs)}ms</span>
                </div>
              )}
            </div>

            <div className={`p-3.5 rounded-2xl border space-y-2 ${cardBg}`}>
              <div className="flex items-center justify-between text-xs">
                <span>Brickwall Limiter ({state.effects.limiterCeilingDb.toFixed(1)} dBFS)</span>
                <input
                  type="checkbox"
                  checked={state.effects.limiterEnabled}
                  onChange={(e) =>
                    onUpdateState((p) => ({
                      ...p,
                      effects: { ...p.effects, limiterEnabled: e.target.checked, activeEffectPresetId: null },
                    }))
                  }
                />
              </div>
            </div>

            <div className={`p-3.5 rounded-2xl border space-y-2 ${cardBg}`}>
              <p className="text-xs font-semibold">Effect Presets ({state.effectPresets.length})</p>
              <div className="space-y-1.5">
                {state.effectPresets.slice(0, 5).map((preset: EffectPreset) => (
                  <div key={preset.id} className="flex items-center justify-between gap-2">
                    <span className="text-xs truncate flex-1">{preset.name}</span>
                    <button
                      type="button"
                      onClick={() =>
                        onUpdateState((p) => ({
                          ...p,
                          effects: { ...preset.effectsState, activeEffectPresetId: preset.id },
                        }))
                      }
                      className={`px-2 py-0.5 rounded border text-[10px] ${
                        state.effects.activeEffectPresetId === preset.id ? accentBtn : variantBg
                      }`}
                    >
                      {state.effects.activeEffectPresetId === preset.id ? 'Active' : 'Apply'}
                    </button>
                  </div>
                ))}
              </div>
              <button
                type="button"
                onClick={() =>
                  onUpdateState((p) => ({
                    ...p,
                    effects: { ...createDefaultEffectsState(), activeEffectPresetId: null },
                  }))
                }
                className={`w-full py-1.5 rounded-xl border text-xs font-medium mt-1 ${variantBg}`}
              >
                Reset Effects to Defaults
              </button>
            </div>
          </>
        )}

        {activeScreen === 'visualizer' && (
          <>
            <div className={`p-3.5 rounded-2xl border ${variantBg}`}>
              <div className="flex items-center justify-between">
                <span className="text-xs font-semibold">Auralis OpenGL ES 3.0 MilkDrop</span>
                <span className={`font-mono text-[10px] ${accentText}`}>
                  Active
                </span>
              </div>
              <p className={`text-xs mt-1 ${mutedText}`}>
                Ping-pong FBO warp shaders + .milk EEL evaluator + Media3 post-DSP FFT tap. HLSL warp_/comp_ lines map to GLSL fallback.
              </p>
            </div>

            <div className={`p-4 rounded-2xl border ${cardBg}`}>
              <div className={`aspect-[1.35] rounded-xl flex flex-col items-center justify-center p-4 text-center ${variantBg}`}>
                <p className="text-sm font-medium">
                  {state.visualizer.presets.find((p) => p.id === state.visualizer.activePresetId)?.name ?? 'Auralis Cyan Tunnel'}
                </p>
                <p className={`text-xs mt-1.5 leading-relaxed ${mutedText}`}>
                  {state.visualizer.presets.length} .milk presets · {state.visualizer.targetFps} FPS · {state.visualizer.quality}
                </p>
              </div>
              <div className="mt-3 flex items-center justify-between">
                <div>
                  <p className="text-sm font-medium">Enable MilkDrop Engine</p>
                  <p className={`text-[11px] font-mono ${mutedText}`}>
                    Brightness {Math.round(state.visualizer.brightness * 100)}% · Auto-switch {state.visualizer.autoSwitchEnabled ? `${state.visualizer.autoSwitchIntervalSec}s` : 'Off'}
                  </p>
                </div>
                <button
                  type="button"
                  onClick={() =>
                    onUpdateState((p) => ({
                      ...p,
                      visualizer: { ...p.visualizer, enabled: !p.visualizer.enabled },
                    }))
                  }
                  className={`px-3 py-1.5 rounded-lg text-xs font-medium ${
                    state.visualizer.enabled ? accentBtn : `${variantBg} ${mutedText}`
                  }`}
                >
                  {state.visualizer.enabled ? 'Active' : 'Off'}
                </button>
              </div>
            </div>

            {state.controlMode !== 'BASIC' && (
              <div className={`p-3.5 rounded-2xl border space-y-2.5 ${cardBg}`}>
                <p className="text-xs font-semibold">MilkDrop Configuration ({modeLabel})</p>
                <div>
                  <div className="flex justify-between text-xs">
                    <span>Audio Sensitivity</span>
                    <span className={`font-mono tabular-nums ${accentText}`}>
                      {state.visualizer.audioSensitivity.toFixed(2)}x
                    </span>
                  </div>
                  <input
                    type="range"
                    min={0.2}
                    max={2.5}
                    step={0.1}
                    value={state.visualizer.audioSensitivity}
                    onChange={(e) =>
                      onUpdateState((p) => ({
                        ...p,
                        visualizer: { ...p.visualizer, audioSensitivity: parseFloat(e.target.value) },
                      }))
                    }
                    className="w-full accent-sky-500"
                  />
                </div>
                {state.controlMode === 'EXPERT' && (
                  <div>
                    <div className="flex justify-between text-xs">
                      <span>Frame-Rate Limit</span>
                      <span className={`font-mono tabular-nums ${accentText}`}>
                        {state.visualizer.targetFps} FPS
                      </span>
                    </div>
                    <input
                      type="range"
                      min={30}
                      max={120}
                      step={15}
                      value={state.visualizer.targetFps}
                      onChange={(e) =>
                        onUpdateState((p) => ({
                          ...p,
                          visualizer: { ...p.visualizer, targetFps: parseInt(e.target.value, 10) },
                        }))
                      }
                      className="w-full accent-sky-500"
                    />
                  </div>
                )}
              </div>
            )}
          </>
        )}

        {activeScreen === 'settings' && (
          <>
            <h2 className="font-display text-lg font-semibold">Audio &amp; App Settings</h2>

            <div className={`p-3.5 rounded-2xl border ${cardBg}`}>
              <p className="text-xs font-semibold mb-2">Appearance Theme (DataStore)</p>
              <div className={`grid grid-cols-3 gap-1 p-1 rounded-xl ${variantBg}`}>
                {(['SYSTEM', 'LIGHT', 'DARK'] as ThemePreference[]).map((pref) => (
                  <button
                    key={pref}
                    type="button"
                    onClick={() => onSelectThemePreference(pref)}
                    className={`py-1.5 rounded-lg text-xs font-medium ${
                      state.themePreference === pref ? accentBtn : mutedText
                    }`}
                  >
                    {pref === 'SYSTEM' ? 'System' : pref === 'LIGHT' ? 'Light' : 'Dark'}
                  </button>
                ))}
              </div>
            </div>

            <div className={`p-3.5 rounded-2xl border space-y-2.5 ${cardBg}`}>
              <p className="text-xs font-semibold">Playback Preferences</p>
              <label className="flex items-center justify-between text-xs">
                <span>Gapless Playback</span>
                <input
                  type="checkbox"
                  checked={state.gaplessPlayback}
                  onChange={(e) => onUpdateState((p) => ({ ...p, gaplessPlayback: e.target.checked }))}
                />
              </label>
              <label className="flex items-center justify-between text-xs">
                <span>ReplayGain Normalization</span>
                <input
                  type="checkbox"
                  checked={state.replayGainEnabled}
                  onChange={(e) => onUpdateState((p) => ({ ...p, replayGainEnabled: e.target.checked }))}
                />
              </label>
              <label className="flex items-center justify-between text-xs">
                <span>Keep Screen On in Visualizer</span>
                <input
                  type="checkbox"
                  checked={state.keepScreenOnVisualizer}
                  onChange={(e) => onUpdateState((p) => ({ ...p, keepScreenOnVisualizer: e.target.checked }))}
                />
              </label>
            </div>

            {state.controlMode === 'EXPERT' && (
              <div className={`p-3.5 rounded-2xl border ${cardBg}`}>
                <p className="text-xs font-semibold mb-2">Audio Output Routing (Expert)</p>
                <div className={`grid grid-cols-3 gap-1 p-1 rounded-xl ${variantBg}`}>
                  {(['AUTO', 'AUDIO_TRACK', 'AAUDIO'] as AudioOutputRouting[]).map((routing) => (
                    <button
                      key={routing}
                      type="button"
                      onClick={() => onUpdateState((p) => ({ ...p, outputRouting: routing }))}
                      className={`py-1.5 rounded-lg text-[11px] font-medium ${
                        state.outputRouting === routing ? accentBtn : mutedText
                      }`}
                    >
                      {routing === 'AUTO' ? 'Auto' : routing === 'AUDIO_TRACK' ? 'AudioTrack' : 'AAudio'}
                    </button>
                  ))}
                </div>
              </div>
            )}

            <div className={`p-3.5 rounded-2xl border ${cardBg}`}>
              <p className="text-xs font-semibold">Build &amp; Storage Summary</p>
              <p className={`text-[11px] mt-1 ${mutedText}`}>
                Package: com.auralis.audio · Min SDK 26 · Target SDK 36 · Room Presets: {state.presets.length}
              </p>
            </div>
          </>
        )}
      </div>

      {/* Android Compose NavigationBar */}
      <nav
        aria-label="Android bottom navigation preview"
        className={`grid grid-cols-6 border-t px-1 py-1.5 ${
          isDarkPreview ? 'bg-[#121820] border-[#324052]/60' : 'bg-white border-slate-200'
        }`}
      >
        {navItems.map((item) => {
          const active = activeScreen === item.id;
          return (
            <button
              key={item.id}
              type="button"
              onClick={() => onNavigate(item.id)}
              className={`flex flex-col items-center justify-center py-1.5 rounded-xl min-h-[44px] transition-colors ${
                active
                  ? isDarkPreview
                    ? 'text-[#56CCF2] bg-[#0A4358]/50'
                    : 'text-[#006788] bg-[#CDEEFF]/70'
                  : mutedText
              }`}
            >
              {item.icon}
              <span className="text-[10px] font-medium mt-0.5 leading-none">{item.label}</span>
            </button>
          );
        })}
      </nav>
    </div>
  );
};
