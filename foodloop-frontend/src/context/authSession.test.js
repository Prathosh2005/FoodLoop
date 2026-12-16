import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import test from 'node:test';
import { AxiosError } from 'axios';
import {
  ORGANISATION_TYPES,
  ORGANISATION_VERIFICATION_STATUSES,
  USER_ROLES,
} from '../constants/apiConfig.js';
import { getVerificationBannerState } from '../components/layout/verificationBannerUtils.js';
import apiClient, { setAuthTokenProvider, setUnauthorizedHandler } from '../services/apiClient.js';
import { loginUser, registerOrganisation } from '../services/authService.js';
import { validateLoginForm, validateRegistrationForm } from '../utils/authFormValidation.js';
import { ApiClientError } from '../utils/errorUtils.js';
import { getToken, removeToken, setToken } from '../utils/tokenStorage.js';
import {
  EMPTY_SESSION,
  deriveSessionFromProfile,
  executeLogin,
  executeRegister,
  restoreSessionFromStorage,
  shouldHandleUnauthorizedResponse,
} from './authSession.js';

function createMemoryStorage() {
  const store = new Map();
  return {
    getItem: (k) => (store.has(k) ? store.get(k) : null),
    setItem: (k, v) => store.set(k, String(v)),
    removeItem: (k) => store.delete(k),
  };
}

test('executeLogin stores JWT, restores fresh /api/auth/me profile, and never infers orgType from userRole', async () => {
  const storage = createMemoryStorage();
  const session = await executeLogin({
    credentials: { email: 'ngo@charity.org', password: 'Password123!' },
    storage,
    loginFn: async () => ({
      token: 'fresh.jwt.token',
      user: { id: 'u1', role: USER_ROLES.ORGANIZATION_ADMIN },
      organisationVerificationStatus: ORGANISATION_VERIFICATION_STATUSES.PENDING,
    }),
    fetchProfileFn: async () => ({
      user: { id: 'u1', email: 'ngo@charity.org', role: USER_ROLES.ORGANIZATION_ADMIN },
      organisation: {
        id: 'org1',
        name: 'Hope Pantry',
        type: ORGANISATION_TYPES.NGO,
        verificationStatus: ORGANISATION_VERIFICATION_STATUSES.VERIFIED,
      },
      organisationVerificationStatus: ORGANISATION_VERIFICATION_STATUSES.VERIFIED,
    }),
  });

  assert.equal(getToken(storage), 'fresh.jwt.token');
  assert.equal(session.isAuthenticated, true);
  assert.equal(session.userRole, USER_ROLES.ORGANIZATION_ADMIN);
  assert.equal(session.organisationType, ORGANISATION_TYPES.NGO);
  assert.equal(session.organisationVerificationStatus, ORGANISATION_VERIFICATION_STATUSES.VERIFIED);
});

test('executeLogin clears stored token if /api/auth/me restoration fails', async () => {
  const storage = createMemoryStorage();
  await assert.rejects(
    () =>
      executeLogin({
        credentials: { email: 'user@org.com', password: 'Password123!' },
        storage,
        loginFn: async () => ({ token: 'valid.jwt' }),
        fetchProfileFn: async () => {
          throw new ApiClientError({ message: 'Session load failed', status: 401 });
        },
      }),
    ApiClientError,
  );
  assert.equal(getToken(storage), null);
});

test('executeRegister returns registration response without storing a token or authenticating', async () => {
  const result = await executeRegister({
    payload: { email: 'new@provider.com' },
    registerFn: async () => ({
      user: { id: 'u2', role: USER_ROLES.ORGANIZATION_ADMIN },
      organisation: {
        id: 'o2',
        type: ORGANISATION_TYPES.PROVIDER,
        verificationStatus: ORGANISATION_VERIFICATION_STATUSES.PENDING,
      },
      message: 'Registration successful. Organisation verification is currently pending review.',
    }),
  });

  assert.equal(result.organisation.verificationStatus, ORGANISATION_VERIFICATION_STATUSES.PENDING);
  assert.equal(deriveSessionFromProfile(null), EMPTY_SESSION);
});

