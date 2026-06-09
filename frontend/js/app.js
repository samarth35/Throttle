function showToast(message, type = 'info') {
  let container = document.getElementById('toast-container');
  if (!container) {
    container = document.createElement('div');
    container.id = 'toast-container';
    document.body.appendChild(container);
  }
  const toast = document.createElement('div');
  toast.className = `toast toast-${type}`;
  toast.textContent = message;
  container.appendChild(toast);
  setTimeout(() => toast.remove(), 3200);
}

window._liveRaceRound = null;
let countdownTimer = null;

const FALLBACK_CIRCUIT_PROFILES = {
  catalunya: {
    length: '4.657 km',
    laps: '66',
    coordinates: `
      2.261221,41.570034 2.259727,41.568259 2.258901,41.567264
      2.258042,41.566249 2.257143,41.565168 2.256836,41.564803
      2.256738,41.564721 2.256650,41.564663 2.256574,41.564637
      2.256438,41.564624 2.256314,41.564630 2.256222,41.564648
      2.256133,41.564684 2.255823,41.564832 2.255725,41.564865
      2.255549,41.564894 2.255407,41.564894 2.255204,41.564861
      2.255089,41.564807 2.254229,41.564326 2.254109,41.564281
      2.253985,41.564247 2.253819,41.564205 2.253662,41.564187
      2.253525,41.564187 2.253376,41.564193 2.253210,41.564209
      2.253049,41.564248 2.252855,41.564320 2.252755,41.564375
      2.252663,41.564435 2.252580,41.564491 2.252360,41.564707
      2.252252,41.564874 2.252174,41.565060 2.252154,41.565191
      2.252134,41.565347 2.252139,41.565512 2.252172,41.565687
      2.252265,41.565965 2.252367,41.566189 2.252477,41.566365
      2.252595,41.566504 2.254089,41.568282 2.254179,41.568345
      2.254304,41.568400 2.254537,41.568443 2.254685,41.568430
      2.254805,41.568403 2.254943,41.568345 2.255099,41.568251
      2.255199,41.568166 2.255319,41.567986 2.255362,41.567850
      2.255374,41.567639 2.255364,41.567513 2.255322,41.567371
      2.255241,41.567232 2.255091,41.567017 2.254006,41.565748
      2.253976,41.565662 2.253974,41.565587 2.254001,41.565497
      2.254051,41.565435 2.254106,41.565383 2.254192,41.565338
      2.254299,41.565310 2.254383,41.565299 2.254520,41.565319
      2.254583,41.565338 2.256214,41.565890 2.256440,41.565995
      2.256665,41.566124 2.256891,41.566284 2.257051,41.566429
      2.257700,41.567191 2.257770,41.567305 2.257800,41.567384
      2.257773,41.567509 2.257690,41.567621 2.257562,41.567710
      2.257266,41.567841 2.257105,41.567939 2.257016,41.568014
      2.256928,41.568110 2.256879,41.568175 2.256471,41.568903
      2.256008,41.569723 2.255971,41.569864 2.255971,41.570008
      2.255990,41.570119 2.256020,41.570226 2.256111,41.570350
      2.256181,41.570434 2.256331,41.570557 2.256480,41.570644
      2.261670,41.572636 2.261852,41.572713 2.261947,41.572789
      2.261993,41.572862 2.262005,41.572950 2.261968,41.573048
      2.261907,41.573126 2.261819,41.573190 2.261691,41.573263
      2.261484,41.573331 2.261356,41.573354 2.261179,41.573372
      2.261027,41.573377 2.260874,41.573370 2.260707,41.573338
      2.260475,41.573254 2.260316,41.573185 2.260094,41.573039
      2.259874,41.572921 2.259722,41.572870 2.259487,41.572857
      2.259347,41.572880 2.259180,41.572944 2.259046,41.573028
      2.258963,41.573126 2.258896,41.573236 2.258875,41.573357
      2.258869,41.573414 2.258915,41.573574 2.258997,41.573688
      2.259125,41.573781 2.260362,41.574543 2.260484,41.574620
      2.260638,41.574688 2.260778,41.574725 2.260973,41.574748
      2.261165,41.574752 2.261341,41.574725 2.261485,41.574679
      2.261777,41.574540 2.262103,41.574383 2.262385,41.574237
      2.262567,41.574158 2.263182,41.573866 2.263330,41.573788
      2.263424,41.573714 2.263509,41.573628 2.263578,41.573529
      2.263635,41.573397 2.263667,41.573274 2.263669,41.573097
      2.263635,41.572938 2.263464,41.572685 2.261221,41.570034
    `,
  },
};

const CIRCUIT_PROFILES = window.CIRCUIT_DATA || FALLBACK_CIRCUIT_PROFILES;

