import { useEffect, useState } from 'react';
import { Modal, SegmentedControl, Select } from 'glisse';
import { Calendar as CalendarIcon, Flame } from 'lucide-react';
import type { CalendarRace, CircuitMeta } from '../types/f1';

interface CalendarViewProps {
  circuits: Record<string, CircuitMeta>;
}

interface RoundResultsPayload {
  year: number;
  round: number;
  source: string;
  race_name: string;
  date: string;
  circuit_name: string;
  race: any[];
  qualifying: any[];
  sprint: any[];
  pit_stops: any[];
}

function CircuitThumb({ points, highlight }: { points?: [number, number][]; highlight?: boolean }) {
  if (!points || points.length < 2) return null;
  const d = points
    .map(([x, y], i) => `${i === 0 ? 'M' : 'L'}${(x * 92 + 4).toFixed(1)},${(y * 62 + 4).toFixed(1)}`)
    .join(' ');
  return (
    <svg viewBox="0 0 100 70" className="h-12 w-16 shrink-0">
      <path
        d={d}
        fill="none"
        stroke={highlight ? '#FF3B30' : 'rgba(255,255,255,0.45)'}
        strokeWidth="2.5"
        strokeLinecap="round"
        strokeLinejoin="round"
      />
    </svg>
  );
}

