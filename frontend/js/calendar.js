/* ════════════════════════════════════════════════════════════
   calendar.js — Race calendar with results panels
════════════════════════════════════════════════════════════ */

let calendarLoaded  = false;
let _calendarData   = null;
let _openResultRound = null;  // Which round's results panel is open

async function fetchCalendar() {
  if (calendarLoaded && _calendarData) { renderCalendar(_calendarData); return; }
  calendarLoaded = true;

  const grid = document.getElementById('calendar-grid');
  grid.innerHTML = '<div class="spinner-wrap"><div class="spinner"></div></div>';

  const data = await API.calendar.full(2026);
  if (!data?.races?.length) {
    grid.innerHTML = '<div class="empty-state"><h3>Calendar unavailable</h3><p>Could not load the season schedule.</p></div>';
    return;
  }
  _calendarData = data;
  renderCalendar(data);
}

function renderCalendar(data) {
  const grid = document.getElementById('calendar-grid');
  grid.innerHTML = '';

  data.races.forEach(race => {
    const card = buildRaceCard(race);
    grid.appendChild(card);
  });
}

function buildRaceCard(race) {
  const wrapper = document.createElement('div');
  wrapper.className = `race-card-wrapper ${race.status}`;
  wrapper.id = `race-wrapper-${race.round}`;

  const isLive = race.status === 'live';
  const isPast = race.status === 'past';

  const sessions = Object.entries(race.sessions || {}).map(([name, value]) =>
    `<span class="session-pill">${sessionLabel(name)} <em>${formatSessionDate(value.date, value.time)}</em></span>`
  ).join('');

  const statusBadge = isLive
    ? `<span class="race-status live">LIVE</span>`
    : `<span class="race-status ${race.status}">${race.status.toUpperCase()}</span>`;

  const showResultsBtn = isPast || isLive || (window._liveRaceRound && window._liveRaceRound === race.round);

  let actionBtn = '';
  if (isLive) {
    actionBtn += `<button class="race-action-btn race-action-live" onclick="goSection('live')">Timing</button>\n       `;
  }
  if (showResultsBtn) {
    actionBtn += `<button class="race-action-btn race-action-results" onclick="openRoundResultsModal(${race.round}, 2026)">Results</button>`;
  }

  wrapper.innerHTML = `
    <article class="race-card ${race.status}${isLive ? ' race-card--live' : ''}" id="race-card-${race.round}">
      <div class="race-card-header">
        <div class="race-round-block">
          <span class="race-round">ROUND ${race.round}</span>
          ${statusBadge}
        </div>
        <div class="race-card-flag-name">
          <span class="race-flag-emoji">${countryCode(race.circuit.country)}</span>
        </div>
      </div>
      <div class="race-card-body">
        <div class="race-name">${race.name}</div>
        <div class="race-circuit">${race.circuit.name} / ${race.circuit.city}, ${race.circuit.country}</div>
        <div class="race-date-row">${formatSessionDate(race.date, race.time)}</div>
        <div class="session-schedule">${sessions}</div>
        ${actionBtn ? `<div class="race-card-footer">${actionBtn}</div>` : ''}
      </div>
    </article>
    <div class="race-results-panel" id="results-panel-${race.round}" hidden></div>
  `;

  return wrapper;
}

