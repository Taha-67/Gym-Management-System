import {
  asset, pairs, panel, edge, sage, sageBright, sageMid, amber, ink, muted, text, heavy, label, rect,
  line, dot, box, flow, focus, reveal, pathSignal, prepareHeadings
} from './shared.mjs';

function architecture(mobile) {
  if (mobile) {
    const launch = box(23, 58, 434, 69, 'Native launcher', 'Win, macOS, Linux · Java 21', sage, 0);
    const app = box(23, 158, 434, 68, 'JavaFX presentation', 'Views, inputs and navigation', sage, 1.1);
    const domain = box(23, 257, 434, 68, 'Domain models & services', 'Membership, capacity and fee validation', sage, 2.2);
    const store = box(23, 356, 434, 68, 'SQLite v3 store', 'Schema v3 · Currency · Backups', sageBright, 3.3);
    const branches = box(23, 480, 208, 67, 'Demo', 'Fictional records', amber, 4.1) +
      box(249, 480, 208, 67, 'Live', 'Operational records', sageBright, 4.1);
    return label(23, 34, 'DESKTOP RUNTIME · LOCAL DATA', 16) +
      flow('M240 127V158', .1, sage, 4.5) +
      flow('M240 226V257', .4, sage, 4.5) +
      flow('M240 325V356', .7, sageBright, 4.5) +
      flow('M240 424V452H127V480', 1.0, amber, 5.2, amber) +
      flow('M240 424V452H353V480', 1.3, sageBright, 5.2) +
      reveal(launch, .06) + reveal(app, .2) + reveal(domain, .34) + reveal(store, .48) + reveal(branches, .62) +
      text(23, 580, 'Separate saves and workspace preferences', 18, muted);
  }
  return label(35, 43, 'DESKTOP RUNTIME · LOCAL DATA', 16) +
    label(1162, 43, 'VALIDATED READS · ATOMIC LOCAL SAVES', 12, muted, 'text-anchor="end"') +
    heavy(35, 101, 'From interaction to disk.', 48) +
    box(35, 145, 335, 68, 'Native launcher', 'Win · macOS · Linux · Java 21', sage, 0) +
    flow('M370 179H457', .15, sage, 4.4) +
    reveal(box(459, 145, 340, 68, 'JavaFX presentation', 'Dashboard, records, forms and dialogs', sage, 1.1), .18) +
    flow('M629 213V255', .45, sage, 4.4) +
    reveal(box(459, 257, 340, 68, 'Domain models & services', 'Rules, capacity and fee validation', sage, 2.2), .3) +
    flow('M799 291H842', .75, sageBright, 4.4) +
    reveal(box(844, 257, 320, 68, 'Local SQLite store', 'Schema v3 · Rolling backups', sageBright, 3.2), .42) +
    flow('M1004 325V354H921V382', 1.0, amber, 4.8, amber) +
    flow('M1004 325V354H1090V382', 1.3, sageBright, 5.0) +
    reveal(box(844, 383, 150, 63, 'Demo', 'Fictional data', amber, 4.0) +
      box(1010, 383, 154, 63, 'Live', 'Gym records', sageBright, 4.0), .54) +
    text(35, 273, 'The native launcher starts the same', 21, muted) +
    text(35, 305, 'JavaFX app completely offline.', 21, muted) +
    text(35, 394, 'Separate records and preferences', 21, muted) +
    text(35, 426, 'for each local workspace.', 21, muted) +
    line('M35 344H370', '#2b3a33', 1.2);
}

const stack = [
  { title: 'Desktop runtime', tools: ['Java 21', 'JavaFX & PDFBox', 'SQLite · JNA'] },
  { title: 'Build and package', tools: ['Maven Wrapper', 'jpackage CI', 'GitHub Actions'] },
  { title: 'Showcase and checks', tools: ['JavaScript', 'Playwright', 'GitHub Pages'] }
];
function technology(mobile) {
  const x = mobile ? 23 : 38, top = mobile ? 33 : 44;
  const title = label(x, top, 'THE GYMSTACK STACK', 15.5) +
    heavy(x, top + (mobile ? 38 : 53), 'Three parts, one product.', mobile ? 32 : 48);
  const crossFlow = mobile ? '' : flow('M398 242H420', .3, sage, 4.2) + flow('M780 242H802', .7, sageBright, 4.2);
  return title + crossFlow + stack.map(({ title: groupName, tools }, i) => {
    const sx = mobile ? 23 : 38 + i * 382;
    const sy = mobile ? 95 + i * 126 : 131;
    const w = mobile ? 434 : 360;
    const sx2 = mobile ? sx + 20 : sx + 28;
    const labels = tools.map((tool, j) => {
      const tx = mobile ? sx2 + 138 * j : sx2 + 20;
      const ty = mobile ? sy + 74 : sy + 83 + 46 * j;
      return reveal(dot(tx + 1, ty - 6, 4.5, sageBright) +
        text(tx + 14, ty, tool, mobile ? 17 : 22, ink), .14 + i * .12 + j * .1);
    }).join('');
    const path = mobile ? 'M' + (sx2 + 1) + ' ' + (sy + 96) + 'h280' :
      'M' + (sx2 + 21) + ' ' + (sy + 77) + 'v93';
    return rect(sx, sy, w, mobile ? 112 : 221, panel, edge, 12, 'fill-opacity=".92"') +
      focus(sx, sy, w, mobile ? 112 : 221, i * 1.4) +
      heavy(sx + 20, sy + 34, groupName, mobile ? 23 : 26) +
      flow(path, .3 + i * .4, sage, 4.8) + labels;
  }).join('');
}

