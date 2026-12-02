import { useEffect, useRef } from 'react';
import { Gauge } from 'lucide-react';
import type { LeaderboardEntry, LiveSnapshot, TelemetrySample } from '../types/f1';
import { DriverAvatar, TeamLogo } from './F1Media';

interface TelemetryPanelProps {
  snapshot: LiveSnapshot | null;
  selectedDrivers: string[];
  onClearDriver: (racingNumber: string) => void;
}

function drawTrace(
  ctx: CanvasRenderingContext2D,
  w: number,
  h: number,
  seriesList: { samples: TelemetrySample[]; colour: string; dashed: boolean }[],
  accessor: (s: TelemetrySample) => number,
  maxVal: number,
  label: string,
  unit: string,
) {
  ctx.clearRect(0, 0, w, h);

  ctx.strokeStyle = 'rgba(255, 255, 255, 0.06)';
  ctx.lineWidth = 1;
  [0.25, 0.5, 0.75].forEach((f) => {
    const y = h * f;
    ctx.beginPath();
    ctx.moveTo(0, y);
    ctx.lineTo(w, y);
    ctx.stroke();
  });

  ctx.fillStyle = 'rgba(255, 255, 255, 0.55)';
  ctx.font = '600 10px "JetBrains Mono", monospace';
  ctx.fillText(`${label} (${unit})`, 10, 14);

  seriesList.forEach(({ samples, colour, dashed }) => {
    if (samples.length < 2) return;
    ctx.save();
    ctx.shadowColor = colour;
    ctx.shadowBlur = 8;
    ctx.strokeStyle = colour;
    ctx.lineWidth = 2.2;
    if (dashed) ctx.setLineDash([5, 4]);
    ctx.beginPath();
    const len = samples.length;
    samples.forEach((pt, idx) => {
      const x = (idx / Math.max(1, len - 1)) * (w - 16) + 8;
      const val = Math.max(0, Math.min(maxVal, accessor(pt)));
      const y = h - 8 - (val / maxVal) * (h - 24);
      if (idx === 0) ctx.moveTo(x, y);
      else ctx.lineTo(x, y);
    });
    ctx.stroke();
    ctx.restore();
  });
}

