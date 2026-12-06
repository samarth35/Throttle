import { useEffect, useMemo, useRef, useState } from 'react';
import { Button } from 'glisse';
import { Eye, EyeOff, Maximize2 } from 'lucide-react';
import type { CarPosition, CircuitMeta, LiveSnapshot } from '../types/f1';
import { DriverAvatar, TeamLogo } from './F1Media';

interface CircuitMapCanvasProps {
  snapshot: LiveSnapshot | null;
  circuits: Record<string, CircuitMeta>;
  selectedDrivers: string[];
  onSelectDriver: (racingNumber: string) => void;
  lowLagMode?: boolean;
}

interface InterpolatedCar {
  x: number;
  y: number;
  targetX: number;
  targetY: number;
  colour: string;
  tla: string;
  position: number;
  speed: number;
  compound: string;
  status: string;
}

export function CircuitMapCanvas({
  snapshot,
  circuits,
  selectedDrivers,
  onSelectDriver,
  lowLagMode = false,
}: CircuitMapCanvasProps) {
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const carsRef = useRef<Map<string, InterpolatedCar>>(new Map());
  const boundsRef = useRef({ minX: 0, minY: 0, span: 1, padX: 0, padY: 0 });
  const [showLabels, setShowLabels] = useState(true);
  const [hovered, setHovered] = useState<CarPosition | null>(null);

  const trackPoints = useMemo<[number, number][]>(() => {
    if (snapshot?.track_points && snapshot.track_points.length > 5) {
      return snapshot.track_points;
    }
    const cid = snapshot?.circuit_id || 'yas_marina';
    return circuits[cid]?.points || circuits.yas_marina?.points || [];
  }, [snapshot?.track_points, snapshot?.circuit_id, circuits]);

  useEffect(() => {
    const positions = snapshot?.positions || [];
    const map = carsRef.current;
    const seen = new Set<string>();
    for (const car of positions) {
      seen.add(car.racing_number);
      const existing = map.get(car.racing_number);
      const colour = car.team_colour.startsWith('#') ? car.team_colour : `#${car.team_colour}`;
      if (existing) {
        existing.targetX = car.x;
        existing.targetY = car.y;
        existing.colour = colour;
        existing.tla = car.tla;
        existing.position = car.position;
        existing.speed = car.speed;
        existing.compound = car.compound;
        existing.status = car.status;
      } else {
        map.set(car.racing_number, {
          x: car.x,
          y: car.y,
          targetX: car.x,
          targetY: car.y,
          colour,
          tla: car.tla,
          position: car.position,
          speed: car.speed,
          compound: car.compound,
          status: car.status,
        });
      }
    }
    for (const k of map.keys()) {
      if (!seen.has(k)) map.delete(k);
    }
  }, [snapshot?.positions]);

  useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas) return;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;

    let rafId = 0;
    let lastDraw = 0;
    const render = (now = 0) => {
      if (lowLagMode && now - lastDraw < 66) {
        rafId = requestAnimationFrame(render);
        return;
      }
      lastDraw = now;
      const rect = canvas.getBoundingClientRect();
      const dpr = lowLagMode ? 1 : window.devicePixelRatio || 1;
      const w = Math.max(300, Math.floor(rect.width));
      const h = Math.max(260, Math.floor(rect.height));
      if (canvas.width !== w * dpr || canvas.height !== h * dpr) {
        canvas.width = w * dpr;
        canvas.height = h * dpr;
      }
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
      ctx.clearRect(0, 0, w, h);

      const allPts: [number, number][] = [...trackPoints];
      carsRef.current.forEach((c) => allPts.push([c.x, c.y]));
      if (allPts.length > 0) {
        let minX = Infinity;
        let maxX = -Infinity;
        let minY = Infinity;
        let maxY = -Infinity;
        for (const [px, py] of allPts) {
          if (px < minX) minX = px;
          if (px > maxX) maxX = px;
          if (py < minY) minY = py;
          if (py > maxY) maxY = py;
        }
        const spanX = Math.max(maxX - minX, 1e-6);
        const spanY = Math.max(maxY - minY, 1e-6);
        const pad = 34;
        const drawW = Math.max(100, w - pad * 2);
        const drawH = Math.max(100, h - pad * 2);
        const scale = Math.min(drawW / spanX, drawH / spanY);
        const ox = pad + (drawW - spanX * scale) / 2;
        const oy = pad + (drawH - spanY * scale) / 2;
        boundsRef.current = { minX, minY, span: scale, padX: ox, padY: oy };

        const toPx = (x: number, y: number): [number, number] => [
          ox + (x - minX) * scale,
          oy + (y - minY) * scale,
        ];

        if (trackPoints.length > 5) {
          ctx.save();
          ctx.lineCap = 'round';
          ctx.lineJoin = 'round';

          const n = trackPoints.length;
          const s1End = Math.floor(n * 0.33);
          const s2End = Math.floor(n * 0.67);

          const drawSeg = (a: number, b: number, stroke: string, width: number, blur = 0) => {
            ctx.beginPath();
            for (let i = a; i <= b && i < n; i++) {
              const [sx, sy] = toPx(trackPoints[i][0], trackPoints[i][1]);
              if (i === a) ctx.moveTo(sx, sy);
              else ctx.lineTo(sx, sy);
            }
            ctx.shadowColor = stroke;
            ctx.shadowBlur = blur;
            ctx.strokeStyle = stroke;
            ctx.lineWidth = width;
            ctx.stroke();
          };

          // Tarmac road bed
          drawSeg(0, n - 1, 'rgba(255, 255, 255, 0.12)', 9, 0);
          // Sector-coded neon racing line (S1 Cyan, S2 Pink, S3 Amber)
          drawSeg(0, s1End, 'rgba(34, 211, 238, 0.72)', 2.2, 8);
          drawSeg(s1End, s2End, 'rgba(236, 72, 153, 0.72)', 2.2, 8);
          drawSeg(s2End, n - 1, 'rgba(245, 158, 11, 0.72)', 2.2, 8);

          // Start/Finish & Speed Trap markers
          const drawPin = (idx: number, label: string, color: string) => {
            const pt = trackPoints[Math.min(n - 1, Math.max(0, idx))];
            const [px, py] = toPx(pt[0], pt[1]);
            ctx.shadowBlur = 0;
            ctx.fillStyle = color;
            ctx.beginPath();
            ctx.arc(px, py, 4, 0, Math.PI * 2);
            ctx.fill();
            ctx.strokeStyle = '#05070C';
            ctx.lineWidth = 1.2;
            ctx.stroke();
            ctx.font = '700 9px "Geist Mono", monospace';
            ctx.fillStyle = 'rgba(255,255,255,0.85)';
            ctx.fillText(label, px + 6, py + 3);
          };

          drawPin(0, 'S/F', '#E10600');
          drawPin(Math.floor(n * 0.48), 'ST', '#22D3EE');
          ctx.restore();
        }

        const entries = Array.from(carsRef.current.entries()).sort((a, b) => b[1].position - a[1].position);
        for (const [num, car] of entries) {
          const jump = Math.hypot(car.targetX - car.x, car.targetY - car.y);
          if (jump > 0.25) {
            car.x = car.targetX;
            car.y = car.targetY;
          } else {
            car.x += (car.targetX - car.x) * 0.22;
            car.y += (car.targetY - car.y) * 0.22;
          }
          const [cx, cy] = toPx(car.x, car.y);
          const isSelected = selectedDrivers.includes(num);

          if (isSelected) {
            ctx.beginPath();
            ctx.arc(cx, cy, 12, 0, Math.PI * 2);
            ctx.strokeStyle = '#FFFFFF';
            ctx.lineWidth = 2;
            ctx.stroke();
            ctx.fillStyle = 'rgba(255,255,255,0.16)';
            ctx.fill();
          }

          ctx.save();
          ctx.shadowColor = car.colour;
          ctx.shadowBlur = isSelected ? 14 : 6;
          ctx.beginPath();
          ctx.arc(cx, cy, isSelected ? 6.2 : 4.8, 0, Math.PI * 2);
          ctx.fillStyle = car.colour;
          ctx.fill();
          ctx.restore();

          ctx.lineWidth = 1.5;
          ctx.strokeStyle = '#05070C';
          ctx.stroke();

          if (showLabels || isSelected || car.position <= 3) {
            ctx.font = `${isSelected ? '700' : '600'} 10px "Geist Mono", monospace`;
            const label = car.tla;
            const tw = ctx.measureText(label).width;
            const lx = cx + 8;
            const ly = cy - 6;
            ctx.fillStyle = isSelected ? 'rgba(225, 6, 0, 0.92)' : 'rgba(10, 14, 24, 0.78)';
            ctx.fillRect(lx - 3, ly - 8, tw + 6, 12);
            ctx.fillStyle = '#FFFFFF';
            ctx.fillText(label, lx, ly + 1);
          }
        }
      } else {
        ctx.fillStyle = 'rgba(255,255,255,0.45)';
        ctx.font = '13px Geist, sans-serif';
        ctx.textAlign = 'center';
        ctx.fillText('Waiting for circuit geometry or Position.z coordinates...', w / 2, h / 2);
      }

      rafId = requestAnimationFrame(render);
    };

    rafId = requestAnimationFrame(render);
    return () => cancelAnimationFrame(rafId);
  }, [trackPoints, selectedDrivers, showLabels, lowLagMode]);

  const findNearestCar = (clientX: number, clientY: number): CarPosition | null => {
    const canvas = canvasRef.current;
    if (!canvas || !snapshot?.positions?.length) return null;
    const rect = canvas.getBoundingClientRect();
    const mx = clientX - rect.left;
    const my = clientY - rect.top;
    const { minX, minY, span, padX, padY } = boundsRef.current;

    let best: CarPosition | null = null;
    let bestDist = 18;
    for (const pos of snapshot.positions) {
      const c = carsRef.current.get(pos.racing_number);
      const px = padX + ((c ? c.x : pos.x) - minX) * span;
      const py = padY + ((c ? c.y : pos.y) - minY) * span;
      const d = Math.hypot(mx - px, my - py);
      if (d < bestDist) {
        bestDist = d;
        best = pos;
      }
    }
    return best;
  };

  return (
    <div className="liquid-surface relative flex flex-col rounded-3xl overflow-hidden">
      <div className="flex items-center justify-between border-b border-white/10 px-5 py-3">
        <div>
          <h2 className="font-display text-sm font-bold text-white">
            {snapshot?.session?.circuit || snapshot?.session?.meeting_name || 'Yas Marina Circuit'}
          </h2>
          <div className="flex items-center gap-2 text-xs text-white/60">
            <span className="text-cyan-300">S1</span>
            <span className="text-pink-400">S2</span>
            <span className="text-amber-300">S3</span>
            <span>•</span>
            <span>Speed trap (ST)</span>
          </div>
        </div>

        <div className="flex items-center gap-2">
          <span
            className={`hidden sm:inline-flex items-center rounded-full border px-2 py-0.5 text-[11px] font-medium ${
              snapshot?.positions_estimated
                ? 'border-amber-400/35 bg-amber-500/15 text-amber-200'
                : snapshot?.source === 'simulator'
                  ? 'border-sky-400/35 bg-sky-500/15 text-sky-200'
                  : 'border-emerald-400/35 bg-emerald-500/15 text-emerald-200'
            }`}
          >
            {snapshot?.positions_estimated
              ? 'Live track sync'
              : snapshot?.source === 'simulator'
                ? 'Simulator'
                : 'Live GPS'}
          </span>
          <Button
            size="sm"
            variant="glass"
            icon={showLabels ? <Eye className="h-3.5 w-3.5" /> : <EyeOff className="h-3.5 w-3.5" />}
            onClick={() => setShowLabels((v) => !v)}
          >
            Tags
          </Button>
          <span className="inline-flex items-center gap-1 text-xs font-mono-num text-white/70">
            <Maximize2 className="h-3.5 w-3.5" />
            {snapshot?.positions?.length || 0}
          </span>
        </div>
      </div>

      <div className="relative h-[340px] w-full">
        <canvas
          ref={canvasRef}
          className="h-full w-full cursor-crosshair"
          onMouseMove={(e) => setHovered(findNearestCar(e.clientX, e.clientY))}
          onMouseLeave={() => setHovered(null)}
          onClick={(e) => {
            const car = findNearestCar(e.clientX, e.clientY);
            if (car) onSelectDriver(car.racing_number);
          }}
        />

        {hovered && (
          <div className="liquid-surface pointer-events-none absolute left-3 bottom-3 flex items-center gap-3 rounded-2xl px-3.5 py-2.5 text-xs">
            <DriverAvatar
              src={hovered.headshot_url}
              name={hovered.tla}
              tla={hovered.tla}
              teamColour={hovered.team_colour}
              size="sm"
            />
            <div>
              <div className="flex items-center gap-2 font-bold text-white">
                <span>P{hovered.position}</span>
                <span className="font-mono-num">{hovered.tla}</span>
                <TeamLogo src={hovered.team_logo} teamColour={hovered.team_colour} size="xs" />
              </div>
              <div className="mt-0.5 flex items-center gap-2.5 font-mono-num text-[11px] text-white/70">
                <span>{hovered.speed} km/h</span>
                <span>{hovered.compound}</span>
                <span>{hovered.status}</span>
              </div>
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
