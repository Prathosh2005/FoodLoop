import assert from 'node:assert/strict';
import test from 'node:test';
import { ORGANISATION_TYPES } from '../constants/apiConfig.js';
import {
  ANALYTICS_QUANTITY_SEMANTICS_NOTE,
  buildCategoryChartData,
  buildTrendChartData,
  createDefaultTrendRange,
  getAnalyticsCopy,
  validateTrendDateRange,
} from './analyticsUtils.js';

test('validateTrendDateRange enforces ISO dates, chronological order, and 365-day maximum window', () => {
  assert.equal(validateTrendDateRange({ from: '2026-11-01', to: '2026-11-30' }).valid, true);
  assert.equal(validateTrendDateRange({ from: '', to: '' }).valid, true);

  // 365 days inclusive allowed (2026 is non-leap year)
  assert.equal(validateTrendDateRange({ from: '2026-01-01', to: '2026-12-31' }).valid, true);

  // 366 days exceeds 365-day limit
  const tooLong = validateTrendDateRange({ from: '2025-12-31', to: '2026-12-31' });
  assert.equal(tooLong.valid, false);
  assert.match(tooLong.fieldErrors.to, /365 days/);

  const inverted = validateTrendDateRange({ from: '2026-12-12', to: '2026-12-11' });
  assert.equal(inverted.valid, false);
  assert.ok(inverted.fieldErrors.from);

  const badCalendar = validateTrendDateRange({ from: '2026-02-30', to: '2026-03-05' });
  assert.equal(badCalendar.valid, false);
  assert.ok(badCalendar.fieldErrors.from);

  const preset7 = createDefaultTrendRange(7, new Date(2026, 11, 11));
  assert.deepEqual(preset7, { from: '2026-12-05', to: '2026-12-11' });
});

test('buildCategoryChartData and buildTrendChartData never sum across incompatible units', () => {
  const mixedCategories = [
    { foodCategory: 'BAKERY', quantityUnit: 'KG', verifiedCollectionCount: 2, recordedCollectedQuantity: 10 },
    { foodCategory: 'COOKED_MEALS', quantityUnit: 'PORTION', verifiedCollectionCount: 4, recordedCollectedQuantity: 50 },
  ];

  const defaultCatChart = buildCategoryChartData(mixedCategories);
  assert.deepEqual(defaultCatChart.units, ['KG', 'PORTION']);
  assert.equal(defaultCatChart.activeUnit, 'KG');
  assert.equal(defaultCatChart.data.length, 1);
  assert.equal(defaultCatChart.data[0].recordedCollectedQuantity, 10);

  const portionCatChart = buildCategoryChartData(mixedCategories, 'PORTION');
  assert.equal(portionCatChart.activeUnit, 'PORTION');
  assert.equal(portionCatChart.data.length, 1);
  assert.equal(portionCatChart.data[0].recordedCollectedQuantity, 50);

  const mixedTrends = [
    { date: '2026-12-11', quantityUnit: 'KG', verifiedCollectionCount: 1, recordedCollectedQuantity: 4 },
    { date: '2026-12-09', quantityUnit: 'KG', verifiedCollectionCount: 2, recordedCollectedQuantity: 8 },
    { date: '2026-12-10', quantityUnit: 'PORTION', verifiedCollectionCount: 3, recordedCollectedQuantity: 30 },
  ];

  const kgTrends = buildTrendChartData(mixedTrends, 'KG');
  assert.equal(kgTrends.data.length, 2);
  assert.equal(kgTrends.data[0].date, '2026-12-09');
  assert.equal(kgTrends.data[1].date, '2026-12-11');

  assert.match(ANALYTICS_QUANTITY_SEMANTICS_NOTE, /not independently weighed/i);
  assert.equal(getAnalyticsCopy(ORGANISATION_TYPES.NGO).partnerTitle, 'Partner Providers');
  assert.equal(getAnalyticsCopy(ORGANISATION_TYPES.PROVIDER).partnerTitle, 'Partner NGOs');
});
