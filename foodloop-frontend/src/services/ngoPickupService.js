import {
  NGO_PICKUP_ENDPOINTS,
  PICKUP_ENDPOINTS,
  PICKUP_STATUSES,
} from '../constants/apiConfig.js';
import { ApiClientError } from '../utils/errorUtils.js';
import {
  validatePickupReason,
  validateReschedulePickupForm,
  validateSchedulePickupForm,
} from '../utils/ngoPickupUtils.js';
import apiClient, { extractApiPayload } from './apiClient.js';

const VALID_PICKUP_STATUSES = new Set(Object.values(PICKUP_STATUSES));

function requireEntityId(id, label) {
  if (!id || typeof id !== 'string' || !id.trim()) {
    throw new ApiClientError({
      message: `${label} is required.`,
      status: 400,
    });
  }
  return id.trim();
}

function validatePickupResponseShape(data, responseStatus = 0) {
  if (!data || typeof data !== 'object' || !data.id || !data.status) {
    throw new ApiClientError({
      message: 'Unexpected pickup response format from server.',
      status: responseStatus,
    });
  }
  return data;
}

export async function schedulePickup(requestId, payload = {}, client = apiClient) {
  const safeRequestId = requireEntityId(requestId, 'Request ID');

  if (!payload || typeof payload !== 'object') {
    throw new ApiClientError({
      message: 'Schedule pickup payload is required.',
      status: 400,
    });
  }

  const validation = validateSchedulePickupForm(payload);
  if (!validation.valid) {
    const firstMessage = Object.values(validation.fieldErrors)[0];
    throw new ApiClientError({
      message: firstMessage || 'Invalid schedule pickup input.',
      status: 400,
      data: validation.fieldErrors,
    });
  }

  const response = await client.post(
    NGO_PICKUP_ENDPOINTS.SCHEDULE(safeRequestId),
    validation.payload,
  );
  const data = extractApiPayload(response);
  return validatePickupResponseShape(data, response?.status || 0);
}

export async function getMyNgoPickups(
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

  const response = await client.get(NGO_PICKUP_ENDPOINTS.MY, { params });
  const payload = extractApiPayload(response);

  if (!payload || typeof payload !== 'object' || !Array.isArray(payload.content)) {
    throw new ApiClientError({
      message: 'Unexpected NGO pickups response format from server.',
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

export async function getPickupById(pickupId, client = apiClient) {
  const safePickupId = requireEntityId(pickupId, 'Pickup ID');
  const response = await client.get(PICKUP_ENDPOINTS.BY_ID(safePickupId));
  const data = extractApiPayload(response);
  return validatePickupResponseShape(data, response?.status || 0);
}

export async function reschedulePickup(pickupId, payload = {}, client = apiClient) {
  const safePickupId = requireEntityId(pickupId, 'Pickup ID');

  if (!payload || typeof payload !== 'object') {
    throw new ApiClientError({
      message: 'Reschedule pickup payload is required.',
      status: 400,
    });
  }

  const validation = validateReschedulePickupForm(payload);
  if (!validation.valid) {
    const firstMessage = Object.values(validation.fieldErrors)[0];
    throw new ApiClientError({
      message: firstMessage || 'Invalid reschedule pickup input.',
      status: 400,
      data: validation.fieldErrors,
    });
  }

  const response = await client.patch(
    PICKUP_ENDPOINTS.RESCHEDULE(safePickupId),
    validation.payload,
  );
  const data = extractApiPayload(response);
  return validatePickupResponseShape(data, response?.status || 0);
}

export async function startPickup(pickupId, client = apiClient) {
  const safePickupId = requireEntityId(pickupId, 'Pickup ID');
  const response = await client.patch(PICKUP_ENDPOINTS.START(safePickupId));
  const data = extractApiPayload(response);
  return validatePickupResponseShape(data, response?.status || 0);
}

export async function cancelPickup(pickupId, payload = {}, client = apiClient) {
  const safePickupId = requireEntityId(pickupId, 'Pickup ID');
  const check = validatePickupReason(payload?.reason);
  if (!check.valid) {
    throw new ApiClientError({
      message: check.error,
      status: 400,
      data: { reason: check.error },
    });
  }

  const response = await client.patch(PICKUP_ENDPOINTS.CANCEL(safePickupId), {
    reason: check.normalizedReason,
  });
  const data = extractApiPayload(response);
  return validatePickupResponseShape(data, response?.status || 0);
}

export async function failPickup(pickupId, payload = {}, client = apiClient) {
  const safePickupId = requireEntityId(pickupId, 'Pickup ID');
  const check = validatePickupReason(payload?.reason);
  if (!check.valid) {
    throw new ApiClientError({
      message: check.error,
      status: 400,
      data: { reason: check.error },
    });
  }

  const response = await client.patch(PICKUP_ENDPOINTS.FAIL(safePickupId), {
    reason: check.normalizedReason,
  });
  const data = extractApiPayload(response);
  return validatePickupResponseShape(data, response?.status || 0);
}
