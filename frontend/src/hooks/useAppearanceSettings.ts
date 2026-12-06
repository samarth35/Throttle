import { useCallback, useEffect, useRef, useState } from 'react';
import {
  clearCustomBackground,
  loadCustomBackground,
  saveCustomBackground,
  type CustomBgKind,
} from '../utils/customBackgroundStore';

export type BackdropTheme =
  | 'f1_velocity'
  | 'manga_morning'
  | 'washi_papercraft'
  | 'monza_crimson'
  | 'custom';

const VALID_THEMES: readonly BackdropTheme[] = [
  'f1_velocity',
  'manga_morning',
  'washi_papercraft',
  'monza_crimson',
  'custom',
];

export type TopbarStyle = 'clear' | 'frosted';
export type CustomBgFit = 'cover' | 'contain';
export type UiDensity = 'comfortable' | 'compact';
export type CornerStyle = 'rounded' | 'sharp' | 'pill';
export type PerformancePreset = 'ultra' | 'balanced' | 'low_lag';

export interface AppearanceSettings {
  glassBlur: number;
  glassOpacity: number;
  glassSaturation: number;
  glassRim: number;
  topbarStyle: TopbarStyle;
  topbarBlur: number;
  topbarHaze: number;
  accentColor: string;
  bgTheme: BackdropTheme;
  bgIntensity: number;
  bgMotion: boolean;
  lowLagMode: boolean;
  customBgFit: CustomBgFit;
  customBgDim: number;
  customBgBlur: number;
  customBgPlaybackRate: number;
  lightInkMode: boolean;
  uiDensity: UiDensity;
  cornerStyle: CornerStyle;
  fontScale: number;
  streamRefreshMs: number;
}

export interface CustomBackgroundMeta {
  url: string;
  name: string;
  mimeType: string;
  kind: CustomBgKind;
  size: number;
}

export const DEFAULT_APPEARANCE: AppearanceSettings = {
  glassBlur: 26,
  glassOpacity: 0.36,
  glassSaturation: 195,
  glassRim: 0.26,
  topbarStyle: 'clear',
  topbarBlur: 4,
  topbarHaze: 0.08,
  accentColor: '#E10600',
  bgTheme: 'f1_velocity',
  bgIntensity: 1.0,
  bgMotion: true,
  lowLagMode: false,
  customBgFit: 'cover',
  customBgDim: 0.38,
  customBgBlur: 0,
  customBgPlaybackRate: 1.0,
  lightInkMode: false,
  uiDensity: 'comfortable',
  cornerStyle: 'rounded',
  fontScale: 1.0,
  streamRefreshMs: 0,
};

const STORAGE_KEY = 'throttle:appearance:v3';
const SYNC_PREFIX = 'THROTTLE-UI:';

function sanitizeSettings(raw: Partial<AppearanceSettings>): AppearanceSettings {
  const merged = { ...DEFAULT_APPEARANCE, ...raw };
  if (!VALID_THEMES.includes(merged.bgTheme)) {
    merged.bgTheme = 'f1_velocity';
  }
  if (merged.topbarStyle !== 'clear' && merged.topbarStyle !== 'frosted') {
    merged.topbarStyle = 'clear';
  }
  if (merged.customBgFit !== 'cover' && merged.customBgFit !== 'contain') {
    merged.customBgFit = 'cover';
  }
  if (merged.uiDensity !== 'comfortable' && merged.uiDensity !== 'compact') {
    merged.uiDensity = 'comfortable';
  }
  if (merged.cornerStyle !== 'rounded' && merged.cornerStyle !== 'sharp' && merged.cornerStyle !== 'pill') {
    merged.cornerStyle = 'rounded';
  }
  merged.fontScale = Math.max(0.85, Math.min(1.2, Number(merged.fontScale) || 1.0));
  merged.customBgDim = Math.max(0, Math.min(0.85, Number(merged.customBgDim) ?? 0.38));
  merged.customBgBlur = Math.max(0, Math.min(24, Number(merged.customBgBlur) || 0));
  merged.customBgPlaybackRate = Math.max(0.25, Math.min(2.0, Number(merged.customBgPlaybackRate) || 1.0));
  merged.streamRefreshMs = Math.max(0, Math.min(5000, Number(merged.streamRefreshMs) || 0));
  return merged;
}

function loadInitialSettings(): AppearanceSettings {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) return DEFAULT_APPEARANCE;
    return sanitizeSettings(JSON.parse(raw));
  } catch {
    return DEFAULT_APPEARANCE;
  }
}

function toBase64Url(str: string): string {
  const bytes = new TextEncoder().encode(str);
  let bin = '';
  for (let i = 0; i < bytes.length; i++) {
    bin += String.fromCharCode(bytes[i]);
  }
  return btoa(bin).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/g, '');
}

function fromBase64Url(token: string): string {
  const padded = token.replace(/-/g, '+').replace(/_/g, '/') + '==='.slice((token.length + 3) % 4);
  const bin = atob(padded);
  const bytes = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) {
    bytes[i] = bin.charCodeAt(i);
  }
  return new TextDecoder().decode(bytes);
}