function buildCircuitPath(coordinates, viewBoxWidth = 260, viewBoxHeight = 210, padding = 14) {
  const points = coordinates.trim().split(/\s+/).map(pair => pair.split(',').map(Number));
  const meanLatitude = points.reduce((total, point) => total + point[1], 0) / points.length;
  const longitudeCorrection = Math.cos(meanLatitude * Math.PI / 180);
  const projected = points.map(([longitude, latitude]) => [
    longitude * longitudeCorrection,
    latitude,
  ]);
  const xs = projected.map(point => point[0]);
  const ys = projected.map(point => point[1]);
  const minX = Math.min(...xs);
  const maxX = Math.max(...xs);
  const minY = Math.min(...ys);
  const maxY = Math.max(...ys);
  const scale = Math.min(
    (viewBoxWidth - (padding * 2)) / (maxX - minX),
    (viewBoxHeight - (padding * 2)) / (maxY - minY),
  );
  const offsetX = (viewBoxWidth - ((maxX - minX) * scale)) / 2;
  const offsetY = (viewBoxHeight - ((maxY - minY) * scale)) / 2;

  return projected.map(([x, y], index) => {
    const svgX = offsetX + ((x - minX) * scale);
    const svgY = offsetY + ((maxY - y) * scale);
    return `${index === 0 ? 'M' : 'L'}${svgX.toFixed(1)} ${svgY.toFixed(1)}`;
  }).join('');
}

async function loadHeroStats() {
  const calendarPromise = API.calendar.next(2026);
  const standingsPromise = API.standings.drivers(2026);

  const calendar = await calendarPromise;
  renderWeekendOverview(calendar);

  const standings = await standingsPromise;
  const leader = standings?.standings?.[0];
  if (leader) {
    document.getElementById('wdc-leader-name').textContent =
      `WDC / ${leader.driver.code || leader.driver.last_name} ${leader.points} pts`;
  } else {
    document.getElementById('wdc-leader-name').textContent = 'WDC feed pending';
  }
}

function renderWeekendOverview(calendar) {
  const race = calendar?.next_race;
  const source = calendar?.source === 'bundled-fallback' ? 'Schedule fallback' : 'Jolpica';
  document.getElementById('board-data-source').textContent = source;
  document.getElementById('nav-data-status').textContent =
    calendar?.source === 'bundled-fallback' ? 'Jolpica fallback' : 'All feeds ready';
  document.getElementById('context-updated').textContent =
    new Date().toLocaleTimeString('en-GB', { hour12: false });

  if (!race) {
    document.getElementById('next-session-name').textContent =
      calendar?.message || 'Schedule unavailable';
    document.getElementById('hero-race-title').innerHTML = 'Schedule<br>unavailable';
    return;
  }

  window._liveRaceRound = race.round;
  const shortName = race.name?.replace(' Grand Prix', '') || 'Next race';
  const date = parseRaceDate(race);
  const dateLabel = date.toLocaleDateString('en-GB', {
    day: '2-digit', month: 'short', year: 'numeric',
  }).toUpperCase();

  document.getElementById('next-race-round').textContent = String(race.round).padStart(2, '0');
  document.getElementById('hero-round-label').textContent = `ROUND ${String(race.round).padStart(2, '0')}`;
  document.getElementById('hero-race-date').textContent = dateLabel;
  document.getElementById('hero-race-title').innerHTML =
    shortName.replace('-', '-<br>').replace(' ', '<br>');
  document.getElementById('context-race-name').textContent = shortName;
  document.getElementById('context-location').textContent =
    `${race.circuit?.city || ''}${race.circuit?.country ? `, ${race.circuit.country}` : ''}`;
  document.getElementById('context-date').textContent = dateLabel;
  document.getElementById('context-round').textContent = `Round ${String(race.round).padStart(2, '0')}`;

  const sessions = collectRaceSessions(race);
  renderWeekendSchedule(sessions);
  const countdownTarget = renderNextSession(sessions, date, race.status === 'live');
  renderCircuitProfile(race.circuit);
  startHeroCountdown(countdownTarget, race.status === 'live');
}

function parseRaceDate(race) {
  const time = race.time || '14:00:00Z';
  return new Date(`${race.date}T${time.endsWith('Z') ? time : `${time}Z`}`);
}

function collectRaceSessions(race) {
  return [
    ['FP1', race.sessions?.FirstPractice],
    ['FP2', race.sessions?.SecondPractice],
    ['FP3', race.sessions?.ThirdPractice],
    ['SPRINT Q', race.sessions?.SprintQualifying],
    ['SPRINT', race.sessions?.Sprint],
    ['QUALIFYING', race.sessions?.Qualifying],
    ['RACE', { date: race.date, time: race.time }],
  ]
    .filter(([, session]) => session?.date)
    .map(([label, session]) => ({
      label,
      date: new Date(`${session.date}T${session.time || '00:00:00Z'}`),
    }))
    .sort((a, b) => a.date - b.date);
}

