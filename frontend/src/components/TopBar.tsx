import { Button, Glass, Switch, TabBar } from 'glisse';
import {
  Calendar,
  Cpu,
  Flame,
  Gauge,
  Layers,
  SlidersHorizontal,
  Trophy,
  Zap,
} from 'lucide-react';
import type { LiveSnapshot } from '../types/f1';
import type { WsConnectionState } from '../hooks/useLiveStream';

export type AppTab = 'abudhabi' | 'pitwall' | 'stints' | 'standings' | 'calendar' | 'grid' | 'settings';

interface TopBarProps {
  activeTab: AppTab;
  onTabChange: (tab: AppTab) => void;
  snapshot: LiveSnapshot | null;
  wsState: WsConnectionState;
  topbarStyle?: 'clear' | 'frosted';
  lowLagMode: boolean;
  onToggleLowLag: (enabled: boolean) => void;
  onToggleRecording: (enabled: boolean) => void;
}

const SOURCE_LABEL: Record<string, string> = {
  signalr: 'SignalR',
  openf1: 'OpenF1',
  sqlite_replay: 'Replay',
  simulator: 'Yas Sim',
};

function flagBadge(status?: string, message?: string) {
  const s = (status || '1').toString();
  const m = (message || 'AllClear').toUpperCase();
  if (s === '5' || m.includes('RED')) return { label: 'Red flag', cls: 'bg-red-600/85 text-white border-red-300/40' };
  if (s === '4' || m.includes('SC') || m.includes('SAFETY')) return { label: 'Safety car', cls: 'bg-amber-400 text-black border-amber-200' };
  if (s === '6' || s === '7' || m.includes('VSC')) return { label: 'VSC', cls: 'bg-amber-400/90 text-black border-amber-200' };
  if (s === '2' || m.includes('YELLOW')) return { label: 'Yellow', cls: 'bg-yellow-300 text-black border-yellow-100' };
  return { label: 'Track clear', cls: 'bg-emerald-500/15 text-emerald-300 border-emerald-400/35' };
}

export function TopBar({
  activeTab,
  onTabChange,
  snapshot,
  wsState,
  topbarStyle = 'clear',
  lowLagMode,
  onToggleLowLag,
  onToggleRecording,
}: TopBarProps) {
  const source = snapshot?.source || 'simulator';
  const sourceLabel = SOURCE_LABEL[source] || 'Yas Sim';
  const flag = flagBadge(snapshot?.track_status?.status, snapshot?.track_status?.message);
  const lapCur = snapshot?.session?.current_lap;
  const lapTot = snapshot?.session?.total_laps;
  const glassVariant = topbarStyle === 'clear' ? 'clear' : 'regular';

  return (
    <header
      className="throttle-topbar sticky top-3 z-40 mx-auto w-full max-w-[1680px] px-3 sm:px-5"
      data-topbar-style={topbarStyle}
    >
      <div className="flex flex-wrap items-center justify-between gap-3">
        {/* Masthead Wordmark */}
        <Glass variant={glassVariant} className="flex items-center gap-3 rounded-full px-4 py-2">
          <button
            type="button"
            onClick={() => onTabChange('abudhabi')}
            className="flex items-center gap-2.5 text-left focus:outline-none"
          >
            <svg viewBox="0 0 28 28" className="h-5 w-5 shrink-0" aria-hidden="true">
              <defs>
                <linearGradient id="throttle-slash" x1="0" y1="0" x2="1" y2="1">
                  <stop offset="0%" stopColor="#FF3B30" />
                  <stop offset="100%" stopColor="#F59E0B" />
                </linearGradient>
              </defs>
              <path d="M4 22L14 6h5L9 22H4Z" fill="url(#throttle-slash)" />
              <path d="M13 22L20 10h4l-7 12h-4Z" fill="#FFFFFF" fillOpacity="0.92" />
            </svg>
            <span className="font-hero text-base font-extrabold tracking-[0.14em] text-white">
              THROTTLE
            </span>
          </button>

          <span className="h-4 w-px bg-white/15 hidden sm:inline-block" />

          <span className="hidden sm:inline text-[13px] font-medium text-white/75">
            {sourceLabel}
            {wsState !== 'connected' ? ` (${wsState})` : ''}
          </span>
        </Glass>

        {/* Center Glisse Liquid Glass TabBar */}
        <div className="throttle-tabbar no-scrollbar order-3 lg:order-2 w-full lg:w-auto flex justify-center">
          <TabBar
            value={activeTab === 'settings' ? null : activeTab}
            onValueChange={(val) => onTabChange(val as AppTab)}
            items={[
              { value: 'abudhabi', label: 'Abu Dhabi', icon: <Flame className="h-3.5 w-3.5" /> },
              { value: 'pitwall', label: 'Pit Wall', icon: <Gauge className="h-3.5 w-3.5" /> },
              { value: 'stints', label: 'Stints', icon: <Layers className="h-3.5 w-3.5" /> },
              { value: 'standings', label: 'Standings', icon: <Trophy className="h-3.5 w-3.5" /> },
              { value: 'calendar', label: 'Calendar', icon: <Calendar className="h-3.5 w-3.5" /> },
              { value: 'grid', label: 'Grid', icon: <Cpu className="h-3.5 w-3.5" /> },
            ]}
          />
        </div>

        {/* Right Telemetry & Studio Control */}
        <Glass variant={glassVariant} className="order-2 lg:order-3 flex items-center gap-3 rounded-full px-3.5 py-1.5">
          <span className={`rounded-full border px-2.5 py-0.5 text-[13px] font-medium ${flag.cls}`}>
            {flag.label}
          </span>

          {lapCur !== null && lapCur !== undefined && (
            <span className="hidden xl:inline-flex items-center gap-1 font-mono-num text-[13px] font-medium text-white/90">
              Lap {lapCur}
              {lapTot ? `/${lapTot}` : ''}
            </span>
          )}

          {snapshot?.weather?.track_temp !== undefined && snapshot?.weather?.track_temp !== null && (
            <span className="hidden md:inline-flex font-mono-num text-[13px] text-white/75">
              {snapshot.weather.track_temp}°C
            </span>
          )}

          <div className="hidden sm:flex items-center gap-1.5 pl-1">
            <span className={`text-[13px] font-medium ${snapshot?.recording ? 'text-red-400' : 'text-white/65'}`}>
              Rec
            </span>
            <Switch
              aria-label="Toggle SQLite live recording"
              checked={Boolean(snapshot?.recording)}
              onCheckedChange={(checked) => onToggleRecording(checked)}
            />
          </div>

          <Button
            size="sm"
            variant={lowLagMode ? 'filled' : 'glass'}
            tint={lowLagMode ? '#10B981' : undefined}
            aria-label="Toggle Low Lag Mode"
            icon={<Zap className="h-3.5 w-3.5" />}
            onClick={() => onToggleLowLag(!lowLagMode)}
          >
            <span className="hidden md:inline">{lowLagMode ? 'Low Lag' : 'Fast'}</span>
          </Button>

          <Button
            size="sm"
            variant={activeTab === 'settings' ? 'filled' : 'glass'}
            aria-label="Appearance and stream settings"
            icon={<SlidersHorizontal className="h-3.5 w-3.5" />}
            onClick={() => onTabChange(activeTab === 'settings' ? 'abudhabi' : 'settings')}
          >
            <span className="hidden md:inline">Studio</span>
          </Button>
        </Glass>
      </div>
    </header>
  );
}
