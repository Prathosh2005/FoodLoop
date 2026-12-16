import {
  DONATION_STATUSES,
  FOOD_CATEGORIES,
  MAX_ADVANCE_PREPARATION_DAYS,
  ORGANISATION_VERIFICATION_STATUSES,
  QUANTITY_UNITS,
} from '../constants/apiConfig.js';

export const DONATION_STATUS_META = Object.freeze({
  [DONATION_STATUSES.DRAFT]: { label: 'Draft', variant: 'neutral' },
  [DONATION_STATUSES.AVAILABLE]: { label: 'Available', variant: 'success' },
  [DONATION_STATUSES.FULLY_RESERVED]: { label: 'Fully Reserved', variant: 'brand' },
  [DONATION_STATUSES.EXPIRED]: { label: 'Expired', variant: 'warning' },
  [DONATION_STATUSES.CANCELLED]: { label: 'Cancelled', variant: 'danger' },
  [DONATION_STATUSES.COMPLETED]: { label: 'Completed', variant: 'brand' },
});

export const FOOD_CATEGORY_LABELS = Object.freeze({
  COOKED_MEALS: 'Cooked Meals',
  BAKERY: 'Bakery',
  FRUITS: 'Fruits',
  VEGETABLES: 'Vegetables',
  DAIRY: 'Dairy',
  PACKAGED_FOOD: 'Packaged Food',
  BEVERAGES: 'Beverages',
  OTHER: 'Other',
});

export const QUANTITY_UNIT_LABELS = Object.freeze({
  KG: 'kg',
  LITRE: 'litre(s)',
  PORTION: 'portion(s)',
  PACKET: 'packet(s)',
  BOX: 'box(es)',
});

const TERMINAL_STATUSES = new Set([
  DONATION_STATUSES.EXPIRED,
  DONATION_STATUSES.CANCELLED,
  DONATION_STATUSES.COMPLETED,
]);

const LOCAL_DATETIME_REGEX =
  /^(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2})(?::(\d{2})(?:\.\d+)?)?$/;

function pad2(num) {
  return String(num).padStart(2, '0');
}

export function getDonationStatusMeta(status) {
  return (
    DONATION_STATUS_META[status] || {
      label: status || 'Unknown',
      variant: 'neutral',
    }
  );
}

export function getFoodCategoryLabel(category) {
  return FOOD_CATEGORY_LABELS[category] || category || '—';
}

export function getQuantityUnitLabel(unit) {
  return QUANTITY_UNIT_LABELS[unit] || unit || '';
}

/**
 * Parses a backend LocalDateTime string (no timezone offset) or Date as local wall-clock time.
 */
export function parseLocalDateTime(value) {
  if (!value) {
    return null;
  }
  if (value instanceof Date) {
    return Number.isNaN(value.getTime()) ? null : value;
  }
  if (typeof value !== 'string') {
    return null;
  }
  const match = LOCAL_DATETIME_REGEX.exec(value.trim());
  if (!match) {
    return null;
  }
  const year = Number(match[1]);
  const month = Number(match[2]);
  const day = Number(match[3]);
  const hour = Number(match[4]);
  const minute = Number(match[5]);
  const second = match[6] ? Number(match[6]) : 0;

  const parsed = new Date(year, month - 1, day, hour, minute, second, 0);
  if (
    parsed.getFullYear() !== year ||
    parsed.getMonth() !== month - 1 ||
    parsed.getDate() !== day ||
    parsed.getHours() !== hour ||
    parsed.getMinutes() !== minute ||
    parsed.getSeconds() !== second
  ) {
    return null;
  }
  return parsed;
}

/**
 * Formats a Date or backend LocalDateTime string for an HTML datetime-local input (`YYYY-MM-DDTHH:mm`).
 * Never uses UTC conversion.
 */
export function toLocalDateTimeInputValue(value) {
  const date = parseLocalDateTime(value);
  if (!date) {
    return '';
  }
  return `${date.getFullYear()}-${pad2(date.getMonth() + 1)}-${pad2(date.getDate())}T${pad2(date.getHours())}:${pad2(date.getMinutes())}`;
}