function renderWeekendSchedule(sessions) {
  const schedule = document.getElementById('weekend-schedule');
  if (!sessions.length) return;
  const grouped = new Map();
  sessions.forEach(session => {
    const day = session.date;
    const key = day.toLocaleDateString('en-GB', {
      weekday: 'short', day: '2-digit', month: 'short',
    }).toUpperCase();
    if (!grouped.has(key)) grouped.set(key, []);
    grouped.get(key).push({
      label: session.label,
      time: day.toLocaleTimeString('en-GB', { hour: '2-digit', minute: '2-digit' }),
    });
  });

  schedule.innerHTML = [...grouped.entries()].map(([day, items]) => `
    <div>
      <span>${day}</span>
      ${items.map(item => `<b>${item.time}</b> ${item.label}`).join('<br>')}
    </div>
  `).join('');
  schedule.style.gridTemplateColumns = `repeat(${Math.min(grouped.size, 3)}, 1fr)`;
}

function renderNextSession(sessions, raceDate, raceIsLive) {
  const now = new Date();
  const upcoming = sessions.find(session => session.date > now);
  const next = upcoming || sessions.at(-1);
  const target = raceIsLive ? raceDate : (next?.date || raceDate);

  document.getElementById('next-session-name').textContent =
    raceIsLive ? 'Race in progress' : (next?.label || 'Race weekend');
  document.getElementById('next-session-time').textContent = target.toLocaleString('en-GB', {
    weekday: 'short',
    day: '2-digit',
    month: 'short',
    hour: '2-digit',
    minute: '2-digit',
  }).toUpperCase();
  return target;
}

function renderCircuitProfile(circuit = {}) {
  const profile = CIRCUIT_PROFILES[circuit.id];
  const path = document.getElementById('circuit-profile-path');
  const contextPath = document.getElementById('context-circuit-path');
  const svg = document.getElementById('circuit-profile-svg');
  document.getElementById('board-circuit-name').textContent =
    circuit.name || 'Circuit profile';
  document.getElementById('board-circuit-length').textContent =
    profile?.length || 'Profile pending';
  document.getElementById('board-race-laps').textContent =
    profile?.laps || '--';

  if (profile) {
    const circuitPath = buildCircuitPath(profile.coordinates);
    path.setAttribute('d', circuitPath);
    contextPath?.setAttribute('d', circuitPath);
    svg.classList.remove('unavailable');
  } else {
    svg.classList.add('unavailable');
  }
}

function startHeroCountdown(targetDate, isLive = false) {
  clearInterval(countdownTimer);

  function update() {
    const difference = targetDate - new Date();
    if (isLive || difference <= 0) {
      document.getElementById('countdown-days').textContent = '00';
      document.getElementById('countdown-hours').textContent = '00';
      document.getElementById('countdown-minutes').textContent = '00';
      return;
    }
    const days = Math.floor(difference / 86400000);
    const hours = Math.floor((difference % 86400000) / 3600000);
    const minutes = Math.floor((difference % 3600000) / 60000);
    document.getElementById('countdown-days').textContent = String(days).padStart(2, '0');
    document.getElementById('countdown-hours').textContent = String(hours).padStart(2, '0');
    document.getElementById('countdown-minutes').textContent = String(minutes).padStart(2, '0');
    document.getElementById('hero-countdown').textContent = `${days}d ${hours}h`;
  }

  update();
  countdownTimer = setInterval(update, 60000);
}

function startHeaderClock() {
  const clock = document.getElementById('header-clock');
  const updated = document.getElementById('context-updated');
  const tick = () => {
    const value = new Date().toLocaleTimeString('en-GB', {
      timeZone: 'Asia/Kolkata',
      hour12: false,
    });
    clock.textContent = `${value} IST`;
    if (updated && updated.textContent === '--:--:--') updated.textContent = value;
  };
  tick();
  setInterval(tick, 1000);
}

document.addEventListener('keydown', event => {
  if (event.ctrlKey || event.metaKey || event.altKey) return;
  if (['INPUT', 'TEXTAREA'].includes(document.activeElement?.tagName)) return;
  const shortcuts = {
    1: 'home', 2: 'live', 3: 'standings', 4: 'drivers',
    5: 'calendar', 6: 'vote', 7: 'journal',
  };
  if (shortcuts[event.key]) goSection(shortcuts[event.key]);
});

document.addEventListener('DOMContentLoaded', () => {
  startHeaderClock();
  loadHeroStats();
  initTicker();
});

window.openLiveResults = function openLiveResults() {
  if (typeof openResultsModal === 'function') openResultsModal();
};
