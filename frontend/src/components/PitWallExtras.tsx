import { useState } from 'react';
import { ChevronDown, ChevronUp, CloudRain, Compass, Navigation, Swords, Timer } from 'lucide-react';
import type { LeaderboardEntry, LiveSnapshot } from '../types/f1';
import { DriverAvatar } from './F1Media';

interface PitWallExtrasProps {
  snapshot: LiveSnapshot | null;
  onCompareDrivers: (drivers: string[]) => void;
}

function parseIntervalSec(val?: string): number | null {
  if (!val || val === '--') return null;
  const cleaned = val.trim().replace(/^\+/, '');
  if (!cleaned || cleaned.includes('L') || cleaned === 'LEADER') return null;
  const n = Number(cleaned);
  return Number.isFinite(n) && n >= 0 ? n : null;
}

export function PitWallExtras({ snapshot, onCompareDrivers }: PitWallExtrasProps) {
  const [expanded, setExpanded] = useState(true);

  if (!snapshot) return null;

  const weather = snapshot.weather;
  const leaderboard = snapshot.leaderboard || [];
  const pitTimes = snapshot.pit_lane_times || [];

  // Build DRS & Close-Battle Radar pairs from consecutive leaderboard rows within <= 1.25s
  const battles: {
    ahead: LeaderboardEntry;
    behind: LeaderboardEntry;
    gapSec: number;
    drsEligible: boolean;
  }[] = [];

  for (let i = 1; i < leaderboard.length; i += 1) {
    const ahead = leaderboard[i - 1];
    const behind = leaderboard[i];
    if (ahead.retired || behind.retired || ahead.in_pit || behind.in_pit) continue;
    const gapSec = parseIntervalSec(behind.interval);
    if (gapSec !== null && gapSec <= 1.25) {
      battles.push({
        ahead,
        behind,
        gapSec,
        drsEligible: gapSec <= 1.0,
      });
    }
  }

  const rankedPits = [...pitTimes]
    .filter((p) => Number(p.duration) > 0)
    .sort((a, b) => Number(a.duration) - Number(b.duration))
    .slice(0, 6);

  const trackTemp = weather?.track_temp;
  const airTemp = weather?.air_temp;
  const tempDelta =
    typeof trackTemp === 'number' && typeof airTemp === 'number'
      ? (trackTemp - airTemp).toFixed(1)
      : null;

  return (
    <section className="liquid-surface rounded-3xl overflow-hidden">
      <div className="flex flex-wrap items-center justify-between gap-3 px-5 py-3.5">
        <div className="flex flex-wrap items-center gap-3">
          <div className="flex items-center gap-2">
            <Compass className="h-4 w-4 text-emerald-300" />
            <h2 className="font-display text-sm font-bold text-white">Pit-wall intelligence</h2>
          </div>

          <div className="flex flex-wrap items-center gap-2 text-xs">
            {weather && (
              <span className="rim-chip rounded-full px-3 py-1 font-mono-num text-white/80">
                Track {weather.track_temp ?? '--'}°C · Air {weather.air_temp ?? '--'}°C
              </span>
            )}
            <span className="rim-chip rounded-full px-3 py-1 font-mono-num text-emerald-200">
              {battles.length} battle{battles.length === 1 ? '' : 's'} &lt;1.2s
            </span>
            {rankedPits.length > 0 && (
              <span className="rim-chip hidden sm:inline-flex rounded-full px-3 py-1 font-mono-num text-amber-200">
                Best pit {rankedPits[0].tla} {rankedPits[0].duration}s
              </span>
            )}
          </div>
        </div>

        <button
          type="button"
          aria-expanded={expanded}
          onClick={() => setExpanded((v) => !v)}
          className="rim-chip flex items-center gap-1.5 rounded-full px-3.5 py-1.5 text-xs font-semibold text-white hover:bg-white/[0.1]"
        >
          <span>{expanded ? 'Retract' : 'Expand'}</span>
          {expanded ? <ChevronUp className="h-3.5 w-3.5" /> : <ChevronDown className="h-3.5 w-3.5" />}
        </button>
      </div>

      {expanded && (
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-5 border-t border-white/10 p-5">
          {/* 1. Weather & Wind Compass */}
          <div className="lg:col-span-4 space-y-3">
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-2">
                <CloudRain className="h-4 w-4 text-sky-300" />
                <h3 className="font-display text-xs font-bold text-white">Track weather and wind</h3>
              </div>
              <span
                className={`rounded-full px-2 py-0.5 text-[11px] font-semibold ${
                  (weather?.rainfall || 0) > 0
                    ? 'bg-sky-500/25 text-sky-200 border border-sky-400/40'
                    : 'bg-emerald-500/15 text-emerald-300 border border-emerald-400/30'
                }`}
              >
                {(weather?.rainfall || 0) > 0 ? 'Wet track' : 'Dry conditions'}
              </span>
            </div>

            {weather ? (
              <div className="grid grid-cols-3 gap-2.5">
                <div className="rounded-2xl border border-white/10 bg-white/[0.04] p-3">
                  <div className="text-[11px] text-white/50">Track / Air</div>
                  <div className="mt-1 font-mono-num text-sm font-bold text-amber-300">
                    {weather.track_temp ?? '--'}°C
                  </div>
                  <div className="font-mono-num text-[11px] text-white/60">
                    Air {weather.air_temp ?? '--'}°C{tempDelta ? ` (+${tempDelta})` : ''}
                  </div>
                </div>

                <div className="rounded-2xl border border-white/10 bg-white/[0.04] p-3">
                  <div className="text-[11px] text-white/50">Humidity</div>
                  <div className="mt-1 font-mono-num text-sm font-bold text-white">
                    {weather.humidity ?? '--'}%
                  </div>
                  <div className="font-mono-num text-[11px] text-white/60">
                    {weather.pressure ?? '--'} hPa
                  </div>
                </div>

                <div className="rounded-2xl border border-white/10 bg-white/[0.04] p-3 flex items-center justify-between">
                  <div>
                    <div className="text-[11px] text-white/50">Wind</div>
                    <div className="mt-1 font-mono-num text-sm font-bold text-cyan-200">
                      {weather.wind_speed ?? '--'} m/s
                    </div>
                    <div className="font-mono-num text-[11px] text-white/60">
                      {weather.wind_direction ?? 0}°
                    </div>
                  </div>
                  <Navigation
                    className="h-5 w-5 text-cyan-300 shrink-0 transition-transform duration-500"
                    style={{ transform: `rotate(${weather.wind_direction ?? 0}deg)` }}
                  />
                </div>
              </div>
            ) : (
              <div className="py-4 text-xs text-white/45">Weather sensors initializing...</div>
            )}
          </div>

          {/* 2. DRS Battle Radar */}
          <div className="lg:col-span-5 lg:border-l lg:border-white/10 lg:pl-5 space-y-3">
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-2">
                <Swords className="h-4 w-4 text-[#FF8000]" />
                <h3 className="font-display text-xs font-bold text-white">DRS battle radar</h3>
              </div>
              <span className="text-[11px] text-white/50">Click pair to load telemetry</span>
            </div>

            {battles.length === 0 ? (
              <div className="rounded-2xl border border-white/10 bg-white/[0.03] px-4 py-4 text-center text-xs text-white/45">
                No cars currently within 1.25s battle range on track.
              </div>
            ) : (
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-2">
                {battles.slice(0, 6).map(({ ahead, behind, gapSec, drsEligible }) => {
                  const colA = ahead.team_colour.startsWith('#') ? ahead.team_colour : `#${ahead.team_colour}`;
                  const colB = behind.team_colour.startsWith('#') ? behind.team_colour : `#${behind.team_colour}`;
                  return (
                    <button
                      key={`${ahead.racing_number}-${behind.racing_number}`}
                      type="button"
                      onClick={() => onCompareDrivers([ahead.racing_number, behind.racing_number])}
                      className="flex items-center justify-between gap-2 rounded-2xl border border-white/10 bg-white/[0.04] px-3 py-2 text-left hover:bg-white/[0.09] transition-colors"
                    >
                      <div className="flex items-center gap-2 min-w-0">
                        <DriverAvatar
                          src={ahead.headshot_url}
                          name={ahead.full_name}
                          tla={ahead.tla}
                          teamColour={colA}
                          size="xs"
                        />
                        <span className="font-mono-num text-xs font-bold text-white">{ahead.tla}</span>
                        <span className="text-[10px] text-white/40">vs</span>
                        <DriverAvatar
                          src={behind.headshot_url}
                          name={behind.full_name}
                          tla={behind.tla}
                          teamColour={colB}
                          size="xs"
                        />
                        <span className="font-mono-num text-xs font-bold text-white">{behind.tla}</span>
                      </div>

                      <div className="flex items-center gap-1.5 shrink-0">
                        <span className="font-mono-num text-xs font-bold text-amber-200">
                          +{gapSec.toFixed(3)}s
                        </span>
                        {drsEligible && (
                          <span className="rounded-full bg-emerald-500/20 border border-emerald-400/40 px-1.5 py-0.5 text-[10px] font-bold text-emerald-300">
                            DRS
                          </span>
                        )}
                      </div>
                    </button>
                  );
                })}
              </div>
            )}
          </div>

          {/* 3. Fastest Pit Stops */}
          <div className="lg:col-span-3 lg:border-l lg:border-white/10 lg:pl-5 space-y-3">
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-2">
                <Timer className="h-4 w-4 text-amber-300" />
                <h3 className="font-display text-xs font-bold text-white">Pit lane times</h3>
              </div>
              <span className="text-[11px] font-mono-num text-white/50">Transit (s)</span>
            </div>

            {rankedPits.length === 0 ? (
              <div className="rounded-2xl border border-white/10 bg-white/[0.03] px-4 py-4 text-center text-xs text-white/45">
                No pit stops recorded yet in this session.
              </div>
            ) : (
              <div className="space-y-1.5">
                {rankedPits.map((p, idx) => (
                  <div
                    key={`${p.utc}-${p.racing_number}-${idx}`}
                    className="flex items-center justify-between rounded-xl border border-white/10 bg-white/[0.04] px-3 py-1.5 text-xs"
                  >
                    <div className="flex items-center gap-2">
                      <span className="font-mono-num text-[11px] text-white/45 w-3">{idx + 1}</span>
                      <span className="font-mono-num font-bold text-white">{p.tla}</span>
                      {p.lap && <span className="text-[11px] text-white/50">L{p.lap}</span>}
                    </div>
                    <span className="font-mono-num font-bold text-amber-300">{p.duration}s</span>
                  </div>
                ))}
              </div>
            )}
          </div>
        </div>
      )}
    </section>
  );
}
