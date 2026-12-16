import {
  MAX_QR_TOKEN_LENGTH,
  ORGANISATION_VERIFICATION_STATUSES,
  PICKUP_STATUSES,
} from '../constants/apiConfig.js';
import { extractFormErrors } from './errorUtils.js';

export const GENERIC_VERIFICATION_TOKEN_ERROR =
  'Invalid, expired, or unusable collection verification token.';

export const COLLECTION_VERIFICATION_QUANTITY_NOTE =
  'Collection was verified using a one-time QR token. The recorded quantity is the approved donation request quantity, not an independently measured weight.';

export function canVerifyCollection(pickup, verificationStatus) {
  return Boolean(
    verificationStatus === ORGANISATION_VERIFICATION_STATUSES.VERIFIED &&
      pickup &&
      pickup.status === PICKUP_STATUSES.IN_PROGRESS,
  );
}

export function validateVerificationToken(token) {
  if (typeof token !== 'string') {
    return {
      valid: false,
      error: 'Verification token is required',
      normalizedToken: '',
    };
  }
  const trimmed = token.trim();
  if (!trimmed) {
    return {
      valid: false,
      error: 'Verification token is required',
      normalizedToken: '',
    };
  }
  if (trimmed.length > MAX_QR_TOKEN_LENGTH) {
    return {
      valid: false,
      error: `Verification token cannot exceed ${MAX_QR_TOKEN_LENGTH} characters`,
      normalizedToken: trimmed,
    };
  }
  return {
    valid: true,
    error: '',
    normalizedToken: trimmed,
  };
}

export function isVerificationResponseValid(response) {
  if (!response || typeof response !== 'object') {
    return false;
  }
  return Boolean(
    response.verificationId &&
      response.pickupId &&
      response.donationRequestId &&
      response.foodDonationId &&
      response.donationTitle &&
      response.collectedQuantity !== undefined &&
      response.collectedQuantity !== null &&
      response.quantityUnit &&
      response.providerOrganisationId &&
      response.providerOrganisationName &&
      response.ngoOrganisationId &&
      response.ngoOrganisationName &&
      response.pickupStatus &&
      response.actualCollectedAt &&
      response.verifiedAt &&
      response.verificationMethod &&
      typeof response.tokenConsumed === 'boolean',
  );
}

/**
 * Normalizes collection verification errors without attempting to distinguish
 * expired, replaced, consumed, or cross-NGO tokens from backend's anti-oracle 400 error.
 */
export function classifyVerificationError(error) {
  const extracted = extractFormErrors(error);

  if (extracted.status === 400) {
    return {
      ...extracted,
      kind: 'INVALID_TOKEN',
      message:
        extracted.fieldErrors?.verificationToken || GENERIC_VERIFICATION_TOKEN_ERROR,
    };
  }

  if (extracted.status === 403) {
    return {
      ...extracted,
      kind: 'FORBIDDEN',
      message:
        extracted.message ||
        'Access denied. Only verified NGO organisations can verify collection.',
    };
  }

  if (extracted.status === 404 || extracted.status === 409) {
    return {
      ...extracted,
      kind: 'UNAVAILABLE_OR_CONFLICT',
      message:
        extracted.message ||
        'Pickup is unavailable or conflicted with another state change. Please refresh.',
    };
  }

  return {
    ...extracted,
    kind: 'ERROR',
  };
}

export function classifyCameraError(err) {
  const name = err?.name || '';
  if (
    name === 'NotAllowedError' ||
    name === 'PermissionDeniedError' ||
    name === 'SecurityError'
  ) {
    return {
      kind: 'PERMISSION_DENIED',
      message:
        'Camera permission was denied. Allow camera access in your browser or enter the verification token manually.',
    };
  }

  if (
    name === 'NotFoundError' ||
    name === 'DevicesNotFoundError' ||
    name === 'OverconstrainedError'
  ) {
    return {
      kind: 'NO_CAMERA',
      message: 'No compatible camera device was detected. Please use manual token entry below.',
    };
  }

  if (name === 'NotReadableError' || name === 'TrackStartError') {
    return {
      kind: 'CAMERA_UNAVAILABLE',
      message:
        'Camera is currently unavailable or in use by another application. Please use manual token entry below.',
    };
  }

  if (name === 'UNSUPPORTED' || err?.message === 'UNSUPPORTED') {
    return {
      kind: 'UNSUPPORTED',
      message:
        'Camera scanning is not supported in this browser context. Please enter the verification token manually.',
    };
  }

  return {
    kind: 'CAMERA_ERROR',
    message: 'Unable to access camera scanner. Please enter the verification token manually below.',
  };
}
