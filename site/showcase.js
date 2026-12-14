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

const RELEASE_BASE = 'https://github.com/Taha-67/Gym-Management-System/releases/latest/download/';
const PLATFORMS = {
  'windows-x64': {
    name: 'Windows x64',
    heroLabel: 'Download for Windows',
    lead: 'Extract the complete portable folder and open GymStack.exe. Demo mode opens automatically so you can explore right away.',
    primaryLabel: 'Windows x64 ZIP',
    primaryFile: 'GymStack-Local-Setup.zip',
    secondaryLabel: null,
    secondaryFile: null,
    shaFile: 'GymStack-Local-Setup.zip.sha256',
    verification: 'Physical PC + CI tested',
    verified: true,
    os: 'Windows 11 x64 (tested); Windows 10 x64 (untested min)',
    dataDir: '%LOCALAPPDATA%\\GymStack\\data',
    cmd: 'Get-FileHash -Algorithm SHA256 GymStack-Local-Setup.zip',
    note: 'Unsigned EXE; Windows SmartScreen may ask for confirmation before first run.',
  },
  'macos-arm64': {
    name: 'macOS Apple Silicon',
    heroLabel: 'Download for macOS',
    lead: 'Open the disk image, drag GymStack.app into Applications and launch cleanly with a bundled Apple Silicon Java 21 runtime.',
    primaryLabel: 'macOS Silicon DMG',
    primaryFile: 'GymStack-1.5.0-macos-arm64.dmg',
    secondaryLabel: null,
    secondaryFile: null,
    shaFile: 'GymStack-1.5.0-macos-arm64.dmg.sha256',
    verification: 'CI VM tested · No real Mac',
    verified: false,
    os: 'macOS 11+ arm64 (CI VM only; min OS versions untested)',
    dataDir: '~/Library/Application Support/GymStack/data',
    cmd: 'shasum -a 256 -c GymStack-1.5.0-macos-arm64.dmg.sha256',
    note: 'Ad-hoc signed, not notarized. Try opening once, dismiss dialog, then Apple menu > System Settings > Privacy & Security > Security > Open Anyway.',
  },
  'macos-x64': {
    name: 'macOS Intel',
    heroLabel: 'Download for macOS',
    lead: 'Open the disk image, drag GymStack.app into Applications and run locally with a bundled x86_64 Java 21 runtime.',
    primaryLabel: 'macOS Intel DMG',
    primaryFile: 'GymStack-1.5.0-macos-x64.dmg',
    secondaryLabel: null,
    secondaryFile: null,
    shaFile: 'GymStack-1.5.0-macos-x64.dmg.sha256',
    verification: 'CI VM tested · No real Mac',
    verified: false,
    os: 'macOS 11+ x64 (CI VM only; min OS versions untested)',
    dataDir: '~/Library/Application Support/GymStack/data',
    cmd: 'shasum -a 256 -c GymStack-1.5.0-macos-x64.dmg.sha256',
    note: 'Ad-hoc signed, not notarized. Try opening once, dismiss dialog, then Apple menu > System Settings > Privacy & Security > Security > Open Anyway.',
  },
  'linux-x64': {
    name: 'Linux x64',
    heroLabel: 'Download for Linux',
    lead: 'Install the Debian/Ubuntu package or extract the portable archive anywhere and run bin/GymStack with zero system Java needed.',
    primaryLabel: 'Linux x64 .tar.gz',
    primaryFile: 'GymStack-1.5.0-linux-x64.tar.gz',
    secondaryLabel: 'Debian / Ubuntu .deb',
    secondaryFile: 'GymStack-1.5.0-linux-x64.deb',
    shaFile: 'GymStack-1.5.0-linux-x64.tar.gz.sha256',
    verification: 'Xvfb CI tested · No real Linux',
    verified: false,
    os: 'Ubuntu 22.04 CI; Debian 12+ / 24.04 (untested)',
    dataDir: '$XDG_DATA_HOME/GymStack/data (~/.local/share)',
    cmd: 'sha256sum -c GymStack-1.5.0-linux-x64.tar.gz.sha256',
    note: 'Verified headless on Ubuntu 22.04 Xvfb CI (no physical Linux tested); target older/newer distro compatibility from libgtk-3-0/glibc bounds.',
  },
  'linux-arm64': {
    name: 'Linux ARM64',
    heroLabel: 'Download for Linux ARM64',
    lead: 'Install the ARM64 Debian package or portable tarball on 64-bit ARM Linux desktops with bundled Java 21 and OpenJFX.',
    primaryLabel: 'Linux ARM64 .tar.gz',
    primaryFile: 'GymStack-1.5.0-linux-arm64.tar.gz',
    secondaryLabel: 'Debian / Ubuntu .deb',
    secondaryFile: 'GymStack-1.5.0-linux-arm64.deb',
    shaFile: 'GymStack-1.5.0-linux-arm64.tar.gz.sha256',
    verification: 'Xvfb CI tested · No real Linux',
    verified: false,
    os: 'Ubuntu 24.04 ARM64 CI / glibc 2.38+ (others untested)',
    dataDir: '$XDG_DATA_HOME/GymStack/data (~/.local/share)',
    cmd: 'sha256sum -c GymStack-1.5.0-linux-arm64.tar.gz.sha256',
    note: 'OpenJFX 21 aarch64 requires glibc 2.38+ (Ubuntu 24.04 LTS or newer). Verify GTK3 and GL runtime libraries on minimal images.',
  },
};

