import { useState } from 'react';
import { ChevronDown, ChevronUp, Gauge, Sparkles, Zap } from 'lucide-react';
import type { LeaderboardEntry, LiveSnapshot, SessionSectorBest, SpeedTrapEntry } from '../types/f1';
import { DriverAvatar, TeamLogo } from './F1Media';

interface SpeedAndSectorsBarProps {
  snapshot: LiveSnapshot | null;
  leaderboard: LeaderboardEntry[];
  onSelectDriver: (racingNumber: string) => void;
}

function parseSec(val?: string): number {
  if (!val || val === '--') return Infinity;
  const n = Number(val);
  return Number.isFinite(n) && n > 5 ? n : Infinity;
}

function computeFallbackSectors(leaderboard: LeaderboardEntry[]): SessionSectorBest[] {
  return [0, 1, 2].map((idx) => {
    const rows = leaderboard
      .map((row) => {
        const rawVal = row.best_sectors?.[idx] && row.best_sectors[idx] !== '--'
          ? row.best_sectors[idx]
          : row.sectors?.[idx]?.value;
        const parsed = parseSec(rawVal);
        return { row, parsed, value: rawVal || '--' };
      })
      .filter((x) => Number.isFinite(x.parsed))
      .sort((a, b) => a.parsed - b.parsed);

    const bestT = rows[0]?.parsed ?? Infinity;
    const top5 = rows.slice(0, 5).map((r) => ({
      racing_number: r.row.racing_number,
      tla: r.row.tla,
      full_name: r.row.full_name,
      team_name: r.row.team_name,
      team_colour: r.row.team_colour,
      headshot_url: r.row.headshot_url,
      team_logo: r.row.team_logo,
      position: r.row.position,
      value: r.parsed.toFixed(3),
      delta: r.parsed === bestT ? '0.000' : `+${(r.parsed - bestT).toFixed(3)}`,
    }));

    return {
      sector: idx + 1,
      best: top5[0] || null,
      top5,
    };
  });
}

function fmtIdealLap(sectors: SessionSectorBest[]): string {
  const vals = sectors.map((s) => parseSec(s.best?.value));
  if (vals.some((v) => !Number.isFinite(v))) return '--';
  const sum = vals[0] + vals[1] + vals[2];
  const mins = Math.floor(sum / 60);
  const rem = (sum - mins * 60).toFixed(3).padStart(6, '0');
  return `${mins}:${rem}`;
}

