import axios from 'axios';
import { API_BASE_URL, API_TIMEOUT_MS } from '../constants/apiConfig.js';
import { ApiClientError, normalizeApiError } from '../utils/errorUtils.js';

let tokenProvider = null;
let unauthorizedHandler = null;

/**
 * Registers a callback that supplies the current bearer token for protected requests.
 * Keeps token storage decoupled from the HTTP layer.
 */
export function setAuthTokenProvider(provider) {
  tokenProvider = typeof provider === 'function' ? provider : null;
}

/**
 * Registers a callback invoked when the backend responds with HTTP 401.
 */
export function setUnauthorizedHandler(handler) {
  unauthorizedHandler = typeof handler === 'function' ? handler : null;
}

const apiClient = axios.create({
  baseURL: API_BASE_URL,
  timeout: API_TIMEOUT_MS,
  headers: {
    'Content-Type': 'application/json',
    Accept: 'application/json',
  },
});

apiClient.interceptors.request.use(
  (config) => {
    const token = tokenProvider ? tokenProvider() : null;
    if (token) {
      config.headers = config.headers || {};
      config.headers.Authorization = `Bearer ${token}`;
    }
    return config;
  },
  (error) => Promise.reject(normalizeApiError(error)),
);

apiClient.interceptors.response.use(
  (response) => response,
  (error) => {
    const normalizedError = normalizeApiError(error);
    if (normalizedError.status === 401 && unauthorizedHandler) {
      unauthorizedHandler(normalizedError);
    }
    return Promise.reject(normalizedError);
  },
);

export function unwrapApiResponse(response) {
  return response?.data;
}

/**
 * Unwraps the FoodLoop {@code ApiResponse<T>} envelope ({@code response.data.data}).
 */
export function extractApiPayload(axiosResponse) {
  const envelope = axiosResponse?.data;
  if (!envelope || typeof envelope !== 'object') {
    throw new ApiClientError({
      message: 'Received an unexpected empty response from the server.',
      status: axiosResponse?.status || 0,
    });
  }
  if (envelope.success === false) {
    throw new ApiClientError({
      message: envelope.message || 'Request failed.',
      status: axiosResponse?.status || 0,
      data: envelope.data ?? null,
    });
  }
  return envelope.data;
}

export default apiClient;
