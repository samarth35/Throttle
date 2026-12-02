import { useEffect, useRef } from 'react';
import type { BackdropTheme } from '../hooks/useAppearanceSettings';

interface AmbientBackdropProps {
  theme: BackdropTheme;
  intensity: number;
  motion: boolean;
}

type NeonTheme = Exclude<BackdropTheme, 'washi_papercraft'>;

const NEON_PALETTES: Record<
  NeonTheme,
  { base: [string, string, string]; ribbons: string[]; bokeh: string[] }
> = {
  yas_twilight: {
    base: ['#060813', '#0D0B1E', '#05070D'],
    ribbons: ['#E10600', '#EC4899', '#6366F1', '#06B6D4', '#F59E0B'],
    bokeh: ['rgba(236,72,153,0.22)', 'rgba(99,102,241,0.24)', 'rgba(245,158,11,0.18)', 'rgba(34,211,238,0.18)'],
  },
  carbon_aero: {
    base: ['#04070B', '#08131E', '#04060A'],
    ribbons: ['#06B6D4', '#3B82F6', '#10B981', '#6366F1', '#E2E8F0'],
    bokeh: ['rgba(6,182,212,0.22)', 'rgba(59,130,246,0.20)', 'rgba(16,185,129,0.16)'],
  },
  monza_crimson: {
    base: ['#0B0406', '#1A060B', '#060508'],
    ribbons: ['#E10600', '#FF3B30', '#F59E0B', '#FB7185', '#F97316'],
    bokeh: ['rgba(225,6,0,0.26)', 'rgba(245,158,11,0.20)', 'rgba(251,113,133,0.18)'],
  },
  silverstone_mist: {
    base: ['#06080E', '#0F1524', '#06070B'],
    ribbons: ['#38BDF8', '#A855F7', '#F472B6', '#2DD4BF', '#818CF8'],
    bokeh: ['rgba(168,85,247,0.22)', 'rgba(56,189,248,0.20)', 'rgba(45,212,191,0.18)'],
  },
};

