import {
  ANALYTICS_ENDPOINTS,
  ORGANISATION_VERIFICATION_STATUSES,
} from '../constants/apiConfig.js';
import { validateTrendDateRange } from '../utils/analyticsUtils.js';
import { ApiClientError } from '../utils/errorUtils.js';
import apiClient, { extractApiPayload } from './apiClient.js';

export function shouldFetchAnalyticsOverview(verificationStatus) {
  return verificationStatus === ORGANISATION_VERIFICATION_STATUSES.VERIFIED;
}

export async function getMyImpactOverview(client = apiClient) {
  const response = await client.get(ANALYTICS_ENDPOINTS.OVERVIEW);
  const payload = extractApiPayload(response);
  if (!payload || typeof payload !== 'object') {
    throw new ApiClientError({
      message: 'Unexpected impact overview response format from server.',
      status: response?.status || 0,
    });
  }
  return payload;
}

export async function getMyCategoryBreakdown(client = apiClient) {
  const response = await client.get(ANALYTICS_ENDPOINTS.CATEGORY_BREAKDOWN);
  const payload = extractApiPayload(response);
  if (!payload || typeof payload !== 'object' || !Array.isArray(payload.categories)) {
    throw new ApiClientError({
      message: 'Unexpected category breakdown response format from server.',
      status: response?.status || 0,
    });
  }
  return payload;
}

export async function getMyTrends({ from, to } = {}, client = apiClient) {
  const validation = validateTrendDateRange({ from, to });
  if (!validation.valid) {
    const firstError = Object.values(validation.fieldErrors)[0];
    throw new ApiClientError({
      message: firstError || 'Invalid trend date range.',
      status: 400,
      data: validation.fieldErrors,
    });
  }

  const params = {};
  if (validation.normalizedFrom) {
    params.from = validation.normalizedFrom;
  }
  if (validation.normalizedTo) {
    params.to = validation.normalizedTo;
  }

  const response = await client.get(ANALYTICS_ENDPOINTS.TRENDS, { params });
  const payload = extractApiPayload(response);
  if (!payload || typeof payload !== 'object' || !Array.isArray(payload.trends)) {
    throw new ApiClientError({
      message: 'Unexpected impact trends response format from server.',
      status: response?.status || 0,
    });
  }
  return payload;
}
