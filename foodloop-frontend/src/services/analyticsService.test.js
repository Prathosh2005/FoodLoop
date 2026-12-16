import assert from 'node:assert/strict';
import test from 'node:test';
import { ANALYTICS_ENDPOINTS } from '../constants/apiConfig.js';
import { ApiClientError } from '../utils/errorUtils.js';
import {
  getMyCategoryBreakdown,
  getMyImpactOverview,
  getMyTrends,
} from './analyticsService.js';

test('analyticsService fetches overview, category breakdown, and date-filtered trends accurately', async () => {
  const calls = [];
  const client = {
    async get(url, config) {
      calls.push({ url, params: config?.params });
      if (url === ANALYTICS_ENDPOINTS.OVERVIEW) {
        return {
          status: 200,
          data: {
            success: true,
            data: {
              totalVerifiedCollections: 3,
              totalsByUnit: [{ quantityUnit: 'KG', verifiedCollectionCount: 3, recordedCollectedQuantity: 24.5 }],
            },
          },
        };
      }
      if (url === ANALYTICS_ENDPOINTS.CATEGORY_BREAKDOWN) {
        return {
          status: 200,
          data: {
            success: true,
            data: {
              totalVerifiedCollections: 3,
              categories: [
                { foodCategory: 'BAKERY', quantityUnit: 'KG', verifiedCollectionCount: 3, recordedCollectedQuantity: 24.5 },
              ],
            },
          },
        };
      }
      return {
        status: 200,
        data: {
          success: true,
          data: {
            from: '2026-11-12',
            to: '2026-12-11',
            totalVerifiedCollections: 3,
            trends: [
              { date: '2026-12-10', quantityUnit: 'KG', verifiedCollectionCount: 3, recordedCollectedQuantity: 24.5 },
            ],
          },
        },
      };
    },
  };

  const overview = await getMyImpactOverview(client);
  assert.equal(overview.totalVerifiedCollections, 3);

  const breakdown = await getMyCategoryBreakdown(client);
  assert.equal(breakdown.categories.length, 1);

  const trends = await getMyTrends({ from: '2026-11-12', to: '2026-12-11' }, client);
  assert.equal(trends.trends.length, 1);
  assert.deepEqual(calls[2], {
    url: ANALYTICS_ENDPOINTS.TRENDS,
    params: { from: '2026-11-12', to: '2026-12-11' },
  });

  await assert.rejects(
    () => getMyTrends({ from: '2026-12-12', to: '2026-12-11' }, client),
    (err) => err instanceof ApiClientError && err.status === 400,
  );
  await assert.rejects(
    () => getMyTrends({ from: '2025-01-01', to: '2026-12-11' }, client),
    (err) => err instanceof ApiClientError && err.status === 400,
  );
});
