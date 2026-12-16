import assert from 'node:assert/strict';
import test from 'node:test';
import { DONATION_REQUEST_STATUSES, NGO_REQUEST_ENDPOINTS } from '../constants/apiConfig.js';
import { shouldHandleUnauthorizedResponse } from '../context/authSession.js';
import { ApiClientError } from '../utils/errorUtils.js';
import {
  classifyNgoRequestCancelError,
  classifyNgoRequestSubmitError,
} from '../utils/ngoRequestUtils.js';
import { getToken, removeToken, setToken } from '../utils/tokenStorage.js';
import apiClient, { setAuthTokenProvider, setUnauthorizedHandler } from './apiClient.js';
import {
  cancelMyDonationRequest,
  getMyDonationRequestById,
  getMyDonationRequests,
  submitDonationRequest,
} from './ngoRequestService.js';

function createMemoryStorage() {
  const store = new Map();
  return {
    getItem: (k) => (store.has(k) ? store.get(k) : null),
    setItem: (k, v) => store.set(k, String(v)),
    removeItem: (k) => store.delete(k),
  };
}

test('submitDonationRequest posts exact contract payload without org/user IDs and preserves decimal accuracy', async () => {
  const calls = [];
  const client = {
    async post(url, body) {
      calls.push({ url, body });
      return {
        status: 201,
        data: {
          success: true,
          message: 'Donation request submitted successfully',
          data: {
            id: 'req-101',
            foodDonationId: 'don-55',
            requestedQuantity: 15.5,
            quantityUnit: 'KG',
            status: 'PENDING',
            message: body.message,
            createdAt: '2026-12-09T14:00:00',
          },
        },
      };
    },
  };

  const created = await submitDonationRequest(
    'don-55',
    {
      requestedQuantity: '15.50',
      quantityUnit: 'KG',
      message: '  Arriving by van  ',
      ngoOrganisationId: 'should-not-be-sent',
      userId: 'should-not-be-sent',
    },
    client,
  );

  assert.equal(calls.length, 1);
  assert.equal(calls[0].url, NGO_REQUEST_ENDPOINTS.SUBMIT('don-55'));
  assert.deepEqual(calls[0].body, {
    requestedQuantity: '15.50',
    quantityUnit: 'KG',
    message: 'Arriving by van',
  });
  assert.equal('ngoOrganisationId' in calls[0].body, false);
  assert.equal('userId' in calls[0].body, false);
  assert.equal(created.id, 'req-101');
  assert.equal(created.status, 'PENDING');

  // Blank message becomes null
  await submitDonationRequest(
    'don-55',
    { requestedQuantity: '2', quantityUnit: 'KG', message: '   ' },
    client,
  );
  assert.equal(calls[1].body.message, null);
});

test('submitDonationRequest rejects invalid inputs and malformed server payloads cleanly', async () => {
  let called = false;
  const neverCalledClient = {
    async post() {
      called = true;
      return {};
    },
  };

  await assert.rejects(
    () => submitDonationRequest('', { requestedQuantity: '5', quantityUnit: 'KG' }, neverCalledClient),
    (err) => err instanceof ApiClientError && err.status === 400,
  );
  await assert.rejects(
    () => submitDonationRequest('don-1', { requestedQuantity: '0', quantityUnit: 'KG' }, neverCalledClient),
    (err) => err instanceof ApiClientError && err.status === 400,
  );
  await assert.rejects(
    () =>
      submitDonationRequest(
        'don-1',
        { requestedQuantity: '5', quantityUnit: 'KG', message: 'x'.repeat(501) },
        neverCalledClient,
      ),
    (err) => err instanceof ApiClientError && err.status === 400,
  );
  assert.equal(called, false);

  await assert.rejects(
    () =>
      submitDonationRequest(
        'don-1',
        { requestedQuantity: '5', quantityUnit: 'KG' },
        {
          async post() {
            return { status: 201, data: { success: true, data: { status: 'PENDING' } } };
          },
        },
      ),
    ApiClientError,
  );
});

