import { useCallback, useEffect, useState } from 'react';

export type BackdropTheme =
  | 'f1_velocity'
  | 'washi_papercraft'
  | 'monza_crimson';

const VALID_THEMES: readonly BackdropTheme[] = ['f1_velocity', 'washi_papercraft', 'monza_crimson'];

export type TopbarStyle = 'clear' | 'frosted';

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
};

const STORAGE_KEY = 'throttle:appearance:v3';

function loadInitialSettings(): AppearanceSettings {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) return DEFAULT_APPEARANCE;
    const parsed = { ...DEFAULT_APPEARANCE, ...JSON.parse(raw) };
    if (!VALID_THEMES.includes(parsed.bgTheme)) {
      parsed.bgTheme = 'f1_velocity';
    }
    return parsed;
  } catch {
    return DEFAULT_APPEARANCE;
  }
}

export function useAppearanceSettings() {
  const [settings, setSettings] = useState<AppearanceSettings>(loadInitialSettings);

  useEffect(() => {
    const root = document.documentElement.style;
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

  const resetSettings = useCallback(() => {
    setSettings(DEFAULT_APPEARANCE);
  }, []);

  return { settings, updateSetting, resetSettings };
}
