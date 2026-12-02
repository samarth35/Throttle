import { Gauge, Zap } from 'lucide-react';
import type { LeaderboardEntry } from '../types/f1';
import { DriverAvatar, TeamLogo } from './F1Media';

interface SpeedAndSectorsBarProps {
  leaderboard: LeaderboardEntry[];
  onSelectDriver: (racingNumber: string) => void;
}

function parseSec(val?: string): number {
  if (!val || val === '--') return Infinity;
  const n = Number(val);
  return Number.isFinite(n) ? n : Infinity;
}

export function SpeedAndSectorsBar({ leaderboard, onSelectDriver }: SpeedAndSectorsBarProps) {
  if (!leaderboard.length) return null;

  const bestSectors = [0, 1, 2].map((idx) => {
    let best: LeaderboardEntry | null = null;
    let bestVal = Infinity;
    for (const row of leaderboard) {
      const sec = row.sectors?.[idx];
      if (!sec) continue;
      if (sec.overall_fastest) {
        return { sector: idx + 1, driver: row, value: sec.value };
      }
      const parsed = parseSec(sec.value);
      if (parsed < bestVal) {
        bestVal = parsed;
        best = row;
      }
    }
    return { sector: idx + 1, driver: best, value: best?.sectors?.[idx]?.value || '--' };
  });

  const speedTop = [...leaderboard]
    .filter((d) => Number(d.speed_trap) > 0)
    .sort((a, b) => Number(b.speed_trap) - Number(a.speed_trap))
    .slice(0, 5);
  const maxSpeed = Math.max(300, Number(speedTop[0]?.speed_trap || 340));

  return (
    <div className="grid grid-cols-1 lg:grid-cols-12 gap-4">
      <div className="lg:col-span-6 liquid-surface rounded-3xl p-5">
        <div className="flex items-center justify-between mb-3">
          <div className="flex items-center gap-2">
            <Zap className="h-4 w-4 text-fuchsia-300" />
            <h2 className="font-display text-sm font-bold text-white">Fastest sectors</h2>
          </div>
          <span className="text-xs font-mono-num text-white/50">S1 / S2 / S3</span>
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-3 divide-y sm:divide-y-0 sm:divide-x divide-white/10">
          {bestSectors.map(({ sector, driver, value }) => {
            const col = driver?.team_colour
              ? driver.team_colour.startsWith('#')
                ? driver.team_colour
                : `#${driver.team_colour}`
              : '#A855F7';
            return (
              <button
                key={sector}
                type="button"
                onClick={() => driver && onSelectDriver(driver.racing_number)}
                className="flex flex-col gap-2 py-2 sm:px-3 first:pl-0 last:pr-0 text-left hover:bg-white/[0.03] rounded-xl transition-colors"
              >
                <div className="flex items-center justify-between">
                  <span className="text-xs font-mono-num font-bold text-fuchsia-300">Sector {sector}</span>
                  {driver && (
                    <TeamLogo src={driver.team_logo} teamName={driver.team_name} teamColour={col} size="xs" />
                  )}
                </div>

                <div className="flex items-center gap-2.5">
                  {driver && (
                    <DriverAvatar
                      src={driver.headshot_url}
                      name={driver.full_name}
                      tla={driver.tla}
                      teamColour={col}
                      size="sm"
                    />
                  )}
                  <div className="min-w-0">
                    <div className="font-mono-num text-sm font-bold text-white">{value}</div>
                    <div className="text-xs font-medium text-white/65 truncate">
                      {driver?.tla || '--'} · P{driver?.position ?? '-'}
                    </div>
                  </div>
                </div>
              </button>
            );
          })}
        </div>
      </div>

      <div className="lg:col-span-6 liquid-surface rounded-3xl p-5">
        <div className="flex items-center justify-between mb-3">
          <div className="flex items-center gap-2">
            <Gauge className="h-4 w-4 text-cyan-300" />
            <h2 className="font-display text-sm font-bold text-white">Speed traps</h2>
          </div>
          <span className="text-xs font-mono-num text-cyan-300/80">km/h peak</span>
        </div>

        <div className="space-y-2">
          {speedTop.length === 0 ? (
            <div className="py-4 text-center text-xs text-white/45">Waiting for speed trap samples...</div>
          ) : (
            speedTop.map((d, idx) => {
              const col = d.team_colour.startsWith('#') ? d.team_colour : `#${d.team_colour}`;
              const spd = Number(d.speed_trap) || 0;
              const pct = Math.max(25, (spd / maxSpeed) * 100);
              return (
                <button
                  key={d.racing_number}
                  type="button"
                  onClick={() => onSelectDriver(d.racing_number)}
                  className="w-full flex items-center gap-3 rounded-xl px-2 py-1 hover:bg-white/[0.05] text-left transition-colors"
                >
                  <span className="font-mono-num text-xs font-bold text-white/50 w-4">{idx + 1}</span>
                  <DriverAvatar src={d.headshot_url} name={d.full_name} tla={d.tla} teamColour={col} size="xs" />
                  <span className="font-mono-num text-xs font-bold text-white w-10">{d.tla}</span>
                  <div className="flex-1 h-2 rounded-full bg-white/10 overflow-hidden">
                    <div
                      className="h-full rounded-full transition-[width] duration-300"
                      style={{
                        width: `${pct}%`,
                        background: `linear-gradient(90deg, ${col}, #22D3EE)`,
                      }}
                    />
                  </div>
                  <span className="font-mono-num text-xs font-bold text-cyan-200 w-16 text-right">
                    {spd} km/h
                  </span>
                </button>
              );
            })
          )}
        </div>
      </div>
    </div>
  );
}
