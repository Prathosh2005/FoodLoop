import assert from 'node:assert/strict';
import test from 'node:test';
import {
  cancelProviderPickup,
  confirmPickup,
  failProviderPickup,
  generateVerificationQr,
  getMyProviderPickups,
  getProviderPickupById,
  validateGenerateQrResponse,
} from './providerPickupService.js';

const SAMPLE_UUID = '11111111-1111-4111-8111-111111111111';

test('getMyProviderPickups unwraps paged response and applies query parameters', async () => {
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
            content: [{ id: SAMPLE_UUID, status: 'SCHEDULED' }],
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

  const result = await getMyProviderPickups(
    { status: 'SCHEDULED', page: 0, size: 20 },
    client,
  );

  assert.equal(capturedUrl, '/provider/pickups/my');
  assert.deepEqual(capturedConfig, {
    params: { page: 0, size: 20, status: 'SCHEDULED' },
  });
  assert.equal(result.content.length, 1);
  assert.equal(result.totalElements, 1);
});

test('getMyProviderPickups rejects invalid page/size/status filters', async () => {
  const noopClient = {
    async get() {
      throw new Error('Should not execute request');
    },
  };

  await assert.rejects(
    () => getMyProviderPickups({ page: -1 }, noopClient),
    /non-negative/i,
  );
  await assert.rejects(
    () => getMyProviderPickups({ size: 51 }, noopClient),
    /between 1 and 50/i,
  );
  await assert.rejects(
    () => getMyProviderPickups({ status: 'UNKNOWN' }, noopClient),
    /Unsupported pickup status/i,
  );
});

test('confirmPickup calls PATCH with no request body and returns updated pickup', async () => {
  let capturedCall = null;
  const client = {
    async patch(url, body) {
      capturedCall = { url, body };
      return {
        data: {
          success: true,
          data: { id: SAMPLE_UUID, status: 'CONFIRMED' },
        },
      };
    },
  };

  const result = await confirmPickup(SAMPLE_UUID, client);
  assert.equal(capturedCall.url, `/pickups/${SAMPLE_UUID}/confirm`);
  assert.equal(capturedCall.body, undefined);
  assert.equal(result.status, 'CONFIRMED');
});

test('generateVerificationQr calls POST with no body and validates response contract', async () => {
  let capturedCall = null;
  const client = {
    async post(url, body) {
      capturedCall = { url, body };
      return {
        data: {
          success: true,
          data: {
            pickupId: SAMPLE_UUID,
            verificationToken: 'transient-secret-qr-token',
            expiresAt: '2026-12-09T15:00:00',
            expirationMinutes: 15,
            pickupStatus: 'IN_PROGRESS',
          },
        },
      };
    },
  };

  const result = await generateVerificationQr(SAMPLE_UUID, client);
  assert.equal(
    capturedCall.url,
    `/provider/pickups/${SAMPLE_UUID}/verification-qr`,
  );
  assert.equal(capturedCall.body, undefined);
  assert.equal(result.pickupStatus, 'IN_PROGRESS');
  assert.equal(result.expirationMinutes, 15);
  assert.equal(result.verificationToken, 'transient-secret-qr-token');
});

test('generateVerificationQr rejects incomplete QR response payloads', async () => {
  const client = {
    async post() {
      return {
        data: {
          success: true,
          data: {
            pickupId: SAMPLE_UUID,
            expiresAt: '2026-12-09T15:00:00',
            expirationMinutes: 15,
            pickupStatus: 'IN_PROGRESS',
          },
        },
      };
    },
  };

  await assert.rejects(
    () => generateVerificationQr(SAMPLE_UUID, client),
    /Unexpected verification QR response/i,
  );

  assert.throws(
    () => validateGenerateQrResponse(null),
    /Unexpected verification QR response/i,
  );
});

test('getProviderPickupById, cancelProviderPickup, and failProviderPickup validate and unwrap', async () => {
  const client = {
    async get(url) {
      assert.equal(url, `/pickups/${SAMPLE_UUID}`);
      return { data: { success: true, data: { id: SAMPLE_UUID, status: 'SCHEDULED' } } };
    },
    async patch(url, payload) {
      assert.deepEqual(payload, { reason: 'Kitchen closed unexpectedly' });
      return { data: { success: true, data: { id: SAMPLE_UUID, status: url.endsWith('/cancel') ? 'CANCELLED' : 'FAILED' } } };
    },
  };

  const detail = await getProviderPickupById(SAMPLE_UUID, client);
  assert.equal(detail.id, SAMPLE_UUID);

  const cancelled = await cancelProviderPickup(
    SAMPLE_UUID,
    { reason: '  Kitchen closed unexpectedly  ' },
    client,
  );
  assert.equal(cancelled.status, 'CANCELLED');

  const failed = await failProviderPickup(
    SAMPLE_UUID,
    { reason: 'Kitchen closed unexpectedly' },
    client,
  );
  assert.equal(failed.status, 'FAILED');
});