test('restoreSessionFromStorage restores profile, clears invalid 401 tokens, and does not falsely authenticate on network failure', async () => {
  const storage = createMemoryStorage();

  // No token -> unauthenticated without API call
  let called = false;
  const noTokenRes = await restoreSessionFromStorage({
    storage,
    fetchProfileFn: async () => {
      called = true;
      return {};
    },
  });
  assert.equal(called, false);
  assert.equal(noTokenRes.session.isAuthenticated, false);

  // Invalid token (401) -> clears token
  setToken('expired.jwt', storage);
  const expiredRes = await restoreSessionFromStorage({
    storage,
    fetchProfileFn: async () => {
      throw new ApiClientError({ message: 'Unauthorized', status: 401 });
    },
  });
  assert.equal(expiredRes.tokenCleared, true);
  assert.equal(getToken(storage), null);
  assert.equal(expiredRes.session.isAuthenticated, false);

  // HTTP 403 -> distinct from 401; does not automatically clear token as invalid
  setToken('existing.jwt', storage);
  const forbiddenRes = await restoreSessionFromStorage({
    storage,
    fetchProfileFn: async () => {
      throw new ApiClientError({ message: 'Access denied', status: 403 });
    },
  });
  assert.equal(forbiddenRes.tokenCleared, false);
  assert.equal(getToken(storage), 'existing.jwt');
  assert.equal(forbiddenRes.session.isAuthenticated, false);

  // Network failure -> keeps user unauthenticated
  setToken('valid.looking.jwt', storage);
  const netErrRes = await restoreSessionFromStorage({
    storage,
    fetchProfileFn: async () => {
      throw new ApiClientError({ message: 'Network down', status: 0, isNetworkError: true });
    },
  });
  assert.equal(netErrRes.session.isAuthenticated, false);
  assert.equal(netErrRes.error.isNetworkError, true);
});

test('apiClient interceptor regression checks for 401, 403, login 401, and register 409', async () => {
  const storage = createMemoryStorage();
  setToken('active.session.jwt', storage);

  let isAuthenticated = true;
  let logoutCalls = 0;
  const originalAdapter = apiClient.defaults.adapter;

  setAuthTokenProvider(() => getToken(storage));
  setUnauthorizedHandler((normalizedError) => {
    if (
      shouldHandleUnauthorizedResponse(normalizedError, {
        hasToken: Boolean(getToken(storage)),
        isAuthenticated,
      })
    ) {
      logoutCalls += 1;
      removeToken(storage);
      isAuthenticated = false;
    }
  });

  try {
    // 1. Protected API returns 403 -> token retained, user remains authenticated
    await assert.rejects(
      () =>
        apiClient.get('/donations/my', {
          adapter: async (config) => {
            throw new AxiosError('Forbidden', 'ERR_BAD_REQUEST', config, null, {
              status: 403,
              statusText: 'Forbidden',
              headers: {},
              config,
              data: { success: false, message: 'Access denied' },
            });
          },
        }),
      (err) => err instanceof ApiClientError && err.status === 403,
    );
    assert.equal(getToken(storage), 'active.session.jwt');
    assert.equal(isAuthenticated, true);
    assert.equal(logoutCalls, 0);

    // 2. Registration returns 409 -> existing session unaffected
    await assert.rejects(
      () =>
        registerOrganisation(
          { email: 'dup@provider.com' },
          {
            post: (url, data) =>
              apiClient.post(url, data, {
                adapter: async (config) => {
                  throw new AxiosError('Conflict', 'ERR_BAD_REQUEST', config, null, {
                    status: 409,
                    statusText: 'Conflict',
                    headers: {},
                    config,
                    data: { success: false, message: 'Email already exists' },
                  });
                },
              }),
          },
        ),
      (err) => err instanceof ApiClientError && err.status === 409,
    );
    assert.equal(getToken(storage), 'active.session.jwt');
    assert.equal(isAuthenticated, true);
    assert.equal(logoutCalls, 0);

    // 3. Login returns 401 -> no session-expired unauthorized handler triggered
    await assert.rejects(
      () =>
        loginUser(
          { email: 'user@org.com', password: 'wrong' },
          {
            post: (url, data) =>
              apiClient.post(url, data, {
                adapter: async (config) => {
                  throw new AxiosError('Unauthorized', 'ERR_BAD_REQUEST', config, null, {
                    status: 401,
                    statusText: 'Unauthorized',
                    headers: {},
                    config,
                    data: { success: false, message: 'Invalid email or password' },
                  });
                },
              }),
          },
        ),
      (err) => err instanceof ApiClientError && err.status === 401 && err.message === 'Invalid email or password',
    );
    assert.equal(logoutCalls, 0);
    assert.equal(getToken(storage), 'active.session.jwt');

    // 4. Protected API returns 401 -> clears invalid token and logs out once
    await assert.rejects(
      () =>
        apiClient.get('/donations/my', {
          adapter: async (config) => {
            assert.equal(config.headers.Authorization, 'Bearer active.session.jwt');
            throw new AxiosError('Unauthorized', 'ERR_BAD_REQUEST', config, null, {
              status: 401,
              statusText: 'Unauthorized',
              headers: {},
              config,
              data: { success: false, message: 'Unauthorized: Authentication required' },
            });
          },
        }),
      (err) => err instanceof ApiClientError && err.status === 401,
    );
    assert.equal(getToken(storage), null);
    assert.equal(isAuthenticated, false);
    assert.equal(logoutCalls, 1);
  } finally {
    setAuthTokenProvider(null);
    setUnauthorizedHandler(null);
    apiClient.defaults.adapter = originalAdapter;
  }
});

