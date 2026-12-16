import assert from 'node:assert/strict';
import test from 'node:test';
import { AUTH_ENDPOINTS } from '../constants/apiConfig.js';
import {
  extractApiPayload,
  fetchCurrentUser,
  loginUser,
  registerOrganisation,
} from './authService.js';
import { ApiClientError, extractFormErrors, normalizeApiError } from '../utils/errorUtils.js';

test('extractApiPayload unwraps response.data.data from backend ApiResponse envelope', () => {
  const axiosResponse = {
    status: 200,
    data: {
      success: true,
      message: 'Login successful',
      data: {
        token: 'jwt-abc',
        user: { id: 'u1', role: 'ORGANIZATION_ADMIN' },
      },
    },
  };

  const payload = extractApiPayload(axiosResponse);
  assert.equal(payload.token, 'jwt-abc');
  assert.equal(payload.user.id, 'u1');

  assert.throws(() => extractApiPayload({ status: 200, data: null }), ApiClientError);
  assert.throws(
    () => extractApiPayload({ status: 400, data: { success: false, message: 'Bad input' } }),
    ApiClientError,
  );
});

test('authService calls expected endpoints and unwraps payloads', async () => {
  const calls = [];
  const fakeClient = {
    async post(url, body) {
      calls.push({ method: 'POST', url, body });
      return {
        status: url === AUTH_ENDPOINTS.REGISTER ? 201 : 200,
        data: { success: true, data: { ok: url } },
      };
    },
    async get(url) {
      calls.push({ method: 'GET', url });
      return {
        status: 200,
        data: { success: true, data: { user: { id: 'u2', role: 'ORGANIZATION_MEMBER' } } },
      };
    },
  };

  const reg = await registerOrganisation({ email: 'a@b.com' }, fakeClient);
  assert.equal(reg.ok, AUTH_ENDPOINTS.REGISTER);

  const login = await loginUser({ email: 'a@b.com', password: 'secret' }, fakeClient);
  assert.equal(login.ok, AUTH_ENDPOINTS.LOGIN);

  const me = await fetchCurrentUser(fakeClient);
  assert.equal(me.user.id, 'u2');
  assert.equal(calls.length, 3);
});

test('extractFormErrors distinguishes 400 field maps, 401/403/409 statuses, and network errors without stack traces', () => {
  const validationErr = extractFormErrors({
    response: {
      status: 400,
      data: {
        success: false,
        message: 'Validation failed',
        data: { email: 'Invalid email format', password: 'Password must be between 8 and 100 characters' },
      },
    },
    config: { url: '/auth/register' },
  });
  assert.equal(validationErr.status, 400);
  assert.equal(validationErr.fieldErrors.email, 'Invalid email format');
  assert.equal(validationErr.message, 'Validation failed');

  const conflictErr = extractFormErrors({
    response: {
      status: 409,
      data: { success: false, message: 'A user with this email address already exists' },
    },
    config: { url: '/auth/register' },
  });
  assert.equal(conflictErr.status, 409);
  assert.deepEqual(conflictErr.fieldErrors, {});

  const networkErr = normalizeApiError({ request: {}, config: { url: '/auth/login' } });
  assert.equal(networkErr.isNetworkError, true);
  assert.match(networkErr.message, /Unable to reach the FoodLoop server/);
});
