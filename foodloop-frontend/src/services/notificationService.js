import {
  MAX_NOTIFICATION_PAGE_SIZE,
  NOTIFICATION_DEFAULT_PAGE_SIZE,
  NOTIFICATION_ENDPOINTS,
} from '../constants/apiConfig.js';
import { ApiClientError } from '../utils/errorUtils.js';
import apiClient, { extractApiPayload } from './apiClient.js';

function requireNotificationId(notificationId) {
  if (!notificationId || typeof notificationId !== 'string' || !notificationId.trim()) {
    throw new ApiClientError({
      message: 'Notification ID is required.',
      status: 400,
    });
  }
  return notificationId.trim();
}

export async function getMyNotifications(
  { read, page = 0, size = NOTIFICATION_DEFAULT_PAGE_SIZE } = {},
  client = apiClient,
) {
  if (!Number.isInteger(page) || page < 0) {
    throw new ApiClientError({
      message: 'Page index must be a non-negative integer.',
      status: 400,
    });
  }

  if (!Number.isInteger(size) || size < 1 || size > MAX_NOTIFICATION_PAGE_SIZE) {
    throw new ApiClientError({
      message: `Page size must be between 1 and ${MAX_NOTIFICATION_PAGE_SIZE}.`,
      status: 400,
    });
  }

  const params = { page, size };
  if (read !== undefined && read !== null && read !== '') {
    if (typeof read !== 'boolean') {
      throw new ApiClientError({
        message: 'Read filter must be a boolean value.',
        status: 400,
      });
    }
    params.read = read;
  }

  const response = await client.get(NOTIFICATION_ENDPOINTS.MY, { params });
  const payload = extractApiPayload(response);

  if (!payload || typeof payload !== 'object' || !Array.isArray(payload.content)) {
    throw new ApiClientError({
      message: 'Unexpected notifications response format from server.',
      status: response?.status || 0,
    });
  }

  return {
    content: payload.content,
    page: Number.isInteger(payload.page) ? payload.page : page,
    size: Number.isInteger(payload.size) ? payload.size : size,
    totalElements:
      typeof payload.totalElements === 'number' ? payload.totalElements : payload.content.length,
    totalPages: Number.isInteger(payload.totalPages) ? payload.totalPages : 0,
    first: Boolean(payload.first),
    last: Boolean(payload.last),
    empty: Boolean(payload.empty),
  };
}

export async function getMyUnreadCount(client = apiClient) {
  const response = await client.get(NOTIFICATION_ENDPOINTS.UNREAD_COUNT);
  const payload = extractApiPayload(response);

  if (
    !payload ||
    typeof payload !== 'object' ||
    typeof payload.unreadCount !== 'number' ||
    Number.isNaN(payload.unreadCount) ||
    payload.unreadCount < 0
  ) {
    throw new ApiClientError({
      message: 'Unexpected unread notification count format from server.',
      status: response?.status || 0,
    });
  }

  return payload.unreadCount;
}

export async function markNotificationAsRead(notificationId, client = apiClient) {
  const safeId = requireNotificationId(notificationId);
  const response = await client.patch(NOTIFICATION_ENDPOINTS.MARK_READ(safeId));
  const payload = extractApiPayload(response);

  if (!payload || typeof payload !== 'object' || !payload.id) {
    throw new ApiClientError({
      message: 'Unexpected notification update response format from server.',
      status: response?.status || 0,
    });
  }

  return payload;
}

export async function markAllNotificationsAsRead(client = apiClient) {
  const response = await client.patch(NOTIFICATION_ENDPOINTS.READ_ALL);
  const payload = extractApiPayload(response);

  if (
    !payload ||
    typeof payload !== 'object' ||
    typeof payload.updatedCount !== 'number' ||
    Number.isNaN(payload.updatedCount)
  ) {
    throw new ApiClientError({
      message: 'Unexpected mark-all-read response format from server.',
      status: response?.status || 0,
    });
  }

  return payload;
}