/* ── Toggle Race Results ──────────────────────────────────── */
async function toggleRaceResults(round, btn) {
  const panel = document.getElementById(`results-panel-${round}`);
  if (!panel) return;

  if (!panel.hidden) {
    panel.hidden = true;
    btn.textContent = 'Results';
    _openResultRound = null;
    return;
  }

  // Close previously open
  if (_openResultRound && _openResultRound !== round) {
    const oldP = document.getElementById(`results-panel-${_openResultRound}`);
    const oldB = document.querySelector(`#race-card-${_openResultRound} .race-action-results`);
    if (oldP) oldP.hidden = true;
    if (oldB) oldB.textContent = 'Results';
  }

  panel.hidden = false;
  btn.textContent = 'Loading...';
  btn.disabled = true;

  // Fetch all potential session data concurrently
  const [raceData, qualiData, fp1Data, fp2Data, fp3Data] = await Promise.all([
    API.calendar.results(round, 2026).catch(() => ({ available: false })),
    API.calendar.qualifying(round, 2026).catch(() => ({ available: false })),
    API.calendar.genericSession(round, 'FP1', 2026).catch(() => ({ available: false })),
    API.calendar.genericSession(round, 'FP2', 2026).catch(() => ({ available: false })),
    API.calendar.genericSession(round, 'FP3', 2026).catch(() => ({ available: false }))
  ]);

  // Check if sprint exists (based on race data availability or schedule)
  const race = _calendarData?.races?.find(r => r.round === round);
  let sprintData = null;
  let sqData = null;
  if (race?.has_sprint) {
    sprintData = await API.calendar.sprint(round, 2026).catch(() => ({ available: false }));
    sqData = await API.calendar.genericSession(round, 'SQ', 2026).catch(() => ({ available: false }));
  }

  panel.innerHTML = buildResultsPanel(round, { raceData, qualiData, fp1Data, fp2Data, fp3Data, sprintData, sqData }, race);
  btn.textContent = 'Close';
  btn.disabled = false;
  _openResultRound = round;

  // Smooth scroll to panel wrapper with offset for header
  setTimeout(() => {
    const wrapper = document.getElementById(`race-wrapper-${round}`);
    if (wrapper) {
      const y = wrapper.getBoundingClientRect().top + window.scrollY - 80;
      window.scrollTo({ top: y, behavior: 'smooth' });
    }
  }, 50);
}

function buildResultsPanel(round, sessions, race) {
  const { raceData, qualiData, fp1Data, fp2Data, fp3Data, sprintData, sqData } = sessions;

  // Session tabs
  const tabs = [];
  if (fp1Data?.available)   tabs.push({ id: 'fp1',   label: 'FP1',        data: fp1Data?.results   || [] });
  if (sqData?.available)    tabs.push({ id: 'sq',    label: 'Sprint Q',   data: sqData?.results    || [] });
  if (fp2Data?.available)   tabs.push({ id: 'fp2',   label: 'FP2',        data: fp2Data?.results   || [] });
  if (sprintData?.available)tabs.push({ id: 'sprint',label: 'Sprint',     data: sprintData?.results|| [] });
  if (fp3Data?.available)   tabs.push({ id: 'fp3',   label: 'FP3',        data: fp3Data?.results   || [] });
  if (qualiData?.available) tabs.push({ id: 'quali', label: 'Qualifying', data: qualiData?.results || [] });
  if (raceData?.available)  tabs.push({ id: 'race',  label: 'Race',       data: raceData?.results  || [] });

  // Build podium HTML (top 3)
  const podium = (raceData?.podium || []).slice(0, 3);
  const podiumHtml = podium.length ? `
    <div class="results-podium">
      ${podium.map((d, i) => {
        const medals = ['P1', 'P2', 'P3'];
        const name = d.full_name || d.abbreviation || '--';
        const team = d.team_name || d.team || '--';
        return `
          <div class="podium-item podium-p${i + 1}">
            <span class="podium-medal">${medals[i]}</span>
            <strong class="podium-name">${name}</strong>
            <span class="podium-team">${team}</span>
            ${d.time ? `<span class="podium-time">${d.time}</span>` : ''}
          </div>`;
      }).join('')}
    </div>` : '';

  // Session tabs (cleared the duplicate code that used to be here)

  const tabsHtml = tabs.length > 1 ? `
    <div class="results-tabs">
      ${tabs.map((t, i) => `<button class="results-tab ${i === 0 ? 'active' : ''}" onclick="switchResultTab(${round}, '${t.id}', this)">${t.label}</button>`).join('')}
    </div>` : '';

  const tabContents = tabs.map((t, i) => `
    <div class="results-table-wrap ${i === 0 ? '' : 'hidden'}" id="rtab-${round}-${t.id}">
      ${buildResultsTable(t.data, t.id)}
    </div>`).join('');

  if (tabs.length === 0) {
    return `<div class="results-unavailable">
      <p>Results not yet available for this round.</p>
      <p class="muted">Data will appear after the sessions have concluded.</p>
    </div>`;
  }

  return `
    <div class="results-panel-inner">
      <div class="results-panel-header">
        <h3 class="results-panel-title">${race?.name || `Round ${round}`}</h3>
        <span class="results-panel-circuit">${race?.circuit?.name || ''}</span>
      </div>
      ${podiumHtml}
      ${tabsHtml}
      ${tabContents}
    </div>`;
}

