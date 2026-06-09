const VALID_SECTIONS = ['home', 'live', 'standings', 'drivers', 'calendar', 'vote', 'journal'];
const loadedSections = new Set(['home']);

const SECTION_LOADERS = {
  live: () => fetchLiveTimings(),
  standings: () => fetchStandings(),
  drivers: () => fetchDrivers(),
  calendar: () => fetchCalendar(),
  vote: () => fetchVoteRaces(),
};

function loadSection(id) {
  if (loadedSections.has(id)) return;
  loadedSections.add(id);
  SECTION_LOADERS[id]?.();
}

function updateActiveSection(id) {
  document.querySelectorAll('[data-section]').forEach(control => {
    control.classList.toggle('active', control.dataset.section === id);
  });
}

function sectionTop(section) {
  const header = document.getElementById('main-header')?.offsetHeight || 0;
  return Math.max(0, section.offsetTop - header);
}

function goSection(id, { updateHistory = true } = {}) {
  if (!VALID_SECTIONS.includes(id)) return;
  const section = document.getElementById(id);
  if (!section) return;

  loadSection(id);
  closeMobileMenu();
  const reducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
  window.scrollTo({ top: sectionTop(section), behavior: reducedMotion ? 'auto' : 'smooth' });
  updateActiveSection(id);
  if (updateHistory) history.pushState({ section: id }, '', `#${id}`);

  // Sections above the target can grow as their data arrives. Re-anchor after
  // those async renders settle so the requested heading remains below the nav.
  setTimeout(() => window.scrollTo({ top: sectionTop(section), behavior: 'auto' }), 450);
  setTimeout(() => window.scrollTo({ top: sectionTop(section), behavior: 'auto' }), 1100);
}

function closeMobileMenu() {
  const links = document.getElementById('nav-links');
  const burger = document.getElementById('nav-hamburger');
  links?.classList.remove('open');
  burger?.classList.remove('open');
  burger?.setAttribute('aria-expanded', 'false');
}

document.addEventListener('DOMContentLoaded', () => {
  document.querySelectorAll('[data-section]').forEach(control => {
    control.addEventListener('click', event => {
      event.preventDefault();
      goSection(control.dataset.section);
    });
  });

  const burger = document.getElementById('nav-hamburger');
  const links = document.getElementById('nav-links');
  burger?.addEventListener('click', () => {
    const open = links.classList.toggle('open');
    burger.classList.toggle('open', open);
    burger.setAttribute('aria-expanded', String(open));
  });

  const loaderObserver = new IntersectionObserver(entries => {
    entries.forEach(entry => {
      if (entry.isIntersecting) loadSection(entry.target.id);
    });
  }, { rootMargin: '400px 0px' });

  VALID_SECTIONS.forEach(id => {
    const section = document.getElementById(id);
    if (section) {
      loaderObserver.observe(section);
    }
  });

  let scrollFrame = null;
  window.addEventListener('scroll', () => {
    if (scrollFrame) return;
    scrollFrame = requestAnimationFrame(() => {
      const marker = window.scrollY + (document.getElementById('main-header')?.offsetHeight || 0) + 24;
      const active = [...VALID_SECTIONS].reverse().find(id => {
        const section = document.getElementById(id);
        return section && section.offsetTop <= marker;
      }) || 'home';
      updateActiveSection(active);
      scrollFrame = null;
    });
  }, { passive: true });

  window.addEventListener('popstate', () => {
    const id = location.hash.slice(1) || 'home';
    goSection(VALID_SECTIONS.includes(id) ? id : 'home', { updateHistory: false });
  });

  const initial = location.hash.slice(1);
  if (VALID_SECTIONS.includes(initial) && initial !== 'home') {
    requestAnimationFrame(() => goSection(initial, { updateHistory: false }));
  }
});