test('shouldHandleUnauthorizedResponse ignores login/register 401s and triggers only for active protected sessions', () => {
  assert.equal(
    shouldHandleUnauthorizedResponse(
      { status: 401, requestUrl: '/auth/login' },
      { hasToken: false, isAuthenticated: false },
    ),
    false,
  );
  assert.equal(
    shouldHandleUnauthorizedResponse(
      { status: 401, requestUrl: '/auth/register' },
      { hasToken: false, isAuthenticated: false },
    ),
    false,
  );
  assert.equal(
    shouldHandleUnauthorizedResponse(
      { status: 401, requestUrl: '/donations/my' },
      { hasToken: true, isAuthenticated: true, isInitializing: true },
    ),
    false,
  );
  assert.equal(
    shouldHandleUnauthorizedResponse(
      { status: 401, requestUrl: '/donations/my' },
      { hasToken: true, isAuthenticated: true, isHandlingUnauthorized: true },
    ),
    false,
  );
  assert.equal(
    shouldHandleUnauthorizedResponse(
      { status: 401, requestUrl: '/donations/my' },
      { hasToken: true, isAuthenticated: true },
    ),
    true,
  );
});

test('verification banner handles PENDING, REJECTED (with/without reason), SUSPENDED, hides when VERIFIED without stale reason, and wires /api/auth/me refresh cleanly', () => {
  assert.equal(getVerificationBannerState(ORGANISATION_VERIFICATION_STATUSES.VERIFIED), null);
  // Stale rejection reason must NEVER appear once VERIFIED
  assert.equal(
    getVerificationBannerState(ORGANISATION_VERIFICATION_STATUSES.VERIFIED, 'Old rejection reason'),
    null,
  );
  assert.equal(getVerificationBannerState(null), null);

  const pending = getVerificationBannerState(ORGANISATION_VERIFICATION_STATUSES.PENDING, 'Ignored');
  assert.equal(pending.tone, 'warning');
  assert.match(pending.message, /restricted until verification/i);
  assert.equal(pending.reviewReason, null);

  const rejectedWithReason = getVerificationBannerState(
    ORGANISATION_VERIFICATION_STATUSES.REJECTED,
    '  Invalid registration certificate  ',
  );
  assert.equal(rejectedWithReason.tone, 'danger');
  assert.equal(rejectedWithReason.reviewReason, 'Invalid registration certificate');

  const rejectedWithoutReason = getVerificationBannerState(
    ORGANISATION_VERIFICATION_STATUSES.REJECTED,
    '   ',
  );
  assert.equal(rejectedWithoutReason.tone, 'danger');
  assert.equal(rejectedWithoutReason.reviewReason, null);

  const suspended = getVerificationBannerState(ORGANISATION_VERIFICATION_STATUSES.SUSPENDED);
  assert.equal(suspended.tone, 'danger');

  // Verify deriveSessionFromProfile propagates reviewReason from /api/auth/me
  const rejectedSession = deriveSessionFromProfile({
    user: { id: 'u1', role: 'ORGANIZATION_ADMIN' },
    organisation: { id: 'o1', type: 'PROVIDER', verificationStatus: 'REJECTED' },
    organisationVerificationStatus: 'REJECTED',
    reviewReason: '  Incomplete documentation  ',
  });
  assert.equal(rejectedSession.reviewReason, 'Incomplete documentation');

  // Verify VerificationStatusBanner uses refreshSession (/api/auth/me) and never displays reviewer PII
  const bannerPath = path.resolve(import.meta.dirname, '..', 'components', 'layout', 'VerificationStatusBanner.jsx');
  const bannerSource = fs.readFileSync(bannerPath, 'utf8');
  assert.match(bannerSource, /refreshSession/);
  assert.match(bannerSource, /Refresh Status/);
  assert.equal(bannerSource.includes('reviewedByUserId'), false);
  assert.equal(bannerSource.includes('reviewedByName'), false);
  assert.equal(bannerSource.includes('reviewedByEmail'), false);
});

test('login and registration client validators match backend field limits', () => {
  const loginErrors = validateLoginForm({ email: 'bad', password: '' });
  assert.ok(loginErrors.email);
  assert.ok(loginErrors.password);

  const regErrors = validateRegistrationForm({
    firstName: '',
    lastName: 'Doe',
    email: 'invalid',
    password: 'short',
    organisationName: 'A',
    organisationType: 'UNKNOWN',
    organisationEmail: 'bad',
    registrationNumber: '',
  });
  assert.ok(regErrors.firstName);
  assert.ok(regErrors.email);
  assert.ok(regErrors.password);
  assert.ok(regErrors.organisationName);
  assert.ok(regErrors.organisationType);
  assert.ok(regErrors.organisationEmail);
  assert.ok(regErrors.registrationNumber);
});
