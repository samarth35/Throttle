/* ════════════════════════════════════════════════════════════
   api.js — All calls go through our FastAPI backend.
   Backend base: http://127.0.0.1:8000
════════════════════════════════════════════════════════════ */

const API = (() => {
  const BASE = window.location.port === '8000'
    ? `${window.location.origin}/api/v1`
    : 'http://127.0.0.1:8000/api/v1';

  async function get(path, params = {}) {
    const url = new URL(`${BASE}${path}`);
    Object.entries(params).forEach(([k, v]) => {
      if (v !== undefined && v !== null) url.searchParams.set(k, v);
    });
    try {
      const res = await fetch(url.toString(), { signal: AbortSignal.timeout(10000) });
      if (!res.ok) throw new Error(`HTTP ${res.status}`);
      return await res.json();
    } catch (e) {
      console.warn(`[API] ${url} →`, e.message);
      return null;
    }
  }

  async function post(path, body = {}) {
    try {
      const res = await fetch(`${BASE}${path}`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(body),
        signal: AbortSignal.timeout(10000),
      });
      if (!res.ok) throw new Error(`HTTP ${res.status}`);
      return await res.json();
    } catch (e) {
      console.warn(`[API POST] ${path} →`, e.message);
      return null;
    }
  }

  async function del(path) {
    try {
      const res = await fetch(`${BASE}${path}`, {
        method: 'DELETE',
        signal: AbortSignal.timeout(10000),
      });
      if (!res.ok) throw new Error(`HTTP ${res.status}`);
      return await res.json();
    } catch (e) {
      console.warn(`[API DELETE] ${path} →`, e.message);
      return null;
    }
  }

  // ── Standings ──────────────────────────────────────────
  const standings = {
    drivers:      (year) => get('/standings/drivers',      year ? { year } : {}),
    constructors: (year) => get('/standings/constructors', year ? { year } : {}),
  };

  // ── Live Timing ────────────────────────────────────────
  const live = {
    ongoing:  ()           => get('/live/ongoing'),
    session:  (year)       => get('/live/session',  year ? { year } : {}),
    sessions: (year)       => get('/live/sessions', year ? { year } : {}),
    timings:  (sessionKey) => get('/live/timings',  sessionKey ? { session_key: sessionKey } : {}),
    weather:  (sessionKey) => get('/live/weather',  sessionKey ? { session_key: sessionKey } : {}),
  };

  // ── Calendar ───────────────────────────────────────────
  const calendar = {
    full:      (year)        => get('/calendar',                   year ? { year } : {}),
    next:      (year)        => get('/calendar/next',              year ? { year } : {}),
    weekend:   (year)        => get('/calendar/weekend',           year ? { year } : {}),
    race:      (round, year) => get(`/calendar/${round}`,          year ? { year } : {}),
    results:   (round, year) => get(`/calendar/${round}/results`,  year ? { year } : {}),
    qualifying:(round, year) => get(`/calendar/${round}/qualifying`,year ? { year } : {}),
    sprint:    (round, year) => get(`/calendar/${round}/sprint`,   year ? { year } : {}),
    genericSession: (round, code, year) => get(`/calendar/${round}/session/${code}`, year ? { year } : {}),
  };

  // ── Driver Profiles ────────────────────────────────────
  const drivers = {
    grid:    (year) => get('/driver-profiles', year ? { year } : {}),
    profile: (driverId) => get(`/driver-profiles/${driverId}`),
  };

  // ── Vote ───────────────────────────────────────────────
  const vote = {
    status: (sessionId, year) => get('/vote', { session_id: sessionId, ...(year ? { year } : {}) }),
    cast:   (sessionId, raceRound, raceName, year) =>
      post(`/vote${year ? `?year=${year}` : ''}`, {
        session_id: sessionId,
        race_round: raceRound,
        race_name:  raceName,
      }),
    remove: (sessionId, year) =>
      del(`/vote/${sessionId}${year ? `?year=${year}` : ''}`),
  };

  // ── Legacy CRUD (still served by backend) ─────────────
  const crud = {
    drivers:  () => get('/drivers'),
    teams:    () => get('/teams'),
    seasons:  () => get('/seasons'),
    circuits: () => get('/circuits'),
  };

  return { standings, live, calendar, drivers, vote, crud };
})();

/* ── Session ID (browser fingerprint stored in localStorage) ── */
function getSessionId() {
  let id = localStorage.getItem('f1_session_id');
  if (!id) {
    id = 'sess_' + Math.random().toString(36).slice(2) + Date.now().toString(36);
    localStorage.setItem('f1_session_id', id);
  }
  return id;
}
