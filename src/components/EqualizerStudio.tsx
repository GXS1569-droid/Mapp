import React, { useEffect, useRef, useState } from 'react';
import { Edit2, Pause, Play, Plus, RotateCcw, Save, Trash2, Upload } from 'lucide-react';
import { WebAudioEqEngine } from '../audio/webAudioEqEngine';
import {
  AudioPreset,
  AuralisPreviewState,
  ControlMode,
  EqChannelAssignment,
  EqualizerTopology,
  MAX_PARAMETRIC_BANDS,
  ParametricFilterType,
  SUPPORTED_GAIN_RANGES,
} from '../types/auralis';
import { InteractiveEqGraph } from './InteractiveEqGraph';
import { RotaryKnob } from './RotaryKnob';

interface EqualizerStudioProps {
  state: AuralisPreviewState;
  isDark: boolean;
  onUpdateState: React.Dispatch<React.SetStateAction<AuralisPreviewState>>;
}

const FILTER_TYPES: { id: ParametricFilterType; label: string; short: string }[] = [
  { id: 'PEAKING', label: 'Peaking', short: 'PK' },
  { id: 'LOW_SHELF', label: 'Low Shelf', short: 'LS' },
  { id: 'HIGH_SHELF', label: 'High Shelf', short: 'HS' },
  { id: 'LOW_PASS', label: 'Low Pass', short: 'LP' },
  { id: 'HIGH_PASS', label: 'High Pass', short: 'HP' },
  { id: 'BAND_PASS', label: 'Band Pass', short: 'BP' },
  { id: 'NOTCH', label: 'Notch', short: 'NT' },
];

function formatFreq(hz: number): string {
  if (hz >= 1000) {
    const k = hz / 1000;
    return `${k >= 10 ? Math.round(k) : k.toFixed(1)} kHz`;
  }
  return `${Math.round(hz)} Hz`;
}

function formatDb(val: number): string {
  const rounded = Math.round(val * 10) / 10;
  return rounded > 0 ? `+${rounded.toFixed(1)}` : rounded.toFixed(1);
}

