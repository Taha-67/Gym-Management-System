import {
  asset, pairs, readProject, panel, edge, sage, sageBright, sageMid, ink, muted, text, heavy,
  label, rect, mark, line, group, flow, reveal, dot, pathSignal, prepareHeadings
} from './shared.mjs';

prepareHeadings(['GymStack', 'The gym,', 'in view.', 'The gym, in view.', 'Gym operations',
  'Native gallery', 'System design', 'Install & setup', 'Project documentation']);
const photo = readProject('site/assets/gym.webp').toString('base64');
const heroDefs = '<linearGradient id="shade"><stop stop-color="#080c0b"/><stop offset=".55" stop-color="#080c0b" stop-opacity=".28"/><stop offset="1" stop-color="#080c0b" stop-opacity=".06"/></linearGradient>' +
  '<linearGradient id="fade" x2="0" y2="1"><stop offset=".12" stop-color="#080c0b" stop-opacity="0"/><stop offset="1" stop-color="#080c0b"/></linearGradient>' +
  '<linearGradient id="h-scan" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#7aa88a" stop-opacity="0"/><stop offset=".5" stop-color="#c6d7ad" stop-opacity=".055"/><stop offset="1" stop-color="#7aa88a" stop-opacity="0"/></linearGradient>' +
  '<linearGradient id="h-rule" x1="0" y1="0" x2="1" y2="0"><stop offset="0" stop-color="#e5f2d8" stop-opacity=".95"/><stop offset=".55" stop-color="#7aa88a"/><stop offset="1" stop-color="#2b3a33" stop-opacity="0"/></linearGradient>';

const activity = (x, y, size = 1) => {
  const rings = '<!-- motion-only --><g class="anim-only" transform="translate(234 114)" opacity=".55">' +
    '<circle r="158" fill="none" stroke="#7aa88a" stroke-opacity=".22" stroke-dasharray="3 9">' +
    '<animateTransform attributeName="transform" type="rotate" from="0" to="360" dur="96s" repeatCount="indefinite"/></circle>' +
    '<circle r="128" fill="none" stroke="#c6d7ad" stroke-opacity=".14"/></g><!-- end motion-only -->';
  const rows = [['Member record', 'Open membership', sageMid], ['Renewal queue', 'Review the due term', '#e8cb95'], ['Payments ledger', 'Record fee · Open receipt', sage]];
  const cards = rows.map(([title, subtitle, tone], i) => {
    const ry = 76 + i * 48;
    const pulse = '<!-- motion-only -->' + rect(62, ry - 19, 384, 38, 'none', tone, 9,
      'class="node-pulse anim-only" style="--delay:' + (i * 1.4) + 's" stroke-width="1.3"') + '<!-- end motion-only -->';
    return line('M42 ' + (ry - 2) + 'H62', tone, 1.5, 'stroke-opacity=".6"') +
      dot(42, ry - 2, 5.5, tone) +
      rect(62, ry - 19, 384, 38, '#141e1b', '#384a42', 9, 'fill-opacity=".94"') +
      pulse +
      reveal(heavy(76, ry + 5, title, 18) + text(232, ry + 5, subtitle, 14.5, muted), .18 + i * .22);
  }).join('');
  return group(x, y,
    rings +
    rect(0, 0, 468, 224, '#0d1412', '#556c5e', 16, 'fill-opacity=".95"') +
    '<path d="M0 16 a16 16 0 0 1 16 -16 H452 a16 16 0 0 1 16 16 V42 H0 Z" fill="#131c19"/>' +
    line('M0 42H468', '#33453d', 1.2) +
    dot(20, 21, 4, sage) + dot(34, 21, 4, '#4c6156') + dot(48, 21, 4, '#2a3731') +
    label(234, 26, 'FRONT DESK WORKFLOW · LIVE', 13.5, sage, 'text-anchor="middle"') +
    flow('M42 74V170', .2, sage, 3.8, '#ffffff') +
    cards +
    '<!-- motion-only -->' + pathSignal('M42 74V122H120', 3.4, 0.8, '#e8cb95') + '<!-- end motion-only -->',
    size);
};

