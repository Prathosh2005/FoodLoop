import assert from 'node:assert/strict';
import test from 'node:test';
import {
  DONATION_REQUEST_ENDPOINTS,
  DONATION_REQUEST_STATUSES,
} from '../constants/apiConfig.js';
import { shouldHandleUnauthorizedResponse } from '../context/authSession.js';
import { ApiClientError, extractFormErrors } from '../utils/errorUtils.js';
import { getToken, removeToken, setToken } from '../utils/tokenStorage.js';
import apiClient, { setAuthTokenProvider, setUnauthorizedHandler } from './apiClient.js';
import {
  approveDonationRequest,
  getIncomingDonationRequests,
  normalizeRejectReason,
  rejectDonationRequest,
} from './donationRequestService.js';

function createMemoryStorage() {
  const store = new Map();
  return {
    getItem: (k) => (store.has(k) ? store.get(k) : null),
    setItem: (k, v) => store.set(k, String(v)),
    removeItem: (k) => store.delete(k),
  };
}

test('getIncomingDonationRequests calls endpoint with query params, unwraps PagedResponse, and validates content', async () => {
  const calls = [];
  const validClient = {
    async get(url, config) {
      calls.push({ url, params: config?.params });
      return {
        status: 200,
        data: {
          success: true,
          message: 'Incoming donation requests retrieved successfully',
          data: {
            content: [
              {
                id: 'req-1',
                foodDonationId: 'don-1',
                donationTitle: 'Fresh Loaves',
                ngoOrganisationId: 'ngo-1',
                ngoOrganisationName: 'Helping Hands NGO',
                requestedQuantity: 10,
                quantityUnit: 'KG',
                status: 'PENDING',
                message: 'Can collect at 4 PM',
                createdAt: '2026-12-09T12:00:00',
                updatedAt: '2026-12-09T12:00:00',
              },
            ],
            page: 0,
            size: 10,
            totalElements: 1,
            totalPages: 1,
            first: true,
            last: true,
            empty: false,
          },
        },
      };
    },
  };

  const paged = await getIncomingDonationRequests(
    'don-1',
    { status: DONATION_REQUEST_STATUSES.PENDING, page: 0, size: 10 },
    validClient,
  );
  assert.equal(calls[0].url, DONATION_REQUEST_ENDPOINTS.FOR_DONATION('don-1'));
  assert.deepEqual(calls[0].params, { page: 0, size: 10, status: 'PENDING' });
  assert.equal(paged.content.length, 1);
  assert.equal(paged.content[0].message, 'Can collect at 4 PM');
  assert.equal(paged.totalElements, 1);
  assert.equal(paged.first, true);
  assert.equal(paged.last, true);

  // When status is omitted or blank, params exclude status
  await getIncomingDonationRequests('don-1', { status: '', page: 1, size: 20 }, validClient);
  assert.deepEqual(calls[1].params, { page: 1, size: 20 });

  // Invalid pagination / malformed server format throws ApiClientError
  await assert.rejects(
    () => getIncomingDonationRequests('don-1', { page: -1, size: 10 }, validClient),
    (err) => err instanceof ApiClientError && err.status === 400,
  );
  await assert.rejects(
    () => getIncomingDonationRequests('don-1', { page: 0, size: 51 }, validClient),
    (err) => err instanceof ApiClientError && err.status === 400,
  );
  await assert.rejects(
    () => getIncomingDonationRequests('don-1', { status: 'BOGUS' }, validClient),
    (err) => err instanceof ApiClientError && err.status === 400,
  );
  await assert.rejects(
    () =>
      getIncomingDonationRequests('don-1', {}, {
        async get() {
          return { status: 200, data: { success: true, data: { items: [] } } };
        },
      }),
    ApiClientError,
  );
});

