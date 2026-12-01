import React, { useMemo, useRef, useState } from 'react';
import { computeEqResponseCurve } from '../audio/biquadMath';
import { EqualizerState } from '../types/auralis';

interface InteractiveEqGraphProps {
  equalizer: EqualizerState;
  isDark?: boolean;
  height?: number;
  onSelectParametricBand: (bandId: string) => void;
  onMoveParametricBand: (bandId: string, frequencyHz: number, gainDb: number) => void;
}

const VIEW_W = 680;
const VIEW_H = 240;
const PAD_L = 36;
const PAD_R = 14;
const PAD_T = 16;
const PAD_B = 26;
const PLOT_W = VIEW_W - PAD_L - PAD_R;
const PLOT_H = VIEW_H - PAD_T - PAD_B;

function freqToX(freqHz: number): number {
  const minLog = Math.log(20);
  const maxLog = Math.log(20000);
  const clamped = Math.min(Math.max(freqHz, 20), 20000);
  const norm = (Math.log(clamped) - minLog) / (maxLog - minLog);
  return PAD_L + norm * PLOT_W;
}

function xToFreq(x: number): number {
  const norm = Math.min(Math.max((x - PAD_L) / PLOT_W, 0), 1);
  const minLog = Math.log(20);
  const maxLog = Math.log(20000);
  return Math.exp(minLog + norm * (maxLog - minLog));
}

function gainToY(gainDb: number, rangeDb: number): number {
  const norm = Math.min(Math.max((rangeDb - gainDb) / (2 * rangeDb), 0), 1);
  return PAD_T + norm * PLOT_H;
}

function yToGain(y: number, rangeDb: number): number {
  const norm = Math.min(Math.max((y - PAD_T) / PLOT_H, 0), 1);
  return Math.min(Math.max(rangeDb - norm * 2 * rangeDb, -rangeDb), rangeDb);
}

