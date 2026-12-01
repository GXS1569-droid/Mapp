import React, { useEffect, useRef, useState } from 'react';
import { Copy, Edit2, Pause, Play, RotateCcw, Save, Trash2, Upload } from 'lucide-react';
import { WebAudioDspEngine } from '../audio/webAudioDspEngine';
import {
  AudioEffectsState,
  CompressorDetectorMode,
  ControlMode,
  EffectPreset,
  ReverbPreset,
  applyReverbPresetDefaults,
  createDefaultEffectsState,
} from '../types/auralis';
import type { AuralisPreviewState } from '../types/auralis';
import { RotaryKnob } from './RotaryKnob';

interface EffectsStudioProps {
  state: AuralisPreviewState;
  isDark: boolean;
  onUpdateState: React.Dispatch<React.SetStateAction<AuralisPreviewState>>;
}

const REVERB_PRESETS: { id: ReverbPreset; label: string }[] = [
  { id: 'NONE', label: 'None' },
  { id: 'SMALL_ROOM', label: 'Small Room' },
  { id: 'STUDIO', label: 'Studio' },
  { id: 'CONCERT_HALL', label: 'Concert Hall' },
  { id: 'PLATE', label: 'Plate' },
  { id: 'CUSTOM', label: 'Custom' },
];

function formatDb(val: number): string {
  const r = Math.round(val * 10) / 10;
  return r > 0 ? `+${r.toFixed(1)}` : r.toFixed(1);
}

function formatBalance(val: number): string {
  if (val < -0.04) return `L ${Math.round(-val * 100)}%`;
  if (val > 0.04) return `R ${Math.round(val * 100)}%`;
  return 'Center';
}

