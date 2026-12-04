export interface SectorInfo {
  value: string;
  overall_fastest: boolean;
  personal_fastest: boolean;
  segments: number[];
}

export interface LeaderboardEntry {
  position: number;
  racing_number: string;
  tla: string;
  full_name: string;
  team_name: string;
  team_colour: string;
  headshot_url?: string | null;
  team_logo?: string | null;
  gap_to_leader: string;
  interval: string;
  last_lap: string;
  best_lap: string;
  is_fastest_lap: boolean;
  sectors: SectorInfo[];
  best_sectors?: string[];
  best_speeds?: Record<string, number>;
  speed_trap: string;
  compound: string;
  tyre_age: number;
  new_tyre: boolean;
  pit_stops: number;
  in_pit: boolean;
  pit_out: boolean;
  retired: boolean;
  stopped: boolean;
  laps: number;
  speed: number;
  drs: number;
}

export interface CarPosition {
  racing_number: string;
  tla: string;
  team_colour: string;
  headshot_url?: string | null;
  team_logo?: string | null;
  position: number;
  x: number;
  y: number;
  status: string;
  speed: number;
  compound: string;
}

export interface TelemetrySample {
  utc: string;
  speed: number;
  rpm: number;
  gear: number;
  throttle: number;
  brake: number;
  drs: number;
}

export interface StintItem {
  stint_number: number;
  compound: string;
  new: boolean;
  total_laps: number;
  start_laps: number;
}

export interface DriverStints {
  racing_number: string;
  tla: string;
  team_name: string;
  team_colour: string;
  headshot_url?: string | null;
  team_logo?: string | null;
  position: number;
  stints: StintItem[];
}

export interface PitLaneEntry {
  utc: string;
  racing_number: string;
  tla: string;
  duration: string;
  lap: number | null;
}

export interface RaceControlItem {
  utc: string;
  category?: string | null;
  flag?: string | null;
  scope?: string | null;
  sector?: string | null;
  racing_number?: string | null;
  lap?: number | null;
  message: string;
}

export interface TeamRadioItem {
  utc: string;
  racing_number: string;
  tla?: string;
  full_name?: string;
  team_name?: string;
  team_colour?: string;
  headshot_url?: string | null;
  path: string;
  audio_url?: string | null;
  transcript?: string | null;
}

export interface SessionBestEntry {
  racing_number: string;
  tla: string;
  full_name: string;
  team_name: string;
  team_colour: string;
  headshot_url?: string | null;
  team_logo?: string | null;
  position: number;
  value: string;
  delta: string;
}

export interface SessionSectorBest {
  sector: number;
  best: SessionBestEntry | null;
  top5: SessionBestEntry[];
}

export interface SpeedTrapEntry {
  racing_number: string;
  tla: string;
  full_name: string;
  team_name: string;
  team_colour: string;
  headshot_url?: string | null;
  team_logo?: string | null;
  position: number;
  speed: number;
}

export interface SessionBests {
  sectors: SessionSectorBest[];
  ideal_lap: string;
  speed_traps: Record<string, SpeedTrapEntry[]>;
}

export interface WeatherData {
  air_temp?: number | null;
  track_temp?: number | null;
  humidity?: number | null;
  pressure?: number | null;
  rainfall?: number | null;
  wind_direction?: number | null;
  wind_speed?: number | null;
}

export interface LiveSnapshot {
  source: 'signalr' | 'openf1' | 'sqlite_replay' | 'simulator' | string;
  mode: 'auto' | 'signalr' | 'openf1' | 'replay' | 'simulator' | string;
  is_live: boolean;
  recording: boolean;
  positions_estimated?: boolean;
  telemetry_estimated?: boolean;
  circuit_id: string;
  fallback_reason?: string;
  session: {
    session_key: string;
    meeting_name: string;
    circuit: string;
    country: string;
    session_name: string;
    session_type: string;
    current_lap: number | null;
    total_laps: number | null;
    clock: string;
  };
  track_status: {
    status: string;
    message: string;
  };
  weather: WeatherData | null;
  drs_enabled: boolean;
  safety_car: boolean;
  track_points: [number, number][];
  positions: CarPosition[];
  leaderboard: LeaderboardEntry[];
  session_bests?: SessionBests;
  stints: DriverStints[];
  pit_lane_times: PitLaneEntry[];
  race_control: RaceControlItem[];
  team_radio: TeamRadioItem[];
  telemetry: Record<string, TelemetrySample[]>;
  selected_drivers: string[];
  updated_utc: string;
}

export interface CircuitMeta {
  id: string;
  name: string;
  length: string;
  laps: number;
  points: [number, number][];
}

export interface CalendarRace {
  round: number;
  season: number;
  race_name: string;
  date: string;
  time: string;
  datetime: string;
  status: 'completed' | 'live' | 'upcoming';
  circuit_id: string;
  circuit_name: string;
  locality: string;
  country: string;
  length: string;
  laps: number | null;
  has_sprint: boolean;
  sessions: { name: string; datetime: string }[];
}

export interface DriverStanding {
  position: number;
  points: number;
  wins: number;
  driver_id: string;
  code: string;
  number: string;
  full_name: string;
  nationality: string;
  team_name: string;
  team_colour: string;
  headshot_url?: string | null;
  team_logo?: string | null;
}

export interface ConstructorStanding {
  position: number;
  points: number;
  wins: number;
  constructor_id: string;
  name: string;
  nationality: string;
  team_colour: string;
  team_logo?: string | null;
}

export interface GridDriver {
  ergast_id: string;
  tla: string;
  first_name: string;
  last_name: string;
  number: number;
  team: string;
  team_colour: string;
  headshot_url?: string | null;
  team_logo?: string | null;
  flag: string;
  championships: number;
  points: number;
  wins_this_season: number;
  standings_pos: number | null;
}

export interface PredictorStatus {
  status: string;
  db_path: string;
  captured_sessions: number;
  rows: Record<string, number>;
  planned_models: {
    id: string;
    name: string;
    description: string;
    status: string;
  }[];
}

export interface AbuDhabiSession {
  code: string;
  name: string;
  utc: string;
  gst_label: string;
  ist_label: string;
  duration_minutes: number;
  twilight: boolean;
  status: 'completed' | 'live' | 'upcoming';
}

export interface AbuDhabiDossier {
  round: number;
  season: number;
  event_name: string;
  subtitle: string;
  dates: string;
  circuit_id: string;
  circuit_name: string;
  location: string;
  points: [number, number][];
  dossier: {
    length_km: number;
    laps: number;
    race_distance_km: number;
    turns: number;
    drs_zones: number;
    pit_loss_sec: number;
    compounds: string[];
    lap_record: string;
    twilight_note: string;
  };
  sessions: AbuDhabiSession[];
  next_session: AbuDhabiSession;
  readiness: {
    signalr_ready: boolean;
    active_source: string;
    live_mode: string;
    recording: boolean;
    signalr_events: number;
    captured_sessions: number;
  };
}
