import { useEffect, useState } from 'react';
import { AmbientBackdrop } from './components/AmbientBackdrop';
import { TopBar, type AppTab } from './components/TopBar';
import { AbuDhabiPrepView } from './components/AbuDhabiPrepView';
import { CircuitMapCanvas } from './components/CircuitMapCanvas';
import { TelemetryPanel } from './components/TelemetryPanel';
import { TimingTower } from './components/TimingTower';
import { SpeedAndSectorsBar } from './components/SpeedAndSectorsBar';
import { RaceControlFeed } from './components/RaceControlFeed';
import { PitWallExtras } from './components/PitWallExtras';
import { StintsView } from './components/StintsView';
import { StandingsView } from './components/StandingsView';
import { CalendarView } from './components/CalendarView';
import { GridAndPredictorView } from './components/GridAndPredictorView';
import { SettingsView } from './components/SettingsView';
import { useLiveStream } from './hooks/useLiveStream';
import { useAppearanceSettings } from './hooks/useAppearanceSettings';
import type { CircuitMeta } from './types/f1';

export default function App() {
  const [activeTab, setActiveTab] = useState<AppTab>('abudhabi');
  const [circuits, setCircuits] = useState<Record<string, CircuitMeta>>({});
  const { settings, updateSetting, resetSettings } = useAppearanceSettings();
  const {
    snapshot,
    wsState,
    selectedDrivers,
    toggleDriverTelemetry,
    selectTelemetryPair,
    setMode,
    setCircuit,
    toggleRecording,
  } = useLiveStream();

  useEffect(() => {
    fetch('/api/v1/circuits')
      .then((res) => (res.ok ? res.json() : null))
      .then((data) => {
        if (data?.circuits) setCircuits(data.circuits);
      })
      .catch(() => {});
  }, []);

  return (
    <div className="relative min-h-screen text-[#F4F7FB] flex flex-col">
      <AmbientBackdrop
        theme={settings.bgTheme}
        intensity={settings.bgIntensity}
        motion={settings.bgMotion}
      />

      <TopBar
        activeTab={activeTab}
        onTabChange={setActiveTab}
        snapshot={snapshot}
        wsState={wsState}
        topbarStyle={settings.topbarStyle}
        onToggleRecording={(enabled) => toggleRecording(enabled)}
      />

      <main className="mx-auto w-full max-w-[1680px] flex-1 px-3 sm:px-5 pt-5">
        {activeTab === 'abudhabi' && (
          <AbuDhabiPrepView
            snapshot={snapshot}
            onLaunchPitWall={() => setActiveTab('pitwall')}
            onToggleRecording={(enabled) => toggleRecording(enabled)}
          />
        )}

        {activeTab === 'pitwall' && (
          <div className="space-y-4 pb-8">
            {snapshot?.fallback_reason && (
              <div className="rim-chip rounded-2xl px-4 py-2 text-center text-[11px] font-medium text-amber-200">
                {snapshot.fallback_reason}
              </div>
            )}

            <SpeedAndSectorsBar
              snapshot={snapshot}
              leaderboard={snapshot?.leaderboard || []}
              onSelectDriver={toggleDriverTelemetry}
            />

            <div className="grid grid-cols-1 xl:grid-cols-12 gap-5 items-start">
              <div className="xl:col-span-7">
                <TimingTower
                  leaderboard={snapshot?.leaderboard || []}
                  selectedDrivers={selectedDrivers}
                  onSelectDriver={toggleDriverTelemetry}
                />
              </div>

              <div className="xl:col-span-5 space-y-5">
                <CircuitMapCanvas
                  snapshot={snapshot}
                  circuits={circuits}
                  selectedDrivers={selectedDrivers}
                  onSelectDriver={toggleDriverTelemetry}
                />
                <TelemetryPanel
                  snapshot={snapshot}
                  selectedDrivers={selectedDrivers}
                  onClearDriver={toggleDriverTelemetry}
                />
                <RaceControlFeed
                  messages={snapshot?.race_control || []}
                  radio={snapshot?.team_radio || []}
                />
              </div>
            </div>

            <PitWallExtras
              snapshot={snapshot}
              onCompareDrivers={selectTelemetryPair}
            />
          </div>
        )}

        {activeTab === 'stints' && (
          <StintsView
            stints={snapshot?.stints || []}
            pitLaneTimes={snapshot?.pit_lane_times || []}
            totalLaps={snapshot?.session?.total_laps ?? null}
          />
        )}

        {activeTab === 'standings' && <StandingsView />}

        {activeTab === 'calendar' && <CalendarView circuits={circuits} />}

        {activeTab === 'grid' && <GridAndPredictorView />}

        {activeTab === 'settings' && (
          <SettingsView
            settings={settings}
            onUpdateSetting={updateSetting}
            onReset={resetSettings}
            snapshot={snapshot}
            circuits={circuits}
            onModeChange={(mode) => setMode(mode)}
            onCircuitChange={(cid) => setCircuit(cid)}
            onToggleRecording={(enabled) => toggleRecording(enabled)}
          />
        )}
      </main>
    </div>
  );
}
