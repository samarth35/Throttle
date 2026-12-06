import { useEffect, useRef, useState } from 'react';
import { Button, Switch } from 'glisse';
import { Zap } from 'lucide-react';
import type { AbuDhabiDossier, ConstructorStanding, DriverStanding, LiveSnapshot } from '../types/f1';
import { DriverAvatar, TeamLogo } from './F1Media';

interface AbuDhabiPrepViewProps {
  snapshot: LiveSnapshot | null;
  onLaunchPitWall: () => void;
  onToggleRecording: (enabled: boolean) => void;
}

function useCountdown(targetIso?: string) {
  const [now, setNow] = useState(() => Date.now());
  useEffect(() => {
    const id = window.setInterval(() => setNow(Date.now()), 1000);
    return () => window.clearInterval(id);
  }, []);

  if (!targetIso) return { days: '00', hours: '00', mins: '00', secs: '00', live: false };
  const diff = new Date(targetIso).getTime() - now;
  if (Number.isNaN(diff) || diff <= 0) {
    return { days: '00', hours: '00', mins: '00', secs: '00', live: true };
  }
  const d = Math.floor(diff / 86400000);
  const h = Math.floor((diff % 86400000) / 3600000);
  const m = Math.floor((diff % 3600000) / 60000);
  const s = Math.floor((diff % 60000) / 1000);
  const pad = (n: number) => String(n).padStart(2, '0');
  return { days: pad(d), hours: pad(h), mins: pad(m), secs: pad(s), live: false };
}

function YasMarinaArtCanvas({ points }: { points: [number, number][] }) {
  const canvasRef = useRef<HTMLCanvasElement | null>(null);

  useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas || points.length < 4) return;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;

    let rafId = 0;
    const start = performance.now();

    const draw = (now: number) => {
      const rect = canvas.getBoundingClientRect();
      const dpr = window.devicePixelRatio || 1;
      const w = Math.max(280, Math.floor(rect.width));
      const h = Math.max(240, Math.floor(rect.height));
      if (canvas.width !== w * dpr || canvas.height !== h * dpr) {
        canvas.width = w * dpr;
        canvas.height = h * dpr;
      }
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
      ctx.clearRect(0, 0, w, h);

      let minX = Infinity, maxX = -Infinity, minY = Infinity, maxY = -Infinity;
      for (const [x, y] of points) {
        if (x < minX) minX = x;
        if (x > maxX) maxX = x;
        if (y < minY) minY = y;
        if (y > maxY) maxY = y;
      }
      const pad = 28;
      const scale = Math.min((w - pad * 2) / Math.max(maxX - minX, 1e-6), (h - pad * 2) / Math.max(maxY - minY, 1e-6));
      const ox = pad + ((w - pad * 2) - (maxX - minX) * scale) / 2;
      const oy = pad + ((h - pad * 2) - (maxY - minY) * scale) / 2;
      const toPx = ([px, py]: [number, number]): [number, number] => [
        ox + (px - minX) * scale,
        oy + (py - minY) * scale,
      ];

      ctx.save();
      ctx.lineCap = 'round';
      ctx.lineJoin = 'round';

      const drawSegment = (fromIdx: number, toIdx: number, stroke: string, width: number, glow?: string) => {
        ctx.beginPath();
        for (let i = fromIdx; i <= toIdx && i < points.length; i++) {
          const [sx, sy] = toPx(points[i]);
          if (i === fromIdx) ctx.moveTo(sx, sy);
          else ctx.lineTo(sx, sy);
        }
        ctx.shadowColor = glow || stroke;
        ctx.shadowBlur = glow ? 16 : 0;
        ctx.strokeStyle = stroke;
        ctx.lineWidth = width;
        ctx.stroke();
      };

      const n = points.length;
      const s1End = Math.floor(n * 0.33);
      const s2End = Math.floor(n * 0.67);

      drawSegment(0, n - 1, 'rgba(255,255,255,0.08)', 11);
      drawSegment(0, s1End, '#22D3EE', 3.2, 'rgba(34,211,238,0.55)');
      drawSegment(s1End, s2End, '#EC4899', 3.2, 'rgba(236,72,153,0.55)');
      drawSegment(s2End, n - 1, '#F59E0B', 3.2, 'rgba(245,158,11,0.55)');

      const progress = (Math.max(0, now - start) / 7200) % 1;
      const idxFloat = progress * (n - 1);
      const idx = Math.max(0, Math.min(n - 1, Math.floor(idxFloat)));
      const nextIdx = (idx + 1) % n;
      const t = Math.max(0, idxFloat - idx);
      const [x1, y1] = toPx(points[idx]);
      const [x2, y2] = toPx(points[nextIdx]);
      const cx = x1 + (x2 - x1) * t;
      const cy = y1 + (y2 - y1) * t;

      ctx.shadowBlur = 20;
      ctx.shadowColor = '#FFFFFF';
      ctx.fillStyle = '#FFFFFF';
      ctx.beginPath();
      ctx.arc(cx, cy, 4.5, 0, Math.PI * 2);
      ctx.fill();

      const [sfx, sfy] = toPx(points[0]);
      ctx.shadowBlur = 12;
      ctx.shadowColor = '#E10600';
      ctx.fillStyle = '#E10600';
      ctx.beginPath();
      ctx.arc(sfx, sfy, 5, 0, Math.PI * 2);
      ctx.fill();
      ctx.strokeStyle = '#FFFFFF';
      ctx.lineWidth = 1.5;
      ctx.stroke();

      ctx.restore();
      rafId = requestAnimationFrame(draw);
    };

    rafId = requestAnimationFrame(draw);
    return () => cancelAnimationFrame(rafId);
  }, [points]);

  return <canvas ref={canvasRef} className="h-[290px] sm:h-[330px] w-full" />;
}

