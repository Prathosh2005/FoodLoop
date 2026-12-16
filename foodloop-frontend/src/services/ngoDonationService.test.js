import assert from 'node:assert/strict';
import test from 'node:test';
import {
  NGO_DISCOVERY_SORT_FIELDS,
  NGO_DONATION_ENDPOINTS,
  SORT_DIRECTIONS,
} from '../constants/apiConfig.js';
import { shouldHandleUnauthorizedResponse } from '../context/authSession.js';
import { ApiClientError } from '../utils/errorUtils.js';
import { getToken, removeToken, setToken } from '../utils/tokenStorage.js';
import apiClient, { setAuthTokenProvider, setUnauthorizedHandler } from './apiClient.js';
import {
  browseAvailableDonations,
  getDiscoverableDonationById,
} from './ngoDonationService.js';

function createMemoryStorage() {
  const store = new Map();
  return {
    getItem: (k) => (store.has(k) ? store.get(k) : null),
    setItem: (k, v) => store.set(k, String(v)),
    removeItem: (k) => store.delete(k),
  };
}

test('browseAvailableDonations passes query filters, unwraps PagedResponse, and validates content', async () => {
  const calls = [];
  const mockClient = {
    async get(url, config) {
      calls.push({ url, params: config?.params });
      return {
        status: 200,
        data: {
          success: true,
          message: 'Available donations retrieved successfully',
          data: {
            content: [
              {
                id: 'don-1',
                title: 'Fresh Bread',
                foodCategory: 'BAKERY',
                quantity: 15,
                remainingQuantity: 10,
                quantityUnit: 'KG',
                preparedAt: '2026-12-09T09:00:00',
                availableUntil: '2026-12-09T18:00:00',
                foodSafetyConfirmed: true,
                pickupAddress: '10 Baker St',
                status: 'AVAILABLE',
                providerOrganisationId: 'prov-1',
                providerOrganisationName: 'City Bakery',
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

  const paged = await browseAvailableDonations(
    {
      category: 'BAKERY',
      keyword: 'bread',
      minQuantity: '5',
      availableBefore: '2026-12-09T19:00',
      page: 0,
      size: 10,
      sortBy: NGO_DISCOVERY_SORT_FIELDS.AVAILABLE_UNTIL,
      sortDirection: SORT_DIRECTIONS.ASC,
    },
    mockClient,
  );

  assert.equal(calls[0].url, NGO_DONATION_ENDPOINTS.DISCOVER);
  assert.deepEqual(calls[0].params, {
    page: 0,
    size: 10,
    sortBy: 'availableUntil',
    sortDirection: 'ASC',
    category: 'BAKERY',
    keyword: 'bread',
    minQuantity: 5,
    availableBefore: '2026-12-09T19:00:00',
  });
  assert.equal(paged.content.length, 1);
  assert.equal(paged.content[0].quantity, 15);
  assert.equal(paged.content[0].remainingQuantity, 10);
  assert.equal(paged.totalElements, 1);

  // Validates client-side pagination & malformed server shape
  await assert.rejects(
    () => browseAvailableDonations({ page: -1, size: 10 }, mockClient),
    (err) => err instanceof ApiClientError && err.status === 400,
  );
  await assert.rejects(
    () => browseAvailableDonations({ page: 0, size: 51 }, mockClient),
    (err) => err instanceof ApiClientError && err.status === 400,
  );
  await assert.rejects(
    () =>
      browseAvailableDonations({}, {
        async get() {
          return { status: 200, data: { success: true, data: { wrong: true } } };
        },
      }),
    ApiClientError,
  );
});

test('getDiscoverableDonationById fetches single donation and requires valid ID', async () => {
  let calledUrl = '';
  const client = {
    async get(url) {
      calledUrl = url;
      return {
        status: 200,
        data: {
          success: true,
          data: { id: 'don-42', title: 'Soup', status: 'AVAILABLE', quantity: 20 },
        },
      };
    },
  };

  const detail = await getDiscoverableDonationById('don-42', client);
  assert.equal(calledUrl, '/ngo/donations/don-42');
  assert.equal(detail.id, 'don-42');

  await assert.rejects(
    () => getDiscoverableDonationById('', client),
    (err) => err instanceof ApiClientError && err.status === 400,
  );
});

test('NGO discovery HTTP 403 preserves auth session while 400 and 404 normalize cleanly', async () => {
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
    // 403 unverified NGO -> preserves JWT and never logs out
    await assert.rejects(
      () =>
        browseAvailableDonations(
          {},
          makeAdapterClient(403, { success: false, message: 'Access denied' }),
        ),
      (err) => err instanceof ApiClientError && err.status === 403,
    );
    assert.equal(logoutTriggered, false);
    assert.equal(getToken(storage), 'ngo.session.jwt');

    // 404 expired or unavailable detail lookup
    await assert.rejects(
      () =>
        getDiscoverableDonationById(
          'don-expired',
          makeAdapterClient(404, { success: false, message: 'FoodDonation not found' }),
        ),
      (err) => err instanceof ApiClientError && err.status === 404,
    );

    // 400 server validation rejection
    await assert.rejects(
      () =>
        browseAvailableDonations(
          {},
          makeAdapterClient(400, { success: false, message: 'Invalid sort field' }),
        ),
      (err) => err instanceof ApiClientError && err.status === 400,
    );
  } finally {
    setAuthTokenProvider(null);
    setUnauthorizedHandler(null);
    apiClient.defaults.adapter = originalAdapter;
  }
});
