(function initializeTheme() {
  const storedTheme = localStorage.getItem('apex_theme');
  const preferredTheme = window.matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light';
  document.documentElement.dataset.theme = storedTheme || preferredTheme;

  document.addEventListener('DOMContentLoaded', () => {
    const toggle = document.getElementById('theme-toggle');
    if (!toggle) return;

    const syncToggle = () => {
      const dark = document.documentElement.dataset.theme === 'dark';
      toggle.setAttribute('aria-pressed', String(dark));
      toggle.setAttribute('aria-label', dark ? 'Use light mode' : 'Use dark mode');
      toggle.title = dark ? 'Use light mode' : 'Use dark mode';
    };

    toggle.addEventListener('click', () => {
      const nextTheme = document.documentElement.dataset.theme === 'dark' ? 'light' : 'dark';
      document.documentElement.dataset.theme = nextTheme;
      localStorage.setItem('apex_theme', nextTheme);
      syncToggle();
    });

    syncToggle();
  });
})();