export const InteractiveEqGraph: React.FC<InteractiveEqGraphProps> = ({
  equalizer,
  isDark = true,
  height = 240,
  onSelectParametricBand,
  onMoveParametricBand,
}) => {
  const svgRef = useRef<SVGSVGElement | null>(null);
  const [draggingBandId, setDraggingBandId] = useState<string | null>(null);
  const rangeDb = equalizer.gainRangeDb;

  const points = useMemo(() => computeEqResponseCurve(equalizer, 140, 48000), [equalizer]);

  const leftPath = useMemo(() => {
    return points
      .map((pt, idx) => {
        const x = freqToX(pt.frequencyHz).toFixed(2);
        const y = gainToY(pt.leftGainDb, rangeDb).toFixed(2);
        return `${idx === 0 ? 'M' : 'L'} ${x} ${y}`;
      })
      .join(' ');
  }, [points, rangeDb]);

  const leftAreaPath = useMemo(() => {
    if (points.length === 0) return '';
    const zeroY = gainToY(0, rangeDb).toFixed(2);
    const startX = freqToX(points[0].frequencyHz).toFixed(2);
    const endX = freqToX(points[points.length - 1].frequencyHz).toFixed(2);
    return `${leftPath} L ${endX} ${zeroY} L ${startX} ${zeroY} Z`;
  }, [leftPath, points, rangeDb]);

  const rightPath = useMemo(() => {
    return points
      .map((pt, idx) => {
        const x = freqToX(pt.frequencyHz).toFixed(2);
        const y = gainToY(pt.rightGainDb, rangeDb).toFixed(2);
        return `${idx === 0 ? 'M' : 'L'} ${x} ${y}`;
      })
      .join(' ');
  }, [points, rangeDb]);

  const selectedBandFill = useMemo(() => {
    if (!equalizer.enabled || equalizer.topology !== 'PARAMETRIC' || points.length === 0) return '';
    const zeroY = gainToY(0, rangeDb).toFixed(2);
    const startX = freqToX(points[0].frequencyHz).toFixed(2);
    const endX = freqToX(points[points.length - 1].frequencyHz).toFixed(2);
    const curve = points
      .map((pt, idx) => {
        const x = freqToX(pt.frequencyHz).toFixed(2);
        const y = gainToY(pt.selectedBandGainDb, rangeDb).toFixed(2);
        return `${idx === 0 ? 'M' : 'L'} ${x} ${y}`;
      })
      .join(' ');
    return `${curve} L ${endX} ${zeroY} L ${startX} ${zeroY} Z`;
  }, [equalizer.enabled, equalizer.topology, points, rangeDb]);

  const freqTicks = [
    { f: 20, label: '20' },
    { f: 50, label: '50' },
    { f: 100, label: '100' },
    { f: 200, label: '200' },
    { f: 500, label: '500' },
    { f: 1000, label: '1k' },
    { f: 2000, label: '2k' },
    { f: 5000, label: '5k' },
    { f: 10000, label: '10k' },
    { f: 20000, label: '20k' },
  ];

  const dbTicks = [-rangeDb, -rangeDb / 2, 0, rangeDb / 2, rangeDb];

  const clientToSvgCoords = (clientX: number, clientY: number) => {
    const svg = svgRef.current;
    if (!svg) return { x: PAD_L, y: PAD_T + PLOT_H / 2 };
    const rect = svg.getBoundingClientRect();
    const x = ((clientX - rect.left) / rect.width) * VIEW_W;
    const y = ((clientY - rect.top) / rect.height) * VIEW_H;
    return { x, y };
  };

  const handleSvgPointerDown = (e: React.PointerEvent<SVGSVGElement>) => {
    if (equalizer.topology !== 'PARAMETRIC') return;
    const { x, y } = clientToSvgCoords(e.clientX, e.clientY);
    let nearestId = equalizer.selectedParametricBandId;
    let bestDist = Infinity;
    for (const band of equalizer.parametricBands) {
      const bx = freqToX(band.frequencyHz);
      const by = gainToY(band.gainDb, rangeDb);
      const dist = Math.hypot(bx - x, by - y);
      if (dist < bestDist) {
        bestDist = dist;
        nearestId = band.id;
      }
    }
    if (bestDist <= 38) {
      e.currentTarget.setPointerCapture(e.pointerId);
      setDraggingBandId(nearestId);
      onSelectParametricBand(nearestId);
      onMoveParametricBand(nearestId, xToFreq(x), yToGain(y, rangeDb));
    }
  };

  const handleSvgPointerMove = (e: React.PointerEvent<SVGSVGElement>) => {
    if (!draggingBandId) return;
    const { x, y } = clientToSvgCoords(e.clientX, e.clientY);
    onMoveParametricBand(draggingBandId, xToFreq(x), yToGain(y, rangeDb));
  };

  const handleSvgPointerUp = (e: React.PointerEvent<SVGSVGElement>) => {
    if (draggingBandId) {
      e.currentTarget.releasePointerCapture(e.pointerId);
      setDraggingBandId(null);
    }
  };

  const bgSurface = isDark ? '#0B0F14' : '#F1F5F9';
  const gridStroke = isDark ? '#1E293B' : '#CBD5E1';
  const zeroStroke = isDark ? '#334155' : '#94A3B8';
  const labelColor = isDark ? '#64748B' : '#64748B';
  const primaryColor = isDark ? '#56CCF2' : '#006788';
  const rightColor = isDark ? '#F0B45A' : '#8C5300';

  return (
    <div className="w-full rounded-xl overflow-hidden border border-slate-200 dark:border-[#324052]">
      <svg
        ref={svgRef}
        viewBox={`0 0 ${VIEW_W} ${VIEW_H}`}
        style={{ height }}
        onPointerDown={handleSvgPointerDown}
        onPointerMove={handleSvgPointerMove}
        onPointerUp={handleSvgPointerUp}
        onPointerCancel={handleSvgPointerUp}
        className="w-full block touch-none select-none"
      >
        <defs>
          <linearGradient id="auralisEqFill" x1="0" y1="0" x2="0" y2="1">
            <stop offset="0%" stopColor={primaryColor} stopOpacity={0.26} />
            <stop offset="100%" stopColor={primaryColor} stopOpacity={0.02} />
          </linearGradient>
        </defs>

        <rect x={0} y={0} width={VIEW_W} height={VIEW_H} fill={bgSurface} />

        {/* Vertical frequency grid */}
        {freqTicks.map(({ f, label }) => {
          const x = freqToX(f);
          return (
            <g key={f}>
              <line x1={x} y1={PAD_T} x2={x} y2={PAD_T + PLOT_H} stroke={gridStroke} strokeWidth={1} />
              <text
                x={x}
                y={VIEW_H - 8}
                textAnchor="middle"
                fontSize={10}
                fontFamily="JetBrains Mono, monospace"
                fill={labelColor}
              >
                {label}
              </text>
            </g>
          );
        })}

        {/* Horizontal dB grid */}
        {dbTicks.map((db) => {
          const y = gainToY(db, rangeDb);
          return (
            <g key={db}>
              <line
                x1={PAD_L}
                y1={y}
                x2={PAD_L + PLOT_W}
                y2={y}
                stroke={db === 0 ? zeroStroke : gridStroke}
                strokeWidth={db === 0 ? 1.5 : 1}
              />
              <text
                x={PAD_L - 6}
                y={y + 3}
                textAnchor="end"
                fontSize={10}
                fontFamily="JetBrains Mono, monospace"
                fill={labelColor}
              >
                {db > 0 ? `+${db}` : `${db}`}
              </text>
            </g>
          );
        })}

        {/* Selected parametric band shading */}
        {selectedBandFill && <path d={selectedBandFill} fill={primaryColor} fillOpacity={0.14} />}

        {/* Main response area & curve */}
        <path d={leftAreaPath} fill="url(#auralisEqFill)" opacity={equalizer.enabled ? 1 : 0.25} />
        <path
          d={leftPath}
          fill="none"
          stroke={equalizer.enabled ? primaryColor : zeroStroke}
          strokeWidth={2.25}
          strokeLinecap="round"
        />

        {/* Independent Right Channel curve when unlinked */}
        {!equalizer.stereoLinkEnabled && equalizer.topology === 'PARAMETRIC' && (
          <path
            d={rightPath}
            fill="none"
            stroke={equalizer.enabled ? rightColor : zeroStroke}
            strokeWidth={1.75}
            strokeDasharray="4 3"
            strokeLinecap="round"
          />
        )}

        {/* Control nodes */}
        {equalizer.topology === 'PARAMETRIC'
          ? equalizer.parametricBands.map((band, index) => {
              const cx = freqToX(band.frequencyHz);
              const cy = gainToY(band.gainDb, rangeDb);
              const isSelected = band.id === equalizer.selectedParametricBandId;
              const nodeColor = !band.enabled
                ? zeroStroke
                : band.channel === 'RIGHT_ONLY'
                  ? rightColor
                  : primaryColor;
              return (
                <g
                  key={band.id}
                  onClick={() => onSelectParametricBand(band.id)}
                  className="cursor-pointer"
                >
                  <circle
                    cx={cx}
                    cy={cy}
                    r={isSelected ? 8 : 6}
                    fill={nodeColor}
                    fillOpacity={isSelected ? 1 : 0.78}
                    stroke={isSelected ? '#FFFFFF' : bgSurface}
                    strokeWidth={isSelected ? 2 : 1.5}
                  />
                  <text
                    x={cx}
                    y={cy - 11}
                    textAnchor="middle"
                    fontSize={9}
                    fontFamily="JetBrains Mono, monospace"
                    fill={isSelected ? primaryColor : labelColor}
                  >
                    {index + 1}
                  </text>
                </g>
              );
            })
          : equalizer.graphicBands.map((band) => {
              const cx = freqToX(band.centerFrequencyHz);
              const cy = gainToY(band.gainDb, rangeDb);
              return (
                <circle
                  key={band.index}
                  cx={cx}
                  cy={cy}
                  r={4}
                  fill={equalizer.enabled ? primaryColor : zeroStroke}
                />
              );
            })}
      </svg>
    </div>
  );
};
