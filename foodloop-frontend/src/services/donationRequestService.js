import {
  DONATION_REQUEST_ENDPOINTS,
  DONATION_REQUEST_STATUSES,
  MAX_PROVIDER_RESPONSE_LENGTH,
} from '../constants/apiConfig.js';
import { ApiClientError } from '../utils/errorUtils.js';
import apiClient, { extractApiPayload } from './apiClient.js';

const VALID_REQUEST_STATUSES = new Set(Object.values(DONATION_REQUEST_STATUSES));

function requireEntityId(id, label) {
  if (!id || typeof id !== 'string' || !id.trim()) {
    throw new ApiClientError({
      message: `${label} is required.`,
      status: 400,
    });
  }
  return id.trim();
}

export function normalizeRejectReason(providerResponse) {
  if (providerResponse === undefined || providerResponse === null) {
    return null;
  }
  const text = String(providerResponse).trim();
  if (!text) {
    return null;
  }
  if (text.length > MAX_PROVIDER_RESPONSE_LENGTH) {
    const message = `Provider response cannot exceed ${MAX_PROVIDER_RESPONSE_LENGTH} characters.`;
    throw new ApiClientError({
      message,
      status: 400,
      data: { providerResponse: message },
    });
  }
  return text;
}

export async function getIncomingDonationRequests(
  donationId,
  { status, page = 0, size = 10 } = {},
  client = apiClient,
) {
  const safeDonationId = requireEntityId(donationId, 'Donation ID');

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
    if (!VALID_REQUEST_STATUSES.has(normalizedStatus)) {
      throw new ApiClientError({
        message: `Unsupported request status filter: ${normalizedStatus}`,
        status: 400,
      });
    }
    params.status = normalizedStatus;
  }

  const response = await client.get(DONATION_REQUEST_ENDPOINTS.FOR_DONATION(safeDonationId), {
    params,
  });
  const payload = extractApiPayload(response);

  if (!payload || typeof payload !== 'object' || !Array.isArray(payload.content)) {
    throw new ApiClientError({
      message: 'Unexpected incoming requests response format from server.',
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

export async function approveDonationRequest(requestId, client = apiClient) {
  const safeRequestId = requireEntityId(requestId, 'Request ID');
  const response = await client.patch(DONATION_REQUEST_ENDPOINTS.APPROVE(safeRequestId));
  return extractApiPayload(response);
}

export async function rejectDonationRequest(
  requestId,
  { providerResponse } = {},
  client = apiClient,
) {
  const safeRequestId = requireEntityId(requestId, 'Request ID');
  const normalizedReason = normalizeRejectReason(providerResponse);

  const response =
    normalizedReason !== null
      ? await client.patch(DONATION_REQUEST_ENDPOINTS.REJECT(safeRequestId), {
          providerResponse: normalizedReason,
        })
      : await client.patch(DONATION_REQUEST_ENDPOINTS.REJECT(safeRequestId));

  return extractApiPayload(response);
}
