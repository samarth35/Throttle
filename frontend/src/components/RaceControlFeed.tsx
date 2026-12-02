import { AlertTriangle, Volume2 } from 'lucide-react';
import type { RaceControlItem, TeamRadioItem } from '../types/f1';

interface RaceControlFeedProps {
  messages: RaceControlItem[];
  radio: TeamRadioItem[];
}

function flagColor(flag?: string | null, category?: string | null) {
  const f = (flag || category || 'INFO').toUpperCase();
  if (f.includes('RED')) return 'border-l-red-500 bg-red-500/15 text-red-200';
  if (f.includes('YELLOW') || f.includes('SC') || f.includes('SAFETY')) {
    return 'border-l-amber-400 bg-amber-400/15 text-amber-200';
  }
  if (f.includes('GREEN') || f.includes('ENABLE')) return 'border-l-emerald-400 bg-emerald-400/15 text-emerald-200';
  return 'border-l-white/40 bg-white/[0.04] text-white/80';
}

export function RaceControlFeed({ messages, radio }: RaceControlFeedProps) {
  return (
    <div className="grid grid-cols-1 gap-4">
      <div className="liquid-surface rounded-3xl overflow-hidden">
        <div className="flex items-center justify-between border-b border-white/10 px-5 py-3">
          <div className="flex items-center gap-2">
            <AlertTriangle className="h-4 w-4 text-amber-300" />
            <h2 className="font-display text-sm font-bold text-white">FIA race control</h2>
          </div>
          <span className="font-mono-num text-xs text-white/60">
            {messages.length} events
          </span>
        </div>

        <div className="max-h-[260px] space-y-2 overflow-y-auto p-3.5">
          {messages.length === 0 ? (
            <p className="py-4 text-center text-xs text-white/45">No FIA messages in current session.</p>
          ) : (
            messages.slice(0, 15).map((item, idx) => (
              <div
                key={`${item.utc}-${idx}`}
                className={`rounded-xl border border-white/10 border-l-4 px-3.5 py-2.5 text-xs ${flagColor(
                  item.flag,
                  item.category,
                )}`}
              >
                <div className="flex items-center justify-between text-[10px] font-bold uppercase tracking-wider opacity-85">
                  <span>{item.flag || item.category || 'CONTROL'}</span>
                  <span className="font-mono-num">{item.utc?.slice(11, 19) || ''}</span>
                </div>
                <p className="mt-1 text-white/95 leading-snug">{item.message}</p>
              </div>
            ))
          )}
        </div>
      </div>

      {radio.length > 0 && (
        <div className="liquid-surface rounded-3xl overflow-hidden">
          <div className="flex items-center gap-2 border-b border-white/10 px-5 py-3">
            <Volume2 className="h-4 w-4 text-sky-300" />
            <h3 className="font-display text-sm font-bold text-white">Team Radio</h3>
          </div>
          <div className="max-h-[180px] space-y-2 overflow-y-auto p-3.5">
            {radio.slice(0, 8).map((r, idx) => (
              <div
                key={`${r.utc}-${idx}`}
                className="flex items-center justify-between rounded-xl border border-white/10 bg-white/[0.04] px-3.5 py-2 text-xs"
              >
                <div>
                  <span className="font-mono-num font-bold text-white">Car #{r.racing_number}</span>
                  <span className="ml-2 font-mono-num text-[10px] text-white/50">
                    {r.utc?.slice(11, 19) || ''}
                  </span>
                </div>
                {r.audio_url ? (
                  <audio controls preload="none" src={r.audio_url} className="h-7 max-w-[180px]" />
                ) : (
                  <span className="text-[10px] text-white/45">Clip archived</span>
                )}
              </div>
            ))}
          </div>
        </div>
      )}
    </div>
  );
}
