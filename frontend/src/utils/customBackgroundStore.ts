export type CustomBgKind = 'image' | 'video';

export interface StoredCustomBackground {
  blob: Blob;
  name: string;
  mimeType: string;
  kind: CustomBgKind;
  size: number;
  updatedAt: number;
}

export const MAX_CUSTOM_BG_BYTES = 50 * 1024 * 1024; // 50 MB

const DB_NAME = 'throttle-media-db';
const DB_VERSION = 1;
const STORE_NAME = 'backgrounds';
const ACTIVE_KEY = 'active';

function openMediaDb(): Promise<IDBDatabase> {
  return new Promise((resolve, reject) => {
    if (typeof indexedDB === 'undefined') {
      reject(new Error('IndexedDB is unavailable in this browser.'));
      return;
    }
    const req = indexedDB.open(DB_NAME, DB_VERSION);
    req.onupgradeneeded = () => {
      const db = req.result;
      if (!db.objectStoreNames.contains(STORE_NAME)) {
        db.createObjectStore(STORE_NAME);
      }
    };
    req.onsuccess = () => resolve(req.result);
    req.onerror = () => reject(req.error || new Error('Failed to open media storage.'));
  });
}

export function classifyCustomBgFile(file: File): CustomBgKind | null {
  const mime = (file.type || '').toLowerCase();
  if (mime.startsWith('image/')) return 'image';
  if (mime.startsWith('video/')) return 'video';

  const lowerName = file.name.toLowerCase();
  if (/\.(png|jpe?g|webp|gif|avif|bmp|svg)$/.test(lowerName)) return 'image';
  if (/\.(mp4|webm|mov|m4v)$/.test(lowerName)) return 'video';
  return null;
}

export async function saveCustomBackground(file: File): Promise<StoredCustomBackground> {
  const kind = classifyCustomBgFile(file);
  if (!kind) {
    throw new Error('Unsupported file type. Upload an image (PNG, JPG, WebP, GIF) or video (MP4, WebM).');
  }
  if (file.size > MAX_CUSTOM_BG_BYTES) {
    throw new Error('File exceeds the 50 MB browser storage limit.');
  }

  const record: StoredCustomBackground = {
    blob: file,
    name: file.name,
    mimeType: file.type || (kind === 'video' ? 'video/mp4' : 'image/png'),
    kind,
    size: file.size,
    updatedAt: Date.now(),
  };

  const db = await openMediaDb();
  return new Promise((resolve, reject) => {
    const tx = db.transaction(STORE_NAME, 'readwrite');
    tx.objectStore(STORE_NAME).put(record, ACTIVE_KEY);
    tx.oncomplete = () => {
      db.close();
      resolve(record);
    };
    tx.onerror = () => {
      db.close();
      reject(tx.error || new Error('Failed to save custom background.'));
    };
  });
}

export async function loadCustomBackground(): Promise<StoredCustomBackground | null> {
  const db = await openMediaDb();
  return new Promise((resolve, reject) => {
    const tx = db.transaction(STORE_NAME, 'readonly');
    const req = tx.objectStore(STORE_NAME).get(ACTIVE_KEY);
    req.onsuccess = () => {
      db.close();
      resolve((req.result as StoredCustomBackground | undefined) ?? null);
    };
    req.onerror = () => {
      db.close();
      reject(req.error || new Error('Failed to load custom background.'));
    };
  });
}

export async function clearCustomBackground(): Promise<void> {
  const db = await openMediaDb();
  return new Promise((resolve, reject) => {
    const tx = db.transaction(STORE_NAME, 'readwrite');
    tx.objectStore(STORE_NAME).delete(ACTIVE_KEY);
    tx.oncomplete = () => {
      db.close();
      resolve();
    };
    tx.onerror = () => {
      db.close();
      reject(tx.error || new Error('Failed to clear custom background.'));
    };
  });
}
