import { useRef, useState } from 'react';
import { Button, Glass, SegmentedControl, Select, Slider, Switch } from 'glisse';
import {
  Check,
  Copy,
  ImagePlus,
  Palette,
  Radio,
  RotateCcw,
  Sliders,
  Smartphone,
  Sparkles,
  Trash2,
  Zap,
} from 'lucide-react';
import type {
  AppearanceSettings,
  BackdropTheme,
  CornerStyle,
  CustomBackgroundMeta,
  CustomBgFit,
  PerformancePreset,
  TopbarStyle,
  UiDensity,
} from '../hooks/useAppearanceSettings';
import type { CircuitMeta, LiveSnapshot } from '../types/f1';

interface SettingsViewProps {
  settings: AppearanceSettings;
  customBg: CustomBackgroundMeta | null;
  onUpdateSetting: <K extends keyof AppearanceSettings>(key: K, value: AppearanceSettings[K]) => void;
  onApplyPreset: (preset: PerformancePreset) => void;
  onUploadCustomBg: (file: File) => Promise<CustomBackgroundMeta>;
  onRemoveCustomBg: () => Promise<void>;
  onExportSyncToken: () => string;
  onImportSyncToken: (token: string) => boolean;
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

function formatBytes(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
}

export function SettingsView({
  settings,
  customBg,
  onUpdateSetting,
  onApplyPreset,
  onUploadCustomBg,
  onRemoveCustomBg,
  onExportSyncToken,
  onImportSyncToken,
  onReset,
  snapshot,
  circuits,
  onModeChange,
  onCircuitChange,
  onToggleRecording,
}: SettingsViewProps) {
  const fileInputRef = useRef<HTMLInputElement | null>(null);
  const [uploadError, setUploadError] = useState<string | null>(null);
  const [uploading, setUploading] = useState(false);

  const [syncCode, setSyncCode] = useState<string | null>(null);
  const [syncBusy, setSyncBusy] = useState(false);
  const [syncStatus, setSyncStatus] = useState<string | null>(null);
  const [copiedFlag, setCopiedFlag] = useState<'code' | 'token' | null>(null);
  const [importText, setImportText] = useState('');

  const circuitItems = Object.values(circuits).map((c) => ({ value: c.id, label: c.name }));

  const handleFilePicked = async (file: File | undefined | null) => {
    if (!file) return;
    setUploadError(null);
    setUploading(true);
    try {
      await onUploadCustomBg(file);
    } catch (err) {
      setUploadError(err instanceof Error ? err.message : 'Could not save background file.');
    } finally {
      setUploading(false);
      if (fileInputRef.current) fileInputRef.current.value = '';
    }
  };

  const handleGenerateSyncCode = async () => {
    setSyncBusy(true);
    setSyncStatus(null);
    try {
      const res = await fetch('/api/v1/preferences/sync', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ preferences: settings }),
      });
      if (!res.ok) throw new Error(`HTTP ${res.status}`);
      const data = (await res.json()) as { code: string };
      setSyncCode(data.code);
      setSyncStatus('Code valid for 24h on this server. Enter it in THROTTLE Android Settings.');
    } catch {
      setSyncStatus('Server sync unavailable offline — use the Offline Sync Token below instead.');
    } finally {
      setSyncBusy(false);
    }
  };

  const handleCopy = async (value: string, kind: 'code' | 'token') => {
    try {
      await navigator.clipboard.writeText(value);
      setCopiedFlag(kind);
      window.setTimeout(() => setCopiedFlag(null), 1800);
    } catch {
      setSyncStatus('Copy failed — select and copy the text manually.');
    }
  };

  const handleImportToken = () => {
    const ok = onImportSyncToken(importText);
    if (ok) {
      setSyncStatus('Preferences applied from sync token.');
      setImportText('');
    } else {
      setSyncStatus('Invalid sync token format.');
    }
  };

  return (
    <div className="space-y-6 pb-10">
      <div className="liquid-surface flex flex-wrap items-center justify-between gap-4 rounded-3xl px-6 py-5">
        <div>
          <h1 className="font-hero text-2xl font-bold text-white">
            Liquid glass studio &amp; performance
          </h1>
          <p className="text-xs text-white/60 mt-1">
            Customize backdrop media, low-lag rendering, glass optics, and sync your setup to Android.
          </p>
        </div>
        <Button
          variant="glass"
          size="sm"
          icon={<RotateCcw className="h-3.5 w-3.5" />}
          onClick={onReset}
        >
          Reset defaults
        </Button>
      </div>

      {/* Performance & Low Lag Mode */}
      <div className="liquid-surface rounded-3xl p-6 space-y-5">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-center gap-2.5">
            <Zap className="h-4 w-4 text-emerald-300" />
            <h2 className="font-display text-base font-bold text-white">Performance &amp; Low Lag Mode</h2>
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <Button
              size="sm"
              variant={!settings.lowLagMode && settings.glassBlur >= 20 ? 'filled' : 'glass'}
              onClick={() => onApplyPreset('ultra')}
            >
              Ultra Glass
            </Button>
            <Button
              size="sm"
              variant={!settings.lowLagMode && settings.glassBlur < 20 ? 'filled' : 'glass'}
              onClick={() => onApplyPreset('balanced')}
            >
              Balanced
            </Button>
            <Button
              size="sm"
              variant={settings.lowLagMode ? 'filled' : 'glass'}
              tint={settings.lowLagMode ? '#10B981' : undefined}
              onClick={() => onApplyPreset('low_lag')}
            >
              Low Lag
            </Button>
          </div>
        </div>

        <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
          <div className="flex items-center justify-between rounded-2xl border border-white/10 bg-white/[0.04] px-4 py-3 text-xs">
            <div className="pr-3">
              <div className="font-semibold text-white">Low Lag Mode</div>
              <div className="text-[11px] text-white/55">
                Disables GPU backdrop blur, pauses 60fps ambient canvas, caps circuit map to 15fps, and removes CSS shadows/transitions.
              </div>
            </div>
            <Switch
              aria-label="Enable Low Lag Mode"
              checked={settings.lowLagMode}
              onCheckedChange={(v) => onUpdateSetting('lowLagMode', v)}
            />
          </div>

          <div className="flex items-center justify-between rounded-2xl border border-white/10 bg-white/[0.04] px-4 py-3 text-xs gap-4">
            <div>
              <div className="font-semibold text-white">Live Telemetry Cadence</div>
              <div className="text-[11px] text-white/55">Throttle WebSocket UI repaints to save CPU</div>
            </div>
            <div className="w-40 shrink-0">
              <Select
                size="sm"
                aria-label="Live telemetry cadence"
                value={String(settings.streamRefreshMs)}
                onValueChange={(val) => onUpdateSetting('streamRefreshMs', Number(val))}
                items={[
                  { value: '0', label: 'Live 4 Hz' },
                  { value: '500', label: '2 Hz (500ms)' },
                  { value: '1000', label: '1 Hz (1000ms)' },
                  { value: '2000', label: 'Eco (2000ms)' },
                ]}
              />
            </div>
          </div>
        </div>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-12 gap-5">
        {/* Optical Liquid Glass & Layout Controls */}
        <div className="lg:col-span-6 liquid-surface rounded-3xl p-6 space-y-6">
          <div className="flex items-center gap-2.5">
            <Sliders className="h-4 w-4 text-[#E10600]" />
            <h2 className="font-display text-base font-bold text-white">Liquid Glass Optics &amp; Layout</h2>
          </div>

          <div className="space-y-4">
            <div className="space-y-2">
              <div className="flex items-center justify-between text-xs">
                <span className="text-white/80 font-medium">Backdrop Blur Intensity</span>
                <span className="font-mono-num text-white/70">
                  {settings.lowLagMode ? 'Disabled (Low Lag)' : `${settings.glassBlur}px`}
                </span>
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
              <span className="block text-xs font-medium text-white/80">Accent Tint &amp; Custom Picker</span>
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
                <label className="rim-chip flex items-center gap-2 rounded-full px-3 py-1 text-xs font-medium text-white/80 cursor-pointer">
                  <input
                    type="color"
                    aria-label="Custom accent color"
                    value={settings.accentColor}
                    onChange={(e) => onUpdateSetting('accentColor', e.target.value.toUpperCase())}
                    className="h-4 w-4 cursor-pointer rounded border-0 bg-transparent p-0"
                  />
                  <span className="font-mono-num">{settings.accentColor.toUpperCase()}</span>
                </label>
              </div>
            </div>

            <div className="etch-divider my-2" />

            {/* Extended Layout & Typography */}
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
              <div className="space-y-2">
                <span className="block text-xs font-medium text-white/80">UI Density</span>
                <SegmentedControl
                  size="sm"
                  value={settings.uiDensity}
                  onValueChange={(v) => onUpdateSetting('uiDensity', v as UiDensity)}
                  items={[
                    { value: 'comfortable', label: 'Comfortable' },
                    { value: 'compact', label: 'Compact' },
                  ]}
                />
              </div>

              <div className="space-y-2">
                <span className="block text-xs font-medium text-white/80">Corner Geometry</span>
                <SegmentedControl
                  size="sm"
                  value={settings.cornerStyle}
                  onValueChange={(v) => onUpdateSetting('cornerStyle', v as CornerStyle)}
                  items={[
                    { value: 'sharp', label: 'Sharp' },
                    { value: 'rounded', label: 'Rounded' },
                    { value: 'pill', label: 'Pill' },
                  ]}
                />
              </div>
            </div>

            <div className="space-y-2">
              <div className="flex items-center justify-between text-xs">
                <span className="text-white/80 font-medium">Typography Scale</span>
                <span className="font-mono-num text-white/70">{Math.round(settings.fontScale * 100)}%</span>
              </div>
              <Slider
                aria-label="Typography Scale"
                min={90}
                max={115}
                step={5}
                value={Math.round(settings.fontScale * 100)}
                onValueChange={(v) => onUpdateSetting('fontScale', v / 100)}
              />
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

        {/* Backdrop, Custom Media Upload & Live Preview */}
        <div className="lg:col-span-6 space-y-5">
          <div className="liquid-surface rounded-3xl p-6 space-y-5">
            <div className="flex items-center gap-2.5">
              <Palette className="h-4 w-4 text-cyan-300" />
              <h2 className="font-display text-base font-bold text-white">Backdrop &amp; Custom Media</h2>
            </div>

            <div className="space-y-2">
              <span className="block text-xs font-medium text-white/80">Canvas or custom media</span>
              <SegmentedControl
                size="sm"
                value={settings.bgTheme}
                onValueChange={(v) => onUpdateSetting('bgTheme', v as BackdropTheme)}
                items={[
                  { value: 'f1_velocity', label: 'F1 Velocity' },
                  { value: 'manga_morning', label: 'Manga' },
                  { value: 'washi_papercraft', label: 'Papercraft' },
                  { value: 'monza_crimson', label: 'Monza' },
                  { value: 'custom', label: 'Custom' },
                ]}
              />
            </div>

            {/* Custom Background Uploader */}
            <div className="rounded-2xl border border-dashed border-white/20 bg-white/[0.03] p-4 space-y-3">
              <input
                ref={fileInputRef}
                type="file"
                accept="image/*,video/mp4,video/webm"
                className="hidden"
                onChange={(e) => handleFilePicked(e.target.files?.[0])}
              />

              <div className="flex flex-wrap items-center justify-between gap-3">
                <div className="text-xs">
                  <div className="font-semibold text-white">Upload Custom Image, GIF, or Video</div>
                  <div className="text-[11px] text-white/55">
                    PNG, JPG, WebP, animated GIF, MP4, or WebM (up to 50 MB, saved locally in IndexedDB)
                  </div>
                </div>
                <div className="flex items-center gap-2">
                  <Button
                    size="sm"
                    variant="filled"
                    tint={settings.accentColor}
                    icon={<ImagePlus className="h-3.5 w-3.5" />}
                    onClick={() => fileInputRef.current?.click()}
                  >
                    {uploading ? 'Saving...' : customBg ? 'Replace Media' : 'Upload Media'}
                  </Button>
                  {customBg && (
                    <Button
                      size="sm"
                      variant="glass"
                      icon={<Trash2 className="h-3.5 w-3.5" />}
                      onClick={() => onRemoveCustomBg()}
                    >
                      Remove
                    </Button>
                  )}
                </div>
              </div>

              {uploadError && (
                <div className="text-xs font-medium text-red-300">{uploadError}</div>
              )}

              {customBg && (
                <div className="flex items-center gap-3 rounded-xl border border-white/10 bg-black/25 p-2.5">
                  <div className="h-12 w-20 shrink-0 overflow-hidden rounded-lg bg-black/50">
                    {customBg.kind === 'video' ? (
                      <video src={customBg.url} muted loop autoPlay playsInline className="h-full w-full object-cover" />
                    ) : (
                      <img src={customBg.url} alt={customBg.name} className="h-full w-full object-cover" />
                    )}
                  </div>
                  <div className="min-w-0 flex-1 text-xs">
                    <div className="truncate font-semibold text-white">{customBg.name}</div>
                    <div className="text-[11px] text-white/55">
                      {customBg.kind.toUpperCase()} • {formatBytes(customBg.size)}
                    </div>
                  </div>
                </div>
              )}
            </div>

            {settings.bgTheme === 'custom' && (
              <div className="space-y-4 rounded-2xl border border-white/10 bg-white/[0.03] p-4">
                <div className="space-y-2">
                  <span className="block text-xs font-medium text-white/80">Background Fit</span>
                  <SegmentedControl
                    size="sm"
                    value={settings.customBgFit}
                    onValueChange={(v) => onUpdateSetting('customBgFit', v as CustomBgFit)}
                    items={[
                      { value: 'cover', label: 'Fill (Cover)' },
                      { value: 'contain', label: 'Fit (Contain)' },
                    ]}
                  />
                </div>

                <div className="space-y-2">
                  <div className="flex items-center justify-between text-xs">
                    <span className="text-white/80 font-medium">Readability Dim Overlay</span>
                    <span className="font-mono-num text-white/70">{Math.round(settings.customBgDim * 100)}%</span>
                  </div>
                  <Slider
                    aria-label="Readability Dim Overlay"
                    min={0}
                    max={85}
                    step={5}
                    value={Math.round(settings.customBgDim * 100)}
                    onValueChange={(v) => onUpdateSetting('customBgDim', v / 100)}
                  />
                </div>

                <div className="space-y-2">
                  <div className="flex items-center justify-between text-xs">
                    <span className="text-white/80 font-medium">Background Media Blur</span>
                    <span className="font-mono-num text-white/70">{settings.customBgBlur}px</span>
                  </div>
                  <Slider
                    aria-label="Background Media Blur"
                    min={0}
                    max={24}
                    step={1}
                    value={settings.customBgBlur}
                    onValueChange={(v) => onUpdateSetting('customBgBlur', v)}
                  />
                </div>

                {customBg?.kind === 'video' && (
                  <div className="space-y-2">
                    <div className="flex items-center justify-between text-xs">
                      <span className="text-white/80 font-medium">Animation Playback Speed</span>
                      <span className="font-mono-num text-white/70">{settings.customBgPlaybackRate.toFixed(2)}x</span>
                    </div>
                    <Slider
                      aria-label="Animation Playback Speed"
                      min={25}
                      max={200}
                      step={25}
                      value={Math.round(settings.customBgPlaybackRate * 100)}
                      onValueChange={(v) => onUpdateSetting('customBgPlaybackRate', v / 100)}
                    />
                  </div>
                )}

                <div className="flex items-center justify-between text-xs pt-1">
                  <div>
                    <div className="font-semibold text-white">Light Background Ink Mode</div>
                    <div className="text-[11px] text-white/55">Use dark text &amp; frosted light glass for bright wallpapers</div>
                  </div>
                  <Switch
                    aria-label="Light Background Ink Mode"
                    checked={settings.lightInkMode}
                    onCheckedChange={(v) => onUpdateSetting('lightInkMode', v)}
                  />
                </div>
              </div>
            )}

            {settings.bgTheme !== 'custom' && (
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
            )}

            <div className="flex items-center justify-between rounded-2xl border border-white/10 bg-white/[0.04] px-4 py-3 text-xs">
              <div>
                <div className="font-semibold text-white">Animated Backdrop Motion</div>
                <div className="text-[11px] text-white/50">Pause canvas ribbons or custom video playback</div>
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
                    : settings.bgTheme === 'manga_morning'
                      ? 'linear-gradient(135deg, #BAE6FD 0%, #FEF3C7 52%, #38BDF8 100%)'
                      : settings.bgTheme === 'f1_velocity'
                        ? '#000000'
                        : `linear-gradient(135deg, ${settings.accentColor}88 0%, #E1060055 50%, #F59E0B55 100%)`,
              }}
            >
              <Glass interactive className="rounded-2xl p-4 flex items-center justify-between">
                <div className="flex items-center gap-3">
                  <Sparkles className="h-5 w-5 text-white" />
                  <div>
                    <div className="font-display text-sm font-bold text-white">Live Refraction Preview</div>
                    <div className="text-[11px] text-white/70">
                      {settings.lowLagMode
                        ? 'Low Lag Mode Active • Zero GPU Blur'
                        : `Blur ${settings.glassBlur}px • Opacity ${Math.round(settings.glassOpacity * 100)}% • Sat ${settings.glassSaturation}%`}
                    </div>
                  </div>
                </div>
                <Button variant="filled" tint={settings.accentColor} size="sm">
                  THROTTLE
                </Button>
              </Glass>
            </div>
          </div>

          {/* Sync UI Preferences to Native Android App */}
          <div className="liquid-surface rounded-3xl p-6 space-y-4">
            <div className="flex items-center gap-2.5">
              <Smartphone className="h-4 w-4 text-sky-300" />
              <h2 className="font-display text-base font-bold text-white">Sync UI Preferences to Android App</h2>
            </div>

            <p className="text-xs text-white/65">
              Transfer your accent color, glass density, Low Lag Mode, corner style, and theme preset to the native Android app.
            </p>

            <div className="flex flex-wrap items-center gap-3">
              <Button
                size="sm"
                variant="filled"
                tint={settings.accentColor}
                onClick={handleGenerateSyncCode}
              >
                {syncBusy ? 'Generating...' : 'Generate 6-Char Sync Code'}
              </Button>

              {syncCode && (
                <button
                  type="button"
                  onClick={() => handleCopy(syncCode, 'code')}
                  className="rim-chip inline-flex items-center gap-2 rounded-full px-3.5 py-1.5 font-mono-num text-xs font-bold text-white"
                >
                  <span>{syncCode}</span>
                  {copiedFlag === 'code' ? <Check className="h-3.5 w-3.5 text-emerald-300" /> : <Copy className="h-3.5 w-3.5" />}
                </button>
              )}
            </div>

            <div className="space-y-1.5">
              <div className="flex items-center justify-between text-[11px] text-white/60">
                <span>Offline Sync Token (always works without server)</span>
                <button
                  type="button"
                  onClick={() => handleCopy(onExportSyncToken(), 'token')}
                  className="inline-flex items-center gap-1 text-sky-300 hover:underline"
                >
                  {copiedFlag === 'token' ? <Check className="h-3 w-3" /> : <Copy className="h-3 w-3" />}
                  {copiedFlag === 'token' ? 'Copied' : 'Copy Token'}
                </button>
              </div>
              <input
                type="text"
                readOnly
                value={onExportSyncToken()}
                className="w-full rounded-xl border border-white/10 bg-black/25 px-3 py-2 font-mono-num text-[11px] text-white/80 focus:outline-none"
              />
            </div>

            <div className="flex items-center gap-2">
              <input
                type="text"
                placeholder="Paste THROTTLE-UI:... token to import"
                value={importText}
                onChange={(e) => setImportText(e.target.value)}
                className="flex-1 rounded-xl border border-white/10 bg-black/25 px-3 py-2 text-xs text-white placeholder:text-white/40 focus:outline-none"
              />
              <Button size="sm" variant="glass" onClick={handleImportToken}>
                Import
              </Button>
            </div>

            {syncStatus && <div className="text-[11px] text-emerald-300">{syncStatus}</div>}
          </div>

          {/* Live Feed & Simulator Controls */}
          <div className="liquid-surface rounded-3xl p-6 space-y-4">
            <div className="flex items-center gap-2.5">
              <Radio className="h-4 w-4 text-emerald-300" />
              <h2 className="font-display text-base font-bold text-white">Live Telemetry &amp; Simulator</h2>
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
