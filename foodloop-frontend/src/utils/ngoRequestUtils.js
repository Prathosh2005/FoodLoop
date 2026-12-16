import {
  DONATION_REQUEST_STATUSES,
  DONATION_STATUSES,
  MAX_NGO_REQUEST_MESSAGE_LENGTH,
  ORGANISATION_VERIFICATION_STATUSES,
  QUANTITY_UNITS,
} from '../constants/apiConfig.js';
import { extractFormErrors } from './errorUtils.js';

const QUANTITY_REGEX = /^\d{1,8}(\.\d{1,2})?$/;

/**
 * Converts a validated decimal string (<= 8 integer digits, <= 2 fraction digits)
 * into scaled integer hundredths without IEEE-754 floating-point drift.
 */
export function parseDecimalToHundredths(value) {
  if (value === null || value === undefined) {
    return null;
  }
  const str = String(value).trim();
  if (!QUANTITY_REGEX.test(str)) {
    return null;
  }
  const [intPart, fracPart = ''] = str.split('.');
  const paddedFrac = fracPart.padEnd(2, '0');
  return Number(intPart) * 100 + Number(paddedFrac);
}

export function canSubmitDonationRequest(donation, isVerifiedNgo) {
  if (
    isVerifiedNgo !== true ||
    !donation ||
    !donation.id ||
    donation.status !== DONATION_STATUSES.AVAILABLE
  ) {
    return false;
  }
  if (donation.remainingQuantity !== undefined && donation.remainingQuantity !== null) {
    const remainingScaled = parseDecimalToHundredths(donation.remainingQuantity);
    if (remainingScaled !== null && remainingScaled <= 0) {
      return false;
    }
  }
  return true;
}

export function normalizeNgoRequestMessage(message) {
  if (message === undefined || message === null) {
    return null;
  }
  const trimmed = String(message).trim();
  return trimmed ? trimmed : null;
}

export function validateNgoRequestForm({ requestedQuantity, quantityUnit, message } = {}, donation = null) {
  const fieldErrors = {};

  const rawQuantity = String(requestedQuantity ?? '').trim();
  if (!rawQuantity) {
    fieldErrors.requestedQuantity = 'Requested quantity is required';
  } else if (!QUANTITY_REGEX.test(rawQuantity)) {
    fieldErrors.requestedQuantity =
      'Requested quantity must have at most 8 integer digits and 2 decimal places';
  } else {
    const requestedScaled = parseDecimalToHundredths(rawQuantity);
    if (requestedScaled === null || requestedScaled < 1) {
      fieldErrors.requestedQuantity = 'Requested quantity must be at least 0.01';
    } else if (
      donation &&
      donation.remainingQuantity !== undefined &&
      donation.remainingQuantity !== null
    ) {
      const remainingScaled = parseDecimalToHundredths(donation.remainingQuantity);
      if (remainingScaled !== null && requestedScaled > remainingScaled) {
        fieldErrors.requestedQuantity =
          `Requested quantity cannot exceed Remaining Quantity (${donation.remainingQuantity})`;
      }
    } else if (donation && donation.quantity !== undefined && donation.quantity !== null) {
      const donationScaled = parseDecimalToHundredths(donation.quantity);
      if (donationScaled !== null && requestedScaled > donationScaled) {
        fieldErrors.requestedQuantity =
          `Requested quantity cannot exceed Total Donation Quantity (${donation.quantity})`;
      }
    }
  }

  const normalizedUnit = quantityUnit ? String(quantityUnit).trim() : donation?.quantityUnit || '';
  if (!normalizedUnit || !QUANTITY_UNITS.includes(normalizedUnit)) {
    fieldErrors.quantityUnit = 'Quantity unit is required';
  } else if (donation?.quantityUnit && normalizedUnit !== donation.quantityUnit) {
    fieldErrors.quantityUnit = `Quantity unit must match donation unit (${donation.quantityUnit})`;
  }

  const trimmedMessage = normalizeNgoRequestMessage(message);
  if (trimmedMessage && trimmedMessage.length > MAX_NGO_REQUEST_MESSAGE_LENGTH) {
    fieldErrors.message = `Message cannot exceed ${MAX_NGO_REQUEST_MESSAGE_LENGTH} characters`;
  }

  return {
    valid: Object.keys(fieldErrors).length === 0,
    fieldErrors,
    payload: {
      requestedQuantity: rawQuantity,
      quantityUnit: normalizedUnit,
      message: trimmedMessage,
    },
  };
}