const platformButtons = [...document.querySelectorAll('.platform-tab[data-platform]')];
const detectedBadge = document.querySelector('#detected-badge');
const heroDownloadCta = document.querySelector('#hero-download-cta');
const dlLead = document.querySelector('#dl-lead');
const dlPrimary = document.querySelector('#dl-primary');
const dlSecondary = document.querySelector('#dl-secondary');
const dlSha = document.querySelector('#dl-sha');
const specTitle = document.querySelector('#spec-title');
const specVerification = document.querySelector('#spec-verification');
const specOs = document.querySelector('#spec-os');
const specFile = document.querySelector('#spec-file');
const specData = document.querySelector('#spec-data');
const specCmd = document.querySelector('#spec-cmd');
const specNote = document.querySelector('#spec-note');
const copyCmdBtn = document.querySelector('#copy-cmd-btn');

function selectPlatform(key, isAuto = false) {
  const info = PLATFORMS[key] || PLATFORMS['windows-x64'];
  for (const button of platformButtons) {
    button.setAttribute('aria-pressed', String(button.dataset.platform === key));
  }
  if (heroDownloadCta) {
    heroDownloadCta.innerHTML = `${info.heroLabel} <span aria-hidden="true">↓</span>`;
  }
  if (detectedBadge) {
    detectedBadge.textContent = (isAuto ? 'Detected: ' : 'Selected: ') + info.name;
  }
  if (dlLead) dlLead.textContent = info.lead;
  if (dlPrimary) {
    dlPrimary.href = RELEASE_BASE + info.primaryFile;
    dlPrimary.innerHTML = `${info.primaryLabel} <span aria-hidden="true">↓</span>`;
  }
  if (dlSecondary) {
    if (info.secondaryFile && info.secondaryLabel) {
      dlSecondary.hidden = false;
      dlSecondary.href = RELEASE_BASE + info.secondaryFile;
      dlSecondary.innerHTML = `${info.secondaryLabel} <span aria-hidden="true">↓</span>`;
    } else {
      dlSecondary.hidden = true;
    }
  }
  if (dlSha) dlSha.href = RELEASE_BASE + info.shaFile;
  if (specTitle) specTitle.textContent = `${info.name} specifications`;
  if (specVerification) {
    specVerification.textContent = info.verification;
    specVerification.className = 'trust-badge ' + (info.verified ? 'verified' : 'ci-only');
  }
  if (specOs) specOs.textContent = info.os;
  if (specFile) specFile.textContent = info.secondaryFile ? `${info.primaryFile} · .deb` : info.primaryFile;
  if (specData) specData.textContent = info.dataDir;
  if (specCmd) specCmd.textContent = info.cmd;
  if (specNote) specNote.textContent = info.note;
}

async function detectPlatform() {
  const ua = navigator.userAgent || '';
  const platform = navigator.platform || '';
  if (/Android|iPhone|iPad|iPod/i.test(ua)) return { key: 'windows-x64', auto: false };

  let hintPlatform = '';
  let hintArch = '';
  if (navigator.userAgentData) {
    hintPlatform = (navigator.userAgentData.platform || '').toLowerCase();
    try {
      const high = await navigator.userAgentData.getHighEntropyValues(['architecture']);
      hintArch = (high.architecture || '').toLowerCase();
    } catch {
      hintArch = '';
    }
  }

  if (hintPlatform.includes('mac') || /Mac/i.test(platform) || /Macintosh/i.test(ua)) {
    if (hintArch === 'arm' || hintArch === 'arm64') return { key: 'macos-arm64', auto: true };
    if (hintArch === 'x86' || hintArch === 'x64') return { key: 'macos-x64', auto: true };
    // Safari on Apple Silicon masks architecture as MacIntel; default to Silicon unless explicitly x86_64/Intel.
    return { key: 'macos-arm64', auto: true };
  }
  if (hintPlatform.includes('linux') || (/Linux/i.test(platform) && !/Android/i.test(ua))) {
    const isArm = hintArch === 'arm' || hintArch === 'arm64' || /aarch64|arm64/i.test(ua + ' ' + platform);
    return { key: isArm ? 'linux-arm64' : 'linux-x64', auto: true };
  }
  if (hintPlatform.includes('win') || /Win/i.test(platform) || /Windows/i.test(ua)) {
    return { key: 'windows-x64', auto: true };
  }
  return { key: 'windows-x64', auto: false };
}

for (const button of platformButtons) {
  button.addEventListener('click', () => selectPlatform(button.dataset.platform, false));
}

if (copyCmdBtn && specCmd) {
  copyCmdBtn.addEventListener('click', async () => {
    try {
      await navigator.clipboard?.writeText(specCmd.textContent);
      copyCmdBtn.textContent = 'Copied';
      setTimeout(() => { copyCmdBtn.textContent = 'Copy'; }, 1800);
    } catch {
      copyCmdBtn.textContent = 'Select';
    }
  });
}

if (platformButtons.length) {
  detectPlatform().then(({ key, auto }) => selectPlatform(key, auto));
}
