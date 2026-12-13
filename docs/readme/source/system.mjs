import {
  asset, pairs, panel, edge, sage, ink, muted, text, heavy, label, rect,
  line, dot, box, flow, reveal, pathSignal, prepareHeadings
} from './shared.mjs';

function architecture(mobile) {
  if (mobile) {
    const launch = box(23, 58, 434, 69, 'Portable launcher', 'GymStack.exe · Java 21 runtime');
    const app = box(23, 158, 434, 68, 'JavaFX presentation', 'Views, inputs and navigation');
    const domain = box(23, 257, 434, 68, 'Domain models & services', 'Membership, capacity and fee validation');
    const store = box(23, 356, 434, 68, 'File store', 'Validated reads · Atomic save replacement');
    const branches = box(23, 480, 208, 67, 'Demo', 'Fictional records') +
      box(249, 480, 208, 67, 'Live', 'Operational records');
    return label(23, 34, 'DESKTOP RUNTIME  /  LOCAL DATA', 17) +
      flow('M240 127V158M240 226V257M240 325V356M240 424V452H127V480M240 452H353V480', .28) +
      pathSignal('M240 126V450H353V480', 2.4, .32) +
      reveal(launch, .06) + reveal(app, .33) + reveal(domain, .62) + reveal(store, .95) + reveal(branches, 1.28) +
      text(23, 580, 'Separate saves and workspace preferences', 19, muted);
  }
  return label(35, 43, 'DESKTOP RUNTIME  /  LOCAL DATA', 17) +
    heavy(35, 101, 'From interaction to disk.', 48) +
    box(35, 145, 335, 68, 'Portable launcher', 'GymStack.exe · Bundled Java 21') +
    flow('M370 179H457', .22, sage, 10) +
    reveal(box(459, 145, 340, 68, 'JavaFX presentation', 'Dashboard, records, forms and dialogs'), .42) +
    flow('M629 213V255', .63) +
    reveal(box(459, 257, 340, 68, 'Domain models & services', 'Rules, capacity and fee validation'), .81) +
    flow('M799 291H842', .97, sage, 12) +
    reveal(box(844, 257, 320, 68, 'Local file store', 'Validated reads · Atomic saves'), 1.18) +
    flow('M1004 325V354H921V382', 1.38, sage, 9) + flow('M1004 354H1090V382', 1.72, sage, 11) +
    reveal(box(844, 383, 150, 63, 'Demo', 'Fictional data') + box(1010, 383, 154, 63, 'Live', 'Gym records'), 1.6) +
    text(35, 273, 'The launcher opens the same JavaFX', 22, muted) +
    text(35, 305, 'application from the portable ZIP.', 22, muted) +
    text(35, 394, 'Separate records and preferences', 22, muted) +
    text(35, 426, 'for each local workspace.', 22, muted);
}

const stack = [
  {title: 'Desktop runtime', tools: ['Java 21','JavaFX','JNA']},
  {title: 'Build and package', tools: ['Maven Wrapper','PowerShell','GitHub Actions']},
  {title: 'Showcase and checks', tools: ['JavaScript','Playwright','GitHub Pages']}
];
function technology(mobile) {
  const x = mobile ? 23 : 38, top = mobile ? 33 : 44;
  const title = label(x, top, 'THE GYMSTACK STACK', 16) +
    heavy(x, top + (mobile ? 38 : 53), 'Three parts, one product.', mobile ? 32 : 48);
  return title + stack.map(({title: groupName, tools}, i) => {
    const sx = mobile ? 23 : 38 + i * 382;
    const sy = mobile ? 95 + i * 126 : 131;
    const w = mobile ? 434 : 360;
    const sx2 = mobile ? sx + 20 : sx + 28;
    const labels = tools.map((tool, j) => {
      const tx = mobile ? sx2 + 138 * j : sx2 + 20;
      const ty = mobile ? sy + 74 : sy + 83 + 46 * j;
      return reveal(dot(tx + 1, ty - 6, 4, sage) +
        text(tx + 12, ty, tool, mobile ? 17 : 22, ink), .28 + i * .18 + j * .18);
    }).join('');
    const path = mobile ? 'M' + (sx2 + 1) + ' ' + (sy + 96) + 'h280' :
      'M' + (sx2 + 21) + ' ' + (sy + 77) + 'v93';
    return rect(sx, sy, w, mobile ? 112 : 221, panel, edge, 12) +
      heavy(sx + 20, sy + 34, groupName, mobile ? 23 : 26) + flow(path, .5 + i * .19) + labels;
  }).join('');
}