/**
 * Classifies backend HTTP errors for NGO donation request submission without conflating
 * duplicate active requests with optimistic lock / concurrency conflicts.
 */
export function classifyNgoRequestSubmitError(error) {
  const extracted = extractFormErrors(error);

  if (extracted.status === 409) {
    const rawMsg = extracted.message || '';
    const isDuplicate = /already has an active request|duplicate/i.test(rawMsg);
    return {
      ...extracted,
      isDuplicateActiveRequest: isDuplicate,
      isUnavailableNotFound: false,
      message: isDuplicate
        ? rawMsg
        : rawMsg || 'Conflict: The donation or request was modified concurrently. Please refresh and try again.',
    };
  }

  if (extracted.status === 404) {
    return {
      ...extracted,
      isDuplicateActiveRequest: false,
      isUnavailableNotFound: true,
      message: extracted.message || 'This donation is no longer discoverable.',
    };
  }

  return {
    ...extracted,
    isDuplicateActiveRequest: false,
    isUnavailableNotFound: false,
  };
}

export function createInitialNgoRequestFormState(donation = null) {
  return {
    requestedQuantity: '',
    quantityUnit: donation?.quantityUnit || '',
    message: '',
    fieldErrors: {},
    isConfirming: false,
    isSubmitting: false,
    submitError: null,
    submittedRequest: null,
  };
}

export function shouldFetchNgoRequests(verificationStatus) {
  return verificationStatus === ORGANISATION_VERIFICATION_STATUSES.VERIFIED;
}

export function canCancelNgoRequest(request, verificationStatus) {
  return Boolean(
    verificationStatus === ORGANISATION_VERIFICATION_STATUSES.VERIFIED &&
      request &&
      request.status === DONATION_REQUEST_STATUSES.PENDING,
  );
}

/**
 * Reconciles selected/updated request detail after a request history refresh,
 * preserving a recently updated response (e.g. CANCELLED) even when excluded by a PENDING filter.
 */
export function reconcileRequestHistorySelection(
  items = [],
  currentSelected = null,
  updatedRecord = null,
) {
  if (updatedRecord && updatedRecord.id) {
    const matchInList = items.find((item) => item.id === updatedRecord.id);
    return matchInList ? { ...matchInList, ...updatedRecord } : updatedRecord;
  }

  if (currentSelected && currentSelected.id) {
    return items.find((item) => item.id === currentSelected.id) || currentSelected;
  }

  return null;
}

/**
 * Classifies NGO request cancellation errors while distinguishing conflict causes.
 */
export function classifyNgoRequestCancelError(error) {
  const extracted = extractFormErrors(error);

  if (extracted.status === 400) {
    return {
      ...extracted,
      kind: 'INVALID_LIFECYCLE',
      isInvalidLifecycle: true,
      isForbidden: false,
      isNotFound: false,
      isConflict: false,
      isConcurrencyConflict: false,
    };
  }

  if (extracted.status === 403) {
    return {
      ...extracted,
      kind: 'FORBIDDEN',
      isInvalidLifecycle: false,
      isForbidden: true,
      isNotFound: false,
      isConflict: false,
      isConcurrencyConflict: false,
    };
  }

  if (extracted.status === 404) {
    return {
      ...extracted,
      kind: 'NOT_FOUND',
      isInvalidLifecycle: false,
      isForbidden: false,
      isNotFound: true,
      isConflict: false,
      isConcurrencyConflict: false,
      message: extracted.message || 'This donation request could not be found.',
    };
  }

  if (extracted.status === 409) {
    const rawMsg = extracted.message || '';
    const isConcurrencyConflict = /concurrent|optimistic|modified|refresh/i.test(rawMsg);
    return {
      ...extracted,
      kind: isConcurrencyConflict ? 'CONCURRENCY_CONFLICT' : 'CONFLICT',
      isInvalidLifecycle: false,
      isForbidden: false,
      isNotFound: false,
      isConflict: true,
      isConcurrencyConflict,
      message:
        rawMsg ||
        'This request could not be cancelled due to a conflicting state update. Please refresh.',
    };
  }

  return {
    ...extracted,
    kind: 'ERROR',
    isInvalidLifecycle: false,
    isForbidden: false,
    isNotFound: false,
    isConflict: false,
    isConcurrencyConflict: false,
  };
}

export function applyNgoRequestStatusFilter(prevState, nextStatus) {
  return {
    ...prevState,
    statusFilter: nextStatus || '',
    page: 0,
    actionError: null,
    actionFeedback: '',
    pendingCancelId: null,
  };
}
