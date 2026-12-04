import { Button, Glass, SegmentedControl, Select, Slider, Switch } from 'glisse';
import { Palette, Radio, RotateCcw, Sliders, Sparkles } from 'lucide-react';
import type { AppearanceSettings, BackdropTheme, TopbarStyle } from '../hooks/useAppearanceSettings';
import type { CircuitMeta, LiveSnapshot } from '../types/f1';

interface SettingsViewProps {
  settings: AppearanceSettings;
  onUpdateSetting: <K extends keyof AppearanceSettings>(key: K, value: AppearanceSettings[K]) => void;
  onReset: () => void;
  snapshot: LiveSnapshot | null;
  circuits: Record<string, CircuitMeta>;
  onModeChange: (mode: string) => void;
  onCircuitChange: (circuitId: string) => void;
  onToggleRecording: (enabled: boolean) => void;
}

const ACCENT_SWATCHES = [
  { name: 'F1 Scarlet', value: '#E10600' },
  { name: 'Yas Cyan', value: '#22D3EE' },
  { name: 'Papaya', value: '#FF8000' },
  { name: 'Gold', value: '#F59E0B' },
  { name: 'Ultraviolet', value: '#A855F7' },
];

export function SettingsView({
  settings,
  onUpdateSetting,
  onReset,
  snapshot,
  circuits,
  onModeChange,
  onCircuitChange,
  onToggleRecording,
}: SettingsViewProps) {
  const circuitItems = Object.values(circuits).map((c) => ({ value: c.id, label: c.name }));

  return (
    <div className="space-y-6 pb-10">
      <div className="liquid-surface flex flex-wrap items-center justify-between gap-4 rounded-3xl px-6 py-5">
        <h1 className="font-hero text-2xl font-bold text-white">
          Liquid glass studio and stream config
        </h1>
        <Button
          variant="glass"
          size="sm"
          icon={<RotateCcw className="h-3.5 w-3.5" />}
          onClick={onReset}
        >
          Reset defaults
        </Button>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-12 gap-5">
        {/* Optical Liquid Glass Controls */}
        <div className="lg:col-span-6 liquid-surface rounded-3xl p-6 space-y-6">
          <div className="flex items-center gap-2.5">
            <Sliders className="h-4 w-4 text-[#E10600]" />
            <h2 className="font-display text-base font-bold text-white">Liquid Glass Optics</h2>
          </div>

          <div className="space-y-4">
            <div className="space-y-2">
              <div className="flex items-center justify-between text-xs">
                <span className="text-white/80 font-medium">Backdrop Blur Intensity</span>
                <span className="font-mono-num text-white/70">{settings.glassBlur}px</span>
              </div>
              <Slider
                aria-label="Backdrop Blur Intensity"
                min={4}
                max={48}
                step={1}
                value={settings.glassBlur}
                onValueChange={(v) => onUpdateSetting('glassBlur', v)}
              />
            </div>

            <div className="space-y-2">
              <div className="flex items-center justify-between text-xs">
                <span className="text-white/80 font-medium">Glass Surface Density (Opacity)</span>
                <span className="font-mono-num text-white/70">{Math.round(settings.glassOpacity * 100)}%</span>
              </div>
              <Slider
                aria-label="Glass Surface Density"
                min={10}
                max={78}
                step={1}
                value={Math.round(settings.glassOpacity * 100)}
                onValueChange={(v) => onUpdateSetting('glassOpacity', v / 100)}
              />
            </div>

            <div className="space-y-2">
              <div className="flex items-center justify-between text-xs">
                <span className="text-white/80 font-medium">Chromatic Refraction Saturation</span>
                <span className="font-mono-num text-white/70">{settings.glassSaturation}%</span>
              </div>
              <Slider
                aria-label="Chromatic Refraction Saturation"
                min={100}
                max={260}
                step={5}
                value={settings.glassSaturation}
                onValueChange={(v) => onUpdateSetting('glassSaturation', v)}
              />
            </div>

            <div className="space-y-2">
              <div className="flex items-center justify-between text-xs">
                <span className="text-white/80 font-medium">Specular Rim Lighting</span>
                <span className="font-mono-num text-white/70">{Math.round(settings.glassRim * 100)}%</span>
              </div>
              <Slider
                aria-label="Specular Rim Lighting"
                min={5}
                max={55}
                step={1}
                value={Math.round(settings.glassRim * 100)}
                onValueChange={(v) => onUpdateSetting('glassRim', v / 100)}
              />
            </div>

            <div className="pt-2 space-y-2">
              <span className="block text-xs font-medium text-white/80">Accent Tint</span>
              <div className="flex flex-wrap items-center gap-2.5">
                {ACCENT_SWATCHES.map((sw) => {
                  const active = settings.accentColor.toUpperCase() === sw.value.toUpperCase();
                  return (
                    <button
                      key={sw.value}
                      type="button"
                      onClick={() => onUpdateSetting('accentColor', sw.value)}
                      className={`rim-chip flex items-center gap-2 rounded-full px-3 py-1.5 text-xs font-medium transition-transform ${
                        active ? 'ring-1 ring-white scale-105 text-white' : 'text-white/70 hover:text-white'
                      }`}
                    >
                      <span className="h-3 w-3 rounded-full" style={{ backgroundColor: sw.value }} />
                      {sw.name}
                    </button>
                  );
                })}
              </div>
            </div>

            <div className="etch-divider my-2" />

            <div className="space-y-4">
              <h3 className="font-display text-sm font-bold text-white">Top bar liquid glass</h3>

              <div className="space-y-2">
                <span className="block text-xs font-medium text-white/80">Top bar finish</span>
                <SegmentedControl
                  size="sm"
                  value={settings.topbarStyle}
                  onValueChange={(v) => onUpdateSetting('topbarStyle', v as TopbarStyle)}
                  items={[
                    { value: 'clear', label: 'Clear liquid' },
                    { value: 'frosted', label: 'Smoked frost' },
                  ]}
                />
              </div>

              <div className="space-y-2">
                <div className="flex items-center justify-between text-xs">
                  <span className="text-white/80 font-medium">Top bar blur</span>
                  <span className="font-mono-num text-white/70">{settings.topbarBlur}px</span>
                </div>
                <Slider
                  aria-label="Top bar blur"
                  min={0}
                  max={24}
                  step={1}
                  value={settings.topbarBlur}
                  onValueChange={(v) => onUpdateSetting('topbarBlur', v)}
                />
              </div>

              <div className="space-y-2">
                <div className="flex items-center justify-between text-xs">
                  <span className="text-white/80 font-medium">Top bar haze</span>
                  <span className="font-mono-num text-white/70">{Math.round(settings.topbarHaze * 100)}%</span>
                </div>
                <Slider
                  aria-label="Top bar haze"
                  min={2}
                  max={55}
                  step={1}
                  value={Math.round(settings.topbarHaze * 100)}
                  onValueChange={(v) => onUpdateSetting('topbarHaze', v / 100)}
                />
              </div>
            </div>
          </div>
        </div>

        {/* Generative JS Art Canvas & Live Preview */}
        <div className="lg:col-span-6 space-y-5">
          <div className="liquid-surface rounded-3xl p-6 space-y-5">
            <div className="flex items-center gap-2.5">
              <Palette className="h-4 w-4 text-cyan-300" />
              <h2 className="font-display text-base font-bold text-white">Generative JS Art Backdrop</h2>
            </div>

            <div className="space-y-2">
              <span className="block text-xs font-medium text-white/80">Canvas theme</span>
              <SegmentedControl
                size="sm"
                value={settings.bgTheme}
                onValueChange={(v) => onUpdateSetting('bgTheme', v as BackdropTheme)}
                items={[
                  { value: 'f1_velocity', label: 'F1 Velocity' },
                  { value: 'washi_papercraft', label: 'Papercraft' },
                  { value: 'monza_crimson', label: 'Monza Red' },
                ]}
              />
            </div>

            <div className="space-y-2">
              <div className="flex items-center justify-between text-xs">
                <span className="text-white/80 font-medium">Lightfield Luminance</span>
                <span className="font-mono-num text-white/70">{Math.round(settings.bgIntensity * 100)}%</span>
              </div>
              <Slider
                aria-label="Lightfield Luminance"
                min={30}
                max={145}
                step={5}
                value={Math.round(settings.bgIntensity * 100)}
                onValueChange={(v) => onUpdateSetting('bgIntensity', v / 100)}
              />
            </div>

            <div className="flex items-center justify-between rounded-2xl border border-white/10 bg-white/[0.04] px-4 py-3 text-xs">
              <div>
                <div className="font-semibold text-white">60fps Ribbon & Streamline Motion</div>
                <div className="text-[11px] text-white/50">Pause for static ambient mode</div>
              </div>
              <Switch
                aria-label="Toggle canvas art animation"
                checked={settings.bgMotion}
                onCheckedChange={(v) => onUpdateSetting('bgMotion', v)}
              />
            </div>

            {/* Live Glass Preview Tile */}
            <div
              className="relative overflow-hidden rounded-2xl border border-white/15 p-5"
              style={{
                background:
                  settings.bgTheme === 'washi_papercraft'
                    ? 'linear-gradient(135deg, #E6392E88 0%, #7B3E4B88 48%, #22223B99 100%)'
                    : settings.bgTheme === 'f1_velocity'
                      ? 'linear-gradient(135deg, #E1060088 0%, #FF800066 48%, #22D3EE66 100%)'
                      : `linear-gradient(135deg, ${settings.accentColor}88 0%, #E1060055 50%, #F59E0B55 100%)`,
              }}
            >
              <Glass interactive className="rounded-2xl p-4 flex items-center justify-between">
                <div className="flex items-center gap-3">
                  <Sparkles className="h-5 w-5 text-white" />
                  <div>
                    <div className="font-display text-sm font-bold text-white">Live Refraction Preview</div>
                    <div className="text-[11px] text-white/70">
                      Blur {settings.glassBlur}px • Opacity {Math.round(settings.glassOpacity * 100)}% • Sat {settings.glassSaturation}%
                    </div>
                  </div>
                </div>
                <Button variant="filled" tint={settings.accentColor} size="sm">
                  THROTTLE
                </Button>
              </Glass>
            </div>
          </div>

          {/* Live Feed & Simulator Controls */}
          <div className="liquid-surface rounded-3xl p-6 space-y-4">
            <div className="flex items-center gap-2.5">
              <Radio className="h-4 w-4 text-emerald-300" />
              <h2 className="font-display text-base font-bold text-white">Live Telemetry & Simulator</h2>
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-4 text-xs">
              <div className="space-y-1.5">
                <label className="block text-[11px] font-medium text-white/65">Data Feed Mode</label>
                <Select
                  size="sm"
                  aria-label="Data feed mode"
                  value={snapshot?.mode || 'auto'}
                  onValueChange={(val) => onModeChange(val)}
                  items={[
                    { value: 'auto', label: 'Auto (SignalR → OpenF1 → Sim)' },
                    { value: 'signalr', label: 'Official F1 SignalR Live' },
                    { value: 'openf1', label: 'OpenF1 Fallback' },
                    { value: 'replay', label: 'SQLite Session Replay' },
                    { value: 'simulator', label: 'Pit-Wall Simulator' },
                  ]}
                />
              </div>

              {circuitItems.length > 0 && (
                <div className="space-y-1.5">
                  <label className="block text-[11px] font-medium text-white/65">Simulator Circuit</label>
                  <Select
                    size="sm"
                    aria-label="Simulator circuit"
                    value={snapshot?.circuit_id || 'yas_marina'}
                    onValueChange={(val) => onCircuitChange(val)}
                    items={circuitItems}
                  />
                </div>
              )}
            </div>

            <div className="flex items-center justify-between rounded-2xl border border-white/10 bg-white/[0.04] px-4 py-3 text-xs">
              <div>
                <div className="font-semibold text-white">SQLite + JSONL Live Archiver (REC)</div>
                <div className="text-[11px] text-white/50">Persist SignalR packets into data/f1_timing.db</div>
              </div>
              <Switch
                aria-label="Toggle live recording"
                checked={Boolean(snapshot?.recording)}
                onCheckedChange={(checked) => onToggleRecording(checked)}
              />
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
