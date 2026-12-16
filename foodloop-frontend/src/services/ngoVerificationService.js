import { NGO_PICKUP_ENDPOINTS } from '../constants/apiConfig.js';
import { ApiClientError } from '../utils/errorUtils.js';
import {
  isVerificationResponseValid,
  validateVerificationToken,
} from '../utils/ngoVerificationUtils.js';
import apiClient, { extractApiPayload } from './apiClient.js';

export async function verifyCollection(verificationToken, client = apiClient) {
  const validation = validateVerificationToken(verificationToken);
  if (!validation.valid) {
    throw new ApiClientError({
      message: validation.error,
      status: 400,
      data: { verificationToken: validation.error },
    });
  }

  // Never send pickupId, userId, or organisationId; backend resolves pickup from token hash
  const response = await client.post(NGO_PICKUP_ENDPOINTS.VERIFY_COLLECTION, {
    verificationToken: validation.normalizedToken,
  });

  const data = extractApiPayload(response);
  if (!isVerificationResponseValid(data)) {
    throw new ApiClientError({
      message: 'Unexpected collection verification response format from server.',
      status: response?.status || 0,
    });
  }

  return data;
}