export function AbuDhabiPrepView({
  snapshot,
  onLaunchPitWall,
  onToggleRecording,
}: AbuDhabiPrepViewProps) {
  const [dossier, setDossier] = useState<AbuDhabiDossier | null>(null);
  const [topDrivers, setTopDrivers] = useState<DriverStanding[]>([]);
  const [topTeams, setTopTeams] = useState<ConstructorStanding[]>([]);

  useEffect(() => {
    fetch('/api/v1/weekend/abu-dhabi')
      .then((r) => (r.ok ? r.json() : null))
      .then((d: AbuDhabiDossier | null) => d && setDossier(d))
      .catch(() => {});

    fetch('/api/v1/standings?year=2026')
      .then((r) => (r.ok ? r.json() : null))
      .then((d) => {
        if (d?.drivers) setTopDrivers(d.drivers.slice(0, 5));
        if (d?.constructors) setTopTeams(d.constructors.slice(0, 4));
      })
      .catch(() => {});
  }, []);

  const cd = useCountdown(dossier?.next_session?.utc);

  return (
    <div className="space-y-6 pb-10">
      {/* Cohesive Liquid Glass Opening Screen */}
      <section className="liquid-surface relative overflow-hidden rounded-3xl p-6 sm:p-10">
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 items-center">
          <div className="lg:col-span-7 space-y-6">
            <div>
              <h1 className="font-hero text-4xl sm:text-6xl font-extrabold tracking-tight leading-[0.98] text-white">
                Abu Dhabi Grand Prix
              </h1>
              <p className="mt-3 max-w-xl text-base text-white/75 leading-relaxed">
                Yas Marina Circuit, December 4 to 6, 2026. Season finale under floodlights with live SignalR telemetry and twilight track tracking.
              </p>
            </div>

            {/* Countdown */}
            <div className="space-y-2.5">
              <div className="text-sm font-medium text-white/65">
                {cd.live
                  ? `Active window: ${dossier?.next_session?.name}`
                  : `Next session: ${dossier?.next_session?.name || 'Free Practice 1'}`}
              </div>
              <div className="inline-flex flex-wrap items-center gap-3">
                {[
                  { label: 'Days', value: cd.days },
                  { label: 'Hours', value: cd.hours },
                  { label: 'Minutes', value: cd.mins },
                  { label: 'Seconds', value: cd.secs },
                ].map((unit) => (
                  <div
                    key={unit.label}
                    className="flex min-w-[74px] flex-col items-center rounded-2xl border border-white/10 bg-white/[0.04] px-4 py-3"
                  >
                    <span className="font-mono-num text-3xl font-bold text-white leading-none">
                      {unit.value}
                    </span>
                    <span className="mt-1.5 text-[13px] font-medium text-white/55">
                      {unit.label}
                    </span>
                  </div>
                ))}
              </div>
            </div>

            {/* Single Primary CTA */}
            <div className="flex flex-wrap items-center gap-5 pt-1">
              <Button
                variant="filled"
                size="lg"
                icon={<Zap className="h-4 w-4" />}
                onClick={onLaunchPitWall}
              >
                Open live pit wall
              </Button>
              <span className="text-sm text-white/60 font-mono-num">
                {dossier?.dossier?.length_km ?? 5.281} km • {dossier?.dossier?.laps ?? 58} laps • {(dossier?.dossier?.compounds || ['C3', 'C4', 'C5']).join('/')}
              </span>
            </div>
          </div>

          {/* Yas Marina Circuit Canvas (separated by whitespace & hairline, zero nested card box) */}
          <div className="lg:col-span-5 lg:border-l lg:border-white/10 lg:pl-8">
            <div className="flex items-center justify-between mb-2">
              <h2 className="font-display text-base font-semibold text-white">
                {dossier?.circuit_name || 'Yas Marina Circuit'}
              </h2>
              <div className="flex items-center gap-3 text-[13px] font-mono-num">
                <span className="text-cyan-300">S1</span>
                <span className="text-pink-400">S2</span>
                <span className="text-amber-300">S3</span>
              </div>
            </div>

            <YasMarinaArtCanvas points={dossier?.points || snapshot?.track_points || []} />

            <div className="grid grid-cols-3 gap-4 pt-3 border-t border-white/10 text-sm">
              <div>
                <div className="text-white/50">Pit loss</div>
                <div className="font-mono-num font-semibold text-amber-300">
                  {dossier?.dossier?.pit_loss_sec ?? 21.5}s
                </div>
              </div>
              <div>
                <div className="text-white/50">DRS zones</div>
                <div className="font-mono-num font-semibold text-white">
                  {dossier?.dossier?.drs_zones ?? 2}
                </div>
              </div>
              <div>
                <div className="text-white/50">Lap record</div>
                <div className="font-mono-num font-semibold text-white">
                  1:25.637
                </div>
              </div>
            </div>
          </div>
        </div>
      </section>

      {/* Weekend Runsheet + Readiness */}
      <section className="grid grid-cols-1 lg:grid-cols-12 gap-5">
        <div className="lg:col-span-8 liquid-surface rounded-3xl p-6 space-y-4">
          <h2 className="font-display text-lg font-bold text-white">Weekend schedule</h2>

          <div className="divide-y divide-white/10">
            {(dossier?.sessions || []).map((s) => {
              const isNext = dossier?.next_session?.code === s.code;
              return (
                <div
                  key={s.code}
                  className={`flex flex-wrap items-center justify-between gap-3 py-3.5 px-2 rounded-xl ${
                    isNext ? 'bg-white/[0.06]' : ''
                  }`}
                >
                  <div className="flex items-center gap-3">
                    <span className="font-mono-num text-sm font-bold text-white w-12">{s.code}</span>
                    <div>
                      <div className="text-sm font-semibold text-white">{s.name}</div>
                      <div className="text-xs text-white/55">
                        {s.twilight ? 'Twilight floodlight conditions' : 'Daylight track session'}
                      </div>
                    </div>
                  </div>

                  <div className="text-right font-mono-num text-sm">
                    <div className="font-semibold text-white">{s.ist_label}</div>
                    <div className="text-xs text-white/50">{s.gst_label}</div>
                  </div>
                </div>
              );
            })}
          </div>
        </div>

        <div className="lg:col-span-4 liquid-surface rounded-3xl p-6 flex flex-col justify-between space-y-5">
          <div className="space-y-4">
            <h2 className="font-display text-lg font-bold text-white">Pit-wall readiness</h2>
            <p className="text-sm text-white/70 leading-relaxed">
              {dossier?.dossier?.twilight_note ||
                'Track surface temperatures drop across the sunset transition into night.'}
            </p>

            <div className="divide-y divide-white/10 text-sm">
              <div className="flex items-center justify-between py-3">
                <span className="text-white/75">SignalR live feed</span>
                <span className="font-mono-num font-semibold text-emerald-300">
                  {dossier?.readiness?.signalr_ready ? 'Armed' : 'Standby'}
                </span>
              </div>

              <div className="flex items-center justify-between py-3">
                <span className="text-white/75">Archive to SQLite</span>
                <Switch
                  aria-label="Arm SQLite archive"
                  checked={Boolean(snapshot?.recording)}
                  onCheckedChange={(checked) => onToggleRecording(checked)}
                />
              </div>

              <div className="flex items-center justify-between py-3">
                <span className="text-white/75">Captured sessions</span>
                <span className="font-mono-num font-semibold text-white">
                  {dossier?.readiness?.captured_sessions ?? 0}
                </span>
              </div>
            </div>
          </div>
        </div>
      </section>

      {/* Championship Contenders */}
      {topDrivers.length > 0 && (
        <section className="space-y-4">
          <div className="flex flex-wrap items-center justify-between gap-3 px-1">
            <h2 className="font-display text-lg font-bold text-white">Title contenders</h2>
            <div className="hidden md:flex items-center gap-5 text-sm text-white/75">
              {topTeams.map((t) => (
                <div key={t.name} className="flex items-center gap-2">
                  <TeamLogo src={t.team_logo} teamName={t.name} teamColour={t.team_colour} size="xs" />
                  <span className="font-medium text-white">{t.name}</span>
                  <span className="font-mono-num text-white/55">{t.points}</span>
                </div>
              ))}
            </div>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-5 gap-3.5">
            {topDrivers.map((d) => (
              <div
                key={d.driver_id || d.code}
                className="liquid-card relative overflow-hidden rounded-3xl p-4 flex flex-col justify-between min-h-[195px]"
                style={{
                  boxShadow: `inset 0 1px 0 rgba(255,255,255,0.22), 0 18px 40px -14px ${d.team_colour}44`,
                }}
              >
                <span
                  aria-hidden="true"
                  className="pointer-events-none absolute -right-2 -top-4 font-hero text-7xl font-extrabold opacity-[0.07] text-white"
                >
                  {d.number}
                </span>

                <div className="flex items-center justify-between">
                  <span className="font-mono-num text-sm font-bold text-white">P{d.position}</span>
                  <TeamLogo src={d.team_logo} teamName={d.team_name} teamColour={d.team_colour} size="sm" />
                </div>

                <div className="my-3 flex items-center gap-3">
                  <DriverAvatar
                    src={d.headshot_url}
                    name={d.full_name}
                    tla={d.code}
                    teamColour={d.team_colour}
                    size="lg"
                  />
                  <div className="min-w-0">
                    <div className="font-mono-num text-xs font-bold" style={{ color: d.team_colour }}>
                      {d.code}
                    </div>
                    <div className="font-display text-sm font-bold text-white truncate">{d.full_name}</div>
                    <div className="text-xs text-white/55 truncate">{d.team_name}</div>
                  </div>
                </div>

                <div className="flex items-center justify-between border-t border-white/10 pt-2.5 font-mono-num text-xs">
                  <span className="font-bold text-white">{d.points} pts</span>
                  <span className="text-white/55">{d.wins} wins</span>
                </div>
              </div>
            ))}
          </div>
        </section>
      )}
    </div>
  );
}
