import { mkdirSync, writeFileSync, readFileSync } from 'node:fs';
import { execFileSync } from 'node:child_process';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';

const directory = new URL('../', import.meta.url);
export const readProject = path => readFileSync(new URL('../../../' + path, import.meta.url));
export const ink = '#eff2e9', muted = '#b5c0b7', sage = '#c6d7ad', sageBright = '#e5f2d8', sageMid = '#7aa88a', amber = '#e8cb95';
export const base = '#080c0b', panel = '#111917', edge = '#3a4b44';
export const escape = value => String(value).replaceAll('&', '&amp;').replaceAll('<', '&lt;').replaceAll('>', '&gt;').replaceAll('"', '&quot;');
export const rect = (x, y, w, h, fill = panel, stroke = edge, radius = 12, attrs = '') =>
  '<rect x="' + x + '" y="' + y + '" width="' + w + '" height="' + h + '" rx="' + radius + '" fill="' + fill + '" stroke="' + stroke + '" ' + attrs + '/>';
export const text = (x, y, content, size = 20, color = ink, attrs = '') =>
  '<text x="' + x + '" y="' + y + '" font-size="' + size + '" fill="' + color + '" ' + attrs + '>' + escape(content) + '</text>';
export const label = (x, y, content, size = 15, color = sage, attrs = '') =>
  text(x, y, content, size, color, 'class="label" ' + attrs);

const outlinedTitles = new Map();
export function prepareHeadings(headings) {
  const names = [...new Set(headings)];
  const java = process.env.JAVA_HOME ? join(process.env.JAVA_HOME, 'bin', 'java') : 'java';
  const program = fileURLToPath(new URL('InterOutlines.java', import.meta.url));
  const font = fileURLToPath(new URL('../../../site/assets/inter-semibold.ttf', import.meta.url));
  const output = execFileSync(java, ['-Djava.awt.headless=true', program, font], {
    input: names.join('\n') + '\n', encoding: 'utf8'
  }).trimEnd().split(/\r?\n/);
  if (output.length !== names.length) throw new Error('Could not outline all Inter headings');
  for (const [index, name] of names.entries()) {
    const [advance, path] = output[index].split('\t');
    outlinedTitles.set(name, { advance: Number(advance), path });
  }
}

export function heavy(x, y, content, size = 35, color = ink, attrs = '') {
  const outline = size >= 29 && outlinedTitles.get(content);
  if (!outline || attrs) return text(x, y, content, size, color, 'class="heavy" ' + attrs);
  const path = '<path d="' + outline.path + '" fill="' + color + '" aria-hidden="true"/>';
  return group(x, y, path, size / 100);
}

export const line = (d, stroke = edge, width = 1.5, attrs = '') =>
  '<path d="' + d + '" fill="none" stroke="' + stroke + '" stroke-width="' + width + '" stroke-linecap="round" stroke-linejoin="round" ' + attrs + '/>';
export const dot = (x, y, radius = 4, color = sage, attrs = '') =>
  '<circle cx="' + x + '" cy="' + y + '" r="' + radius + '" fill="' + color + '" ' + attrs + '/>';
export const group = (x, y, body, scale = 1) => '<g transform="translate(' + x + ' ' + y + ') scale(' + scale + ')">' + body + '</g>';
const brandPath = 'M3 12 14 3H32L21 12Z M3 15H20L30 19H13Z M2 31 13 22H31L20 31Z';
export const mark = (x, y, size = 40, color = sage) =>
  group(x, y, '<path d="' + brandPath + '" fill="' + color + '"/>', size / 34);

export const box = (x, y, w, h, title, description, color = sage, pulseDelay = null) => {
  const pulse = pulseDelay === null ? '' :
    '<!-- motion-only -->' + rect(x, y, w, h, 'none', sageBright, 12,
      'class="node-pulse anim-only" style="--delay:' + pulseDelay + 's" stroke-width="1.5"') + '<!-- end motion-only -->';
  return rect(x, y, w, h, panel, edge, 12, 'fill-opacity=".92"') +
    heavy(x + 16, y + 29, title, 20, ink) +
    (description ? text(x + 16, y + 53, description, 17, muted) : '') +
    (color ? dot(x + w - 16, y + 20, 3.2, color) : '') + pulse;
};

