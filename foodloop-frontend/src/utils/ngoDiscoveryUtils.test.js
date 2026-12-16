import assert from 'node:assert/strict';
import test from 'node:test';
import {
  FOOD_CATEGORIES,
  NGO_DISCOVERY_SORT_FIELDS,
  ORGANISATION_VERIFICATION_STATUSES,
  SORT_DIRECTIONS,
} from '../constants/apiConfig.js';
import {
  buildDiscoveryQueryParams,
  createDefaultDiscoveryFilters,
  FOOD_SAFETY_ATTESTATION_NOTE,
  shouldFetchNgoDiscovery,
  validateDiscoveryFilters,
} from './ngoDiscoveryUtils.js';

test('shouldFetchNgoDiscovery allows only VERIFIED NGO organisations', () => {
  assert.equal(shouldFetchNgoDiscovery(ORGANISATION_VERIFICATION_STATUSES.VERIFIED), true);

  for (const blocked of [
    ORGANISATION_VERIFICATION_STATUSES.PENDING,
    ORGANISATION_VERIFICATION_STATUSES.REJECTED,
    ORGANISATION_VERIFICATION_STATUSES.SUSPENDED,
    null,
    undefined,
    '',
  ]) {
    assert.equal(shouldFetchNgoDiscovery(blocked), false);
  }
});

test('buildDiscoveryQueryParams serializes availableBefore using local wall-clock time without UTC Z', () => {
  const filters = {
    ...createDefaultDiscoveryFilters(),
    category: FOOD_CATEGORIES[1],
    keyword: '  sourdough bread  ',
    minQuantity: '12.50',
    availableBefore: '2026-12-09T18:30',
    sortBy: NGO_DISCOVERY_SORT_FIELDS.QUANTITY,
    sortDirection: SORT_DIRECTIONS.DESC,
  };

  assert.deepEqual(validateDiscoveryFilters(filters), {});

  const params = buildDiscoveryQueryParams(filters, { page: 2, size: 10 });
  assert.deepEqual(params, {
    page: 2,
    size: 10,
    sortBy: 'quantity',
    sortDirection: 'DESC',
    category: 'BAKERY',
    keyword: 'sourdough bread',
    minQuantity: 12.5,
    availableBefore: '2026-12-09T18:30:00',
  });
  assert.equal(params.availableBefore.endsWith('Z'), false);
});

test('buildDiscoveryQueryParams omits empty optional filters and preserves defaults', () => {
  const params = buildDiscoveryQueryParams(createDefaultDiscoveryFilters(), { page: 0, size: 10 });
  assert.deepEqual(params, {
    page: 0,
    size: 10,
    sortBy: 'availableUntil',
    sortDirection: 'ASC',
  });
  assert.equal('category' in params, false);
  assert.equal('keyword' in params, false);
  assert.equal('minQuantity' in params, false);
  assert.equal('availableBefore' in params, false);
});

test('validateDiscoveryFilters rejects oversized keywords, negative quantity, invalid dates, and disallowed sort', () => {
  const errors = validateDiscoveryFilters({
    category: 'INVALID_CAT',
    keyword: 'k'.repeat(201),
    minQuantity: '-1',
    availableBefore: '2026-12-09T14:00:00Z',
    sortBy: 'providerOrganisation',
    sortDirection: 'SIDEWAYS',
  });

  assert.ok(errors.category);
  assert.ok(errors.keyword);
  assert.ok(errors.minQuantity);
  assert.ok(errors.availableBefore);
  assert.ok(errors.sortBy);
  assert.ok(errors.sortDirection);

  assert.match(FOOD_SAFETY_ATTESTATION_NOTE, /does not inspect or certify/i);
});
