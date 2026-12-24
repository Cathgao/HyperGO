// Draws images.html in headless Chrome and stores the launcher icon and the images of the README.
// Usage: node docs/design/export.mjs [part of a file name]      CHROME=<path> uses another browser
import { spawn } from 'node:child_process';
import { mkdirSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { createServer } from 'node:http';
import { tmpdir } from 'node:os';
import { basename, dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const here = dirname(fileURLToPath(import.meta.url));
const root = join(here, '..', '..');
const chrome = process.env.CHROME || 'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe';
const wanted = process.argv[2] ?? '';

const script = `<script>(async () => {
  for (const [name, draw] of Object.entries(window.draw)) if (name.includes(${JSON.stringify(wanted)})) {
    const picture = await draw();
    const file = await new Promise((done) => picture.toBlob(done, 'image/webp', 0.92));
    await fetch('/store?' + encodeURIComponent(name), { method: 'POST', body: file });
  }
  await fetch('/done', { method: 'POST' });
})().catch((error) => fetch('/failed?' + encodeURIComponent(error), { method: 'POST' }))</script>`;

const work = mkdtempSync(join(tmpdir(), 'hypergo-'));
let browser;
try {
  await new Promise((resolve, reject) => {
    const server = createServer((request, response) => {
      const [path, query = ''] = request.url.split('?');
      const said = decodeURIComponent(query);
      if (request.method === 'GET') {
        if (path === '/') return response.setHeader('Content-Type', 'text/html').end(readFileSync(join(here, 'images.html'), 'utf8').replace('</html>', () => script + '</html>'));
        if (path.startsWith('/screens/')) return response.setHeader('Content-Type', 'image/webp').end(readFileSync(join(here, 'screens', basename(path))));
        return response.writeHead(404).end();
      }
      const parts = [];
      request.on('data', (part) => parts.push(part)).on('end', () => {
        response.end();
        if (path === '/store') {
          const out = join(root, said);
          mkdirSync(dirname(out), { recursive: true });
          writeFileSync(out, Buffer.concat(parts));
          console.log(said);
          return;
        }
        server.close();
        server.closeAllConnections();
        path === '/done' ? resolve() : reject(Error(said));
      });
    }).listen(0, '127.0.0.1', () => {
      browser = spawn(chrome, [
        '--headless=new', '--use-angle=swiftshader', '--enable-unsafe-swiftshader', `--user-data-dir=${work}`,
        '--no-first-run', '--remote-debugging-port=0', `http://127.0.0.1:${server.address().port}/?export`
      ], { stdio: 'ignore' }).on('error', reject);
    });
  });
} finally {
  const gone = browser && new Promise((done) => browser.once('exit', done));
  browser?.kill();
  await gone;
  rmSync(work, { recursive: true, force: true, maxRetries: 10, retryDelay: 300 });
}