export function travelingPoint(d, pace = 4.2, phase = 0, color = '#ffffff', halo = sageMid) {
  return '<!-- motion-only --><g class="path-light anim-only" aria-hidden="true">' +
    '<circle cx="0" cy="0" r="5" fill="' + halo + '" opacity=".42"/>' +
    '<circle cx="0" cy="0" r="2.6" fill="' + color + '" filter="url(#pt-bloom)"/>' +
    '<animateMotion path="' + d + '" dur="' + pace + 's" begin="' + phase + 's" repeatCount="indefinite" calcMode="spline" keyPoints="0;1" keyTimes="0;1" keySplines=".4 0 .2 1"/>' +
    '<animate attributeName="opacity" values="0;1;1;0" keyTimes="0;.12;.85;1" dur="' + pace + 's" begin="' + phase + 's" repeatCount="indefinite"/>' +
    '</g><!-- end motion-only -->';
}

export const flow = (d, phase = 0, color = sage, pace = 5.4, pointColor = '#ffffff') => {
  const p = pace || 5.4;
  return line(d, '#293731', 2.2) +
    line(d, color, 1.8, 'stroke-opacity=".68"') +
    '<!-- motion-only -->' +
    line(d, sageBright, 2.3, 'pathLength="100" class="connector-travel anim-only" stroke-dasharray="18 82" style="--pace:' +
      p + 's;--phase:' + (-phase * 2.5) + 's"') +
    '<!-- end motion-only -->' +
    travelingPoint(d, p * .72, -phase * 2.1, pointColor, color === amber ? amber : sageMid);
};

export const reveal = (body, delay = 0) => '<g class="reveal" style="--delay:' + delay + 's">' + body + '</g>';
export const focus = (x, y, w, h, phase = 0, color = sageBright) =>
  '<!-- motion-only -->' +
  rect(x, y, w, h, 'none', color, 11, 'class="focus-pulse anim-only" style="--delay:' + phase + 's" stroke-width="1.8"') +
  '<!-- end motion-only -->';

export const pathSignal = (d, duration = 3.2, delay = .2, color = sageBright) =>
  travelingPoint(d, duration, -delay, '#ffffff', color);

export const pairs = (collection, build) => {
  for (const mobile of [false, true]) build(mobile, collection + (mobile ? '-mobile' : ''));
};

const baseStyling = "\n  svg { font-family: Inter, \"Segoe UI\", Arial, sans-serif; font-weight: 400; }\n  .heavy { font-weight: 650; letter-spacing: -.025em; }\n  .label { font-family: \"Cascadia Mono\", ui-monospace, Consolas, monospace; letter-spacing: .075em; font-weight: 500; }\n  .reveal { animation: settle .68s cubic-bezier(.16,1,.3,1) var(--delay,0s) both; }\n  .line-draw { stroke-dasharray: 100; animation: line-draw 1.2s cubic-bezier(.65,0,.35,1) var(--delay,0s) both; }\n  .bar { transform-box: fill-box; transform-origin: bottom; animation: bar .88s cubic-bezier(.18,.75,.3,1) var(--delay,0s) both; }\n  @keyframes settle { from { opacity: .35; transform: translateY(6px); } to { opacity: 1; transform: none; } }\n  @keyframes line-draw { from { stroke-dashoffset: 100; opacity: .2; } to { stroke-dashoffset: 0; opacity: .9; } }\n  @keyframes bar { from { transform: scaleY(.12); } to { transform: scaleY(1); } }";

// Explicit phase offsets so consecutive cards never move in lockstep.
const cardPhases = new Map([
  ['hero', -0.4], ['footer', -1.8],
  ['chapter-01', -0.2], ['chapter-02', -1.5], ['chapter-03', -2.8], ['chapter-04', -4.1], ['chapter-05', -5.4],
  ['overview', -0.8], ['revenue', -2.2], ['people', -3.6], ['plans', -5.0], ['renewals', -1.4],
  ['payments', -2.9], ['reports', -4.5], ['calendar', -4.3], ['settings', -5.7], ['search', -0.5], ['workspaces', -2.0], ['exports', -3.4],
  ['architecture', -0.6], ['technology', -2.1], ['capabilities', -3.5], ['installation', -4.9], ['documentation', -6.3]
]);

