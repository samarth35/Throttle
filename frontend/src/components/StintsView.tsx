import { Clock, Layers } from 'lucide-react';
import type { DriverStints, PitLaneEntry } from '../types/f1';
import { DriverAvatar, TeamLogo } from './F1Media';

interface StintsViewProps {
  stints: DriverStints[];
  pitLaneTimes: PitLaneEntry[];
  totalLaps: number | null;
}

const COMPOUND_BAR: Record<string, { bg: string; text: string; short: string }> = {
  SOFT: { bg: 'bg-red-500/80 border-red-300/60', text: 'text-white', short: 'S' },
  MEDIUM: { bg: 'bg-amber-400/85 border-amber-200/70', text: 'text-black', short: 'M' },
  HARD: { bg: 'bg-white/85 border-white', text: 'text-black', short: 'H' },
  INTERMEDIATE: { bg: 'bg-emerald-400/85 border-emerald-200/70', text: 'text-black', short: 'I' },
  WET: { bg: 'bg-sky-400/85 border-sky-200/70', text: 'text-white', short: 'W' },
  UNKNOWN: { bg: 'bg-white/20 border-white/30', text: 'text-white', short: '?' },
};

export function StintsView({ stints, pitLaneTimes, totalLaps }: StintsViewProps) {
  const maxDriverLaps = Math.max(
    totalLaps || 0,
    ...stints.map((d) => d.stints.reduce((acc, s) => acc + Math.max(1, s.total_laps), 0)),
    20,
  );

  const compoundCounts: Record<string, number> = {};
  stints.forEach((d) => {
    const active = d.stints[d.stints.length - 1];
    if (active) {
      const c = active.compound.toUpperCase();
      compoundCounts[c] = (compoundCounts[c] || 0) + 1;
    }
  });

  return (
    <div className="space-y-5 pb-8">
      <div className="grid grid-cols-2 sm:grid-cols-5 gap-3">
        {['SOFT', 'MEDIUM', 'HARD', 'INTERMEDIATE', 'WET'].map((comp) => {
          const style = COMPOUND_BAR[comp];
          return (
            <div key={comp} className="liquid-card flex items-center justify-between rounded-2xl px-4 py-3.5">
              <div className="flex items-center gap-2.5">
                <span
                  className={`inline-flex h-6 w-6 items-center justify-center rounded-full border text-xs font-bold ${style.bg} ${style.text}`}
                >
                  {style.short}
                </span>
                <span className="text-xs font-semibold text-white/85">{comp}</span>
              </div>
              <span className="font-mono-num text-xl font-bold text-white">{compoundCounts[comp] || 0}</span>
            </div>
          );
        })}
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-3 gap-5">
        <div className="lg:col-span-2 liquid-surface rounded-3xl overflow-hidden">
          <div className="flex items-center justify-between border-b border-white/10 px-5 py-3.5">
            <div className="flex items-center gap-2">
              <Layers className="h-4 w-4 text-[#E10600]" />
              <h2 className="font-display text-sm font-bold text-white">Tyre strategy and stint timeline</h2>
            </div>
            <span className="font-mono-num text-xs text-white/60">
              {maxDriverLaps} laps
            </span>
          </div>

          <div className="divide-y divide-white/[0.06] p-3.5">
            {stints.length === 0 ? (
              <p className="py-10 text-center text-xs text-white/45">No stint history available yet.</p>
            ) : (
              stints.map((drv) => {
                const col = drv.team_colour.startsWith('#') ? drv.team_colour : `#${drv.team_colour}`;
                return (
                  <div key={drv.racing_number} className="flex items-center gap-3 py-2">
                    <div className="flex w-32 shrink-0 items-center gap-2">
                      <span className="font-mono-num text-[11px] text-white/50 w-5">P{drv.position}</span>
                      <DriverAvatar
                        src={drv.headshot_url}
                        name={drv.tla}
                        tla={drv.tla}
                        teamColour={col}
                        size="xs"
                      />
                      <TeamLogo src={drv.team_logo} teamName={drv.team_name} teamColour={col} size="xs" />
                      <span className="font-mono-num text-xs font-bold text-white">{drv.tla}</span>
                    </div>

                    <div className="flex flex-1 items-center gap-1 rounded-xl border border-white/10 bg-black/25 p-1">
                      {drv.stints.length === 0 ? (
                        <span className="text-[10px] text-white/40 px-2">No stints recorded</span>
                      ) : (
                        drv.stints.map((st, i) => {
                          const laps = Math.max(1, st.total_laps);
                          const pct = Math.max(5, (laps / maxDriverLaps) * 100);
                          const style = COMPOUND_BAR[st.compound.toUpperCase()] || COMPOUND_BAR.UNKNOWN;
                          return (
                            <div
                              key={i}
                              style={{ width: `${pct}%` }}
                              title={`${st.compound} • ${laps} laps (${st.new ? 'New' : 'Used'})`}
                              className={`flex h-6 items-center justify-between rounded-lg border px-2 text-[10px] font-bold ${style.bg} ${style.text}`}
                            >
                              <span>{style.short}</span>
                              <span className="font-mono-num">{laps}L</span>
                            </div>
                          );
                        })
                      )}
                    </div>
                  </div>
                );
              })
            )}
          </div>
        </div>

        <div className="liquid-surface rounded-3xl overflow-hidden">
          <div className="flex items-center gap-2 border-b border-white/10 px-5 py-3.5">
            <Clock className="h-4 w-4 text-amber-300" />
            <h2 className="font-display text-sm font-bold text-white">Pit lane durations</h2>
          </div>
          <div className="divide-y divide-white/[0.06] max-h-[560px] overflow-y-auto">
            {pitLaneTimes.length === 0 ? (
              <p className="py-10 text-center text-xs text-white/45">No pit stops recorded yet.</p>
            ) : (
              pitLaneTimes.map((pt, idx) => (
                <div key={`${pt.racing_number}-${idx}`} className="flex items-center justify-between px-5 py-3 text-xs">
                  <div>
                    <span className="font-mono-num font-bold text-white">{pt.tla}</span>
                    <span className="ml-2 text-white/50">Lap {pt.lap ?? '--'}</span>
                  </div>
                  <span className="font-mono-num font-bold text-amber-300">
                    {pt.duration}s
                  </span>
                </div>
              ))
            )}
          </div>
        </div>
      </div>
    </div>
  );
}
