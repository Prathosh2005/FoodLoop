import {
  ORGANISATION_VERIFICATION_STATUSES,
  PICKUP_STATUSES,
} from '../constants/apiConfig.js';
import {
  formatDisplayDateTime,
  parseLocalDateTime,
} from './donationUtils.js';
import { classifyPickupError, validatePickupReason } from './ngoPickupUtils.js';

export const QR_SECURITY_NOTICE =
  'The QR token is a temporary, single-use collection credential. Show it to the collecting NGO at the collection site. Do not save, share or reuse it.';

export const PROVIDER_PICKUP_STATUS_META = Object.freeze({
  [PICKUP_STATUSES.SCHEDULED]: {
    label: 'Scheduled',
    variant: 'warning',
    description: 'Awaiting your confirmation before collection can proceed.',
  },
  [PICKUP_STATUSES.CONFIRMED]: {
    label: 'Confirmed',
    variant: 'brand',
    description: 'Confirmed — waiting for the NGO to arrive and start collection.',
  },
  [PICKUP_STATUSES.IN_PROGRESS]: {
    label: 'In Progress',
    variant: 'brand',
    description: 'NGO started collection — generate a verification QR code on site.',
  },
  [PICKUP_STATUSES.COMPLETED]: {
    label: 'Completed',
    variant: 'success',
    description: 'Collection verified via QR code.',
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

export function getProviderPickupStatusMeta(status) {
  return (
    PROVIDER_PICKUP_STATUS_META[status] || {
      label: status || 'Unknown',
      variant: 'neutral',
      description: 'Pickup status unavailable.',
    }
  );
}

export function shouldFetchProviderPickups(verificationStatus) {
  return verificationStatus === ORGANISATION_VERIFICATION_STATUSES.VERIFIED;
}

export function canConfirmProviderPickup(pickup, verificationStatus) {
  return Boolean(
    verificationStatus === ORGANISATION_VERIFICATION_STATUSES.VERIFIED &&
      pickup &&
      pickup.status === PICKUP_STATUSES.SCHEDULED,
  );
}

export function canGenerateVerificationQr(pickup, verificationStatus) {
  return Boolean(
    verificationStatus === ORGANISATION_VERIFICATION_STATUSES.VERIFIED &&
      pickup &&
      pickup.status === PICKUP_STATUSES.IN_PROGRESS,
  );
}

export function canCancelProviderPickup(pickup, verificationStatus) {
  return Boolean(
    verificationStatus === ORGANISATION_VERIFICATION_STATUSES.VERIFIED &&
      pickup &&
      (pickup.status === PICKUP_STATUSES.SCHEDULED ||
        pickup.status === PICKUP_STATUSES.CONFIRMED),
  );
}

export function canFailProviderPickup(pickup, verificationStatus) {
  return Boolean(
    verificationStatus === ORGANISATION_VERIFICATION_STATUSES.VERIFIED &&
      pickup &&
      (pickup.status === PICKUP_STATUSES.SCHEDULED ||
        pickup.status === PICKUP_STATUSES.CONFIRMED ||
        pickup.status === PICKUP_STATUSES.IN_PROGRESS),
  );
}

export function validateProviderPickupReason(reason) {
  return validatePickupReason(reason);
}

export function classifyProviderPickupError(error) {
  const base = classifyPickupError(error);
  if (base.status === 403 && !error?.response?.data?.message) {
    return {
      ...base,
      message:
        'Access denied. Only verified PROVIDER organisations can manage incoming pickups or generate QR tokens.',
    };
  }
  return base;
}

export function shouldRefreshOnQrModalClose(closePayload) {
  return Boolean(closePayload?.qrGenerated);
}

export function didPickupStatusChange(previousPickup, refreshedPickup) {
  if (!previousPickup || !refreshedPickup) {
    return false;
  }
  return Boolean(
    refreshedPickup.status && refreshedPickup.status !== previousPickup.status,
  );
}

export function formatQrExpiry(expiresAt) {
  return formatDisplayDateTime(expiresAt);
}

export function getQrRemainingTime(expiresAt, now = new Date()) {
  const expiryDate = parseLocalDateTime(expiresAt);
  if (!expiryDate) {
    return {
      isValid: false,
      isExpired: true,
      totalSeconds: 0,
      formatted: 'Expired',
    };
  }

  const diffMs = expiryDate.getTime() - now.getTime();
  if (diffMs <= 0) {
    return {
      isValid: true,
      isExpired: true,
      totalSeconds: 0,
      formatted: '00:00 (Expired)',
    };
  }

  const totalSeconds = Math.ceil(diffMs / 1000);
  const hours = Math.floor(totalSeconds / 3600);
  const minutes = Math.floor((totalSeconds % 3600) / 60);
  const seconds = totalSeconds % 60;
  const pad2 = (n) => String(n).padStart(2, '0');

  const formatted =
    hours > 0
      ? `${hours}:${pad2(minutes)}:${pad2(seconds)}`
      : `${pad2(minutes)}:${pad2(seconds)}`;

  return {
    isValid: true,
    isExpired: false,
    totalSeconds,
    formatted,
  };
}
