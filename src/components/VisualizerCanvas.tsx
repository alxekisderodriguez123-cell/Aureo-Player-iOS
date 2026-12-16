import { useEffect, useRef } from 'react';
import { audioEngine } from '../audioEngine';
import { VisualizerMode } from '../types';

interface VisualizerCanvasProps {
  mode: VisualizerMode;
  isPlaying: boolean;
  enabled?: boolean;
  accentPrimary: string;
  accentSecondary: string;
  height?: number;
}

export function VisualizerCanvas({
  mode,
  isPlaying,
  enabled = true,
  accentPrimary,
  accentSecondary,
  height = 84,
}: VisualizerCanvasProps) {
  const canvasRef = useRef<HTMLCanvasElement | null>(null);

  useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas) return;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;

    const drawFrame = () => {
      const dpr = window.devicePixelRatio || 1;
      const rect = canvas.getBoundingClientRect();
      if (rect.width === 0 || rect.height === 0) return;
      if (canvas.width !== Math.floor(rect.width * dpr) || canvas.height !== Math.floor(rect.height * dpr)) {
        canvas.width = Math.floor(rect.width * dpr);
        canvas.height = Math.floor(rect.height * dpr);
      }

      const w = canvas.width;
      const h = canvas.height;
      ctx.clearRect(0, 0, w, h);

      if (!enabled) {
        ctx.strokeStyle = 'rgba(148,163,184,0.28)';
        ctx.lineWidth = 1.5 * dpr;
        ctx.beginPath();
        ctx.moveTo(0, h / 2);
        ctx.lineTo(w, h / 2);
        ctx.stroke();
        return;
      }

      const { spectrum, waveform } = audioEngine.sampleVisualizer();
      const bassEnergy = (spectrum[0] + spectrum[1] + spectrum[2] + spectrum[3]) / 4;

      if (mode === 'spectrum') {
        const count = spectrum.length;
        const barW = (w / count) * 0.56;
        const gap = (w / count) * 0.44;
        const centerY = h * 0.52;
        const grad = ctx.createLinearGradient(0, 0, w, 0);
        grad.addColorStop(0, accentSecondary);
        grad.addColorStop(0.5, accentPrimary);
        grad.addColorStop(1, '#9C6BFF');
        ctx.fillStyle = grad;

        for (let i = 0; i < count; i++) {
          const val = isPlaying ? Math.max(0.06, spectrum[i]) : 0.05;
          const barH = val * h * 0.82;
          const x = i * (barW + gap) + gap / 2;
          const y = centerY - barH / 2;
          ctx.beginPath();
          ctx.roundRect(x, y, barW, barH, barW / 2);
          ctx.fill();
        }
      } else if (mode === 'bars') {
        const count = 24;
        const barW = (w / count) * 0.64;
        const gap = (w / count) * 0.36;
        const grad = ctx.createLinearGradient(0, h, 0, 0);
        grad.addColorStop(0, accentPrimary);
        grad.addColorStop(1, accentSecondary);

        for (let i = 0; i < count; i++) {
          const idx = Math.floor((i * spectrum.length) / count);
          const val = isPlaying ? Math.max(0.05, spectrum[idx]) : 0.04;
          const barH = val * h * 0.88;
          const x = i * (barW + gap) + gap / 2;
          const topY = h - barH;
          ctx.fillStyle = grad;
          ctx.beginPath();
          ctx.roundRect(x, topY, barW, barH, barW / 2);
          ctx.fill();

          if (isPlaying && val > 0.12) {
            ctx.fillStyle = 'rgba(255,255,255,0.75)';
            ctx.beginPath();
            ctx.roundRect(x, Math.max(0, topY - 4 * dpr), barW, 2 * dpr, dpr);
            ctx.fill();
          }
        }
      } else if (mode === 'waveform') {
        const grad = ctx.createLinearGradient(0, 0, w, 0);
        grad.addColorStop(0, accentSecondary);
        grad.addColorStop(0.5, accentPrimary);
        grad.addColorStop(1, '#9C6BFF');
        ctx.strokeStyle = grad;
        ctx.lineWidth = 2.5 * dpr;
        ctx.lineCap = 'round';
        ctx.beginPath();
        const step = w / (waveform.length - 1);
        for (let i = 0; i < waveform.length; i++) {
          const amp = isPlaying ? waveform[i] : 0;
          const x = i * step;
          const y = h / 2 + amp * h * 0.42;
          if (i === 0) ctx.moveTo(x, y);
          else ctx.lineTo(x, y);
        }
        ctx.stroke();
      } else if (mode === 'circular') {
        const cx = w / 2;
        const cy = h / 2;
        const pulse = isPlaying ? bassEnergy * 5 * dpr : 0;
        const baseR = Math.min(w, h) * 0.25 + pulse;
        ctx.strokeStyle = 'rgba(255,255,255,0.28)';
        ctx.lineWidth = 1.5 * dpr;
        ctx.beginPath();
        ctx.arc(cx, cy, baseR, 0, Math.PI * 2);
        ctx.stroke();

        const count = spectrum.length;
        for (let i = 0; i < count; i++) {
          const angle = (Math.PI * 2 * i) / count - Math.PI / 2;
          const val = isPlaying ? Math.max(0.06, spectrum[i]) : 0.05;
          const len = val * Math.min(w, h) * 0.22;
          ctx.strokeStyle = i % 2 === 0 ? accentSecondary : accentPrimary;
          ctx.lineWidth = 3 * dpr;
          ctx.lineCap = 'round';
          ctx.beginPath();
          ctx.moveTo(cx + baseR * Math.cos(angle), cy + baseR * Math.sin(angle));
          ctx.lineTo(cx + (baseR + len) * Math.cos(angle), cy + (baseR + len) * Math.sin(angle));
          ctx.stroke();
        }
      } else if (mode === 'animated_waves') {
        const midY = h * 0.54;
        const points = 40;
        const stepX = w / (points - 1);
        const layers: Array<[number, string, number]> = [
          [0, accentSecondary, 2.6 * dpr],
          [10, accentPrimary, 2.0 * dpr],
          [20, '#9C6BFF', 1.5 * dpr],
        ];
        layers.forEach(([bandOffset, color, lineW], layerIdx) => {
          ctx.save();
          ctx.globalAlpha = 0.9 - layerIdx * 0.16;
          ctx.strokeStyle = color;
          ctx.lineWidth = lineW;
          ctx.lineCap = 'round';
          ctx.beginPath();
          for (let i = 0; i < points; i++) {
            const t = i / (points - 1);
            const bandIdx = (Math.floor((i * (spectrum.length - 1)) / points) + bandOffset) % spectrum.length;
            const bandAmp = isPlaying ? spectrum[bandIdx] : 0.02;
            const waveSample = isPlaying
              ? waveform[Math.min(waveform.length - 1, Math.floor((i * waveform.length) / points))]
              : 0;
            const envelope = Math.sin(t * Math.PI);
            const displacement = (bandAmp * 0.72 + waveSample * 0.34) * h * 0.44 * envelope;
            const y = midY + Math.sin(t * Math.PI * (3 + bandOffset * 0.1)) * displacement;
            const x = i * stepX;
            if (i === 0) ctx.moveTo(x, y);
            else ctx.lineTo(x, y);
          }
          ctx.stroke();
          ctx.restore();
        });
      }
    };

    if (!enabled || !isPlaying) {
      drawFrame();
      return;
    }

    let rafId = 0;
    const loop = () => {
      drawFrame();
      rafId = requestAnimationFrame(loop);
    };
    rafId = requestAnimationFrame(loop);
    return () => cancelAnimationFrame(rafId);
  }, [mode, isPlaying, enabled, accentPrimary, accentSecondary]);

  return (
    <canvas
      ref={canvasRef}
      style={{ height: `${height}px` }}
      className="w-full block"
    />
  );
}