export function SpeedAndSectorsBar({ snapshot, leaderboard, onSelectDriver }: SpeedAndSectorsBarProps) {
  const [expanded, setExpanded] = useState(false);
  const [trapKey, setTrapKey] = useState<'ST' | 'FL' | 'I1' | 'I2'>('ST');

  if (!leaderboard.length) return null;

  const sectors = snapshot?.session_bests?.sectors?.length === 3
    ? snapshot.session_bests.sectors
    : computeFallbackSectors(leaderboard);

  const idealLap = snapshot?.session_bests?.ideal_lap && snapshot.session_bests.ideal_lap !== '--'
    ? snapshot.session_bests.ideal_lap
    : fmtIdealLap(sectors);

  const trapsMap = snapshot?.session_bests?.speed_traps || {};
  const fallbackSpeedTop: SpeedTrapEntry[] = [...leaderboard]
    .filter((d) => Number(d.best_speeds?.[trapKey] ?? (trapKey === 'ST' ? d.speed_trap : 0)) > 0)
    .map((d) => ({
      racing_number: d.racing_number,
      tla: d.tla,
      full_name: d.full_name,
      team_name: d.team_name,
      team_colour: d.team_colour,
      headshot_url: d.headshot_url,
      team_logo: d.team_logo,
      position: d.position,
      speed: Number(d.best_speeds?.[trapKey] ?? d.speed_trap) || 0,
    }))
    .sort((a, b) => b.speed - a.speed)
    .slice(0, 8);

  const activeTraps = trapsMap[trapKey]?.length ? trapsMap[trapKey] : fallbackSpeedTop;
  const stHero = trapsMap.ST?.[0] || fallbackSpeedTop[0];
  const maxSpeed = Math.max(300, Number(activeTraps[0]?.speed || 340));

  return (
    <section className="liquid-surface rounded-3xl overflow-hidden">
      {/* Compact Header Strip (always visible; acts as retracted summary bar) */}
      <div className="flex flex-wrap items-center justify-between gap-3 px-5 py-3.5">
        <div className="flex flex-wrap items-center gap-3">
          <div className="flex items-center gap-2">
            <Zap className="h-4 w-4 text-fuchsia-300" />
            <h2 className="font-display text-sm font-bold text-white">Fastest sectors and speed traps</h2>
          </div>

          <div className="flex flex-wrap items-center gap-2">
            {sectors.map(({ sector, best }) => {
              const col = best?.team_colour
                ? best.team_colour.startsWith('#')
                  ? best.team_colour
                  : `#${best.team_colour}`
                : '#A855F7';
              return (
                <button
                  key={sector}
                  type="button"
                  onClick={() => best && onSelectDriver(best.racing_number)}
                  className="rim-chip flex items-center gap-2 rounded-full px-3 py-1 text-xs hover:bg-white/[0.08] transition-colors"
                >
                  <span className="font-mono-num font-bold text-fuchsia-300">S{sector}</span>
                  <span className="h-2 w-2 rounded-full" style={{ backgroundColor: col }} />
                  <span className="font-semibold text-white">{best?.tla || '--'}</span>
                  <span className="font-mono-num text-white/80">{best?.value || '--'}</span>
                </button>
              );
            })}

            {idealLap !== '--' && (
              <div className="rim-chip flex items-center gap-1.5 rounded-full px-3 py-1 text-xs">
                <Sparkles className="h-3 w-3 text-purple-300" />
                <span className="text-white/60">Ideal</span>
                <span className="font-mono-num font-bold text-purple-200">{idealLap}</span>
              </div>
            )}

            {stHero && (
              <button
                type="button"
                onClick={() => onSelectDriver(stHero.racing_number)}
                className="rim-chip hidden md:flex items-center gap-1.5 rounded-full px-3 py-1 text-xs hover:bg-white/[0.08]"
              >
                <Gauge className="h-3 w-3 text-cyan-300" />
                <span className="font-semibold text-white">{stHero.tla}</span>
                <span className="font-mono-num font-bold text-cyan-200">{stHero.speed} km/h</span>
              </button>
            )}
          </div>
        </div>

        <button
          type="button"
          aria-expanded={expanded}
          onClick={() => setExpanded((prev) => !prev)}
          className="rim-chip flex items-center gap-1.5 rounded-full px-3.5 py-1.5 text-xs font-semibold text-white hover:bg-white/[0.1] transition-colors"
        >
          <span>{expanded ? 'Retract' : 'Expand breakdown'}</span>
          {expanded ? <ChevronUp className="h-3.5 w-3.5" /> : <ChevronDown className="h-3.5 w-3.5" />}
        </button>
      </div>

      {/* Expanded Sector Top-5 + Multi-Point Speed Traps */}
      {expanded && (
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-5 border-t border-white/10 p-5">
          {/* Session Best Sectors S1 / S2 / S3 Top 5 */}
          <div className="lg:col-span-7 grid grid-cols-1 sm:grid-cols-3 divide-y sm:divide-y-0 sm:divide-x divide-white/10">
            {sectors.map(({ sector, top5 }) => (
              <div key={sector} className="py-2 sm:py-0 sm:px-4 first:pl-0 last:pr-0 space-y-2.5">
                <div className="flex items-center justify-between">
                  <span className="text-xs font-mono-num font-bold text-fuchsia-300">Sector {sector}</span>
                  <span className="text-[11px] text-white/45">Session bests</span>
                </div>

                {top5.length === 0 ? (
                  <div className="py-3 text-xs text-white/40">No timed sectors yet</div>
                ) : (
                  <div className="space-y-1.5">
                    {top5.map((entry, idx) => {
                      const col = entry.team_colour.startsWith('#')
                        ? entry.team_colour
                        : `#${entry.team_colour}`;
                      const isPurple = idx === 0;
                      return (
                        <button
                          key={`${sector}-${entry.racing_number}`}
                          type="button"
                          onClick={() => onSelectDriver(entry.racing_number)}
                          className={`w-full flex items-center justify-between gap-2 rounded-xl px-2 py-1.5 text-left transition-colors ${
                            isPurple
                              ? 'bg-fuchsia-500/15 border border-fuchsia-400/30'
                              : 'hover:bg-white/[0.05]'
                          }`}
                        >
                          <div className="flex items-center gap-2 min-w-0">
                            <span className="font-mono-num text-[11px] font-bold text-white/45 w-3">
                              {idx + 1}
                            </span>
                            <DriverAvatar
                              src={entry.headshot_url}
                              name={entry.full_name}
                              tla={entry.tla}
                              teamColour={col}
                              size="xs"
                            />
                            <span className="font-mono-num text-xs font-bold text-white truncate">
                              {entry.tla}
                            </span>
                            {isPurple && (
                              <TeamLogo
                                src={entry.team_logo}
                                teamName={entry.team_name}
                                teamColour={col}
                                size="xs"
                              />
                            )}
                          </div>
                          <div className="text-right shrink-0">
                            <div
                              className={`font-mono-num text-xs font-bold ${
                                isPurple ? 'text-fuchsia-200' : 'text-white/90'
                              }`}
                            >
                              {entry.value}
                            </div>
                            {!isPurple && (
                              <div className="font-mono-num text-[10px] text-white/45">{entry.delta}</div>
                            )}
                          </div>
                        </button>
                      );
                    })}
                  </div>
                )}
              </div>
            ))}
          </div>

          {/* Multi-Trap Speed Leaderboard */}
          <div className="lg:col-span-5 lg:border-l lg:border-white/10 lg:pl-5 space-y-3">
            <div className="flex items-center justify-between gap-2">
              <div className="flex items-center gap-2">
                <Gauge className="h-4 w-4 text-cyan-300" />
                <span className="font-display text-xs font-bold text-white">Speed traps (km/h)</span>
              </div>

              <div className="flex items-center gap-1 rounded-full bg-white/[0.06] p-0.5">
                {(['ST', 'FL', 'I1', 'I2'] as const).map((k) => (
                  <button
                    key={k}
                    type="button"
                    onClick={() => setTrapKey(k)}
                    className={`rounded-full px-2.5 py-0.5 font-mono-num text-[11px] font-semibold transition-colors ${
                      trapKey === k ? 'bg-cyan-400 text-black' : 'text-white/65 hover:text-white'
                    }`}
                  >
                    {k}
                  </button>
                ))}
              </div>
            </div>

            <div className="space-y-1.5">
              {activeTraps.length === 0 ? (
                <div className="py-4 text-center text-xs text-white/45">
                  Waiting for {trapKey} speed trap samples...
                </div>
              ) : (
                activeTraps.map((d, idx) => {
                  const col = d.team_colour.startsWith('#') ? d.team_colour : `#${d.team_colour}`;
                  const pct = Math.max(25, (d.speed / maxSpeed) * 100);
                  return (
                    <button
                      key={`${trapKey}-${d.racing_number}`}
                      type="button"
                      onClick={() => onSelectDriver(d.racing_number)}
                      className="w-full flex items-center gap-3 rounded-xl px-2 py-1 hover:bg-white/[0.05] text-left transition-colors"
                    >
                      <span className="font-mono-num text-xs font-bold text-white/50 w-4">{idx + 1}</span>
                      <DriverAvatar
                        src={d.headshot_url}
                        name={d.full_name}
                        tla={d.tla}
                        teamColour={col}
                        size="xs"
                      />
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
                        {d.speed} km/h
                      </span>
                    </button>
                  );
                })
              )}
            </div>
          </div>
        </div>
      )}
    </section>
  );
}
