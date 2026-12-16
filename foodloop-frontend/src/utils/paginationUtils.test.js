import assert from 'node:assert/strict';
import test from 'node:test';
import { getPaginationMeta, resolveRecoveryPage } from './paginationUtils.js';

test('getPaginationMeta keeps Previous available whenever currentPage > 0 even if totalPages <= 1', () => {
  const stranded = getPaginationMeta({
    content: [],
    page: 1,
    totalPages: 1,
    totalElements: 10,
    first: false,
    last: true,
  });

  assert.equal(stranded.currentPage, 1);
  assert.equal(stranded.shouldShowPagination, true);
  assert.equal(stranded.hasPrevious, true);
  assert.equal(stranded.hasNext, false);
  assert.equal(stranded.displayTotalPages, 1);

  const emptyZero = getPaginationMeta({
    content: [],
    page: 2,
    totalPages: 0,
    totalElements: 0,
    first: false,
    last: true,
  });

  assert.equal(emptyZero.shouldShowPagination, true);
  assert.equal(emptyZero.hasPrevious, true);
  assert.equal(emptyZero.hasNext, false);
  assert.equal(emptyZero.displayTotalPages, 1);
});

test('getPaginationMeta hides pagination on single-page page 0 and clamps negative fallback pages', () => {
  const singlePage = getPaginationMeta({
    content: [{ id: '1' }],
    page: 0,
    totalPages: 1,
    totalElements: 1,
    first: true,
    last: true,
  });

  assert.equal(singlePage.shouldShowPagination, false);
  assert.equal(singlePage.hasPrevious, false);
  assert.equal(singlePage.hasNext, false);

  const negativeFallback = getPaginationMeta(null, -3);
  assert.equal(negativeFallback.currentPage, 0);
  assert.equal(negativeFallback.hasPrevious, false);
  assert.equal(negativeFallback.hasNext, false);
});

test('resolveRecoveryPage automatically returns to last valid page or page 0 when current page empties', () => {
  assert.equal(
    resolveRecoveryPage({
      content: [],
      page: 1,
      totalPages: 1,
    }),
    0,
  );

  assert.equal(
    resolveRecoveryPage({
      content: [],
      page: 3,
      totalPages: 2,
    }),
    1,
  );

  assert.equal(
    resolveRecoveryPage({
      content: [],
      page: 2,
      totalPages: 0,
    }),
    0,
  );

  assert.equal(
    resolveRecoveryPage({
      content: [{ id: '1' }],
      page: 1,
      totalPages: 2,
    }),
    null,
  );

  assert.equal(
    resolveRecoveryPage({
      content: [],
      page: 0,
      totalPages: 0,
    }),
    null,
  );
});
