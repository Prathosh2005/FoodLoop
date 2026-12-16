import { DONATION_ENDPOINTS } from '../constants/apiConfig.js';
import { ApiClientError } from '../utils/errorUtils.js';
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

export async function getMyDonations(client = apiClient) {
  const response = await client.get(DONATION_ENDPOINTS.MY);
  const payload = extractApiPayload(response);
  if (!Array.isArray(payload)) {
    throw new ApiClientError({
      message: 'Unexpected donations response format from server.',
      status: response?.status || 0,
    });
  }
  return payload;
}

export async function getDonationById(id, client = apiClient) {
  const donationId = requireDonationId(id);
  const response = await client.get(DONATION_ENDPOINTS.BY_ID(donationId));
  return extractApiPayload(response);
}

export async function createDonation(payload, client = apiClient) {
  const response = await client.post(DONATION_ENDPOINTS.BASE, payload);
  return extractApiPayload(response);
}

export async function updateDonation(id, payload, client = apiClient) {
  const donationId = requireDonationId(id);
  const response = await client.put(DONATION_ENDPOINTS.BY_ID(donationId), payload);
  return extractApiPayload(response);
}

export async function publishDonation(id, client = apiClient) {
  const donationId = requireDonationId(id);
  const response = await client.patch(DONATION_ENDPOINTS.PUBLISH(donationId));
  return extractApiPayload(response);
}

export async function cancelDonation(id, client = apiClient) {
  const donationId = requireDonationId(id);
  const response = await client.patch(DONATION_ENDPOINTS.CANCEL(donationId));
  return extractApiPayload(response);
}