function perimeterMetrics(name, folder, width, height, radius) {
  const rw = width - 1.2;
  const rh = height - 1.2;
  const rr = Math.max(1, radius - 0.6);
  // Exact rounded-rectangle perimeter for seamless looping.
  const perimeter = Number((2 * (rw + rh) - (8 - 2 * Math.PI) * rr).toFixed(2));
  const dash = Math.round(Math.min(580, Math.max(240, perimeter * 0.18)));
  const gap = Number((perimeter - dash).toFixed(2));
  const midDash = Math.round(dash * 0.56);
  const midGap = Number((perimeter - midDash).toFixed(2));
  const headDash = Math.round(dash * 0.18);
  const headGap = Number((perimeter - headDash).toFixed(2));
  const isMobile = name.endsWith('-mobile');
  const design = name.replace(/-mobile$/, '');
  const dur = isMobile ? 7.5 : (folder === 'panels' ? 7.2 : 8.0);
  const phase = cardPhases.get(design) ?? -1.0;
  return { rw, rh, rr, perimeter, dash, gap, midDash, midGap, headDash, headGap, dur, phase };
}

function traceStyling(m) {
  const leadMid = Number((m.dash - m.midDash).toFixed(2));
  const leadHead = Number((m.dash - m.headDash).toFixed(2));
  const startMid = Number((m.perimeter - leadMid).toFixed(2));
  const endMid = Number((-leadMid).toFixed(2));
  const startHead = Number((m.perimeter - leadHead).toFixed(2));
  const endHead = Number((-leadHead).toFixed(2));
  return "\n  .trace-halo { stroke-dasharray: " + m.dash + " " + m.gap + "; stroke-dashoffset: " + m.perimeter + "; animation: tr-main " + m.dur + "s linear " + m.phase + "s infinite; }\n" +
    "  .trace { stroke-dasharray: " + m.dash + " " + m.gap + "; stroke-dashoffset: " + m.perimeter + "; animation: tr-main " + m.dur + "s linear " + m.phase + "s infinite; }\n" +
    "  .trace-mid { stroke-dasharray: " + m.midDash + " " + m.midGap + "; stroke-dashoffset: " + startMid + "; animation: tr-mid " + m.dur + "s linear " + m.phase + "s infinite; }\n" +
    "  .trace-head { stroke-dasharray: " + m.headDash + " " + m.headGap + "; stroke-dashoffset: " + startHead + "; animation: tr-head " + m.dur + "s linear " + m.phase + "s infinite; }\n" +
    "  .connector-travel { animation: connector-cycle var(--pace) linear var(--phase) infinite; }\n" +
    "  .focus-pulse { animation: focus-cycle 4.4s ease-in-out var(--delay,0s) infinite; }\n" +
    "  .node-pulse { animation: node-cycle 5.2s ease-in-out var(--delay,0s) infinite; }\n" +
    "  .bar-pulse { animation: bar-glow 4.2s ease-in-out infinite; }\n" +
    "  @keyframes tr-main { from { stroke-dashoffset: " + m.perimeter + "; } to { stroke-dashoffset: 0; } }\n" +
    "  @keyframes tr-mid { from { stroke-dashoffset: " + startMid + "; } to { stroke-dashoffset: " + endMid + "; } }\n" +
    "  @keyframes tr-head { from { stroke-dashoffset: " + startHead + "; } to { stroke-dashoffset: " + endHead + "; } }\n" +
    "  @keyframes connector-cycle { from { stroke-dashoffset: 100; } to { stroke-dashoffset: 0; } }\n" +
    "  @keyframes focus-cycle { 0%,100% { stroke-opacity: .24; } 50% { stroke-opacity: .92; } }\n" +
    "  @keyframes node-cycle { 0%,100% { stroke-opacity: .14; } 50% { stroke-opacity: .84; } }\n" +
    "  @keyframes bar-glow { 0%,100% { fill-opacity: .84; } 50% { fill-opacity: 1; } }\n" +
    "  @media (prefers-reduced-motion: reduce) {\n" +
    "    .reveal,.line-draw,.bar { animation: none !important; }\n" +
    "    .line-draw { stroke-dashoffset: 0; }\n" +
    "    .trace,.trace-halo,.trace-mid,.trace-head,.connector-travel,.path-light,.focus-pulse,.node-pulse,.anim-only { display: none; }\n" +
    "  }\n";
}

