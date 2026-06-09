/* ════════════════════════════════════════════════════════════
   results.js — Full-screen Results Modal
   Shows FP1 / FP2 / FP3 / Qualifying / Sprint / Race results
   for the current or most recent GP weekend.
   Opens as an overlay — no section navigation required.
════════════════════════════════════════════════════════════ */

let _resultsModalData    = null;
let _resultsModalLoaded  = false;
let _activeModalSession  = null;

/* ── Open / Close ─────────────────────────────────────────── */
async function openResultsModal(roundOverride = null, yearOverride = null) {
  const modal = document.getElementById('results-modal');
  if (!modal) return;

  // Show modal immediately with spinner
  modal.hidden = false;
  document.body.style.overflow = 'hidden';

  // Reset body
  document.getElementById('results-modal-title').textContent = 'Loading...';
  document.getElementById('results-modal-kicker').textContent = 'WEEKEND RESULTS';
  document.getElementById('results-modal-meta').textContent = '';
  document.getElementById('results-modal-podium').innerHTML = '';
  document.getElementById('results-modal-tabs').innerHTML = '';
  document.getElementById('results-modal-body').innerHTML = '<div class="spinner-wrap"><div class="spinner"></div></div>';

  try {
    let data;
    if (roundOverride) {
      // Fetch a specific round's worth of data
      data = await _fetchRoundData(roundOverride, yearOverride || 2026);
    } else {
      // Fetch current/most recent weekend
      data = await API.calendar.weekend(2026);
    }

    if (!data || !data.race) {
      renderModalError('No weekend data available.');
      return;
    }

    _resultsModalData = data;
    renderModal(data);
  } catch (err) {
    console.error('[Results Modal]', err);
    renderModalError('Failed to load results. Please try again.');
  }
}

async function _fetchRoundData(round, year) {
  // Load the reliable classification feeds first. Practice classifications
  // depend on slower FastF1 processing and must not block the result modal.
  const [raceData, qualiData, sprintData, calData] = await Promise.all([
    API.calendar.results(round, year).catch(() => ({ available: false })),
    API.calendar.qualifying(round, year).catch(() => ({ available: false })),
    API.calendar.sprint(round, year).catch(() => ({ available: false })),
    API.calendar.race(round, year).catch(() => null),
  ]);

  const race = calData?.race || { name: `Round ${round}`, circuit: {}, status: 'past', round };

  const sessions = {};
  sessions['FP1'] = { available: false, results: [] };
  sessions['FP2'] = { available: false, results: [] };
  sessions['FP3'] = { available: false, results: [] };
  sessions['Sprint Qualifying'] = { available: false, results: [] };
  if (sprintData?.available)   sessions['Sprint']            = { available: true,  results: sprintData.results || [] };
  else                         sessions['Sprint']            = { available: false, results: [] };
  if (qualiData?.available)    sessions['Qualifying']        = { available: true,  results: qualiData.results || [] };
  else                         sessions['Qualifying']        = { available: false, results: [] };
  if (raceData?.available)     sessions['Race']              = { available: true,  results: raceData.results  || [] };
  else                         sessions['Race']              = { available: false, results: [] };

  const podium = raceData?.podium || (raceData?.results || []).slice(0, 3);

  return { round, year, race, sessions, podium: podium || [], status: race.status };
}

function closeResultsModal() {
  const modal = document.getElementById('results-modal');
  if (modal) {
    modal.classList.add('results-modal-exit');
    setTimeout(() => {
      modal.hidden = true;
      modal.classList.remove('results-modal-exit');
      document.body.style.overflow = '';
    }, 200);
  }
}

/* ── Render ───────────────────────────────────────────────── */
function renderModal(data) {
  const { race, sessions, podium, status } = data;

  // Header
  const isLive = status === 'live';
  const kicker = isLive ? 'LIVE WEEKEND' : 'WEEKEND RESULTS';
  document.getElementById('results-modal-kicker').textContent = kicker;
  document.getElementById('results-modal-title').textContent =
    (race.name || `Round ${data.round}`).replace(' Grand Prix', ' GP').toUpperCase();

  const circuitText = [race.circuit?.name, race.circuit?.city, race.circuit?.country]
    .filter(Boolean).join(' / ');
  document.getElementById('results-modal-meta').textContent = circuitText;

  // Podium
  renderModalPodium(podium);

  // Session tabs + content
  const SESSION_ORDER = ['FP1', 'FP2', 'FP3', 'Sprint Qualifying', 'Sprint', 'Qualifying', 'Race'];
  const available = SESSION_ORDER.filter(s => sessions[s]?.available);
  const unavailable = SESSION_ORDER.filter(s => !sessions[s]?.available);

  if (available.length === 0) {
    document.getElementById('results-modal-tabs').innerHTML = '';
    document.getElementById('results-modal-body').innerHTML = `
      <div class="results-modal-empty">
        <p>No session results are available yet for this weekend.</p>
        <p class="muted">Data will appear after each session concludes.</p>
        ${unavailable.length > 0 ? `<div class="sessions-pending">
          ${unavailable.map(s => `<span class="session-pending-pill">${s}</span>`).join('')}
        </div>` : ''}
      </div>`;
    return;
  }

  // Default: show Race if available, else last available session
  const defaultSession = available.includes('Race') ? 'Race'
    : available[available.length - 1];
  _activeModalSession = defaultSession;

  // Build tabs
  const tabsEl = document.getElementById('results-modal-tabs');
  tabsEl.innerHTML = '';
  available.forEach(name => {
    const btn = document.createElement('button');
    btn.className = `results-modal-tab${name === defaultSession ? ' active' : ''}`;
    btn.textContent = name;
    btn.setAttribute('role', 'tab');
    btn.addEventListener('click', () => {
      tabsEl.querySelectorAll('.results-modal-tab').forEach(t => t.classList.remove('active'));
      btn.classList.add('active');
      _activeModalSession = name;
      renderModalSessionTable(sessions[name], name);
    });
    tabsEl.appendChild(btn);
  });

  // Render default session
  renderModalSessionTable(sessions[defaultSession], defaultSession);
}

