import type { LeaderboardEntry, SectorInfo } from '../types/f1';
import { DriverAvatar, TeamLogo } from './F1Media';

interface TimingTowerProps {
  leaderboard: LeaderboardEntry[];
  selectedDrivers: string[];
  onSelectDriver: (racingNumber: string) => void;
}

const COMPOUND_STYLE: Record<string, { abbr: string; ring: string }> = {
  SOFT: { abbr: 'S', ring: 'border-red-400 text-red-300 bg-red-500/15' },
  MEDIUM: { abbr: 'M', ring: 'border-amber-300 text-amber-200 bg-amber-400/15' },
  HARD: { abbr: 'H', ring: 'border-white/80 text-white bg-white/15' },
  INTERMEDIATE: { abbr: 'I', ring: 'border-emerald-400 text-emerald-300 bg-emerald-500/15' },
  WET: { abbr: 'W', ring: 'border-sky-400 text-sky-300 bg-sky-500/15' },
};

function sectorColor(sec: SectorInfo) {
  if (sec.overall_fastest) return 'text-fuchsia-300 font-semibold';
  if (sec.personal_fastest) return 'text-emerald-300 font-semibold';
  return 'text-white/80';
}

function miniSegColor(code: number) {
  if (code === 2051) return 'bg-fuchsia-400';
  if (code === 2049) return 'bg-emerald-400';
  if (code === 2048) return 'bg-amber-400';
  return 'bg-white/15';
}

