import React, { useRef } from 'react';

interface RotaryKnobProps {
  label: string;
  value: number;
  min: number;
  max: number;
  defaultValue: number;
  formattedValue: string;
  logarithmic?: boolean;
  size?: number;
  accentHex?: string;
  isDark?: boolean;
  onChange: (nextValue: number) => void;
}

function toNormalized(value: number, min: number, max: number, logarithmic: boolean): number {
  const clamped = Math.min(Math.max(value, min), max);
  if (!logarithmic || min <= 0) {
    return max === min ? 0 : (clamped - min) / (max - min);
  }
  const minLog = Math.log(min);
  const maxLog = Math.log(max);
  return (Math.log(clamped) - minLog) / (maxLog - minLog);
}

function fromNormalized(norm: number, min: number, max: number, logarithmic: boolean): number {
  const n = Math.min(Math.max(norm, 0), 1);
  if (!logarithmic || min <= 0) {
    return min + (max - min) * n;
  }
  const minLog = Math.log(min);
  const maxLog = Math.log(max);
  return Math.exp(minLog + n * (maxLog - minLog));
}

function polarToCartesian(cx: number, cy: number, radius: number, angleDeg: number) {
  const rad = (angleDeg * Math.PI) / 180;
  return {
    x: cx + radius * Math.cos(rad),
    y: cy + radius * Math.sin(rad),
  };
}

function describeArc(
  cx: number,
  cy: number,
  radius: number,
  startAngle: number,
  endAngle: number
): string {
  const start = polarToCartesian(cx, cy, radius, startAngle);
  const end = polarToCartesian(cx, cy, radius, endAngle);
  const diff = endAngle - startAngle;
  const largeArcFlag = Math.abs(diff) <= 180 ? '0' : '1';
  const sweepFlag = diff >= 0 ? '1' : '0';
  return `M ${start.x.toFixed(2)} ${start.y.toFixed(2)} A ${radius} ${radius} 0 ${largeArcFlag} ${sweepFlag} ${end.x.toFixed(2)} ${end.y.toFixed(2)}`;
}

export const RotaryKnob: React.FC<RotaryKnobProps> = ({
  label,
  value,
  min,
  max,
  defaultValue,
  formattedValue,
  logarithmic = false,
  size = 72,
  accentHex,
  isDark = true,
  onChange,
}) => {
  const dragRef = useRef<{ startY: number; startNorm: number } | null>(null);
  const norm = toNormalized(value, min, max, logarithmic);

  const startAngle = 135;
  const totalSweep = 270;
  const currentAngle = startAngle + norm * totalSweep;

  const isBipolar = min < 0 && max > 0;
  const zeroNorm = isBipolar ? toNormalized(0, min, max, false) : 0;
  const zeroAngle = startAngle + zeroNorm * totalSweep;

  const cx = size / 2;
  const cy = size / 2;
  const radius = size / 2 - 7;

  const strokeAccent = accentHex ?? (isDark ? '#56CCF2' : '#006788');
  const trackStroke = isDark ? '#273342' : '#CBD5E1';
  const bodyFill = isDark ? '#161E29' : '#E9EFF5';
  const bodyBorder = isDark ? '#324052' : '#B8C5D4';
  const pointerColor = isDark ? '#E6EDF5' : '#10161D';

  const pointerStart = polarToCartesian(cx, cy, radius * 0.22, currentAngle);
  const pointerEnd = polarToCartesian(cx, cy, radius * 0.72, currentAngle);

  const handlePointerDown = (e: React.PointerEvent<SVGSVGElement>) => {
    e.currentTarget.setPointerCapture(e.pointerId);
    dragRef.current = { startY: e.clientY, startNorm: norm };
  };

  const handlePointerMove = (e: React.PointerEvent<SVGSVGElement>) => {
    if (!dragRef.current) return;
    const dy = dragRef.current.startY - e.clientY;
    const nextNorm = Math.min(Math.max(dragRef.current.startNorm + dy / 170, 0), 1);
    onChange(fromNormalized(nextNorm, min, max, logarithmic));
  };

  const handlePointerUp = (e: React.PointerEvent<SVGSVGElement>) => {
    if (dragRef.current) {
      e.currentTarget.releasePointerCapture(e.pointerId);
      dragRef.current = null;
    }
  };

  return (
    <div className="flex flex-col items-center select-none">
      <svg
        width={size}
        height={size}
        role="slider"
        tabIndex={0}
        aria-label={label}
        aria-valuemin={min}
        aria-valuemax={max}
        aria-valuenow={Number(value.toFixed(2))}
        onPointerDown={handlePointerDown}
        onPointerMove={handlePointerMove}
        onPointerUp={handlePointerUp}
        onPointerCancel={handlePointerUp}
        onDoubleClick={() => onChange(defaultValue)}
        onKeyDown={(e) => {
          const step = e.shiftKey ? 0.05 : 0.015;
          if (e.key === 'ArrowUp' || e.key === 'ArrowRight') {
            e.preventDefault();
            onChange(fromNormalized(norm + step, min, max, logarithmic));
          } else if (e.key === 'ArrowDown' || e.key === 'ArrowLeft') {
            e.preventDefault();
            onChange(fromNormalized(norm - step, min, max, logarithmic));
          }
        }}
        className="cursor-ns-resize touch-none focus:outline-none focus-visible:ring-2 focus-visible:ring-sky-400 rounded-full"
      >
        <path
          d={describeArc(cx, cy, radius, startAngle, startAngle + totalSweep)}
          fill="none"
          stroke={trackStroke}
          strokeWidth={4}
          strokeLinecap="round"
        />
        {Math.abs(currentAngle - (isBipolar ? zeroAngle : startAngle)) > 0.5 && (
          <path
            d={describeArc(cx, cy, radius, isBipolar ? zeroAngle : startAngle, currentAngle)}
            fill="none"
            stroke={strokeAccent}
            strokeWidth={4}
            strokeLinecap="round"
          />
        )}
        <circle
          cx={cx}
          cy={cy}
          r={radius - 6}
          fill={bodyFill}
          stroke={bodyBorder}
          strokeWidth={1.25}
        />
        <line
          x1={pointerStart.x}
          y1={pointerStart.y}
          x2={pointerEnd.x}
          y2={pointerEnd.y}
          stroke={pointerColor}
          strokeWidth={2.25}
          strokeLinecap="round"
        />
      </svg>
      <span className={`text-[11px] mt-1 ${isDark ? 'text-[#9BA8B8]' : 'text-[#4D5A68]'}`}>
        {label}
      </span>
      <span className={`font-mono text-xs font-medium tabular-nums ${isDark ? 'text-[#E6EDF5]' : 'text-[#10161D]'}`}>
        {formattedValue}
      </span>
    </div>
  );
};