function renderModalPodium(podium) {
  const el = document.getElementById('results-modal-podium');
  if (!podium?.length) { el.innerHTML = ''; return; }

  const medals = ['P1', 'P2', 'P3'];
  const top3 = podium.slice(0, 3);
  el.innerHTML = `
    <div class="rmodal-podium">
      ${top3.map((d, i) => {
        const name = d.full_name || d.abbreviation || '--';
        const team = d.team_name || d.team || '--';
        return `
          <div class="rmodal-podium-item rmodal-p${i+1}">
            <span class="rmodal-medal">${medals[i]}</span>
            <strong class="rmodal-driver">${name}</strong>
            <span class="rmodal-team">${team}</span>
            ${d.time ? `<span class="rmodal-time">${d.time}</span>` : ''}
          </div>`;
      }).join('')}
    </div>`;
}

function renderModalSessionTable(sessionData, sessionName) {
  const body = document.getElementById('results-modal-body');
  const drivers = sessionData?.results || [];

  if (!drivers.length) {
    body.innerHTML = `<div class="results-modal-empty"><p>No data available for ${sessionName} yet.</p></div>`;
    return;
  }

  const isQuali = sessionName === 'Qualifying' || sessionName === 'Sprint Qualifying';

  const headers = isQuali
    ? `<th>Pos</th><th>Driver</th><th>Team</th><th>Q1</th><th>Q2</th><th>Q3</th>`
    : `<th>Pos</th><th>Driver</th><th>Team</th><th>Pts</th><th>Time / Status</th>`;

  const rows = drivers.map(d => {
    const pos      = d.position ?? '--';
    const name     = d.full_name || d.abbreviation || '--';
    const team     = d.team_name || d.team || '--';
    const posClass = pos <= 3 ? `results-pos-p${pos}` : '';

    if (isQuali) {
      return `<tr>
        <td class="results-pos ${posClass}">${pos}</td>
        <td class="results-name">${name}</td>
        <td class="results-team">${team}</td>
        <td class="results-time">${d.q1 || '--'}</td>
        <td class="results-time">${d.q2 || '--'}</td>
        <td class="results-time">${d.q3 || '--'}</td>
      </tr>`;
    }
    const pts = d.points !== undefined && d.points !== null ? d.points : '--';
    const gap = d.time || d.status || '--';
    return `<tr>
      <td class="results-pos ${posClass}">${pos}</td>
      <td class="results-name">${name}</td>
      <td class="results-team">${team}</td>
      <td class="results-pts">${pts}</td>
      <td class="results-gap">${gap}</td>
    </tr>`;
  });

  body.innerHTML = `
    <div class="rmodal-table-wrap">
      <table class="results-table">
        <thead><tr>${headers}</tr></thead>
        <tbody>${rows.join('')}</tbody>
      </table>
    </div>`;
}

function renderModalError(msg) {
  document.getElementById('results-modal-title').textContent = 'Unavailable';
  document.getElementById('results-modal-body').innerHTML = `
    <div class="results-modal-empty"><p>${msg}</p></div>`;
}

/* ── Init: wire up close button + background click + Escape ── */
document.addEventListener('DOMContentLoaded', () => {
  const modal = document.getElementById('results-modal');
  const closeBtn = document.getElementById('results-modal-close');

  if (closeBtn) closeBtn.addEventListener('click', closeResultsModal);

  // Click outside panel to close
  if (modal) {
    modal.addEventListener('click', (e) => {
      if (e.target === modal) closeResultsModal();
    });
  }

  document.addEventListener('keydown', (e) => {
    if (e.key === 'Escape') {
      const m = document.getElementById('results-modal');
      if (m && !m.hidden) closeResultsModal();
    }
  });
});

/* ── openLiveResults: legacy alias — now opens the modal ──── */
window.openLiveResults = async function () {
  openResultsModal();
};

/* ── openRoundResultsModal: open modal for a specific round ── */
window.openRoundResultsModal = async function(round, year = 2026) {
  openResultsModal(round, year);
};