export function TimingTower({ leaderboard, selectedDrivers, onSelectDriver }: TimingTowerProps) {
  const maxTrap = Math.max(0, ...leaderboard.map((r) => Number(r.speed_trap) || 0));

  return (
    <div className="liquid-surface flex flex-col rounded-3xl overflow-hidden">
      <div className="flex items-center justify-between border-b border-white/10 px-5 py-3.5">
        <h2 className="font-display text-sm font-bold text-white">
          Live classification
        </h2>
        <span className="text-xs text-white/55">
          Select row to compare telemetry
        </span>
      </div>

      <div className="overflow-x-auto">
        <table className="w-full border-collapse text-left text-xs">
          <thead>
            <tr className="border-b border-white/10 bg-white/[0.03] text-xs font-medium text-white/55">
              <th className="py-2.5 pl-4 pr-2">Pos</th>
              <th className="py-2.5 px-2">Driver</th>
              <th className="py-2.5 px-1.5 text-right">Int</th>
              <th className="py-2.5 px-1.5 text-right">Gap</th>
              <th className="py-2.5 px-1.5 text-right">Last lap</th>
              <th className="py-2.5 px-1.5 text-right hidden xl:table-cell">Best lap</th>
              <th className="py-2.5 px-1.5 text-center hidden sm:table-cell">S1</th>
              <th className="py-2.5 px-1.5 text-center hidden sm:table-cell">S2</th>
              <th className="py-2.5 px-1.5 text-center hidden sm:table-cell">S3</th>
              <th className="py-2.5 px-1.5 text-right">Trap</th>
              <th className="py-2.5 pr-4 pl-1.5 text-center">Tyre</th>
              <th className="py-2.5 pr-4 pl-1.5 text-right hidden 2xl:table-cell">Pits</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-white/[0.06]">
            {leaderboard.length === 0 ? (
              <tr>
                <td colSpan={12} className="py-12 text-center text-white/50">
                  Waiting for timing stream frames...
                </td>
              </tr>
            ) : (
              leaderboard.map((row) => {
                const selected = selectedDrivers.includes(row.racing_number);
                const col = row.team_colour.startsWith('#') ? row.team_colour : `#${row.team_colour}`;
                const tyre = COMPOUND_STYLE[row.compound?.toUpperCase()] || {
                  abbr: '?',
                  ring: 'border-white/25 text-white/60 bg-white/5',
                };
                const trapVal = Number(row.speed_trap) || 0;
                const isTopTrap = maxTrap > 0 && trapVal === maxTrap;

                return (
                  <tr
                    key={row.racing_number}
                    onClick={() => onSelectDriver(row.racing_number)}
                    className={`cursor-pointer transition-colors ${
                      selected
                        ? 'bg-[#E10600]/18 hover:bg-[#E10600]/24'
                        : 'hover:bg-white/[0.05]'
                    }`}
                  >
                    <td className="py-2 pl-4 pr-2 font-mono-num font-bold text-white">
                      <div className="flex items-center gap-2">
                        <span className="h-4 w-1 rounded-full" style={{ backgroundColor: col }} />
                        <span>{row.position}</span>
                      </div>
                    </td>

                    <td className="py-2 px-2">
                      <div className="flex items-center gap-2">
                        <DriverAvatar
                          src={row.headshot_url}
                          name={row.full_name}
                          tla={row.tla}
                          teamColour={col}
                          size="xs"
                        />
                        <TeamLogo
                          src={row.team_logo}
                          teamName={row.team_name}
                          teamColour={col}
                          size="xs"
                          className="hidden sm:inline-block"
                        />
                        <span className="font-mono-num font-bold text-white">{row.tla}</span>
                        {row.in_pit && (
                          <span className="rounded-full bg-amber-400/20 border border-amber-300/35 px-1.5 py-0.5 text-[10px] font-semibold text-amber-200">
                            Pit
                          </span>
                        )}
                        {row.retired && (
                          <span className="rounded-full bg-red-500/20 border border-red-400/35 px-1.5 py-0.5 text-[10px] font-semibold text-red-200">
                            Out
                          </span>
                        )}
                      </div>
                    </td>

                    <td className="py-2 px-1.5 text-right font-mono-num text-white/60">{row.interval}</td>
                    <td className="py-2 px-1.5 text-right font-mono-num font-semibold text-white">
                      {row.gap_to_leader}
                    </td>

                    <td className="py-2 px-1.5 text-right font-mono-num text-white/90">{row.last_lap}</td>
                    <td
                      className={`py-2 px-1.5 text-right font-mono-num hidden xl:table-cell ${
                        row.is_fastest_lap ? 'text-fuchsia-300 font-bold' : 'text-white/60'
                      }`}
                    >
                      {row.best_lap}
                    </td>

                    {[0, 1, 2].map((sIdx) => {
                      const sec = row.sectors?.[sIdx] || {
                        value: '--',
                        overall_fastest: false,
                        personal_fastest: false,
                        segments: [],
                      };
                      return (
                        <td key={sIdx} className="py-1.5 px-1.5 text-center hidden sm:table-cell">
                          <div className={`font-mono-num text-xs ${sectorColor(sec)}`}>{sec.value}</div>
                          {sec.segments?.length > 0 && (
                            <div className="mt-0.5 flex justify-center gap-0.5">
                              {sec.segments.slice(0, 6).map((seg, idx) => (
                                <span key={idx} className={`h-1 w-2 rounded-xs ${miniSegColor(seg)}`} />
                              ))}
                            </div>
                          )}
                        </td>
                      );
                    })}

                    <td
                      className={`py-2 px-1.5 text-right font-mono-num ${
                        isTopTrap ? 'text-cyan-300 font-bold' : 'text-white/75'
                      }`}
                    >
                      {row.speed_trap}
                    </td>

                    <td className="py-2 pr-4 pl-1.5 text-center">
                      <div className="inline-flex items-center gap-1">
                        <span
                          className={`inline-flex h-5 w-5 items-center justify-center rounded-full border text-[10px] font-bold ${tyre.ring}`}
                        >
                          {tyre.abbr}
                        </span>
                        <span className="font-mono-num text-xs text-white/60">
                          {row.tyre_age > 0 ? `${row.tyre_age}L` : ''}
                        </span>
                      </div>
                    </td>

                    <td className="py-2 pr-4 pl-1.5 text-right font-mono-num text-white/65 hidden 2xl:table-cell">
                      {row.pit_stops}
                    </td>
                  </tr>
                );
              })
            )}
          </tbody>
        </table>
      </div>
    </div>
  );
}