test('submitDonationRequest handles 400, 403 without logout, 404, and 409 conflicts accurately', async () => {
  const storage = createMemoryStorage();
  setToken('ngo.session.jwt', storage);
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
    post: (url, body, config) =>
      apiClient.post(url, body, {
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

  const validBody = { requestedQuantity: '5.00', quantityUnit: 'KG', message: 'Need meals' };

  try {
    // 403 unverified NGO -> does not clear JWT or log out
    await assert.rejects(
      () =>
        submitDonationRequest(
          'don-1',
          validBody,
          makeAdapterClient(403, { success: false, message: 'Access denied' }),
        ),
      (err) => err instanceof ApiClientError && err.status === 403,
    );
    assert.equal(logoutTriggered, false);
    assert.equal(getToken(storage), 'ngo.session.jwt');

    // 400 validation error map
    try {
      await submitDonationRequest(
        'don-1',
        validBody,
        makeAdapterClient(400, {
          success: false,
          message: 'Validation failed',
          data: { requestedQuantity: 'Requested quantity exceeds total donation quantity' },
        }),
      );
      assert.fail('Expected 400 error');
    } catch (err) {
      const classified = classifyNgoRequestSubmitError(err);
      assert.equal(classified.status, 400);
      assert.match(classified.fieldErrors.requestedQuantity, /exceeds total donation quantity/i);
    }

    // 404 donation no longer discoverable
    try {
      await submitDonationRequest(
        'don-1',
        validBody,
        makeAdapterClient(404, { success: false, message: 'FoodDonation not found' }),
      );
      assert.fail('Expected 404 error');
    } catch (err) {
      const classified = classifyNgoRequestSubmitError(err);
      assert.equal(classified.isUnavailableNotFound, true);
    }

    // 409 duplicate active request vs optimistic lock conflict
    try {
      await submitDonationRequest(
        'don-1',
        validBody,
        makeAdapterClient(409, {
          success: false,
          message: 'Your organisation already has an active request for this donation',
        }),
      );
      assert.fail('Expected 409 duplicate error');
    } catch (err) {
      const classified = classifyNgoRequestSubmitError(err);
      assert.equal(classified.status, 409);
      assert.equal(classified.isDuplicateActiveRequest, true);
    }

    try {
      await submitDonationRequest(
        'don-1',
        validBody,
        makeAdapterClient(409, {
          success: false,
          message: 'Conflict: The resource was modified concurrently. Please refresh and try again.',
        }),
      );
      assert.fail('Expected 409 concurrency conflict error');
    } catch (err) {
      const classified = classifyNgoRequestSubmitError(err);
      assert.equal(classified.status, 409);
      assert.equal(classified.isDuplicateActiveRequest, false);
    }
  } finally {
    setAuthTokenProvider(null);
    setUnauthorizedHandler(null);
    apiClient.defaults.adapter = originalAdapter;
  }
});

test('getMyDonationRequests, getMyDonationRequestById, and cancelMyDonationRequest enforce URLs, pagination, and body contracts', async () => {
  const calls = [];
  const client = {
    async get(url, config) {
      calls.push(['GET', url, config?.params]);
      if (url === NGO_REQUEST_ENDPOINTS.MY) {
        return {
          status: 200,
          data: {
            success: true,
            data: {
              content: [
                {
                  id: 'req-1',
                  foodDonationId: 'don-1',
                  donationTitle: 'Fresh Loaves',
                  requestedQuantity: 8,
                  quantityUnit: 'KG',
                  status: 'REJECTED',
                  message: 'Afternoon pickup',
                  providerResponse: 'Out of stock today',
                  createdAt: '2026-12-09T10:00:00',
                  updatedAt: '2026-12-09T11:00:00',
                },
              ],
              page: 1,
              size: 10,
              totalElements: 12,
              totalPages: 2,
              first: false,
              last: true,
              empty: false,
            },
          },
        };
      }
      return {
        status: 200,
        data: {
          success: true,
          data: {
            id: 'req-1',
            foodDonationId: 'don-1',
            donationTitle: 'Fresh Loaves',
            foodCategory: 'BAKERY',
            donationTotalQuantity: 20,
            providerOrganisationId: 'prov-1',
            providerOrganisationName: 'City Bakery',
            requestedQuantity: 8,
            quantityUnit: 'KG',
            status: 'REJECTED',
            providerResponse: 'Out of stock today',
          },
        },
      };
    },
    async patch(...args) {
      calls.push(['PATCH', ...args]);
      return {
        status: 200,
        data: {
          success: true,
          data: {
            id: 'req-2',
            foodDonationId: 'don-2',
            donationTitle: 'Hot Soup',
            status: 'CANCELLED',
            requestedQuantity: 5,
            quantityUnit: 'LITRE',
          },
        },
      };
    },
  };

  // Filtered list
  const filteredPage = await getMyDonationRequests(
    { status: DONATION_REQUEST_STATUSES.REJECTED, page: 1, size: 10 },
    client,
  );
  assert.deepEqual(calls[0], ['GET', '/ngo/requests/my', { page: 1, size: 10, status: 'REJECTED' }]);
  assert.equal('sortBy' in calls[0][2], false);
  assert.equal(filteredPage.totalElements, 12);
  assert.equal(filteredPage.totalPages, 2);
  assert.equal(filteredPage.first, false);
  assert.equal(filteredPage.last, true);
  assert.equal(filteredPage.content[0].providerResponse, 'Out of stock today');

  // Unfiltered list omits status
  await getMyDonationRequests({ status: '', page: 0, size: 10 }, client);
  assert.deepEqual(calls[1], ['GET', '/ngo/requests/my', { page: 0, size: 10 }]);

  // Detail endpoint returns DonationRequestResponse including providerOrganisationName
  const detail = await getMyDonationRequestById('req-1', client);
  assert.equal(calls[2][1], '/ngo/requests/req-1');
  assert.equal(detail.providerOrganisationName, 'City Bakery');
  assert.equal(detail.providerResponse, 'Out of stock today');

  // Cancel sends PATCH with no body
  const cancelled = await cancelMyDonationRequest('req-2', client);
  assert.deepEqual(calls[3], ['PATCH', '/ngo/requests/req-2/cancel']);
  assert.equal(cancelled.status, 'CANCELLED');

  // Invalid inputs fail before calling network client
  let networkCalled = false;
  const neverClient = {
    async get() {
      networkCalled = true;
      return {};
    },
    async patch() {
      networkCalled = true;
      return {};
    },
  };
  await assert.rejects(
    () => getMyDonationRequests({ page: -1, size: 10 }, neverClient),
    (err) => err instanceof ApiClientError && err.status === 400,
  );
  await assert.rejects(
    () => getMyDonationRequests({ page: 0, size: 51 }, neverClient),
    (err) => err instanceof ApiClientError && err.status === 400,
  );
  await assert.rejects(
    () => getMyDonationRequests({ status: 'UNKNOWN' }, neverClient),
    (err) => err instanceof ApiClientError && err.status === 400,
  );
  await assert.rejects(
    () => getMyDonationRequestById('', neverClient),
    (err) => err instanceof ApiClientError && err.status === 400,
  );
  await assert.rejects(
    () => cancelMyDonationRequest('   ', neverClient),
    (err) => err instanceof ApiClientError && err.status === 400,
  );
  assert.equal(networkCalled, false);
});

test('getMyDonationRequests, getMyDonationRequestById, and cancelMyDonationRequest handle 400/403/404/409 without logging out on 403', async () => {
  const storage = createMemoryStorage();
  setToken('ngo.session.jwt', storage);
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
        adapter: async (cfg) => ({ status, statusText: String(status), headers: {}, config: cfg, data }),
      }),
    patch: (url, body, config) =>
      apiClient.patch(url, body, {
        ...config,
        adapter: async (cfg) => ({ status, statusText: String(status), headers: {}, config: cfg, data }),
      }),
  });

  try {
    // 403 unverified NGO -> JWT kept, no logout
    await assert.rejects(
      () =>
        getMyDonationRequests(
          {},
          makeAdapterClient(403, { success: false, message: 'Access denied' }),
        ),
      (err) => err instanceof ApiClientError && err.status === 403,
    );
    await assert.rejects(
      () =>
        cancelMyDonationRequest(
          'req-1',
          makeAdapterClient(403, { success: false, message: 'Access denied' }),
        ),
      (err) => err instanceof ApiClientError && err.status === 403,
    );
    assert.equal(logoutTriggered, false);
    assert.equal(getToken(storage), 'ngo.session.jwt');

    // 400 non-PENDING / already cancelled
    try {
      await cancelMyDonationRequest(
        'req-1',
        makeAdapterClient(400, {
          success: false,
          message: 'Only PENDING requests can be cancelled. Current status: APPROVED',
        }),
      );
      assert.fail('Expected 400 error');
    } catch (err) {
      const classified = classifyNgoRequestCancelError(err);
      assert.equal(classified.isInvalidLifecycle, true);
    }

    // 404 cross-NGO or missing request
    try {
      await getMyDonationRequestById(
        'req-other',
        makeAdapterClient(404, { success: false, message: 'DonationRequest not found' }),
      );
      assert.fail('Expected 404 error');
    } catch (err) {
      const classified = classifyNgoRequestCancelError(err);
      assert.equal(classified.isNotFound, true);
    }

    // 409 concurrent modification conflict
    try {
      await cancelMyDonationRequest(
        'req-1',
        makeAdapterClient(409, {
          success: false,
          message: 'Conflict: The resource was modified concurrently. Please refresh and try again.',
        }),
      );
      assert.fail('Expected 409 error');
    } catch (err) {
      const classified = classifyNgoRequestCancelError(err);
      assert.equal(classified.isConflict, true);
      assert.equal(classified.isConcurrencyConflict, true);
    }
  } finally {
    setAuthTokenProvider(null);
    setUnauthorizedHandler(null);
    apiClient.defaults.adapter = originalAdapter;
  }
});
