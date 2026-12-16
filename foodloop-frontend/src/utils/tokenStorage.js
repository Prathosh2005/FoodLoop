import { TOKEN_STORAGE_KEY } from '../constants/apiConfig.js';

function resolveStorage(explicitStorage) {
  if (explicitStorage !== undefined) {
    return explicitStorage;
  }
  try {
    if (typeof window !== 'undefined' && window.localStorage) {
      return window.localStorage;
    }
  } catch {
    return null;
  }
  return null;
}

function isValidTokenString(value) {
  if (typeof value !== 'string') {
    return false;
  }
  const trimmed = value.trim();
  if (!trimmed || trimmed === 'null' || trimmed === 'undefined') {
    return false;
  }
  if (trimmed.startsWith('{') || trimmed.startsWith('[')) {
    return false;
  }
  return !/\s/.test(trimmed);
}

/**
 * Retrieves the stored JWT access token or {@code null} when absent or malformed.
 */
export function getToken(explicitStorage) {
  const storage = resolveStorage(explicitStorage);
  if (!storage) {
    return null;
  }
  try {
    const raw = storage.getItem(TOKEN_STORAGE_KEY);
    if (!isValidTokenString(raw)) {
      if (raw !== null && raw !== undefined) {
        storage.removeItem(TOKEN_STORAGE_KEY);
      }
      return null;
    }
    return raw.trim();
  } catch {
    return null;
  }
}

/**
 * Persists only the raw JWT access token string in localStorage.
 */
export function setToken(token, explicitStorage) {
  const storage = resolveStorage(explicitStorage);
  if (!isValidTokenString(token)) {
    removeToken(storage);
    return false;
  }
  if (!storage) {
    return false;
  }
  try {
    storage.setItem(TOKEN_STORAGE_KEY, token.trim());
    return true;
  } catch {
    return false;
  }
}

/**
 * Clears the persisted JWT access token.
 */
export function removeToken(explicitStorage) {
  const storage = resolveStorage(explicitStorage);
  if (!storage) {
    return;
  }
  try {
    storage.removeItem(TOKEN_STORAGE_KEY);
  } catch {
    // Ignore storage access errors in restricted environments
  }
}
