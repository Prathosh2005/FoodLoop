import {
  DONATION_REQUEST_STATUSES,
  NGO_REQUEST_ENDPOINTS,
} from '../constants/apiConfig.js';
import { ApiClientError } from '../utils/errorUtils.js';
import { validateNgoRequestForm } from '../utils/ngoRequestUtils.js';
import apiClient, { extractApiPayload } from './apiClient.js';

const VALID_REQUEST_STATUSES = new Set(Object.values(DONATION_REQUEST_STATUSES));

function requireId(id, label) {
  if (!id || typeof id !== 'string' || !id.trim()) {
    throw new ApiClientError({
      message: `${label} is required.`,
      status: 400,
    });
  }
  return id.trim();
}

function validateDonationRequestResponseShape(data, responseStatus = 0) {
  if (!data || typeof data !== 'object' || !data.id || !data.status) {
    throw new ApiClientError({
      message: 'Unexpected donation request response format from server.',
      status: responseStatus,
    });
  }
  return data;
}

export async function submitDonationRequest(
  donationId,
  request = {},
  client = apiClient,
) {
  const safeDonationId = requireId(donationId, 'Donation ID');

  if (!request || typeof request !== 'object') {
    throw new ApiClientError({
      message: 'Donation request payload is required.',
      status: 400,
    });
  }

  const validation = validateNgoRequestForm({
    requestedQuantity: request.requestedQuantity,
    quantityUnit: request.quantityUnit,
    message: request.message,
  });

  if (!validation.valid) {
    const firstMessage = Object.values(validation.fieldErrors)[0];
    throw new ApiClientError({
      message: firstMessage || 'Invalid donation request values.',
      status: 400,
      data: validation.fieldErrors,
    });
  }

  // Only send contract-defined fields (never userId / organisationId)
  const payload = {
    requestedQuantity: validation.payload.requestedQuantity,
    quantityUnit: validation.payload.quantityUnit,
    message: validation.payload.message,
  };

  const response = await client.post(
    NGO_REQUEST_ENDPOINTS.SUBMIT(safeDonationId),
    payload,
  );
  const data = extractApiPayload(response);
  return validateDonationRequestResponseShape(data, response?.status || 0);
}

export async function getMyDonationRequests(
  { status, page = 0, size = 10 } = {},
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
    if (!VALID_REQUEST_STATUSES.has(normalizedStatus)) {
      throw new ApiClientError({
        message: `Unsupported request status filter: ${normalizedStatus}`,
        status: 400,
      });
    }
    params.status = normalizedStatus;
  }

  const response = await client.get(NGO_REQUEST_ENDPOINTS.MY, { params });
  const payload = extractApiPayload(response);

  if (!payload || typeof payload !== 'object' || !Array.isArray(payload.content)) {
    throw new ApiClientError({
      message: 'Unexpected donation request history response format from server.',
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

export async function getMyDonationRequestById(requestId, client = apiClient) {
  const safeRequestId = requireId(requestId, 'Request ID');
  const response = await client.get(NGO_REQUEST_ENDPOINTS.BY_ID(safeRequestId));
  const data = extractApiPayload(response);
  return validateDonationRequestResponseShape(data, response?.status || 0);
}

export async function cancelMyDonationRequest(requestId, client = apiClient) {
  const safeRequestId = requireId(requestId, 'Request ID');
  const response = await client.patch(NGO_REQUEST_ENDPOINTS.CANCEL(safeRequestId));
  const data = extractApiPayload(response);
  return validateDonationRequestResponseShape(data, response?.status || 0);
}
