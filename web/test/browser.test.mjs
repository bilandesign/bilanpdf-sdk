// Runs the browser (ES module) WASM build in headless Chrome/Edge.
//
// Prerequisites:
//   pwsh web/build.ps1 -SkipNode   # generates web/pkg-web
//   npm install                   # puppeteer-core
//
// The test starts a tiny static server for the web/ folder, loads
// test/browser.html and checks the values computed by the WASM module.
import assert from 'node:assert';
import { createServer } from 'node:http';
import { readFile, writeFile, mkdir } from 'node:fs/promises';
import { existsSync } from 'node:fs';
import { extname, join, normalize } from 'node:path';
import { fileURLToPath } from 'node:url';
import { gzipSync } from 'node:zlib';
import puppeteer from 'puppeteer-core';

const root = normalize(fileURLToPath(new URL('..', import.meta.url)));

// tesseract.js fetches <lang>.traineddata.gz; serve the SDK's bundled data.
const ocrLangDir = join(root, 'ocr-lang');
await mkdir(ocrLangDir, { recursive: true });
const engData = await readFile(
  join(root, '..', 'sdk', 'bilanpdf-ocr', 'src', 'main', 'assets', 'tessdata', 'eng.traineddata')
);
await writeFile(join(ocrLangDir, 'eng.traineddata.gz'), gzipSync(engData));

const CONTENT_TYPES = {
  '.html': 'text/html; charset=utf-8',
  '.js': 'text/javascript',
  '.mjs': 'text/javascript',
  '.wasm': 'application/wasm',
  '.json': 'application/json',
  '.gz': 'application/gzip',
};

const server = createServer(async (request, response) => {
  try {
    const url = new URL(request.url, 'http://localhost');
    const path = normalize(join(root, decodeURIComponent(url.pathname)));
    if (!path.startsWith(root)) {
      response.writeHead(403).end();
      return;
    }
    const body = await readFile(path);
    response.writeHead(200, {
      'content-type': CONTENT_TYPES[extname(path)] ?? 'application/octet-stream',
    });
    response.end(body);
  } catch {
    response.writeHead(404).end();
  }
});
await new Promise((resolve) => server.listen(0, '127.0.0.1', resolve));
const port = server.address().port;

function findBrowser() {
  if (process.env.CHROME_PATH) return process.env.CHROME_PATH;
  const candidates = [
    'C:/Program Files/Google/Chrome/Application/chrome.exe',
    'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe',
    '/usr/bin/google-chrome',
    '/usr/bin/chromium',
    '/usr/bin/chromium-browser',
    '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome',
  ];
  return candidates.find(existsSync);
}

const executablePath = findBrowser();
assert.ok(executablePath, 'no Chrome/Edge found; set CHROME_PATH');

// GitHub-hosted Linux runners need a wider sandbox and /dev/shm setup for headless Chrome.
const launchArgs = process.env.CI
  ? ['--no-sandbox', '--disable-setuid-sandbox', '--disable-dev-shm-usage']
  : [];
