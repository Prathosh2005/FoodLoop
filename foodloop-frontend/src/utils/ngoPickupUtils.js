import {
  DONATION_REQUEST_STATUSES,
  MAX_PICKUP_TEXT_LENGTH,
  ORGANISATION_VERIFICATION_STATUSES,
  PICKUP_STATUSES,
} from '../constants/apiConfig.js';
import { parseLocalDateTime, toBackendLocalDateTime } from './donationUtils.js';
import { extractFormErrors } from './errorUtils.js';

export const PICKUP_STATUS_META = Object.freeze({
  [PICKUP_STATUSES.SCHEDULED]: {
    label: 'Scheduled',
    variant: 'warning',
    description: 'Awaiting provider confirmation.',
  },
  [PICKUP_STATUSES.CONFIRMED]: {
    label: 'Confirmed',
    variant: 'brand',
    description: 'Confirmed by provider — ready to start collection.',
  },
  [PICKUP_STATUSES.IN_PROGRESS]: {
    label: 'In Progress',
    variant: 'brand',
    description:
      'Collection in progress — provider QR verification is required to complete.',
  },
  [PICKUP_STATUSES.COMPLETED]: {
    label: 'Completed',
    variant: 'success',
    description: 'Collection verified.',
  },
  [PICKUP_STATUSES.CANCELLED]: {
    label: 'Cancelled',
    variant: 'danger',
    description: 'Pickup cancelled.',
  },
  [PICKUP_STATUSES.FAILED]: {
    label: 'Failed',
    variant: 'danger',
    description: 'Pickup failed.',
  },
});

export const PICKUP_STATUS_FILTER_OPTIONS = Object.freeze([
  { value: '', label: 'All Statuses' },
  { value: PICKUP_STATUSES.SCHEDULED, label: 'Scheduled' },
  { value: PICKUP_STATUSES.CONFIRMED, label: 'Confirmed' },
  { value: PICKUP_STATUSES.IN_PROGRESS, label: 'In Progress' },
  { value: PICKUP_STATUSES.COMPLETED, label: 'Completed' },
  { value: PICKUP_STATUSES.CANCELLED, label: 'Cancelled' },
  { value: PICKUP_STATUSES.FAILED, label: 'Failed' },
]);

export function getPickupStatusMeta(status) {
  return (
    PICKUP_STATUS_META[status] || {
      label: status || 'Unknown',
      variant: 'neutral',
      description: 'Pickup status unavailable.',
    }
  );
}

export function shouldFetchNgoPickups(verificationStatus) {
  return verificationStatus === ORGANISATION_VERIFICATION_STATUSES.VERIFIED;
}

export function canSchedulePickupForRequest(request, verificationStatus) {
  return Boolean(
    verificationStatus === ORGANISATION_VERIFICATION_STATUSES.VERIFIED &&
      request &&
      request.status === DONATION_REQUEST_STATUSES.APPROVED,
  );
}

export function canReschedulePickup(pickup, verificationStatus) {
  return Boolean(
    verificationStatus === ORGANISATION_VERIFICATION_STATUSES.VERIFIED &&
      pickup &&
      pickup.status === PICKUP_STATUSES.CONFIRMED,
  );
}

export function canStartPickup(pickup, verificationStatus) {
  return Boolean(
    verificationStatus === ORGANISATION_VERIFICATION_STATUSES.VERIFIED &&
      pickup &&
      pickup.status === PICKUP_STATUSES.CONFIRMED,
  );
}

export function canCancelPickup(pickup, verificationStatus) {
  return Boolean(
    verificationStatus === ORGANISATION_VERIFICATION_STATUSES.VERIFIED &&
      pickup &&
      (pickup.status === PICKUP_STATUSES.SCHEDULED ||
        pickup.status === PICKUP_STATUSES.CONFIRMED),
  );
}

export function canFailPickup(pickup, verificationStatus) {
  return Boolean(
    verificationStatus === ORGANISATION_VERIFICATION_STATUSES.VERIFIED &&
      pickup &&
      (pickup.status === PICKUP_STATUSES.SCHEDULED ||
        pickup.status === PICKUP_STATUSES.CONFIRMED ||
        pickup.status === PICKUP_STATUSES.IN_PROGRESS),
  );
}

export function isPickupTerminal(pickup) {
  return Boolean(
    pickup &&
      (pickup.status === PICKUP_STATUSES.COMPLETED ||
        pickup.status === PICKUP_STATUSES.CANCELLED ||
        pickup.status === PICKUP_STATUSES.FAILED),
  );
}

export function permitsReplacementPickup(pickup) {
  return Boolean(
    pickup &&
      (pickup.status === PICKUP_STATUSES.CANCELLED ||
        pickup.status === PICKUP_STATUSES.FAILED),
  );
}

