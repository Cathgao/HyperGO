// SVG -> PNG export for the HyperGO icon set, rendered by headless Chrome.
// Usage: node export-png.mjs          export everything (set CHROME=<path to chrome.exe> to override)
//        node export-png.mjs docs     export only the README images (WebP) into ../docs/images
//        node export-png.mjs banner   export only the README banner
import { execFileSync } from 'node:child_process';
import { mkdirSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { dirname, join } from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';

const root = dirname(fileURLToPath(import.meta.url));
const chrome = process.env.CHROME || 'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe';
const svg = (name) => readFileSync(join(root, 'svg', name), 'utf8').trim();
// SVGs rendered as data URLs cannot load files, so inline ../screenshots/* references as data URIs.
const inlineShots = (src) => src.replace(/href="\.\.\/screenshots\/([^"]+)"/g, (_, f) =>
  `href="data:image/${f.split('.').pop()};base64,${readFileSync(join(root, 'screenshots', f)).toString('base64')}"`);
const sized = (src, px) => src.replace('<svg ', `<svg width="${px}" height="${px}" `);

const mark = svg('hypergo.svg');
const app = svg('hypergo-app.svg');
const round = svg('hypergo-app-round.svg');
const fg = svg('adaptive/ic_launcher_foreground.svg');
const bg = svg('adaptive/ic_launcher_background.svg');
const mono = svg('adaptive/ic_launcher_monochrome.svg');
// Full-bleed square (what a launcher shows before masking): the visible 72dp window of the adaptive layers.
const full = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="18 18 72 72">${sized(bg, 108)}${sized(fg, 108)}</svg>`;

const jobs = [];
const add = (src, px, out) => jobs.push({ svg: sized(src, px), w: px, h: px, out });

for (const px of [512, 1024]) {
  add(mark, px, `png/hypergo-${px}.png`);
  add(app, px, `png/hypergo-app-${px}.png`);
  add(round, px, `png/hypergo-app-round-${px}.png`);
}
add(full, 512, 'png/hypergo-playstore-512.png');

const densities = { mdpi: 1, hdpi: 1.5, xhdpi: 2, xxhdpi: 3, xxxhdpi: 4 };
for (const [name, k] of Object.entries(densities)) {
  const dir = `android/res/mipmap-${name}`;
  add(app, 48 * k, `${dir}/ic_launcher.png`);
  add(round, 48 * k, `${dir}/ic_launcher_round.png`);
  add(fg, 108 * k, `${dir}/ic_launcher_foreground.png`);
  add(bg, 108 * k, `${dir}/ic_launcher_background.png`);
  add(mono, 108 * k, `${dir}/ic_launcher_monochrome.png`);
}

// README images (1280-wide artboards, light + dark), exported at 2x for high-density screens.
for (const name of ['banner', 'highlights', 'statusbar', 'architecture', 'showcase']) for (const theme of ['light', 'dark']) {
  const src = inlineShots(svg(`${name}-${theme}.svg`)).replace(/width="(\d+)" height="(\d+)"/, (_, w, h) => `width="${w * 2}" height="${h * 2}"`);
  const [, w, h] = src.match(/width="(\d+)" height="(\d+)"/);
  jobs.push({ svg: src, w: +w, h: +h, out: `../docs/images/${name}-${theme}.webp` });
}

const only = process.argv[2];
if (only) jobs.splice(0, jobs.length, ...jobs.filter((j) => j.out.includes(only)));

const page = `<!doctype html><meta charset="utf-8"><pre id="out"></pre><script>
const jobs = ${JSON.stringify(jobs).replace(/</g, '\\u003c')};
(async () => {
  const res = {};
  for (const j of jobs) {
    const img = new Image();
    img.src = 'data:image/svg+xml;charset=utf-8,' + encodeURIComponent(j.svg);
    await img.decode();
    const c = document.createElement('canvas');
    c.width = j.w;
    c.height = j.h;
    c.getContext('2d').drawImage(img, 0, 0, j.w, j.h);
    const webp = j.out.endsWith('.webp');
    res[j.out] = c.toDataURL(webp ? 'image/webp' : 'image/png', webp ? 0.92 : undefined).split(',')[1];
  }
  document.getElementById('out').textContent = 'PNGDATA' + JSON.stringify(res) + 'PNGEND';
})();
</script>`;

const tmp = mkdtempSync(join(tmpdir(), 'hypergo-'));
try {
  const html = join(tmp, 'render.html');
  writeFileSync(html, page);
  const dom = execFileSync(
    chrome,
    ['--headless', '--disable-gpu', '--virtual-time-budget=20000', '--dump-dom', pathToFileURL(html).href],
    { encoding: 'utf8', maxBuffer: 256 * 1024 * 1024, stdio: ['ignore', 'pipe', 'ignore'] },
  );
  const m = dom.match(/PNGDATA(\{.*\})PNGEND/s);
  if (!m) throw new Error('Chrome did not return rendered data');
  const res = JSON.parse(m[1].replace(/&quot;/g, '"').replace(/&amp;/g, '&'));
  for (const [out, b64] of Object.entries(res)) {
    const file = join(root, out);
    mkdirSync(dirname(file), { recursive: true });
    writeFileSync(file, Buffer.from(b64, 'base64'));
  }
  console.log(`wrote ${Object.keys(res).length} / ${jobs.length} PNG files`);
} finally {
  rmSync(tmp, { recursive: true, force: true });
}
