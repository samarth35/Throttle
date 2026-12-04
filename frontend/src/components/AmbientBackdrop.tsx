import { useEffect, useRef } from 'react';
import type { BackdropTheme } from '../hooks/useAppearanceSettings';

interface AmbientBackdropProps {
  theme: BackdropTheme;
  intensity: number;
  motion: boolean;
}

const MONZA_PALETTE = {
  base: ['#0B0406', '#1A060B', '#060508'] as [string, string, string],
  ribbons: ['#E10600', '#FF3B30', '#F59E0B', '#FB7185', '#F97316'],
  bokeh: ['rgba(225,6,0,0.26)', 'rgba(245,158,11,0.20)', 'rgba(251,113,133,0.18)'],
};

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

export function AmbientBackdrop({ theme, intensity, motion }: AmbientBackdropProps) {
  const canvasRef = useRef<HTMLCanvasElement | null>(null);

  useEffect(() => {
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

    const drawF1Velocity = (w: number, h: number, t: number, dtSec: number, alphaScale: number) => {
      pointer.x += (pointer.tx - pointer.x) * 0.05;
      pointer.y += (pointer.ty - pointer.y) * 0.05;

      // 1. Deep Carbon Night Sky + Yas Twilight Stadium Floodlight Blooms
      const sky = ctx.createLinearGradient(0, 0, w, h);
      sky.addColorStop(0, '#04060B');
      sky.addColorStop(0.5, '#090E1D');
      sky.addColorStop(1, '#05070E');
      ctx.globalCompositeOperation = 'source-over';
      ctx.globalAlpha = 1;
      ctx.fillStyle = sky;
      ctx.fillRect(0, 0, w, h);

      ctx.globalCompositeOperation = 'screen';
      const blooms = [
        { cx: w * 0.18 + pointer.x * 22, cy: h * 0.22 + pointer.y * 16, r: w * 0.36, col: 'rgba(225, 6, 0, 0.16)' },
        { cx: w * 0.82 - pointer.x * 20, cy: h * 0.28 + pointer.y * 18, r: w * 0.34, col: 'rgba(34, 211, 238, 0.13)' },
        { cx: w * 0.52 + pointer.x * 14, cy: h * 0.82 - pointer.y * 14, r: w * 0.42, col: 'rgba(255, 128, 0, 0.12)' },
      ];
      for (const b of blooms) {
        const g = ctx.createRadialGradient(b.cx, b.cy, 0, b.cx, b.cy, b.r);
        g.addColorStop(0, b.col);
        g.addColorStop(1, 'rgba(0,0,0,0)');
        ctx.globalAlpha = alphaScale;
        ctx.fillStyle = g;
        ctx.beginPath();
        ctx.arc(b.cx, b.cy, b.r, 0, Math.PI * 2);
        ctx.fill();
      }

      // 2. Flowing CFD Wind-Tunnel Aero Streamlines across screen
      for (let i = 0; i < 18; i++) {
        const yBase = h * (0.08 + (i / 18) * 0.84);
        const drift = t * (2.6 + (i % 5) * 0.55) + i * 0.9;
        const hue = i % 3 === 0 ? '#E10600' : i % 3 === 1 ? '#22D3EE' : '#FF8000';
        ctx.globalAlpha = (0.045 + (i % 3) * 0.02) * alphaScale;
        ctx.strokeStyle = hue;
        ctx.lineWidth = i % 4 === 0 ? 1.4 : 0.8;
        ctx.beginPath();
        for (let x = -30; x <= w + 30; x += 48) {
          const wave =
            Math.sin(x * 0.0036 - drift) * 18 +
            Math.cos(x * 0.0018 + drift * 0.65) * 10 +
            pointer.y * 14;
          if (x === -30) ctx.moveTo(x, yBase + wave);
          else ctx.lineTo(x, yBase + wave);
        }
        ctx.stroke();
      }

      // 3. Sweeping Grand Prix Track Tarmac & Apex Kerbs
      const steps = 180;
      const samples: CircuitSample[] = [];
      for (let i = 0; i <= steps; i++) {
        samples.push(sampleGrandPrixCircuit(i / steps, w, h, pointer.x, pointer.y));
      }

      ctx.save();
      ctx.globalCompositeOperation = 'source-over';
      ctx.lineCap = 'round';
      ctx.lineJoin = 'round';

      // Wide subtle tarmac shadow ribbon
      ctx.beginPath();
      samples.forEach((s, idx) => (idx === 0 ? ctx.moveTo(s.x, s.y) : ctx.lineTo(s.x, s.y)));
      ctx.closePath();
      ctx.strokeStyle = `rgba(255, 255, 255, ${0.038 * alphaScale})`;
      ctx.lineWidth = 34;
      ctx.stroke();

      // Inner racing line
      ctx.strokeStyle = `rgba(255, 255, 255, ${0.14 * alphaScale})`;
      ctx.lineWidth = 1.6;
      ctx.stroke();

      // Glowing red/white FIA apex kerbs on tight turns
      for (let i = 0; i < steps; i++) {
        const s = samples[i];
        if (s.curv < 0.38) continue;
        const nx = -s.ty;
        const ny = s.tx;
        const kx = s.x + nx * 19;
        const ky = s.y + ny * 19;
        ctx.fillStyle = i % 2 === 0 ? `rgba(225, 6, 0, ${0.55 * alphaScale})` : `rgba(255, 255, 255, ${0.48 * alphaScale})`;
        ctx.beginPath();
        ctx.arc(kx, ky, 2.2, 0, Math.PI * 2);
        ctx.fill();
      }
      ctx.restore();

      // 4. Advance & Draw 3 Sculpted F1 Cars + Slipstream Light Trails + Titanium Sparks
      ctx.globalCompositeOperation = 'screen';
      for (const car of cars) {
        const head = sampleGrandPrixCircuit(car.progress, w, h, pointer.x, pointer.y);
        if (motion) {
          const paceMult = 1.25 - 0.55 * head.curv;
          car.progress = (car.progress + car.speed * paceMult * dtSec) % 1;

          // Emit occasional titanium floor sparks on fast straights / compression zones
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

        // Trailing telemetry light-ribbon behind each car
        const trailLen = 32;
        for (let k = 0; k < trailLen; k++) {
          const u0 = (car.progress - (k / trailLen) * 0.085 + 1) % 1;
          const u1 = (car.progress - ((k + 1) / trailLen) * 0.085 + 1) % 1;
          const p0 = sampleGrandPrixCircuit(u0, w, h, pointer.x, pointer.y);
          const p1 = sampleGrandPrixCircuit(u1, w, h, pointer.x, pointer.y);
          const fade = Math.pow(1 - k / trailLen, 1.6);
          ctx.globalAlpha = fade * 0.65 * alphaScale;
          ctx.strokeStyle = car.color;
          ctx.lineWidth = 3.6 * fade + 0.6;
          ctx.beginPath();
          ctx.moveTo(p0.x, p0.y);
          ctx.lineTo(p1.x, p1.y);
          ctx.stroke();
        }

        const current = sampleGrandPrixCircuit(car.progress, w, h, pointer.x, pointer.y);
        const angle = Math.atan2(current.ty, current.tx);
        ctx.globalCompositeOperation = 'source-over';
        ctx.globalAlpha = Math.min(1, 0.94 * alphaScale);
        drawF1CarSilhouette(ctx, current.x, current.y, angle, car.color, current.curv, car.scale);
        ctx.globalCompositeOperation = 'screen';
      }

      // 5. Render Titanium Skid-Block Sparks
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
      } else if (theme === 'monza_crimson') {
        drawMonza(w, h, t, alphaScale);
      } else {
        drawF1Velocity(w, h, t, dtSec, alphaScale);
      }

      if (motion) {
        rafId = requestAnimationFrame(drawFrame);
      }
    };

    rafId = requestAnimationFrame(drawFrame);
    return () => {
      cancelAnimationFrame(rafId);
      window.removeEventListener('mousemove', onPointerMove);
    };
  }, [theme, intensity, motion]);

  return (
    <div aria-hidden="true" className="pointer-events-none fixed inset-0 -z-10 overflow-hidden">
      <canvas ref={canvasRef} className="h-full w-full block" />
      <div
        className="absolute inset-0"
        style={{
          background:
            'radial-gradient(circle at 50% 20%, transparent 38%, rgba(4,6,12,0.52) 100%)',
        }}
      />
    </div>
  );
}
