import { mkdirSync, writeFileSync, readFileSync } from 'node:fs';
import { execFileSync } from 'node:child_process';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';

const directory = new URL('../', import.meta.url);
export const readProject = path => readFileSync(new URL('../../../' + path, import.meta.url));
export const ink = '#eff2e9', muted = '#b5c0b7', sage = '#c6d7ad', amber = '#e8cb95';
export const base = '#0b0f0f', panel = '#151d1b', edge = '#40514a';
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
export const box = (x, y, w, h, title, description, color = sage) =>
  rect(x, y, w, h) + heavy(x + 16, y + 29, title, 20, ink) +
  (description ? text(x + 16, y + 53, description, 17, muted) : '') +
  (color ? dot(x + w - 16, y + 20, 3, color) : '');
function travelingPoint(d, pace, phase) {
  return '<!-- motion-only --><g class="path-light" aria-hidden="true" opacity="0">' +
    dot(0, 0, 5, '#a6c8a3', 'opacity=".26"') + dot(0, 0, 2.45, '#e2efd4') +
    '<animateMotion path="' + d + '" dur="' + pace + 's" begin="' + phase + 's" repeatCount="indefinite"/>' +
    '<animate attributeName="opacity" values="0;1;1;0" keyTimes="0;.13;.82;1" dur="' + pace +
    's" begin="' + phase + 's" repeatCount="indefinite"/></g><!-- end motion-only -->';
}

export const flow = (d, phase = 0, color = sage, pace = 0) =>
  line(d, edge, 2) + line(d, color, 2.5, 'pathLength="100" class="trace" style="--delay:' + phase + 's"') +
  (pace ? line(d, '#d4e6c7', 2.6, 'pathLength="100" class="connector-travel" stroke-dasharray="13 87" style="--pace:' +
    pace + 's;--phase:' + (-phase * 10) + 's"') + travelingPoint(d, pace, -phase * 6) : '');
export const reveal = (body, delay = 0) => '<g class="reveal" style="--delay:' + delay + 's">' + body + '</g>';
export const focus = (x, y, w, h, phase = 0, color = sage) =>
  rect(x, y, w, h, 'none', color, 10, 'class="focus" style="--delay:' + phase + 's" stroke-width="2"');
export const pathSignal = (d, duration = 1.7, delay = .2) =>
  '<circle r="5" fill="' + sage + '" class="signal"><animateMotion path="' + d + '" dur="' + duration +
  's" begin="' + delay + 's" repeatCount="1" fill="freeze"/></circle>';
export const pairs = (collection, build) => {
  for (const mobile of [false, true]) build(mobile, collection + (mobile ? '-mobile' : ''));
};
const styling = "\n  svg { font-family: Inter, \"Segoe UI\", Arial, sans-serif; font-weight: 400; }\n  .heavy { font-weight: 650; letter-spacing: -.025em; }\n  .label { font-family: \"Cascadia Mono\", ui-monospace, Consolas, monospace; letter-spacing: .065em; font-weight: 500; }\n  .reveal { animation: settle .66s cubic-bezier(.18,.8,.22,1) var(--delay,0s) both; }\n  .trace { stroke-dasharray: 100; animation: trace .84s ease-out var(--delay,0s) both; }\n  .focus { animation: focus .86s ease-out var(--delay,0s) both; }\n  .bar { transform-box: fill-box; transform-origin: bottom; animation: bar .88s cubic-bezier(.18,.75,.3,1) var(--delay,0s) both; }\n  .signal { animation: signal 2.6s linear both; }\n  @keyframes settle { from { opacity: .12; transform: translateY(6px); } to { opacity: 1; transform: none; } }\n  @keyframes trace { from { stroke-dashoffset: 100; opacity: 0; } to { stroke-dashoffset: 0; opacity: .85; } }\n  @keyframes focus { from { opacity: .26; } 52% { opacity: 1; } to { opacity: .74; } }\n  @keyframes bar { from { transform: scaleY(.08); } to { transform: scaleY(1); } }\n  @keyframes signal { 0%,8%,89%,100% { opacity: 0; } 20%,76% { opacity: 1; } }\n  @media (prefers-reduced-motion: reduce) {\n    .reveal,.trace,.focus,.bar,.signal { animation: none !important; }\n    .signal { display: none; }\n  }";
const featureFrames = new Set(['overview', 'revenue', 'people', 'renewals', 'payments',
  'architecture', 'technology', 'installation']);

function edgeMotion(name, folder, width, height, radius) {
  if (folder === 'links') return '';
  const design = name.replace(/-mobile$/, '');
  const prominent = folder === 'chapters' || folder === 'brand' || featureFrames.has(design);
  const pace = (prominent ? 8 : 14) + [...design].reduce((sum, char) => sum + char.charCodeAt(0), 0) % 7;
  const phase = 'style="--pace:' + pace + 's;--phase:-' + (pace % 6) + 's"';
  const rail = 'pathLength="100" ' + phase;
  const corner = 'M5 ' + (radius + 22) + 'V' + (radius + 5) +
    'Q5 5 ' + (radius + 5) + ' 5H' + (radius + 43);
  const glow = () => line(corner, '#99ba9c', 4.6, 'stroke-opacity=".22"') +
    line(corner, '#bacfb2', 1.25);
  const corners = '<g class="rim-corners" ' + phase + '>' + glow() +
    '<g transform="translate(' + width + ' ' + height + ') rotate(180)">' + glow() + '</g></g>';
  return rect(4.5, 4.5, width - 9, height - 9, 'none', '#879f8b', radius - 3, 'stroke-opacity=".31"') +
    '<!-- motion-only --><g class="rim-motion' + (prominent ? '' : ' quiet') + '" aria-hidden="true">' +
    corners +
    rect(1.8, 1.8, width - 3.6, height - 3.6, 'none', '#7aa88a', radius - 1,
      rail + ' class="rim-halo" stroke-dasharray="18 82"') +
    rect(1.8, 1.8, width - 3.6, height - 3.6, 'none', '#bad2b2', radius - 1,
      rail + ' class="rim-travel" stroke-dasharray="11 89"') +
    rect(1.8, 1.8, width - 3.6, height - 3.6, 'none', '#e5f2d8', radius - 1,
      rail + ' class="rim-glint" stroke-dasharray="1.3 98.7"') +
    '</g><!-- end motion-only -->';
}

