import React, { useRef } from 'react';

interface RotaryKnobProps {
  label: string;
  value: number; // 0..100
  accentPrimary: string;
  accentSecondary: string;
  onChange: (value: number) => void;
}

export function RotaryKnob({
  label,
  value,
  accentPrimary,
  accentSecondary,
  onChange,
}: RotaryKnobProps) {
  const containerRef = useRef<HTMLDivElement | null>(null);

  const updateFromPointer = (clientX: number, clientY: number) => {
    const el = containerRef.current;
    if (!el) return;
    const rect = el.getBoundingClientRect();
    const cx = rect.left + rect.width / 2;
    const cy = rect.top + rect.height / 2;
    let deg = (Math.atan2(clientY - cy, clientX - cx) * 180) / Math.PI;
    deg = (deg + 450) % 360;
    let norm = 0;
    if (deg >= 225) norm = (deg - 225) / 270;
    else if (deg <= 135) norm = (deg + 135) / 270;
    else norm = deg < 180 ? 1 : 0;
    onChange(Math.round(Math.max(0, Math.min(1, norm)) * 100));
  };

  const handlePointerDown = (e: React.PointerEvent<HTMLDivElement>) => {
    e.currentTarget.setPointerCapture(e.pointerId);
    updateFromPointer(e.clientX, e.clientY);
  };

  const handlePointerMove = (e: React.PointerEvent<HTMLDivElement>) => {
    if (e.buttons !== 1) return;
    updateFromPointer(e.clientX, e.clientY);
  };

  const radius = 38;
  const circumference = 2 * Math.PI * radius;
  const arcLength = circumference * 0.75;
  const activeLength = arcLength * (value / 100);
  const angleRad = ((135 + 270 * (value / 100)) * Math.PI) / 180;
  const dotX = 50 + 22 * Math.cos(angleRad);
  const dotY = 50 + 22 * Math.sin(angleRad);

  return (
    <div className="flex flex-col items-center gap-2 select-none">
      <div
        ref={containerRef}
        onPointerDown={handlePointerDown}
        onPointerMove={handlePointerMove}
        role="slider"
        aria-label={label}
        aria-valuemin={0}
        aria-valuemax={100}
        aria-valuenow={value}
        tabIndex={0}
        onKeyDown={(e) => {
          if (e.key === 'ArrowUp' || e.key === 'ArrowRight') onChange(Math.min(100, value + 5));
          if (e.key === 'ArrowDown' || e.key === 'ArrowLeft') onChange(Math.max(0, value - 5));
        }}
        className="relative w-24 h-24 cursor-pointer touch-none focus-visible:outline-2 focus-visible:outline-sky-400 rounded-full"
      >
        <svg viewBox="0 0 100 100" className="w-full h-full">
          <defs>
            <linearGradient id={`knob-${label}`} x1="0%" y1="0%" x2="100%" y2="100%">
              <stop offset="0%" stopColor={accentPrimary} />
              <stop offset="100%" stopColor={accentSecondary} />
            </linearGradient>
          </defs>
          <circle
            cx="50"
            cy="50"
            r={radius}
            fill="none"
            stroke="currentColor"
            className="text-slate-300/40 dark:text-white/15"
            strokeWidth="7"
            strokeLinecap="round"
            strokeDasharray={`${arcLength} ${circumference}`}
            transform="rotate(135 50 50)"
          />
          <circle
            cx="50"
            cy="50"
            r={radius}
            fill="none"
            stroke={`url(#knob-${label})`}
            strokeWidth="7"
            strokeLinecap="round"
            strokeDasharray={`${activeLength} ${circumference}`}
            transform="rotate(135 50 50)"
          />
          <circle
            cx="50"
            cy="50"
            r="29"
            className="fill-white/80 dark:fill-slate-900/90 stroke-slate-300/60 dark:stroke-white/25"
            strokeWidth="1.5"
          />
          <circle cx={dotX} cy={dotY} r="3.5" fill={accentSecondary} />
        </svg>
        <span className="absolute inset-0 flex items-center justify-center text-xs font-semibold tabular-nums text-slate-900 dark:text-white pointer-events-none">
          {value}%
        </span>
      </div>
      <span className="text-xs font-medium text-slate-600 dark:text-slate-300">{label}</span>
    </div>
  );
}