export function validatePickupReason(reason) {
  const trimmed = String(reason ?? '').trim();
  if (!trimmed) {
    return {
      valid: false,
      error: 'Reason is required',
      normalizedReason: null,
    };
  }
  if (trimmed.length > MAX_PICKUP_TEXT_LENGTH) {
    return {
      valid: false,
      error: `Reason cannot exceed ${MAX_PICKUP_TEXT_LENGTH} characters`,
      normalizedReason: trimmed,
    };
  }
  return {
    valid: true,
    error: '',
    normalizedReason: trimmed,
  };
}

export function validateSchedulePickupForm(values = {}, now = new Date()) {
  const fieldErrors = {};

  const parsedScheduled = parseLocalDateTime(values.scheduledPickupAt);
  let serializedTime = '';
  if (!values.scheduledPickupAt || !String(values.scheduledPickupAt).trim()) {
    fieldErrors.scheduledPickupAt = 'Scheduled pickup date and time is required';
  } else if (!parsedScheduled) {
    fieldErrors.scheduledPickupAt = 'Enter a valid local date and time';
  } else if (parsedScheduled.getTime() <= now.getTime()) {
    fieldErrors.scheduledPickupAt = 'Scheduled pickup time must be in the future';
  } else {
    serializedTime = toBackendLocalDateTime(values.scheduledPickupAt);
  }

  const collectionAddress = String(values.collectionAddress ?? '').trim();
  if (!collectionAddress) {
    fieldErrors.collectionAddress = 'Collection address is required';
  } else if (collectionAddress.length > MAX_PICKUP_TEXT_LENGTH) {
    fieldErrors.collectionAddress = `Collection address cannot exceed ${MAX_PICKUP_TEXT_LENGTH} characters`;
  }

  const rawInstructions = String(values.pickupInstructions ?? '').trim();
  if (rawInstructions.length > MAX_PICKUP_TEXT_LENGTH) {
    fieldErrors.pickupInstructions = `Pickup instructions cannot exceed ${MAX_PICKUP_TEXT_LENGTH} characters`;
  }

  const payload = {
    scheduledPickupAt: serializedTime,
    collectionAddress,
  };
  if (rawInstructions) {
    payload.pickupInstructions = rawInstructions;
  }

  return {
    valid: Object.keys(fieldErrors).length === 0,
    fieldErrors,
    payload,
  };
}

export function validateReschedulePickupForm(values = {}, now = new Date()) {
  const fieldErrors = {};

  const parsedScheduled = parseLocalDateTime(values.scheduledPickupAt);
  let serializedTime = '';
  if (!values.scheduledPickupAt || !String(values.scheduledPickupAt).trim()) {
    fieldErrors.scheduledPickupAt = 'New scheduled pickup date and time is required';
  } else if (!parsedScheduled) {
    fieldErrors.scheduledPickupAt = 'Enter a valid local date and time';
  } else if (parsedScheduled.getTime() <= now.getTime()) {
    fieldErrors.scheduledPickupAt = 'Scheduled pickup time must be in the future';
  } else {
    serializedTime = toBackendLocalDateTime(values.scheduledPickupAt);
  }

  const rawReason = String(values.reason ?? '').trim();
  if (rawReason.length > MAX_PICKUP_TEXT_LENGTH) {
    fieldErrors.reason = `Reason cannot exceed ${MAX_PICKUP_TEXT_LENGTH} characters`;
  }

  const payload = {
    scheduledPickupAt: serializedTime,
  };
  if (rawReason) {
    payload.reason = rawReason;
  }

  return {
    valid: Object.keys(fieldErrors).length === 0,
    fieldErrors,
    payload,
  };
}

export function classifyPickupError(error) {
  const extracted = extractFormErrors(error);

  if (extracted.status === 400) {
    return {
      ...extracted,
      kind: 'VALIDATION_OR_RULE',
      isForbidden: false,
      isNotFound: false,
      isConflict: false,
    };
  }

  if (extracted.status === 403) {
    return {
      ...extracted,
      kind: 'FORBIDDEN',
      isForbidden: true,
      isNotFound: false,
      isConflict: false,
      message:
        extracted.message ||
        'Access denied. Only verified NGO organisations can manage their pickups.',
    };
  }

  if (extracted.status === 404) {
    return {
      ...extracted,
      kind: 'NOT_FOUND',
      isForbidden: false,
      isNotFound: true,
      isConflict: false,
      message: extracted.message || 'The pickup or donation request is unavailable or inaccessible.',
    };
  }

  if (extracted.status === 409) {
    const rawMsg = extracted.message || '';
    const isExistingPickup = /already exists/i.test(rawMsg);
    return {
      ...extracted,
      kind: 'CONFLICT',
      isForbidden: false,
      isNotFound: false,
      isConflict: true,
      isExistingPickupConflict: isExistingPickup,
      message:
        rawMsg ||
        'This pickup conflicts with another operation or an existing active pickup. Please refresh and try again.',
    };
  }

  return {
    ...extracted,
    kind: 'ERROR',
    isForbidden: false,
    isNotFound: false,
    isConflict: false,
  };
}
