import { useState } from 'react';

interface DriverAvatarProps {
  src?: string | null;
  name?: string;
  tla?: string;
  teamColour?: string;
  size?: 'xs' | 'sm' | 'md' | 'lg' | 'hero';
  className?: string;
}

const AVATAR_SIZES = {
  xs: 'h-6 w-6 text-[9px]',
  sm: 'h-8 w-8 text-[10px]',
  md: 'h-11 w-11 text-xs',
  lg: 'h-16 w-16 text-sm',
  hero: 'h-24 w-24 text-lg',
};

function normalizeHex(colour?: string): string {
  if (!colour) return '#E10600';
  return colour.startsWith('#') ? colour : `#${colour}`;
}

export function DriverAvatar({
  src,
  name,
  tla = 'F1',
  teamColour,
  size = 'sm',
  className = '',
}: DriverAvatarProps) {
  const [failed, setFailed] = useState(false);
  const col = normalizeHex(teamColour);

  return (
    <div
      className={`relative shrink-0 overflow-hidden rounded-full border border-white/20 bg-white/[0.06] shadow-inner ${AVATAR_SIZES[size]} ${className}`}
      style={{
        boxShadow: `0 0 0 1px ${col}55, inset 0 1px 0 rgba(255,255,255,0.22)`,
        background: `radial-gradient(circle at 50% 25%, ${col}35, rgba(12,16,26,0.9) 78%)`,
      }}
    >
      {src && !failed ? (
        <img
          src={src}
          alt={name || tla}
          loading="lazy"
          referrerPolicy="no-referrer"
          onError={() => setFailed(true)}
          className="h-full w-full object-cover object-top scale-110"
        />
      ) : (
        <span className="flex h-full w-full items-center justify-center font-mono-num font-bold tracking-tight text-white">
          {tla.slice(0, 3)}
        </span>
      )}
    </div>
  );
}

interface TeamLogoProps {
  src?: string | null;
  teamName?: string;
  teamColour?: string;
  size?: 'xs' | 'sm' | 'md' | 'lg';
  className?: string;
}

const LOGO_SIZES = {
  xs: 'h-4 w-4',
  sm: 'h-5 w-5',
  md: 'h-7 w-7',
  lg: 'h-9 w-9',
};

export function TeamLogo({
  src,
  teamName = 'F1 Team',
  teamColour,
  size = 'sm',
  className = '',
}: TeamLogoProps) {
  const [failed, setFailed] = useState(false);
  const col = normalizeHex(teamColour);

  if (!src || failed) {
    return (
      <span
        title={teamName}
        className={`inline-flex shrink-0 items-center justify-center rounded-md border border-white/15 bg-white/[0.06] font-mono-num text-[9px] font-bold text-white/90 ${LOGO_SIZES[size]} ${className}`}
        style={{ boxShadow: `inset 0 1px 0 rgba(255,255,255,0.2), 0 0 8px ${col}33` }}
      >
        {teamName.slice(0, 2).toUpperCase()}
      </span>
    );
  }

  return (
    <img
      src={src}
      alt={teamName}
      title={teamName}
      loading="lazy"
      referrerPolicy="no-referrer"
      onError={() => setFailed(true)}
      className={`shrink-0 object-contain drop-shadow-[0_1px_4px_rgba(0,0,0,0.65)] ${LOGO_SIZES[size]} ${className}`}
    />
  );
}

export function DotMatrixPulse({ active = true }: { active?: boolean }) {
  return (
    <span className="inline-grid grid-cols-3 gap-[2px]" aria-hidden="true">
      {[0, 1, 2, 3, 4, 5, 6, 7, 8].map((i) => (
        <span
          key={i}
          className={`h-[3px] w-[3px] rounded-full ${
            active
              ? i % 2 === 0
                ? 'bg-[#E10600] animate-pulse'
                : 'bg-white/75'
              : 'bg-white/25'
          }`}
          style={active ? { animationDelay: `${i * 95}ms` } : undefined}
        />
      ))}
    </span>
  );
}
