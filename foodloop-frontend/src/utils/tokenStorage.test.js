import assert from 'node:assert/strict';
import test from 'node:test';
import { TOKEN_STORAGE_KEY } from '../constants/apiConfig.js';
import { getToken, removeToken, setToken } from './tokenStorage.js';

function createMemoryStorage() {
  const store = new Map();
  return {
    getItem(key) {
      return store.has(key) ? store.get(key) : null;
    },
    setItem(key, val) {
      store.set(key, String(val));
    },
    removeItem(key) {
      store.delete(key);
    },
    snapshot() {
      return Object.fromEntries(store.entries());
    },
  };
}

test('tokenStorage stores, retrieves, trims, and removes only the JWT access token', () => {
  const storage = createMemoryStorage();
  assert.equal(getToken(storage), null);

  assert.equal(setToken('  jwt.header.payload  ', storage), true);
  assert.equal(getToken(storage), 'jwt.header.payload');
  assert.deepEqual(Object.keys(storage.snapshot()), [TOKEN_STORAGE_KEY]);

  removeToken(storage);
  assert.equal(getToken(storage), null);
});

test('tokenStorage safely clears malformed or invalid token values', () => {
  const storage = createMemoryStorage();

  for (const invalid of ['', '   ', 'null', 'undefined', '{"user":"bad"}', 'has space']) {
    storage.setItem(TOKEN_STORAGE_KEY, invalid);
    assert.equal(getToken(storage), null);
    assert.equal(storage.getItem(TOKEN_STORAGE_KEY), null);
  }

  assert.equal(setToken(null, storage), false);
  assert.equal(setToken('   ', storage), false);
  assert.equal(getToken(null), null);
});
