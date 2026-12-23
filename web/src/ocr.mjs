/**
 * OCR for the web using tesseract.js (WASM), the same Tesseract engine as on
 * Android.
 *
 * Language data is not bundled: serve `<lang>.traineddata.gz` (see
 * web/prepare-ocr.ps1) from [langPath], and the tesseract core from [corePath].
 *
 * @param {HTMLCanvasElement|HTMLImageElement|Blob|string} image
 * @param {{lang?: string, langPath?: string, corePath?: string}} [options]
 * @returns {Promise<string>} recognized text
 */
export async function recognize(image, options = {}) {
  const {
    lang = 'eng',
    langPath = '/ocr-lang',
    corePath = '/node_modules/tesseract.js-core',
  } = options;

  // Loaded on demand so apps that do not use OCR never download it.
  const tesseract = (
    await import('../node_modules/tesseract.js/dist/tesseract.esm.min.js')
  ).default;

  const worker = await tesseract.createWorker(lang, 1, {
    langPath,
    corePath,
    gzip: true,
  });
  try {
    const { data } = await worker.recognize(image);
    return (data.text || '').trim();
  } finally {
    await worker.terminate();
  }
}