const capabilities = [
  ['Manage', 'Members · Trainers', 'Plans · Subscriptions'],
  ['Report', 'Revenue · Renewals', 'Plan & payment ledgers'],
  ['Receipts & CSV', 'Branded PDF · Print', 'Safe CSV import/export'],
  ['Global & Local', 'Locale · Currency', 'Demo / Live SQLite v3']
];
function capabilityMatrix(mobile) {
  const x = mobile ? 23 : 38;
  return heavy(x, mobile ? 57 : 73, 'What GymStack covers.', mobile ? 39 : 50) +
    capabilities.map(([title, first, second], i) => {
      const ax = mobile ? 23 + (i % 2) * 221 : 38 + i * 284;
      const ay = mobile ? 83 + Math.floor(i / 2) * 111 : 109;
      const w = mobile ? 211 : 270;
      return reveal(rect(ax, ay, w, 96, panel, edge, 11, 'fill-opacity=".92"') +
        focus(ax, ay, w, 96, i * 1.1) +
        heavy(ax + 13, ay + 29, title, 25) + text(ax + 13, ay + 57, first, mobile ? 17 : 20, muted) +
        text(ax + 13, ay + 79, second, mobile ? 17 : 20, muted), .08 + i * .14);
    }).join('') +
    flow(mobile ? 'M23 308H457' : 'M38 230H1162', .4, sageBright, 5.8);
}

const setup = [
  ['Download', 'ZIP, DMG, deb or tar.gz'],
  ['Verify', 'Compare SHA-256'],
  ['Install', 'Extract or drag app'],
  ['Open', 'Launch GymStack']
];
function installation(mobile) {
  const x = mobile ? 23 : 38;
  const flowPath = mobile ? 'M44 105V408' : 'M92 168H1109';
  const title = heavy(x, mobile ? 56 : 77, 'Package to front desk.', mobile ? 38 : 51) +
    label(x, mobile ? 83 : 110, mobile ? 'WIN · MACOS · LINUX · OFFLINE' : 'WINDOWS x64 · MACOS SILICON/INTEL · LINUX x64/ARM64', mobile ? 16 : 16.5);
  const blocks = setup.map(([name, description], i) => {
    const bx = mobile ? 69 : 68 + 282 * i;
    const by = mobile ? 108 + i * 83 : 194;
    const nx = mobile ? 44 : bx + 24;
    const ny = mobile ? by + 27 : 168;
    const bw = mobile ? 387 : 245;
    return dot(nx, ny, 7, sageBright) +
      reveal(box(bx, by, bw, 67, name, description, sage, i * 1.1), .14 + i * .18);
  }).join('');
  return title + flow(flowPath, .1, sage, 5.4) + blocks +
    text(x, mobile ? 455 : 300, 'Bundled Java 21 and JavaFX · Ordinary operation runs locally.', mobile ? 16 : 21, muted);
}

const documents = [
  ['Install guide', 'Win, macOS and Linux setup'],
  ['Design notes', 'Desktop structure and behavior'],
  ['Verification', 'Native and browser evidence'],
  ['Asset notices', 'Third-party licenses and provenance']
];
function documentation(mobile) {
  const x = mobile ? 23 : 38;
  const rule = mobile ? 'M40 104V370' : 'M67 116V253';
  const rule2 = mobile ? '' : flow('M611 116V253', .6, sageBright, 4.8);
  return heavy(x, mobile ? 56 : 76, 'Read the project.', mobile ? 40 : 50) +
    flow(rule, .15, sage, 4.8) + rule2 +
    documents.map(([title, description], i) => {
      const dx = mobile ? 64 : 86 + (i % 2) * 544;
      const dy = mobile ? 76 + i * 80 : 100 + Math.floor(i / 2) * 81;
      const bw = mobile ? 392 : 479;
      return dot(dx - (mobile ? 24 : 19), dy + 32, 4.5, sageBright) +
        reveal(box(dx, dy, bw, 66, title, description, sage, i * 1.0), .12 + .16 * i);
    }).join('');
}

const systems = [
  ['architecture', 'System architecture', 'The native launcher starts JavaFX. Domain models and services validate operations and persist separate Demo and Live SQLite databases with rolling verified backups.', [1200, 476], [480, 607], architecture],
  ['technology', 'Technology showcase', 'Java 21, JavaFX, SQLite JDBC and JNA; Maven Wrapper, jpackage CI and GitHub Actions; JavaScript, Playwright and GitHub Pages.', [1200, 385], [480, 479], technology],
  ['capabilities', 'Capabilities', 'Manage members and plans, review operations, record fees and keep local workspace data.', [1200, 255], [480, 332], capabilityMatrix],
  ['installation', 'Cross-platform installation', 'Download the build for Windows, macOS or Linux, verify SHA-256, install or extract it and launch GymStack.', [1200, 330], [480, 486], installation],
  ['documentation', 'Documentation', 'Installation, design, verification and asset attribution guides.', [1200, 277], [480, 408], documentation]
];
prepareHeadings(['From interaction to disk.', 'Three parts, one product.', 'What GymStack covers.',
  'Package to front desk.', 'Read the project.']);
for (const [id, title, description, desktop, small, render] of systems) {
  pairs(id, (mobile, name) =>
    asset(name, ...(mobile ? small : desktop), title, description, render(mobile), { folder: 'system' }));
}
