import assert from 'node:assert/strict';
import test from 'node:test';
import {
  NGO_PICKUP_ENDPOINTS,
  PICKUP_ENDPOINTS,
  PICKUP_STATUSES,
} from '../constants/apiConfig.js';
import { shouldHandleUnauthorizedResponse } from '../context/authSession.js';
import { ApiClientError } from '../utils/errorUtils.js';
import { getToken, removeToken, setToken } from '../utils/tokenStorage.js';
import apiClient, { setAuthTokenProvider, setUnauthorizedHandler } from './apiClient.js';
import {
  cancelPickup,
  failPickup,
  getMyNgoPickups,
  getPickupById,
  reschedulePickup,
  schedulePickup,
  startPickup,
} from './ngoPickupService.js';

function createMemoryStorage() {
  const store = new Map();
  return {
    getItem: (k) => (store.has(k) ? store.get(k) : null),
    setItem: (k, v) => store.set(k, String(v)),
    removeItem: (k) => store.delete(k),
  };
}

test('ngoPickupService sends exact URLs, HTTP methods, and normalized payloads', async () => {
  const calls = [];
  const client = {
    async post(url, body) {
      calls.push(['POST', url, body]);
      return {
        status: 201,
        data: {
          success: true,
          data: { id: 'p-1', status: 'SCHEDULED', donationTitle: 'Fresh Loaves' },
        },
      };
    },
    async get(url, config) {
      calls.push(['GET', url, config?.params]);
      if (url === NGO_PICKUP_ENDPOINTS.MY) {
        return {
          status: 200,
          data: {
            success: true,
            data: {
              content: [{ id: 'p-1', status: 'SCHEDULED' }],
              page: 0,
              size: 20,
              totalElements: 1,
              totalPages: 1,
              first: true,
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
          data: { id: 'p-1', status: 'CONFIRMED', donationTitle: 'Fresh Loaves' },
        },
      };
    },
    async patch(...args) {
      calls.push(['PATCH', ...args]);
      const [url] = args;
      const nextStatus = url.endsWith('/reschedule')
        ? 'SCHEDULED'
        : url.endsWith('/start')
          ? 'IN_PROGRESS'
          : url.endsWith('/cancel')
            ? 'CANCELLED'
            : 'FAILED';
      return {
        status: 200,
        data: { success: true, data: { id: 'p-1', status: nextStatus } },
      };
    },
  };

  // Schedule pickup (blank instructions omitted, future local timestamp without Z)
  const scheduled = await schedulePickup(
    'req-1',
    {
      scheduledPickupAt: '2099-12-09T14:00',
      collectionAddress: '  12 Green St  ',
      pickupInstructions: '   ',
    },
    client,
  );
  assert.equal(scheduled.id, 'p-1');
  assert.deepEqual(calls[0], [
    'POST',
    '/ngo/requests/req-1/pickup',
    { scheduledPickupAt: '2099-12-09T14:00:00', collectionAddress: '12 Green St' },
  ]);

  // List NGO pickups defaults to size 20, omits blank status, no sort params
  const paged = await getMyNgoPickups({ status: '', page: 0 }, client);
  assert.deepEqual(calls[1], ['GET', '/ngo/pickups/my', { page: 0, size: 20 }]);
  assert.equal(paged.content.length, 1);
  assert.equal(paged.size, 20);

  await getMyNgoPickups({ status: PICKUP_STATUSES.CONFIRMED, page: 1, size: 10 }, client);
  assert.deepEqual(calls[2], [
    'GET',
    '/ngo/pickups/my',
    { page: 1, size: 10, status: 'CONFIRMED' },
  ]);

  // Get single pickup
  const detail = await getPickupById('p-1', client);
  assert.equal(calls[3][1], PICKUP_ENDPOINTS.BY_ID('p-1'));
  assert.equal(detail.status, 'CONFIRMED');

  // Reschedule omits blank optional reason
  const rescheduled = await reschedulePickup(
    'p-1',
    { scheduledPickupAt: '2099-12-10T10:30', reason: '  ' },
    client,
  );
  assert.equal(rescheduled.status, 'SCHEDULED');
  assert.deepEqual(calls[4], [
    'PATCH',
    '/pickups/p-1/reschedule',
    { scheduledPickupAt: '2099-12-10T10:30:00' },
  ]);

  // Start pickup sends NO body (exact 1 argument to patch after URL)
  const started = await startPickup('p-1', client);
  assert.equal(started.status, 'IN_PROGRESS');
  assert.deepEqual(calls[5], ['PATCH', '/pickups/p-1/start']);

  // Cancel & Fail send required trimmed reason
  const cancelled = await cancelPickup('p-1', { reason: '  Van breakdown  ' }, client);
  assert.equal(cancelled.status, 'CANCELLED');
  assert.deepEqual(calls[6], ['PATCH', '/pickups/p-1/cancel', { reason: 'Van breakdown' }]);

  const failed = await failPickup('p-1', { reason: '  Closed gate  ' }, client);
  assert.equal(failed.status, 'FAILED');
  assert.deepEqual(calls[7], ['PATCH', '/pickups/p-1/fail', { reason: 'Closed gate' }]);
});

test('ngoPickupService rejects invalid arguments and malformed server payloads before or after calls', async () => {
  let called = false;
  const neverClient = {
    async post() {
      called = true;
      return {};
    },
    async get() {
      called = true;
      return {};
    },
    async patch() {
      called = true;
      return {};
    },
  };

  await assert.rejects(
    () =>
      schedulePickup(
        'req-1',
        { scheduledPickupAt: '2020-01-01T10:00', collectionAddress: '10 Main St' },
        neverClient,
      ),
    (err) => err instanceof ApiClientError && err.status === 400,
  );
  await assert.rejects(
    () =>
      reschedulePickup(
        'p-1',
        { scheduledPickupAt: '2020-01-01T10:00' },
        neverClient,
      ),
    (err) => err instanceof ApiClientError && err.status === 400,
  );
  await assert.rejects(
    () => cancelPickup('p-1', { reason: '   ' }, neverClient),
    (err) => err instanceof ApiClientError && err.status === 400,
  );
  await assert.rejects(
    () => failPickup('p-1', { reason: '' }, neverClient),
    (err) => err instanceof ApiClientError && err.status === 400,
  );
  await assert.rejects(
    () => getMyNgoPickups({ page: -1, size: 20 }, neverClient),
    (err) => err instanceof ApiClientError && err.status === 400,
  );
  await assert.rejects(
    () => getMyNgoPickups({ page: 0, size: 51 }, neverClient),
    (err) => err instanceof ApiClientError && err.status === 400,
  );
  await assert.rejects(
    () => getMyNgoPickups({ status: 'INVALID_STATUS' }, neverClient),
    (err) => err instanceof ApiClientError && err.status === 400,
  );
  await assert.rejects(
    () => startPickup('', neverClient),
    (err) => err instanceof ApiClientError && err.status === 400,
  );
  assert.equal(called, false);

  await assert.rejects(
    () =>
      getMyNgoPickups({}, {
        async get() {
          return { status: 200, data: { success: true, data: { content: 'not-array' } } };
        },
      }),
    ApiClientError,
  );
});

test('ngoPickupService preserves JWT on 403 and normalizes 400, 404, and 409 responses', async () => {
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
    post: (url, body, config) =>
      apiClient.post(url, body, {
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
    // 403 -> preserves token and never logs out
    await assert.rejects(
      () =>
        getMyNgoPickups(
          {},
          makeAdapterClient(403, { success: false, message: 'Access denied' }),
        ),
      (err) => err instanceof ApiClientError && err.status === 403,
    );
    await assert.rejects(
      () =>
        startPickup('p-1', makeAdapterClient(403, { success: false, message: 'Access denied' })),
      (err) => err instanceof ApiClientError && err.status === 403,
    );
    assert.equal(logoutTriggered, false);
    assert.equal(getToken(storage), 'ngo.session.jwt');

    // 409 duplicate blocking pickup on schedule
    await assert.rejects(
      () =>
        schedulePickup(
          'req-1',
          { scheduledPickupAt: '2099-12-09T14:00', collectionAddress: '10 Main St' },
          makeAdapterClient(409, {
            success: false,
            message: 'An active or completed pickup already exists for this donation request',
          }),
        ),
      (err) => err instanceof ApiClientError && err.status === 409,
    );

    // 404 cross-org or missing pickup
    await assert.rejects(
      () =>
        getPickupById(
          'p-missing',
          makeAdapterClient(404, { success: false, message: 'Pickup not found' }),
        ),
      (err) => err instanceof ApiClientError && err.status === 404,
    );

    // 400 lifecycle violation
    await assert.rejects(
      () =>
        startPickup(
          'p-1',
          makeAdapterClient(400, {
            success: false,
            message: 'Only CONFIRMED pickups can be started. Current status: SCHEDULED',
          }),
        ),
      (err) => err instanceof ApiClientError && err.status === 400,
    );
  } finally {
    setAuthTokenProvider(null);
    setUnauthorizedHandler(null);
    apiClient.defaults.adapter = originalAdapter;
  }
});