export function useAppearanceSettings() {
  const [settings, setSettings] = useState<AppearanceSettings>(loadInitialSettings);
  const [customBg, setCustomBg] = useState<CustomBackgroundMeta | null>(null);
  const activeUrlRef = useRef<string | null>(null);

  useEffect(() => {
    let cancelled = false;
    loadCustomBackground()
      .then((stored) => {
        if (cancelled || !stored) return;
        const url = URL.createObjectURL(stored.blob);
        if (activeUrlRef.current) URL.revokeObjectURL(activeUrlRef.current);
        activeUrlRef.current = url;
        setCustomBg({
          url,
          name: stored.name,
          mimeType: stored.mimeType,
          kind: stored.kind,
          size: stored.size,
        });
      })
      .catch(() => {});

    return () => {
      cancelled = true;
      if (activeUrlRef.current) {
        URL.revokeObjectURL(activeUrlRef.current);
        activeUrlRef.current = null;
      }
    };
  }, []);

  useEffect(() => {
    const html = document.documentElement;
    const isLightInk =
      settings.bgTheme === 'manga_morning' ||
      (settings.bgTheme === 'custom' && settings.lightInkMode);

    html.dataset.backdrop = settings.bgTheme;
    html.dataset.lowLag = settings.lowLagMode ? 'true' : 'false';
    html.dataset.density = settings.uiDensity;
    html.dataset.corners = settings.cornerStyle;
    html.dataset.lightInk = isLightInk ? 'true' : 'false';

    const root = html.style;
    root.fontSize = `${Math.round(settings.fontScale * 100)}%`;
    root.setProperty('--ui-font-scale', String(settings.fontScale));
    root.setProperty('--glass-blur', `${settings.glassBlur}px`);
    root.setProperty('--glass-opacity', String(settings.glassOpacity));
    root.setProperty('--glass-saturation', `${settings.glassSaturation}%`);
    root.setProperty('--glass-rim', String(settings.glassRim));
    root.setProperty('--topbar-blur', `${settings.topbarBlur}px`);
    root.setProperty('--topbar-haze', String(settings.topbarHaze));
    root.setProperty('--glass-accent', settings.accentColor);
    root.setProperty('--lg-fill', settings.accentColor);
    root.setProperty('--lg-rim-shine', String(Math.min(0.65, settings.glassRim * 1.25)));
    root.setProperty('--lg-saturate', (settings.glassSaturation / 100).toFixed(2));
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(settings));
    } catch {
      // ignore storage quota errors
    }
  }, [settings]);

  const updateSetting = useCallback(<K extends keyof AppearanceSettings>(key: K, value: AppearanceSettings[K]) => {
    setSettings((prev) => ({ ...prev, [key]: value }));
  }, []);

  const applyPreset = useCallback((preset: PerformancePreset) => {
    setSettings((prev) => {
      if (preset === 'ultra') {
        return {
          ...prev,
          lowLagMode: false,
          glassBlur: 26,
          glassSaturation: 195,
          bgMotion: true,
          streamRefreshMs: 0,
        };
      }
      if (preset === 'balanced') {
        return {
          ...prev,
          lowLagMode: false,
          glassBlur: 12,
          glassSaturation: 140,
          bgMotion: true,
          streamRefreshMs: 500,
        };
      }
      return {
        ...prev,
        lowLagMode: true,
        bgMotion: false,
        streamRefreshMs: 1000,
      };
    });
  }, []);

  const uploadCustomBackground = useCallback(async (file: File): Promise<CustomBackgroundMeta> => {
    const stored = await saveCustomBackground(file);
    const url = URL.createObjectURL(stored.blob);
    if (activeUrlRef.current) URL.revokeObjectURL(activeUrlRef.current);
    activeUrlRef.current = url;
    const meta: CustomBackgroundMeta = {
      url,
      name: stored.name,
      mimeType: stored.mimeType,
      kind: stored.kind,
      size: stored.size,
    };
    setCustomBg(meta);
    setSettings((prev) => ({ ...prev, bgTheme: 'custom' }));
    return meta;
  }, []);

  const removeCustomBackground = useCallback(async () => {
    await clearCustomBackground().catch(() => {});
    if (activeUrlRef.current) {
      URL.revokeObjectURL(activeUrlRef.current);
      activeUrlRef.current = null;
    }
    setCustomBg(null);
    setSettings((prev) => ({
      ...prev,
      bgTheme: prev.bgTheme === 'custom' ? 'f1_velocity' : prev.bgTheme,
    }));
  }, []);

  const exportSyncToken = useCallback((): string => {
    return `${SYNC_PREFIX}${toBase64Url(JSON.stringify(settings))}`;
  }, [settings]);

  const importSyncToken = useCallback((raw: string): boolean => {
    try {
      const trimmed = raw.trim();
      if (!trimmed) return false;
      const jsonText = trimmed.startsWith(SYNC_PREFIX)
        ? fromBase64Url(trimmed.slice(SYNC_PREFIX.length))
        : trimmed;
      const parsed = JSON.parse(jsonText) as Partial<AppearanceSettings>;
      if (!parsed || typeof parsed !== 'object') return false;
      setSettings(sanitizeSettings(parsed));
      return true;
    } catch {
      return false;
    }
  }, []);

  const resetSettings = useCallback(() => {
    setSettings(DEFAULT_APPEARANCE);
  }, []);

  return {
    settings,
    customBg,
    updateSetting,
    applyPreset,
    uploadCustomBackground,
    removeCustomBackground,
    exportSyncToken,
    importSyncToken,
    resetSettings,
  };
}
