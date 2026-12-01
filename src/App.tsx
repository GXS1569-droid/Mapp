/**
 * @license
 * SPDX-License-Identifier: Apache-2.0
 */

import { useEffect, useState } from 'react';
import { AndroidPhonePreview } from './components/AndroidPhonePreview';
import { ArchitectureSummary } from './components/ArchitectureSummary';
import { EffectsStudio } from './components/EffectsStudio';
import { EqualizerStudio } from './components/EqualizerStudio';
import { ProjectSourceInspector } from './components/ProjectSourceInspector';
import { VisualizerStudio } from './components/VisualizerStudio';
import {
  AuralisPreviewState,
  ControlMode,
  ScreenDestination,
  ThemePreference,
  createDefaultEffectsState,
  createDefaultEqualizerState,
  createDefaultVisualizerState,
  createInitialPreviewState,
} from './types/auralis';

type WorkspaceSection =
  | 'equalizer'
  | 'effects'
  | 'visualizer'
  | 'preview'
  | 'source'
  | 'architecture';

const STORAGE_KEY = 'auralis_eq_workspace_state_v4';
const LEGACY_STORAGE_KEYS = [
  'auralis_eq_workspace_state_v3',
  'auralis_eq_workspace_state_v2',
];

function loadPersistedState(): AuralisPreviewState {
  const initial = createInitialPreviewState();
  try {
    let raw = window.localStorage.getItem(STORAGE_KEY);
    if (!raw) {
      for (const legacyKey of LEGACY_STORAGE_KEYS) {
        raw = window.localStorage.getItem(legacyKey);
        if (raw) break;
      }
    }
    if (!raw) return initial;
    const parsed = JSON.parse(raw) as Partial<AuralisPreviewState>;
    const defaultVis = createDefaultVisualizerState();
    const defaultEq = createDefaultEqualizerState();
    const defaultFx = createDefaultEffectsState();

    const mergedPresets =
      Array.isArray(parsed.presets) && parsed.presets.length > 0
        ? parsed.presets.map((p) => ({
            ...p,
            equalizerState: { ...defaultEq, ...(p.equalizerState ?? {}) },
            effectsState: { ...defaultFx, ...(p.effectsState ?? {}) },
          }))
        : initial.presets;

    const mergedEffectPresets =
      Array.isArray(parsed.effectPresets) && parsed.effectPresets.length > 0
        ? parsed.effectPresets.map((ep) => ({
            ...ep,
            effectsState: { ...defaultFx, ...(ep.effectsState ?? {}) },
          }))
        : initial.effectPresets;

    return {
      ...initial,
      ...parsed,
      equalizer: {
        ...defaultEq,
        ...(parsed.equalizer ?? {}),
      },
      effects: {
        ...defaultFx,
        ...(parsed.effects ?? {}),
      },
      visualizer: {
        ...defaultVis,
        ...(parsed.visualizer ?? {}),
        presets:
          Array.isArray(parsed.visualizer?.presets) && parsed.visualizer.presets.length > 0
            ? parsed.visualizer.presets
            : defaultVis.presets,
      },
      presets: mergedPresets,
      effectPresets: mergedEffectPresets,
    };
  } catch {
    return initial;
  }
}