export const EqualizerStudio: React.FC<EqualizerStudioProps> = ({
  state,
  isDark,
  onUpdateState,
}) => {
  const eq = state.equalizer;
  const mode = state.controlMode;
  const activePreset = state.presets.find((p) => p.id === eq.activePresetId);
  const selectedBand =
    eq.parametricBands.find((b) => b.id === eq.selectedParametricBandId) ?? eq.parametricBands[0];

  const [newPresetName, setNewPresetName] = useState('');
  const [renamingId, setRenamingId] = useState<string | null>(null);
  const [renameValue, setRenameValue] = useState('');

  // Optional real Web Audio local file auditioning
  const audioRef = useRef<HTMLAudioElement | null>(null);
  const engineRef = useRef<WebAudioEqEngine | null>(null);
  const [loadedFileName, setLoadedFileName] = useState<string | null>(null);
  const [audioUrl, setAudioUrl] = useState<string | null>(null);
  const [isAuditionPlaying, setIsAuditionPlaying] = useState(false);

  useEffect(() => {
    if (engineRef.current) {
      engineRef.current.applyState(eq, state.effects);
    }
  }, [eq, state.effects]);

  useEffect(() => {
    return () => {
      if (audioUrl) URL.revokeObjectURL(audioUrl);
    };
  }, [audioUrl]);

  const handleLoadAudioFile = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    if (audioUrl) URL.revokeObjectURL(audioUrl);
    const nextUrl = URL.createObjectURL(file);
    setAudioUrl(nextUrl);
    setLoadedFileName(file.name);
    setIsAuditionPlaying(false);
  };

  const handleToggleAudition = async () => {
    const audioEl = audioRef.current;
    if (!audioEl || !audioUrl) return;
    if (!engineRef.current) {
      engineRef.current = new WebAudioEqEngine();
      engineRef.current.attachMediaElement(audioEl);
    }
    await engineRef.current.resumeIfSuspended();
    engineRef.current.applyState(eq, state.effects);
    if (audioEl.paused) {
      await audioEl.play();
      setIsAuditionPlaying(true);
    } else {
      audioEl.pause();
      setIsAuditionPlaying(false);
    }
  };

  const updateEq = (updater: (current: typeof eq) => typeof eq) => {
    onUpdateState((prev) => ({
      ...prev,
      equalizer: updater(prev.equalizer),
    }));
  };

  const handleResetEq = () => {
    updateEq((cur) => ({
      ...cur,
      preampDb: 0,
      bassDb: 0,
      trebleDb: 0,
      activePresetId: null,
      graphicBands: cur.graphicBands.map((b) => ({ ...b, gainDb: 0 })),
      parametricBands: cur.parametricBands.map((b) => ({ ...b, gainDb: 0 })),
    }));
  };

  const handleSaveNewPreset = () => {
    const trimmed = newPresetName.trim();
    if (!trimmed) return;
    const id = `custom_${Date.now()}`;
    const preset: AudioPreset = {
      id,
      name: trimmed,
      isBuiltIn: false,
      equalizerState: {
        ...eq,
        graphicBands: eq.graphicBands.map((b) => ({ ...b })),
        parametricBands: eq.parametricBands.map((b) => ({ ...b })),
        activePresetId: id,
      },
      effectsState: { ...state.effects },
    };
    onUpdateState((prev) => ({
      ...prev,
      presets: [preset, ...prev.presets],
      equalizer: { ...prev.equalizer, activePresetId: id },
    }));
    setNewPresetName('');
  };

  const handleUpdatePreset = (id: string) => {
    onUpdateState((prev) => ({
      ...prev,
      presets: prev.presets.map((p) =>
        p.id === id && !p.isBuiltIn
          ? {
              ...p,
              equalizerState: {
                ...prev.equalizer,
                graphicBands: prev.equalizer.graphicBands.map((b) => ({ ...b })),
                parametricBands: prev.equalizer.parametricBands.map((b) => ({ ...b })),
                activePresetId: id,
              },
              effectsState: { ...prev.effects },
            }
          : p
      ),
      equalizer: { ...prev.equalizer, activePresetId: id },
    }));
  };

  const handleConfirmRename = (id: string) => {
    const trimmed = renameValue.trim();
    if (trimmed) {
      onUpdateState((prev) => ({
        ...prev,
        presets: prev.presets.map((p) => (p.id === id && !p.isBuiltIn ? { ...p, name: trimmed } : p)),
      }));
    }
    setRenamingId(null);
    setRenameValue('');
  };

  const handleDeletePreset = (id: string) => {
    onUpdateState((prev) => ({
      ...prev,
      presets: prev.presets.filter((p) => !(p.id === id && !p.isBuiltIn)),
      equalizer: {
        ...prev.equalizer,
        activePresetId: prev.equalizer.activePresetId === id ? null : prev.equalizer.activePresetId,
      },
    }));
  };

  const handleApplyPreset = (preset: AudioPreset) => {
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

  const cardClass =
    'border border-slate-200 dark:border-[#324052] rounded-2xl bg-white dark:bg-[#121820] p-5';

  return (
    <div className="space-y-6">
      {/* Top Toolbar: EQ Master, Topology Switch, Control Mode, and Real Web Audio Audition */}
      <div className={cardClass}>
        <div className="flex flex-wrap items-center justify-between gap-4">
          <div>
            <div className="flex items-center gap-3">
              <h2 className="font-display text-lg font-semibold text-slate-900 dark:text-[#E6EDF5]">
                Equalizer System
              </h2>
              <button
                type="button"
                onClick={() => updateEq((c) => ({ ...c, enabled: !c.enabled }))}
                className={`px-3 py-1 rounded-lg text-xs font-medium transition-colors whitespace-nowrap shrink-0 ${
                  eq.enabled
                    ? 'bg-sky-600 text-white dark:bg-[#56CCF2] dark:text-[#002736]'
                    : 'bg-slate-200 text-slate-700 dark:bg-[#1B2430] dark:text-[#9BA8B8]'
                }`}
              >
                {eq.enabled ? 'EQ Active' : 'Bypassed'}
              </button>
            </div>
            <p className="text-xs text-slate-500 dark:text-[#9BA8B8] mt-1">
              Active Preset: {activePreset?.name ?? 'Custom / Modified'} · Shared across Graphic, Parametric &amp; Control Modes
            </p>
          </div>

          <div className="flex flex-wrap items-center gap-3">
            {/* Graphic vs Parametric Topology */}
            <div className="flex items-center gap-1 p-1 rounded-lg bg-slate-100 dark:bg-[#1B2430]">
              {(['GRAPHIC', 'PARAMETRIC'] as EqualizerTopology[]).map((topo) => (
                <button
                  key={topo}
                  type="button"
                  onClick={() => updateEq((c) => ({ ...c, topology: topo }))}
                  className={`px-3 py-1.5 text-xs font-medium rounded-md transition-colors whitespace-nowrap shrink-0 ${
                    eq.topology === topo
                      ? 'bg-white text-slate-900 shadow-sm dark:bg-[#56CCF2] dark:text-[#002736]'
                      : 'text-slate-600 dark:text-[#9BA8B8] hover:text-slate-900 dark:hover:text-white'
                  }`}
                >
                  {topo === 'GRAPHIC' ? 'Graphic EQ' : 'Parametric EQ'}
                </button>
              ))}
            </div>

            {/* Control Mode */}
            <div className="flex items-center gap-1 p-1 rounded-lg bg-slate-100 dark:bg-[#1B2430]">
              {(['BASIC', 'ADVANCED', 'EXPERT'] as ControlMode[]).map((m) => (
                <button
                  key={m}
                  type="button"
                  onClick={() => onUpdateState((p) => ({ ...p, controlMode: m }))}
                  className={`px-2.5 py-1.5 text-xs font-medium rounded-md transition-colors whitespace-nowrap shrink-0 ${
                    mode === m
                      ? 'bg-slate-900 text-white dark:bg-[#F0B45A] dark:text-[#332000]'
                      : 'text-slate-600 dark:text-[#9BA8B8] hover:text-slate-900 dark:hover:text-white'
                  }`}
                >
                  {m === 'BASIC' ? 'Basic' : m === 'ADVANCED' ? 'Advanced' : 'Expert'}
                </button>
              ))}
            </div>
          </div>
        </div>

        {/* Interactive Frequency-Response Graph */}
        <div className="mt-5">
          <InteractiveEqGraph
            equalizer={eq}
            isDark={isDark}
            height={250}
            onSelectParametricBand={(bandId) =>
              updateEq((c) => ({ ...c, selectedParametricBandId: bandId }))
            }
            onMoveParametricBand={(bandId, freq, gain) =>
              updateEq((c) => ({
                ...c,
                activePresetId: null,
                parametricBands: c.parametricBands.map((b) =>
                  b.id === bandId
                    ? {
                        ...b,
                        frequencyHz: Math.min(Math.max(freq, 20), 20000),
                        gainDb: Math.min(Math.max(gain, -c.gainRangeDb), c.gainRangeDb),
                      }
                    : b
                ),
              }))
            }
          />
          <div className="mt-2 flex flex-wrap items-center justify-between gap-2 text-xs text-slate-500 dark:text-[#9BA8B8]">
            <span>
              {eq.topology === 'PARAMETRIC'
                ? 'Drag band nodes directly on the graph to adjust Frequency & Gain'
                : 'Real-time biquad transfer function curve'}
            </span>
            <span className="font-mono tabular-nums">
              {!eq.stereoLinkEnabled && eq.topology === 'PARAMETRIC'
                ? 'Cyan: Left · Amber Dashed: Right'
                : 'Stereo Linked (L+R)'}{' '}
              · Range ±{eq.gainRangeDb} dB
            </span>
          </div>
        </div>

        {/* Real Web Audio Local File DSP Audition Bar */}
        <div className="mt-4 pt-4 border-t border-slate-200 dark:border-[#324052]/70 flex flex-wrap items-center justify-between gap-3">
          <div className="text-xs text-slate-600 dark:text-[#9BA8B8]">
            <span className="font-medium text-slate-900 dark:text-[#E6EDF5]">
              Web Audio Biquad DSP Audition:
            </span>{' '}
            {loadedFileName
              ? `${loadedFileName} (live Web Audio BiquadFilterNode chain active)`
              : 'Load a local audio file to test real EQ processing in the browser'}
          </div>
          <div className="flex items-center gap-2">
            <label className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg border border-slate-300 dark:border-[#324052] text-xs font-medium cursor-pointer hover:bg-slate-50 dark:hover:bg-[#1B2430]">
              <Upload className="w-3.5 h-3.5" />
              <span>Load Audio File</span>
              <input type="file" accept="audio/*" onChange={handleLoadAudioFile} className="hidden" />
            </label>
            <button
              type="button"
              disabled={!audioUrl}
              onClick={handleToggleAudition}
              className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-slate-900 text-white dark:bg-[#56CCF2] dark:text-[#002736] text-xs font-medium disabled:opacity-40"
            >
              {isAuditionPlaying ? <Pause className="w-3.5 h-3.5" /> : <Play className="w-3.5 h-3.5" />}
              <span>{isAuditionPlaying ? 'Pause' : 'Play'}</span>
            </button>
            <audio
              ref={audioRef}
              src={audioUrl ?? undefined}
              onEnded={() => setIsAuditionPlaying(false)}
              className="hidden"
            />
          </div>
        </div>
      </div>

      {/* Middle Section: Global Tone Strip + Active EQ Mode Controls */}
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
        {/* Global Controls & Bass/Treble Knobs */}
        <div className={`lg:col-span-4 space-y-5 ${cardClass}`}>
          <div className="flex items-center justify-between">
            <h3 className="font-display text-sm font-semibold text-slate-900 dark:text-[#E6EDF5]">
              Global Equalization
            </h3>
            <button
              type="button"
              onClick={handleResetEq}
              className="inline-flex items-center gap-1 text-xs text-slate-600 dark:text-[#9BA8B8] hover:text-slate-900 dark:hover:text-white"
            >
              <RotateCcw className="w-3.5 h-3.5" />
              <span>Reset</span>
            </button>
          </div>

          <div className="flex items-center justify-around py-2">
            {mode !== 'BASIC' && (
              <RotaryKnob
                label="Preamp"
                value={eq.preampDb}
                min={-12}
                max={12}
                defaultValue={0}
                formattedValue={`${formatDb(eq.preampDb)} dB`}
                isDark={isDark}
                onChange={(val) =>
                  updateEq((c) => ({ ...c, preampDb: Math.round(val * 10) / 10, activePresetId: null }))
                }
              />
            )}
            <RotaryKnob
              label="Bass"
              value={eq.bassDb}
              min={-12}
              max={12}
              defaultValue={0}
              formattedValue={`${formatDb(eq.bassDb)} dB`}
              isDark={isDark}
              onChange={(val) =>
                updateEq((c) => ({ ...c, bassDb: Math.round(val * 10) / 10, activePresetId: null }))
              }
            />
            <RotaryKnob
              label="Treble"
              value={eq.trebleDb}
              min={-12}
              max={12}
              defaultValue={0}
              formattedValue={`${formatDb(eq.trebleDb)} dB`}
              isDark={isDark}
              onChange={(val) =>
                updateEq((c) => ({ ...c, trebleDb: Math.round(val * 10) / 10, activePresetId: null }))
              }
            />
          </div>

          {mode !== 'BASIC' && (
            <div className="pt-3 border-t border-slate-200 dark:border-[#324052]/70">
              <p className="text-xs text-slate-600 dark:text-[#9BA8B8] mb-2">Gain Scale Range</p>
              <div className="grid grid-cols-4 gap-1 p-1 rounded-lg bg-slate-100 dark:bg-[#1B2430]">
                {SUPPORTED_GAIN_RANGES.map((r) => (
                  <button
                    key={r}
                    type="button"
                    onClick={() =>
                      updateEq((c) => ({
                        ...c,
                        gainRangeDb: r,
                        graphicBands: c.graphicBands.map((b) => ({
                          ...b,
                          gainDb: Math.min(Math.max(b.gainDb, -r), r),
                        })),
                        parametricBands: c.parametricBands.map((b) => ({
                          ...b,
                          gainDb: Math.min(Math.max(b.gainDb, -r), r),
                        })),
                      }))
                    }
                    className={`py-1.5 rounded-md text-xs font-mono transition-colors ${
                      eq.gainRangeDb === r
                        ? 'bg-white text-slate-900 shadow-sm dark:bg-[#56CCF2] dark:text-[#002736]'
                        : 'text-slate-600 dark:text-[#9BA8B8]'
                    }`}
                  >
                    ±{r}
                  </button>
                ))}
              </div>
            </div>
          )}

          {/* Preset Manager */}
          <div className="pt-4 border-t border-slate-200 dark:border-[#324052]/70 space-y-3">
            <h3 className="font-display text-sm font-semibold text-slate-900 dark:text-[#E6EDF5]">
              Presets (Persistent)
            </h3>
            <div className="flex gap-2">
              <input
                type="text"
                value={newPresetName}
                onChange={(e) => setNewPresetName(e.target.value)}
                placeholder="New preset name..."
                className="flex-1 min-w-0 px-3 py-1.5 rounded-lg border border-slate-300 dark:border-[#324052] bg-transparent text-xs focus:outline-none focus:ring-2 focus:ring-sky-500"
              />
              <button
                type="button"
                onClick={handleSaveNewPreset}
                className="px-3 py-1.5 rounded-lg bg-slate-900 text-white dark:bg-[#56CCF2] dark:text-[#002736] text-xs font-medium whitespace-nowrap shrink-0"
              >
                Save New
              </button>
            </div>

            <div className="divide-y divide-slate-100 dark:divide-[#324052]/50 max-h-[250px] overflow-y-auto">
              {state.presets.map((preset) => {
                const isActive = preset.id === eq.activePresetId;
                return (
                  <div key={preset.id} className="py-2 flex items-center justify-between gap-2">
                    {renamingId === preset.id ? (
                      <div className="flex items-center gap-1.5 flex-1">
                        <input
                          type="text"
                          value={renameValue}
                          onChange={(e) => setRenameValue(e.target.value)}
                          className="flex-1 px-2 py-1 text-xs rounded border border-slate-300 dark:border-[#324052] bg-transparent"
                        />
                        <button
                          type="button"
                          onClick={() => handleConfirmRename(preset.id)}
                          className="px-2 py-1 text-xs rounded bg-sky-600 text-white"
                        >
                          OK
                        </button>
                      </div>
                    ) : (
                      <>
                        <button
                          type="button"
                          onClick={() => handleApplyPreset(preset)}
                          className="text-left flex-1 min-w-0"
                        >
                          <p
                            className={`text-xs font-medium truncate ${
                              isActive
                                ? 'text-sky-700 dark:text-[#56CCF2]'
                                : 'text-slate-900 dark:text-[#E6EDF5]'
                            }`}
                          >
                            {preset.name}
                          </p>
                          <p className="text-[11px] text-slate-500 dark:text-[#9BA8B8]">
                            {preset.equalizerState.topology === 'PARAMETRIC' ? 'Parametric' : 'Graphic'} ·{' '}
                            {preset.isBuiltIn ? 'Built-in' : 'Custom'}
                          </p>
                        </button>

                        {!preset.isBuiltIn && (
                          <div className="flex items-center gap-1 shrink-0">
                            <button
                              type="button"
                              title="Update preset with current EQ"
                              onClick={() => handleUpdatePreset(preset.id)}
                              className="p-1.5 rounded hover:bg-slate-100 dark:hover:bg-[#1B2430] text-slate-500 dark:text-[#9BA8B8]"
                            >
                              <Save className="w-3.5 h-3.5" />
                            </button>
                            <button
                              type="button"
                              title="Rename preset"
                              onClick={() => {
                                setRenamingId(preset.id);
                                setRenameValue(preset.name);
                              }}
                              className="p-1.5 rounded hover:bg-slate-100 dark:hover:bg-[#1B2430] text-slate-500 dark:text-[#9BA8B8]"
                            >
                              <Edit2 className="w-3.5 h-3.5" />
                            </button>
                            <button
                              type="button"
                              title="Delete preset"
                              onClick={() => handleDeletePreset(preset.id)}
                              className="p-1.5 rounded hover:bg-slate-100 dark:hover:bg-[#1B2430] text-rose-500"
                            >
                              <Trash2 className="w-3.5 h-3.5" />
                            </button>
                          </div>
                        )}
                      </>
                    )}
                  </div>
                );
              })}
            </div>
          </div>
        </div>

        {/* Right Panel: Graphic Faders OR Parametric Band Controls */}
        <div className={`lg:col-span-8 ${cardClass}`}>
          {eq.topology === 'GRAPHIC' ? (
            <div className="space-y-4">
              <div className="flex items-center justify-between">
                <h3 className="font-display text-sm font-semibold text-slate-900 dark:text-[#E6EDF5]">
                  {mode === 'BASIC' ? 'Graphic Equalizer (5-Band Essential)' : 'Graphic Equalizer (10-Band)'}
                </h3>
                <span className="font-mono text-xs text-slate-500 dark:text-[#9BA8B8] tabular-nums">
                  Range ±{eq.gainRangeDb} dB
                </span>
              </div>

              <div
                className={`grid gap-3 pt-2 ${
                  mode === 'BASIC' ? 'grid-cols-5' : 'grid-cols-5 sm:grid-cols-10'
                }`}
              >
                {(mode === 'BASIC'
                  ? eq.graphicBands.filter((_, idx) => idx % 2 === 0)
                  : eq.graphicBands
                ).map((band) => (
                  <div key={band.index} className="flex flex-col items-center gap-2">
                    <span className="font-mono text-[11px] tabular-nums text-sky-700 dark:text-[#56CCF2]">
                      {formatDb(band.gainDb)}
                    </span>
                    <div className="h-44 flex items-center justify-center">
                      <input
                        type="range"
                        min={-eq.gainRangeDb}
                        max={eq.gainRangeDb}
                        step={0.5}
                        value={band.gainDb}
                        aria-label={`${formatFreq(band.centerFrequencyHz)} gain`}
                        onChange={(e) => {
                          const val = parseFloat(e.target.value);
                          updateEq((c) => ({
                            ...c,
                            activePresetId: null,
                            graphicBands: c.graphicBands.map((b) =>
                              b.index === band.index ? { ...b, gainDb: val } : b
                            ),
                          }));
                        }}
                        style={{ writingMode: 'vertical-lr', direction: 'rtl' }}
                        className="h-40 w-6 accent-sky-500 cursor-pointer"
                      />
                    </div>
                    <span className="font-mono text-[10px] text-slate-500 dark:text-[#9BA8B8] tabular-nums">
                      {band.centerFrequencyHz >= 1000
                        ? `${band.centerFrequencyHz / 1000}k`
                        : Math.round(band.centerFrequencyHz)}
                    </span>
                  </div>
                ))}
              </div>
            </div>
          ) : (
            <div className="space-y-5">
              {/* Parametric Header + Stereo Link + Add Band */}
              <div className="flex flex-wrap items-center justify-between gap-3">
                <div className="flex items-center gap-3">
                  <h3 className="font-display text-sm font-semibold text-slate-900 dark:text-[#E6EDF5]">
                    Parametric Bands ({eq.parametricBands.length}/{MAX_PARAMETRIC_BANDS})
                  </h3>
                  <button
                    type="button"
                    onClick={() => updateEq((c) => ({ ...c, stereoLinkEnabled: !c.stereoLinkEnabled }))}
                    className={`px-2.5 py-1 rounded-md text-xs font-medium border transition-colors ${
                      eq.stereoLinkEnabled
                        ? 'border-slate-300 dark:border-[#324052] text-slate-700 dark:text-[#E6EDF5]'
                        : 'border-amber-500/60 text-amber-700 dark:text-[#F0B45A] bg-amber-500/10'
                    }`}
                  >
                    {eq.stereoLinkEnabled ? 'Stereo Linked (L+R)' : 'Independent L / R'}
                  </button>
                </div>

                {mode !== 'BASIC' && (
                  <button
                    type="button"
                    disabled={eq.parametricBands.length >= MAX_PARAMETRIC_BANDS}
                    onClick={() => {
                      const newId = `peq_${Date.now()}`;
                      updateEq((c) => ({
                        ...c,
                        activePresetId: null,
                        selectedParametricBandId: newId,
                        parametricBands: [
                          ...c.parametricBands,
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
                      }));
                    }}
                    className="inline-flex items-center gap-1 px-3 py-1.5 rounded-lg border border-slate-300 dark:border-[#324052] text-xs font-medium disabled:opacity-40 hover:bg-slate-50 dark:hover:bg-[#1B2430]"
                  >
                    <Plus className="w-3.5 h-3.5" />
                    <span>Add Band</span>
                  </button>
                )}
              </div>

              {/* Band Strip */}
              <div className="flex flex-wrap gap-2">
                {eq.parametricBands.map((band, idx) => {
                  const isSelected = band.id === selectedBand?.id;
                  return (
                    <button
                      key={band.id}
                      type="button"
                      onClick={() => updateEq((c) => ({ ...c, selectedParametricBandId: band.id }))}
                      className={`px-3 py-1.5 rounded-lg text-xs font-mono border transition-colors ${
                        isSelected
                          ? 'bg-slate-900 text-white border-slate-900 dark:bg-[#56CCF2] dark:text-[#002736] dark:border-[#56CCF2]'
                          : 'border-slate-200 dark:border-[#324052] text-slate-600 dark:text-[#9BA8B8] hover:border-slate-400'
                      } ${!band.enabled ? 'opacity-50' : ''}`}
                    >
                      B{idx + 1} · {FILTER_TYPES.find((t) => t.id === band.filterType)?.short} ·{' '}
                      {formatFreq(band.frequencyHz)}
                      {!eq.stereoLinkEnabled && band.channel !== 'STEREO_LINKED'
                        ? ` (${band.channel === 'LEFT_ONLY' ? 'L' : 'R'})`
                        : ''}
                    </button>
                  );
                })}
              </div>

              {selectedBand && (
                <div className="pt-4 border-t border-slate-200 dark:border-[#324052]/70 space-y-5">
                  <div className="flex flex-wrap items-center justify-between gap-3">
                    <div className="flex items-center gap-3">
                      <label className="inline-flex items-center gap-2 text-xs font-medium cursor-pointer">
                        <input
                          type="checkbox"
                          checked={selectedBand.enabled}
                          onChange={(e) =>
                            updateEq((c) => ({
                              ...c,
                              activePresetId: null,
                              parametricBands: c.parametricBands.map((b) =>
                                b.id === selectedBand.id ? { ...b, enabled: e.target.checked } : b
                              ),
                            }))
                          }
                        />
                        <span>Band Enabled</span>
                      </label>
                    </div>

                    {eq.parametricBands.length > 1 && mode !== 'BASIC' && (
                      <button
                        type="button"
                        onClick={() =>
                          updateEq((c) => {
                            const remaining = c.parametricBands.filter((b) => b.id !== selectedBand.id);
                            return {
                              ...c,
                              activePresetId: null,
                              parametricBands: remaining,
                              selectedParametricBandId: remaining[0]?.id ?? '',
                            };
                          })
                        }
                        className="inline-flex items-center gap-1 text-xs text-rose-500 hover:underline"
                      >
                        <Trash2 className="w-3.5 h-3.5" />
                        <span>Remove Band</span>
                      </button>
                    )}
                  </div>

                  {/* Frequency, Gain, Q Rotary Knobs */}
                  <div className="grid grid-cols-3 gap-4 py-2">
                    <RotaryKnob
                      label="Frequency"
                      value={selectedBand.frequencyHz}
                      min={20}
                      max={20000}
                      defaultValue={1000}
                      logarithmic
                      size={84}
                      formattedValue={formatFreq(selectedBand.frequencyHz)}
                      isDark={isDark}
                      onChange={(freq) =>
                        updateEq((c) => ({
                          ...c,
                          activePresetId: null,
                          parametricBands: c.parametricBands.map((b) =>
                            b.id === selectedBand.id ? { ...b, frequencyHz: Math.round(freq) } : b
                          ),
                        }))
                      }
                    />
                    <RotaryKnob
                      label="Gain"
                      value={selectedBand.gainDb}
                      min={-eq.gainRangeDb}
                      max={eq.gainRangeDb}
                      defaultValue={0}
                      size={84}
                      formattedValue={`${formatDb(selectedBand.gainDb)} dB`}
                      isDark={isDark}
                      onChange={(gain) =>
                        updateEq((c) => ({
                          ...c,
                          activePresetId: null,
                          parametricBands: c.parametricBands.map((b) =>
                            b.id === selectedBand.id
                              ? { ...b, gainDb: Math.round(gain * 10) / 10 }
                              : b
                          ),
                        }))
                      }
                    />
                    <RotaryKnob
                      label="Q / Bandwidth"
                      value={selectedBand.qFactor}
                      min={0.2}
                      max={12}
                      defaultValue={1.0}
                      size={84}
                      formattedValue={selectedBand.qFactor.toFixed(2)}
                      isDark={isDark}
                      onChange={(q) =>
                        updateEq((c) => ({
                          ...c,
                          activePresetId: null,
                          parametricBands: c.parametricBands.map((b) =>
                            b.id === selectedBand.id
                              ? { ...b, qFactor: Math.round(q * 100) / 100 }
                              : b
                          ),
                        }))
                      }
                    />
                  </div>

                  {/* Filter Type Selector */}
                  <div>
                    <p className="text-xs text-slate-500 dark:text-[#9BA8B8] mb-2">Filter Type</p>
                    <div className="flex flex-wrap gap-1.5">
                      {FILTER_TYPES.map((ft) => (
                        <button
                          key={ft.id}
                          type="button"
                          onClick={() =>
                            updateEq((c) => ({
                              ...c,
                              activePresetId: null,
                              parametricBands: c.parametricBands.map((b) =>
                                b.id === selectedBand.id ? { ...b, filterType: ft.id } : b
                              ),
                            }))
                          }
                          className={`px-2.5 py-1.5 rounded-lg text-xs font-medium border transition-colors ${
                            selectedBand.filterType === ft.id
                              ? 'bg-slate-900 text-white border-slate-900 dark:bg-[#56CCF2] dark:text-[#002736] dark:border-[#56CCF2]'
                              : 'border-slate-200 dark:border-[#324052] text-slate-600 dark:text-[#9BA8B8]'
                          }`}
                        >
                          {ft.label}
                        </button>
                      ))}
                    </div>
                  </div>

                  {/* Per-Band L/R Channel Assignment when Unlinked */}
                  {!eq.stereoLinkEnabled && (
                    <div>
                      <p className="text-xs text-slate-500 dark:text-[#9BA8B8] mb-2">
                        Channel Routing (Dual-Mono)
                      </p>
                      <div className="grid grid-cols-3 gap-1 p-1 rounded-lg bg-slate-100 dark:bg-[#1B2430]">
                        {(
                          [
                            { id: 'STEREO_LINKED', label: 'Stereo (L+R)' },
                            { id: 'LEFT_ONLY', label: 'Left (L)' },
                            { id: 'RIGHT_ONLY', label: 'Right (R)' },
                          ] as { id: EqChannelAssignment; label: string }[]
                        ).map((ch) => (
                          <button
                            key={ch.id}
                            type="button"
                            onClick={() =>
                              updateEq((c) => ({
                                ...c,
                                activePresetId: null,
                                parametricBands: c.parametricBands.map((b) =>
                                  b.id === selectedBand.id ? { ...b, channel: ch.id } : b
                                ),
                              }))
                            }
                            className={`py-1.5 rounded-md text-xs font-medium transition-colors ${
                              selectedBand.channel === ch.id
                                ? 'bg-white text-slate-900 shadow-sm dark:bg-[#F0B45A] dark:text-[#332000]'
                                : 'text-slate-600 dark:text-[#9BA8B8]'
                            }`}
                          >
                            {ch.label}
                          </button>
                        ))}
                      </div>
                    </div>
                  )}
                </div>
              )}
            </div>
          )}
        </div>
      </div>
    </div>
  );
};
