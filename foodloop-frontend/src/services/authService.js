import { AUTH_ENDPOINTS } from '../constants/apiConfig.js';
import apiClient, { extractApiPayload } from './apiClient.js';

export { extractApiPayload };

export async function registerOrganisation(payload, client = apiClient) {
  const response = await client.post(AUTH_ENDPOINTS.REGISTER, payload);
  return extractApiPayload(response);
}

export async function loginUser(credentials, client = apiClient) {
  const response = await client.post(AUTH_ENDPOINTS.LOGIN, credentials);
  return extractApiPayload(response);
}

export async function fetchCurrentUser(client = apiClient) {
  const response = await client.get(AUTH_ENDPOINTS.ME);
  return extractApiPayload(response);
}
