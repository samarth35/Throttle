let voteLoaded = false;

async function fetchVoteRaces() {
  if (voteLoaded) return;
  voteLoaded = true;

  const list = document.getElementById('vote-race-list');
  const title = document.getElementById('vote-status-title');
  const copy = document.getElementById('vote-status-copy');
  const status = await API.vote.status(getSessionId(), 2026);

  if (!status) {
    list.innerHTML = '<div class="empty-state"><p>Could not reach the voting service.</p></div>';
    return;
  }

  title.textContent = status.voting_open
    ? `${status.eligible_race_name} voting is open`
    : 'Voting is currently closed';
  copy.textContent = status.message;

  if (!status.voting_open) {
    list.innerHTML = '<div class="empty-state"><h3>No race in progress</h3><p>Come back after the lights go out. Practice and qualifying sessions do not open voting.</p></div>';
  } else {
    renderCurrentRaceVote(status);
  }
  if (status.tally?.length) renderVoteResults(status.tally);
}

function renderCurrentRaceVote(status) {
  const list = document.getElementById('vote-race-list');
  const voted = status.voted_round === status.eligible_round;
  list.innerHTML = `
    <div class="vote-race-item ${voted ? 'voted' : ''}">
      <div><div class="vote-name">${status.eligible_race_name}</div><div class="vote-circuit">Round ${status.eligible_round} / live race only</div></div>
      <button class="vote-btn">${voted ? 'Remove vote' : 'Cast vote'}</button>
    </div>`;
  list.querySelector('.vote-btn').addEventListener('click', async () => {
    const result = voted
      ? await API.vote.remove(getSessionId(), 2026)
      : await API.vote.cast(getSessionId(), status.eligible_round, status.eligible_race_name, 2026);
    if (!result) return showToast('The server rejected this vote.', 'error');
    voteLoaded = false;
    fetchVoteRaces();
  });
}

function renderVoteResults(tally) {
  const wrap = document.getElementById('vote-result-wrap');
  const bars = document.getElementById('vote-bars');
  wrap.hidden = false;
  bars.innerHTML = tally.map(item => `
    <div class="vote-bar-row">
      <div><div class="vote-bar-name">${item.race_name}</div><div class="vote-bar-track"><div class="vote-bar-fill" style="width:${item.percentage}%"></div></div></div>
      <div class="vote-bar-pct">${item.percentage}%</div>
    </div>`).join('');
}