const depth = '<radialGradient id="readme-depth" cx=".91" cy="0" r=".9">' +
  '<stop stop-color="#4a6353" stop-opacity=".74"/><stop offset=".52" stop-color="#2a3f34" stop-opacity=".33"/>' +
  '<stop offset="1" stop-color="#15251e" stop-opacity="0"/></radialGradient>' +
  '<radialGradient id="readme-edge-depth" cx=".03" cy=".98" r=".5">' +
  '<stop stop-color="#354c3e" stop-opacity=".49"/><stop offset="1" stop-color="#15251e" stop-opacity="0"/></radialGradient>';
const motionStyling = "\n  .rim-halo,.rim-travel,.rim-glint { animation: rim-cycle var(--pace) linear var(--phase) infinite; stroke-linecap: round; }\n  .rim-halo { stroke-width: 7; stroke-opacity: .22; }\n  .rim-travel { stroke-width: 2.5; stroke-opacity: .88; }\n  .rim-glint { stroke-width: 2.8; stroke-opacity: .97; }\n  .rim-motion.quiet { opacity: .65; }\n  .rim-corners { animation: corner-cycle 9s ease-in-out var(--phase) infinite; }\n  .connector-travel { animation: connector-cycle var(--pace) ease-in-out var(--phase) infinite; }\n  .depth-breath { animation: depth-cycle 15s ease-in-out -5s infinite; }\n  @keyframes rim-cycle { from { stroke-dashoffset: 0; } to { stroke-dashoffset: -100; } }\n  @keyframes corner-cycle { 0%,100% { opacity: .25; } 50% { opacity: .87; } }\n  @keyframes connector-cycle {\n    0% { stroke-dashoffset: 15; opacity: 0; }\n    20%, 80% { opacity: .84; }\n    100% { stroke-dashoffset: -100; opacity: 0; }\n  }\n  @keyframes depth-cycle { 0%,100% { opacity: .42; } 50% { opacity: .69; } }\n  @media (prefers-reduced-motion: reduce) {\n    .rim-motion,.connector-travel,.path-light { display: none; }\n    .rim-halo,.rim-travel,.rim-glint,.rim-corners,.connector-travel,.depth-breath { animation: none !important; }\n  }\n";

export function asset(name, width, height, title, description, body, options = {}) {
  const folder = options.folder ?? 'panels';
  const radius = options.radius ?? 18;
  const decoration = edgeMotion(name, folder, width, height, radius);
  mkdirSync(new URL(folder + '/', directory), { recursive: true });
  const document = '<svg xmlns="http://www.w3.org/2000/svg" width="' + width + '" height="' + height +
    '" viewBox="0 0 ' + width + ' ' + height + '" role="img" aria-labelledby="title description">\n' +
    '<title id="title">' + escape(title) + '</title>\n<desc id="description">' + escape(description) + '</desc>\n' +
    '<defs><clipPath id="frame">' + rect(0, 0, width, height, 'white', 'none', options.radius ?? 18) +
    '</clipPath>' + (options.defs ?? '') + (decoration ? depth : '') + '</defs>\n<style>' + styling + (decoration ? motionStyling : '') + (options.css ?? '') + '\n</style>\n' +
    '<g clip-path="url(#frame)">\n' + rect(0, 0, width, height, options.background ?? base, 'none', 0) +
    (decoration ? rect(0, 0, width, height, 'url(#readme-depth)', 'none', 0, 'class="depth-breath" opacity=".48"') +
      rect(0, 0, width, height, 'url(#readme-edge-depth)', 'none', 0, 'opacity=".52"') : '') +
    '\n' + body + '\n</g>\n' + decoration +
    rect(.5, .5, width - 1, height - 1, 'none', options.border ?? edge, options.radius ?? 18) + '\n</svg>\n';
  writeFileSync(new URL(folder + '/' + name + '.svg', directory), document);
  if (folder === 'links') return;

  // Select still images at the HTML layer so reduced motion also works in isolated image documents.
  const stillFolder = 'still/' + folder;
  mkdirSync(new URL(stillFolder + '/', directory), { recursive: true });
  const still = document
    .replace(/<!-- motion-only -->[\s\S]*?<!-- end motion-only -->/g, '')
    .replace(/<path[^>]*class="connector-travel"[^>]*\/>/g, '')
    .replace(/<circle[^>]*class="signal"><animateMotion[^>]*\/><\/circle>/g, '')
    .replace(/<style>[\s\S]*?<\/style>/, '<style>svg{font-family:Inter,"Segoe UI",Arial,sans-serif}.heavy{font-weight:650;letter-spacing:-.025em}.label{font-family:"Cascadia Mono",ui-monospace,Consolas,monospace;letter-spacing:.065em;font-weight:500}</style>');
  writeFileSync(new URL(stillFolder + '/' + name + '.svg', directory), still);
}
