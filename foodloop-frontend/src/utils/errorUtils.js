/**
 * Normalizes Axios and FoodLoop backend ApiResponse errors into a consistent structure.
 */
export class ApiClientError extends Error {
  constructor({
    message,
    status = 0,
    data = null,
    isNetworkError = false,
    requestUrl = '',
    originalError = null,
  }) {
    super(message);
    this.name = 'ApiClientError';
    this.status = status;
    this.data = data;
    this.isNetworkError = isNetworkError;
    this.requestUrl = requestUrl;
    this.originalError = originalError;
  }
}

export function normalizeApiError(error) {
  if (error instanceof ApiClientError) {
    return error;
  }

  const requestUrl = error?.config?.url || '';

  if (error?.response) {
    const { status, data } = error.response;
    let fallbackMessage = 'An unexpected server error occurred. Please try again.';
    if (status === 401) {
      fallbackMessage = 'Authentication required. Please sign in again.';
    } else if (status === 403) {
      fallbackMessage = 'You do not have permission to perform this action.';
    } else if (status === 409) {
      fallbackMessage = 'A conflicting record already exists.';
    }

    const message =
      (typeof data?.message === 'string' && data.message.trim()) ||
      fallbackMessage;

    const fieldErrors =
      data?.data && typeof data.data === 'object' && !Array.isArray(data.data)
        ? data.data
        : null;

    return new ApiClientError({
      message,
      status,
      data: fieldErrors,
      isNetworkError: false,
      requestUrl,
      originalError: error,
    });
  }

  if (error?.request) {
    return new ApiClientError({
      message: 'Unable to reach the FoodLoop server. Please verify your connection.',
      status: 0,
      data: null,
      isNetworkError: true,
      requestUrl,
      originalError: error,
    });
  }

  return new ApiClientError({
    message: error?.message || 'An unexpected error occurred.',
    status: 0,
    data: null,
    isNetworkError: false,
    requestUrl,
    originalError: error,
  });
}

/**
 * Extracts safe UI global error message and field-level validation map from a normalized error.
 */
export function extractFormErrors(error) {
  const normalized = normalizeApiError(error);
  const fieldErrors =
    normalized.status === 400 && normalized.data && typeof normalized.data === 'object'
      ? normalized.data
      : {};

  return {
    message: normalized.message,
    status: normalized.status,
    isNetworkError: normalized.isNetworkError,
    fieldErrors,
  };
}