export const EffectsStudio: React.FC<EffectsStudioProps> = ({
  state,
  isDark,
  onUpdateState,
}) => {
  const fx = state.effects;
  const mode = state.controlMode;
  const activePreset = state.effectPresets.find((p) => p.id === fx.activeEffectPresetId);

  const [newPresetName, setNewPresetName] = useState('');
  const [renamingId, setRenamingId] = useState<string | null>(null);
  const [renameValue, setRenameValue] = useState('');

  // Local audio file Web Audio auditioning (runs both EQ + Effects)
  const audioRef = useRef<HTMLAudioElement | null>(null);
  const engineRef = useRef<WebAudioDspEngine | null>(null);
  const [loadedFileName, setLoadedFileName] = useState<string | null>(null);
  const [audioUrl, setAudioUrl] = useState<string | null>(null);
  const [isAuditionPlaying, setIsAuditionPlaying] = useState(false);

  useEffect(() => {
    if (engineRef.current) {
      engineRef.current.applyChainState(state.equalizer, fx);
    }
  }, [state.equalizer, fx]);

  useEffect(() => {
    return () => {
      if (audioUrl) URL.revokeObjectURL(audioUrl);
    };
  }, [audioUrl]);

  const handleLoadAudioFile = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    if (audioUrl) URL.revokeObjectURL(audioUrl);
    setAudioUrl(URL.createObjectURL(file));
    setLoadedFileName(file.name);
    setIsAuditionPlaying(false);
  };

  const handleToggleAudition = async () => {
    const audioEl = audioRef.current;
    if (!audioEl || !audioUrl) return;
    if (!engineRef.current) {
      engineRef.current = new WebAudioDspEngine();
      engineRef.current.attachMediaElement(audioEl);
    }
    await engineRef.current.resumeIfSuspended();
    engineRef.current.applyChainState(state.equalizer, fx);
    if (audioEl.paused) {
      await audioEl.play();
      setIsAuditionPlaying(true);
    } else {
      audioEl.pause();
      setIsAuditionPlaying(false);
    }
  };

  const updateFx = (updater: (current: AudioEffectsState) => AudioEffectsState) => {
    onUpdateState((prev) => ({
      ...prev,
      effects: {
        ...updater(prev.effects),
        activeEffectPresetId: null,
      },
    }));
  };

  const handleResetEffects = () => {
    onUpdateState((prev) => ({
      ...prev,
      effects: {
        ...createDefaultEffectsState(),
        activeEffectPresetId: null,
      },
    }));
  };

  const handleSaveNewPreset = () => {
    const trimmed = newPresetName.trim();
    if (!trimmed) return;
    const id = `fx_custom_${Date.now()}`;
    const preset: EffectPreset = {
      id,
      name: trimmed,
      isBuiltIn: false,
      effectsState: { ...fx, activeEffectPresetId: id },
    };
    onUpdateState((prev) => ({
      ...prev,
      effectPresets: [preset, ...prev.effectPresets],
      effects: { ...prev.effects, activeEffectPresetId: id },
    }));
    setNewPresetName('');
  };

  const handleUpdatePreset = (id: string) => {
    onUpdateState((prev) => ({
      ...prev,
      effectPresets: prev.effectPresets.map((p) =>
        p.id === id && !p.isBuiltIn
          ? { ...p, effectsState: { ...prev.effects, activeEffectPresetId: id } }
          : p
      ),
      effects: { ...prev.effects, activeEffectPresetId: id },
    }));
  };

  const handleConfirmRename = (id: string) => {
    const trimmed = renameValue.trim();
    if (trimmed) {
      onUpdateState((prev) => ({
        ...prev,
        effectPresets: prev.effectPresets.map((p) =>
          p.id === id && !p.isBuiltIn ? { ...p, name: trimmed } : p
        ),
      }));
    }
    setRenamingId(null);
    setRenameValue('');
  };

  const handleDuplicatePreset = (source: EffectPreset) => {
    const id = `fx_custom_${Date.now()}`;
    const copy: EffectPreset = {
      id,
      name: `${source.name} (Copy)`,
      isBuiltIn: false,
      effectsState: { ...source.effectsState, activeEffectPresetId: id },
    };
    onUpdateState((prev) => ({
      ...prev,
      effectPresets: [copy, ...prev.effectPresets],
      effects: { ...copy.effectsState },
    }));
  };

  const handleDeletePreset = (id: string) => {
    onUpdateState((prev) => ({
      ...prev,
      effectPresets: prev.effectPresets.filter((p) => !(p.id === id && !p.isBuiltIn)),
      effects: {
        ...prev.effects,
        activeEffectPresetId:
          prev.effects.activeEffectPresetId === id ? null : prev.effects.activeEffectPresetId,
      },
    }));
  };

  const handleApplyPreset = (preset: EffectPreset) => {
    onUpdateState((prev) => ({
      ...prev,
      effects: { ...preset.effectsState, activeEffectPresetId: preset.id },
    }));
  };

  const cardClass =
    'border border-slate-200 dark:border-[#324052] rounded-2xl bg-white dark:bg-[#121820] p-5';

  return (
    <div className="space-y-6">
      {/* Top Bar: Master Engine, Control Modes, Web Audio Audition */}
      <div className={cardClass}>
        <div className="flex flex-wrap items-center justify-between gap-4">
          <div>
            <div className="flex items-center gap-3">
              <h2 className="font-display text-lg font-semibold text-slate-900 dark:text-[#E6EDF5]">
                Audio Effects Engine
              </h2>
              <button
                type="button"
                onClick={() =>
                  onUpdateState((p) => ({
                    ...p,
                    effects: { ...p.effects, effectsMasterEnabled: !p.effects.effectsMasterEnabled },
                  }))
                }
                className={`px-3 py-1 rounded-lg text-xs font-medium transition-colors whitespace-nowrap shrink-0 ${
                  fx.effectsMasterEnabled
                    ? 'bg-sky-600 text-white dark:bg-[#56CCF2] dark:text-[#002736]'
                    : 'bg-slate-200 text-slate-700 dark:bg-[#1B2430] dark:text-[#9BA8B8]'
                }`}
              >
                {fx.effectsMasterEnabled ? 'Effects Active' : 'Bypassed'}
              </button>
            </div>
            <p className="text-xs text-slate-500 dark:text-[#9BA8B8] mt-1">
              Active Preset: {activePreset?.name ?? 'Custom Chain'} · Shared across Basic, Advanced &amp; Expert Modes
            </p>
          </div>

          <div className="flex flex-wrap items-center gap-3">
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
            <button
              type="button"
              onClick={handleResetEffects}
              className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg border border-slate-300 dark:border-[#324052] text-xs font-medium text-slate-700 dark:text-[#E6EDF5] hover:bg-slate-50 dark:hover:bg-[#1B2430]"
            >
              <RotateCcw className="w-3.5 h-3.5" />
              <span>Reset Effects</span>
            </button>
          </div>
        </div>

        {/* Real Web Audio Local File DSP Audition Bar */}
        <div className="mt-4 pt-4 border-t border-slate-200 dark:border-[#324052]/70 flex flex-wrap items-center justify-between gap-3">
          <div className="text-xs text-slate-600 dark:text-[#9BA8B8] max-w-2xl">
            <span className="font-medium text-slate-900 dark:text-[#E6EDF5]">
              Web Audio EQ + Effects Chain Audition:
            </span>{' '}
            {loadedFileName
              ? `${loadedFileName} (running live EQ + shelves, M/S width, crossfeed, DynamicsCompressor, Convolver reverb & limiter)`
              : 'Load a local audio file to audition live EQ + Effects processing in the browser. Android DSP adds Peak/RMS & dual-mono compressor linking in PCM.'}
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

      {/* Main Grid */}
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
        {/* Left Column: Gain Stage, Tone Enhancement, Presets */}
        <div className="lg:col-span-4 space-y-6">
          <div className={cardClass}>
            <h3 className="font-display text-sm font-semibold text-slate-900 dark:text-[#E6EDF5]">
              Gain Stage &amp; Tone Enhancement
            </h3>

            {mode !== 'BASIC' && (
              <div className="mt-4 flex items-center justify-around pb-4 border-b border-slate-200 dark:border-[#324052]/70">
                <RotaryKnob
                  label="Preamp"
                  value={fx.preampDb}
                  min={-12}
                  max={12}
                  defaultValue={0}
                  formattedValue={`${formatDb(fx.preampDb)} dB`}
                  isDark={isDark}
                  onChange={(v) => updateFx((c) => ({ ...c, preampDb: Math.round(v * 10) / 10 }))}
                />
                <RotaryKnob
                  label="Output Gain"
                  value={fx.outputGainDb}
                  min={-24}
                  max={12}
                  defaultValue={0}
                  formattedValue={`${formatDb(fx.outputGainDb)} dB`}
                  isDark={isDark}
                  onChange={(v) => updateFx((c) => ({ ...c, outputGainDb: Math.round(v * 10) / 10 }))}
                />
              </div>
            )}

            {/* Bass Enhancement */}
            <div className="mt-4 space-y-3">
              <div className="flex items-center justify-between">
                <span className="text-xs font-medium text-slate-800 dark:text-[#E6EDF5]">
                  Bass Enhancement
                </span>
                <input
                  type="checkbox"
                  checked={fx.bassBoostEnabled}
                  onChange={(e) => updateFx((c) => ({ ...c, bassBoostEnabled: e.target.checked }))}
                />
              </div>
              {mode === 'BASIC' ? (
                <input
                  type="range"
                  min={0}
                  max={1}
                  step={0.05}
                  disabled={!fx.bassBoostEnabled}
                  value={fx.bassBoostStrength}
                  onChange={(e) =>
                    updateFx((c) => ({ ...c, bassBoostStrength: parseFloat(e.target.value) }))
                  }
                  className="w-full accent-sky-500"
                />
              ) : (
                <div className="flex items-center justify-around">
                  <RotaryKnob
                    label="Bass Boost"
                    value={fx.bassBoostStrength}
                    min={0}
                    max={1}
                    defaultValue={0}
                    size={64}
                    formattedValue={`${Math.round(fx.bassBoostStrength * 100)}%`}
                    isDark={isDark}
                    onChange={(v) => updateFx((c) => ({ ...c, bassBoostStrength: v }))}
                  />
                  {mode === 'EXPERT' && (
                    <RotaryKnob
                      label="Bass Freq"
                      value={fx.bassCenterFreqHz}
                      min={40}
                      max={160}
                      defaultValue={85}
                      size={64}
                      formattedValue={`${Math.round(fx.bassCenterFreqHz)} Hz`}
                      isDark={isDark}
                      onChange={(v) => updateFx((c) => ({ ...c, bassCenterFreqHz: Math.round(v) }))}
                    />
                  )}
                </div>
              )}
            </div>

            {/* Treble Enhancement */}
            <div className="mt-4 pt-4 border-t border-slate-200 dark:border-[#324052]/70 space-y-3">
              <div className="flex items-center justify-between">
                <span className="text-xs font-medium text-slate-800 dark:text-[#E6EDF5]">
                  Treble Enhancement
                </span>
                <input
                  type="checkbox"
                  checked={fx.trebleBoostEnabled}
                  onChange={(e) => updateFx((c) => ({ ...c, trebleBoostEnabled: e.target.checked }))}
                />
              </div>
              {mode === 'BASIC' ? (
                <input
                  type="range"
                  min={0}
                  max={1}
                  step={0.05}
                  disabled={!fx.trebleBoostEnabled}
                  value={fx.trebleBoostStrength}
                  onChange={(e) =>
                    updateFx((c) => ({ ...c, trebleBoostStrength: parseFloat(e.target.value) }))
                  }
                  className="w-full accent-sky-500"
                />
              ) : (
                <div className="flex items-center justify-around">
                  <RotaryKnob
                    label="Treble Boost"
                    value={fx.trebleBoostStrength}
                    min={0}
                    max={1}
                    defaultValue={0}
                    size={64}
                    formattedValue={`${Math.round(fx.trebleBoostStrength * 100)}%`}
                    isDark={isDark}
                    onChange={(v) => updateFx((c) => ({ ...c, trebleBoostStrength: v }))}
                  />
                  {mode === 'EXPERT' && (
                    <RotaryKnob
                      label="Treble Freq"
                      value={fx.trebleCenterFreqHz}
                      min={4000}
                      max={16000}
                      defaultValue={9500}
                      logarithmic
                      size={64}
                      formattedValue={`${(fx.trebleCenterFreqHz / 1000).toFixed(1)} kHz`}
                      isDark={isDark}
                      onChange={(v) =>
                        updateFx((c) => ({ ...c, trebleCenterFreqHz: Math.round(v) }))
                      }
                    />
                  )}
                </div>
              )}
            </div>
          </div>

          {/* Multi-Effect Preset Manager */}
          <div className={`${cardClass} space-y-3`}>
            <h3 className="font-display text-sm font-semibold text-slate-900 dark:text-[#E6EDF5]">
              Effect Presets (Persistent)
            </h3>
            <div className="flex gap-2">
              <input
                type="text"
                value={newPresetName}
                onChange={(e) => setNewPresetName(e.target.value)}
                placeholder="New effect preset..."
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

            <div className="divide-y divide-slate-100 dark:divide-[#324052]/50 max-h-[300px] overflow-y-auto">
              {state.effectPresets.map((preset) => {
                const isActive = preset.id === fx.activeEffectPresetId;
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
                            {preset.isBuiltIn ? 'Built-in' : 'Custom'} ·{' '}
                            {preset.effectsState.compressorEnabled ? 'Comp · ' : ''}
                            {preset.effectsState.reverbEnabled
                              ? `${preset.effectsState.reverbPreset.replace('_', ' ')} · `
                              : ''}
                            {preset.effectsState.limiterEnabled ? 'Limiter' : 'Unclamped'}
                          </p>
                        </button>

                        <div className="flex items-center gap-1 shrink-0">
                          <button
                            type="button"
                            title="Duplicate preset"
                            onClick={() => handleDuplicatePreset(preset)}
                            className="p-1.5 rounded hover:bg-slate-100 dark:hover:bg-[#1B2430] text-slate-500 dark:text-[#9BA8B8]"
                          >
                            <Copy className="w-3.5 h-3.5" />
                          </button>
                          {!preset.isBuiltIn && (
                            <>
                              <button
                                type="button"
                                title="Overwrite preset with current settings"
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
                            </>
                          )}
                        </div>
                      </>
                    )}
                  </div>
                );
              })}
            </div>
          </div>
        </div>

        {/* Right Column: Stereo Matrix, Compressor, Reverb, Limiter */}
        <div className="lg:col-span-8 space-y-6">
          {/* Stereo Widening, Balance & Channel Controls */}
          <div className={cardClass}>
            <div className="flex flex-wrap items-center justify-between gap-2">
              <h3 className="font-display text-sm font-semibold text-slate-900 dark:text-[#E6EDF5]">
                Stereo Field, Balance &amp; Channel Controls
              </h3>
              <label className="inline-flex items-center gap-2 text-xs cursor-pointer">
                <input
                  type="checkbox"
                  checked={fx.stereoWidenerEnabled}
                  onChange={(e) =>
                    updateFx((c) => ({ ...c, stereoWidenerEnabled: e.target.checked }))
                  }
                />
                <span>Widener Active</span>
              </label>
            </div>

            {mode === 'BASIC' ? (
              <div className="mt-4 grid grid-cols-1 sm:grid-cols-2 gap-4">
                <div>
                  <div className="flex justify-between text-xs mb-1">
                    <span>Stereo Width</span>
                    <span className="font-mono tabular-nums">{fx.stereoWidth.toFixed(2)}x</span>
                  </div>
                  <input
                    type="range"
                    min={0}
                    max={2}
                    step={0.05}
                    disabled={!fx.stereoWidenerEnabled}
                    value={fx.stereoWidth}
                    onChange={(e) =>
                      updateFx((c) => ({ ...c, stereoWidth: parseFloat(e.target.value) }))
                    }
                    className="w-full accent-sky-500"
                  />
                </div>
                <div>
                  <div className="flex justify-between text-xs mb-1">
                    <span>Stereo Balance</span>
                    <span className="font-mono tabular-nums">{formatBalance(fx.stereoBalance)}</span>
                  </div>
                  <input
                    type="range"
                    min={-1}
                    max={1}
                    step={0.05}
                    value={fx.stereoBalance}
                    onChange={(e) =>
                      updateFx((c) => ({ ...c, stereoBalance: parseFloat(e.target.value) }))
                    }
                    className="w-full accent-sky-500"
                  />
                </div>
              </div>
            ) : (
              <div className="mt-4 space-y-4">
                <div className="grid grid-cols-3 sm:grid-cols-5 gap-4">
                  <RotaryKnob
                    label="Stereo Width"
                    value={fx.stereoWidth}
                    min={0}
                    max={2}
                    defaultValue={1.0}
                    size={70}
                    formattedValue={`${fx.stereoWidth.toFixed(2)}x`}
                    isDark={isDark}
                    onChange={(v) =>
                      updateFx((c) => ({ ...c, stereoWidth: Math.round(v * 100) / 100 }))
                    }
                  />
                  <RotaryKnob
                    label="Balance"
                    value={fx.stereoBalance}
                    min={-1}
                    max={1}
                    defaultValue={0}
                    size={70}
                    formattedValue={formatBalance(fx.stereoBalance)}
                    isDark={isDark}
                    onChange={(v) =>
                      updateFx((c) => ({ ...c, stereoBalance: Math.round(v * 100) / 100 }))
                    }
                  />
                  <RotaryKnob
                    label="Crossfeed"
                    value={fx.crossfeedAmount}
                    min={0}
                    max={1}
                    defaultValue={0.35}
                    size={70}
                    formattedValue={
                      fx.crossfeedEnabled ? `${Math.round(fx.crossfeedAmount * 100)}%` : 'Off'
                    }
                    isDark={isDark}
                    onChange={(v) => updateFx((c) => ({ ...c, crossfeedAmount: v }))}
                  />
                  {mode === 'EXPERT' && (
                    <>
                      <RotaryKnob
                        label="Left Trim"
                        value={fx.leftChannelGainDb}
                        min={-12}
                        max={12}
                        defaultValue={0}
                        size={70}
                        formattedValue={`${formatDb(fx.leftChannelGainDb)} dB`}
                        isDark={isDark}
                        onChange={(v) =>
                          updateFx((c) => ({ ...c, leftChannelGainDb: Math.round(v * 10) / 10 }))
                        }
                      />
                      <RotaryKnob
                        label="Right Trim"
                        value={fx.rightChannelGainDb}
                        min={-12}
                        max={12}
                        defaultValue={0}
                        size={70}
                        formattedValue={`${formatDb(fx.rightChannelGainDb)} dB`}
                        isDark={isDark}
                        onChange={(v) =>
                          updateFx((c) => ({ ...c, rightChannelGainDb: Math.round(v * 10) / 10 }))
                        }
                      />
                    </>
                  )}
                </div>

                <div className="pt-3 border-t border-slate-200 dark:border-[#324052]/70 flex flex-wrap gap-2">
                  <button
                    type="button"
                    onClick={() => updateFx((c) => ({ ...c, crossfeedEnabled: !c.crossfeedEnabled }))}
                    className={`px-3 py-1.5 rounded-lg text-xs font-medium border transition-colors ${
                      fx.crossfeedEnabled
                        ? 'bg-slate-900 text-white border-slate-900 dark:bg-[#56CCF2] dark:text-[#002736] dark:border-[#56CCF2]'
                        : 'border-slate-200 dark:border-[#324052] text-slate-600 dark:text-[#9BA8B8]'
                    }`}
                  >
                    Headphone Crossfeed
                  </button>
                  {mode === 'EXPERT' && (
                    <>
                      <button
                        type="button"
                        onClick={() => updateFx((c) => ({ ...c, swapChannels: !c.swapChannels }))}
                        className={`px-3 py-1.5 rounded-lg text-xs font-medium border transition-colors ${
                          fx.swapChannels
                            ? 'bg-slate-900 text-white border-slate-900 dark:bg-[#F0B45A] dark:text-[#332000] dark:border-[#F0B45A]'
                            : 'border-slate-200 dark:border-[#324052] text-slate-600 dark:text-[#9BA8B8]'
                        }`}
                      >
                        Swap L/R
                      </button>
                      <button
                        type="button"
                        onClick={() =>
                          updateFx((c) => ({ ...c, invertLeftPhase: !c.invertLeftPhase }))
                        }
                        className={`px-3 py-1.5 rounded-lg text-xs font-medium border transition-colors ${
                          fx.invertLeftPhase
                            ? 'bg-slate-900 text-white border-slate-900 dark:bg-[#F0B45A] dark:text-[#332000] dark:border-[#F0B45A]'
                            : 'border-slate-200 dark:border-[#324052] text-slate-600 dark:text-[#9BA8B8]'
                        }`}
                      >
                        Invert Left Ø
                      </button>
                      <button
                        type="button"
                        onClick={() =>
                          updateFx((c) => ({ ...c, invertRightPhase: !c.invertRightPhase }))
                        }
                        className={`px-3 py-1.5 rounded-lg text-xs font-medium border transition-colors ${
                          fx.invertRightPhase
                            ? 'bg-slate-900 text-white border-slate-900 dark:bg-[#F0B45A] dark:text-[#332000] dark:border-[#F0B45A]'
                            : 'border-slate-200 dark:border-[#324052] text-slate-600 dark:text-[#9BA8B8]'
                        }`}
                      >
                        Invert Right Ø
                      </button>
                      <button
                        type="button"
                        onClick={() => updateFx((c) => ({ ...c, monoSum: !c.monoSum }))}
                        className={`px-3 py-1.5 rounded-lg text-xs font-medium border transition-colors ${
                          fx.monoSum
                            ? 'bg-slate-900 text-white border-slate-900 dark:bg-[#F0B45A] dark:text-[#332000] dark:border-[#F0B45A]'
                            : 'border-slate-200 dark:border-[#324052] text-slate-600 dark:text-[#9BA8B8]'
                        }`}
                      >
                        Mono Sum
                      </button>
                    </>
                  )}
                </div>
              </div>
            )}
          </div>

          {/* Dynamics Compressor */}
          <div className={cardClass}>
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div>
                <h3 className="font-display text-sm font-semibold text-slate-900 dark:text-[#E6EDF5]">
                  Dynamics Compressor
                </h3>
                <p className="text-[11px] font-mono tabular-nums text-slate-500 dark:text-[#9BA8B8]">
                  Thresh {fx.compressorThresholdDb.toFixed(1)} dB · {fx.compressorRatio.toFixed(1)}:1 ·{' '}
                  {fx.compressorDetectorMode} · {fx.compressorStereoLinked ? 'Stereo Linked' : 'Dual-Mono'}
                </p>
              </div>
              <button
                type="button"
                onClick={() =>
                  updateFx((c) => ({ ...c, compressorEnabled: !c.compressorEnabled }))
                }
                className={`px-3 py-1 rounded-lg text-xs font-medium ${
                  fx.compressorEnabled
                    ? 'bg-sky-600 text-white dark:bg-[#56CCF2] dark:text-[#002736]'
                    : 'bg-slate-100 text-slate-700 dark:bg-[#1B2430] dark:text-[#9BA8B8]'
                }`}
              >
                {fx.compressorEnabled ? 'Enabled' : 'Off'}
              </button>
            </div>

            {mode !== 'BASIC' && (
              <div className="mt-4 space-y-4">
                <div className="grid grid-cols-3 sm:grid-cols-6 gap-3">
                  <RotaryKnob
                    label="Threshold"
                    value={fx.compressorThresholdDb}
                    min={-48}
                    max={0}
                    defaultValue={-18}
                    size={66}
                    formattedValue={`${fx.compressorThresholdDb.toFixed(1)} dB`}
                    isDark={isDark}
                    onChange={(v) =>
                      updateFx((c) => ({ ...c, compressorThresholdDb: Math.round(v * 10) / 10 }))
                    }
                  />
                  <RotaryKnob
                    label="Ratio"
                    value={fx.compressorRatio}
                    min={1}
                    max={20}
                    defaultValue={3.0}
                    size={66}
                    formattedValue={`${fx.compressorRatio.toFixed(1)}:1`}
                    isDark={isDark}
                    onChange={(v) =>
                      updateFx((c) => ({ ...c, compressorRatio: Math.round(v * 10) / 10 }))
                    }
                  />
                  <RotaryKnob
                    label="Makeup"
                    value={fx.compressorMakeupGainDb}
                    min={-6}
                    max={24}
                    defaultValue={0}
                    size={66}
                    formattedValue={`${formatDb(fx.compressorMakeupGainDb)} dB`}
                    isDark={isDark}
                    onChange={(v) =>
                      updateFx((c) => ({ ...c, compressorMakeupGainDb: Math.round(v * 10) / 10 }))
                    }
                  />
                  {mode === 'EXPERT' && (
                    <>
                      <RotaryKnob
                        label="Attack"
                        value={fx.compressorAttackMs}
                        min={0.5}
                        max={100}
                        defaultValue={10}
                        logarithmic
                        size={66}
                        formattedValue={`${fx.compressorAttackMs.toFixed(1)} ms`}
                        isDark={isDark}
                        onChange={(v) =>
                          updateFx((c) => ({ ...c, compressorAttackMs: Math.round(v * 10) / 10 }))
                        }
                      />
                      <RotaryKnob
                        label="Release"
                        value={fx.compressorReleaseMs}
                        min={20}
                        max={1000}
                        defaultValue={150}
                        logarithmic
                        size={66}
                        formattedValue={`${Math.round(fx.compressorReleaseMs)} ms`}
                        isDark={isDark}
                        onChange={(v) =>
                          updateFx((c) => ({ ...c, compressorReleaseMs: Math.round(v) }))
                        }
                      />
                      <RotaryKnob
                        label="Knee"
                        value={fx.compressorKneeDb}
                        min={0}
                        max={18}
                        defaultValue={6}
                        size={66}
                        formattedValue={`${fx.compressorKneeDb.toFixed(1)} dB`}
                        isDark={isDark}
                        onChange={(v) =>
                          updateFx((c) => ({ ...c, compressorKneeDb: Math.round(v * 10) / 10 }))
                        }
                      />
                    </>
                  )}
                </div>

                {mode === 'EXPERT' && (
                  <div className="pt-3 border-t border-slate-200 dark:border-[#324052]/70 flex flex-wrap items-center justify-between gap-3">
                    <div className="flex items-center gap-1 p-1 rounded-lg bg-slate-100 dark:bg-[#1B2430]">
                      {(['PEAK', 'RMS'] as CompressorDetectorMode[]).map((det) => (
                        <button
                          key={det}
                          type="button"
                          onClick={() => updateFx((c) => ({ ...c, compressorDetectorMode: det }))}
                          className={`px-3 py-1 rounded-md text-xs font-medium ${
                            fx.compressorDetectorMode === det
                              ? 'bg-white text-slate-900 shadow-sm dark:bg-[#56CCF2] dark:text-[#002736]'
                              : 'text-slate-600 dark:text-[#9BA8B8]'
                          }`}
                        >
                          {det} Detector
                        </button>
                      ))}
                    </div>

                    <button
                      type="button"
                      onClick={() =>
                        updateFx((c) => ({
                          ...c,
                          compressorStereoLinked: !c.compressorStereoLinked,
                        }))
                      }
                      className={`px-3 py-1.5 rounded-lg text-xs font-medium border ${
                        fx.compressorStereoLinked
                          ? 'border-slate-300 dark:border-[#324052] text-slate-700 dark:text-[#E6EDF5]'
                          : 'border-amber-500/60 text-amber-700 dark:text-[#F0B45A] bg-amber-500/10'
                      }`}
                    >
                      {fx.compressorStereoLinked
                        ? 'Stereo Linked Sidechain'
                        : 'Dual-Mono Unlinked (Android PCM)'}
                    </button>
                  </div>
                )}
              </div>
            )}
          </div>

          {/* Algorithmic Reverb + Brickwall Limiter */}
          <div className="grid grid-cols-1 md:grid-cols-12 gap-6 items-start">
            <div className={`md:col-span-8 ${cardClass}`}>
              <div className="flex flex-wrap items-center justify-between gap-2">
                <h3 className="font-display text-sm font-semibold text-slate-900 dark:text-[#E6EDF5]">
                  Algorithmic Reverb
                </h3>
                <button
                  type="button"
                  onClick={() =>
                    updateFx((c) => ({
                      ...c,
                      reverbEnabled: !c.reverbEnabled,
                      reverbPreset: !c.reverbEnabled
                        ? c.reverbPreset === 'NONE'
                          ? 'STUDIO'
                          : c.reverbPreset
                        : 'NONE',
                    }))
                  }
                  className={`px-3 py-1 rounded-lg text-xs font-medium ${
                    fx.reverbEnabled
                      ? 'bg-sky-600 text-white dark:bg-[#56CCF2] dark:text-[#002736]'
                      : 'bg-slate-100 text-slate-700 dark:bg-[#1B2430] dark:text-[#9BA8B8]'
                  }`}
                >
                  {fx.reverbEnabled ? 'Enabled' : 'Off'}
                </button>
              </div>

              <div className="mt-3 flex flex-wrap gap-1.5">
                {REVERB_PRESETS.map((rev) => (
                  <button
                    key={rev.id}
                    type="button"
                    onClick={() =>
                      onUpdateState((p) => ({
                        ...p,
                        effects: applyReverbPresetDefaults(p.effects, rev.id),
                      }))
                    }
                    className={`px-2.5 py-1 rounded-lg text-xs font-medium border transition-colors ${
                      fx.reverbPreset === rev.id
                        ? 'bg-slate-900 text-white border-slate-900 dark:bg-[#56CCF2] dark:text-[#002736] dark:border-[#56CCF2]'
                        : 'border-slate-200 dark:border-[#324052] text-slate-600 dark:text-[#9BA8B8]'
                    }`}
                  >
                    {rev.label}
                  </button>
                ))}
              </div>

              {mode !== 'BASIC' && (
                <div className="mt-4 grid grid-cols-3 sm:grid-cols-6 gap-3">
                  <RotaryKnob
                    label="Wet"
                    value={fx.reverbWetMix}
                    min={0}
                    max={1}
                    defaultValue={0.25}
                    size={62}
                    formattedValue={`${Math.round(fx.reverbWetMix * 100)}%`}
                    isDark={isDark}
                    onChange={(v) =>
                      updateFx((c) => ({ ...c, reverbWetMix: v, reverbPreset: 'CUSTOM' }))
                    }
                  />
                  <RotaryKnob
                    label="Dry"
                    value={fx.reverbDryLevel}
                    min={0}
                    max={1}
                    defaultValue={0.9}
                    size={62}
                    formattedValue={`${Math.round(fx.reverbDryLevel * 100)}%`}
                    isDark={isDark}
                    onChange={(v) =>
                      updateFx((c) => ({ ...c, reverbDryLevel: v, reverbPreset: 'CUSTOM' }))
                    }
                  />
                  <RotaryKnob
                    label="Room"
                    value={fx.reverbRoomSize}
                    min={0}
                    max={1}
                    defaultValue={0.45}
                    size={62}
                    formattedValue={`${Math.round(fx.reverbRoomSize * 100)}%`}
                    isDark={isDark}
                    onChange={(v) =>
                      updateFx((c) => ({ ...c, reverbRoomSize: v, reverbPreset: 'CUSTOM' }))
                    }
                  />
                  {mode === 'EXPERT' && (
                    <>
                      <RotaryKnob
                        label="Decay"
                        value={fx.reverbDecaySeconds}
                        min={0.2}
                        max={6.0}
                        defaultValue={1.4}
                        size={62}
                        formattedValue={`${fx.reverbDecaySeconds.toFixed(1)}s`}
                        isDark={isDark}
                        onChange={(v) =>
                          updateFx((c) => ({
                            ...c,
                            reverbDecaySeconds: Math.round(v * 10) / 10,
                            reverbPreset: 'CUSTOM',
                          }))
                        }
                      />
                      <RotaryKnob
                        label="Damping"
                        value={fx.reverbDamping}
                        min={0}
                        max={1}
                        defaultValue={0.4}
                        size={62}
                        formattedValue={`${Math.round(fx.reverbDamping * 100)}%`}
                        isDark={isDark}
                        onChange={(v) =>
                          updateFx((c) => ({ ...c, reverbDamping: v, reverbPreset: 'CUSTOM' }))
                        }
                      />
                      <RotaryKnob
                        label="Pre-Delay"
                        value={fx.reverbPreDelayMs}
                        min={0}
                        max={120}
                        defaultValue={14}
                        size={62}
                        formattedValue={`${Math.round(fx.reverbPreDelayMs)}ms`}
                        isDark={isDark}
                        onChange={(v) =>
                          updateFx((c) => ({
                            ...c,
                            reverbPreDelayMs: Math.round(v),
                            reverbPreset: 'CUSTOM',
                          }))
                        }
                      />
                    </>
                  )}
                </div>
              )}
            </div>

            <div className={`md:col-span-4 ${cardClass}`}>
              <div className="flex items-center justify-between gap-2">
                <h3 className="font-display text-sm font-semibold text-slate-900 dark:text-[#E6EDF5]">
                  Limiter
                </h3>
                <button
                  type="button"
                  onClick={() => updateFx((c) => ({ ...c, limiterEnabled: !c.limiterEnabled }))}
                  className={`px-3 py-1 rounded-lg text-xs font-medium ${
                    fx.limiterEnabled
                      ? 'bg-sky-600 text-white dark:bg-[#56CCF2] dark:text-[#002736]'
                      : 'bg-slate-100 text-slate-700 dark:bg-[#1B2430] dark:text-[#9BA8B8]'
                  }`}
                >
                  {fx.limiterEnabled ? 'Protected' : 'Off'}
                </button>
              </div>
              <p className="text-[11px] font-mono tabular-nums text-slate-500 dark:text-[#9BA8B8] mt-1">
                Ceiling {fx.limiterCeilingDb.toFixed(1)} dBFS · {Math.round(fx.limiterReleaseMs)} ms
              </p>

              {mode === 'EXPERT' && (
                <div className="mt-4 flex items-center justify-around">
                  <RotaryKnob
                    label="Ceiling"
                    value={fx.limiterCeilingDb}
                    min={-6.0}
                    max={-0.1}
                    defaultValue={-0.3}
                    size={64}
                    formattedValue={`${fx.limiterCeilingDb.toFixed(1)} dB`}
                    isDark={isDark}
                    onChange={(v) =>
                      updateFx((c) => ({ ...c, limiterCeilingDb: Math.round(v * 10) / 10 }))
                    }
                  />
                  <RotaryKnob
                    label="Release"
                    value={fx.limiterReleaseMs}
                    min={10}
                    max={300}
                    defaultValue={50}
                    size={64}
                    formattedValue={`${Math.round(fx.limiterReleaseMs)} ms`}
                    isDark={isDark}
                    onChange={(v) =>
                      updateFx((c) => ({ ...c, limiterReleaseMs: Math.round(v) }))
                    }
                  />
                </div>
              )}
            </div>
          </div>
        </div>
      </div>
    </div>
  );
};
