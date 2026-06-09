async function initTicker() {
  const inner = document.getElementById('ticker-inner');
  const [standingsData, calendarData] = await Promise.all([
    API.standings.drivers(2026),
    API.calendar.next(2026),
  ]);
  const items = [];
  if (calendarData?.next_race) {
    items.push(`NEXT / ${calendarData.next_race.name} / ${formatTickerDate(calendarData.next_race.date)}`);
  }
  (standingsData?.standings || []).slice(0, 8).forEach(row => {
    items.push(`P${row.position} ${row.driver.code || row.driver.last_name.toUpperCase()} ${row.points} PTS`);
  });
  if (!items.length) items.push('2026 FORMULA RACING DATA');
  const divider = '<span class="ticker-sep">/</span>';
  const content = items.join(divider);
  inner.innerHTML = `${content}${divider}${content}`;
}

function formatTickerDate(value) {
  return new Date(value).toLocaleDateString('en-GB', { day: 'numeric', month: 'short' }).toUpperCase();
}
