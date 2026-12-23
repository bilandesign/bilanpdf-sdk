// Minimal browser demo: pdf.js renders, the BilanPDF WASM core normalizes
// Arabic/Latin text for the search.
//
// Serve the repository over HTTP (module imports and fetch of the .wasm do
// not work from file://), for example: python -m http.server 8000
// Then open http://localhost:8000/web/demo/
import init, { normalize_js } from '../pkg-web/bilanpdf_text.js';
import { findPages } from '../src/search.mjs';

pdfjsLib.GlobalWorkerOptions.workerSrc =
  '../node_modules/pdfjs-dist/build/pdf.worker.min.js';

const fileInput = document.getElementById('file');
const queryInput = document.getElementById('query');
const searchButton = document.getElementById('search');
const status = document.getElementById('status');
const pages = document.getElementById('pages');
const hitsList = document.getElementById('hits');

/** @type {string[]} */
let pageTexts = [];
/** @type {HTMLCanvasElement[]} */
let canvases = [];

await init();

fileInput.addEventListener('change', async () => {
  const file = fileInput.files?.[0];
  if (!file) return;

  status.textContent = 'جارٍ الفتح…';
  const data = await file.arrayBuffer();
  const pdf = await pdfjsLib.getDocument({ data }).promise;

  pageTexts = [];
  canvases = [];
  pages.replaceChildren();
  hitsList.replaceChildren();

  for (let number = 1; number <= pdf.numPages; number++) {
    const page = await pdf.getPage(number);
    const content = await page.getTextContent();
    pageTexts.push(content.items.map((item) => item.str).join(' '));

    const viewport = page.getViewport({ scale: 1.2 });
    const canvas = document.createElement('canvas');
    canvas.width = viewport.width;
    canvas.height = viewport.height;
    canvas.dataset.page = String(number - 1);
    pages.appendChild(canvas);
    canvases.push(canvas);
    await page.render({ canvasContext: canvas.getContext('2d'), viewport }).promise;
  }

  status.textContent = `${pdf.numPages} صفحة جاهزة.`;
});

searchButton.addEventListener('click', () => {
  const hits = findPages(normalize_js, pageTexts, queryInput.value);
  hitsList.replaceChildren();
  canvases.forEach((canvas) => canvas.classList.remove('match'));

  if (hits.length === 0) {
    status.textContent = 'لا نتائج.';
    return;
  }

  status.textContent = `${hits.length} صفحة مطابقة.`;
  for (const hit of hits) {
    canvases[hit.page].classList.add('match');

    const item = document.createElement('li');
    item.textContent = `صفحة ${hit.page + 1}: ${hit.snippet}`;
    item.addEventListener('click', () => {
      canvases[hit.page].scrollIntoView({ behavior: 'smooth', block: 'start' });
    });
    hitsList.appendChild(item);
  }
});

const ocrButton = document.getElementById('ocr');
const ocrText = document.getElementById('ocr-text');

// OCR of the first rendered page with tesseract.js (WASM).
// Language data is served from web/ocr-lang (see web/prepare-ocr.ps1).
ocrButton.addEventListener('click', async () => {
  if (canvases.length === 0) return;

  ocrButton.disabled = true;
  ocrText.textContent = 'جارٍ التعرف الضوئي…';
  let worker;
  try {
    // Loaded on demand so the demo works without tesseract.js installed.
    const { createWorker } = await import(
      '../node_modules/tesseract.js/dist/tesseract.esm.min.js'
    );
    worker = await createWorker('eng', 1, {
      langPath: '/ocr-lang',
      corePath: '/node_modules/tesseract.js-core',
      gzip: true,
    });
    const { data } = await worker.recognize(canvases[0]);
    ocrText.textContent = (data.text || '').trim();
  } catch (error) {
    ocrText.textContent = String(error);
  } finally {
    if (worker) await worker.terminate();
    ocrButton.disabled = false;
  }
});