test('approveDonationRequest and rejectDonationRequest enforce contracts and optional 500-char reason', async () => {
  const calls = [];
  const mockClient = {
    async patch(...args) {
      calls.push(args);
      const [url, body] = args;
      return {
        status: 200,
        data: {
          success: true,
          data: {
            id: 'req-1',
            status: url.endsWith('/approve') ? 'APPROVED' : 'REJECTED',
            providerResponse: body?.providerResponse ?? null,
          },
        },
      };
    },
  };

  const approved = await approveDonationRequest('req-1', mockClient);
  assert.equal(approved.status, 'APPROVED');
  assert.deepEqual(calls[0], ['/donation-requests/req-1/approve']);

  // Blank or whitespace reason omits request body
  const rejectedNoReason = await rejectDonationRequest('req-1', { providerResponse: '   ' }, mockClient);
  assert.equal(rejectedNoReason.status, 'REJECTED');
  assert.deepEqual(calls[1], ['/donation-requests/req-1/reject']);

  // Trimmed non-empty reason sends { providerResponse }
  const maxReason = 'x'.repeat(500);
  const rejectedWithReason = await rejectDonationRequest(
    'req-1',
    { providerResponse: `  ${maxReason}  ` },
    mockClient,
  );
  assert.equal(rejectedWithReason.providerResponse, maxReason);
  assert.deepEqual(calls[2], ['/donation-requests/req-1/reject', { providerResponse: maxReason }]);

  // 501-char reason rejected before network call
  assert.equal(normalizeRejectReason('  '), null);
  assert.throws(
    () => normalizeRejectReason('x'.repeat(501)),
    (err) =>
      err instanceof ApiClientError &&
      err.status === 400 &&
      typeof err.data?.providerResponse === 'string',
  );
});

test('incoming request HTTP 400, 403, 404, and 409 errors preserve auth session on 403 and normalize messages', async () => {
  const storage = createMemoryStorage();
  setToken('provider.session.jwt', storage);
  let logoutTriggered = false;

  const originalAdapter = apiClient.defaults.adapter;
  setAuthTokenProvider(() => getToken(storage));
  setUnauthorizedHandler((err) => {
    if (shouldHandleUnauthorizedResponse(err)) {
      logoutTriggered = true;
      removeToken(storage);
    }
  });

  const makeAdapterClient = (status, data) => ({
    ...apiClient,
    defaults: { ...apiClient.defaults },
    get: (url, config) =>
      apiClient.get(url, {
        ...config,
        adapter: async (cfg) => ({
          status,
          statusText: String(status),
          headers: {},
          config: cfg,
          data,
        }),
      }),
    patch: (url, body, config) =>
      apiClient.patch(url, body, {
        ...config,
        adapter: async (cfg) => ({
          status,
          statusText: String(status),
          headers: {},
          config: cfg,
          data,
        }),
      }),
  });

  try {
    // 403 on unverified provider listing -> must NOT clear token or log out
    await assert.rejects(
      () =>
        getIncomingDonationRequests(
          'don-1',
          {},
          makeAdapterClient(403, { success: false, message: 'Access denied' }),
        ),
      (err) => err instanceof ApiClientError && err.status === 403,
    );
    assert.equal(logoutTriggered, false);
    assert.equal(getToken(storage), 'provider.session.jwt');

    // 409 on approve when remaining quantity is insufficient
    await assert.rejects(
      () =>
        approveDonationRequest(
          'req-1',
          makeAdapterClient(409, {
            success: false,
            message: 'Insufficient remaining donation quantity. Requested: 15, Remaining: 5',
          }),
        ),
      (err) => err instanceof ApiClientError && err.status === 409 && /Remaining: 5/.test(err.message),
    );

    // 404 on missing request
    await assert.rejects(
      () =>
        approveDonationRequest(
          'req-missing',
          makeAdapterClient(404, {
            success: false,
            message: 'DonationRequest not found',
          }),
        ),
      (err) => err instanceof ApiClientError && err.status === 404,
    );

    // 400 server validation error on reject maps providerResponse field
    try {
      await rejectDonationRequest(
        'req-1',
        { providerResponse: 'Valid client length' },
        makeAdapterClient(400, {
          success: false,
          message: 'Validation failed',
          data: { providerResponse: 'Provider response cannot exceed 500 characters' },
        }),
      );
      assert.fail('Expected 400 error');
    } catch (err) {
      const formErrors = extractFormErrors(err);
      assert.equal(formErrors.status, 400);
      assert.equal(
        formErrors.fieldErrors.providerResponse,
        'Provider response cannot exceed 500 characters',
      );
    }
  } finally {
    setAuthTokenProvider(null);
    setUnauthorizedHandler(null);
    apiClient.defaults.adapter = originalAdapter;
  }
});
