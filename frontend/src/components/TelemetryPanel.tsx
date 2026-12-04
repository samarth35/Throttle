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

  ctx.fillStyle = 'rgba(255, 255, 255, 0.58)';
  ctx.font = '600 10px "Geist Mono", monospace';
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

function drawPedalTrace(
  ctx: CanvasRenderingContext2D,
  w: number,
  h: number,
  seriesList: { samples: TelemetrySample[]; colour: string; dashed: boolean }[],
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

  ctx.font = '600 10px "Geist Mono", monospace';
  ctx.fillStyle = 'rgba(16, 185, 129, 0.85)';
  ctx.fillText('THROTTLE', 10, 14);
  ctx.fillStyle = 'rgba(255, 59, 48, 0.85)';
  ctx.fillText('BRAKE (%)', 76, 14);

  seriesList.forEach(({ samples, colour, dashed }) => {
    if (samples.length < 2) return;
    const len = samples.length;

    // Throttle curve
    ctx.save();
    ctx.shadowColor = colour;
    ctx.shadowBlur = 6;
    ctx.strokeStyle = colour;
    ctx.lineWidth = 2;
    if (dashed) ctx.setLineDash([5, 4]);
    ctx.beginPath();
    samples.forEach((pt, idx) => {
      const x = (idx / Math.max(1, len - 1)) * (w - 16) + 8;
      const val = Math.max(0, Math.min(100, pt.throttle));
      const y = h - 8 - (val / 100) * (h - 24);
      if (idx === 0) ctx.moveTo(x, y);
      else ctx.lineTo(x, y);
    });
    ctx.stroke();
    ctx.restore();

    // Brake overlay curve
    ctx.save();
    ctx.strokeStyle = 'rgba(255, 59, 48, 0.85)';
    ctx.lineWidth = 1.6;
    if (dashed) ctx.setLineDash([3, 3]);
    ctx.beginPath();
    samples.forEach((pt, idx) => {
      const x = (idx / Math.max(1, len - 1)) * (w - 16) + 8;
      const val = Math.max(0, Math.min(100, pt.brake));
      const y = h - 8 - (val / 100) * (h - 24);
      if (idx === 0) ctx.moveTo(x, y);
      else ctx.lineTo(x, y);
    });
    ctx.stroke();
    ctx.restore();
  });
}

function parseSectorNum(val?: string): number | null {
  if (!val || val === '--') return null;
  const n = Number(val);
  return Number.isFinite(n) && n > 0 ? n : null;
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
      mode: 'speed' | 'pedal',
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
      if (mode === 'speed') {
        drawTrace(ctx, w, h, series, (s) => s.speed, 355, 'SPEED', 'km/h');
      } else {
        drawPedalTrace(ctx, w, h, series);
      }
    };

    drawPair(speedCanvasRef.current, 'speed');
    drawPair(pedalCanvasRef.current, 'pedal');
  }, [snapshot?.telemetry, snapshot?.leaderboard, activeNums]);

  const d1 = activeNums[0] ? byNum.get(activeNums[0]) : undefined;
  const d2 = activeNums[1] ? byNum.get(activeNums[1]) : undefined;
  const peak1 = Number(d1?.best_speeds?.ST || d1?.speed_trap || 0);
  const peak2 = Number(d2?.best_speeds?.ST || d2?.speed_trap || 0);
  const speedDelta = peak1 > 0 && peak2 > 0 ? peak1 - peak2 : null;

  return (
    <div className="liquid-surface flex flex-col rounded-3xl overflow-hidden">
      <div className="flex flex-wrap items-center justify-between gap-2 border-b border-white/10 px-5 py-3">
        <div className="flex items-center gap-2">
          <Gauge className="h-4 w-4 text-[#E10600]" />
          <h2 className="font-display text-sm font-bold text-white">Live telemetry trace</h2>
          {snapshot?.telemetry_estimated && (
            <span className="rounded-full border border-amber-400/35 bg-amber-500/15 px-2 py-0.5 text-[10px] font-medium text-amber-200">
              Curvature sync
            </span>
          )}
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

      {/* Head-to-Head Delta Bar (when comparing 2 drivers) */}
      {d1 && d2 && (
        <div className="flex flex-wrap items-center justify-between gap-2 border-b border-white/10 bg-white/[0.02] px-4 py-2 text-[11px] font-mono-num">
          <div className="flex items-center gap-2">
            <span className="text-white/50">H2H</span>
            <span className="font-bold text-white">{d1.tla} vs {d2.tla}</span>
            {speedDelta !== null && (
              <span className={speedDelta >= 0 ? 'text-emerald-300' : 'text-amber-300'}>
                Peak {speedDelta >= 0 ? `+${speedDelta}` : speedDelta} km/h
              </span>
            )}
          </div>
          <div className="flex items-center gap-3">
            {[0, 1, 2].map((idx) => {
              const s1 = parseSectorNum(d1.best_sectors?.[idx] || d1.sectors?.[idx]?.value);
              const s2 = parseSectorNum(d2.best_sectors?.[idx] || d2.sectors?.[idx]?.value);
              if (s1 === null || s2 === null) return null;
              const diff = s1 - s2;
              return (
                <span key={idx} className={diff <= 0 ? 'text-emerald-300' : 'text-red-300'}>
                  S{idx + 1} {diff <= 0 ? diff.toFixed(3) : `+${diff.toFixed(3)}`}s
                </span>
              );
            })}
            <span className="text-white/55">
              {d1.compound[0] || '-'}·{d1.tyre_age}L / {d2.compound[0] || '-'}·{d2.tyre_age}L
            </span>
          </div>
        </div>
      )}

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
