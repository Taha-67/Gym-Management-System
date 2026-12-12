const walkthrough = document.querySelector('#walkthrough');
walkthrough.addEventListener('click', event => {
  const selected = event.target.closest('button[data-screen]');
  if (!selected) return;
  for (const button of walkthrough.querySelectorAll('button')) {
    button.setAttribute('aria-pressed', String(button === selected));
  }
  const screen = document.querySelector('#walk-image');
  screen.src = 'assets/' + selected.dataset.screen + '.webp';
  screen.alt = 'Native GymStack screen for ' + selected.querySelector('b').textContent.toLowerCase();
  document.querySelector('#walk-caption').textContent = selected.dataset.caption;
});