pairs('hero', (mobile, name) => {
  const width = mobile ? 480 : 1200, height = mobile ? 548 : 492;
  const picture = '<image x="' + (mobile ? -250 : 347) + '" y="' + (mobile ? 204 : -8) + '" width="' +
    (mobile ? 730 : 900) + '" height="' + (mobile ? 166 : 234) + '" preserveAspectRatio="xMaxYMid slice" href="data:image/webp;base64,' + photo + '"/>';
  const scanAndMotes = '<!-- motion-only -->' +
    '<rect class="anim-only" x="0" y="-110" width="' + width + '" height="110" fill="url(#h-scan)">' +
    '<animate attributeName="y" values="-110;' + height + '" dur="9.5s" begin="0.8s" repeatCount="indefinite"/></rect>' +
    '<g class="anim-only" fill="#c6d7ad">' +
    '<circle cx="' + (mobile ? 80 : 620) + '" cy="92" r="1.4"><animate attributeName="opacity" values="0;.85;0" dur="4.2s" repeatCount="indefinite"/><animate attributeName="cy" values="92;66" dur="4.2s" repeatCount="indefinite"/></circle>' +
    '<circle cx="' + (mobile ? 380 : 760) + '" cy="410" r="1.3"><animate attributeName="opacity" values="0;.75;0" dur="5.2s" begin="1s" repeatCount="indefinite"/><animate attributeName="cy" values="410;382" dur="5.2s" begin="1s" repeatCount="indefinite"/></circle>' +
    '<circle cx="' + (mobile ? 430 : 1110) + '" cy="360" r="1.6"><animate attributeName="opacity" values="0;.9;0" dur="4.8s" begin="2s" repeatCount="indefinite"/><animate attributeName="cy" values="360;330" dur="4.8s" begin="2s" repeatCount="indefinite"/></circle>' +
    '</g><!-- end motion-only -->';

  const desktopRule = line('M48 418H612', 'url(#h-rule)', 1.3, 'class="line-draw" pathLength="100"') +
    '<!-- motion-only --><circle class="anim-only" cx="48" cy="418" r="6" fill="url(#rule-pulse)" opacity="0">' +
    '<animate attributeName="cx" values="48;596" dur="5.4s" begin="0.6s" repeatCount="indefinite" calcMode="spline" keyTimes="0;1" keySplines=".45 0 .55 1"/>' +
    '<animate attributeName="opacity" values="0;1;0" keyTimes="0;.15;1" dur="5.4s" begin="0.6s" repeatCount="indefinite"/></circle><!-- end motion-only -->';

  const artwork = mobile
    ? scanAndMotes + picture + rect(0, 204, 480, 166, 'url(#fade)', 'none', 0) + activity(24, 312, .92)
    : scanAndMotes + picture + rect(347, 0, 853, 238, 'url(#shade)', 'none', 0) + rect(347, 148, 853, 160, 'url(#fade)', 'none', 0) +
      activity(666, 218, .99) + desktopRule + label(48, 452, 'WINDOWS · MACOS · LINUX   ·   JAVA 21 & JAVAFX   ·   LOCAL WORKSPACES', 13.5, muted);

  const badge = mobile ? '' :
    rect(48, 30, 358, 28, '#111a17', '#40514a', 14) +
    '<circle cx="64" cy="44" r="4" fill="' + sageBright + '"><!-- motion-only --><animate attributeName="opacity" values=".4;1;.4" dur="2.4s" repeatCount="indefinite"/><!-- end motion-only --></circle>' +
    label(78, 48.5, 'OBSIDIAN SAGE  ·  CROSS-PLATFORM v1.4.0', 11.5, ink);

  const title = mobile
    ? mark(24, 24, 33) + heavy(69, 52, 'GymStack', 29) +
      heavy(24, 112, 'The gym, in view.', 46) + text(25, 149, 'Members, renewals and collections', 21, muted) +
      text(25, 177, 'on your front-desk computer.', 21, muted)
    : badge +
      mark(48, 76, 40) + heavy(100, 109, 'GymStack', 35) +
      heavy(44, 198, 'The gym,', 92) +
      text(44, 286, 'in view.', 92, 'url(#text-sheen)', 'class="heavy" letter-spacing="-2.4"') +
      text(50, 338, 'Members, renewals and collections', 25, muted) +
      text(50, 372, 'on your front-desk computer.', 25, muted);

  asset(name, width, height, 'GymStack — The gym, in view.',
    'The approved gym scene frames a member record, its renewal term, and a recorded fee linked to a receipt.',
    artwork + title, { folder: 'brand', defs: heroDefs });
});

