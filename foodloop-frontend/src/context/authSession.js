import { AUTH_ENDPOINTS } from '../constants/apiConfig.js';
import { ApiClientError, normalizeApiError } from '../utils/errorUtils.js';
import { getToken, removeToken, setToken } from '../utils/tokenStorage.js';

export const EMPTY_SESSION = Object.freeze({
  user: null,
  organisation: null,
  userRole: null,
  organisationType: null,
  organisationVerificationStatus: null,
  reviewReason: null,
  isAuthenticated: false,
});

/**
 * Derives normalized AuthContext session state from a backend {@code CurrentUserResponse} payload.
 * Never infers {@code organisationType} from JWT role claims.
 */
export function deriveSessionFromProfile(profile) {
  const user = profile?.user ?? null;
  const organisation = profile?.organisation ?? null;
  const userRole = user?.role ?? null;
  const organisationType = organisation?.type ?? null;
  const organisationVerificationStatus =
    profile?.organisationVerificationStatus ?? organisation?.verificationStatus ?? null;
  const reviewReason =
    typeof profile?.reviewReason === 'string' && profile.reviewReason.trim()
      ? profile.reviewReason.trim()
      : null;

  if (!user || !userRole) {
    return EMPTY_SESSION;
  }

  return {
    user,
    organisation,
    userRole,
    organisationType,
    organisationVerificationStatus,
    reviewReason,
    isAuthenticated: true,
  };
}

/**
 * Determines whether an HTTP 401 error from {@code apiClient} should trigger session teardown.
 * Skips login/register credential failures, initialization checks, and duplicate handling.
 */
export function shouldHandleUnauthorizedResponse(
  error,
  {
    hasToken = false,
    isAuthenticated = false,
    isInitializing = false,
    isHandlingUnauthorized = false,
  } = {},
) {
  if (error?.status !== 401) {
    return false;
  }

  if (isInitializing || isHandlingUnauthorized) {
    return false;
  }

  const requestUrl = String(error?.requestUrl || '');
  if (/\/auth\/(login|register)(\?|$)/i.test(requestUrl)) {
    return false;
  }

  return Boolean(hasToken || isAuthenticated);
}

/**
 * Restores session on startup by validating any persisted token against {@code GET /api/auth/me}.
 * Only HTTP 401 clears the token as invalid; HTTP 403 is kept distinct from invalid-token errors.
 */
export async function restoreSessionFromStorage({ storage, fetchProfileFn }) {
  const token = getToken(storage);
  if (!token) {
    return { session: EMPTY_SESSION, tokenCleared: false, error: null };
  }

  try {
    const profile = await fetchProfileFn();
    const session = deriveSessionFromProfile(profile);
    if (!session.isAuthenticated) {
      removeToken(storage);
      return { session: EMPTY_SESSION, tokenCleared: true, error: null };
    }
    return { session, tokenCleared: false, error: null };
  } catch (err) {
    const normalized = normalizeApiError(err);
    if (normalized.status === 401) {
      removeToken(storage);
      return { session: EMPTY_SESSION, tokenCleared: true, error: normalized };
    }
    // 403 Forbidden, network, or transient server errors: retain token and never mark user authenticated
    return { session: EMPTY_SESSION, tokenCleared: false, error: normalized };
  }
}

/**
 * Authenticates via {@code POST /api/auth/login}, stores the JWT, and fetches
 * fresh profile metadata via {@code GET /api/auth/me}. Clears stored token if profile restoration fails.
 */
export async function executeLogin({ credentials, storage, loginFn, fetchProfileFn }) {
  const authData = await loginFn(credentials);
  const token = authData?.token;
  if (!token || !setToken(token, storage)) {
    removeToken(storage);
    throw new ApiClientError({
      message: 'Authentication failed: invalid access token returned by server.',
      status: 0,
    });
  }

  try {
    const profile = await fetchProfileFn();
    const session = deriveSessionFromProfile(profile);
    if (!session.isAuthenticated) {
      throw new ApiClientError({
        message: 'Unable to restore your user profile after login.',
        status: 0,
      });
    }
    return session;
  } catch (err) {
    removeToken(storage);
    throw normalizeApiError(err);
  }
}

/**
 * Registers an organisation without storing a JWT or authenticating the user.
 */
export async function executeRegister({ payload, registerFn }) {
  return registerFn(payload);
}