export default function App() {
  const [section, setSection] = useState<WorkspaceSection>('visualizer');
  const [activeScreen, setActiveScreen] = useState<ScreenDestination>('visualizer');
  const [state, setState] = useState<AuralisPreviewState>(() => loadPersistedState());
  const [isDark, setIsDark] = useState<boolean>(true);

  useEffect(() => {
    const root = document.documentElement;
    if (isDark) {
      root.classList.add('dark');
    } else {
      root.classList.remove('dark');
    }
  }, [isDark]);

  useEffect(() => {
    try {
      window.localStorage.setItem(STORAGE_KEY, JSON.stringify(state));
    } catch {
      // Ignore storage quota errors
    }
  }, [state]);

  const handleSelectThemePreference = (pref: ThemePreference) => {
    setState((prev) => ({ ...prev, themePreference: pref }));
    if (pref === 'DARK') setIsDark(true);
    if (pref === 'LIGHT') setIsDark(false);
  };

  const handleSelectControlMode = (mode: ControlMode) => {
    setState((prev) => ({ ...prev, controlMode: mode }));
  };

  const navTabs: { id: WorkspaceSection; label: string }[] = [
    { id: 'equalizer', label: 'Equalizer' },
    { id: 'effects', label: 'Effects' },
    { id: 'visualizer', label: 'Visualizer' },
    { id: 'preview', label: 'Mobile Preview' },
    { id: 'source', label: 'Kotlin Source' },
    { id: 'architecture', label: 'Architecture' },
  ];

  return (
    <div className="min-h-screen bg-slate-50 text-slate-900 dark:bg-[#0B0F14] dark:text-[#E6EDF5] transition-colors">
      {/* Top Bar Contract: 3 zones separated by gap-8 */}
      <header className="border-b border-slate-200 dark:border-slate-800 bg-white dark:bg-[#121820]">
        <div className="max-w-7xl mx-auto px-6 py-4 flex items-center justify-between gap-8">
          <a
            href="#top"
            onClick={(e) => {
              e.preventDefault();
              setSection('visualizer');
            }}
            className="font-display text-lg font-bold tracking-tight text-slate-900 dark:text-slate-100 whitespace-nowrap shrink-0"
          >
            Auralis
          </a>

          <nav className="flex items-center gap-6 text-sm font-medium text-slate-600 dark:text-slate-400 overflow-x-auto">
            {navTabs.map((tab) => (
              <button
                key={tab.id}
                type="button"
                onClick={() => setSection(tab.id)}
                className={`whitespace-nowrap shrink-0 transition-colors hover:text-slate-900 dark:hover:text-white ${
                  section === tab.id
                    ? 'text-slate-900 dark:text-white underline underline-offset-4'
                    : ''
                }`}
              >
                {tab.label}
              </button>
            ))}
          </nav>

          <div className="shrink-0">
            <button
              type="button"
              onClick={() => setIsDark((prev) => !prev)}
              className="px-4 py-2 text-xs font-medium rounded-lg bg-slate-900 text-white hover:bg-slate-800 dark:bg-[#56CCF2] dark:text-[#002736] dark:hover:opacity-90 transition-colors whitespace-nowrap shrink-0"
            >
              {isDark ? 'Light Theme' : 'Dark Theme'}
            </button>
          </div>
        </div>
      </header>

      <main className="max-w-7xl mx-auto px-6 py-8">
        <div className="mb-8">
          <h1 className="font-display text-2xl sm:text-3xl font-semibold text-slate-900 dark:text-slate-100 max-w-3xl">
            Auralis Equalizer, Audio Effects &amp; MilkDrop Studio
          </h1>
          <div className="mt-2 flex flex-wrap items-center gap-2 text-xs text-slate-600 dark:text-slate-400">
            <span>com.auralis.audio</span>
            <span aria-hidden="true">·</span>
            <span>Graphic &amp; Parametric EQ</span>
            <span aria-hidden="true">·</span>
            <span>Compressor, Reverb, M/S Stereo &amp; Limiter</span>
            <span aria-hidden="true">·</span>
            <span>MilkDrop .milk Visualization Engine</span>
          </div>
        </div>

        {section === 'equalizer' && (
          <EqualizerStudio state={state} isDark={isDark} onUpdateState={setState} />
        )}

        {section === 'effects' && (
          <EffectsStudio state={state} isDark={isDark} onUpdateState={setState} />
        )}

        {section === 'visualizer' && (
          <VisualizerStudio state={state} onUpdateState={setState} />
        )}

        {section === 'preview' && (
          <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 items-start">
            <div className="lg:col-span-5">
              <AndroidPhonePreview
                state={state}
                activeScreen={activeScreen}
                isDarkPreview={isDark}
                onNavigate={setActiveScreen}
                onSelectControlMode={handleSelectControlMode}
                onSelectThemePreference={handleSelectThemePreference}
                onUpdateState={setState}
              />
            </div>

            <div className="lg:col-span-7 space-y-6">
              <div className="border border-slate-200 dark:border-slate-800 rounded-2xl bg-white dark:bg-[#121820] p-6">
                <div className="flex flex-wrap items-center justify-between gap-4">
                  <div>
                    <h2 className="font-display text-lg font-semibold text-slate-900 dark:text-slate-100">
                      Shared Engine State Verification
                    </h2>
                    <p className="text-xs text-slate-600 dark:text-slate-400 mt-1">
                      Mirrors AndroidDspEngine, AuralisMilkDropEngine, Room &amp; DataStore: switching modes never resets parameters.
                    </p>
                  </div>
                  <div className="flex items-center gap-1 p-1 rounded-lg bg-slate-100 dark:bg-[#1B2430]">
                    {(['BASIC', 'ADVANCED', 'EXPERT'] as ControlMode[]).map((mode) => (
                      <button
                        key={mode}
                        type="button"
                        onClick={() => handleSelectControlMode(mode)}
                        className={`px-3 py-1.5 text-xs font-medium rounded-md transition-colors whitespace-nowrap shrink-0 ${
                          state.controlMode === mode
                            ? 'bg-white text-slate-900 shadow-sm dark:bg-[#56CCF2] dark:text-[#002736]'
                            : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-200'
                        }`}
                      >
                        {mode === 'BASIC' ? 'Basic' : mode === 'ADVANCED' ? 'Advanced' : 'Expert'}
                      </button>
                    ))}
                  </div>
                </div>

                <div className="mt-5 grid grid-cols-2 sm:grid-cols-4 gap-4 pt-4 border-t border-slate-200 dark:border-slate-800">
                  <div>
                    <p className="text-xs text-slate-500 dark:text-slate-400">EQ Topology</p>
                    <p className="font-mono text-sm font-medium mt-0.5">{state.equalizer.topology}</p>
                  </div>
                  <div>
                    <p className="text-xs text-slate-500 dark:text-slate-400">Effects Master</p>
                    <p className="font-mono text-sm font-medium mt-0.5">
                      {state.effects.effectsMasterEnabled ? 'Active' : 'Bypassed'}
                    </p>
                  </div>
                  <div>
                    <p className="text-xs text-slate-500 dark:text-slate-400">MilkDrop Engine</p>
                    <p className="font-mono text-xs font-medium mt-1 tabular-nums">
                      {state.visualizer.enabled ? `${state.visualizer.targetFps} FPS · ${state.visualizer.quality}` : 'Off'}
                    </p>
                  </div>
                  <div>
                    <p className="text-xs text-slate-500 dark:text-slate-400">Saved Presets</p>
                    <p className="font-mono text-sm font-medium mt-0.5 tabular-nums">
                      {state.presets.length} EQ · {state.effectPresets.length} FX · {state.visualizer.presets.length} .milk
                    </p>
                  </div>
                </div>

                <div className="mt-5 pt-4 border-t border-slate-200 dark:border-slate-800">
                  <p className="text-xs font-medium text-slate-700 dark:text-slate-300 mb-2">
                    Parametric Bands Snapshot ({state.equalizer.parametricBands.length} bands)
                  </p>
                  <div className="grid grid-cols-2 sm:grid-cols-3 gap-2">
                    {state.equalizer.parametricBands.map((b, i) => (
                      <div
                        key={b.id}
                        className="p-2 rounded-lg bg-slate-50 dark:bg-[#0B0F14] border border-slate-200 dark:border-slate-800 font-mono text-[11px] tabular-nums"
                      >
                        <div className="flex justify-between">
                          <span>B{i + 1} {b.filterType}</span>
                          <span className={b.enabled ? 'text-sky-700 dark:text-[#56CCF2]' : 'opacity-40'}>
                            {b.gainDb > 0 ? `+${b.gainDb}` : b.gainDb} dB
                          </span>
                        </div>
                        <div className="text-[10px] text-slate-500 dark:text-[#9BA8B8] mt-0.5">
                          {Math.round(b.frequencyHz)} Hz · Q {b.qFactor.toFixed(2)} · {b.channel === 'STEREO_LINKED' ? 'L+R' : b.channel === 'LEFT_ONLY' ? 'L' : 'R'}
                        </div>
                      </div>
                    ))}
                  </div>
                </div>
              </div>
            </div>
          </div>
        )}

        {section === 'source' && <ProjectSourceInspector />}

        {section === 'architecture' && <ArchitectureSummary />}
      </main>
    </div>
  );
}