const actions = [
  ['download', 'Download v1.4.0', 'M212 11V24M207 19l5 5 5-5M204 29h16', true],
  ['website', 'Product website', 'M207 25l11-11m-8 0h8v8'],
  ['demo', 'Browser demo', 'M208 13l10 7-10 7Z'],
  ['release', 'Latest release', 'M206 14h12v13h-12zM208 18h8m-8 4h8'],
  ['install', 'Install guide', 'M206 14h12v13h-12zM209 18h6m-6 4h6']
];
for (const [name, title, icon, primary] of actions) {
  asset(name, 230, 50, title, title,
    heavy(14, 32, title, 22, primary ? '#162014' : ink) + group(0, 4, line(icon, primary ? '#162014' : sage, 1.7)),
    { folder: 'links', background: primary ? sage : panel, border: primary ? sage : edge, radius: 8 });
}

const chapters = [
  ['01', 'Gym operations', 'From member records to the ledger.', 'MEMBERS · RECEIPTS · CSV · REPORTS'],
  ['02', 'Native gallery', 'The desktop app in Demo mode.', 'JAVAFX · DESKTOP · WIN · MAC · LINUX'],
  ['03', 'System design', 'Launcher to atomic local saves.', 'SQLITE v4 · SERVICES · PDF · CSV'],
  ['04', 'Install & setup', 'Download, verify and launch locally.', 'WIN · MACOS · LINUX · SHA-256'],
  ['05', 'Project documentation', 'Source, verification and notices.', 'GUIDES · TESTS · PROVENANCE']
];
for (const [index, title, subtitle, tags] of chapters) {
  pairs('chapter-' + index, (mobile, name) => {
    const width = mobile ? 480 : 1200, height = mobile ? 108 : 114, x = mobile ? 20 : 28;
    const ruleY = mobile ? 92 : 96, ruleEnd = width - x;
    const ruleDefs = '<linearGradient id="ch-line-' + index + '" gradientUnits="userSpaceOnUse" x1="' + x + '" y1="0" x2="' + ruleEnd + '" y2="0">' +
      '<stop offset="0" stop-color="#e5f2d8" stop-opacity=".95"/><stop offset=".55" stop-color="#7aa88a" stop-opacity=".75"/><stop offset="1" stop-color="#2b3a33" stop-opacity="0"/></linearGradient>';
    const pulseBegin = (0.4 + Number(index) * 0.45).toFixed(2);
    const pulseDur = (5.4 + (Number(index) % 3) * 0.6).toFixed(1);
    const body =
      label(x, 32, index + '  ·  ' + title.toUpperCase(), mobile ? 14 : 13, sage) +
      (mobile ? '' : label(ruleEnd, 32, tags, 11.5, muted, 'text-anchor="end"')) +
      heavy(x, mobile ? 72 : 76, title, mobile ? 30 : 39, ink) +
      (mobile ? '' : text(ruleEnd, 74, subtitle, 19, 'url(#text-sheen)', 'text-anchor="end"')) +
      line('M' + x + ' ' + ruleY + 'H' + ruleEnd, 'url(#ch-line-' + index + ')', 1.4, 'class="line-draw" pathLength="100"') +
      '<!-- motion-only --><circle class="anim-only" cx="' + x + '" cy="' + ruleY + '" r="6.5" fill="url(#rule-pulse)" opacity="0">' +
      '<animate attributeName="cx" values="' + x + ';' + (ruleEnd - 12) + '" dur="' + pulseDur + 's" begin="' + pulseBegin + 's" repeatCount="indefinite" calcMode="spline" keyTimes="0;1" keySplines=".45 0 .55 1"/>' +
      '<animate attributeName="opacity" values="0;1;0" keyTimes="0;.15;1" dur="' + pulseDur + 's" begin="' + pulseBegin + 's" repeatCount="indefinite"/></circle><!-- end motion-only -->';
    asset(name, width, height, title, subtitle, body, { folder: 'chapters', defs: ruleDefs, radius: 14 });
  });
}