const browser = await puppeteer.launch({ executablePath, headless: true, args: launchArgs });
try {
  const page = await browser.newPage();
  const errors = [];
  page.on('pageerror', (error) => errors.push(String(error)));

  await page.goto(`http://127.0.0.1:${port}/test/browser.html`, { waitUntil: 'load' });
  await page.waitForFunction(() => window.__results || window.__error, { timeout: 20_000 });
  const results = await page.evaluate(() => window.__results ?? { error: window.__error });

  assert.deepStrictEqual(errors, []);
  assert.strictEqual(results.error, undefined);
  assert.strictEqual(results.normalize, 'ecole nino');
  assert.strictEqual(results.arabic, 'العربيه');
  assert.strictEqual(results.logical, 'العربية');
  assert.strictEqual(results.rtl, true);
  assert.strictEqual(results.joined, 'a b');

  console.log('browser wasm tests passed');

  // End-to-end demo: load a real PDF, render it with pdf.js and search it
  // through the WASM core.
  const samplePdf = fileURLToPath(
    new URL('../../sdk/bilanpdf-viewer/src/androidTest/assets/sample.pdf', import.meta.url)
  );
  const demo = await browser.newPage();
  const demoErrors = [];
  demo.on('pageerror', (error) => demoErrors.push(String(error)));

  await demo.goto(`http://127.0.0.1:${port}/demo/index.html`, { waitUntil: 'load' });
  await demo.waitForFunction(() => window.__demoReady === true, { timeout: 30_000 });
  const fileInput = await demo.$('#file');
  await fileInput.uploadFile(samplePdf);

  try {
    await demo.waitForFunction(
      () => document.querySelectorAll('#pages canvas').length === 3,
      { timeout: 60_000 }
    );
  } catch (error) {
    console.error('demo errors:', demoErrors);
    console.error('demo status:', await demo.$eval('#status', (element) => element.textContent));
    throw error;
  }
  await demo.type('#query', 'Page');
  await demo.click('#search');
  await demo.waitForFunction(
    () => document.querySelectorAll('#hits li').length > 0,
    { timeout: 20_000 }
  );

  const hits = await demo.$$eval('#hits li', (items) => items.length);
  assert.ok(hits >= 1, 'expected search hits in the demo');
  assert.deepStrictEqual(demoErrors, []);

  console.log('web demo end-to-end passed');

  // OCR of the first page through tesseract.js (WASM).
  await demo.click('#ocr');
  try {
    await demo.waitForFunction(
      () => /page/i.test(document.getElementById('ocr-text').textContent || ''),
      { timeout: 180_000 }
    );
  } catch (error) {
    const text = await demo.$eval('#ocr-text', (element) => element.textContent);
    console.error('OCR output was:', text);
    throw error;
  }
  console.log('web OCR passed');

  // IndexedDB library.
  const library = await demo.evaluate(async () => {
    const lib = await import('/src/library.mjs');
    await lib.clearLibrary();
    const first = await lib.addDocument({
      title: 'Alpha Book',
      uri: 'content://a',
      displayName: 'alpha.pdf',
    });
    const second = await lib.addDocument({
      title: 'Beta Book',
      uri: 'content://b',
      displayName: 'beta.pdf',
    });
    await lib.addDocument({ title: 'Alpha Book', uri: 'content://a', displayName: 'alpha.pdf' });

    const all = await lib.listDocuments();
    const found = await lib.searchDocuments('beta');
    await lib.setFavorite(first, true);
    const tag = await lib.addTag(first, 'web');
    const tags = await lib.tags(first);
    await lib.saveProgress(first, { page: 4, zoom: 2, displayMode: 'horizontal' });
    await lib.saveProgress(second, { page: 1, zoom: 1.5, displayMode: 'vertical' });
    const progress = await lib.getProgress(first);
    const progressSecond = await lib.getProgress(second);
    await lib.addBookmark(first, 2, 'chapter');
    const bookmarks = await lib.bookmarks(first);
    await lib.addNote(first, 3, 'remember this');
    const notes = await lib.notes(first);
    const favorite = (await lib.listDocuments()).find((document) => document.id === first);

    await lib.removeDocument(first);
    const remainingTitles = (await lib.listDocuments()).map((document) => document.title);
    const removedProgress = await lib.getProgress(first);
    const removedBookmarks = await lib.bookmarks(first);

    return {
      count: all.length,
      found: found.map((document) => document.title),
      favorite: favorite.favorite,
      tag: tag.name,
      tags: tags.map((entry) => entry.name),
      page: progress.page,
      zoom: progress.zoom,
      secondPage: progressSecond.page,
      secondZoom: progressSecond.zoom,
      bookmarks: bookmarks.length,
      notes: notes.map((note) => note.text),
      remainingTitles,
      removedProgress,
      removedBookmarks: removedBookmarks.length,
    };
  });

  assert.strictEqual(library.count, 2);
  assert.deepStrictEqual(library.found, ['Beta Book']);
  assert.strictEqual(library.favorite, true);
  assert.strictEqual(library.tag, 'web');
  assert.deepStrictEqual(library.tags, ['web']);
  assert.strictEqual(library.page, 4);
  assert.strictEqual(library.zoom, 2);
  assert.strictEqual(library.secondPage, 1);
  assert.strictEqual(library.secondZoom, 1.5);
  assert.strictEqual(library.bookmarks, 1);
  assert.deepStrictEqual(library.notes, ['remember this']);
  assert.deepStrictEqual(library.remainingTitles, ['Beta Book']);
  assert.strictEqual(library.removedProgress, null);
  assert.strictEqual(library.removedBookmarks, 0);
  console.log('web library tests passed');
} finally {
  await browser.close();
  server.close();
}
