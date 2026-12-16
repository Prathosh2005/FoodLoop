import {
  PICKUP_ENDPOINTS,
  PICKUP_STATUSES,
  PROVIDER_PICKUP_ENDPOINTS,
} from '../constants/apiConfig.js';
import { ApiClientError } from '../utils/errorUtils.js';
import { validateProviderPickupReason } from '../utils/providerPickupUtils.js';
import apiClient, { extractApiPayload } from './apiClient.js';

const VALID_PICKUP_STATUSES = new Set(Object.values(PICKUP_STATUSES));

function requirePickupId(pickupId) {
  if (!pickupId || typeof pickupId !== 'string' || !pickupId.trim()) {
    throw new ApiClientError({
      message: 'Pickup ID is required.',
      status: 400,
    });
  }
  return pickupId.trim();
}

function validatePickupResponse(data, responseStatus = 0) {
  if (!data || typeof data !== 'object' || !data.id || !data.status) {
    throw new ApiClientError({
      message: 'Unexpected pickup response format from server.',
      status: responseStatus,
    });
  }
  return data;
}

export function validateGenerateQrResponse(data, responseStatus = 0) {
  if (
    !data ||
    typeof data !== 'object' ||
    !data.pickupId ||
    typeof data.verificationToken !== 'string' ||
    !data.verificationToken.trim() ||
    !data.expiresAt ||
    typeof data.expirationMinutes !== 'number' ||
    data.expirationMinutes <= 0 ||
    !data.pickupStatus
  ) {
    throw new ApiClientError({
      message: 'Unexpected verification QR response format from server.',
      status: responseStatus,
    });
  }
  return data;
}

export async function getMyProviderPickups(
  { status, page = 0, size = 20 } = {},
  client = apiClient,
) {
  if (!Number.isInteger(page) || page < 0) {
    throw new ApiClientError({
      message: 'Page index must be a non-negative integer.',
      status: 400,
    });
  }
  if (!Number.isInteger(size) || size < 1 || size > 50) {
    throw new ApiClientError({
      message: 'Page size must be between 1 and 50.',
      status: 400,
    });
  }

  const params = { page, size };
  if (status !== undefined && status !== null && String(status).trim() !== '') {
    const normalizedStatus = String(status).trim();
    if (!VALID_PICKUP_STATUSES.has(normalizedStatus)) {
      throw new ApiClientError({
        message: `Unsupported pickup status filter: ${normalizedStatus}`,
        status: 400,
      });
    }
    params.status = normalizedStatus;
  }

  const response = await client.get(PROVIDER_PICKUP_ENDPOINTS.MY, { params });
  const payload = extractApiPayload(response);

  if (!payload || typeof payload !== 'object' || !Array.isArray(payload.content)) {
    throw new ApiClientError({
      message: 'Unexpected provider pickups response format from server.',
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

export async function getProviderPickupById(pickupId, client = apiClient) {
  const safeId = requirePickupId(pickupId);
  const response = await client.get(PICKUP_ENDPOINTS.BY_ID(safeId));
  return validatePickupResponse(extractApiPayload(response), response?.status || 0);
}

export async function confirmPickup(pickupId, client = apiClient) {
  const safeId = requirePickupId(pickupId);
  const response = await client.patch(PROVIDER_PICKUP_ENDPOINTS.CONFIRM(safeId));
  return validatePickupResponse(extractApiPayload(response), response?.status || 0);
}

export async function generateVerificationQr(pickupId, client = apiClient) {
  const safeId = requirePickupId(pickupId);
  const response = await client.post(PROVIDER_PICKUP_ENDPOINTS.GENERATE_QR(safeId));
  return validateGenerateQrResponse(extractApiPayload(response), response?.status || 0);
}

export async function cancelProviderPickup(pickupId, payload = {}, client = apiClient) {
  const safeId = requirePickupId(pickupId);
  const check = validateProviderPickupReason(payload?.reason);
  if (!check.valid) {
    throw new ApiClientError({
      message: check.error,
      status: 400,
      data: { reason: check.error },
    });
  }
  const response = await client.patch(PICKUP_ENDPOINTS.CANCEL(safeId), {
    reason: check.normalizedReason,
  });
  return validatePickupResponse(extractApiPayload(response), response?.status || 0);
}

export async function failProviderPickup(pickupId, payload = {}, client = apiClient) {
  const safeId = requirePickupId(pickupId);
  const check = validateProviderPickupReason(payload?.reason);
  if (!check.valid) {
    throw new ApiClientError({
      message: check.error,
      status: 400,
      data: { reason: check.error },
    });
  }
  const response = await client.patch(PICKUP_ENDPOINTS.FAIL(safeId), {
    reason: check.normalizedReason,
  });
  return validatePickupResponse(extractApiPayload(response), response?.status || 0);
}
