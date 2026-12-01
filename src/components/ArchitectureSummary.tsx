import React from 'react';

export const ArchitectureSummary: React.FC = () => {
  const layers = [
    {
      name: '01. Playback & DSP Pipeline (com.auralis.audio.playback + dsp)',
      status: 'Implemented',
      details:
        'AndroidMedia3PlaybackController routes Media3 ExoPlayer through DefaultAudioSink with [AuralisEqAudioProcessor, AuralisEffectsAudioProcessor, AuralisVisualizerTapAudioProcessor] in a single decode pass with zero audio interruption.',
    },
    {
      name: '02. MilkDrop Visualization Engine (com.auralis.audio.visualization)',
      status: 'OpenGL ES 3.0 Active',
      details:
        'AudioSpectrumAnalyzer (lock-free 512-pt Hann FFT ring buffer), MilkDropPresetParser (.milk INI, per-frame/init equations, wavecode/shapecode, HLSL/texture fallback flags), MilkDropExpressionEvaluator, and AuralisMilkDropGlRenderer (ping-pong FBO feedback warp shaders, touch ripple, crossfades, quality scaling, FPS limiter).',
    },
    {
      name: '03. Data & Persistence (Room v4 + Jetpack DataStore + SAF)',
      status: 'Implemented',
      details:
        'AuralisDatabase (PresetDao, EffectPresetDao, MilkDropPresetDao), MilkDropPresetRepository (SAF file/folder import preserving raw .milk files verbatim in filesDir/milkdrop_presets/), and UserPreferencesDataStore persisting EQ, Effects, and Visualizer settings.',
    },
    {
      name: '04. Jetpack Compose UI & Material 3 (ui.*)',
      status: 'Implemented',
      details:
        'VisualizerScreen with MilkDropSurfaceView, immersive Full-Screen mode with auto-hiding HUD, preset browser/search/favorites, PlayerScreen SAF loader, EqualizerScreen, and EffectsScreen sharing unified ViewModel state across Basic, Advanced, and Expert modes.',
    },
  ];

  const remainingWork = [
    'Compile and run ./gradlew assembleDebug and ./gradlew testDebugUnitTest in Android Studio / JDK 17 + Android SDK 36 (unavailable in this web sandbox) and test OpenGL ES 3.0 on Realme 12 5G.',
    'Custom HLSL warp_/comp_ shader blocks and external sampler_* preset textures currently trigger a documented PARTIAL_SHADER_FALLBACK to GLSL ES feedback shaders; full 1:1 HLSL-to-GLSL transpilation requires an optional native C++ libprojectM NDK build.',
    'MediaStore background library indexing and MediaSessionService lockscreen controls can be added on top of AndroidMedia3PlaybackController.',
  ];

  return (
    <div className="space-y-6">
      <div className="border border-slate-200 dark:border-slate-800 rounded-2xl bg-white dark:bg-[#121820] p-6">
        <h2 className="font-display text-lg font-semibold text-slate-900 dark:text-slate-100">
          Auralis Architecture Layers
        </h2>
        <p className="text-sm text-slate-600 dark:text-slate-400 mt-1">
          Clean separation between UI, Media3 playback, EQ &amp; Effects DSP, OpenGL ES MilkDrop rendering, and persistence layers.
        </p>

        <div className="mt-5 divide-y divide-slate-200 dark:divide-slate-800">
          {layers.map((layer) => (
            <div key={layer.name} className="py-4 first:pt-0 last:pb-0">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <h3 className="text-sm font-semibold text-slate-900 dark:text-slate-100">
                  {layer.name}
                </h3>
                <span className="font-mono text-xs text-sky-700 dark:text-[#56CCF2]">
                  {layer.status}
                </span>
              </div>
              <p className="text-sm text-slate-600 dark:text-slate-400 mt-1.5 leading-relaxed">
                {layer.details}
              </p>
            </div>
          ))}
        </div>
      </div>

      <div className="border border-slate-200 dark:border-slate-800 rounded-2xl bg-white dark:bg-[#121820] p-6">
        <h2 className="font-display text-lg font-semibold text-slate-900 dark:text-slate-100">
          Remaining Limitations &amp; Build Verification Notes
        </h2>
        <ul className="mt-4 space-y-2.5 text-sm text-slate-600 dark:text-slate-400 list-disc pl-5">
          {remainingWork.map((item) => (
            <li key={item} className="leading-relaxed">
              {item}
            </li>
          ))}
        </ul>
      </div>
    </div>
  );
};
