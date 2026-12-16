import assert from 'node:assert/strict';
import test from 'node:test';
import { AxiosError } from 'axios';
import {
  DONATION_ENDPOINTS,
  ORGANISATION_VERIFICATION_STATUSES,
} from '../constants/apiConfig.js';
import { shouldHandleUnauthorizedResponse } from '../context/authSession.js';
import { ApiClientError } from '../utils/errorUtils.js';
import { removeToken, setToken, getToken } from '../utils/tokenStorage.js';
import apiClient, { setAuthTokenProvider, setUnauthorizedHandler } from './apiClient.js';
import { getMyImpactOverview, shouldFetchAnalyticsOverview } from './analyticsService.js';
import {
  cancelDonation,
  createDonation,
  getDonationById,
  getMyDonations,
  publishDonation,
  updateDonation,
} from './donationService.js';

function createMemoryStorage() {
  const store = new Map();
  return {
    getItem: (k) => (store.has(k) ? store.get(k) : null),
    setItem: (k, v) => store.set(k, String(v)),
    removeItem: (k) => store.delete(k),
  };
}

test('getMyDonations unwraps response.data.data flat array and rejects non-array payloads', async () => {
  const validClient = {
    async get(url) {
      assert.equal(url, DONATION_ENDPOINTS.MY);
      return {
        status: 200,
        data: {
          success: true,
          message: 'Donations retrieved successfully',
          data: [{ id: 'd1', title: 'Loaves', status: 'DRAFT', quantity: 10 }],
        },
      };
    },
  };

  const list = await getMyDonations(validClient);
  assert.equal(Array.isArray(list), true);
  assert.equal(list.length, 1);
  assert.equal(list[0].id, 'd1');

  const pagedMistakeClient = {
    async get() {
      return {
        status: 200,
        data: { success: true, data: { content: [{ id: 'd1' }] } },
      };
    },
  };

  await assert.rejects(() => getMyDonations(pagedMistakeClient), ApiClientError);
});

test('donationService endpoints unwrap ApiResponse payloads for detail, create, update, publish, and cancel', async () => {
  const calls = [];
  const mockClient = {
    async get(url) {
      calls.push(['GET', url]);
      return { status: 200, data: { success: true, data: { id: 'd1', status: 'DRAFT' } } };
    },
    async post(url, body) {
      calls.push(['POST', url, body]);
      return { status: 201, data: { success: true, data: { id: 'd1', title: body.title } } };
    },
    async put(url, body) {
      calls.push(['PUT', url, body]);
      return { status: 200, data: { success: true, data: { id: 'd1', title: body.title } } };
    },
    async patch(url) {
      calls.push(['PATCH', url]);
      return { status: 200, data: { success: true, data: { id: 'd1', status: 'AVAILABLE' } } };
    },
  };

  const detail = await getDonationById('d1', mockClient);
  assert.equal(detail.id, 'd1');

  const created = await createDonation({ title: 'Soup' }, mockClient);
  assert.equal(created.title, 'Soup');

  const updated = await updateDonation('d1', { title: 'Updated Soup' }, mockClient);
  assert.equal(updated.title, 'Updated Soup');

  const published = await publishDonation('d1', mockClient);
  assert.equal(published.status, 'AVAILABLE');

  const cancelled = await cancelDonation('d1', mockClient);
  assert.equal(cancelled.id, 'd1');

  assert.deepEqual(calls.map((c) => [c[0], c[1]]), [
    ['GET', '/donations/d1'],
    ['POST', '/donations'],
    ['PUT', '/donations/d1'],
    ['PATCH', '/donations/d1/publish'],
    ['PATCH', '/donations/d1/cancel'],
  ]);
});

test('shouldFetchAnalyticsOverview allows only VERIFIED organisations', () => {
  assert.equal(shouldFetchAnalyticsOverview(ORGANISATION_VERIFICATION_STATUSES.VERIFIED), true);
  assert.equal(shouldFetchAnalyticsOverview(ORGANISATION_VERIFICATION_STATUSES.PENDING), false);
  assert.equal(shouldFetchAnalyticsOverview(ORGANISATION_VERIFICATION_STATUSES.REJECTED), false);
  assert.equal(shouldFetchAnalyticsOverview(ORGANISATION_VERIFICATION_STATUSES.SUSPENDED), false);
  assert.equal(shouldFetchAnalyticsOverview(null), false);
});