function perimeterElements(m) {
  const baseRect = '<rect x=".6" y=".6" width="' + m.rw + '" height="' + m.rh + '" rx="' + m.rr +
    '" fill="none" stroke="#485e54" stroke-opacity=".42"/>';
  const trace = '<!-- motion-only -->' +
    '<rect class="trace-halo anim-only" x=".6" y=".6" width="' + m.rw + '" height="' + m.rh + '" rx="' + m.rr +
    '" fill="none" stroke="#7aa88a" stroke-opacity=".28" stroke-width="4.4" stroke-linecap="round"/>' +
    '<rect class="trace anim-only" x=".6" y=".6" width="' + m.rw + '" height="' + m.rh + '" rx="' + m.rr +
    '" fill="none" stroke="url(#rim-trace)" stroke-width="1.9" stroke-linecap="round"/>' +
    '<rect class="trace-mid anim-only" x=".6" y=".6" width="' + m.rw + '" height="' + m.rh + '" rx="' + m.rr +
    '" fill="none" stroke="#d9eccb" stroke-opacity=".88" stroke-width="1.8" stroke-linecap="round"/>' +
    '<rect class="trace-head anim-only" x=".6" y=".6" width="' + m.rw + '" height="' + m.rh + '" rx="' + m.rr +
    '" fill="none" stroke="#ffffff" stroke-opacity=".98" stroke-width="2.1" stroke-linecap="round"/>' +
    '<!-- end motion-only -->';
  return baseRect + trace;
}

function sharedDefs(width, height) {
  return '<linearGradient id="bg-grad" x1="0" y1="0" x2="1" y2="1">' +
    '<stop offset="0" stop-color="#0d1513"/><stop offset=".55" stop-color="#080c0b"/><stop offset="1" stop-color="#040606"/></linearGradient>' +
    '<radialGradient id="readme-depth" cx="50%" cy="50%" r="50%">' +
    '<stop offset="0" stop-color="#4e6d5a" stop-opacity=".52"/><stop offset=".6" stop-color="#283d32" stop-opacity=".22"/><stop offset="1" stop-color="#0c1512" stop-opacity="0"/></radialGradient>' +
    '<radialGradient id="readme-edge-depth" cx="50%" cy="50%" r="50%">' +
    '<stop offset="0" stop-color="#8bb08d" stop-opacity=".22"/><stop offset="1" stop-color="#0c1512" stop-opacity="0"/></radialGradient>' +
    '<linearGradient id="rim-trace" x1="0" y1="0" x2="1" y2="1">' +
    '<stop offset="0" stop-color="#f2fae8"/><stop offset=".45" stop-color="#c6d7ad"/><stop offset=".85" stop-color="#7aa88a"/><stop offset="1" stop-color="#5d886b" stop-opacity=".7"/></linearGradient>' +
    '<pattern id="bg-grid" width="32" height="32" patternUnits="userSpaceOnUse">' +
    '<path d="M32 0H0V32" fill="none" stroke="#62806e" stroke-opacity=".12" stroke-width="1"/></pattern>' +
    '<radialGradient id="grid-fade" cx="68%" cy="46%" r="62%"><stop offset="0" stop-color="#fff"/><stop offset="1" stop-color="#000"/></radialGradient>' +
    '<mask id="grid-mask"><rect width="' + width + '" height="' + height + '" fill="url(#grid-fade)"/></mask>' +
    '<filter id="pt-bloom" x="-80%" y="-80%" width="260%" height="260%">' +
    '<feGaussianBlur stdDeviation="2.6" result="b"/><feMerge><feMergeNode in="b"/><feMergeNode in="SourceGraphic"/></feMerge></filter>' +
    '<radialGradient id="rule-pulse"><stop offset="0" stop-color="#ffffff"/><stop offset=".45" stop-color="#c6d7ad" stop-opacity=".85"/><stop offset="1" stop-color="#7aa88a" stop-opacity="0"/></radialGradient>' +
    '<linearGradient id="text-sheen" gradientUnits="userSpaceOnUse" x1="-220" y1="0" x2="0" y2="0">' +
    '<stop offset="0" stop-color="#c6d7ad"/><stop offset=".5" stop-color="#ffffff"/><stop offset="1" stop-color="#c6d7ad"/>' +
    '<animateTransform attributeName="gradientTransform" type="translate" values="0 0;1400 0;1400 0" keyTimes="0;.42;1" dur="7.5s" begin="0.8s" repeatCount="indefinite"/></linearGradient>';
}