function createWashiPattern(ctx: CanvasRenderingContext2D): CanvasPattern | null {
  const tile = document.createElement('canvas');
  tile.width = 128;
  tile.height = 128;
  const tctx = tile.getContext('2d');
  if (!tctx) return null;

  // Handmade washi paper speckles & delicate translucent cellulose fibers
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

    // Origami crane/kirigami & sakura cutouts for papercraft mode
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

    const neonPalette = theme !== 'washi_papercraft' ? NEON_PALETTES[theme] : NEON_PALETTES.yas_twilight;
    const neonParticles = Array.from({ length: 24 }, (_, i) => ({
      x: ((i * 73) % 100) / 100,
      y: ((i * 41) % 100) / 100,
      r: 36 + (i % 6) * 28,
      speedX: (i % 2 === 0 ? 1 : -1) * (0.008 + (i % 5) * 0.004),
      speedY: (i % 3 === 0 ? 1 : -1) * (0.006 + (i % 4) * 0.003),
      color: neonPalette.bokeh[i % neonPalette.bokeh.length],
    }));

    let rafId = 0;
    const t0 = performance.now();

    const drawPapercraft = (w: number, h: number, t: number, alphaScale: number) => {
      pointer.x += (pointer.tx - pointer.x) * 0.04;
      pointer.y += (pointer.ty - pointer.y) * 0.04;

      // 1. Backlit Washi Twilight Sky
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

      // Warm backlit lantern glow behind the horizon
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

      // Cut-paper Vermilion Sun Disc with soft physical shadow & crisp paper rim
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

      // 2. Six Layered Kirigami / Washi Paper Ridges & Seigaiha Waves
      const layers = [
        {
          baseY: 0.43,
          amp: 0.085,
          freq: 1.6,
          speed: 0.28,
          parallax: 10,
          fujiPeak: true,
          topCol: '#7B3E4B',
          botCol: '#4B283A',
          rim: 'rgba(255, 224, 196, 0.26)',
        },
        {
          baseY: 0.53,
          amp: 0.06,
          freq: 2.3,
          speed: 0.42,
          parallax: 18,
          fujiPeak: false,
          topCol: '#56344E',
          botCol: '#36233B',
          rim: 'rgba(255, 220, 195, 0.24)',
        },
        {
          baseY: 0.62,
          amp: 0.048,
          freq: 3.1,
          speed: 0.62,
          parallax: 26,
          fujiPeak: false,
          topCol: '#393354',
          botCol: '#242340',
          rim: 'rgba(245, 222, 205, 0.22)',
        },
        {
          baseY: 0.72,
          amp: 0.04,
          freq: 3.9,
          speed: 0.85,
          parallax: 36,
          fujiPeak: false,
          topCol: '#272C49',
          botCol: '#191D34',
          rim: 'rgba(226, 232, 240, 0.20)',
        },
        {
          baseY: 0.82,
          amp: 0.032,
          freq: 4.8,
          speed: 1.08,
          parallax: 48,
          fujiPeak: false,
          topCol: '#192038',
          botCol: '#101526',
          rim: 'rgba(226, 232, 240, 0.18)',
        },
        {
          baseY: 0.91,
          amp: 0.025,
          freq: 5.5,
          speed: 1.32,
          parallax: 60,
          fujiPeak: false,
          topCol: '#0E1322',
          botCol: '#070A12',
          rim: 'rgba(255, 255, 255, 0.15)',
        },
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

          // Iconic Fuji silhouette centered left-of-sun on furthest ridge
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

        // Physical paper diorama shadow cast upward onto backdrop
        ctx.shadowColor = 'rgba(5, 6, 14, 0.58)';
        ctx.shadowBlur = 24;
        ctx.shadowOffsetY = -7;

        const fillGrad = ctx.createLinearGradient(0, h * (layer.baseY - 0.18), 0, h);
        fillGrad.addColorStop(0, layer.topCol);
        fillGrad.addColorStop(1, layer.botCol);
        ctx.fillStyle = fillGrad;
        ctx.globalAlpha = Math.min(1, 0.96 * alphaScale + 0.1);
        ctx.fill();

        // Crisp backlit cut-paper top rim edge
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

      // 3. Drifting Origami Cranes & Kirigami Sakura Motifs
      for (const item of origamiItems) {
        const ox = (((item.x + t * item.speedX) % 1.14) - 0.07) * w + pointer.x * 24;
        const oy =
          item.y * h +
          Math.sin(t * 1.4 + item.phase) * item.bobAmp +
          pointer.y * 14;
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
          // Left folded wing (lighter facet)
          ctx.fillStyle = item.tint;
          ctx.beginPath();
          ctx.moveTo(-s * 1.1, 0);
          ctx.lineTo(0, -s * 0.35 * flap);
          ctx.lineTo(s * 0.35, s * 0.25);
          ctx.closePath();
          ctx.fill();

          // Right folded wing (shaded facet for true origami depth)
          ctx.fillStyle = 'rgba(20, 22, 38, 0.36)';
          ctx.beginPath();
          ctx.moveTo(0, -s * 0.35 * flap);
          ctx.lineTo(s * 1.15, -s * 0.15);
          ctx.lineTo(s * 0.35, s * 0.25);
          ctx.closePath();
          ctx.fill();

          // Fold spine highlight
          ctx.shadowBlur = 0;
          ctx.strokeStyle = 'rgba(255,255,255,0.45)';
          ctx.lineWidth = 0.9;
          ctx.beginPath();
          ctx.moveTo(-s * 1.1, 0);
          ctx.lineTo(0, -s * 0.35 * flap);
          ctx.lineTo(s * 1.15, -s * 0.15);
          ctx.stroke();
        } else {
          // Cut-paper sakura diamond petal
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

      // 4. Subtle Washi Paper Fiber Texture Overlay
      if (washiPattern) {
        ctx.save();
        ctx.globalCompositeOperation = 'overlay';
        ctx.globalAlpha = 0.65;
        ctx.fillStyle = washiPattern;
        ctx.fillRect(0, 0, w, h);
        ctx.restore();
      }
    };

    const drawNeon = (w: number, h: number, t: number, alphaScale: number) => {
      const bgGrad = ctx.createLinearGradient(0, 0, w, h);
      bgGrad.addColorStop(0, neonPalette.base[0]);
      bgGrad.addColorStop(0.5, neonPalette.base[1]);
      bgGrad.addColorStop(1, neonPalette.base[2]);
      ctx.globalCompositeOperation = 'source-over';
      ctx.globalAlpha = 1;
      ctx.fillStyle = bgGrad;
      ctx.fillRect(0, 0, w, h);

      ctx.globalCompositeOperation = 'screen';

      for (const p of neonParticles) {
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

      neonPalette.ribbons.forEach((col, rIdx) => {
        const yCenter = h * (0.18 + rIdx * 0.16);
        const amp = h * (0.09 + (rIdx % 3) * 0.035);
        const freq = 0.0022 + rIdx * 0.00045;
        const phase = t * (1.2 + rIdx * 0.25) + rIdx * 1.4;

        const grad = ctx.createLinearGradient(0, yCenter - amp, w, yCenter + amp);
        grad.addColorStop(0, 'rgba(0,0,0,0)');
        grad.addColorStop(0.22, col);
        grad.addColorStop(0.78, neonPalette.ribbons[(rIdx + 1) % neonPalette.ribbons.length]);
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
        ctx.strokeStyle = neonPalette.ribbons[s % neonPalette.ribbons.length];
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

      const t = motion ? (now - t0) * 0.00035 : 2.1;
      const alphaScale = Math.max(0.25, Math.min(1.45, intensity));

      if (theme === 'washi_papercraft') {
        drawPapercraft(w, h, t, alphaScale);
      } else {
        drawNeon(w, h, t, alphaScale);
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
