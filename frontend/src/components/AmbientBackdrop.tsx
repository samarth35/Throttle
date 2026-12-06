import { useEffect, useRef } from 'react';
import type { BackdropTheme, CustomBgFit } from '../hooks/useAppearanceSettings';
import type { CustomBgKind } from '../utils/customBackgroundStore';

interface AmbientBackdropProps {
  theme: BackdropTheme;
  intensity: number;
  motion: boolean;
  trackPoints?: [number, number][];
  lowLagMode?: boolean;
  customBgUrl?: string | null;
  customBgKind?: CustomBgKind | null;
  customBgFit?: CustomBgFit;
  customBgDim?: number;
  customBgBlur?: number;
  customBgPlaybackRate?: number;
}

const STATIC_LOW_LAG_GRADIENTS: Record<Exclude<BackdropTheme, 'custom'>, string> = {
  f1_velocity: 'radial-gradient(circle at 20% 20%, #17080d 0%, #070910 55%, #030407 100%)',
  manga_morning: 'linear-gradient(135deg, #d7ecff 0%, #f5efe2 55%, #cde7ff 100%)',
  washi_papercraft: 'linear-gradient(145deg, #2d141c 0%, #1b1726 52%, #0e0d16 100%)',
  monza_crimson: 'radial-gradient(circle at 30% 15%, #2a070d 0%, #10060a 55%, #050508 100%)',
};

const MONZA_PALETTE = {
  base: ['#0B0406', '#1A060B', '#060508'] as [string, string, string],
  ribbons: ['#E10600', '#FF3B30', '#F59E0B', '#FB7185', '#F97316'],
  bokeh: ['rgba(225,6,0,0.26)', 'rgba(245,158,11,0.20)', 'rgba(251,113,133,0.18)'],
};

function createScreentonePattern(ctx: CanvasRenderingContext2D): CanvasPattern | null {
  const tile = document.createElement('canvas');
  tile.width = 10;
  tile.height = 10;
  const tctx = tile.getContext('2d');
  if (!tctx) return null;
  tctx.fillStyle = 'rgba(20, 35, 65, 0.08)';
  tctx.beginPath();
  tctx.arc(2.5, 2.5, 1.0, 0, Math.PI * 2);
  tctx.arc(7.5, 7.5, 1.0, 0, Math.PI * 2);
  tctx.fill();
  return ctx.createPattern(tile, 'repeat');
}

function createWashiPattern(ctx: CanvasRenderingContext2D): CanvasPattern | null {
  const tile = document.createElement('canvas');
  tile.width = 128;
  tile.height = 128;
  const tctx = tile.getContext('2d');
  if (!tctx) return null;

  let seed = 1337;
  const rand = () => {
    seed = (seed * 16807) % 2147483647;
    return (seed - 1) / 2147483646;
  };

  for (let i = 0; i < 240; i++) {
    const x = rand() * 128;
    const y = rand() * 128;
    const len = 4 + rand() * 14;
    const ang = rand() * Math.PI * 2;
    tctx.strokeStyle = i % 3 === 0 ? 'rgba(255, 244, 224, 0.055)' : 'rgba(12, 10, 18, 0.06)';
    tctx.lineWidth = 0.6 + rand() * 0.6;
    tctx.beginPath();
    tctx.moveTo(x, y);
    tctx.quadraticCurveTo(
      x + Math.cos(ang + 0.35) * (len * 0.5),
      y + Math.sin(ang + 0.35) * (len * 0.5),
      x + Math.cos(ang) * len,
      y + Math.sin(ang) * len,
    );
    tctx.stroke();
  }
  return ctx.createPattern(tile, 'repeat');
}

interface CircuitSample {
  x: number;
  y: number;
  tx: number;
  ty: number;
  curv: number;
}

function buildTrackCurve(rawPoints: [number, number][]) {
  const pts = rawPoints.filter(
    (p): p is [number, number] =>
      Array.isArray(p) && p.length >= 2 && Number.isFinite(p[0]) && Number.isFinite(p[1]),
  );
  if (pts.length < 4) return null;

  let minX = Infinity;
  let maxX = -Infinity;
  let minY = Infinity;
  let maxY = -Infinity;
  for (const [x, y] of pts) {
    if (x < minX) minX = x;
    if (x > maxX) maxX = x;
    if (y < minY) minY = y;
    if (y > maxY) maxY = y;
  }
  const spanX = Math.max(maxX - minX, 1e-6);
  const spanY = Math.max(maxY - minY, 1e-6);

  const cumDist = [0];
  let total = 0;
  for (let i = 1; i < pts.length; i++) {
    total += Math.hypot(pts[i][0] - pts[i - 1][0], pts[i][1] - pts[i - 1][1]);
    cumDist.push(total);
  }
  total = Math.max(total, 1e-6);

  const n = pts.length;
  const modBase = Math.max(1, n - 1);
  const curvatures: number[] = [];
  for (let i = 0; i < n; i++) {
    const pPrev = pts[((i - 2) % modBase + modBase) % modBase];
    const pCurr = pts[i];
    const pNext = pts[(i + 2) % modBase];
    const v1x = pCurr[0] - pPrev[0];
    const v1y = pCurr[1] - pPrev[1];
    const v2x = pNext[0] - pCurr[0];
    const v2y = pNext[1] - pCurr[1];
    const m1 = Math.hypot(v1x, v1y);
    const m2 = Math.hypot(v2x, v2y);
    if (m1 < 1e-7 || m2 < 1e-7) {
      curvatures.push(0);
      continue;
    }
    const dot = Math.max(-1, Math.min(1, (v1x * v2x + v1y * v2y) / (m1 * m2)));
    curvatures.push(Math.min(1, Math.acos(dot) / 1.45));
  }

  return { pts, cumDist, curvatures, total, minX, minY, spanX, spanY };
}

type TrackCurve = NonNullable<ReturnType<typeof buildTrackCurve>>;

function sampleTrackCurve(
  curve: TrackCurve,
  uNorm: number,
  w: number,
  h: number,
  px: number,
  py: number,
): CircuitSample {
  const { pts, cumDist, curvatures, total, minX, minY, spanX, spanY } = curve;
  const padX = w * 0.1;
  const padY = h * 0.12;
  const drawW = Math.max(200, w - padX * 2);
  const drawH = Math.max(200, h - padY * 2);
  const scale = Math.min(drawW / spanX, drawH / spanY);
  const ox = padX + (drawW - spanX * scale) * 0.5 + px * 14;
  const oy = padY + (drawH - spanY * scale) * 0.5 + py * 10;

  const target = (((uNorm % 1) + 1) % 1) * total;
  let lo = 0;
  let hi = cumDist.length - 1;
  while (lo < hi - 1) {
    const mid = (lo + hi) >> 1;
    if (cumDist[mid] <= target) lo = mid;
    else hi = mid;
  }
  const segLen = Math.max(cumDist[hi] - cumDist[lo], 1e-8);
  const t = Math.max(0, Math.min(1, (target - cumDist[lo]) / segLen));
  const nx = pts[lo][0] + (pts[hi][0] - pts[lo][0]) * t;
  const ny = pts[lo][1] + (pts[hi][1] - pts[lo][1]) * t;

  const x = ox + (nx - minX) * scale;
  const y = oy + (ny - minY) * scale;

  const dx = pts[hi][0] - pts[lo][0];
  const dy = pts[hi][1] - pts[lo][1];
  const dLen = Math.max(1e-7, Math.hypot(dx, dy));
  const curv = curvatures[lo] + (curvatures[hi] - curvatures[lo]) * t;
  return { x, y, tx: dx / dLen, ty: dy / dLen, curv };
}

