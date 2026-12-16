import {
  NOTIFICATION_ENTITY_TYPES,
  NOTIFICATION_TYPES,
  ORGANISATION_TYPES,
} from '../constants/apiConfig.js';
import { normalizeApiError } from './errorUtils.js';

export const NOTIFICATION_READ_FILTER_VALUES = Object.freeze({
  ALL: 'all',
  UNREAD: 'unread',
  READ: 'read',
});

export const NOTIFICATION_FILTER_OPTIONS = Object.freeze([
  { value: NOTIFICATION_READ_FILTER_VALUES.ALL, label: 'All Notifications' },
  { value: NOTIFICATION_READ_FILTER_VALUES.UNREAD, label: 'Unread Only' },
  { value: NOTIFICATION_READ_FILTER_VALUES.READ, label: 'Read Only' },
]);

export const NOTIFICATION_TYPE_META = Object.freeze({
  [NOTIFICATION_TYPES.DONATION_CANCELLED]: {
    label: 'Donation Cancelled',
    variant: 'danger',
  },
  [NOTIFICATION_TYPES.DONATION_REQUEST_CREATED]: {
    label: 'Request Received',
    variant: 'brand',
  },
  [NOTIFICATION_TYPES.DONATION_REQUEST_APPROVED]: {
    label: 'Request Approved',
    variant: 'success',
  },
  [NOTIFICATION_TYPES.DONATION_REQUEST_REJECTED]: {
    label: 'Request Rejected',
    variant: 'danger',
  },
  [NOTIFICATION_TYPES.DONATION_REQUEST_CANCELLED]: {
    label: 'Request Cancelled',
    variant: 'neutral',
  },
  [NOTIFICATION_TYPES.PICKUP_SCHEDULED]: {
    label: 'Pickup Scheduled',
    variant: 'brand',
  },
  [NOTIFICATION_TYPES.PICKUP_CONFIRMED]: {
    label: 'Pickup Confirmed',
    variant: 'success',
  },
  [NOTIFICATION_TYPES.PICKUP_RESCHEDULED]: {
    label: 'Pickup Rescheduled',
    variant: 'warning',
  },
  [NOTIFICATION_TYPES.PICKUP_STARTED]: {
    label: 'Pickup Started',
    variant: 'brand',
  },
  [NOTIFICATION_TYPES.PICKUP_CANCELLED]: {
    label: 'Pickup Cancelled',
    variant: 'danger',
  },
  [NOTIFICATION_TYPES.PICKUP_FAILED]: {
    label: 'Pickup Failed',
    variant: 'danger',
  },
  [NOTIFICATION_TYPES.PICKUP_COMPLETED]: {
    label: 'Collection Verified',
    variant: 'success',
  },
  [NOTIFICATION_TYPES.ORGANISATION_VERIFIED]: {
    label: 'Organisation Verified',
    variant: 'success',
  },
  [NOTIFICATION_TYPES.ORGANISATION_REJECTED]: {
    label: 'Organisation Rejected',
    variant: 'danger',
  },
});

export function getNotificationTypeMeta(type) {
  return (
    NOTIFICATION_TYPE_META[type] || {
      label: type || 'Notification',
      variant: 'neutral',
    }
  );
}

export function resolveNotificationReadParam(filterValue) {
  if (filterValue === NOTIFICATION_READ_FILTER_VALUES.UNREAD) {
    return false;
  }
  if (filterValue === NOTIFICATION_READ_FILTER_VALUES.READ) {
    return true;
  }
  return undefined;
}

export function formatUnreadBadgeCount(count) {
  if (typeof count !== 'number' || Number.isNaN(count) || count <= 0) {
    return '';
  }
  return count > 99 ? '99+' : String(count);
}

export function applyNotificationReadUpdate(pageState, updatedNotification) {
  if (!pageState || !Array.isArray(pageState.content) || !updatedNotification?.id) {
    return pageState;
  }
  return {
    ...pageState,
    content: pageState.content.map((item) =>
      item.id === updatedNotification.id ? { ...item, ...updatedNotification, read: true } : item,
    ),
  };
}

export function applyMarkAllReadToPage(pageState, readAtTimestamp = null) {
  if (!pageState || !Array.isArray(pageState.content)) {
    return pageState;
  }
  return {
    ...pageState,
    content: pageState.content.map((item) =>
      item.read
        ? item
        : {
            ...item,
            read: true,
            readAt: item.readAt || readAtTimestamp || item.readAt,
          },
    ),
  };
}

/**
 * Resolves a safe in-workspace tab target from notification entity metadata without
 * making unverified assumptions about route permissions.
 */
export function getNotificationWorkspaceTab(notification, organisationType) {
  const entityType = notification?.relatedEntityType;
  if (!entityType) {
    return null;
  }

  if (organisationType === ORGANISATION_TYPES.PROVIDER) {
    if (entityType === NOTIFICATION_ENTITY_TYPES.PICKUP) {
      return { tab: 'pickups', label: 'View Incoming Pickups' };
    }
    if (
      entityType === NOTIFICATION_ENTITY_TYPES.DONATION ||
      entityType === NOTIFICATION_ENTITY_TYPES.DONATION_REQUEST
    ) {
      return { tab: 'donations', label: 'View Donations' };
    }
  }

  if (organisationType === ORGANISATION_TYPES.NGO) {
    if (entityType === NOTIFICATION_ENTITY_TYPES.PICKUP) {
      return { tab: 'pickups', label: 'View My Pickups' };
    }
    if (entityType === NOTIFICATION_ENTITY_TYPES.DONATION_REQUEST) {
      return { tab: 'requests', label: 'View My Requests' };
    }
    if (entityType === NOTIFICATION_ENTITY_TYPES.DONATION) {
      return { tab: 'discover', label: 'View Surplus Discovery' };
    }
  }

  return null;
}

export function classifyNotificationError(error) {
  const normalized = normalizeApiError(error);
  return {
    ...normalized,
    isForbidden: normalized.status === 403,
    isNotFound: normalized.status === 404,
  };
}
