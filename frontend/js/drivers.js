const TEAM_COLOURS = {
  Mercedes: '#27f4d2', Ferrari: '#e8002d', McLaren: '#ff8000',
  'Red Bull Racing': '#3671c6', Alpine: '#ff87bc', 'Racing Bulls': '#6692ff',
  'Haas F1 Team': '#b6babd', Williams: '#64c4ff', Audi: '#d8ff00',
  Cadillac: '#f4f2ec', 'Aston Martin': '#229971',
};
let allDriverData = [];
let driversLoaded = false;

async function fetchDrivers() {
  if (driversLoaded) return;
  driversLoaded = true;
  const grid = document.getElementById('driver-grid');
  const data = await API.drivers.grid(2026);
  if (!data?.drivers) {
    grid.innerHTML = '<div class="empty-state"><h3>Driver data unavailable</h3></div>';
    return;
  }
  allDriverData = data.drivers;
  renderDriverGrid(allDriverData);
  document.getElementById('driver-search')?.addEventListener('input', event => {
    const query = event.target.value.toLowerCase().trim();
    renderDriverGrid(allDriverData.filter(driver =>
      `${driver.first_name} ${driver.last_name} ${driver.team}`.toLowerCase().includes(query)
    ));
  });
}

function renderDriverGrid(drivers) {
  const grid = document.getElementById('driver-grid');
  grid.innerHTML = '';
  drivers.forEach(driver => {
    const colour = TEAM_COLOURS[driver.team] || '#e3281c';
    const card = document.createElement('button');
    card.className = 'driver-card';
    card.style.setProperty('--team-color', colour);
    card.innerHTML = `
      <div class="driver-card-num">${driver.number}</div>
      <div class="driver-card-flag">${driver.nationality || '2026 grid'}</div>
      <div class="driver-card-code" style="color:${colour}">${driver.ergast_id.slice(0, 3).toUpperCase()}</div>
      <div class="driver-card-name">${driver.first_name}<br>${driver.last_name}</div>
      <div class="driver-card-team">${driver.team}</div>
      <div class="driver-card-pts">${driver.points ?? '--'}</div>
      <div class="driver-card-pts-lbl">points / P${driver.standings_pos ?? '--'}</div>`;
    card.addEventListener('click', () => openDriverModal(driver.ergast_id));
    grid.appendChild(card);
  });
}

async function openDriverModal(driverId) {
  const modal = document.getElementById('driver-modal');
  modal.hidden = false;
  document.body.style.overflow = 'hidden';
  const data = await API.drivers.profile(driverId);
  if (!data?.driver) return;
  const driver = data.driver;
  const season = data.season_2026;
  const colour = TEAM_COLOURS[driver.team] || '#e3281c';
  document.getElementById('modal-driver-number').textContent = driver.number;
  document.getElementById('modal-driver-number').style.color = colour;
  document.getElementById('modal-driver-name').textContent = `${driver.first_name} ${driver.last_name}`;
  document.getElementById('modal-team-badge').textContent = driver.team;
  document.getElementById('m-nat').textContent = driver.nationality || '--';
  document.getElementById('m-dob').textContent = driver.date_of_birth ? fmtDOB(driver.date_of_birth) : '--';
  document.getElementById('m-code').textContent = driver.code || '--';
  document.getElementById('m-champs').textContent = driver.championships;
  document.getElementById('m-wins').textContent = data.career?.race_wins ?? '--';
  document.getElementById('m-podiums').textContent = data.career?.podiums ?? '--';
  document.getElementById('m-poles').textContent = data.career?.poles ?? '--';
  document.getElementById('m-points').textContent = season?.points ?? '--';
}

function fmtDOB(value) {
  return new Date(value).toLocaleDateString('en-GB', { day: 'numeric', month: 'long', year: 'numeric' });
}

document.addEventListener('DOMContentLoaded', () => {
  const modal = document.getElementById('driver-modal');
  const close = () => { modal.hidden = true; document.body.style.overflow = ''; };
  document.getElementById('modal-close')?.addEventListener('click', close);
  modal?.addEventListener('click', event => { if (event.target === modal) close(); });
  document.addEventListener('keydown', event => { if (event.key === 'Escape' && !modal.hidden) close(); });
});
