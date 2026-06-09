const TEAM_COLOURS_MAP = {
  red_bull: '#3671c6', ferrari: '#e8002d', mclaren: '#ff8000',
  mercedes: '#27f4d2', aston_martin: '#229971', alpine: '#ff87bc',
  williams: '#64c4ff', rb: '#6692ff', racing_bulls: '#6692ff',
  haas: '#b6babd', sauber: '#52e252', audi: '#d8ff00', cadillac: '#f4f2ec',
};
let standingsLoaded = false;

async function fetchStandings() {
  if (standingsLoaded) return;
  standingsLoaded = true;
  await Promise.all([fetchDriverStandings(), fetchTeamStandings()]);
}

async function fetchDriverStandings() {
  const container = document.getElementById('driver-standings-list');
  const data = await API.standings.drivers(2026);
  if (!data?.standings?.length) return renderStandingsEmpty(container);
  container.innerHTML = '';
  data.standings.forEach(row => {
    const colour = TEAM_COLOURS_MAP[row.team.id] || '#e3281c';
    const element = document.createElement('div');
    element.className = 'standing-row';
    element.innerHTML = `<div class="standing-pos">${row.position}</div>
      <div><div class="standing-name">${row.driver.first_name} ${row.driver.last_name}</div><div class="standing-sub"><span class="team-dot" style="background:${colour}"></span>${row.team.name} / ${row.driver.nationality}</div></div>
      <div class="standing-change">W${row.wins}</div><div class="standing-pts">${row.points}<span>PTS</span></div>`;
    container.appendChild(element);
  });
}

async function fetchTeamStandings() {
  const container = document.getElementById('team-standings-list');
  const data = await API.standings.constructors(2026);
  if (!data?.standings?.length) return renderStandingsEmpty(container);
  container.innerHTML = '';
  data.standings.forEach(row => {
    const colour = TEAM_COLOURS_MAP[row.team.id] || '#e3281c';
    const element = document.createElement('div');
    element.className = 'standing-row';
    element.innerHTML = `<div class="standing-pos">${row.position}</div>
      <div><div class="standing-name"><span class="team-dot" style="background:${colour}"></span>${row.team.name}</div><div class="standing-sub">${row.team.nationality}</div></div>
      <div class="standing-change">W${row.wins}</div><div class="standing-pts">${row.points}<span>PTS</span></div>`;
    container.appendChild(element);
  });
}

function renderStandingsEmpty(container) {
  container.innerHTML = '<div class="empty-state"><p>No championship data is available yet.</p></div>';
}

function switchStandingsTab(which) {
  document.getElementById('panel-drivers').hidden = which !== 'drivers';
  document.getElementById('panel-teams').hidden = which !== 'teams';
  document.querySelectorAll('.tab').forEach(tab => tab.classList.toggle('active', tab.id === `tab-${which}`));
}
