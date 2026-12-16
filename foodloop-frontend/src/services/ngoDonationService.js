import { NGO_DONATION_ENDPOINTS } from '../constants/apiConfig.js';
import { ApiClientError } from '../utils/errorUtils.js';
import {
  buildDiscoveryQueryParams,
  validateDiscoveryFilters,
} from '../utils/ngoDiscoveryUtils.js';
import apiClient, { extractApiPayload } from './apiClient.js';

function requireDonationId(id) {
  if (!id || typeof id !== 'string' || !id.trim()) {
    throw new ApiClientError({
      message: 'Donation ID is required.',
      status: 400,
    });
  }
  return id.trim();
}

export async function browseAvailableDonations(
  {
    category,
    keyword,
    minQuantity,
    availableBefore,
    page = 0,
    size = 10,
    sortBy,
    sortDirection,
  } = {},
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

  const filterCandidate = {
    category,
    keyword,
    minQuantity,
    availableBefore,
    sortBy,
    sortDirection,
  };
  const fieldErrors = validateDiscoveryFilters(filterCandidate);
  if (Object.keys(fieldErrors).length > 0) {
    const firstMessage = Object.values(fieldErrors)[0];
    throw new ApiClientError({
      message: firstMessage,
      status: 400,
      data: fieldErrors,
    });
  }

  const params = buildDiscoveryQueryParams(filterCandidate, { page, size });
  const response = await client.get(NGO_DONATION_ENDPOINTS.DISCOVER, { params });
  const payload = extractApiPayload(response);

  if (!payload || typeof payload !== 'object' || !Array.isArray(payload.content)) {
    throw new ApiClientError({
      message: 'Unexpected donation discovery response format from server.',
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

export async function getDiscoverableDonationById(donationId, client = apiClient) {
  const safeId = requireDonationId(donationId);
  const response = await client.get(NGO_DONATION_ENDPOINTS.BY_ID(safeId));
  return extractApiPayload(response);
}
