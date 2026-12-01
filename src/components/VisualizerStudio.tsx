import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  FolderUp,
  Maximize2,
  Minimize2,
  Pause,
  Play,
  Search,
  SkipBack,
  SkipForward,
  SlidersHorizontal,
  Star,
  Trash2,
  Upload,
} from 'lucide-react';
import { WebAudioDspEngine } from '../audio/webAudioDspEngine';
import {
  AuralisPreviewState,
  MilkDropImportSummary,
  MilkDropPresetInfo,
  VISUALIZER_QUALITY_SCALES,
  VisualizerQuality,
  VisualizerState,
} from '../types/auralis';
import {
  WebMilkDropCanvasRenderer,
  parseMilkDropPreset,
  splitMilkDropCollection,
} from '../visualization/milkDropEngine';

interface VisualizerStudioProps {
  state: AuralisPreviewState;
  onUpdateState: React.Dispatch<React.SetStateAction<AuralisPreviewState>>;
}

function createStableId(raw: string): string {
  let hash = 2166136261;
  for (let i = 0; i < raw.length; i++) {
    hash ^= raw.charCodeAt(i);
    hash = Math.imul(hash, 16777619);
  }
  return `milk_imp_${(hash >>> 0).toString(16)}`;
}

export const VisualizerStudio: React.FC<VisualizerStudioProps> = ({ state, onUpdateState }) => {
  const vis = state.visualizer;
  const mode = state.controlMode;

  const activePreset =
    vis.presets.find((p) => p.id === vis.activePresetId) ?? vis.presets[0];

  const [isFullScreen, setIsFullScreen] = useState(false);
  const [showFsHud, setShowFsHud] = useState(true);
  const [showFsSettings, setShowFsSettings] = useState(false);

  const [searchQuery, setSearchQuery] = useState('');
  const [selectedCollection, setSelectedCollection] = useState<string>('ALL');
  const [favoritesOnly, setFavoritesOnly] = useState(false);

  // Audio playback chained through real Web Audio EQ + Effects + AnalyserNode
  const audioRef = useRef<HTMLAudioElement | null>(null);
  const dspEngineRef = useRef<WebAudioDspEngine | null>(null);
  const [audioUrl, setAudioUrl] = useState<string | null>(null);
  const [loadedFileName, setLoadedFileName] = useState<string | null>(null);
  const [isPlaying, setIsPlaying] = useState(false);

  const containerRef = useRef<HTMLDivElement | null>(null);
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const rendererRef = useRef<WebMilkDropCanvasRenderer | null>(null);
  const hudTimeoutRef = useRef<number | null>(null);

  const [telemetry, setTelemetry] = useState({
    fps: 60,
    bass: 0,
    mid: 0,
    treb: 0,
    rms: 0,
  });

  const updateVis = (updater: (current: VisualizerState) => VisualizerState) => {
    onUpdateState((prev) => ({
      ...prev,
      visualizer: updater(prev.visualizer),
    }));
  };

  // Keep Web Audio EQ & Effects synchronized whenever state changes
  useEffect(() => {
    if (dspEngineRef.current) {
      dspEngineRef.current.applyChainState(state.equalizer, state.effects);
    }
  }, [state.equalizer, state.effects]);

  useEffect(() => {
    return () => {
      if (audioUrl) URL.revokeObjectURL(audioUrl);
    };
  }, [audioUrl]);

  // Sync active preset into MilkDrop canvas renderer
  useEffect(() => {
    if (!activePreset) return;
    const parsed = parseMilkDropPreset(
      activePreset.rawMilk,
      activePreset.name,
      activePreset.author
    );
    if (!parsed) return;
    if (!rendererRef.current) {
      rendererRef.current = new WebMilkDropCanvasRenderer(parsed);
    } else {
      rendererRef.current.setPreset(parsed, vis.transitionDurationSec);
    }
  }, [activePreset?.id]);

  // Auto-switch preset timer
  useEffect(() => {
    if (!vis.enabled || !vis.autoSwitchEnabled || vis.presets.length <= 1) return;
    const ms = Math.max(5, vis.autoSwitchIntervalSec) * 1000;
    const timer = window.setInterval(() => {
      updateVis((cur) => {
        if (cur.presets.length <= 1) return cur;
        const idx = cur.presets.findIndex((p) => p.id === cur.activePresetId);
        const next = cur.presets[(idx + 1) % cur.presets.length];
        return { ...cur, activePresetId: next.id };
      });
    }, ms);
    return () => window.clearInterval(timer);
  }, [vis.enabled, vis.autoSwitchEnabled, vis.autoSwitchIntervalSec, vis.presets.length]);

  // Real-time RAF loop reading live AnalyserNode from WebAudioDspEngine
  useEffect(() => {
    if (!rendererRef.current && activePreset) {
      const parsed = parseMilkDropPreset(activePreset.rawMilk, activePreset.name, activePreset.author);
      if (parsed) rendererRef.current = new WebMilkDropCanvasRenderer(parsed);
    }

    const freqBuf = new Uint8Array(512);
    const waveBuf = new Float32Array(1024);
    let rafId = 0;
    let lastUiUpdate = 0;

    const tick = () => {
      const canvas = canvasRef.current;
      const renderer = rendererRef.current;
      if (canvas && renderer) {
        const snap = dspEngineRef.current
          ? dspEngineRef.current.getAnalysisSnapshot(freqBuf, waveBuf)
          : { sampleRate: 48000, isActive: false };

        const metrics = renderer.renderFrame(
          canvas,
          freqBuf,
          waveBuf,
          snap.sampleRate,
          snap.isActive,
          {
            enabled: vis.enabled,
            targetFps: vis.targetFps,
            quality: vis.quality,
            brightness: vis.brightness,
            audioSensitivity: vis.audioSensitivity,
            beatSensitivity: vis.beatSensitivity,
            transitionDurationSec: vis.transitionDurationSec,
          }
        );

        const now = performance.now();
        if (now - lastUiUpdate >= 120) {
          lastUiUpdate = now;
          setTelemetry({
            fps: renderer.measuredFps,
            bass: metrics.bass,
            mid: metrics.mid,
            treb: metrics.treb,
            rms: metrics.rms,
          });
        }
      }
      rafId = window.requestAnimationFrame(tick);
    };

    rafId = window.requestAnimationFrame(tick);
    return () => window.cancelAnimationFrame(rafId);
  }, [
    vis.enabled,
    vis.targetFps,
    vis.quality,
    vis.brightness,
    vis.audioSensitivity,
    vis.beatSensitivity,
    vis.transitionDurationSec,
    isFullScreen,
  ]);

  // Fullscreen keyboard Esc & browser fullscreenchange sync
  useEffect(() => {
    const onFsChange = () => {
      if (!document.fullscreenElement && isFullScreen) {
        setIsFullScreen(false);
      }
    };
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape' && isFullScreen) {
        setIsFullScreen(false);
      }
    };
    document.addEventListener('fullscreenchange', onFsChange);
    window.addEventListener('keydown', onKeyDown);
    return () => {
      document.removeEventListener('fullscreenchange', onFsChange);
      window.removeEventListener('keydown', onKeyDown);
    };
  }, [isFullScreen]);

  const bumpHudVisibility = () => {
    setShowFsHud(true);
    if (hudTimeoutRef.current) window.clearTimeout(hudTimeoutRef.current);
    if (!showFsSettings) {
      hudTimeoutRef.current = window.setTimeout(() => {
        setShowFsHud(false);
      }, 3800);
    }
  };

  const enterFullScreen = async () => {
    setIsFullScreen(true);
    bumpHudVisibility();
    const el = containerRef.current;
    if (el?.requestFullscreen) {
      try {
        await el.requestFullscreen();
      } catch {
        // Fallback fixed fullscreen overlay still works cleanly inside iframe
      }
    }
  };

  const exitFullScreen = async () => {
    setIsFullScreen(false);
    setShowFsSettings(false);
    if (document.fullscreenElement && document.exitFullscreen) {
      try {
        await document.exitFullscreen();
      } catch {
        // ignore
      }
    }
  };

  const handleLoadAudio = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    if (audioUrl) URL.revokeObjectURL(audioUrl);
    setAudioUrl(URL.createObjectURL(file));
    setLoadedFileName(file.name);
    setIsPlaying(false);
  };

  const handleTogglePlay = async () => {
    const el = audioRef.current;
    if (!el || !audioUrl) return;
    if (!dspEngineRef.current) {
      dspEngineRef.current = new WebAudioDspEngine();
      dspEngineRef.current.attachMediaElement(el);
    }
    await dspEngineRef.current.resumeIfSuspended();
    dspEngineRef.current.applyChainState(state.equalizer, state.effects);
    if (el.paused) {
      await el.play();
      setIsPlaying(true);
    } else {
      el.pause();
      setIsPlaying(false);
    }
  };

  const ingestMilkDropText = (
    rawText: string,
    fileName: string,
    collectionLabel: string,
    relPath: string
  ): { items: MilkDropPresetInfo[]; partial: number; skipped: number } => {
    const entries = splitMilkDropCollection(rawText, fileName);
    const items: MilkDropPresetInfo[] = [];
    let partial = 0;
    let skipped = 0;

    for (const entry of entries) {
      const parsed = parseMilkDropPreset(entry.rawMilk, entry.fallbackName, 'Imported');
      if (!parsed) {
        skipped++;
        continue;
      }
      const entryRelPath = entry.fromContainer ? `${relPath}::${entry.fileName}` : relPath;
      const entryCollection = entry.fromContainer
        ? fileName.replace(/\.(txt|milk)$/i, '') || collectionLabel
        : collectionLabel;

      const info: MilkDropPresetInfo = {
        id: createStableId(entry.rawMilk),
        name: parsed.name,
        author: parsed.author,
        collectionName: entryCollection,
        relativePath: entryRelPath,
        rawMilk: entry.rawMilk, // preserved verbatim
        isBuiltIn: false,
        isFavorite: false,
        compatibility: parsed.compatibility,
        compatibilityNote: parsed.compatibilityNote,
        importedAtEpochMs: Date.now(),
      };
      items.push(info);
      if (parsed.compatibility === 'PARTIAL_SHADER_FALLBACK') partial++;
    }

    return { items, partial, skipped };
  };

  const applyImportedBatch = (newItems: MilkDropPresetInfo[], partial: number, skipped: number) => {
    const imported = newItems.length;
    const summary: MilkDropImportSummary = {
      importedCount: imported,
      partialCount: partial,
      skippedCount: skipped,
      message: `Imported ${imported} MilkDrop preset${imported === 1 ? '' : 's'}${
        partial > 0 ? ` (${partial} partial shader/feature fallback)` : ''
      }${skipped > 0 ? ` · Skipped ${skipped} incompatible entry(s)` : ''}`,
    };

    updateVis((cur) => {
      const existingMap = new Map(cur.presets.map((p) => [p.id, p]));
      for (const item of newItems) {
        const prev = existingMap.get(item.id);
        existingMap.set(item.id, prev ? { ...item, isFavorite: prev.isFavorite } : item);
      }
      return {
        ...cur,
        presets: Array.from(existingMap.values()),
        activePresetId: newItems[0]?.id ?? cur.activePresetId,
        lastImportSummary: summary,
      };
    });
  };

  const handleImportFiles = async (fileList: FileList | null, fromFolder: boolean) => {
    if (!fileList || fileList.length === 0) return;
    let partial = 0;
    let skipped = 0;
    const newItems: MilkDropPresetInfo[] = [];

    for (const file of Array.from(fileList)) {
      const lowerName = file.name.toLowerCase();
      if (!lowerName.endsWith('.milk') && !lowerName.endsWith('.txt')) {
        if (!fromFolder) skipped++;
        continue;
      }
      const rawText = await file.text();
      const rel = (file as File & { webkitRelativePath?: string }).webkitRelativePath || file.name;
      const parts = rel.split('/');
      const collectionName =
        fromFolder && parts.length >= 2 ? parts[parts.length - 2] : 'Imported Files';

      const batch = ingestMilkDropText(rawText, file.name, collectionName, rel);
      newItems.push(...batch.items);
      partial += batch.partial;
      skipped += batch.skipped;
    }

    applyImportedBatch(newItems, partial, skipped);
  };

  const handleLoadSampleContainer = async () => {
    try {
      const res = await fetch('/assets/aistudio/Auralis_MilkDrop_Sample_Presets_d55b43cb.txt');
      if (!res.ok) throw new Error(`HTTP ${res.status}`);
      const rawText = await res.text();
      const batch = ingestMilkDropText(
        rawText,
        'Auralis_MilkDrop_Sample_Presets.txt',
        'Auralis Sample Presets',
        'Auralis_MilkDrop_Sample_Presets.txt'
      );
      applyImportedBatch(batch.items, batch.partial, batch.skipped);
      setSelectedCollection('Auralis_MilkDrop_Sample_Presets');
    } catch {
      updateVis((cur) => ({
        ...cur,
        lastImportSummary: {
          importedCount: 0,
          partialCount: 0,
          skippedCount: 1,
          message: 'Failed to load Auralis_MilkDrop_Sample_Presets.txt',
        },
      }));
    }
  };

  const stepPreset = (delta: number) => {
    if (vis.presets.length === 0) return;
    const idx = vis.presets.findIndex((p) => p.id === vis.activePresetId);
    const nextIdx = (idx + delta + vis.presets.length) % vis.presets.length;
    updateVis((cur) => ({ ...cur, activePresetId: cur.presets[nextIdx].id }));
  };

  const collections = useMemo(
    () => Array.from(new Set(vis.presets.map((p) => p.collectionName))).sort(),
    [vis.presets]
  );

  const filteredPresets = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    return vis.presets.filter((p) => {
      if (favoritesOnly && !p.isFavorite) return false;
      if (selectedCollection !== 'ALL' && p.collectionName !== selectedCollection) return false;
      if (!q) return true;
      return (
        p.name.toLowerCase().includes(q) ||
        p.author.toLowerCase().includes(q) ||
        p.collectionName.toLowerCase().includes(q)
      );
    });
  }, [vis.presets, searchQuery, selectedCollection, favoritesOnly]);

  const activeAudit = useMemo(() => {
    if (!activePreset) return null;
    return parseMilkDropPreset(activePreset.rawMilk, activePreset.name, activePreset.author);
  }, [activePreset?.id, activePreset?.rawMilk]);

  const handleCanvasPointer = (e: React.PointerEvent<HTMLCanvasElement>, pressed: boolean) => {
    const canvas = canvasRef.current;
    const renderer = rendererRef.current;
    if (!canvas || !renderer) return;
    const rect = canvas.getBoundingClientRect();
    const nx = (e.clientX - rect.left) / Math.max(1, rect.width);
    const ny = (e.clientY - rect.top) / Math.max(1, rect.height);
    renderer.setTouch(nx, ny, pressed);
    if (isFullScreen) bumpHudVisibility();
  };

  return (
    <div className="space-y-6">
      <audio ref={audioRef} src={audioUrl ?? undefined} onEnded={() => setIsPlaying(false)} />

      {/* Top Audio Audition & Engine Bar */}
      <div className="border border-slate-200 dark:border-slate-800 rounded-2xl bg-white dark:bg-[#121820] p-5 flex flex-wrap items-center justify-between gap-4">
        <div>
          <h2 className="font-display text-base font-semibold text-slate-900 dark:text-slate-100">
            MilkDrop Visualization Engine
          </h2>
          <p className="text-xs text-slate-600 dark:text-slate-400 mt-0.5">
            Real-time Web Audio post-EQ &amp; post-Effects FFT tap · Load an audio file to drive live presets or drag the canvas for ripples.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-3">
          <label className="inline-flex items-center gap-2 px-3.5 py-2 rounded-lg border border-slate-300 dark:border-slate-700 text-xs font-medium cursor-pointer hover:bg-slate-50 dark:hover:bg-[#1B2430]">
            <Upload className="w-4 h-4" />
            <span>{loadedFileName ? loadedFileName : 'Load Audio Track'}</span>
            <input type="file" accept="audio/*" onChange={handleLoadAudio} className="hidden" />
          </label>

          <button
            type="button"
            disabled={!audioUrl}
            onClick={handleTogglePlay}
            className="inline-flex items-center gap-1.5 px-4 py-2 rounded-lg text-xs font-medium bg-slate-900 text-white dark:bg-[#56CCF2] dark:text-[#002736] disabled:opacity-40"
          >
            {isPlaying ? <Pause className="w-3.5 h-3.5" /> : <Play className="w-3.5 h-3.5" />}
            <span>{isPlaying ? 'Pause' : 'Play'}</span>
          </button>

          <button
            type="button"
            onClick={() => updateVis((cur) => ({ ...cur, enabled: !cur.enabled }))}
            className={`px-3.5 py-2 rounded-lg text-xs font-medium border ${
              vis.enabled
                ? 'border-sky-500/40 bg-sky-500/10 text-sky-700 dark:text-[#56CCF2]'
                : 'border-slate-300 dark:border-slate-700 text-slate-500'
            }`}
          >
            {vis.enabled ? 'Engine Active' : 'Engine Off'}
          </button>
        </div>
      </div>

      {/* Main Split Layout: Live Canvas + Controls | Preset Browser */}
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
        {/* Left: Visualizer Viewport + Settings */}
        <div className="lg:col-span-7 space-y-6">
          <div
            ref={containerRef}
            onMouseMove={() => isFullScreen && bumpHudVisibility()}
            className={
              isFullScreen
                ? 'fixed inset-0 z-50 bg-black flex flex-col justify-center'
                : 'border border-slate-200 dark:border-slate-800 rounded-2xl bg-white dark:bg-[#121820] p-4 space-y-4'
            }
          >
            <div
              className={
                isFullScreen
                  ? 'relative w-full h-full bg-black'
                  : 'relative w-full aspect-[16/10] rounded-xl overflow-hidden bg-[#070A0F] border border-slate-800'
              }
            >
              <canvas
                ref={canvasRef}
                width={960}
                height={600}
                onPointerDown={(e) => handleCanvasPointer(e, true)}
                onPointerMove={(e) => e.buttons > 0 && handleCanvasPointer(e, true)}
                onPointerUp={(e) => handleCanvasPointer(e, false)}
                onPointerLeave={(e) => handleCanvasPointer(e, false)}
                className="w-full h-full block cursor-crosshair touch-none"
              />

              {/* Fullscreen HUD */}
              {isFullScreen && showFsHud && (
                <>
                  <div className="absolute top-0 inset-x-0 p-4 bg-gradient-to-b from-black/80 to-transparent flex items-center justify-between gap-4 text-white">
                    <div>
                      <p className="font-display text-sm font-semibold">{activePreset?.name}</p>
                      <p className="font-mono text-[11px] text-slate-300 tabular-nums">
                        {activePreset?.author} · {telemetry.fps} FPS · Bass {telemetry.bass.toFixed(2)}
                      </p>
                    </div>
                    <div className="flex items-center gap-2">
                      {activePreset && (
                        <button
                          type="button"
                          onClick={() =>
                            updateVis((cur) => ({
                              ...cur,
                              presets: cur.presets.map((p) =>
                                p.id === activePreset.id ? { ...p, isFavorite: !p.isFavorite } : p
                              ),
                            }))
                          }
                          className="p-2 rounded-lg bg-white/10 hover:bg-white/20"
                          aria-label="Favorite active preset"
                        >
                          <Star
                            className={`w-4 h-4 ${
                              activePreset.isFavorite ? 'fill-[#56CCF2] text-[#56CCF2]' : 'text-white'
                            }`}
                          />
                        </button>
                      )}
                      <button
                        type="button"
                        onClick={() => setShowFsSettings((s) => !s)}
                        className="p-2 rounded-lg bg-white/10 hover:bg-white/20"
                        aria-label="Quick visualizer settings"
                      >
                        <SlidersHorizontal className="w-4 h-4" />
                      </button>
                      <button
                        type="button"
                        onClick={exitFullScreen}
                        className="p-2 rounded-lg bg-white/10 hover:bg-white/20"
                        aria-label="Exit full screen"
                      >
                        <Minimize2 className="w-4 h-4" />
                      </button>
                    </div>
                  </div>

                  <div className="absolute bottom-0 inset-x-0 p-4 bg-gradient-to-t from-black/85 to-transparent space-y-3 text-white">
                    {showFsSettings && (
                      <div className="grid grid-cols-1 sm:grid-cols-2 gap-4 p-3 rounded-xl bg-black/70 border border-white/15">
                        <div>
                          <div className="flex justify-between text-xs">
                            <span>Brightness</span>
                            <span className="font-mono tabular-nums">{Math.round(vis.brightness * 100)}%</span>
                          </div>
                          <input
                            type="range"
                            min={0.4}
                            max={1.6}
                            step={0.05}
                            value={vis.brightness}
                            onChange={(e) =>
                              updateVis((c) => ({ ...c, brightness: parseFloat(e.target.value) }))
                            }
                            className="w-full accent-[#56CCF2]"
                          />
                        </div>
                        <div>
                          <div className="flex justify-between text-xs">
                            <span>Audio Sensitivity</span>
                            <span className="font-mono tabular-nums">{vis.audioSensitivity.toFixed(2)}x</span>
                          </div>
                          <input
                            type="range"
                            min={0.2}
                            max={2.5}
                            step={0.05}
                            value={vis.audioSensitivity}
                            onChange={(e) =>
                              updateVis((c) => ({ ...c, audioSensitivity: parseFloat(e.target.value) }))
                            }
                            className="w-full accent-[#56CCF2]"
                          />
                        </div>
                      </div>
                    )}
                    <div className="flex items-center justify-center gap-4">
                      <button
                        type="button"
                        onClick={() => stepPreset(-1)}
                        className="px-3 py-1.5 rounded-lg bg-white/10 hover:bg-white/20 text-xs flex items-center gap-1.5"
                      >
                        <SkipBack className="w-4 h-4" /> Prev Preset
                      </button>
                      <button
                        type="button"
                        disabled={!audioUrl}
                        onClick={handleTogglePlay}
                        className="px-4 py-2 rounded-lg bg-[#56CCF2] text-[#002736] text-xs font-semibold flex items-center gap-1.5 disabled:opacity-40"
                      >
                        {isPlaying ? <Pause className="w-4 h-4" /> : <Play className="w-4 h-4" />}
                        {isPlaying ? 'Pause' : 'Play'}
                      </button>
                      <button
                        type="button"
                        onClick={() => stepPreset(1)}
                        className="px-3 py-1.5 rounded-lg bg-white/10 hover:bg-white/20 text-xs flex items-center gap-1.5"
                      >
                        Next Preset <SkipForward className="w-4 h-4" />
                      </button>
                    </div>
                  </div>
                </>
              )}

              {/* Standard Canvas Overlay Controls */}
              {!isFullScreen && (
                <>
                  <button
                    type="button"
                    onClick={enterFullScreen}
                    className="absolute top-3 right-3 p-2 rounded-lg bg-black/60 text-white hover:bg-black/80"
                    title="Full-Screen Mode"
                  >
                    <Maximize2 className="w-4 h-4" />
                  </button>
                  <div className="absolute bottom-0 inset-x-0 px-3.5 py-2.5 bg-black/60 backdrop-blur-sm flex items-center justify-between gap-3 text-white">
                    <div className="min-w-0">
                      <p className="text-xs font-semibold truncate">{activePreset?.name}</p>
                      <p className="font-mono text-[11px] text-slate-300 tabular-nums truncate">
                        {activePreset?.author} · {telemetry.fps} FPS · {VISUALIZER_QUALITY_SCALES[vis.quality].label}
                      </p>
                    </div>
                    <div className="flex items-center gap-1.5 shrink-0">
                      <button
                        type="button"
                        onClick={() => stepPreset(-1)}
                        className="p-1.5 rounded-md bg-white/10 hover:bg-white/20"
                        aria-label="Previous preset"
                      >
                        <SkipBack className="w-3.5 h-3.5" />
                      </button>
                      <button
                        type="button"
                        onClick={() => stepPreset(1)}
                        className="p-1.5 rounded-md bg-white/10 hover:bg-white/20"
                        aria-label="Next preset"
                      >
                        <SkipForward className="w-3.5 h-3.5" />
                      </button>
                    </div>
                  </div>
                </>
              )}
            </div>

            {!isFullScreen && (
              <div className="grid grid-cols-4 gap-3">
                {[
                  { label: 'BASS', value: telemetry.bass },
                  { label: 'MID', value: telemetry.mid },
                  { label: 'TREBLE', value: telemetry.treb },
                  { label: 'RMS', value: telemetry.rms },
                ].map((band) => (
                  <div
                    key={band.label}
                    className="p-2.5 rounded-xl bg-slate-50 dark:bg-[#0B0F14] border border-slate-200 dark:border-slate-800"
                  >
                    <div className="flex justify-between text-[11px] font-mono tabular-nums">
                      <span className="text-slate-500 dark:text-slate-400">{band.label}</span>
                      <span className="text-sky-700 dark:text-[#56CCF2]">{band.value.toFixed(2)}</span>
                    </div>
                    <div className="mt-1.5 h-1.5 rounded bg-slate-200 dark:bg-slate-800 overflow-hidden">
                      <div
                        className="h-full bg-sky-600 dark:bg-[#56CCF2] transition-all duration-75"
                        style={{ width: `${Math.min(100, (band.value / 1.5) * 100)}%` }}
                      />
                    </div>
                  </div>
                ))}
              </div>
            )}
          </div>

          {/* Visualization Settings Card */}
          <div className="border border-slate-200 dark:border-slate-800 rounded-2xl bg-white dark:bg-[#121820] p-5 space-y-4">
            <div className="flex items-center justify-between">
              <h3 className="font-display text-sm font-semibold text-slate-900 dark:text-slate-100">
                Visualization Controls ({mode})
              </h3>
              <label className="inline-flex items-center gap-2 text-xs font-medium cursor-pointer">
                <input
                  type="checkbox"
                  checked={vis.autoSwitchEnabled}
                  onChange={(e) =>
                    updateVis((c) => ({ ...c, autoSwitchEnabled: e.target.checked }))
                  }
                />
                <span>Auto-Switch Presets</span>
              </label>
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
              <div>
                <div className="flex justify-between text-xs mb-1">
                  <span>Brightness</span>
                  <span className="font-mono tabular-nums text-sky-700 dark:text-[#56CCF2]">
                    {Math.round(vis.brightness * 100)}%
                  </span>
                </div>
                <input
                  type="range"
                  min={0.4}
                  max={1.6}
                  step={0.05}
                  value={vis.brightness}
                  onChange={(e) =>
                    updateVis((c) => ({ ...c, brightness: parseFloat(e.target.value) }))
                  }
                  className="w-full accent-sky-500"
                />
              </div>

              <div>
                <div className="flex justify-between text-xs mb-1">
                  <span>Audio Sensitivity</span>
                  <span className="font-mono tabular-nums text-sky-700 dark:text-[#56CCF2]">
                    {vis.audioSensitivity.toFixed(2)}x
                  </span>
                </div>
                <input
                  type="range"
                  min={0.2}
                  max={2.5}
                  step={0.05}
                  value={vis.audioSensitivity}
                  onChange={(e) =>
                    updateVis((c) => ({ ...c, audioSensitivity: parseFloat(e.target.value) }))
                  }
                  className="w-full accent-sky-500"
                />
              </div>

              {mode !== 'BASIC' && (
                <>
                  <div>
                    <div className="flex justify-between text-xs mb-1">
                      <span>Beat Detection Sensitivity</span>
                      <span className="font-mono tabular-nums text-sky-700 dark:text-[#56CCF2]">
                        {vis.beatSensitivity.toFixed(2)}x
                      </span>
                    </div>
                    <input
                      type="range"
                      min={0.2}
                      max={2.5}
                      step={0.05}
                      value={vis.beatSensitivity}
                      onChange={(e) =>
                        updateVis((c) => ({ ...c, beatSensitivity: parseFloat(e.target.value) }))
                      }
                      className="w-full accent-sky-500"
                    />
                  </div>

                  <div>
                    <div className="flex justify-between text-xs mb-1">
                      <span>Preset Transition Duration</span>
                      <span className="font-mono tabular-nums text-sky-700 dark:text-[#56CCF2]">
                        {vis.transitionDurationSec.toFixed(1)} s
                      </span>
                    </div>
                    <input
                      type="range"
                      min={0}
                      max={8}
                      step={0.2}
                      value={vis.transitionDurationSec}
                      onChange={(e) =>
                        updateVis((c) => ({
                          ...c,
                          transitionDurationSec: parseFloat(e.target.value),
                        }))
                      }
                      className="w-full accent-sky-500"
                    />
                  </div>

                  <div>
                    <div className="flex justify-between text-xs mb-1">
                      <span>Auto-Switch Interval</span>
                      <span className="font-mono tabular-nums text-sky-700 dark:text-[#56CCF2]">
                        {vis.autoSwitchIntervalSec} s
                      </span>
                    </div>
                    <input
                      type="range"
                      min={5}
                      max={120}
                      step={5}
                      value={vis.autoSwitchIntervalSec}
                      onChange={(e) =>
                        updateVis((c) => ({
                          ...c,
                          autoSwitchIntervalSec: parseInt(e.target.value, 10),
                        }))
                      }
                      className="w-full accent-sky-500"
                    />
                  </div>
                </>
              )}

              {mode === 'EXPERT' && (
                <div>
                  <div className="flex justify-between text-xs mb-1">
                    <span>Frame-Rate Limit</span>
                    <span className="font-mono tabular-nums text-sky-700 dark:text-[#56CCF2]">
                      {vis.targetFps} FPS
                    </span>
                  </div>
                  <input
                    type="range"
                    min={30}
                    max={120}
                    step={15}
                    value={vis.targetFps}
                    onChange={(e) =>
                      updateVis((c) => ({ ...c, targetFps: parseInt(e.target.value, 10) }))
                    }
                    className="w-full accent-sky-500"
                  />
                </div>
              )}
            </div>

            {mode === 'EXPERT' && (
              <div>
                <p className="text-xs font-medium mb-2">Render Resolution Quality</p>
                <div className="grid grid-cols-4 gap-2">
                  {(Object.keys(VISUALIZER_QUALITY_SCALES) as VisualizerQuality[]).map((q) => (
                    <button
                      key={q}
                      type="button"
                      onClick={() => updateVis((c) => ({ ...c, quality: q }))}
                      className={`py-2 px-2 rounded-lg text-xs font-medium border transition-colors ${
                        vis.quality === q
                          ? 'bg-slate-900 text-white border-slate-900 dark:bg-[#56CCF2] dark:text-[#002736] dark:border-[#56CCF2]'
                          : 'border-slate-300 dark:border-slate-700 text-slate-600 dark:text-slate-400'
                      }`}
                    >
                      {VISUALIZER_QUALITY_SCALES[q].label}
                    </button>
                  ))}
                </div>
              </div>
            )}
          </div>
        </div>

        {/* Right: MilkDrop Preset Browser + .milk Import */}
        <div className="lg:col-span-5 border border-slate-200 dark:border-slate-800 rounded-2xl bg-white dark:bg-[#121820] p-5 space-y-4">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <h3 className="font-display text-sm font-semibold text-slate-900 dark:text-slate-100">
              MilkDrop Presets ({vis.presets.length})
            </h3>
            <div className="flex flex-wrap items-center gap-2">
              <button
                type="button"
                onClick={handleLoadSampleContainer}
                className="px-2.5 py-1.5 rounded-lg text-xs font-medium border border-sky-500/40 bg-sky-500/10 text-sky-700 dark:text-[#56CCF2] hover:bg-sky-500/20"
              >
                Load 7 Samples
              </button>
              <label className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-medium bg-slate-900 text-white dark:bg-[#56CCF2] dark:text-[#002736] cursor-pointer">
                <Upload className="w-3.5 h-3.5" />
                <span>Import .milk / .txt</span>
                <input
                  type="file"
                  accept=".milk,.txt"
                  multiple
                  onChange={(e) => handleImportFiles(e.target.files, false)}
                  className="hidden"
                />
              </label>
              <label className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-medium border border-slate-300 dark:border-slate-700 cursor-pointer hover:bg-slate-50 dark:hover:bg-[#1B2430]">
                <FolderUp className="w-3.5 h-3.5" />
                <span>Folder</span>
                <input
                  type="file"
                  multiple
                  webkitdirectory=""
                  onChange={(e) => handleImportFiles(e.target.files, true)}
                  className="hidden"
                />
              </label>
            </div>
          </div>

          {vis.lastImportSummary?.message && (
            <div className="p-2.5 rounded-lg bg-sky-500/10 border border-sky-500/30 text-xs text-sky-700 dark:text-[#56CCF2]">
              {vis.lastImportSummary.message}
            </div>
          )}

          <div className="relative">
            <Search className="w-4 h-4 text-slate-400 absolute left-3 top-2.5" />
            <input
              type="text"
              value={searchQuery}
              onChange={(e) => setSearchQuery(e.target.value)}
              placeholder="Search presets, authors, or folders..."
              className="w-full pl-9 pr-3 py-2 rounded-lg border border-slate-300 dark:border-slate-700 bg-transparent text-xs"
            />
          </div>

          <div className="flex flex-wrap gap-1.5">
            <button
              type="button"
              onClick={() => setFavoritesOnly((f) => !f)}
              className={`px-2.5 py-1 rounded-md text-xs border inline-flex items-center gap-1 ${
                favoritesOnly
                  ? 'bg-slate-900 text-white border-slate-900 dark:bg-[#56CCF2] dark:text-[#002736] dark:border-[#56CCF2]'
                  : 'border-slate-300 dark:border-slate-700 text-slate-600 dark:text-slate-400'
              }`}
            >
              <Star className="w-3 h-3" /> Favorites
            </button>
            <button
              type="button"
              onClick={() => setSelectedCollection('ALL')}
              className={`px-2.5 py-1 rounded-md text-xs border ${
                selectedCollection === 'ALL'
                  ? 'bg-slate-900 text-white border-slate-900 dark:bg-[#56CCF2] dark:text-[#002736] dark:border-[#56CCF2]'
                  : 'border-slate-300 dark:border-slate-700 text-slate-600 dark:text-slate-400'
              }`}
            >
              All Collections
            </button>
            {collections.map((col) => (
              <button
                key={col}
                type="button"
                onClick={() => setSelectedCollection(col)}
                className={`px-2.5 py-1 rounded-md text-xs border ${
                  selectedCollection === col
                    ? 'bg-slate-900 text-white border-slate-900 dark:bg-[#56CCF2] dark:text-[#002736] dark:border-[#56CCF2]'
                    : 'border-slate-300 dark:border-slate-700 text-slate-600 dark:text-slate-400'
                }`}
              >
                {col}
              </button>
            ))}
          </div>

          <div className="divide-y divide-slate-200 dark:divide-slate-800 max-h-[340px] overflow-y-auto pr-1">
            {filteredPresets.length === 0 ? (
              <p className="text-xs text-slate-500 dark:text-slate-400 py-8 text-center">
                No matching MilkDrop presets.
              </p>
            ) : (
              filteredPresets.map((preset) => {
                const selected = preset.id === activePreset?.id;
                return (
                  <div
                    key={preset.id}
                    className={`py-2.5 px-2 rounded-lg flex items-center justify-between gap-2 transition-colors ${
                      selected ? 'bg-sky-500/10' : 'hover:bg-slate-50 dark:hover:bg-[#1B2430]/50'
                    }`}
                  >
                    <button
                      type="button"
                      onClick={() => updateVis((cur) => ({ ...cur, activePresetId: preset.id }))}
                      className="min-w-0 flex-1 text-left"
                    >
                      <p
                        className={`text-xs font-semibold truncate ${
                          selected
                            ? 'text-sky-700 dark:text-[#56CCF2]'
                            : 'text-slate-900 dark:text-slate-100'
                        }`}
                      >
                        {preset.name}
                      </p>
                      <p className="text-[11px] text-slate-500 dark:text-slate-400 truncate">
                        {preset.author} · {preset.collectionName}
                      </p>
                      {preset.compatibility !== 'FULL_MILKDROP_CORE' && (
                        <p className="text-[10px] text-amber-600 dark:text-amber-400 mt-0.5 line-clamp-2">
                          {preset.compatibilityNote}
                        </p>
                      )}
                    </button>

                    <div className="flex items-center gap-1 shrink-0">
                      <button
                        type="button"
                        onClick={() =>
                          updateVis((cur) => ({
                            ...cur,
                            presets: cur.presets.map((p) =>
                              p.id === preset.id ? { ...p, isFavorite: !p.isFavorite } : p
                            ),
                          }))
                        }
                        className="p-1.5 rounded-md hover:bg-slate-200/60 dark:hover:bg-slate-800"
                        aria-label="Toggle favorite"
                      >
                        <Star
                          className={`w-3.5 h-3.5 ${
                            preset.isFavorite
                              ? 'fill-sky-600 text-sky-600 dark:fill-[#56CCF2] dark:text-[#56CCF2]'
                              : 'text-slate-400'
                          }`}
                        />
                      </button>

                      {!preset.isBuiltIn && (
                        <button
                          type="button"
                          onClick={() =>
                            updateVis((cur) => {
                              const remaining = cur.presets.filter((p) => p.id !== preset.id);
                              const nextActive =
                                cur.activePresetId === preset.id
                                  ? (remaining[0]?.id ?? '')
                                  : cur.activePresetId;
                              return {
                                ...cur,
                                presets: remaining,
                                activePresetId: nextActive,
                              };
                            })
                          }
                          className="p-1.5 rounded-md text-rose-500 hover:bg-rose-500/10"
                          aria-label="Delete imported preset"
                        >
                          <Trash2 className="w-3.5 h-3.5" />
                        </button>
                      )}
                    </div>
                  </div>
                );
              })
            )}
          </div>

          {activeAudit && activePreset && (
            <div className="p-3 rounded-xl bg-slate-50 dark:bg-[#0B0F14] border border-slate-200 dark:border-slate-800 space-y-2 text-[11px]">
              <div className="flex items-center justify-between gap-2">
                <span className="font-semibold text-slate-900 dark:text-slate-100 truncate">
                  Compatibility Audit: {activePreset.name}
                </span>
                <span
                  className={`px-2 py-0.5 rounded border font-mono text-[10px] shrink-0 ${
                    activeAudit.compatibility === 'FULL_MILKDROP_CORE'
                      ? 'border-emerald-500/40 text-emerald-700 dark:text-emerald-400 bg-emerald-500/10'
                      : 'border-amber-500/40 text-amber-700 dark:text-amber-400 bg-amber-500/10'
                  }`}
                >
                  {activeAudit.compatibility === 'FULL_MILKDROP_CORE'
                    ? 'CORE SUPPORTED'
                    : 'PARTIAL FALLBACK'}
                </span>
              </div>

              <div>
                <p className="font-semibold text-emerald-700 dark:text-emerald-400">Supported</p>
                <ul className="list-disc list-inside text-slate-600 dark:text-slate-400 space-y-0.5">
                  {activeAudit.supportedFeatures.map((item) => (
                    <li key={item}>{item}</li>
                  ))}
                </ul>
              </div>

              {activeAudit.partialFeatures.length > 0 && (
                <div>
                  <p className="font-semibold text-amber-700 dark:text-amber-400">
                    Partially Supported
                  </p>
                  <ul className="list-disc list-inside text-slate-600 dark:text-slate-400 space-y-0.5">
                    {activeAudit.partialFeatures.map((item) => (
                      <li key={item}>{item}</li>
                    ))}
                  </ul>
                </div>
              )}

              {activeAudit.unsupportedFeatures.length > 0 && (
                <div>
                  <p className="font-semibold text-rose-600 dark:text-rose-400">Unsupported</p>
                  <ul className="list-disc list-inside text-slate-600 dark:text-slate-400 space-y-0.5">
                    {activeAudit.unsupportedFeatures.map((item) => (
                      <li key={item}>{item}</li>
                    ))}
                  </ul>
                </div>
              )}
            </div>
          )}
        </div>
      </div>
    </div>
  );
};
