/**
 * Minimal on-device library for the Web, backed by IndexedDB.
 *
 * It mirrors the core of the Android `bilanpdf-storage`: documents with their
 * locations, favorites, tags, reading progress, bookmarks and notes. No server
 * is involved. PDF files themselves stay wherever the app opened them.
 */

const DB_NAME = 'bilanpdf';
const DB_VERSION = 2;

function openDatabase() {
  return new Promise((resolve, reject) => {
    const request = indexedDB.open(DB_NAME, DB_VERSION);
    request.onupgradeneeded = () => {
      const db = request.result;
      if (!db.objectStoreNames.contains('documents')) {
        const store = db.createObjectStore('documents', { keyPath: 'id', autoIncrement: true });
        store.createIndex('title', 'title');
      }
      if (!db.objectStoreNames.contains('locations')) {
        const store = db.createObjectStore('locations', { keyPath: 'id', autoIncrement: true });
        store.createIndex('documentId', 'documentId');
        store.createIndex('uri', 'uri', { unique: true });
      }
      if (!db.objectStoreNames.contains('tags')) {
        const store = db.createObjectStore('tags', { keyPath: 'id', autoIncrement: true });
        store.createIndex('name', 'name', { unique: true });
      }
      if (!db.objectStoreNames.contains('documentTags')) {
        db.createObjectStore('documentTags', { keyPath: ['documentId', 'tagId'] });
      }
      if (!db.objectStoreNames.contains('files')) {
        db.createObjectStore('files', { keyPath: 'documentId' });
      }
      if (!db.objectStoreNames.contains('reading')) {
        const store = db.createObjectStore('reading', { keyPath: 'id' });
        store.createIndex('documentId', 'documentId');
        store.createIndex('kind', 'kind');
      }
    };
    request.onsuccess = () => resolve(request.result);
    request.onerror = () => reject(request.error);
  });
}

async function withStore(storeName, mode, operation) {
  const db = await openDatabase();
  return new Promise((resolve, reject) => {
    const transaction = db.transaction(storeName, mode);
    const store = transaction.objectStore(storeName);
    let request;
    try {
      request = operation(store);
    } catch (error) {
      reject(error);
      return;
    }
    transaction.oncomplete = () => {
      db.close();
      resolve(request?.result);
    };
    transaction.onerror = () => {
      db.close();
      reject(transaction.error);
    };
    transaction.onabort = () => {
      db.close();
      reject(transaction.error);
    };
  });
}

/** Adds a document location and returns the document id. */
export async function addDocument({ title, uri, displayName = title, sizeBytes = 0 }) {
  const existing = await withStore('locations', 'readonly', (store) =>
    store.index('uri').get(uri)
  );
  if (existing) return existing.documentId;

  const documentId = await withStore('documents', 'readwrite', (store) =>
    store.add({ title, favorite: false, createdAt: Date.now() })
  );
  await withStore('locations', 'readwrite', (store) =>
    store.add({ documentId, uri, displayName, sizeBytes, addedAt: Date.now() })
  );
  return documentId;
}

/** All documents with their locations, newest first. */
export async function listDocuments() {
  const documents = await withStore('documents', 'readonly', (store) => store.getAll());
  const locations = await withStore('locations', 'readonly', (store) => store.getAll());
  return documents
    .sort((a, b) => b.createdAt - a.createdAt)
    .map((document) => ({
      ...document,
      locations: locations.filter((location) => location.documentId === document.id),
    }));
}

/** Case-insensitive search by document title or file name. */
export async function searchDocuments(query) {
  const needle = String(query ?? '').trim().toLowerCase();
  if (!needle) return [];
  const documents = await listDocuments();
  return documents.filter(
    (document) =>
      document.title.toLowerCase().includes(needle) ||
      document.locations.some((location) =>
        location.displayName.toLowerCase().includes(needle)
      )
  );
}

export async function setFavorite(documentId, favorite) {
  const document = await withStore('documents', 'readonly', (store) => store.get(documentId));
  if (!document) return;
  await withStore('documents', 'readwrite', (store) => store.put({ ...document, favorite }));
}