/**
 * Formats a datetime-local value or Date into a backend LocalDateTime string (`YYYY-MM-DDTHH:mm:ss`)
 * without timezone offset.
 */
export function toBackendLocalDateTime(value) {
  const date = parseLocalDateTime(value);
  if (!date) {
    return '';
  }
  return `${date.getFullYear()}-${pad2(date.getMonth() + 1)}-${pad2(date.getDate())}T${pad2(date.getHours())}:${pad2(date.getMinutes())}:${pad2(date.getSeconds())}`;
}

export function formatDisplayDateTime(value) {
  const date = parseLocalDateTime(value);
  if (!date) {
    return '—';
  }
  return new Intl.DateTimeFormat(undefined, {
    dateStyle: 'medium',
    timeStyle: 'short',
  }).format(date);
}

export function isDonationDeadlinePassed(donation, now = new Date()) {
  const deadline = parseLocalDateTime(donation?.availableUntil);
  if (!deadline) {
    return true;
  }
  return deadline.getTime() <= now.getTime();
}

export function canEditDonation(donation) {
  return Boolean(donation && donation.status === DONATION_STATUSES.DRAFT);
}

/**
 * Checks whether a DRAFT donation satisfies backend publish prerequisites.
 * When `verificationStatus` is supplied, also enforces VERIFIED organisation status.
 */
export function canPublishDonation(donation, now = new Date(), { verificationStatus } = {}) {
  if (!donation || donation.status !== DONATION_STATUSES.DRAFT) {
    return false;
  }
  if (donation.foodSafetyConfirmed !== true) {
    return false;
  }
  if (isDonationDeadlinePassed(donation, now)) {
    return false;
  }
  if (
    verificationStatus !== undefined &&
    verificationStatus !== ORGANISATION_VERIFICATION_STATUSES.VERIFIED
  ) {
    return false;
  }
  return true;
}

/**
 * Mirrors backend cancellation rules:
 * - Terminal statuses (EXPIRED, CANCELLED, COMPLETED) cannot be cancelled.
 * - DRAFT can be cancelled.
 * - AVAILABLE / FULLY_RESERVED can be cancelled only if collection deadline has not passed.
 */
export function canCancelDonation(donation, now = new Date()) {
  if (!donation || TERMINAL_STATUSES.has(donation.status)) {
    return false;
  }
  if (donation.status === DONATION_STATUSES.DRAFT) {
    return true;
  }
  if (
    donation.status === DONATION_STATUSES.AVAILABLE ||
    donation.status === DONATION_STATUSES.FULLY_RESERVED
  ) {
    return !isDonationDeadlinePassed(donation, now);
  }
  return false;
}

/**
 * Returns a new donation array sorted newest first by `createdAt` without mutating input.
 */
export function sortDonationsNewestFirst(donations = []) {
  if (!Array.isArray(donations)) {
    return [];
  }
  return [...donations].sort((a, b) => {
    const timeA = parseLocalDateTime(a?.createdAt)?.getTime() ?? 0;
    const timeB = parseLocalDateTime(b?.createdAt)?.getTime() ?? 0;
    return timeB - timeA;
  });
}