function sampleGrandPrixCircuit(uNorm: number, w: number, h: number, px: number, py: number): CircuitSample {
  const a = (uNorm % 1) * Math.PI * 2;
  const pointAt = (theta: number): [number, number] => {
    const nx =
      0.5 +
      0.38 * Math.cos(theta) +
      0.08 * Math.cos(2 * theta - 0.5) -
      0.04 * Math.sin(3 * theta + 0.4);
    const ny =
      0.51 +
      0.32 * Math.sin(theta) +
      0.09 * Math.sin(2 * theta + 0.8) +
      0.05 * Math.cos(3 * theta - 0.3);
    return [nx * w + px * 16, ny * h + py * 12];
  };

  const eps = 0.008;
  const [x0, y0] = pointAt(a - eps);
  const [x, y] = pointAt(a);
  const [x1, y1] = pointAt(a + eps);

  const dx = x1 - x0;
  const dy = y1 - y0;
  const len = Math.max(1e-5, Math.hypot(dx, dy));

  const v1x = x - x0;
  const v1y = y - y0;
  const v2x = x1 - x;
  const v2y = y1 - y;
  const m1 = Math.max(1e-5, Math.hypot(v1x, v1y));
  const m2 = Math.max(1e-5, Math.hypot(v2x, v2y));
  const dot = Math.max(-1, Math.min(1, (v1x * v2x + v1y * v2y) / (m1 * m2)));
  const curv = Math.min(1, Math.acos(dot) / 0.16);

  return { x, y, tx: dx / len, ty: dy / len, curv };
}

function drawF1CarSilhouette(
  ctx: CanvasRenderingContext2D,
  x: number,
  y: number,
  angle: number,
  color: string,
  braking: number,
  scale: number,
) {
  ctx.save();
  ctx.translate(x, y);
  ctx.rotate(angle);
  ctx.scale(scale, scale);

  // Aero slipstream aura under car
  ctx.shadowColor = color;
  ctx.shadowBlur = 18;

  // Front wing assembly
  ctx.fillStyle = color;
  ctx.beginPath();
  ctx.roundRect(14, -10.5, 4.5, 21, 1.5);
  ctx.fill();

  // Front tyres
  ctx.shadowBlur = 0;
  ctx.fillStyle = '#0F1117';
  ctx.fillRect(6, -10, 6.5, 3.6);
  ctx.fillRect(6, 6.4, 6.5, 3.6);

  // Hot glowing carbon brake discs when decelerating into corners
  if (braking > 0.28) {
    ctx.fillStyle = `rgba(255, 110, 20, ${Math.min(0.95, braking)})`;
    ctx.shadowColor = '#FF6A00';
    ctx.shadowBlur = 10;
    ctx.fillRect(7.5, -8.8, 3.4, 1.8);
    ctx.fillRect(7.5, 7.0, 3.4, 1.8);
    ctx.shadowBlur = 0;
  }

  // Sculpted chassis nose + sidepods
  ctx.fillStyle = color;
  ctx.beginPath();
  ctx.moveTo(18, 0);
  ctx.lineTo(10, -2.5);
  ctx.lineTo(4, -6.5);
  ctx.lineTo(-10, -5.8);
  ctx.lineTo(-15, -2.2);
  ctx.lineTo(-15, 2.2);
  ctx.lineTo(-10, 5.8);
  ctx.lineTo(4, 6.5);
  ctx.lineTo(10, 2.5);
  ctx.closePath();
  ctx.fill();

  // Cockpit halo & carbon Spine
  ctx.fillStyle = '#090B10';
  ctx.beginPath();
  ctx.ellipse(0, 0, 5.2, 2.3, 0, 0, Math.PI * 2);
  ctx.fill();
  ctx.strokeStyle = 'rgba(255,255,255,0.55)';
  ctx.lineWidth = 0.9;
  ctx.stroke();

  // Rear tyres
  ctx.fillStyle = '#0F1117';
  ctx.fillRect(-15.5, -10.2, 7.2, 4.2);
  ctx.fillRect(-15.5, 6.0, 7.2, 4.2);

  // Rear wing + DRS flap
  ctx.fillStyle = '#111520';
  ctx.fillRect(-20, -8.5, 4.2, 17);
  ctx.strokeStyle = color;
  ctx.lineWidth = 1.1;
  ctx.strokeRect(-20, -8.5, 4.2, 17);

  // Rear ERS / rain light pulse
  ctx.fillStyle = braking > 0.25 ? '#FF2E2E' : 'rgba(255, 59, 48, 0.72)';
  ctx.shadowColor = '#FF2E2E';
  ctx.shadowBlur = braking > 0.25 ? 12 : 5;
  ctx.fillRect(-21.2, -1.6, 2.2, 3.2);

  ctx.restore();
}

