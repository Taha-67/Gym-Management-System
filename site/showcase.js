const walkthrough = document.querySelector('#walkthrough');
const stepButtons = [...walkthrough.querySelectorAll('button[data-screen]')];
const walkTitle = document.querySelector('#walk-title');
const walkMeta = document.querySelector('#walk-meta');
const walkCaption = document.querySelector('#walk-caption');
const walkImage = document.querySelector('#walk-image');
const tourToggle = document.querySelector('#tour-toggle');

let tourTimer = null;

function selectStep(selected) {
  for (const button of stepButtons) {
    button.setAttribute('aria-pressed', String(button === selected));
  }
  const label = selected.querySelector('b').textContent;
  walkImage.src = 'assets/' + selected.dataset.screen + '.webp';
  walkImage.alt = 'Native GymStack screen for ' + label.toLowerCase();
  walkTitle.textContent = label;
  walkMeta.textContent = selected.dataset.meta || '';
  walkCaption.textContent = selected.dataset.caption;
}

function stopTour() {
  if (!tourTimer) return;
  clearInterval(tourTimer);
  tourTimer = null;
  if (tourToggle) tourToggle.textContent = 'Play tour';
}

walkthrough.addEventListener('click', event => {
  const selected = event.target.closest('button[data-screen]');
  if (!selected) return;
  if (event.isTrusted) stopTour();
  selectStep(selected);
});

if (tourToggle) {
  tourToggle.addEventListener('click', () => {
    if (tourTimer) {
      stopTour();
      return;
    }
    tourToggle.textContent = 'Stop tour';
    const advance = () => {
      const current = stepButtons.findIndex(b => b.getAttribute('aria-pressed') === 'true');
      const next = stepButtons[(current + 1) % stepButtons.length];
      selectStep(next);
    };
    advance();
    tourTimer = setInterval(advance, 3400);
  });
}

const motionToggle = document.querySelector('#motion-toggle');
if (motionToggle) {
  const syncSvgMotion = paused => {
    for (const svg of document.querySelectorAll('.arch-svg')) {
      if (paused) svg.pauseAnimations?.();
      else svg.unpauseAnimations?.();
    }
  };
  motionToggle.addEventListener('click', () => {
    const paused = document.body.classList.toggle('motion-paused');
    motionToggle.textContent = paused ? 'Resume motion' : 'Pause motion';
    if (paused) stopTour();
    syncSvgMotion(paused);
  });
}