export function TelemetryPanel({ snapshot, selectedDrivers, onClearDriver }: TelemetryPanelProps) {
  const speedCanvasRef = useRef<HTMLCanvasElement | null>(null);
  const pedalCanvasRef = useRef<HTMLCanvasElement | null>(null);

  const byNum = new Map<string, LeaderboardEntry>();
  (snapshot?.leaderboard || []).forEach((d) => byNum.set(d.racing_number, d));

  const activeNums = (selectedDrivers.length ? selectedDrivers : snapshot?.selected_drivers || []).slice(0, 2);

  useEffect(() => {
    const telemetry = snapshot?.telemetry || {};
    const series = activeNums
      .map((num, idx) => {
        const entry = byNum.get(num);
        const samples = telemetry[num] || [];
        const rawCol = entry?.team_colour || (idx === 0 ? '27F4D2' : 'E8002D');
        const colour = rawCol.startsWith('#') ? rawCol : `#${rawCol}`;
        return { num, entry, samples, colour, dashed: idx === 1 };
      })
      .filter((s) => s.samples.length > 0);

    const drawPair = (
      canvas: HTMLCanvasElement | null,
      accessor: (s: TelemetrySample) => number,
      maxVal: number,
      label: string,
      unit: string,
    ) => {
      if (!canvas) return;
      const rect = canvas.getBoundingClientRect();
      const dpr = window.devicePixelRatio || 1;
      const w = Math.max(240, Math.floor(rect.width));
      const h = Math.max(96, Math.floor(rect.height));
      if (canvas.width !== w * dpr || canvas.height !== h * dpr) {
        canvas.width = w * dpr;
        canvas.height = h * dpr;
      }
      const ctx = canvas.getContext('2d');
      if (!ctx) return;
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
      drawTrace(ctx, w, h, series, accessor, maxVal, label, unit);
    };

    drawPair(speedCanvasRef.current, (s) => s.speed, 355, 'SPEED', 'km/h');
    drawPair(pedalCanvasRef.current, (s) => s.throttle, 100, 'THROTTLE', '%');
  }, [snapshot?.telemetry, snapshot?.leaderboard, activeNums]);

  return (
    <div className="liquid-surface flex flex-col rounded-3xl overflow-hidden">
      <div className="flex flex-wrap items-center justify-between gap-2 border-b border-white/10 px-5 py-3">
        <div className="flex items-center gap-2">
          <Gauge className="h-4 w-4 text-[#E10600]" />
          <h2 className="font-display text-sm font-bold text-white">Live telemetry trace</h2>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          {activeNums.map((num, idx) => {
            const drv = byNum.get(num);
            const rawCol = drv?.team_colour || 'E8002D';
            const colour = rawCol.startsWith('#') ? rawCol : `#${rawCol}`;
            return (
              <button
                key={num}
                type="button"
                onClick={() => onClearDriver(num)}
                className="rim-chip flex items-center gap-1.5 rounded-full px-2.5 py-0.5 text-xs font-semibold text-white hover:border-red-400/60"
              >
                <span className="h-2 w-2 rounded-full" style={{ backgroundColor: colour }} />
                <span>{drv?.tla || `#${num}`}</span>
                {idx === 1 && <span className="text-white/50">dashed</span>}
                <span className="text-white/50">×</span>
              </button>
            );
          })}
        </div>
      </div>

      {/* Selected Driver HUD Strip */}
      <div className="grid grid-cols-1 sm:grid-cols-2 divide-y sm:divide-y-0 sm:divide-x divide-white/10 border-b border-white/10">
        {activeNums.map((num) => {
          const drv = byNum.get(num);
          const samples = snapshot?.telemetry?.[num] || [];
          const latest = samples[samples.length - 1];
          const rawCol = drv?.team_colour || 'E8002D';
          const colour = rawCol.startsWith('#') ? rawCol : `#${rawCol}`;
          const drsOpen = (latest?.drs || 0) >= 10;

          return (
            <div key={num} className="p-3.5 space-y-2.5">
              <div className="flex items-center justify-between gap-2">
                <div className="flex items-center gap-2.5 min-w-0">
                  <DriverAvatar
                    src={drv?.headshot_url}
                    name={drv?.full_name}
                    tla={drv?.tla}
                    teamColour={colour}
                    size="sm"
                  />
                  <div className="min-w-0">
                    <div className="flex items-center gap-1.5">
                      <span className="font-display text-xs font-bold text-white">{drv?.tla || `#${num}`}</span>
                      <TeamLogo src={drv?.team_logo} teamName={drv?.team_name} teamColour={colour} size="xs" />
                    </div>
                    <div className="text-xs text-white/55 truncate">{drv?.team_name}</div>
                  </div>
                </div>
                <span
                  className={`rounded-full px-2 py-0.5 text-xs font-semibold ${
                    drsOpen
                      ? 'bg-emerald-500/20 text-emerald-300 border border-emerald-400/40'
                      : 'bg-white/10 text-white/50'
                  }`}
                >
                  DRS {drsOpen ? 'open' : 'off'}
                </span>
              </div>

              <div className="grid grid-cols-4 gap-2 text-center pt-1">
                <div>
                  <div className="text-xs text-white/50">Speed</div>
                  <div className="font-mono-num text-sm font-bold text-white">{latest?.speed ?? '--'}</div>
                </div>
                <div>
                  <div className="text-xs text-white/50">Gear</div>
                  <div className="font-mono-num text-sm font-bold text-white">{latest?.gear ?? '-'}</div>
                </div>
                <div>
                  <div className="text-xs text-white/50">Pedals</div>
                  <div className="font-mono-num text-xs font-semibold">
                    <span className="text-emerald-300">{latest?.throttle ?? 0}%</span>
                    <span className="text-white/30"> / </span>
                    <span className="text-red-400">{latest?.brake ?? 0}%</span>
                  </div>
                </div>
                <div>
                  <div className="text-xs text-white/50">RPM</div>
                  <div className="font-mono-num text-xs font-semibold text-white/80">{latest?.rpm ?? '--'}</div>
                </div>
              </div>
            </div>
          );
        })}
      </div>

      {/* Synchronized neon glass traces */}
      <div className="grid grid-cols-1 gap-2.5 p-3.5">
        <div className="h-[115px] w-full rounded-2xl border border-white/10 bg-black/30">
          <canvas ref={speedCanvasRef} className="h-full w-full" />
        </div>
        <div className="h-[95px] w-full rounded-2xl border border-white/10 bg-black/30">
          <canvas ref={pedalCanvasRef} className="h-full w-full" />
        </div>
      </div>
    </div>
  );
}
