import {
  FOOD_CATEGORIES,
  MAX_DISCOVERY_KEYWORD_LENGTH,
  NGO_DISCOVERY_SORT_FIELDS,
  ORGANISATION_VERIFICATION_STATUSES,
  SORT_DIRECTIONS,
} from '../constants/apiConfig.js';
import {
  getFoodCategoryLabel,
  parseLocalDateTime,
  toBackendLocalDateTime,
} from './donationUtils.js';

export const ALLOWED_NGO_SORT_FIELDS = new Set(Object.values(NGO_DISCOVERY_SORT_FIELDS));
export const ALLOWED_SORT_DIRECTIONS = new Set(Object.values(SORT_DIRECTIONS));

export const NGO_DISCOVERY_CATEGORY_OPTIONS = Object.freeze([
  { value: '', label: 'All Categories' },
  ...FOOD_CATEGORIES.map((value) => ({
    value,
    label: getFoodCategoryLabel(value),
  })),
]);

export const NGO_DISCOVERY_SORT_OPTIONS = Object.freeze([
  { value: NGO_DISCOVERY_SORT_FIELDS.AVAILABLE_UNTIL, label: 'Collection Deadline' },
  { value: NGO_DISCOVERY_SORT_FIELDS.CREATED_AT, label: 'Posted Date' },
  { value: NGO_DISCOVERY_SORT_FIELDS.QUANTITY, label: 'Total Quantity' },
]);

export const NGO_DISCOVERY_DIRECTION_OPTIONS = Object.freeze([
  { value: SORT_DIRECTIONS.ASC, label: 'Ascending' },
  { value: SORT_DIRECTIONS.DESC, label: 'Descending' },
]);

export const FOOD_SAFETY_ATTESTATION_NOTE =
  'Provider self-confirmed their food safety checklist when publishing. FoodLoop does not inspect or certify food items.';

export function shouldFetchNgoDiscovery(verificationStatus) {
  return verificationStatus === ORGANISATION_VERIFICATION_STATUSES.VERIFIED;
}

export function createDefaultDiscoveryFilters() {
  return {
    category: '',
    keyword: '',
    minQuantity: '',
    availableBefore: '',
    sortBy: NGO_DISCOVERY_SORT_FIELDS.AVAILABLE_UNTIL,
    sortDirection: SORT_DIRECTIONS.ASC,
  };
}

export function validateDiscoveryFilters(filters = {}) {
  const errors = {};

  if (filters.category && !FOOD_CATEGORIES.includes(String(filters.category).trim())) {
    errors.category = 'Invalid food category filter';
  }

  const keyword = String(filters.keyword ?? '').trim();
  if (keyword.length > MAX_DISCOVERY_KEYWORD_LENGTH) {
    errors.keyword = `Search keyword cannot exceed ${MAX_DISCOVERY_KEYWORD_LENGTH} characters`;
  }

  const rawMinQty = String(filters.minQuantity ?? '').trim();
  if (rawMinQty !== '') {
    if (!/^\d{1,8}(\.\d{1,2})?$/.test(rawMinQty) || Number(rawMinQty) < 0) {
      errors.minQuantity = 'Minimum quantity must be zero or a positive number';
    }
  }

  const rawAvailableBefore = String(filters.availableBefore ?? '').trim();
  if (rawAvailableBefore !== '' && !parseLocalDateTime(rawAvailableBefore)) {
    errors.availableBefore = 'Available-before must be a valid local date and time';
  }

  const sortBy = String(filters.sortBy ?? NGO_DISCOVERY_SORT_FIELDS.AVAILABLE_UNTIL).trim();
  if (!ALLOWED_NGO_SORT_FIELDS.has(sortBy)) {
    errors.sortBy = 'Invalid sort field';
  }

  const sortDirection = String(filters.sortDirection ?? SORT_DIRECTIONS.ASC)
    .trim()
    .toUpperCase();
  if (!ALLOWED_SORT_DIRECTIONS.has(sortDirection)) {
    errors.sortDirection = 'Invalid sort direction';
  }

  return errors;
}

/**
 * Serializes validated discovery filters and pagination into backend query parameters.
 * Uses {@link toBackendLocalDateTime} so {@code availableBefore} preserves local wall-clock time without UTC conversion.
 */
export function buildDiscoveryQueryParams(filters = {}, { page = 0, size = 10 } = {}) {
  const sortBy =
    filters.sortBy && ALLOWED_NGO_SORT_FIELDS.has(String(filters.sortBy).trim())
      ? String(filters.sortBy).trim()
      : NGO_DISCOVERY_SORT_FIELDS.AVAILABLE_UNTIL;

  const rawDirection = String(filters.sortDirection ?? SORT_DIRECTIONS.ASC)
    .trim()
    .toUpperCase();
  const sortDirection = ALLOWED_SORT_DIRECTIONS.has(rawDirection)
    ? rawDirection
    : SORT_DIRECTIONS.ASC;

  const params = {
    page,
    size,
    sortBy,
    sortDirection,
  };

  if (filters.category && String(filters.category).trim()) {
    params.category = String(filters.category).trim();
  }

  const keyword = String(filters.keyword ?? '').trim();
  if (keyword) {
    params.keyword = keyword;
  }

  const rawMinQty = String(filters.minQuantity ?? '').trim();
  if (rawMinQty !== '') {
    params.minQuantity = Number(rawMinQty);
  }

  const rawAvailableBefore = String(filters.availableBefore ?? '').trim();
  if (rawAvailableBefore !== '') {
    const formattedDeadline = toBackendLocalDateTime(rawAvailableBefore);
    if (formattedDeadline) {
      params.availableBefore = formattedDeadline;
    }
  }

  return params;
}