const capabilities = [
  ['Manage','Members · Trainers','Plans · Subscriptions'],
  ['Review','Collections · Renewals','Schedule · Activity'],
  ['Record','Fees · Receipts','Changes and exports'],
  ['Keep local','Demo / Live','Files on this device']
];
function capabilityMatrix(mobile) {
  const x = mobile ? 23 : 38;
  return heavy(x, mobile ? 57 : 73, 'What GymStack covers.', mobile ? 39 : 50) +
    capabilities.map(([title, first, second], i) => {
      const ax = mobile ? 23 + (i % 2) * 221 : 38 + i * 284;
      const ay = mobile ? 83 + Math.floor(i / 2) * 111 : 109;
      return reveal(rect(ax, ay, mobile ? 211 : 270, 96, panel, edge, 11) +
        heavy(ax + 13, ay + 29, title, 25) + text(ax + 13, ay + 57, first, mobile ? 17 : 20, muted) +
        text(ax + 13, ay + 79, second, mobile ? 17 : 20, muted), .12 + i * .24);
    }).join('') + flow(mobile ? 'M23 308H457' : 'M38 232H1162', .72);
}

const setup = [
  ['Download','Windows x64 ZIP'],
  ['Verify','Compare SHA-256'],
  ['Extract','Keep the folder intact'],
  ['Open','Double-click GymStack.exe']
];
function installation(mobile) {
  const x = mobile ? 23 : 38;
  const flowPath = mobile ? 'M44 105V408' : 'M92 168H1109';
  const title = heavy(x, mobile ? 56 : 77, 'From ZIP to front desk.', mobile ? 38 : 51) +
    label(x, mobile ? 83 : 110, 'PORTABLE · WINDOWS 11 x64', mobile ? 17 : 18);
  const blocks = setup.map(([name, description], i) => {
    const bx = mobile ? 69 : 68 + 282 * i;
    const by = mobile ? 108 + i * 83 : 194;
    const nx = mobile ? 44 : bx + 24;
    const ny = mobile ? by + 27 : 168;
    return dot(nx, ny, 7, sage) + reveal(box(bx, by, mobile ? 387 : 245, 67, name, description), .32 + i * .4);
  }).join('');
  return title + flow(flowPath, .2, sage, 13) + pathSignal(flowPath, 2.25, .24) + blocks +
    text(x, mobile ? 455 : 300, 'Bundled Java and JavaFX · Ordinary operation runs locally.', mobile ? 16 : 22, muted);
}

const documents = [
  ['Install guide','Windows setup and saved data'],
  ['Design notes','Desktop structure and behavior'],
  ['Verification','Native and browser evidence'],
  ['Asset notices','Third-party licenses and provenance']
];
function documentation(mobile) {
  const x = mobile ? 23 : 38;
  const rule = mobile ? 'M40 104V370' : 'M67 116V253M611 116V253';
  return heavy(x, mobile ? 56 : 76, 'Read the project.', mobile ? 40 : 50) + flow(rule, .18) +
    documents.map(([title, description], i) => {
      const dx = mobile ? 64 : 86 + (i % 2) * 544;
      const dy = mobile ? 76 + i * 80 : 100 + Math.floor(i / 2) * 81;
      return dot(dx - (mobile ? 24 : 19), dy + 32, 4, sage) +
        reveal(box(dx, dy, mobile ? 392 : 479, 66, title, description, null), .28 + .27 * i);
    }).join('');
}

const systems = [
  ['architecture', 'System architecture', 'The Windows launcher starts JavaFX. Domain models and services validate operations and persist separate Demo and Live data locally.', [1200, 476], [480, 607], architecture],
  ['technology', 'Technology showcase', 'Java 21, JavaFX and JNA; Maven Wrapper, PowerShell and GitHub Actions; JavaScript, Playwright and GitHub Pages.', [1200, 385], [480, 479], technology],
  ['capabilities', 'Capabilities', 'Manage members and plans, review operations, record fees and keep local workspace data.', [1200, 255], [480, 332], capabilityMatrix],
  ['installation', 'Portable installation', 'Download the Windows x64 ZIP, verify SHA-256, extract it and launch GymStack.exe.', [1200, 330], [480, 486], installation],
  ['documentation', 'Documentation', 'Installation, design, verification and asset attribution guides.', [1200, 277], [480, 408], documentation]
];
prepareHeadings(['From interaction to disk.', 'Three parts, one product.', 'What GymStack covers.',
  'From ZIP to front desk.', 'Read the project.']);
for (const [id, title, description, desktop, small, render] of systems) {
  pairs(id, (mobile, name) =>
    asset(name, ...(mobile ? small : desktop), title, description, render(mobile), { folder: 'system' }));
}
