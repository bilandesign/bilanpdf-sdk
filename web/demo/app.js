// BilanPDF Web demo: pdf.js renders, the BilanPDF WASM core normalizes text
// for search and OCR, and an IndexedDB library keeps documents locally.
//
// Serve the repository over HTTP (module imports and the .wasm fetch do not
// work from file://), for example: python -m http.server 8000
// Then open http://localhost:8000/web/demo/
import init, { normalize_js } from '../pkg-web/bilanpdf_text.js';
import * as library from '../src/library.mjs';
import { recognize } from '../src/ocr.mjs';
import { findPages } from '../src/search.mjs';

pdfjsLib.GlobalWorkerOptions.workerSrc =
  '../node_modules/pdfjs-dist/build/pdf.worker.min.js';

const byId = (id) => document.getElementById(id);
const fileInput = byId('file');
const saveButton = byId('save');
const queryInput = byId('query');
const searchButton = byId('search');
const ocrButton = byId('ocr');
const prevButton = byId('prev');
const nextButton = byId('next');
const pageLabel = byId('page-label');
const zoomInButton = byId('zoom-in');
const zoomOutButton = byId('zoom-out');
const fitWidthButton = byId('fit-width');
const nightButton = byId('night');
const status = byId('status');
const pagesElement = byId('pages');
const hitsList = byId('hits');
const ocrText = byId('ocr-text');
const libraryList = byId('library');

let pdfDocument = null;
let pageTexts = [];
let canvases = [];
let scale = 1.2;
let currentDocumentId = null;

await init();

async function openData(data, documentId = null) {
  pdfDocument = await pdfjsLib.getDocument({ data }).promise;
  currentDocumentId = documentId;
  hitsList.replaceChildren();
  ocrText.textContent = '';
  await renderPages();
  status.textContent = `${pdfDocument.numPages} صفحة جاهزة.`;
}

async function renderPages() {
  if (!pdfDocument) return;

  pagesElement.replaceChildren();
  canvases = [];
  pageTexts = [];

  for (let number = 1; number <= pdfDocument.numPages; number++) {
    const page = await pdfDocument.getPage(number);
    const content = await page.getTextContent();
    pageTexts.push(content.items.map((item) => item.str).join(' '));

    const viewport = page.getViewport({ scale });
    const canvas = document.createElement('canvas');
    canvas.width = viewport.width;
    canvas.height = viewport.height;
    canvas.dataset.page = String(number - 1);
    pagesElement.appendChild(canvas);
    canvases.push(canvas);
    await page.render({ canvasContext: canvas.getContext('2d'), viewport }).promise;
  }
  updatePageLabel(0);
}

function currentPageIndex() {
  const top = pagesElement.getBoundingClientRect().top;
  let index = 0;
  canvases.forEach((canvas, position) => {
    if (canvas.getBoundingClientRect().top - top <= 120) index = position;
  });
  return index;
}

function updatePageLabel(index) {
  pageLabel.textContent = pdfDocument ? `${index + 1} / ${pdfDocument.numPages}` : '-';
}

function goToPage(index) {
  const target = Math.max(0, Math.min(index, canvases.length - 1));
  canvases[target]?.scrollIntoView({ block: 'start' });
  updatePageLabel(target);
}

fileInput.addEventListener('change', async () => {
  const file = fileInput.files?.[0];
  if (!file) return;
  currentDocumentId = null;
  await openData(await file.arrayBuffer());
});

prevButton.addEventListener('click', () => goToPage(currentPageIndex() - 1));
nextButton.addEventListener('click', () => goToPage(currentPageIndex() + 1));
window.addEventListener('scroll', () => updatePageLabel(currentPageIndex()), {
  passive: true,
});

zoomInButton.addEventListener('click', async () => {
  scale = Math.min(4, scale + 0.3);
  await renderPages();
});
zoomOutButton.addEventListener('click', async () => {
  scale = Math.max(0.4, scale - 0.3);
  await renderPages();
});
fitWidthButton.addEventListener('click', async () => {
  if (!pdfDocument) return;
  const page = await pdfDocument.getPage(1);
  const width = page.getViewport({ scale: 1 }).width;
  scale = Math.max(0.4, (pagesElement.clientWidth - 8) / width);
  await renderPages();
});
nightButton.addEventListener('click', () => pagesElement.classList.toggle('night'));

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
    item.addEventListener('click', () => goToPage(hit.page));
    hitsList.appendChild(item);
  }
});

ocrButton.addEventListener('click', async () => {
  if (canvases.length === 0) return;
  ocrButton.disabled = true;
  ocrText.textContent = 'جارٍ التعرف الضوئي…';
  try {
    ocrText.textContent = await recognize(canvases[0]);
  } catch (error) {
    ocrText.textContent = String(error);
  } finally {
    ocrButton.disabled = false;
  }
});

async function refreshLibrary() {
  const documents = await library.listDocuments();
  libraryList.replaceChildren(
    ...documents.map((document) => {
      const item = document.createElement('li');
      item.textContent = document.title;
      item.addEventListener('click', async () => {
        const saved = await library.loadFile(document.id);
        if (!saved) return;
        await openData(saved.data, document.id);
      });
      return item;
    })
  );
}

saveButton.addEventListener('click', async () => {
  if (!pdfDocument) return;
  const data = await pdfDocument.getData();
  const name = fileInput.files?.[0]?.name ?? `document-${Date.now()}.pdf`;
  const title = name.replace(/\.pdf$/i, '');
  const documentId =
    currentDocumentId ??
    (await library.addDocument({
      title,
      uri: `local:${name}`,
      displayName: name,
      sizeBytes: data.length,
    }));
  await library.saveFile(documentId, data, name);
  currentDocumentId = documentId;
  await refreshLibrary();
  status.textContent = 'حُفظ في المكتبة.';
});

await refreshLibrary();

// Automation hook: listeners and the library are ready.
window.__demoReady = true;
