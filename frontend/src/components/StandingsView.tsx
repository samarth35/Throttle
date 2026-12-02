import { useEffect, useState } from 'react';
import { SegmentedControl, Select } from 'glisse';
import { Trophy } from 'lucide-react';
import type { ConstructorStanding, DriverStanding } from '../types/f1';
import { DriverAvatar, TeamLogo } from './F1Media';

export function StandingsView() {
  const [year, setYear] = useState<number>(2026);
  const [tab, setTab] = useState<'drivers' | 'constructors'>('drivers');
  const [drivers, setDrivers] = useState<DriverStanding[]>([]);
  const [constructors, setConstructors] = useState<ConstructorStanding[]>([]);
  const [source, setSource] = useState<string>('loading');
  const [loading, setLoading] = useState<boolean>(true);

  useEffect(() => {
    let active = true;
    setLoading(true);
    fetch(`/api/v1/standings?year=${year}`)
      .then((res) => res.json())
      .then((data) => {
        if (!active) return;
        setDrivers(data.drivers || []);
        setConstructors(data.constructors || []);
        setSource(data.source || 'jolpica');
      })
      .catch(() => {})
      .finally(() => active && setLoading(false));
    return () => {
      active = false;
    };
  }, [year]);

  const maxDriverPts = Math.max(1, ...drivers.map((d) => d.points));
  const maxConPts = Math.max(1, ...constructors.map((c) => c.points));
  const podium = drivers.slice(0, 3);

  return (
    <div className="space-y-5 pb-8">
      <div className="liquid-surface flex flex-wrap items-center justify-between gap-3 rounded-3xl px-5 py-4">
        <div className="flex items-center gap-3">
          <Trophy className="h-5 w-5 text-[#E10600]" />
          <div>
            <h1 className="font-display text-base font-bold text-white">Championship standings</h1>
            <p className="text-xs text-white/60">
              Source: <span className="capitalize text-white/85 font-medium">{source}</span>
            </p>
          </div>
        </div>

        <div className="flex flex-wrap items-center gap-3">
          <SegmentedControl
            size="sm"
            value={tab}
            onValueChange={(v) => setTab(v as 'drivers' | 'constructors')}
            items={[
              { value: 'drivers', label: 'Drivers' },
              { value: 'constructors', label: 'Constructors' },
            ]}
          />

          <Select
            size="sm"
            aria-label="Championship season"
            value={String(year)}
            onValueChange={(v) => setYear(Number(v))}
            items={[
              { value: '2026', label: '2026 Season' },
              { value: '2025', label: '2025 Season' },
              { value: '2024', label: '2024 Season' },
              { value: '2023', label: '2023 Season' },
            ]}
          />
        </div>
      </div>

      {/* Liquid Glass Podium Showcase */}
      {!loading && tab === 'drivers' && podium.length === 3 && (
        <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
          {podium.map((d, idx) => (
            <div
              key={d.driver_id || d.code}
              className="liquid-card relative overflow-hidden rounded-3xl p-5 flex items-center gap-4"
              style={{
                boxShadow: `inset 0 1px 0 rgba(255,255,255,0.24), 0 20px 50px -15px ${d.team_colour}55`,
              }}
            >
              <span
                aria-hidden="true"
                className="pointer-events-none absolute -right-2 -bottom-5 font-hero text-8xl font-extrabold opacity-[0.07] text-white"
              >
                P{idx + 1}
              </span>
              <DriverAvatar
                src={d.headshot_url}
                name={d.full_name}
                tla={d.code}
                teamColour={d.team_colour}
                size="lg"
              />
              <div className="min-w-0 flex-1">
                <div className="flex items-center gap-2">
                  <span className="rim-chip rounded-full px-2 py-0.5 font-mono-num text-[10px] font-bold text-white">
                    P{d.position}
                  </span>
                  <TeamLogo src={d.team_logo} teamName={d.team_name} teamColour={d.team_colour} size="xs" />
                </div>
                <div className="mt-1.5 font-display text-base font-bold text-white truncate">{d.full_name}</div>
                <div className="text-xs text-white/60 truncate">{d.team_name}</div>
                <div className="mt-2 font-mono-num text-sm font-bold text-white">
                  {d.points} <span className="text-[11px] font-normal text-white/55">PTS • {d.wins}W</span>
                </div>
              </div>
            </div>
          ))}
        </div>
      )}

      <div className="liquid-surface rounded-3xl overflow-hidden">
        {loading ? (
          <div className="py-12 text-center text-xs text-white/50">Loading {year} standings...</div>
        ) : tab === 'drivers' ? (
          <div className="divide-y divide-white/[0.06]">
            {drivers.map((d) => (
              <div key={d.driver_id || d.code} className="flex items-center gap-4 px-5 py-3 hover:bg-white/[0.04]">
                <span className="font-mono-num w-7 text-sm font-bold text-white">P{d.position}</span>
                <span className="h-6 w-1 rounded-full" style={{ backgroundColor: d.team_colour }} />
                <DriverAvatar
                  src={d.headshot_url}
                  name={d.full_name}
                  tla={d.code}
                  teamColour={d.team_colour}
                  size="sm"
                />
                <div className="min-w-[160px] flex-1">
                  <div className="flex items-center gap-2">
                    <span className="font-semibold text-sm text-white">{d.full_name}</span>
                    <span className="font-mono-num text-[11px] text-white/45">{d.code}</span>
                  </div>
                  <div className="flex items-center gap-1.5 text-xs text-white/60">
                    <TeamLogo src={d.team_logo} teamName={d.team_name} teamColour={d.team_colour} size="xs" />
                    <span>{d.team_name}</span>
                  </div>
                </div>
                <div className="hidden md:block w-52">
                  <div className="h-2 w-full rounded-full bg-white/10 overflow-hidden">
                    <div
                      className="h-full rounded-full"
                      style={{
                        width: `${Math.max(2, (d.points / maxDriverPts) * 100)}%`,
                        backgroundColor: d.team_colour,
                      }}
                    />
                  </div>
                </div>
                <div className="text-right w-24">
                  <div className="font-mono-num text-sm font-bold text-white">{d.points} pts</div>
                  <div className="font-mono-num text-[10px] text-white/45">{d.wins} wins</div>
                </div>
              </div>
            ))}
          </div>
        ) : (
          <div className="divide-y divide-white/[0.06]">
            {constructors.map((c) => (
              <div key={c.constructor_id || c.name} className="flex items-center gap-4 px-5 py-3.5 hover:bg-white/[0.04]">
                <span className="font-mono-num w-7 text-sm font-bold text-white">P{c.position}</span>
                <span className="h-6 w-1 rounded-full" style={{ backgroundColor: c.team_colour }} />
                <TeamLogo src={c.team_logo} teamName={c.name} teamColour={c.team_colour} size="md" />
                <div className="flex-1">
                  <div className="font-semibold text-sm text-white">{c.name}</div>
                  <div className="text-xs text-white/50">{c.nationality}</div>
                </div>
                <div className="hidden md:block w-60">
                  <div className="h-2.5 w-full rounded-full bg-white/10 overflow-hidden">
                    <div
                      className="h-full rounded-full"
                      style={{
                        width: `${Math.max(2, (c.points / maxConPts) * 100)}%`,
                        backgroundColor: c.team_colour,
                      }}
                    />
                  </div>
                </div>
                <div className="text-right w-24">
                  <div className="font-mono-num text-sm font-bold text-white">{c.points} pts</div>
                  <div className="font-mono-num text-[10px] text-white/45">{c.wins} wins</div>
                </div>
              </div>
            ))}
          </div>
        )}
      </div>
    </div>
  );
}
