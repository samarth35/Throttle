const TYRE_ABBR = { SOFT: 'S', MEDIUM: 'M', HARD: 'H', INTERMEDIATE: 'I', WET: 'W' };
let liveRefreshTimer = null;
let selectedSessionKey = null;
let liveAvailabilityMessage = 'Live timing is unavailable.';

async function loadWeekendSessions() {
  const data = await API.live.sessions(2026);
  const tabs = document.getElementById('session-tabs');
  if (!tabs || !data?.sessions?.length) {
    liveAvailabilityMessage = data?.message || 'Live timing is unavailable.';
    return null;
  }

  tabs.innerHTML = '';
  const sessions = data.sessions
    .sort((a, b) => new Date(a.date_start) - new Date(b.date_start));
  const now = new Date();
  const activeSession = sessions.find(session => {
    const start = new Date(session.date_start);
    const end = new Date(session.date_end);
    return start <= now && now <= end;
  });
  const latestStartedSession = [...sessions]
    .reverse()
    .find(session => new Date(session.date_start) <= now);
  const selectedSession = activeSession || latestStartedSession || sessions[0];

  sessions.forEach(session => {
      const button = document.createElement('button');
      button.className = `session-tab ${session.session_key === selectedSession.session_key ? 'active' : ''}`;
      button.textContent = session.session_name;
      button.dataset.sessionKey = session.session_key;
      button.addEventListener('click', () => {
        tabs.querySelectorAll('.session-tab').forEach(tab => tab.classList.remove('active'));
        button.classList.add('active');
        selectedSessionKey = session.session_key;
        fetchLiveTimings(session.session_key, session);
      });
      tabs.appendChild(button);
    });

  selectedSessionKey = selectedSession.session_key;
  return selectedSession;
}

async function fetchLiveTimings(sessionKey = selectedSessionKey, knownSession = null) {
  const badge = document.getElementById('live-session-badge');
  const name = document.getElementById('live-session-name');
  const tbody = document.getElementById('live-tbody');
  if (badge) badge.textContent = 'CONNECTING';

  if (!sessionKey) {
    const selectedSession = await loadWeekendSessions();
    sessionKey = selectedSessionKey;
    knownSession = knownSession || selectedSession;
  }

  let session = knownSession;
  if (!session) {
    const sessionData = await API.live.session(2026);
    session = sessionData?.session;
    sessionKey = sessionKey || session?.session_key;
  }
  if (!sessionKey) return showLiveUnavailable(tbody, name, badge);

  const now = new Date();
  const start = session?.date_start ? new Date(session.date_start) : null;
  const end = session?.date_end ? new Date(session.date_end) : null;
  const isLive = Boolean(start && end && start <= now && now <= end);

  if (name && session) name.textContent = `${session.country_name} / ${session.session_name}`;
  if (badge) badge.textContent = isLive ? 'LIVE' : 'SESSION DATA';

  const data = await API.live.timings(sessionKey);
  if (!data?.leaderboard?.length) {
    liveAvailabilityMessage = data?.message || (isLive
      ? 'The live session is connected, but timing samples have not arrived yet.'
      : 'No timing samples are available for this session.');
    return showLiveUnavailable(tbody, name, badge);
  }

  renderLeaderboard(tbody, data.leaderboard);
  updateWeatherCards(data.weather);
  updateRaceControlCards(data.drs_enabled, data.safety_car);
  renderRaceControl(data.race_control);

  clearInterval(liveRefreshTimer);
  if (isLive) liveRefreshTimer = setInterval(() => fetchLiveTimings(sessionKey, session), 5000);
}

function renderLeaderboard(tbody, leaderboard) {
  tbody.innerHTML = '';
  leaderboard.forEach((entry, index) => {
    const colour = entry.team_colour ? `#${entry.team_colour}` : '#e3281c';
    const tyre = entry.compound ? (TYRE_ABBR[entry.compound] || entry.compound[0]) : '?';
    const row = document.createElement('tr');
    if (index === 0) row.classList.add('pos-1');
    row.innerHTML = `
      <td><span class="pos-num">${entry.position}</span></td>
      <td class="driver-name-cell"><span class="driver-code" style="color:${colour}">${entry.name_acronym || '---'}</span>${entry.full_name || 'Unknown'}</td>
      <td><span class="team-dot" style="background:${colour}"></span>${entry.team_name || '--'}</td>
      <td class="lap-time">${formatLap(entry.last_lap)}</td>
      <td class="gap-val">${formatSector(entry.sector_1)}</td>
      <td class="gap-val">${formatSector(entry.sector_2)}</td>
      <td class="gap-val">${formatSector(entry.sector_3)}</td>
      <td class="gap-val">${index === 0 ? 'LEADER' : formatGap(entry.gap_to_leader)}</td>
      <td><span class="tyre-badge tyre-${tyre}">${tyre}</span></td>`;
    tbody.appendChild(row);
  });
}

function renderRaceControl(messages = []) {
  const feed = document.getElementById('race-control-feed');
  if (!feed) return;
  if (!messages.length) {
    feed.innerHTML = '<p class="muted">No race-control messages for this session.</p>';
    return;
  }
  feed.innerHTML = messages.slice(-8).reverse().map(item => `
    <div class="control-message">
      <strong>${item.flag || item.category || 'INFO'}</strong><br>${item.message || 'Session update'}
    </div>`).join('');
}

function updateWeatherCards(weather) {
  if (!weather) return;
  document.getElementById('live-track-temp').textContent = `${weather.track_temperature ?? '--'} C`;
  document.getElementById('live-air-temp').textContent = `${weather.air_temperature ?? '--'} C`;
}

function updateRaceControlCards(drsEnabled, scActive) {
  document.getElementById('live-drs').textContent = drsEnabled ? 'ENABLED' : 'DISABLED';
  document.getElementById('live-sc').textContent = scActive ? 'DEPLOYED' : 'CLEAR';
}

function showLiveUnavailable(tbody, name, badge) {
  if (name) name.textContent = 'No session data available';
  if (badge) badge.textContent = 'OFFLINE';
  if (tbody) tbody.innerHTML = `<tr class="loading-row"><td colspan="9">${liveAvailabilityMessage}</td></tr>`;
}

function formatLap(seconds) {
  if (!Number.isFinite(seconds)) return '--';
  const minutes = Math.floor(seconds / 60);
  return `${minutes}:${(seconds % 60).toFixed(3).padStart(6, '0')}`;
}

function formatSector(seconds) {
  return Number.isFinite(seconds) ? seconds.toFixed(3) : '--';
}

function formatGap(value) {
  if (value === null || value === undefined) return '--';
  if (typeof value === 'string') return value.startsWith('+') ? value : `+${value}`;
  return value === 0 ? 'LEADER' : `+${value.toFixed(3)}`;
}
