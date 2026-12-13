const walkthrough = document.querySelector('#walkthrough');
walkthrough.addEventListener('click', event => {
  const selected = event.target.closest('button[data-screen]');
  if (!selected) return;
  for (const button of walkthrough.querySelectorAll('button')) {
    button.setAttribute('aria-pressed', String(button === selected));
  }
  const label = selected.querySelector('b').textContent;
  const screen = document.querySelector('#walk-image');
  screen.src = 'assets/' + selected.dataset.screen + '.webp';
  screen.alt = 'Native GymStack screen for ' + label.toLowerCase();
  document.querySelector('#walk-title').textContent = label;
  document.querySelector('#walk-meta').textContent = selected.dataset.meta || '';
  document.querySelector('#walk-caption').textContent = selected.dataset.caption;
});

const motionToggle = document.querySelector('#motion-toggle');
if (motionToggle) {
  const syncSvgMotion = paused => {
    for (const anim of document.querySelectorAll('.arch-svg animateMotion')) {
      if (paused) {
        anim.closest('svg')?.pauseAnimations?.();
      } else {
        anim.closest('svg')?.unpauseAnimations?.();
      }
      break;
    }
  };
  motionToggle.addEventListener('click', () => {
    const paused = document.body.classList.toggle('motion-paused');
    motionToggle.textContent = paused ? 'Resume motion' : 'Pause motion';
    syncSvgMotion(paused);
  });
}