export function CalendarView({ circuits }: CalendarViewProps) {
  const [year, setYear] = useState<number>(2026);
  const [races, setRaces] = useState<CalendarRace[]>([]);
  const [nextRace, setNextRace] = useState<CalendarRace | null>(null);
  const [source, setSource] = useState<string>('loading');
  const [modalOpen, setModalOpen] = useState(false);
  const [modalData, setModalData] = useState<RoundResultsPayload | null>(null);
  const [modalTab, setModalTab] = useState<'race' | 'qualifying' | 'sprint' | 'pit_stops'>('race');
  const [loadingModal, setLoadingModal] = useState(false);

  useEffect(() => {
    let active = true;
    fetch(`/api/v1/calendar?year=${year}`)
      .then((res) => res.json())
      .then((data) => {
        if (!active) return;
        setRaces(data.races || []);
        setNextRace(data.next_race || null);
        setSource(data.source || 'jolpica');
      })
      .catch(() => {});
    return () => {
      active = false;
    };
  }, [year]);

  const openResults = (race: CalendarRace) => {
    setModalOpen(true);
    setLoadingModal(true);
    setModalTab('race');
    fetch(`/api/v1/calendar/${race.season}/${race.round}/results`)
      .then((res) => res.json())
      .then((data: RoundResultsPayload) => setModalData(data))
      .catch(() => {})
      .finally(() => setLoadingModal(false));
  };

  return (
    <div className="space-y-5 pb-8">
      <div className="liquid-surface flex flex-wrap items-center justify-between gap-3 rounded-3xl px-5 py-4">
        <div className="flex items-center gap-3">
          <CalendarIcon className="h-5 w-5 text-[#E10600]" />
          <div>
            <h1 className="font-display text-base font-bold text-white">{year} Formula 1 calendar</h1>
            <p className="text-xs text-white/60">
              {races.length} rounds • Source: <span className="capitalize text-white/85 font-medium">{source}</span>
              {nextRace && (
                <span className="ml-2 text-amber-300">
                  • Up next: R{nextRace.round} {nextRace.race_name} ({nextRace.date})
                </span>
              )}
            </p>
          </div>
        </div>

        <Select
          size="sm"
          aria-label="Calendar season"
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

      <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 gap-3.5">
        {races.map((r) => {
          const c = circuits[r.circuit_id];
          const isAbuDhabi = r.season === 2026 && r.circuit_id === 'yas_marina';
          const badge =
            r.status === 'completed'
              ? 'bg-emerald-500/15 text-emerald-300 border-emerald-400/35'
              : r.status === 'live'
                ? 'bg-red-500/20 text-red-200 border-red-400/45'
                : 'bg-white/10 text-white/70 border-white/15';
          return (
            <button
              key={`${r.season}-${r.round}`}
              type="button"
              onClick={() => openResults(r)}
              className={`liquid-card flex items-center justify-between gap-3 rounded-3xl p-4 text-left ${
                isAbuDhabi ? 'ring-1 ring-[#E10600]/80 bg-[#E10600]/10' : ''
              }`}
            >
              <div className="min-w-0">
                <div className="flex flex-wrap items-center gap-2">
                  <span className="font-mono-num text-[11px] font-bold text-[#E10600]">
                    R{String(r.round).padStart(2, '0')}
                  </span>
                  <span className={`rounded-full border px-2 py-0.5 text-[9px] font-bold uppercase ${badge}`}>
                    {r.status}
                  </span>
                  {isAbuDhabi && (
                    <span className="inline-flex items-center gap-1 rounded-full bg-amber-400/20 border border-amber-300/40 px-2 py-0.5 text-[9px] font-bold text-amber-200">
                      <Flame className="h-2.5 w-2.5 text-[#E10600]" />
                      FINALE
                    </span>
                  )}
                  {r.has_sprint && (
                    <span className="rounded-full bg-sky-400/15 px-2 py-0.5 text-[9px] font-bold text-sky-200">
                      SPRINT
                    </span>
                  )}
                </div>
                <h3 className="mt-1.5 truncate font-display text-sm font-bold text-white">{r.race_name}</h3>
                <p className="truncate text-xs text-white/60">{r.circuit_name}</p>
                <div className="mt-2 flex items-center gap-3 font-mono-num text-[11px] text-white/45">
                  <span>{r.date}</span>
                  <span>{r.length}</span>
                  {r.laps && <span>{r.laps} laps</span>}
                </div>
              </div>
              <CircuitThumb points={c?.points} highlight={isAbuDhabi} />
            </button>
          );
        })}
      </div>

      <Modal
        open={modalOpen}
        onOpenChange={(open) => setModalOpen(open)}
        dismissible
        title={loadingModal ? 'Loading classification...' : modalData?.race_name || 'Weekend Results'}
        size="sm"
      >
        {modalData && !loadingModal && (
          <div className="space-y-4 text-xs">
            <div className="flex flex-wrap items-center justify-between gap-2 text-[11px] text-white/65">
              <span>
                Round {modalData.round} • {modalData.year} • {modalData.circuit_name}
              </span>
              <span className="rim-chip rounded-full px-2.5 py-0.5 uppercase font-semibold text-white">
                {modalData.source}
              </span>
            </div>

            <SegmentedControl
              size="sm"
              value={modalTab}
              onValueChange={(v) => setModalTab(v as any)}
              items={[
                { value: 'race', label: 'Race' },
                { value: 'qualifying', label: 'Qualifying' },
                { value: 'sprint', label: 'Sprint' },
                { value: 'pit_stops', label: 'Pit Stops' },
              ]}
            />

            <div className="max-h-[55vh] overflow-y-auto">
              {modalTab === 'race' && (
                modalData.race.length === 0 ? (
                  <p className="py-8 text-center text-white/50">Race classification not published yet.</p>
                ) : (
                  <table className="w-full text-left">
                    <thead>
                      <tr className="border-b border-white/10 text-[10px] uppercase text-white/45">
                        <th className="py-2">Pos</th>
                        <th className="py-2">Driver</th>
                        <th className="py-2">Team</th>
                        <th className="py-2 text-right">Time / Status</th>
                        <th className="py-2 text-right">Pts</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-white/[0.06]">
                      {modalData.race.map((r, i) => (
                        <tr key={i}>
                          <td className="py-2 font-mono-num font-bold text-white">{r.position}</td>
                          <td className="py-2 font-semibold text-white">{r.full_name}</td>
                          <td className="py-2 text-white/60">{r.team_name}</td>
                          <td className="py-2 text-right font-mono-num text-white/80">{r.time}</td>
                          <td className="py-2 text-right font-mono-num font-bold text-white">{r.points}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                )
              )}

              {modalTab === 'qualifying' && (
                modalData.qualifying.length === 0 ? (
                  <p className="py-8 text-center text-white/50">Qualifying data unavailable.</p>
                ) : (
                  <table className="w-full text-left">
                    <thead>
                      <tr className="border-b border-white/10 text-[10px] uppercase text-white/45">
                        <th className="py-2">Pos</th>
                        <th className="py-2">Driver</th>
                        <th className="py-2 text-right">Q1</th>
                        <th className="py-2 text-right">Q2</th>
                        <th className="py-2 text-right">Q3</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-white/[0.06]">
                      {modalData.qualifying.map((q, i) => (
                        <tr key={i}>
                          <td className="py-2 font-mono-num font-bold text-white">{q.position}</td>
                          <td className="py-2 font-semibold text-white">{q.full_name}</td>
                          <td className="py-2 text-right font-mono-num text-white/60">{q.q1}</td>
                          <td className="py-2 text-right font-mono-num text-white/60">{q.q2}</td>
                          <td className="py-2 text-right font-mono-num text-emerald-300 font-semibold">{q.q3}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                )
              )}

              {modalTab === 'sprint' && (
                modalData.sprint.length === 0 ? (
                  <p className="py-8 text-center text-white/50">No Sprint session for this round.</p>
                ) : (
                  <table className="w-full text-left">
                    <thead>
                      <tr className="border-b border-white/10 text-[10px] uppercase text-white/45">
                        <th className="py-2">Pos</th>
                        <th className="py-2">Driver</th>
                        <th className="py-2 text-right">Time</th>
                        <th className="py-2 text-right">Pts</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-white/[0.06]">
                      {modalData.sprint.map((s, i) => (
                        <tr key={i}>
                          <td className="py-2 font-mono-num font-bold text-white">{s.position}</td>
                          <td className="py-2 font-semibold text-white">{s.full_name}</td>
                          <td className="py-2 text-right font-mono-num text-white/80">{s.time}</td>
                          <td className="py-2 text-right font-mono-num font-bold text-white">{s.points}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                )
              )}

              {modalTab === 'pit_stops' && (
                modalData.pit_stops.length === 0 ? (
                  <p className="py-8 text-center text-white/50">No pit stop log available.</p>
                ) : (
                  <table className="w-full text-left">
                    <thead>
                      <tr className="border-b border-white/10 text-[10px] uppercase text-white/45">
                        <th className="py-2">Driver</th>
                        <th className="py-2">Lap</th>
                        <th className="py-2">Stop</th>
                        <th className="py-2 text-right">Duration</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-white/[0.06]">
                      {modalData.pit_stops.map((p, i) => (
                        <tr key={i}>
                          <td className="py-2 font-semibold text-white">{p.driver_id}</td>
                          <td className="py-2 font-mono-num text-white/60">{p.lap}</td>
                          <td className="py-2 font-mono-num text-white/60">#{p.stop}</td>
                          <td className="py-2 text-right font-mono-num text-amber-300">{p.duration}s</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                )
              )}
            </div>
          </div>
        )}
      </Modal>
    </div>
  );
}