pairs('footer', (mobile, name) => {
  const width = mobile ? 480 : 1200, height = mobile ? 186 : 206;
  const cx = width / 2;
  const fDefs = '<linearGradient id="ft-line" gradientUnits="userSpaceOnUse" x1="' + (mobile ? 36 : 120) + '" y1="0" x2="' + (width - (mobile ? 36 : 120)) + '" y2="0">' +
    '<stop offset="0" stop-color="#7aa88a" stop-opacity="0"/><stop offset=".5" stop-color="#e5f2d8"/><stop offset="1" stop-color="#7aa88a" stop-opacity="0"/></linearGradient>';
  const sparks = '<!-- motion-only --><g class="anim-only" fill="#c6d7ad">' +
    '<circle cx="' + Math.round(width * .18) + '" cy="' + height + '" r="1.4"><animate attributeName="cy" values="' + height + ';48" dur="5.8s" repeatCount="indefinite"/><animate attributeName="opacity" values="0;.8;0" dur="5.8s" repeatCount="indefinite"/></circle>' +
    '<circle cx="' + Math.round(width * .34) + '" cy="' + height + '" r="1.2"><animate attributeName="cy" values="' + height + ';74" dur="6.4s" begin="1.1s" repeatCount="indefinite"/><animate attributeName="opacity" values="0;.7;0" dur="6.4s" begin="1.1s" repeatCount="indefinite"/></circle>' +
    '<circle cx="' + Math.round(width * .68) + '" cy="' + height + '" r="1.5"><animate attributeName="cy" values="' + height + ';54" dur="5.2s" begin="0.6s" repeatCount="indefinite"/><animate attributeName="opacity" values="0;.85;0" dur="5.2s" begin="0.6s" repeatCount="indefinite"/></circle>' +
    '<circle cx="' + Math.round(width * .82) + '" cy="' + height + '" r="1.2"><animate attributeName="cy" values="' + height + ';82" dur="6.8s" begin="2s" repeatCount="indefinite"/><animate attributeName="opacity" values="0;.75;0" dur="6.8s" begin="2s" repeatCount="indefinite"/></circle>' +
    '</g><!-- end motion-only -->';
  const brandW = mobile ? 200 : 244;
  const brandLeft = cx - brandW / 2;
  const copy = sparks +
    mark(brandLeft, mobile ? 30 : 34, mobile ? 34 : 40) +
    heavy(brandLeft + (mobile ? 46 : 54), mobile ? 59 : 68, 'GymStack', mobile ? 32 : 39) +
    line('M' + (mobile ? 36 : 120) + ' ' + (mobile ? 98 : 112) + 'H' + (width - (mobile ? 36 : 120)), 'url(#ft-line)', 1.3, 'class="line-draw" pathLength="100"') +
    '<circle cx="' + cx + '" cy="' + (mobile ? 98 : 112) + '" r="3.2" fill="#ffffff"><!-- motion-only --><animate attributeName="r" values="2.4;4.6;2.4" dur="3.2s" repeatCount="indefinite"/><!-- end motion-only --></circle>' +
    text(cx, mobile ? 136 : 152, 'The gym, in view.', mobile ? 19 : 22, ink, 'text-anchor="middle"') +
    label(cx, mobile ? 164 : 182, mobile ? 'WIN · MAC · LINUX · LOCAL WORKSPACES' : 'JAVA 21 · JAVAFX · WIN · MAC · LINUX · LOCAL WORKSPACES',
      mobile ? 11 : 12, muted, 'text-anchor="middle"');
  asset(name, width, height, 'GymStack', 'The gym, in view. Local operations across Windows, macOS and Linux.', copy,
    { folder: 'brand', defs: fDefs });
});