export function validateDonationForm(values = {}, now = new Date()) {
  const errors = {};

  const title = String(values.title ?? '').trim();
  const description = String(values.description ?? '').trim();
  const foodCategory = String(values.foodCategory ?? '').trim();
  const rawQuantity = String(values.quantity ?? '').trim();
  const quantityUnit = String(values.quantityUnit ?? '').trim();
  const storageInstructions = String(values.storageInstructions ?? '').trim();
  const allergenInformation = String(values.allergenInformation ?? '').trim();
  const pickupAddress = String(values.pickupAddress ?? '').trim();

  if (!title) {
    errors.title = 'Donation title is required';
  } else if (title.length < 2 || title.length > 200) {
    errors.title = 'Donation title must be between 2 and 200 characters';
  }

  if (description.length > 2000) {
    errors.description = 'Description cannot exceed 2000 characters';
  }

  if (!FOOD_CATEGORIES.includes(foodCategory)) {
    errors.foodCategory = 'Food category is required';
  }

  if (!rawQuantity) {
    errors.quantity = 'Quantity is required';
  } else if (!/^\d{1,8}(\.\d{1,2})?$/.test(rawQuantity) || Number(rawQuantity) <= 0) {
    errors.quantity =
      'Quantity must be greater than zero with at most 8 integer digits and 2 decimal places';
  }

  if (!QUANTITY_UNITS.includes(quantityUnit)) {
    errors.quantityUnit = 'Quantity unit is required';
  }

  const preparedDate = parseLocalDateTime(values.preparedAt);
  if (!values.preparedAt || !String(values.preparedAt).trim()) {
    errors.preparedAt = 'Preparation time is required';
  } else if (!preparedDate) {
    errors.preparedAt = 'Invalid preparation time';
  } else {
    const maxLeadMs = MAX_ADVANCE_PREPARATION_DAYS * 24 * 60 * 60 * 1000;
    if (preparedDate.getTime() > now.getTime() + maxLeadMs) {
      errors.preparedAt = `Preparation time cannot be more than ${MAX_ADVANCE_PREPARATION_DAYS} days in the future`;
    }
  }

  const availableDate = parseLocalDateTime(values.availableUntil);
  if (!values.availableUntil || !String(values.availableUntil).trim()) {
    errors.availableUntil = 'Collection deadline is required';
  } else if (!availableDate) {
    errors.availableUntil = 'Invalid collection deadline';
  } else if (availableDate.getTime() <= now.getTime()) {
    errors.availableUntil = 'Collection deadline must be in the future';
  } else if (preparedDate && availableDate.getTime() <= preparedDate.getTime()) {
    errors.availableUntil = 'Collection deadline must be after preparation time';
  }

  if (storageInstructions.length > 500) {
    errors.storageInstructions = 'Storage instructions cannot exceed 500 characters';
  }

  if (allergenInformation.length > 500) {
    errors.allergenInformation = 'Allergen information cannot exceed 500 characters';
  }

  if (typeof values.foodSafetyConfirmed !== 'boolean') {
    errors.foodSafetyConfirmed = 'Food safety confirmation must be explicitly recorded';
  }

  if (!pickupAddress) {
    errors.pickupAddress = 'Pickup address is required';
  } else if (pickupAddress.length > 500) {
    errors.pickupAddress = 'Pickup address cannot exceed 500 characters';
  }

  return errors;
}

export function buildDonationPayload(values = {}) {
  const optional = (val) => {
    const trimmed = String(val ?? '').trim();
    return trimmed ? trimmed : null;
  };

  return {
    title: String(values.title ?? '').trim(),
    description: optional(values.description),
    foodCategory: String(values.foodCategory ?? '').trim(),
    quantity: Number(String(values.quantity ?? '').trim()),
    quantityUnit: String(values.quantityUnit ?? '').trim(),
    preparedAt: toBackendLocalDateTime(values.preparedAt),
    availableUntil: toBackendLocalDateTime(values.availableUntil),
    storageInstructions: optional(values.storageInstructions),
    allergenInformation: optional(values.allergenInformation),
    foodSafetyConfirmed: Boolean(values.foodSafetyConfirmed),
    pickupAddress: String(values.pickupAddress ?? '').trim(),
  };
}

/**
 * Formats ImpactOverviewResponse quantities safely without combining incompatible units.
 */
export function formatAnalyticsQuantityDisplay(overview) {
  if (!overview) {
    return {
      hasData: false,
      isMultiUnit: false,
      scalarText: '0',
      unitRows: [],
    };
  }

  const unitRows = Array.isArray(overview.totalsByUnit) ? overview.totalsByUnit : [];
  if (unitRows.length > 1) {
    return {
      hasData: true,
      isMultiUnit: true,
      scalarText: null,
      unitRows,
    };
  }

  if (unitRows.length === 1) {
    const single = unitRows[0];
    return {
      hasData: true,
      isMultiUnit: false,
      scalarText: `${single.recordedCollectedQuantity} ${getQuantityUnitLabel(single.quantityUnit)}`,
      unitRows,
    };
  }

  return {
    hasData: false,
    isMultiUnit: false,
    scalarText: '0',
    unitRows: [],
  };
}
