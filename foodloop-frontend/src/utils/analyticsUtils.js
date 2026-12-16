import {
  ANALYTICS_DEFAULT_TREND_DAYS,
  ANALYTICS_MAX_TREND_RANGE_DAYS,
  ORGANISATION_TYPES,
} from '../constants/apiConfig.js';
import { getFoodCategoryLabel, getQuantityUnitLabel } from './donationUtils.js';

const ISO_DATE_REGEX = /^\d{4}-\d{2}-\d{2}$/;

export const ANALYTICS_QUANTITY_SEMANTICS_NOTE =
  'Quantities represent recorded approved request amounts from QR-verified completed pickups, not independently weighed physical measurements.';

export const ANALYTICS_PRESET_RANGES = Object.freeze([
  { label: 'Last 7 Days', days: 7 },
  { label: 'Last 30 Days', days: 30 },
  { label: 'Last 90 Days', days: 90 },
]);

export function parseIsoDate(dateStr) {
  if (!dateStr || typeof dateStr !== 'string') {
    return null;
  }
  const trimmed = dateStr.trim();
  if (!ISO_DATE_REGEX.test(trimmed)) {
    return null;
  }
  const [y, m, d] = trimmed.split('-').map(Number);
  const parsed = new Date(Date.UTC(y, m - 1, d));
  if (
    parsed.getUTCFullYear() !== y ||
    parsed.getUTCMonth() !== m - 1 ||
    parsed.getUTCDate() !== d
  ) {
    return null;
  }
  return parsed;
}

export function formatLocalIsoDate(date = new Date()) {
  const year = date.getFullYear();
  const month = String(date.getMonth() + 1).padStart(2, '0');
  const day = String(date.getDate()).padStart(2, '0');
  return `${year}-${month}-${day}`;
}

export function createDefaultTrendRange(
  days = ANALYTICS_DEFAULT_TREND_DAYS,
  todayDate = new Date(),
) {
  const safeDays = Math.max(1, Math.min(ANALYTICS_MAX_TREND_RANGE_DAYS, Number(days) || ANALYTICS_DEFAULT_TREND_DAYS));
  const end = new Date(todayDate.getFullYear(), todayDate.getMonth(), todayDate.getDate());
  const start = new Date(end);
  start.setDate(end.getDate() - (safeDays - 1));
  return {
    from: formatLocalIsoDate(start),
    to: formatLocalIsoDate(end),
  };
}

/**
 * Mirrors backend ImpactAnalyticsService.getMyTrends validation:
 * ISO YYYY-MM-DD, from <= to, and inclusive window <= 365 days.
 */
export function validateTrendDateRange({ from, to } = {}) {
  const fieldErrors = {};
  const normalizedFrom = from ? String(from).trim() : '';
  const normalizedTo = to ? String(to).trim() : '';

  const parsedFrom = normalizedFrom ? parseIsoDate(normalizedFrom) : null;
  const parsedTo = normalizedTo ? parseIsoDate(normalizedTo) : null;

  if (normalizedFrom && !parsedFrom) {
    fieldErrors.from = 'Start date must use YYYY-MM-DD format';
  }
  if (normalizedTo && !parsedTo) {
    fieldErrors.to = 'End date must use YYYY-MM-DD format';
  }

  if (parsedFrom && parsedTo) {
    if (parsedFrom.getTime() > parsedTo.getTime()) {
      fieldErrors.from = "'From' date cannot be after 'To' date";
    } else {
      const inclusiveDays =
        Math.round((parsedTo.getTime() - parsedFrom.getTime()) / (24 * 60 * 60 * 1000)) + 1;
      if (inclusiveDays > ANALYTICS_MAX_TREND_RANGE_DAYS) {
        fieldErrors.to = `Date range cannot exceed ${ANALYTICS_MAX_TREND_RANGE_DAYS} days`;
      }
    }
  }

  return {
    valid: Object.keys(fieldErrors).length === 0,
    fieldErrors,
    normalizedFrom,
    normalizedTo,
  };
}

export function extractDistinctUnits(items = []) {
  if (!Array.isArray(items)) {
    return [];
  }
  const seen = new Set();
  const units = [];
  for (const item of items) {
    if (item?.quantityUnit && !seen.has(item.quantityUnit)) {
      seen.add(item.quantityUnit);
      units.push(item.quantityUnit);
    }
  }
  return units;
}

/**
 * Prepares category breakdown chart items strictly scoped to a single unit
 * so incompatible QuantityUnit values are never summed on a single chart axis.
 */
export function buildCategoryChartData(categories = [], selectedUnit = '') {
  if (!Array.isArray(categories) || categories.length === 0) {
    return { units: [], activeUnit: '', data: [] };
  }

  const units = extractDistinctUnits(categories);
  const activeUnit =
    selectedUnit && units.includes(selectedUnit) ? selectedUnit : units[0] || '';

  const data = categories
    .filter((item) => item?.quantityUnit === activeUnit)
    .map((item) => ({
      foodCategory: item.foodCategory,
      categoryLabel: getFoodCategoryLabel(item.foodCategory),
      quantityUnit: item.quantityUnit,
      unitLabel: getQuantityUnitLabel(item.quantityUnit),
      verifiedCollectionCount: Number(item.verifiedCollectionCount ?? 0),
      recordedCollectedQuantity: Number(item.recordedCollectedQuantity ?? 0),
    }));

  return { units, activeUnit, data };
}

/**
 * Prepares chronological trend chart items strictly scoped to a single unit
 * so incompatible QuantityUnit values are never summed on a single chart axis.
 */
export function buildTrendChartData(trends = [], selectedUnit = '') {
  if (!Array.isArray(trends) || trends.length === 0) {
    return { units: [], activeUnit: '', data: [] };
  }

  const units = extractDistinctUnits(trends);
  const activeUnit =
    selectedUnit && units.includes(selectedUnit) ? selectedUnit : units[0] || '';

  const data = trends
    .filter((point) => point?.quantityUnit === activeUnit)
    .map((point) => ({
      date: point.date,
      quantityUnit: point.quantityUnit,
      unitLabel: getQuantityUnitLabel(point.quantityUnit),
      verifiedCollectionCount: Number(point.verifiedCollectionCount ?? 0),
      recordedCollectedQuantity: Number(point.recordedCollectedQuantity ?? 0),
    }))
    .sort((a, b) => String(a.date).localeCompare(String(b.date)));

  return { units, activeUnit, data };
}

export function getAnalyticsCopy(organisationType) {
  if (organisationType === ORGANISATION_TYPES.NGO) {
    return {
      partnerTitle: 'Partner Providers',
      partnerSubtitle: 'Distinct providers collected from',
      donationsTitle: 'Donations Collected',
      donationsSubtitle: 'Distinct donations collected',
      unverifiedDescription:
        'Verified collection analytics will unlock once your NGO organisation has VERIFIED status.',
    };
  }
  return {
    partnerTitle: 'Partner NGOs',
    partnerSubtitle: 'Distinct NGOs served',
    donationsTitle: 'Donations Contributed',
    donationsSubtitle: 'Distinct donations collected',
    unverifiedDescription:
      'Verified impact metrics are available once your provider organisation has VERIFIED status.',
  };
}
