import assert from 'node:assert/strict';
import test from 'node:test';
import { ApiClientError } from '../utils/errorUtils.js';
import {
  approveAdminOrganisation,
  getAdminOrganisationById,
  listAdminOrganisations,
  rejectAdminOrganisation,
} from './adminOrganisationService.js';

const ORG_UUID = '11111111-1111-4111-8111-111111111111';

test('listAdminOrganisations builds query params, omits empty filters, and unwraps PagedResponse', async () => {
  let capturedUrl = null;
  let capturedConfig = null;

  const client = {
    async get(url, config) {
      capturedUrl = url;
      capturedConfig = config;
      return {
        data: {
          success: true,
          data: {
            content: [{ id: ORG_UUID, name: 'Test Org', verificationStatus: 'PENDING' }],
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
    },
  };

  const result = await listAdminOrganisations(
    {
      status: 'PENDING',
      type: 'PROVIDER',
      keyword: '  Bakery  ',
      page: 0,
      size: 20,
      sortBy: 'name',
      sortDir: 'ASC',
    },
    client,
  );

  assert.equal(capturedUrl, '/admin/organisations');
  assert.deepEqual(capturedConfig, {
    params: {
      page: 0,
      size: 20,
      sortBy: 'name',
      sortDir: 'ASC',
      status: 'PENDING',
      type: 'PROVIDER',
      keyword: 'Bakery',
    },
  });
  assert.equal(result.content.length, 1);
  assert.equal(result.totalElements, 1);
});

test('listAdminOrganisations rejects invalid pagination, status, type, sort, and keyword locally', async () => {
  const noopClient = {
    async get() {
      throw new Error('Should not perform request');
    },
  };

  await assert.rejects(() => listAdminOrganisations({ page: -1 }, noopClient), /non-negative/i);
  await assert.rejects(() => listAdminOrganisations({ size: 51 }, noopClient), /between 1 and 50/i);
  await assert.rejects(() => listAdminOrganisations({ sortBy: 'email' }, noopClient), /Unsupported sort field/i);
  await assert.rejects(() => listAdminOrganisations({ sortDir: 'RANDOM' }, noopClient), /Unsupported sort direction/i);
  await assert.rejects(() => listAdminOrganisations({ status: 'UNKNOWN' }, noopClient), /Unsupported verification status/i);
  await assert.rejects(() => listAdminOrganisations({ type: 'ADMIN' }, noopClient), /Unsupported organisation type/i);
  await assert.rejects(() => listAdminOrganisations({ keyword: 'a'.repeat(101) }, noopClient), /100 characters/i);
});

test('getAdminOrganisationById fetches detail DTO and rejects invalid ID or malformed response', async () => {
  const client = {
    async get(url) {
      assert.equal(url, `/admin/organisations/${ORG_UUID}`);
      return {
        data: {
          success: true,
          data: {
            id: ORG_UUID,
            name: 'City Bakery',
            verificationStatus: 'PENDING',
          },
        },
      };
    },
  };

  const detail = await getAdminOrganisationById(ORG_UUID, client);
  assert.equal(detail.id, ORG_UUID);
  assert.equal(detail.verificationStatus, 'PENDING');

  await assert.rejects(() => getAdminOrganisationById('  ', client), /Organisation ID is required/i);

  const malformedClient = {
    async get() {
      return { data: { success: true, data: { name: 'Missing ID' } } };
    },
  };
  await assert.rejects(
    () => getAdminOrganisationById(ORG_UUID, malformedClient),
    (err) => err instanceof ApiClientError,
  );
});

test('approveAdminOrganisation sends optional trimmed reviewNote and unwraps response', async () => {
  const calls = [];
  const client = {
    async patch(url, body) {
      calls.push({ url, body });
      return {
        data: {
          success: true,
          data: {
            id: ORG_UUID,
            verificationStatus: 'VERIFIED',
            reviewReason: body?.reviewNote ?? null,
          },
        },
      };
    },
  };

  const resWithNote = await approveAdminOrganisation(
    ORG_UUID,
    { reviewNote: '  Verified licence  ' },
    client,
  );
  assert.equal(calls[0].url, `/admin/organisations/${ORG_UUID}/approve`);
  assert.deepEqual(calls[0].body, { reviewNote: 'Verified licence' });
  assert.equal(resWithNote.verificationStatus, 'VERIFIED');

  await approveAdminOrganisation(ORG_UUID, { reviewNote: '   ' }, client);
  assert.equal(calls[1].body, undefined);

  await assert.rejects(
    () => approveAdminOrganisation(ORG_UUID, { reviewNote: 'x'.repeat(501) }, client),
    /500 characters/i,
  );
});

test('rejectAdminOrganisation requires trimmed nonblank reason and propagates API errors', async () => {
  let capturedCall = null;
  const client = {
    async patch(url, body) {
      capturedCall = { url, body };
      return {
        data: {
          success: true,
          data: {
            id: ORG_UUID,
            verificationStatus: 'REJECTED',
            reviewReason: body.reason,
          },
        },
      };
    },
  };

  const res = await rejectAdminOrganisation(
    ORG_UUID,
    { reason: '  Missing tax document  ' },
    client,
  );
  assert.equal(capturedCall.url, `/admin/organisations/${ORG_UUID}/reject`);
  assert.deepEqual(capturedCall.body, { reason: 'Missing tax document' });
  assert.equal(res.verificationStatus, 'REJECTED');

  await assert.rejects(() => rejectAdminOrganisation(ORG_UUID, { reason: '   ' }, client), /required/i);
  await assert.rejects(() => rejectAdminOrganisation(ORG_UUID, { reason: 'a'.repeat(501) }, client), /500/i);

  const conflictClient = {
    async patch() {
      throw new ApiClientError({
        message: 'Conflict',
        status: 409,
        data: { success: false, message: 'Conflict' },
      });
    },
  };
  await assert.rejects(
    () => rejectAdminOrganisation(ORG_UUID, { reason: 'Valid reason' }, conflictClient),
    (err) => err instanceof ApiClientError && err.status === 409,
  );
});
