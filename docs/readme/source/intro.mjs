import {
  asset, pairs, readProject, panel, edge, sage, ink, muted, text, heavy,
  label, rect, mark, line, group, flow, reveal, dot, pathSignal, prepareHeadings
} from './shared.mjs';

prepareHeadings(['GymStack', 'The gym,', 'in view.', 'The gym, in view.', 'Gym operations',
  'Native gallery', 'System design', 'Install on Windows', 'Project documentation']);
const photo = readProject('site/assets/gym.webp').toString('base64');
const heroDefs = '<linearGradient id="shade"><stop stop-color="#0b0f0f"/><stop offset=".55" stop-color="#0b0f0f" stop-opacity=".22"/><stop offset="1" stop-color="#0b0f0f" stop-opacity=".05"/></linearGradient>' +
  '<linearGradient id="fade" x2="0" y2="1"><stop offset=".15" stop-color="#0b0f0f" stop-opacity="0"/><stop offset="1" stop-color="#0b0f0f"/></linearGradient>';
const activity = (x, y, size = 1) => group(x, y,
  rect(0, 0, 468, 216, '#111917', '#66786b', 16, 'fill-opacity=".96"') +
  label(22, 34, 'FRONT DESK WORKFLOW', 15) + line('M22 50H446') +
  flow('M42 82V174', .38, sage, 9) + pathSignal('M42 82V174', 2.35, .24) +
  [['Member record','Open membership'],['Renewal queue','Review the due term'],['Payments ledger','Record fee · Open receipt']].map(([title, subtitle], i) => {
    const y = 86 + i * 47;
    return dot(42, y - 5, 6, i === 2 ? sage : '#52685a') +
      reveal(heavy(65, y, title, 20) + text(264, y, subtitle, 16, muted), .28 + i * .56);
  }).join('') + heavy(414, 38, '→', 22, sage), size);

pairs('hero', (mobile, name) => {
  const width = mobile ? 480 : 1200, height = mobile ? 530 : 492;
  const picture = '<image x="' + (mobile ? -250 : 347) + '" y="' + (mobile ? 204 : -8) + '" width="' +
    (mobile ? 730 : 900) + '" height="' + (mobile ? 166 : 234) + '" preserveAspectRatio="xMaxYMid slice" href="data:image/webp;base64,' + photo + '"/>';
  const artwork = mobile
    ? picture + rect(0, 204, 480, 166, 'url(#fade)', 'none', 0) + activity(24, 300, .92)
    : picture + rect(347, 0, 853, 238, 'url(#shade)', 'none', 0) + rect(347, 148, 853, 160, 'url(#fade)', 'none', 0) +
      activity(666, 228, .99) + line('M48 437H580', '#34423c') + label(48, 461, 'WINDOWS x64   /   LOCAL WORKSPACES', 14, muted);
  const title = mobile
    ? mark(24, 25, 33) + heavy(69, 53, 'GymStack', 29) +
      heavy(24, 115, 'The gym, in view.', 47) + text(25, 152, 'Members, renewals and collections', 21, muted) +
      text(25, 180, 'on one Windows workstation.', 21, muted)
    : mark(48, 40, 41) + heavy(100, 75, 'GymStack', 36) +
      heavy(44, 180, 'The gym,', 99) + heavy(44, 276, 'in view.', 99, sage) +
      text(50, 335, 'Members, renewals and collections', 27, muted) +
      text(50, 371, 'on one Windows workstation.', 27, muted);
  asset(name, width, height, 'GymStack — The gym, in view.',
    'The approved gym scene frames a member record, its renewal term, and a recorded fee linked to a receipt.',
    artwork + title, { folder: 'brand', defs: heroDefs });
});

const actions = [
  ['download','Windows x64 ZIP','M212 11V24M207 19l5 5 5-5M204 29h16',true],
  ['website','Product website','M207 25l11-11m-8 0h8v8'],
  ['demo','Browser demo','M208 13l10 7-10 7Z'],
  ['release','Latest release','M206 14h12v13h-12zM208 18h8m-8 4h8'],
  ['install','Install guide','M206 14h12v13h-12zM209 18h6m-6 4h6']
];
for (const [name, title, icon, primary] of actions) {
  asset(name, 230, 50, title, title,
    heavy(14, 32, title, 22, primary ? '#162014' : ink) + group(0, 4, line(icon, primary ? '#162014' : sage, 1.7)),
    { folder: 'links', background: primary ? sage : panel, border: primary ? sage : edge, radius: 8 });
}

const chapters = [
  ['01','Gym operations','From member records to the ledger.'],
  ['02','Native gallery','The Windows app in a fictional Demo workspace.'],
  ['03','System design','From the portable launcher to local storage.'],
  ['04','Install on Windows','Download, verify, extract and open.'],
  ['05','Project documentation','Source, verification and visual provenance.']
];
for (const [index, title, subtitle] of chapters) {
  pairs('chapter-' + index, (mobile, name) => {
    const width = mobile ? 480 : 1200, height = mobile ? 103 : 108, x = mobile ? 19 : 31;
    const trace = mobile ? 'M19 88H461' : 'M31 88H1169';
    const body = label(x, 30, index, mobile ? 17 : 16) +
      heavy(x + (mobile ? 43 : 55), 63, title, mobile ? 32 : 42) +
      (mobile ? '' : text(1167, 60, subtitle, 19, muted, 'text-anchor="end"')) +
      flow(trace, .08 + Number(index) * .21, '#819b79', 8 + Number(index));
    asset(name, width, height, title, subtitle, body, { folder: 'chapters', background: '#101615', radius: 12 });
  });
}
pairs('footer', (mobile, name) => {
  const width = mobile ? 480 : 1200, height = mobile ? 157 : 129, x = mobile ? 26 : 35;
  const copy = mark(x, 31, 37) + heavy(x + 49, 62, 'GymStack', 35) +
    text(x, mobile ? 107 : 96, 'The gym, in view.', 22, muted);
  const rule = mobile ? 'M26 130H454' : 'M345 80H1166';
  const path = flow(rule, .15, '#809777') + (mobile ? '' : label(1164, 62, 'WINDOWS  /  DESKTOP', 16, sage, 'text-anchor="end"'));
  asset(name, width, height, 'GymStack', 'The gym, in view. Local operations on Windows.', copy + path,
    { folder: 'brand' });
});