export function AmbientBackdrop({
  theme,
  intensity,
  motion,
  trackPoints,
  lowLagMode = false,
  customBgUrl = null,
  customBgKind = null,
  customBgFit = 'cover',
  customBgDim = 0.38,
  customBgBlur = 0,
  customBgPlaybackRate = 1.0,
}: AmbientBackdropProps) {
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const videoRef = useRef<HTMLVideoElement | null>(null);
  const trackCurveRef = useRef<TrackCurve | null>(null);
  const useCustomMedia = theme === 'custom' && Boolean(customBgUrl);

  useEffect(() => {
    trackCurveRef.current = trackPoints && trackPoints.length >= 8 ? buildTrackCurve(trackPoints) : null;
  }, [trackPoints]);

  useEffect(() => {
    const vid = videoRef.current;
    if (!vid || !useCustomMedia || customBgKind !== 'video') return;
    vid.playbackRate = customBgPlaybackRate;
    const syncPlayback = () => {
      if (motion && document.visibilityState === 'visible') {
        vid.play().catch(() => {});
      } else {
        vid.pause();
      }
    };
    syncPlayback();
    document.addEventListener('visibilitychange', syncPlayback);
    return () => {
      document.removeEventListener('visibilitychange', syncPlayback);
    };
  }, [useCustomMedia, customBgKind, customBgUrl, customBgPlaybackRate, motion]);

  useEffect(() => {
    if (useCustomMedia || lowLagMode) return;
    const canvas = canvasRef.current;
    if (!canvas) return;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;

    const pointer = { x: 0, y: 0, tx: 0, ty: 0 };
    const onPointerMove = (e: MouseEvent) => {
      pointer.tx = (e.clientX / Math.max(1, window.innerWidth) - 0.5) * 2;
      pointer.ty = (e.clientY / Math.max(1, window.innerHeight) - 0.5) * 2;
    };
    window.addEventListener('mousemove', onPointerMove, { passive: true });

    const washiPattern = createWashiPattern(ctx);
    const screentonePattern = createScreentonePattern(ctx);

    const mangaClouds = Array.from({ length: 6 }, (_, i) => ({
      x: (i * 0.21) % 1.15,
      y: 0.08 + (i % 3) * 0.065,
      scale: 0.8 + (i % 3) * 0.28,
      speed: 0.004 + (i % 3) * 0.0022,
    }));

    const mangaBirds = Array.from({ length: 5 }, (_, i) => ({
      x: (i * 0.19 + 0.1) % 1.1,
      y: 0.14 + (i % 3) * 0.055,
      speed: 0.016 + (i % 3) * 0.004,
      phase: i * 1.4,
      size: 6 + (i % 2) * 2.5,
    }));

    const origamiItems = Array.from({ length: 16 }, (_, i) => ({
      x: ((i * 67 + 13) % 100) / 100,
      y: ((i * 39 + 7) % 85) / 100,
      size: 11 + (i % 5) * 4.5,
      speedX: 0.008 + (i % 4) * 0.004,
      bobAmp: 12 + (i % 3) * 8,
      phase: i * 1.17,
      kind: i % 3 === 0 ? 'sakura' : 'crane',
      tint:
        i % 4 === 0
          ? '#F6D8C6'
          : i % 4 === 1
            ? '#F3A683'
            : i % 4 === 2
              ? '#E86A58'
              : '#D8B4E2',
    }));

    const monzaParticles = Array.from({ length: 24 }, (_, i) => ({
      x: ((i * 73) % 100) / 100,
      y: ((i * 41) % 100) / 100,
      r: 36 + (i % 6) * 28,
      speedX: (i % 2 === 0 ? 1 : -1) * (0.008 + (i % 5) * 0.004),
      speedY: (i % 3 === 0 ? 1 : -1) * (0.006 + (i % 4) * 0.003),
      color: MONZA_PALETTE.bokeh[i % MONZA_PALETTE.bokeh.length],
    }));

    // Stateful F1 Velocity racers & sparks
    const cars = [
      { progress: 0.08, speed: 0.036, color: '#FF8000', scale: 1.25 },
      { progress: 0.37, speed: 0.034, color: '#E10600', scale: 1.2 },
      { progress: 0.71, speed: 0.035, color: '#22D3EE', scale: 1.18 },
    ];
    const sparks: { x: number; y: number; vx: number; vy: number; life: number; color: string }[] = [];

    let rafId = 0;
    let lastTs = performance.now();
    const t0 = lastTs;

    const drawF1Velocity = (w: number, h: number, _t: number, dtSec: number, alphaScale: number) => {
      pointer.x += (pointer.tx - pointer.x) * 0.05;
      pointer.y += (pointer.ty - pointer.y) * 0.05;

      // 1. Pure OLED Pitch-Black Canvas (zero gradients, zero ribbons)
      ctx.globalCompositeOperation = 'source-over';
      ctx.globalAlpha = 1;
      ctx.fillStyle = '#000000';
      ctx.fillRect(0, 0, w, h);

      const sampleAt = (u: number): CircuitSample =>
        trackCurveRef.current
          ? sampleTrackCurve(trackCurveRef.current, u, w, h, pointer.x, pointer.y)
          : sampleGrandPrixCircuit(u, w, h, pointer.x, pointer.y);

      // 2. Active Circuit Track Tarmac, Racing Line & FIA Apex Kerbs
      const steps = 220;
      const samples: CircuitSample[] = [];
      for (let i = 0; i <= steps; i++) {
        samples.push(sampleAt(i / steps));
      }

      ctx.save();
      ctx.globalCompositeOperation = 'source-over';
      ctx.lineCap = 'round';
      ctx.lineJoin = 'round';

      ctx.beginPath();
      samples.forEach((s, idx) => (idx === 0 ? ctx.moveTo(s.x, s.y) : ctx.lineTo(s.x, s.y)));
      ctx.closePath();
      ctx.strokeStyle = `rgba(255, 255, 255, ${0.036 * alphaScale})`;
      ctx.lineWidth = 30;
      ctx.stroke();

      ctx.strokeStyle = `rgba(255, 255, 255, ${0.15 * alphaScale})`;
      ctx.lineWidth = 1.4;
      ctx.stroke();

      for (let i = 0; i < steps; i++) {
        const s = samples[i];
        if (s.curv < 0.34) continue;
        const nx = -s.ty;
        const ny = s.tx;
        const kx = s.x + nx * 16;
        const ky = s.y + ny * 16;
        ctx.fillStyle =
          i % 2 === 0
            ? `rgba(225, 6, 0, ${0.58 * alphaScale})`
            : `rgba(255, 255, 255, ${0.46 * alphaScale})`;
        ctx.beginPath();
        ctx.arc(kx, ky, 2.1, 0, Math.PI * 2);
        ctx.fill();
      }
      ctx.restore();

      // 3. Advance & Draw 3 Sculpted Top-Down F1 Cars + Titanium Skid Sparks
      for (const car of cars) {
        const head = sampleAt(car.progress);
        if (motion) {
          const paceMult = 1.25 - 0.55 * head.curv;
          car.progress = (car.progress + car.speed * paceMult * dtSec) % 1;

          if (head.curv < 0.25 && Math.random() < 0.35) {
            sparks.push({
              x: head.x - head.tx * 16,
              y: head.y - head.ty * 16,
              vx: -head.tx * (65 + Math.random() * 65) + (Math.random() - 0.5) * 28,
              vy: -head.ty * (65 + Math.random() * 65) + (Math.random() - 0.5) * 28,
              life: 1,
              color: Math.random() < 0.6 ? '#FFB703' : '#FF5400',
            });
          }
        }

        const current = sampleAt(car.progress);
        const angle = Math.atan2(current.ty, current.tx);
        ctx.globalCompositeOperation = 'source-over';
        ctx.globalAlpha = Math.min(1, 0.96 * alphaScale);
        drawF1CarSilhouette(ctx, current.x, current.y, angle, car.color, current.curv, car.scale);
      }

      ctx.globalCompositeOperation = 'lighter';
      for (let i = sparks.length - 1; i >= 0; i--) {
        const sp = sparks[i];
        sp.x += sp.vx * dtSec;
        sp.y += sp.vy * dtSec;
        sp.life -= dtSec * 2.4;
        if (sp.life <= 0) {
          sparks.splice(i, 1);
          continue;
        }
        ctx.globalAlpha = sp.life * 0.85 * alphaScale;
        ctx.strokeStyle = sp.color;
        ctx.lineWidth = 1.4;
        ctx.beginPath();
        ctx.moveTo(sp.x, sp.y);
        ctx.lineTo(sp.x - sp.vx * 0.025, sp.y - sp.vy * 0.025);
        ctx.stroke();
      }
      if (sparks.length > 90) sparks.splice(0, sparks.length - 90);
    };

    const drawMangaMorning = (w: number, h: number, t: number, alphaScale: number) => {
      pointer.x += (pointer.tx - pointer.x) * 0.04;
      pointer.y += (pointer.ty - pointer.y) * 0.04;

      const ink = '#141E30';
      const horizonY = h * 0.41;
      const bridgeY = h * 0.43;
      const canalTopY = h * 0.48;

      // 1. Crisp Bright Morning Manga Sky + Halftone Screentone
      const sky = ctx.createLinearGradient(0, 0, 0, horizonY + 12);
      sky.addColorStop(0, '#3C8FE2');
      sky.addColorStop(0.45, '#86C7F7');
      sky.addColorStop(0.84, '#DAF1FF');
      sky.addColorStop(1, '#FFF5D1');
      ctx.globalCompositeOperation = 'source-over';
      ctx.globalAlpha = 1;
      ctx.fillStyle = sky;
      ctx.fillRect(0, 0, w, horizonY + 16);

      if (screentonePattern) {
        ctx.save();
        ctx.globalAlpha = 0.28 * alphaScale;
        ctx.fillStyle = screentonePattern;
        ctx.fillRect(0, 0, w, h * 0.22);
        ctx.restore();
      }

      // Sun & Soft Morning Light Beams
      const sunX = w * 0.19 + pointer.x * -10;
      const sunY = h * 0.16 + pointer.y * -6;
      const sunR = Math.min(w, h) * 0.056;

      const sunHalo = ctx.createRadialGradient(sunX, sunY, sunR * 0.2, sunX, sunY, sunR * 5.2);
      sunHalo.addColorStop(0, `rgba(255, 251, 218, ${0.9 * alphaScale})`);
      sunHalo.addColorStop(0.35, `rgba(255, 238, 175, ${0.35 * alphaScale})`);
      sunHalo.addColorStop(1, 'rgba(255, 255, 255, 0)');
      ctx.fillStyle = sunHalo;
      ctx.beginPath();
      ctx.arc(sunX, sunY, sunR * 5.2, 0, Math.PI * 2);
      ctx.fill();

      ctx.fillStyle = '#FFFDF2';
      ctx.beginPath();
      ctx.arc(sunX, sunY, sunR, 0, Math.PI * 2);
      ctx.fill();
      ctx.strokeStyle = 'rgba(255, 222, 130, 0.8)';
      ctx.lineWidth = 2;
      ctx.stroke();

      ctx.save();
      ctx.globalAlpha = 0.16 * alphaScale;
      ctx.fillStyle = '#FFFFFF';
      for (let r = 0; r < 4; r++) {
        const rx = w * (0.08 + r * 0.15);
        ctx.beginPath();
        ctx.moveTo(sunX, sunY);
        ctx.lineTo(rx + w * 0.11, horizonY + 30);
        ctx.lineTo(rx + w * 0.21, horizonY + 30);
        ctx.closePath();
        ctx.fill();
      }
      ctx.restore();

      // 2. Cel-Shaded Cumulus Clouds with Dark Ink Outlines
      for (const cl of mangaClouds) {
        const cx = (((cl.x + t * cl.speed) % 1.24) - 0.12) * w + pointer.x * 14;
        const cy = cl.y * h * 0.78 + pointer.y * 5;
        const s = cl.scale * Math.min(1.25, Math.max(0.7, w / 1280));

        ctx.save();
        ctx.translate(cx, cy);
        ctx.scale(s, s);
        ctx.beginPath();
        ctx.moveTo(-75, 18);
        ctx.arc(-48, 2, 26, Math.PI * 0.9, Math.PI * 1.9);
        ctx.arc(-10, -14, 34, Math.PI * 1.05, Math.PI * 1.95);
        ctx.arc(34, -4, 28, Math.PI * 1.1, Math.PI * 1.95);
        ctx.arc(64, 8, 18, Math.PI * 1.15, Math.PI * 0.1);
        ctx.lineTo(75, 18);
        ctx.closePath();

        const cGrad = ctx.createLinearGradient(0, -45, 0, 20);
        cGrad.addColorStop(0, '#FFFFFF');
        cGrad.addColorStop(0.7, '#F2F8FF');
        cGrad.addColorStop(1, '#BDD5EE');
        ctx.fillStyle = cGrad;
        ctx.fill();
        ctx.strokeStyle = 'rgba(20, 30, 48, 0.58)';
        ctx.lineWidth = 1.6;
        ctx.stroke();
        ctx.restore();
      }

      // 3. Distant Inked Mountains & Lush Emerald Green Hills
      const drawRidge = (
        baseY: number,
        amp: number,
        freq: number,
        phase: number,
        fillTop: string,
        fillBot: string,
        parallax: number,
      ) => {
        ctx.save();
        ctx.beginPath();
        ctx.moveTo(-20, horizonY + 40);
        for (let i = 0; i <= 56; i++) {
          const u = i / 56;
          const mx = u * (w + 40) - 20 + pointer.x * parallax;
          const my =
            baseY -
            Math.abs(Math.sin(u * Math.PI * freq + phase)) * amp -
            Math.cos(u * Math.PI * (freq * 1.9) + 0.5) * (amp * 0.28) +
            pointer.y * (parallax * 0.3);
          ctx.lineTo(mx, my);
        }
        ctx.lineTo(w + 20, horizonY + 40);
        ctx.closePath();
        const mg = ctx.createLinearGradient(0, baseY - amp, 0, horizonY + 30);
        mg.addColorStop(0, fillTop);
        mg.addColorStop(1, fillBot);
        ctx.fillStyle = mg;
        ctx.fill();
        ctx.strokeStyle = 'rgba(20, 30, 48, 0.55)';
        ctx.lineWidth = 1.5;
        ctx.stroke();
        ctx.restore();
      };

      drawRidge(horizonY - 12, h * 0.14, 2.1, 0.4, '#8BB4DB', '#BDD8F1', 6);
      drawRidge(horizonY + 2, h * 0.09, 3.0, 1.3, '#4B975C', '#77BC7A', 10);
      drawRidge(horizonY + 12, h * 0.055, 3.8, 2.2, '#2F6F42', '#4D955C', 13);

      // 4. Inked Japanese Riverside Town & Green Tree Belt Along Far Quay
      const bldgCount = 26;
      const bWidth = (w + 40) / bldgCount;
      ctx.save();
      for (let i = 0; i < bldgCount; i++) {
        const bx = i * bWidth - 20 + pointer.x * 14;
        const bh = 22 + ((i * 37) % 38);
        const by = horizonY + 10 - bh + pointer.y * 4;
        const bw = bWidth - 3;

        ctx.fillStyle = i % 3 === 0 ? '#EEF2F7' : i % 3 === 1 ? '#D6E2F0' : '#F6ECE2';
        ctx.strokeStyle = ink;
        ctx.lineWidth = 1.3;
        ctx.fillRect(bx, by, bw, bh + 14);
        ctx.strokeRect(bx, by, bw, bh + 14);

        if (i % 2 === 0) {
          ctx.fillStyle = i % 4 === 0 ? '#C95A49' : '#3C587A';
          ctx.beginPath();
          ctx.moveTo(bx - 3, by);
          ctx.lineTo(bx + bw * 0.5, by - 10);
          ctx.lineTo(bx + bw + 3, by);
          ctx.closePath();
          ctx.fill();
          ctx.stroke();
        }
        ctx.fillStyle = '#7CC6EB';
        for (let wy = by + 6; wy < horizonY + 2; wy += 9) {
          for (let wx = bx + 4; wx < bx + bw - 6; wx += 8) {
            ctx.fillRect(wx, wy, 4, 4.5);
          }
        }
      }

      const poleStep = Math.max(200, w / 5);
      const poleTops: [number, number][] = [];
      for (let px = 60; px < w + 40; px += poleStep) {
        const poleX = px + pointer.x * 15;
        const topY = horizonY - 38 + pointer.y * 4;
        poleTops.push([poleX, topY]);
        ctx.strokeStyle = '#253247';
        ctx.lineWidth = 2.2;
        ctx.beginPath();
        ctx.moveTo(poleX, horizonY + 12);
        ctx.lineTo(poleX, topY);
        ctx.stroke();
        ctx.beginPath();
        ctx.moveTo(poleX - 8, topY + 6);
        ctx.lineTo(poleX + 8, topY + 6);
        ctx.stroke();
      }
      ctx.strokeStyle = 'rgba(20, 30, 48, 0.52)';
      ctx.lineWidth = 1;
      for (let i = 0; i < poleTops.length - 1; i++) {
        const [x0, y0] = poleTops[i];
        const [x1, y1] = poleTops[i + 1];
        const sag = 13 + Math.sin(t * 2 + i) * 2.2;
        ctx.beginPath();
        ctx.moveTo(x0, y0 + 6);
        ctx.quadraticCurveTo((x0 + x1) * 0.5, (y0 + y1) * 0.5 + sag, x1, y1 + 6);
        ctx.stroke();
      }
      ctx.restore();

      // 5. Perspective Sunlit Canal + Grassy Slopes + Inked Stone Embankments (Ishigaki)
      const canalGrad = ctx.createLinearGradient(0, canalTopY - 20, 0, h);
      canalGrad.addColorStop(0, '#6AD0EE');
      canalGrad.addColorStop(0.28, '#2C90C4');
      canalGrad.addColorStop(0.7, '#1B6596');
      canalGrad.addColorStop(1, '#103D63');
      ctx.fillStyle = canalGrad;
      ctx.fillRect(0, canalTopY - 24, w, h - canalTopY + 24);

      const quayTop = horizonY + 6;
      const quayH = canalTopY - quayTop;
      ctx.save();
      ctx.fillStyle = '#BCC5D1';
      ctx.strokeStyle = ink;
      ctx.lineWidth = 1.6;
      ctx.fillRect(0, quayTop, w, quayH);
      ctx.strokeRect(-2, quayTop, w + 4, quayH);
      ctx.strokeStyle = 'rgba(20, 30, 48, 0.3)';
      ctx.lineWidth = 1;
      for (let x = 0; x < w; x += 26) {
        ctx.beginPath();
        ctx.moveTo(x, quayTop);
        ctx.lineTo(x, canalTopY);
        ctx.stroke();
      }

      const bankTopLeft = w * 0.06;
      const bankBotLeft = w * 0.18;
      const bankTopRight = w * 0.94;
      const bankBotRight = w * 0.82;

      const drawBank = (isLeft: boolean) => {
        const tx = isLeft ? bankTopLeft : bankTopRight;
        const bx = isLeft ? bankBotLeft : bankBotRight;
        const edgeX = isLeft ? -10 : w + 10;
        const dir = isLeft ? 1 : -1;

        ctx.beginPath();
        ctx.moveTo(edgeX, canalTopY - 6);
        ctx.lineTo(tx, canalTopY - 6);
        ctx.lineTo(bx, h + 10);
        ctx.lineTo(edgeX, h + 10);
        ctx.closePath();
        const grassGrad = ctx.createLinearGradient(0, canalTopY, 0, h);
        grassGrad.addColorStop(0, '#63B86B');
        grassGrad.addColorStop(0.5, '#3E924F');
        grassGrad.addColorStop(1, '#276438');
        ctx.fillStyle = grassGrad;
        ctx.fill();
        ctx.strokeStyle = ink;
        ctx.lineWidth = 2;
        ctx.stroke();

        ctx.beginPath();
        ctx.moveTo(tx, canalTopY - 6);
        ctx.lineTo(tx + dir * 18, canalTopY + 12);
        ctx.lineTo(bx + dir * 28, h + 10);
        ctx.lineTo(bx, h + 10);
        ctx.closePath();
        ctx.fillStyle = '#AEB8C4';
        ctx.fill();
        ctx.stroke();
      };
      drawBank(true);
      drawBank(false);
      ctx.restore();

      // 6. Grand Dual-Arch Steel Bridge + Two Passing Trains
      const span = w * 0.42;
      const archCenters = [w * 0.28, w * 0.72];
      const deckY = bridgeY + pointer.y * 5;
      const archRise = Math.min(120, h * 0.155);

      ctx.save();
      ctx.lineCap = 'round';
      ctx.lineJoin = 'round';

      ctx.save();
      ctx.globalAlpha = 0.22 * alphaScale;
      ctx.fillStyle = '#0D2F4D';
      ctx.fillRect(-10, canalTopY + 4, w + 20, 14);
      for (const ac of archCenters) {
        const cx = ac + pointer.x * 16;
        const leftX = cx - span * 0.48;
        const rightX = cx + span * 0.48;
        ctx.strokeStyle = '#0D2F4D';
        ctx.lineWidth = 7;
        ctx.beginPath();
        for (let k = 0; k <= 24; k++) {
          const u = k / 24;
          const ax = leftX + (rightX - leftX) * u;
          const ay = canalTopY + 14 + Math.sin(u * Math.PI) * (archRise * 0.55) + Math.sin(t * 5 + k) * 2.5;
          if (k === 0) ctx.moveTo(ax, ay);
          else ctx.lineTo(ax, ay);
        }
        ctx.stroke();
      }
      ctx.restore();

      for (const px of [w * 0.06, w * 0.5, w * 0.94]) {
        const rx = px + pointer.x * 16;
        ctx.fillStyle = '#9BA6B5';
        ctx.strokeStyle = ink;
        ctx.lineWidth = 2;
        ctx.fillRect(rx - 14, deckY + 6, 28, canalTopY - deckY + 26);
        ctx.strokeRect(rx - 14, deckY + 6, 28, canalTopY - deckY + 26);
      }

      for (const ac of archCenters) {
        const cx = ac + pointer.x * 16;
        const leftX = cx - span * 0.48;
        const rightX = cx + span * 0.48;

        ctx.strokeStyle = '#2F435E';
        ctx.lineWidth = 1.6;
        for (let k = 1; k < 12; k++) {
          const u = k / 12;
          const hx = leftX + (rightX - leftX) * u;
          const archY = deckY - Math.sin(u * Math.PI) * archRise;
          ctx.beginPath();
          ctx.moveTo(hx, deckY);
          ctx.lineTo(hx, archY);
          if (k > 1 && k < 11) {
            const uPrev = (k - 1) / 12;
            const pxPrev = leftX + (rightX - leftX) * uPrev;
            const pyPrev = deckY - Math.sin(uPrev * Math.PI) * archRise;
            ctx.moveTo(pxPrev, deckY);
            ctx.lineTo(hx, archY);
            ctx.moveTo(pxPrev, pyPrev);
            ctx.lineTo(hx, deckY);
          }
          ctx.stroke();
        }

        const drawArchRib = (lw: number, color: string) => {
          ctx.strokeStyle = color;
          ctx.lineWidth = lw;
          ctx.beginPath();
          for (let k = 0; k <= 32; k++) {
            const u = k / 32;
            const ax = leftX + (rightX - leftX) * u;
            const ay = deckY - Math.sin(u * Math.PI) * archRise;
            if (k === 0) ctx.moveTo(ax, ay);
            else ctx.lineTo(ax, ay);
          }
          ctx.stroke();
        };
        drawArchRib(9.5, ink);
        drawArchRib(5.5, '#DCE7F4');
      }

      // Train 1 (Left -> Right): Emerald & Cream Commuter Train
      const train1X = (((t * 0.16) % 1.5) - 0.25) * w;
      for (let c = 0; c < 5; c++) {
        const cx = train1X - c * 52;
        const cy = deckY - 15;
        ctx.fillStyle = '#F8FAFC';
        ctx.strokeStyle = ink;
        ctx.lineWidth = 1.5;
        ctx.beginPath();
        ctx.roundRect(cx, cy, 48, 13, 2.5);
        ctx.fill();
        ctx.stroke();
        ctx.fillStyle = '#16A34A';
        ctx.fillRect(cx + 2, cy + 7.5, 44, 3);
        ctx.fillStyle = '#BAE6FD';
        for (let wx = cx + 6; wx < cx + 40; wx += 9) ctx.fillRect(wx, cy + 2.5, 5.5, 4);
      }

      // Train 2 (Right -> Left): White & Cobalt Shinkansen Bullet Train
      const train2X = (1.25 - ((t * 0.21 + 0.55) % 1.55)) * w;
      for (let c = 0; c < 6; c++) {
        const cx = train2X + c * 56;
        const cy = deckY - 29;
        ctx.fillStyle = '#FFFFFF';
        ctx.strokeStyle = ink;
        ctx.lineWidth = 1.6;
        ctx.beginPath();
        ctx.roundRect(cx, cy, 52, 12.5, c === 0 ? [10, 2, 2, 2] : 2);
        ctx.fill();
        ctx.stroke();
        ctx.fillStyle = '#0284C7';
        ctx.fillRect(cx + 2, cy + 7, 48, 2.6);
        ctx.fillStyle = '#BAE6FD';
        for (let wx = cx + 8; wx < cx + 45; wx += 9) ctx.fillRect(wx, cy + 2.2, 5.5, 3.6);
      }

      ctx.fillStyle = '#E6EEF7';
      ctx.strokeStyle = ink;
      ctx.lineWidth = 2;
      ctx.fillRect(-10, deckY - 3, w + 20, 12);
      ctx.strokeRect(-10, deckY - 3, w + 20, 12);

      for (let lx = 70; lx < w; lx += 135) {
        const lampX = lx + pointer.x * 16;
        ctx.strokeStyle = ink;
        ctx.lineWidth = 1.8;
        ctx.beginPath();
        ctx.moveTo(lampX, deckY - 3);
        ctx.lineTo(lampX, deckY - 22);
        ctx.stroke();
        ctx.fillStyle = '#FFF9DB';
        ctx.beginPath();
        ctx.arc(lampX, deckY - 23, 3, 0, Math.PI * 2);
        ctx.fill();
        ctx.stroke();
      }
      ctx.restore();

      // 7. Foreground Inked Riverside Trees & Sakura Groves Framing Both Banks
      const drawTree = (tx: number, ty: number, rad: number, palette: [string, string], sakura = false) => {
        ctx.save();
        ctx.strokeStyle = ink;
        ctx.lineWidth = 1.8;
        ctx.fillStyle = '#5C4332';
        ctx.fillRect(tx - 3.5, ty, 7, rad * 0.9);
        ctx.strokeRect(tx - 3.5, ty, 7, rad * 0.9);

        const puffs: [number, number, number][] = [
          [-rad * 0.55, ty + 2, rad * 0.65],
          [rad * 0.55, ty + 4, rad * 0.6],
          [0, ty - rad * 0.42, rad * 0.78],
          [0, ty + 6, rad * 0.72],
        ];
        ctx.fillStyle = palette[1];
        for (const [ox, oy, r] of puffs) {
          ctx.beginPath();
          ctx.arc(tx + ox, oy, r, 0, Math.PI * 2);
          ctx.fill();
          ctx.stroke();
        }
        ctx.fillStyle = palette[0];
        ctx.beginPath();
        ctx.arc(tx - rad * 0.14, ty - rad * 0.32, rad * 0.52, 0, Math.PI * 2);
        ctx.fill();
        if (sakura) {
          ctx.fillStyle = 'rgba(255, 228, 236, 0.7)';
          ctx.beginPath();
          ctx.arc(tx + rad * 0.2, ty - rad * 0.15, rad * 0.25, 0, Math.PI * 2);
          ctx.fill();
        }
        ctx.restore();
      };

      const sway = Math.sin(t * 2.2) * 2.5;
      drawTree(w * 0.04 + sway * 0.6 + pointer.x * 18, h * 0.51, 28, ['#74C67A', '#3D8C4D']);
      drawTree(w * 0.09 - sway * 0.4 + pointer.x * 18, h * 0.57, 24, ['#FFB7C5', '#EB7E99'], true);
      drawTree(w * 0.06 + sway * 0.5 + pointer.x * 20, h * 0.69, 34, ['#5EB86B', '#2F7A41']);
      drawTree(w * 0.12 - sway * 0.5 + pointer.x * 22, h * 0.81, 30, ['#82D187', '#3E8F4E']);

      drawTree(w * 0.96 - sway * 0.6 + pointer.x * 18, h * 0.52, 28, ['#74C67A', '#3D8C4D']);
      drawTree(w * 0.91 + sway * 0.4 + pointer.x * 18, h * 0.59, 25, ['#FFB7C5', '#EB7E99'], true);
      drawTree(w * 0.94 - sway * 0.5 + pointer.x * 20, h * 0.71, 34, ['#5EB86B', '#2F7A41']);
      drawTree(w * 0.88 + sway * 0.5 + pointer.x * 22, h * 0.83, 30, ['#82D187', '#3E8F4E']);

      // 8. Sparkling Morning Canal Glints, Ripples & Two Canal Boats
      ctx.save();
      for (let i = 0; i < 36; i++) {
        const frac = i / 36;
        const ry = canalTopY + 12 + Math.pow(frac, 1.3) * (h - canalTopY - 18);
        const rw = 20 + frac * 68 + Math.sin(t * 7 + i * 1.9) * 12;
        const rx = w * 0.34 + Math.sin(t * 3.2 + i * 2.1) * (16 + frac * 26) - rw * 0.5;
        ctx.fillStyle = `rgba(255, 252, 232, ${(0.58 - frac * 0.25) * alphaScale})`;
        ctx.fillRect(rx, ry, rw, 2.2);
      }

      for (let i = 0; i < 24; i++) {
        const ry = canalTopY + 14 + ((i * 27) % Math.max(40, h - canalTopY - 16));
        const rx = w * 0.2 + ((((i * 0.17 + t * 0.018) % 1) * 0.6) * w);
        const rw = 22 + (i % 4) * 14;
        ctx.fillStyle = i % 2 === 0 ? 'rgba(255,255,255,0.3)' : 'rgba(12, 46, 76, 0.22)';
        ctx.fillRect(rx, ry, rw, 1.6);
      }

      const drawCanalBoat = (bx: number, by: number, dir: 1 | -1, cabinCol: string) => {
        ctx.strokeStyle = 'rgba(255, 255, 255, 0.58)';
        ctx.lineWidth = 1.4;
        ctx.beginPath();
        ctx.moveTo(bx - dir * 16, by + 3);
        ctx.lineTo(bx - dir * 64, by - 6);
        ctx.moveTo(bx - dir * 16, by + 4);
        ctx.lineTo(bx - dir * 68, by + 11);
        ctx.stroke();

        ctx.fillStyle = '#F8FAFC';
        ctx.strokeStyle = ink;
        ctx.lineWidth = 1.6;
        ctx.beginPath();
        ctx.moveTo(bx - 18, by);
        ctx.lineTo(bx + 18, by);
        ctx.lineTo(bx + 24, by - 5.5);
        ctx.lineTo(bx - 22, by - 5.5);
        ctx.closePath();
        ctx.fill();
        ctx.stroke();
        ctx.fillStyle = cabinCol;
        ctx.fillRect(bx - 9, by - 11.5, 16, 6);
        ctx.strokeRect(bx - 9, by - 11.5, 16, 6);
      };

      const boat1X = w * 0.24 + (((t * 0.035) % 0.52) * w) + pointer.x * 16;
      const boat2X = w * 0.75 - (((t * 0.028 + 0.2) % 0.5) * w) + pointer.x * 16;
      drawCanalBoat(boat1X, h * 0.72 + Math.sin(t * 2.4) * 2, 1, '#E11D48');
      drawCanalBoat(boat2X, h * 0.85 + Math.cos(t * 2.1) * 2, -1, '#0284C7');
      ctx.restore();

      // 9. Soaring Inked Birds
      ctx.save();
      ctx.strokeStyle = ink;
      ctx.lineWidth = 1.6;
      ctx.lineCap = 'round';
      for (const bird of mangaBirds) {
        const bbx = (((bird.x + t * bird.speed) % 1.15) - 0.08) * w + pointer.x * 16;
        const bby = bird.y * h + Math.sin(t * 2.2 + bird.phase) * 9;
        const wing = Math.sin(t * 9 + bird.phase) * (bird.size * 0.55);
        ctx.beginPath();
        ctx.moveTo(bbx - bird.size, bby + wing);
        ctx.quadraticCurveTo(bbx - bird.size * 0.4, bby - bird.size * 0.35, bbx, bby);
        ctx.quadraticCurveTo(bbx + bird.size * 0.4, bby - bird.size * 0.35, bbx + bird.size, bby + wing);
        ctx.stroke();
      }
      ctx.restore();
    };

    const drawPapercraft = (w: number, h: number, t: number, alphaScale: number) => {
      pointer.x += (pointer.tx - pointer.x) * 0.04;
      pointer.y += (pointer.ty - pointer.y) * 0.04;

      const sky = ctx.createLinearGradient(0, 0, 0, h);
      sky.addColorStop(0, '#0F1526');
      sky.addColorStop(0.32, '#22223B');
      sky.addColorStop(0.58, '#6B3647');
      sky.addColorStop(0.82, '#C86D51');
      sky.addColorStop(1, '#141724');
      ctx.globalCompositeOperation = 'source-over';
      ctx.globalAlpha = 1;
      ctx.fillStyle = sky;
      ctx.fillRect(0, 0, w, h);

      const sunX = w * 0.72 + pointer.x * -18;
      const sunY = h * 0.34 + Math.sin(t * 0.7) * 6 + pointer.y * -12;
      const sunRadius = Math.min(w, h) * 0.13;

      const halo = ctx.createRadialGradient(sunX, sunY, sunRadius * 0.25, sunX, sunY, sunRadius * 3.8);
      halo.addColorStop(0, `rgba(255, 198, 138, ${0.42 * alphaScale})`);
      halo.addColorStop(0.45, `rgba(230, 57, 46, ${0.18 * alphaScale})`);
      halo.addColorStop(1, 'rgba(0, 0, 0, 0)');
      ctx.fillStyle = halo;
      ctx.beginPath();
      ctx.arc(sunX, sunY, sunRadius * 3.8, 0, Math.PI * 2);
      ctx.fill();

      ctx.save();
      ctx.shadowColor = 'rgba(8, 6, 14, 0.45)';
      ctx.shadowBlur = 22;
      ctx.shadowOffsetY = 6;
      const sunGrad = ctx.createLinearGradient(sunX, sunY - sunRadius, sunX, sunY + sunRadius);
      sunGrad.addColorStop(0, '#F25C4D');
      sunGrad.addColorStop(1, '#C92A2A');
      ctx.fillStyle = sunGrad;
      ctx.globalAlpha = Math.min(1, 0.92 * alphaScale);
      ctx.beginPath();
      ctx.arc(sunX, sunY, sunRadius, 0, Math.PI * 2);
      ctx.fill();
      ctx.shadowBlur = 0;
      ctx.strokeStyle = 'rgba(255, 236, 214, 0.42)';
      ctx.lineWidth = 1.5;
      ctx.stroke();
      ctx.restore();

      const layers = [
        { baseY: 0.43, amp: 0.085, freq: 1.6, speed: 0.28, parallax: 10, fujiPeak: true, topCol: '#7B3E4B', botCol: '#4B283A', rim: 'rgba(255, 224, 196, 0.26)' },
        { baseY: 0.53, amp: 0.06, freq: 2.3, speed: 0.42, parallax: 18, fujiPeak: false, topCol: '#56344E', botCol: '#36233B', rim: 'rgba(255, 220, 195, 0.24)' },
        { baseY: 0.62, amp: 0.048, freq: 3.1, speed: 0.62, parallax: 26, fujiPeak: false, topCol: '#393354', botCol: '#242340', rim: 'rgba(245, 222, 205, 0.22)' },
        { baseY: 0.72, amp: 0.04, freq: 3.9, speed: 0.85, parallax: 36, fujiPeak: false, topCol: '#272C49', botCol: '#191D34', rim: 'rgba(226, 232, 240, 0.20)' },
        { baseY: 0.82, amp: 0.032, freq: 4.8, speed: 1.08, parallax: 48, fujiPeak: false, topCol: '#192038', botCol: '#101526', rim: 'rgba(226, 232, 240, 0.18)' },
        { baseY: 0.91, amp: 0.025, freq: 5.5, speed: 1.32, parallax: 60, fujiPeak: false, topCol: '#0E1322', botCol: '#070A12', rim: 'rgba(255, 255, 255, 0.15)' },
      ];

      layers.forEach((layer, idx) => {
        const pts: [number, number][] = [];
        const steps = 64;
        for (let i = 0; i <= steps; i++) {
          const u = i / steps;
          const px = u * (w + 80) - 40;
          let wave =
            Math.sin(u * Math.PI * layer.freq + t * layer.speed + idx * 1.3) * (h * layer.amp) +
            Math.cos(u * Math.PI * (layer.freq * 1.8) - t * layer.speed * 0.7) * (h * layer.amp * 0.38);

          if (layer.fujiPeak) {
            const fujiDist = Math.abs(u - 0.34);
            const fujiLift = Math.max(0, 1 - fujiDist / 0.22);
            const crater = fujiDist < 0.022 ? (0.022 - fujiDist) * h * 0.55 : 0;
            wave -= Math.pow(fujiLift, 1.55) * (h * 0.20) - crater;
          }

          const py =
            h * layer.baseY +
            wave +
            pointer.y * (layer.parallax * 0.35) +
            Math.sin(t * 0.5 + idx) * 4;
          pts.push([px + pointer.x * layer.parallax, py]);
        }

        ctx.save();
        ctx.beginPath();
        ctx.moveTo(-60, h + 60);
        pts.forEach(([px, py]) => ctx.lineTo(px, py));
        ctx.lineTo(w + 60, h + 60);
        ctx.closePath();

        ctx.shadowColor = 'rgba(5, 6, 14, 0.58)';
        ctx.shadowBlur = 24;
        ctx.shadowOffsetY = -7;

        const fillGrad = ctx.createLinearGradient(0, h * (layer.baseY - 0.18), 0, h);
        fillGrad.addColorStop(0, layer.topCol);
        fillGrad.addColorStop(1, layer.botCol);
        ctx.fillStyle = fillGrad;
        ctx.globalAlpha = Math.min(1, 0.96 * alphaScale + 0.1);
        ctx.fill();

        ctx.shadowBlur = 0;
        ctx.beginPath();
        pts.forEach(([px, py], i) => {
          if (i === 0) ctx.moveTo(px, py);
          else ctx.lineTo(px, py);
        });
        ctx.strokeStyle = layer.rim;
        ctx.lineWidth = 1.4;
        ctx.stroke();
        ctx.restore();
      });

      for (const item of origamiItems) {
        const ox = (((item.x + t * item.speedX) % 1.14) - 0.07) * w + pointer.x * 24;
        const oy = item.y * h + Math.sin(t * 1.4 + item.phase) * item.bobAmp + pointer.y * 14;
        const flap = Math.cos(t * 3.1 + item.phase);

        ctx.save();
        ctx.translate(ox, oy);
        ctx.rotate(Math.sin(t * 0.9 + item.phase) * 0.25);
        ctx.shadowColor = 'rgba(4, 6, 14, 0.45)';
        ctx.shadowBlur = 8;
        ctx.shadowOffsetY = 4;
        ctx.globalAlpha = 0.78 * alphaScale;

        if (item.kind === 'crane') {
          const s = item.size;
          ctx.fillStyle = item.tint;
          ctx.beginPath();
          ctx.moveTo(-s * 1.1, 0);
          ctx.lineTo(0, -s * 0.35 * flap);
          ctx.lineTo(s * 0.35, s * 0.25);
          ctx.closePath();
          ctx.fill();

          ctx.fillStyle = 'rgba(20, 22, 38, 0.36)';
          ctx.beginPath();
          ctx.moveTo(0, -s * 0.35 * flap);
          ctx.lineTo(s * 1.15, -s * 0.15);
          ctx.lineTo(s * 0.35, s * 0.25);
          ctx.closePath();
          ctx.fill();

          ctx.shadowBlur = 0;
          ctx.strokeStyle = 'rgba(255,255,255,0.45)';
          ctx.lineWidth = 0.9;
          ctx.beginPath();
          ctx.moveTo(-s * 1.1, 0);
          ctx.lineTo(0, -s * 0.35 * flap);
          ctx.lineTo(s * 1.15, -s * 0.15);
          ctx.stroke();
        } else {
          const s = item.size * 0.55;
          ctx.scale(1, 0.5 + 0.5 * Math.abs(flap));
          ctx.fillStyle = item.tint;
          ctx.beginPath();
          ctx.moveTo(0, -s);
          ctx.lineTo(s * 0.72, 0);
          ctx.lineTo(0, s);
          ctx.lineTo(-s * 0.72, 0);
          ctx.closePath();
          ctx.fill();
        }
        ctx.restore();
      }

      if (washiPattern) {
        ctx.save();
        ctx.globalCompositeOperation = 'overlay';
        ctx.globalAlpha = 0.65;
        ctx.fillStyle = washiPattern;
        ctx.fillRect(0, 0, w, h);
        ctx.restore();
      }
    };

    const drawMonza = (w: number, h: number, t: number, alphaScale: number) => {
      const bgGrad = ctx.createLinearGradient(0, 0, w, h);
      bgGrad.addColorStop(0, MONZA_PALETTE.base[0]);
      bgGrad.addColorStop(0.5, MONZA_PALETTE.base[1]);
      bgGrad.addColorStop(1, MONZA_PALETTE.base[2]);
      ctx.globalCompositeOperation = 'source-over';
      ctx.globalAlpha = 1;
      ctx.fillStyle = bgGrad;
      ctx.fillRect(0, 0, w, h);

      ctx.globalCompositeOperation = 'screen';

      for (const p of monzaParticles) {
        const px = (((p.x + t * p.speedX) % 1.2 + 1.2) % 1.2) - 0.1;
        const py = (((p.y + t * p.speedY) % 1.2 + 1.2) % 1.2) - 0.1;
        const cx = px * w;
        const cy = py * h;
        const rad = p.r * (0.85 + 0.15 * Math.sin(t * 2 + p.x * 10));
        const g = ctx.createRadialGradient(cx, cy, 0, cx, cy, rad);
        g.addColorStop(0, p.color);
        g.addColorStop(1, 'rgba(0,0,0,0)');
        ctx.globalAlpha = 0.72 * alphaScale;
        ctx.fillStyle = g;
        ctx.beginPath();
        ctx.arc(cx, cy, rad, 0, Math.PI * 2);
        ctx.fill();
      }

      MONZA_PALETTE.ribbons.forEach((col, rIdx) => {
        const yCenter = h * (0.18 + rIdx * 0.16);
        const amp = h * (0.09 + (rIdx % 3) * 0.035);
        const freq = 0.0022 + rIdx * 0.00045;
        const phase = t * (1.2 + rIdx * 0.25) + rIdx * 1.4;

        const grad = ctx.createLinearGradient(0, yCenter - amp, w, yCenter + amp);
        grad.addColorStop(0, 'rgba(0,0,0,0)');
        grad.addColorStop(0.22, col);
        grad.addColorStop(0.78, MONZA_PALETTE.ribbons[(rIdx + 1) % MONZA_PALETTE.ribbons.length]);
        grad.addColorStop(1, 'rgba(0,0,0,0)');

        ctx.save();
        ctx.strokeStyle = grad;
        ctx.lineWidth = 42 + (rIdx % 2) * 26;
        ctx.lineCap = 'round';
        ctx.filter = 'blur(26px)';
        ctx.globalAlpha = 0.24 * alphaScale;
        ctx.beginPath();
        for (let x = -40; x <= w + 40; x += 44) {
          const y =
            yCenter +
            Math.sin(x * freq + phase) * amp +
            Math.cos(x * freq * 1.7 - phase * 0.7) * (amp * 0.45);
          if (x === -40) ctx.moveTo(x, y);
          else ctx.lineTo(x, y);
        }
        ctx.stroke();

        ctx.filter = 'none';
        ctx.lineWidth = 1.15;
        ctx.globalAlpha = 0.22 * alphaScale;
        ctx.stroke();
        ctx.restore();
      });

      ctx.globalCompositeOperation = 'lighter';
      for (let s = 0; s < 10; s++) {
        const baseY = h * (0.1 + s * 0.085);
        const drift = t * (0.9 + (s % 4) * 0.2) + s * 0.8;
        ctx.globalAlpha = 0.075 * alphaScale;
        ctx.strokeStyle = MONZA_PALETTE.ribbons[s % MONZA_PALETTE.ribbons.length];
        ctx.lineWidth = 1;
        ctx.beginPath();
        for (let x = 0; x <= w; x += 60) {
          const y = baseY + Math.sin(x * 0.0032 + drift) * 24 + Math.cos(x * 0.0014 - drift * 0.6) * 14;
          if (x === 0) ctx.moveTo(x, y);
          else ctx.lineTo(x, y);
        }
        ctx.stroke();
      }
    };

    const drawFrame = (now: number) => {
      const w = window.innerWidth;
      const h = window.innerHeight;
      const dpr = Math.min(window.devicePixelRatio || 1, 1.5);
      if (canvas.width !== Math.floor(w * dpr) || canvas.height !== Math.floor(h * dpr)) {
        canvas.width = Math.floor(w * dpr);
        canvas.height = Math.floor(h * dpr);
      }
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);

      const dtSec = Math.min(0.05, Math.max(0.001, (now - lastTs) * 0.001));
      lastTs = now;
      const t = motion ? (now - t0) * 0.00035 : 2.1;
      const alphaScale = Math.max(0.25, Math.min(1.45, intensity));

      if (theme === 'washi_papercraft') {
        drawPapercraft(w, h, t, alphaScale);
      } else if (theme === 'manga_morning') {
        drawMangaMorning(w, h, t, alphaScale);
      } else if (theme === 'monza_crimson') {
        drawMonza(w, h, t, alphaScale);
      } else {
        drawF1Velocity(w, h, t, dtSec, alphaScale);
      }

      if (motion && document.visibilityState === 'visible') {
        rafId = requestAnimationFrame(drawFrame);
      }
    };

    const onVisibility = () => {
      if (document.visibilityState === 'visible' && motion) {
        cancelAnimationFrame(rafId);
        lastTs = performance.now();
        rafId = requestAnimationFrame(drawFrame);
      } else {
        cancelAnimationFrame(rafId);
      }
    };
    document.addEventListener('visibilitychange', onVisibility);

    rafId = requestAnimationFrame(drawFrame);
    return () => {
      cancelAnimationFrame(rafId);
      document.removeEventListener('visibilitychange', onVisibility);
      window.removeEventListener('mousemove', onPointerMove);
    };
  }, [theme, intensity, motion, lowLagMode, useCustomMedia]);

  if (useCustomMedia && customBgUrl) {
    const fitCls = customBgFit === 'contain' ? 'object-contain' : 'object-cover';
    const blurPx = lowLagMode ? 0 : customBgBlur;
    return (
      <div aria-hidden="true" className="pointer-events-none fixed inset-0 z-0 overflow-hidden bg-[#05070c]">
        {customBgKind === 'video' ? (
          <video
            ref={videoRef}
            src={customBgUrl}
            autoPlay={motion}
            loop
            muted
            playsInline
            className={`h-full w-full ${fitCls}`}
            style={blurPx > 0 ? { filter: `blur(${blurPx}px)`, transform: 'scale(1.04)' } : undefined}
          />
        ) : (
          <img
            src={customBgUrl}
            alt=""
            className={`h-full w-full ${fitCls}`}
            style={blurPx > 0 ? { filter: `blur(${blurPx}px)`, transform: 'scale(1.04)' } : undefined}
          />
        )}
        <div
          className="absolute inset-0"
          style={{ backgroundColor: `rgba(5, 7, 12, ${Math.max(0, Math.min(0.85, customBgDim))})` }}
        />
      </div>
    );
  }

  if (lowLagMode) {
    const staticKey: Exclude<BackdropTheme, 'custom'> = theme === 'custom' ? 'f1_velocity' : theme;
    return (
      <div
        aria-hidden="true"
        className="pointer-events-none fixed inset-0 z-0 overflow-hidden"
        style={{ background: STATIC_LOW_LAG_GRADIENTS[staticKey] }}
      />
    );
  }

  return (
    <div aria-hidden="true" className="pointer-events-none fixed inset-0 z-0 overflow-hidden">
      <canvas ref={canvasRef} className="h-full w-full block" />
      {theme !== 'f1_velocity' && theme !== 'manga_morning' && (
        <div
          className="absolute inset-0"
          style={{
            background:
              'radial-gradient(circle at 50% 20%, transparent 38%, rgba(4,6,12,0.52) 100%)',
          }}
        />
      )}
    </div>
  );
}
