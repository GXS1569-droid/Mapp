import React, { useMemo, useState } from 'react';
import { Check, Copy, Search } from 'lucide-react';

const androidRawFiles = import.meta.glob('/android/**/*.{kt,kts,toml,xml,pro,properties,md}', {
  query: '?raw',
  import: 'default',
  eager: true,
}) as Record<string, string>;

interface FileEntry {
  path: string;
  layer: string;
  content: string;
  lines: number;
}

function classifyLayer(path: string): string {
  if (path.includes('/domain/')) return 'Domain';
  if (path.includes('/data/')) return 'Data';
  if (path.includes('/dsp/')) return 'DSP Engine';
  if (path.includes('/playback/')) return 'Playback';
  if (path.includes('/visualization/')) return 'MilkDrop Engine';
  if (path.includes('/ui/')) return 'Compose UI';
  if (path.includes('/di/') || path.endsWith('AuralisApplication.kt') || path.endsWith('MainActivity.kt')) {
    return 'App & DI';
  }
  if (path.includes('/res/') || path.endsWith('AndroidManifest.xml')) return 'Resources & Manifest';
  return 'Gradle & Docs';
}

export const ProjectSourceInspector: React.FC = () => {
  const files: FileEntry[] = useMemo(() => {
    return Object.entries(androidRawFiles)
      .map(([path, content]) => ({
        path: path.replace(/^\//, ''),
        layer: classifyLayer(path),
        content,
        lines: content.split('\n').length,
      }))
      .sort((a, b) => a.path.localeCompare(b.path));
  }, []);

  const [query, setQuery] = useState('');
  const [selectedLayer, setSelectedLayer] = useState<string>('All');
  const [selectedPath, setSelectedPath] = useState<string>(
    () => files.find((f) => f.path.endsWith('MainActivity.kt'))?.path ?? files[0]?.path ?? ''
  );
  const [copied, setCopied] = useState(false);

  const layers = ['All', 'Gradle & Docs', 'App & DI', 'Domain', 'Playback', 'DSP Engine', 'MilkDrop Engine', 'Data', 'Compose UI', 'Resources & Manifest'];

  const filteredFiles = useMemo(() => {
    return files.filter((file) => {
      const matchesLayer = selectedLayer === 'All' || file.layer === selectedLayer;
      const matchesQuery =
        !query.trim() || file.path.toLowerCase().includes(query.trim().toLowerCase());
      return matchesLayer && matchesQuery;
    });
  }, [files, selectedLayer, query]);

  const activeFile = files.find((f) => f.path === selectedPath) ?? filteredFiles[0];

  const handleCopy = async () => {
    if (!activeFile) return;
    try {
      await navigator.clipboard.writeText(activeFile.content);
      setCopied(true);
      window.setTimeout(() => setCopied(false), 1600);
    } catch {
      // Clipboard unavailable in restricted context
    }
  };

  return (
    <div className="border border-slate-200 dark:border-slate-800 rounded-2xl bg-white dark:bg-[#121820] overflow-hidden">
      <div className="p-4 border-b border-slate-200 dark:border-slate-800 flex flex-wrap items-center justify-between gap-4">
        <div>
          <h2 className="font-display text-base font-semibold text-slate-900 dark:text-slate-100">
            Android Project Source Inspector
          </h2>
          <p className="text-xs text-slate-500 dark:text-slate-400 mt-0.5 tabular-nums">
            {files.length} files generated in android/ · Gradle Kotlin DSL · Target SDK 36
          </p>
        </div>

        <div className="relative min-w-[220px]">
          <Search className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2 pointer-events-none" />
          <input
            type="text"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Filter file path..."
            className="w-full pl-9 pr-3 py-2 text-xs rounded-lg border border-slate-200 dark:border-slate-700 bg-slate-50 dark:bg-[#0B0F14] text-slate-900 dark:text-slate-100 focus:outline-none focus:ring-2 focus:ring-sky-500"
          />
        </div>
      </div>

      {/* Layer filter bar */}
      <div className="px-4 py-2.5 border-b border-slate-200 dark:border-slate-800 flex flex-wrap gap-1.5 bg-slate-50/70 dark:bg-[#0B0F14]/60">
        {layers.map((layer) => (
          <button
            key={layer}
            type="button"
            onClick={() => setSelectedLayer(layer)}
            className={`px-2.5 py-1 text-xs font-medium rounded-md transition-colors whitespace-nowrap shrink-0 ${
              selectedLayer === layer
                ? 'bg-slate-900 text-white dark:bg-[#56CCF2] dark:text-[#002736]'
                : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-200'
            }`}
          >
            {layer}
          </button>
        ))}
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-12 min-h-[480px]">
        {/* File list */}
        <div className="lg:col-span-4 border-b lg:border-b-0 lg:border-r border-slate-200 dark:border-slate-800 max-h-[480px] overflow-y-auto divide-y divide-slate-100 dark:divide-slate-800/70">
          {filteredFiles.length === 0 ? (
            <div className="p-6 text-xs text-slate-500 dark:text-slate-400">
              No files match the current filter.
            </div>
          ) : (
            filteredFiles.map((file) => {
              const isSelected = activeFile?.path === file.path;
              const shortName = file.path.split('/').pop() ?? file.path;
              return (
                <button
                  key={file.path}
                  type="button"
                  onClick={() => setSelectedPath(file.path)}
                  className={`w-full text-left px-4 py-2.5 transition-colors ${
                    isSelected
                      ? 'bg-sky-50 dark:bg-[#0A4358]/40'
                      : 'hover:bg-slate-50 dark:hover:bg-[#1B2430]/50'
                  }`}
                >
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-xs font-medium text-slate-900 dark:text-slate-100 truncate">
                      {shortName}
                    </span>
                    <span className="font-mono text-[11px] text-slate-500 dark:text-slate-400 tabular-nums shrink-0">
                      {file.lines}L
                    </span>
                  </div>
                  <p className="font-mono text-[11px] text-slate-500 dark:text-slate-400 truncate mt-0.5">
                    {file.layer} · {file.path}
                  </p>
                </button>
              );
            })
          )}
        </div>

        {/* Code viewer */}
        <div className="lg:col-span-8 flex flex-col bg-slate-950 text-slate-100">
          {activeFile && (
            <>
              <div className="px-4 py-2.5 border-b border-slate-800 flex items-center justify-between gap-4">
                <span className="font-mono text-xs text-slate-300 truncate">
                  {activeFile.path}
                </span>
                <button
                  type="button"
                  onClick={handleCopy}
                  className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-md border border-slate-700 text-xs text-slate-200 hover:bg-slate-800 whitespace-nowrap shrink-0"
                >
                  {copied ? <Check className="w-3.5 h-3.5 text-emerald-400" /> : <Copy className="w-3.5 h-3.5" />}
                  {copied ? 'Copied' : 'Copy'}
                </button>
              </div>
              <pre className="p-4 text-xs font-mono leading-relaxed overflow-auto max-h-[430px] text-slate-200">
                <code>{activeFile.content}</code>
              </pre>
            </>
          )}
        </div>
      </div>
    </div>
  );
};
