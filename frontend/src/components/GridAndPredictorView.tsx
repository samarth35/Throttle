import { useEffect, useState } from 'react';
import { Modal, SearchField } from 'glisse';
import { Cpu, Database } from 'lucide-react';
import type { GridDriver, PredictorStatus } from '../types/f1';
import { DriverAvatar, TeamLogo } from './F1Media';

export function GridAndPredictorView() {
  const [drivers, setDrivers] = useState<GridDriver[]>([]);
  const [query, setQuery] = useState('');
  const [predictor, setPredictor] = useState<PredictorStatus | null>(null);
  const [selectedProfile, setSelectedProfile] = useState<any | null>(null);

  useEffect(() => {
    fetch('/api/v1/drivers')
      .then((res) => res.json())
      .then((data) => setDrivers(data.drivers || []))
      .catch(() => {});

    fetch('/api/v1/predictor/status')
      .then((res) => res.json())
      .then((data) => setPredictor(data))
      .catch(() => {});
  }, []);

  const filtered = drivers.filter((d) =>
    `${d.first_name} ${d.last_name} ${d.team} ${d.tla}`.toLowerCase().includes(query.toLowerCase()),
  );

  const openProfile = (id: string) => {
    fetch(`/api/v1/drivers/${id}`)
      .then((res) => (res.ok ? res.json() : null))
      .then((data) => data && setSelectedProfile(data))
      .catch(() => {});
  };

  return (
    <div className="space-y-6 pb-8">
      {/* THROTTLE ML Predictor & SQLite Dataset Pipeline */}
      <div className="liquid-surface rounded-3xl p-6">
        <div className="flex flex-wrap items-start justify-between gap-4">
          <div>
            <div className="flex items-center gap-2">
              <Cpu className="h-5 w-5 text-[#E10600]" />
              <h1 className="font-display text-base font-bold text-white">
                ML predictor and telemetry dataset
              </h1>
            </div>
            <p className="mt-1 text-xs text-white/65">
              Live SignalR captures archive into SQLite ({predictor?.db_path || 'data/f1_timing.db'}) for training tyre degradation, undercut, and finish models.
            </p>
          </div>

          <div className="flex items-center gap-2 text-xs text-white/75">
            <Database className="h-4 w-4 text-emerald-300" />
            <span>Captured sessions:</span>
            <span className="font-mono-num font-bold text-white">{predictor?.captured_sessions ?? 0}</span>
          </div>
        </div>

        <div className="mt-4 grid grid-cols-2 sm:grid-cols-5 divide-y sm:divide-y-0 sm:divide-x divide-white/10 border-t border-b border-white/10">
          {Object.entries(
            predictor?.rows || {
              timing_updates: 0,
              car_telemetry: 0,
              car_positions: 0,
              tire_stints: 0,
              weather: 0,
            },
          ).map(([table, count]) => (
            <div key={table} className="px-3 py-3 first:pl-0">
              <div className="text-xs capitalize text-white/55">{table.replace('_', ' ')}</div>
              <div className="font-mono-num text-base font-bold text-white">{count.toLocaleString()}</div>
            </div>
          ))}
        </div>

        <div className="mt-4 grid grid-cols-1 md:grid-cols-3 divide-y md:divide-y-0 md:divide-x divide-white/10">
          {(predictor?.planned_models || []).map((m) => (
            <div key={m.id} className="py-3 md:px-4 first:pl-0 last:pr-0">
              <div className="flex items-center justify-between gap-2">
                <span className="font-display text-xs font-bold text-white">{m.name}</span>
                <span className="text-xs font-medium capitalize text-amber-300">
                  {m.status}
                </span>
              </div>
              <p className="mt-1.5 text-xs text-white/60 leading-relaxed">{m.description}</p>
            </div>
          ))}
        </div>
      </div>

      {/* 2026 Driver Portrait Trading Cards */}
      <div className="space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-3 px-1">
          <h2 className="font-display text-lg font-bold text-white">
            2026 drivers and constructors ({filtered.length})
          </h2>

          <div className="w-full sm:w-72">
            <SearchField
              size="sm"
              value={query}
              onValueChange={(v) => setQuery(v)}
              placeholder="Search driver, TLA, or team..."
            />
          </div>
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
          {filtered.map((d) => (
            <button
              key={d.ergast_id}
              type="button"
              onClick={() => openProfile(d.ergast_id)}
              className="liquid-card group relative overflow-hidden rounded-3xl p-5 text-left flex flex-col justify-between min-h-[220px]"
              style={{
                boxShadow: `inset 0 1px 0 rgba(255,255,255,0.22), 0 18px 44px -15px ${d.team_colour}44`,
              }}
            >
              <span
                aria-hidden="true"
                className="pointer-events-none absolute -right-2 -top-4 font-hero text-8xl font-extrabold opacity-[0.07] text-white transition-transform duration-300 group-hover:scale-105"
              >
                {d.number}
              </span>

              <div className="flex items-start justify-between">
                <span className="font-mono-num text-xl font-bold" style={{ color: d.team_colour }}>
                  #{d.number}
                </span>
                <div className="flex items-center gap-2">
                  <TeamLogo src={d.team_logo} teamName={d.team} teamColour={d.team_colour} size="sm" />
                  <span className="rim-chip rounded-full px-2 py-0.5 font-mono-num text-[10px] font-bold text-white/85">
                    {d.tla}
                  </span>
                </div>
              </div>

              <div className="my-4 flex items-center gap-3.5">
                <DriverAvatar
                  src={d.headshot_url}
                  name={`${d.first_name} ${d.last_name}`}
                  tla={d.tla}
                  teamColour={d.team_colour}
                  size="lg"
                />
                <div className="min-w-0">
                  <div className="text-xs text-white/60">{d.first_name}</div>
                  <div className="font-display text-lg font-bold text-white truncate">{d.last_name}</div>
                  <div className="mt-1 flex items-center gap-1.5 text-xs text-white/70">
                    <span className="h-2 w-2 rounded-full" style={{ backgroundColor: d.team_colour }} />
                    <span className="truncate">{d.team}</span>
                  </div>
                </div>
              </div>

              <div className="flex items-center justify-between border-t border-white/10 pt-2.5 font-mono-num text-[11px] text-white/70">
                <span>{d.points} pts</span>
                <span>{d.championships > 0 ? `${d.championships}× WDC` : `P${d.standings_pos ?? '--'}`}</span>
              </div>
            </button>
          ))}
        </div>
      </div>

      {/* Glisse Liquid Glass Driver Career Modal */}
      <Modal
        open={Boolean(selectedProfile)}
        onOpenChange={(open) => !open && setSelectedProfile(null)}
        dismissible
        title={
          selectedProfile
            ? `${selectedProfile.driver.first_name} ${selectedProfile.driver.last_name}`
            : 'Driver Profile'
        }
        size="sm"
      >
        {selectedProfile && (
          <div className="space-y-4 text-xs">
            <div className="flex items-center gap-4">
              <DriverAvatar
                src={selectedProfile.driver.headshot_url}
                name={`${selectedProfile.driver.first_name} ${selectedProfile.driver.last_name}`}
                tla={selectedProfile.driver.tla}
                teamColour={selectedProfile.driver.team_colour}
                size="hero"
              />
              <div>
                <div className="flex items-center gap-2">
                  <span
                    className="font-mono-num text-xl font-bold"
                    style={{ color: selectedProfile.driver.team_colour }}
                  >
                    #{selectedProfile.driver.number}
                  </span>
                  <TeamLogo
                    src={selectedProfile.driver.team_logo}
                    teamName={selectedProfile.driver.team}
                    teamColour={selectedProfile.driver.team_colour}
                    size="sm"
                  />
                </div>
                <div className="mt-1 text-sm font-semibold text-white">{selectedProfile.driver.team}</div>
                <div className="text-[11px] text-white/55">
                  {selectedProfile.driver.nationality}
                  {selectedProfile.driver.date_of_birth ? ` • Born ${selectedProfile.driver.date_of_birth}` : ''}
                </div>
              </div>
            </div>

            <div className="grid grid-cols-2 gap-2.5">
              <div className="rim-chip rounded-2xl p-3">
                <div className="text-white/50">Race Wins</div>
                <div className="font-mono-num text-lg font-bold text-white">{selectedProfile.career.race_wins}</div>
              </div>
              <div className="rim-chip rounded-2xl p-3">
                <div className="text-white/50">Pole Positions</div>
                <div className="font-mono-num text-lg font-bold text-white">{selectedProfile.career.poles}</div>
              </div>
              <div className="rim-chip rounded-2xl p-3">
                <div className="text-white/50">World Titles</div>
                <div className="font-mono-num text-lg font-bold text-white">{selectedProfile.career.championships}</div>
              </div>
              <div className="rim-chip rounded-2xl p-3">
                <div className="text-white/50">2026 Points</div>
                <div className="font-mono-num text-lg font-bold text-white">{selectedProfile.season.points}</div>
              </div>
            </div>
          </div>
        )}
      </Modal>
    </div>
  );
}