function ambientBackdrop(width, height) {
  const rxA = Math.round(width * .42), ryA = Math.max(120, Math.round(height * .72));
  const rxB = Math.round(width * .36), ryB = Math.max(100, Math.round(height * .55));
  return '<rect width="' + width + '" height="' + height + '" fill="url(#bg-grad)"/>' +
    '<rect width="' + width + '" height="' + height + '" fill="url(#bg-grid)" mask="url(#grid-mask)"/>' +
    '<ellipse cx="' + Math.round(width * .82) + '" cy="' + Math.round(height * .24) + '" rx="' + rxA + '" ry="' + ryA + '" fill="url(#readme-depth)">' +
    '<animateTransform attributeName="transform" type="translate" values="0 0;-48 18;0 0" dur="16s" repeatCount="indefinite" calcMode="spline" keySplines=".45 0 .55 1;.45 0 .55 1"/></ellipse>' +
    '<ellipse cx="' + Math.round(width * .18) + '" cy="' + Math.round(height * .88) + '" rx="' + rxB + '" ry="' + ryB + '" fill="url(#readme-edge-depth)">' +
    '<animateTransform attributeName="transform" type="translate" values="0 0;52 -16;0 0" dur="20s" repeatCount="indefinite" calcMode="spline" keySplines=".45 0 .55 1;.45 0 .55 1"/></ellipse>';
}

export function asset(name, width, height, title, description, body, options = {}) {
  const folder = options.folder ?? 'panels';
  const radius = options.radius ?? 18;
  const framed = folder !== 'links';
  const metrics = framed ? perimeterMetrics(name, folder, width, height, radius) : null;
  mkdirSync(new URL(folder + '/', directory), { recursive: true });
  const document = '<svg xmlns="http://www.w3.org/2000/svg" width="' + width + '" height="' + height +
    '" viewBox="0 0 ' + width + ' ' + height + '" role="img" aria-labelledby="title description">\n' +
    '<title id="title">' + escape(title) + '</title>\n<desc id="description">' + escape(description) + '</desc>\n' +
    '<defs><clipPath id="frame">' + rect(0, 0, width, height, 'white', 'none', radius) +
    '</clipPath>' + (framed ? sharedDefs(width, height) : '') + (options.defs ?? '') + '</defs>\n' +
    '<style>' + baseStyling + (framed ? traceStyling(metrics) : '\n  @media (prefers-reduced-motion: reduce) { .reveal { animation: none !important; } }\n') +
    (options.css ?? '') + '\n</style>\n' +
    '<g clip-path="url(#frame)">\n' +
    (framed ? ambientBackdrop(width, height) : rect(0, 0, width, height, options.background ?? base, 'none', 0)) +
    '\n' + body + '\n' +
    (framed ? perimeterElements(metrics) : '') +
    '\n</g>\n' +
    (framed ? '' : rect(.5, .5, width - 1, height - 1, 'none', options.border ?? edge, radius) + '\n') +
    '</svg>\n';
  writeFileSync(new URL(folder + '/' + name + '.svg', directory), document);
  if (!framed) return;

  // Select still images at the HTML layer so reduced motion also works in isolated image documents.
  const stillFolder = 'still/' + folder;
  mkdirSync(new URL(stillFolder + '/', directory), { recursive: true });
  const still = document
    .replace(/<!-- motion-only -->[\s\S]*?<!-- end motion-only -->/g, '')
    .replace(/<animateTransform[^>]*\/>/g, '')
    .replace(/<animateMotion[^>]*\/>/g, '')
    .replace(/<animate[^>]*\/>/g, '')
    .replace(/<style>[\s\S]*?<\/style>/, '<style>svg{font-family:Inter,"Segoe UI",Arial,sans-serif}.heavy{font-weight:650;letter-spacing:-.025em}.label{font-family:"Cascadia Mono",ui-monospace,Consolas,monospace;letter-spacing:.075em;font-weight:500}.anim-only,.path-light{display:none}</style>');
  writeFileSync(new URL(stillFolder + '/' + name + '.svg', directory), still);
}