/** Adds a tag (shared by name) and links it to the document. */
export async function addTag(documentId, name) {
  const clean = String(name).trim();
  if (!clean) throw new Error('tag name is required');

  let tag = await withStore('tags', 'readonly', (store) => store.index('name').get(clean));
  if (!tag) {
    const tagId = await withStore('tags', 'readwrite', (store) =>
      store.add({ name: clean, createdAt: Date.now() })
    );
    tag = { id: tagId, name: clean };
  }
  await withStore('documentTags', 'readwrite', (store) =>
    store.put({ documentId, tagId: tag.id })
  );
  return tag;
}

export async function tags(documentId) {
  const links = await withStore('documentTags', 'readonly', (store) => store.getAll());
  const all = await withStore('tags', 'readonly', (store) => store.getAll());
  const ids = links.filter((link) => link.documentId === documentId).map((link) => link.tagId);
  return all.filter((tag) => ids.includes(tag.id));
}

export async function saveProgress(documentId, { page, zoom = 1, displayMode = 'vertical' }) {
  await withStore('reading', 'readwrite', (store) =>
    store.put({
      id: `${documentId}:progress`,
      documentId,
      kind: 'progress',
      page,
      zoom,
      displayMode,
      updatedAt: Date.now(),
    })
  );
}

export async function getProgress(documentId) {
  const entry = await withStore('reading', 'readonly', (store) =>
    store.get(`${documentId}:progress`)
  );
  return entry ?? null;
}

async function addReadingEntry(documentId, entry) {
  const id = `${documentId}:${entry.kind}:${Date.now()}:${Math.random()}`;
  await withStore('reading', 'readwrite', (store) => store.put({ documentId, id, ...entry }));
  return id;
}

export async function addBookmark(documentId, page, label = null) {
  return addReadingEntry(documentId, { kind: 'bookmark', page, label });
}

export async function bookmarks(documentId) {
  const entries = await withStore('reading', 'readonly', (store) => store.getAll());
  return entries.filter((entry) => entry.documentId === documentId && entry.kind === 'bookmark');
}

export async function addNote(documentId, page, text) {
  return addReadingEntry(documentId, { kind: 'note', page, text });
}

export async function notes(documentId) {
  const entries = await withStore('reading', 'readonly', (store) => store.getAll());
  return entries.filter((entry) => entry.documentId === documentId && entry.kind === 'note');
}

/** Deletes every stored library record (used by tests and "clear data"). */
export async function clearLibrary() {
  for (const name of ['documents', 'locations', 'tags', 'documentTags', 'reading', 'files']) {
    await withStore(name, 'readwrite', (store) => store.clear());
  }
}

/** Stores the PDF bytes so the document can be reopened offline. */
export async function saveFile(documentId, data, name) {
  await withStore('files', 'readwrite', (store) =>
    store.put({ documentId, data, name, savedAt: Date.now() })
  );
}

/** Returns `{documentId, data, name}` or undefined. */
export async function loadFile(documentId) {
  return withStore('files', 'readonly', (store) => store.get(documentId));
}

/** Deletes a document with its locations, tags links, reading data and file. */
export async function removeDocument(documentId) {
  const readingEntries = await withStore('reading', 'readonly', (store) =>
    store.index('documentId').getAll(documentId)
  );
  for (const entry of readingEntries) {
    await withStore('reading', 'readwrite', (store) => store.delete(entry.id));
  }
  await withStore('files', 'readwrite', (store) => store.delete(documentId));
  const tagLinks = await withStore('documentTags', 'readonly', (store) => store.getAll());
  for (const link of tagLinks.filter((entry) => entry.documentId === documentId)) {
    await withStore('documentTags', 'readwrite', (store) =>
      store.delete([link.documentId, link.tagId])
    );
  }
  const locations = await withStore('locations', 'readonly', (store) =>
    store.index('documentId').getAll(documentId)
  );
  for (const location of locations) {
    await withStore('locations', 'readwrite', (store) => store.delete(location.id));
  }
  await withStore('documents', 'readwrite', (store) => store.delete(documentId));
}
