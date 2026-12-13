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
      'class="node-pulse" style="--delay:' + pulseDelay + 's" stroke-width="1.5"') + '<!-- end motion-only -->';
  return rect(x, y, w, h, panel, edge, 12, 'fill-opacity=".92"') +
    heavy(x + 16, y + 29, title, 20, ink) +
    (description ? text(x + 16, y + 53, description, 17, muted) : '') +
    (color ? dot(x + w - 16, y + 20, 3.2, color) : '') + pulse;
};

export function travelingPoint(d, pace = 4.2, phase = 0, color = '#ffffff', halo = sageMid) {
  return '<!-- motion-only --><g class="path-light anim-only" aria-hidden="true">' +
    '<circle cx="0" cy="0" r="5" fill="' + halo + '" opacity=".38"/>' +
    '<circle cx="0" cy="0" r="2.5" fill="' + color + '" filter="url(#pt-bloom)"/>' +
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

const styling = "\n  svg { font-family: Inter, \"Segoe UI\", Arial, sans-serif; font-weight: 400; }\n  .heavy { font-weight: 650; letter-spacing: -.025em; }\n  .label { font-family: \"Cascadia Mono\", ui-monospace, Consolas, monospace; letter-spacing: .075em; font-weight: 500; }\n  .reveal { animation: settle .68s cubic-bezier(.16,1,.3,1) var(--delay,0s) both; }\n  .trace { stroke-dasharray: 100; animation: trace 1.1s cubic-bezier(.65,0,.35,1) var(--delay,0s) both; }\n  .bar { transform-box: fill-box; transform-origin: bottom; animation: bar .88s cubic-bezier(.18,.75,.3,1) var(--delay,0s) both; }\n  @keyframes settle { from { opacity: .35; transform: translateY(6px); } to { opacity: 1; transform: none; } }\n  @keyframes trace { from { stroke-dashoffset: 100; opacity: .2; } to { stroke-dashoffset: 0; opacity: .88; } }\n  @keyframes bar { from { transform: scaleY(.12); } to { transform: scaleY(1); } }\n  @media (prefers-reduced-motion: reduce) {\n    .reveal,.trace,.bar { animation: none !important; }\n    .anim-only,.path-light { display: none; }\n  }";

const motionStyling = "\n  .rim-halo,.rim-travel,.rim-glint { animation: rim-cycle var(--pace) linear var(--phase) infinite; stroke-linecap: round; }\n  .rim-halo { stroke-width: 5.5; stroke-opacity: .22; }\n  .rim-travel { stroke-width: 1.9; stroke-opacity: .94; }\n  .rim-glint { stroke-width: 2.2; stroke-opacity: .98; }\n  .rim-corners { animation: corner-cycle 7.5s ease-in-out var(--phase) infinite; }\n  .rim-corners-alt { animation: corner-cycle 7.5s ease-in-out calc(var(--phase) - 3.75s) infinite; }\n  .connector-travel { animation: connector-cycle var(--pace) linear var(--phase) infinite; }\n  .focus-pulse { animation: focus-cycle 4.4s ease-in-out var(--delay,0s) infinite; }\n  .node-pulse { animation: node-cycle 5.2s ease-in-out var(--delay,0s) infinite; }\n  .bar-pulse { animation: bar-glow 4.2s ease-in-out infinite; }\n  @keyframes rim-cycle { from { stroke-dashoffset: 100; } to { stroke-dashoffset: 0; } }\n  @keyframes corner-cycle { 0%,100% { opacity: .32; } 50% { opacity: .95; } }\n  @keyframes connector-cycle { from { stroke-dashoffset: 100; } to { stroke-dashoffset: 0; } }\n  @keyframes focus-cycle { 0%,100% { stroke-opacity: .24; } 50% { stroke-opacity: .92; } }\n  @keyframes node-cycle { 0%,100% { stroke-opacity: .12; } 50% { stroke-opacity: .82; } }\n  @keyframes bar-glow { 0%,100% { fill-opacity: .84; } 50% { fill-opacity: 1; } }\n  @media (prefers-reduced-motion: reduce) {\n    .rim-motion,.connector-travel,.path-light,.focus-pulse,.node-pulse,.anim-only { display: none; }\n    .rim-halo,.rim-travel,.rim-glint,.rim-corners,.rim-corners-alt,.connector-travel,.focus-pulse,.node-pulse,.bar-pulse { animation: none !important; }\n  }\n";

function edgeMotion(name, folder, width, height, radius) {
  if (folder === 'links') return '';
  const design = name.replace(/-mobile$/, '');
  const hash = [...design].reduce((sum, char) => sum + char.charCodeAt(0), 0);
  const pace = (folder === 'brand' || folder === 'chapters' ? 7.6 : 8.2) + (hash % 4) * 0.7;
  const phase = 'style="--pace:' + pace.toFixed(1) + 's;--phase:-' + ((hash % 6) + 0.6).toFixed(1) + 's"';
  const rail = 'pathLength="100" ' + phase;
  const cLen = Math.min(46, Math.round(height * .28));
  const corner = 'M4.5 ' + (radius + cLen) + 'V' + (radius + 4) +
    'Q4.5 4.5 ' + (radius + 4) + ' 4.5H' + (radius + cLen + 14);
  const glow = () => line(corner, sageMid, 4.8, 'stroke-opacity=".24"') +
    line(corner, sageBright, 1.35, 'stroke-opacity=".9"');
  const corners = '<g class="rim-corners" ' + phase + '>' + glow() +
    '<g transform="translate(' + width + ' ' + height + ') rotate(180)">' + glow() + '</g></g>' +
    '<g class="rim-corners-alt" ' + phase + '>' +
    '<g transform="translate(' + width + ' 0) scale(-1 1)">' + glow() + '</g>' +
    '<g transform="translate(0 ' + height + ') scale(1 -1)">' + glow() + '</g></g>';
  return rect(3.5, 3.5, width - 7, height - 7, 'none', '#879f8b', Math.max(4, radius - 3), 'stroke-opacity=".22"') +
    '<!-- motion-only --><g class="rim-motion anim-only" aria-hidden="true">' +
    corners +
    rect(1.5, 1.5, width - 3, height - 3, 'none', sageMid, Math.max(4, radius - 1),
      rail + ' class="rim-halo" stroke-dasharray="20 80"') +
    rect(1.5, 1.5, width - 3, height - 3, 'none', 'url(#rim-trace)', Math.max(4, radius - 1),
      rail + ' class="rim-travel" stroke-dasharray="22 78"') +
    rect(1.5, 1.5, width - 3, height - 3, 'none', '#ffffff', Math.max(4, radius - 1),
      rail + ' class="rim-glint" stroke-dasharray="2.4 97.6"') +
    '</g><!-- end motion-only -->';
}

function sharedDefs(width, height) {
  return '<linearGradient id="bg-grad" x1="0" y1="0" x2="1" y2="1">' +
    '<stop offset="0" stop-color="#0d1513"/><stop offset=".55" stop-color="#080c0b"/><stop offset="1" stop-color="#040606"/></linearGradient>' +
    '<radialGradient id="readme-depth" cx="50%" cy="50%" r="50%">' +
    '<stop offset="0" stop-color="#4e6d5a" stop-opacity=".52"/><stop offset=".6" stop-color="#283d32" stop-opacity=".22"/><stop offset="1" stop-color="#0c1512" stop-opacity="0"/></radialGradient>' +
    '<radialGradient id="readme-edge-depth" cx="50%" cy="50%" r="50%">' +
    '<stop offset="0" stop-color="#8bb08d" stop-opacity=".22"/><stop offset="1" stop-color="#0c1512" stop-opacity="0"/></radialGradient>' +
    '<linearGradient id="rim-trace" x1="0" y1="0" x2="1" y2="1">' +
    '<stop offset="0" stop-color="#ffffff"/><stop offset=".3" stop-color="#e5f2d8"/><stop offset=".68" stop-color="#7aa88a"/><stop offset="1" stop-color="#3a4b44" stop-opacity="0"/></linearGradient>' +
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
  const decoration = edgeMotion(name, folder, width, height, radius);
  mkdirSync(new URL(folder + '/', directory), { recursive: true });
  const document = '<svg xmlns="http://www.w3.org/2000/svg" width="' + width + '" height="' + height +
    '" viewBox="0 0 ' + width + ' ' + height + '" role="img" aria-labelledby="title description">\n' +
    '<title id="title">' + escape(title) + '</title>\n<desc id="description">' + escape(description) + '</desc>\n' +
    '<defs><clipPath id="frame">' + rect(0, 0, width, height, 'white', 'none', radius) +
    '</clipPath>' + (decoration ? sharedDefs(width, height) : '') + (options.defs ?? '') + '</defs>\n' +
    '<style>' + styling + (decoration ? motionStyling : '') + (options.css ?? '') + '\n</style>\n' +
    '<g clip-path="url(#frame)">\n' +
    (decoration ? ambientBackdrop(width, height) : rect(0, 0, width, height, options.background ?? base, 'none', 0)) +
    '\n' + body + '\n</g>\n' + decoration +
    rect(.6, .6, width - 1.2, height - 1.2, 'none', options.border ?? edge, radius - .4, 'stroke-opacity=".65"') + '\n</svg>\n';
  writeFileSync(new URL(folder + '/' + name + '.svg', directory), document);
  if (folder === 'links') return;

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