function buildResultsTable(drivers, sessionType) {
  if (!drivers?.length) return '<p class="muted results-empty">No data available.</p>';

  const isQualifying = sessionType === 'quali';
  const headers = isQualifying
    ? `<th>Pos</th><th>Driver</th><th>Team</th><th>Q1</th><th>Q2</th><th>Q3</th>`
    : `<th>Pos</th><th>Driver</th><th>Team</th><th>Pts</th><th>Gap / Status</th>`;

  const rows = drivers.map(d => {
    const pos  = d.position ?? '--';
    const name = d.full_name || `${d.abbreviation || ''}`;
    const team = d.team_name || d.team || '--';
    const posClass = pos <= 3 ? `results-pos-p${pos}` : '';

    if (isQualifying) {
      return `<tr>
        <td class="results-pos ${posClass}">${pos}</td>
        <td class="results-name">${name}</td>
        <td class="results-team">${team}</td>
        <td class="results-time">${d.q1 || '--'}</td>
        <td class="results-time">${d.q2 || '--'}</td>
        <td class="results-time">${d.q3 || '--'}</td>
      </tr>`;
    }
    const pts  = d.points !== undefined ? d.points : '--';
    const gap  = d.time || d.status || '--';
    return `<tr>
      <td class="results-pos ${posClass}">${pos}</td>
      <td class="results-name">${name}</td>
      <td class="results-team">${team}</td>
      <td class="results-pts">${pts}</td>
      <td class="results-gap">${gap}</td>
    </tr>`;
  });

  return `<table class="results-table">
    <thead><tr>${headers}</tr></thead>
    <tbody>${rows.join('')}</tbody>
  </table>`;
}

function switchResultTab(round, sessionId, btn) {
  // Deactivate all tabs in this round
  const panel = document.getElementById(`results-panel-${round}`);
  panel.querySelectorAll('.results-tab').forEach(t => t.classList.remove('active'));
  panel.querySelectorAll('.results-table-wrap').forEach(t => t.classList.add('hidden'));
  // Activate clicked
  btn.classList.add('active');
  const content = document.getElementById(`rtab-${round}-${sessionId}`);
  if (content) content.classList.remove('hidden');
}

/* ── Formatters ───────────────────────────────────────────── */
function sessionLabel(name) {
  return {
    FirstPractice:    'FP1',
    SecondPractice:   'FP2',
    ThirdPractice:    'FP3',
    SprintQualifying: 'Sprint Quali',
    Sprint:           'Sprint',
    Qualifying:       'Quali',
  }[name] || name;
}

function formatSessionDate(date, time = '') {
  if (!date) return '--';
  const value = new Date(`${date}T${time || '00:00:00Z'}`);
  return value.toLocaleString('en-GB', {
    weekday: 'short', day: 'numeric', month: 'short',
    hour: '2-digit', minute: '2-digit',
  });
}

function countryCode(country = '') {
  const codes = {
    Australia: 'AUS', China: 'CHN', Japan: 'JPN', USA: 'USA',
    Canada: 'CAN', Monaco: 'MON', Spain: 'ESP', Austria: 'AUT',
    UK: 'GBR', Belgium: 'BEL', Hungary: 'HUN', Netherlands: 'NED',
    Italy: 'ITA', Azerbaijan: 'AZE', Singapore: 'SGP', Mexico: 'MEX',
    Brazil: 'BRA', Qatar: 'QAT', UAE: 'UAE',
  };
  return codes[country] || country.slice(0, 3).toUpperCase() || 'GP';
}
