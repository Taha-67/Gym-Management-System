import { createServer } from 'node:http';
import { createReadStream } from 'node:fs';
import { stat } from 'node:fs/promises';
import { extname } from 'node:path';

const site = new URL('../../site/', import.meta.url);
const projectPath = '/Gym-Management-System/';
const types = {
  '.html': 'text/html', '.js': 'text/javascript', '.css': 'text/css',
  '.svg': 'image/svg+xml', '.png': 'image/png', '.webp': 'image/webp', '.ttf': 'font/ttf',
};

createServer(async (request, response) => {
  try {
    const { pathname } = new URL(request.url, 'http://127.0.0.1');
    if (!pathname.startsWith(projectPath)) throw new Error('Outside the project path');
    const relative = pathname.slice(projectPath.length);
    const file = new URL(relative.endsWith('/') || !relative ? relative + 'index.html' : relative, site);
    if (!file.href.startsWith(site.href) || !(await stat(file)).isFile()) throw new Error('Missing file');
    response.writeHead(200, { 'Content-Type': types[extname(file.pathname)] ?? 'application/octet-stream' });
    createReadStream(file).pipe(response);
  } catch {
    response.writeHead(404).end('File not found');
  }
}).listen(Number(process.env.GYMSTACK_DEMO_PORT || 8766), '127.0.0.1');
