import { ORGANISATION_VERIFICATION_STATUSES } from '../../constants/apiConfig.js';

function normalizeReason(reason) {
  if (typeof reason !== 'string') {
    return null;
  }
  const trimmed = reason.trim();
  return trimmed || null;
}

/**
 * Computes verification banner content when an organisation is not VERIFIED.
 * Returns {@code null} when verified or when status is absent, ensuring stale
 * rejection messages are never surfaced for verified organisations.
 */
export function getVerificationBannerState(status, reviewReason = null) {
  if (!status || status === ORGANISATION_VERIFICATION_STATUSES.VERIFIED) {
    return null;
  }

  if (status === ORGANISATION_VERIFICATION_STATUSES.PENDING) {
    return {
      status,
      tone: 'warning',
      title: 'Organisation Verification Pending',
      message:
        'Your organisation registration is awaiting platform review. Operational actions such as publishing donations, requesting food, scheduling pickups, QR verification, and impact analytics remain restricted until verification is approved.',
      reviewReason: null,
    };
  }

  if (status === ORGANISATION_VERIFICATION_STATUSES.REJECTED) {
    return {
      status,
      tone: 'danger',
      title: 'Organisation Verification Rejected',
      message:
        'Your organisation verification was rejected. Operational food rescue features remain unavailable until the verification issue is resolved with a platform administrator.',
      reviewReason: normalizeReason(reviewReason),
    };
  }

  if (status === ORGANISATION_VERIFICATION_STATUSES.SUSPENDED) {
    return {
      status,
      tone: 'danger',
      title: 'Organisation Account Suspended',
      message:
        'Your organisation is currently suspended. Operational actions are disabled until an administrator restores verified status.',
      reviewReason: normalizeReason(reviewReason),
    };
  }

  return {
    status,
    tone: 'warning',
    title: 'Verification Required',
    message:
      'Your organisation is not currently verified. Operational features remain restricted until verification is completed.',
    reviewReason: null,
  };
}