test('donation & analytics HTTP 400, 403, 404, and 409 errors normalize cleanly and 403 publish does not log out', async () => {
  const storage = createMemoryStorage();
  setToken('provider.session.jwt', storage);
  let logoutTriggered = false;
  const originalAdapter = apiClient.defaults.adapter;

  setAuthTokenProvider(() => getToken(storage));
  setUnauthorizedHandler((err) => {
    if (
      shouldHandleUnauthorizedResponse(err, {
        hasToken: Boolean(getToken(storage)),
        isAuthenticated: true,
      })
    ) {
      logoutTriggered = true;
      removeToken(storage);
    }
  });

  const makeAdapterClient = (status, data) => ({
    get: (url) =>
      apiClient.get(url, {
        adapter: async (config) => {
          throw new AxiosError('Error', 'ERR_BAD_REQUEST', config, null, {
            status,
            statusText: 'Error',
            headers: {},
            config,
            data,
          });
        },
      }),
    post: (url, body) =>
      apiClient.post(url, body, {
        adapter: async (config) => {
          throw new AxiosError('Error', 'ERR_BAD_REQUEST', config, null, {
            status,
            statusText: 'Error',
            headers: {},
            config,
            data,
          });
        },
      }),
    patch: (url) =>
      apiClient.patch(url, undefined, {
        adapter: async (config) => {
          throw new AxiosError('Error', 'ERR_BAD_REQUEST', config, null, {
            status,
            statusText: 'Error',
            headers: {},
            config,
            data,
          });
        },
      }),
  });

  try {
    // 400 field validation
    await assert.rejects(
      () =>
        createDonation(
          { title: '' },
          makeAdapterClient(400, {
            success: false,
            message: 'Validation failed',
            data: { title: 'Donation title is required' },
          }),
        ),
      (err) => err instanceof ApiClientError && err.status === 400 && err.data?.title === 'Donation title is required',
    );

    // 403 on publish (unverified org) -> must NOT clear token or log out
    await assert.rejects(
      () =>
        publishDonation(
          'd1',
          makeAdapterClient(403, { success: false, message: 'Access denied' }),
        ),
      (err) => err instanceof ApiClientError && err.status === 403,
    );
    assert.equal(logoutTriggered, false);
    assert.equal(getToken(storage), 'provider.session.jwt');

    // 403 on analytics overview -> preserves session
    await assert.rejects(
      () =>
        getMyImpactOverview(
          makeAdapterClient(403, { success: false, message: 'Access denied' }),
        ),
      (err) => err instanceof ApiClientError && err.status === 403,
    );
    assert.equal(logoutTriggered, false);

    // 404 missing donation
    await assert.rejects(
      () =>
        getDonationById(
          'missing-id',
          makeAdapterClient(404, { success: false, message: 'FoodDonation not found' }),
        ),
      (err) => err instanceof ApiClientError && err.status === 404,
    );

    // 409 pickup conflict on cancel
    await assert.rejects(
      () =>
        cancelDonation(
          'd1',
          makeAdapterClient(409, {
            success: false,
            message: 'Cannot cancel donation while an active or completed pickup exists',
          }),
        ),
      (err) => err instanceof ApiClientError && err.status === 409,
    );

    // PUT full-replacement semantics preserve all 11 fields including cleared optionals as null
    let capturedRequest = null;
    const putPayload = {
      title: 'Updated Soup',
      description: null,
      foodCategory: 'COOKED_MEALS',
      quantity: 12.5,
      quantityUnit: 'LITRE',
      preparedAt: '2026-12-09T13:00:00',
      availableUntil: '2026-12-09T18:00:00',
      storageInstructions: null,
      allergenInformation: 'Contains dairy',
      foodSafetyConfirmed: true,
      pickupAddress: '100 Main Rd',
    };
    const putClient = {
      defaults: { ...apiClient.defaults },
      async put(url, body) {
        capturedRequest = { url, body };
        return { status: 200, data: { success: true, data: { id: 'd1', ...body, status: 'DRAFT' } } };
      },
    };
    const updatedResult = await updateDonation('d1', putPayload, putClient);
    assert.equal(capturedRequest.url, '/donations/d1');
    assert.deepEqual(Object.keys(capturedRequest.body).sort(), [
      'allergenInformation',
      'availableUntil',
      'description',
      'foodCategory',
      'foodSafetyConfirmed',
      'pickupAddress',
      'preparedAt',
      'quantity',
      'quantityUnit',
      'storageInstructions',
      'title',
    ]);
    assert.equal(capturedRequest.body.description, null);
    assert.equal(updatedResult.status, 'DRAFT');
  } finally {
    setAuthTokenProvider(null);
    setUnauthorizedHandler(null);
    apiClient.defaults.adapter = originalAdapter;
  }
});
