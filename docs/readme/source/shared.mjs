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
export const flow = (d, phase = 0, color = sage, pace = 0) =>
  line(d, edge, 2) + line(d, color, 2.5, 'pathLength="100" class="trace" style="--delay:' + phase + 's"') +
  (pace ? line(d, '#d4e6c7', 2.6, 'pathLength="100" class="connector-travel" stroke-dasharray="13 87" style="--pace:' +
    pace + 's;--phase:' + (-phase * 10) + 's"') : '');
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
const illuminatedPanels = new Set(['overview', 'revenue', 'people', 'renewals', 'payments',
  'architecture', 'technology', 'installation']);
function edgeMotion(name, folder, width, height, radius) {
  const design = name.replace(/-mobile$/, '');
  const rhythmic = folder === 'chapters' || folder === 'brand' || illuminatedPanels.has(design);
  if (!rhythmic) return '';
  const pace = 10 + [...design].reduce((sum, char) => sum + char.charCodeAt(0), 0) % 11;
  const style = 'pathLength="100" style="--pace:' + pace + 's;--phase:-' + (pace % 6) + 's"';
  return '<g class="rim-motion" aria-hidden="true">' +
    rect(2, 2, width - 4, height - 4, 'none', '#91bb9d', radius - 1,
      style + ' class="rim-halo" stroke-dasharray="17 83"') +
    rect(2, 2, width - 4, height - 4, 'none', '#cedfc0', radius - 1,
      style + ' class="rim-travel" stroke-dasharray="8 92"') +
    '</g>';
}
const depth = '<radialGradient id="readme-depth" cx=".91" cy="0" r=".88">' +
  '<stop stop-color="#344d42" stop-opacity=".58"/><stop offset="1" stop-color="#1a2923" stop-opacity="0"/>' +
  '</radialGradient>';
const motionStyling = "\n  .rim-halo, .rim-travel { animation: rim-cycle var(--pace) linear var(--phase) infinite; }\n  .rim-halo { stroke-width: 5; stroke-opacity: .18; }\n  .rim-travel { stroke-width: 1.5; stroke-opacity: .84; }\n  .connector-travel { animation: connector-cycle var(--pace) ease-in-out var(--phase) infinite; }\n  .depth-breath { animation: depth-cycle 16s ease-in-out -5s infinite; }\n  @keyframes rim-cycle { from { stroke-dashoffset: 0; } to { stroke-dashoffset: -100; } }\n  @keyframes connector-cycle {\n    0% { stroke-dashoffset: 15; opacity: 0; }\n    20%, 80% { opacity: .78; }\n    100% { stroke-dashoffset: -100; opacity: 0; }\n  }\n  @keyframes depth-cycle { 0%, 100% { opacity: .35; } 50% { opacity: .61; } }\n  @media (prefers-reduced-motion: reduce) {\n    .rim-halo, .rim-travel, .connector-travel, .depth-breath { animation: none !important; }\n    .rim-motion, .connector-travel { display: none; }\n  }\n";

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
    (decoration ? rect(0, 0, width, height, 'url(#readme-depth)', 'none', 0, 'class="depth-breath" opacity=".44"') : '') +
    '\n' + body + '\n</g>\n' + decoration +
    rect(.5, .5, width - 1, height - 1, 'none', options.border ?? edge, options.radius ?? 18) + '\n</svg>\n';
  writeFileSync(new URL(folder + '/' + name + '.svg', directory), document);
  if (folder === 'links') return;

  // Select still images at the HTML layer so reduced motion also works in isolated image documents.
  const stillFolder = 'still/' + folder;
  mkdirSync(new URL(stillFolder + '/', directory), { recursive: true });
  const still = document
    .replace(/<g class="rim-motion"[^>]*>.*?<\/g>/g, '')
    .replace(/<path[^>]*class="connector-travel"[^>]*\/>/g, '')
    .replace(/<circle[^>]*class="signal"><animateMotion[^>]*\/><\/circle>/g, '')
    .replace(/<style>[\s\S]*?<\/style>/, '<style>svg{font-family:Inter,"Segoe UI",Arial,sans-serif}.heavy{font-weight:650;letter-spacing:-.025em}.label{font-family:"Cascadia Mono",ui-monospace,Consolas,monospace;letter-spacing:.065em;font-weight:500}</style>');
  writeFileSync(new URL(stillFolder + '/' + name + '.svg', directory), still);
}
