import assert from 'node:assert/strict';
import test from 'node:test';
import { verifyCollection } from './ngoVerificationService.js';

const SAMPLE_VERIFICATION_RESPONSE = {
  verificationId: 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',
  pickupId: 'bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb',
  donationRequestId: 'cccccccc-cccc-4ccc-8ccc-cccccccccccc',
  foodDonationId: 'dddddddd-dddd-4ddd-8ddd-dddddddddddd',
  donationTitle: 'Cooked Rice Trays',
  collectedQuantity: 20,
  quantityUnit: 'PORTIONS',
  providerOrganisationId: 'eeeeeeee-eeee-4eee-8eee-eeeeeeeeeeee',
  providerOrganisationName: 'Green Spoon Kitchen',
  ngoOrganisationId: 'ffffffff-ffff-4fff-8fff-ffffffffffff',
  ngoOrganisationName: 'City Hope NGO',
  pickupStatus: 'COMPLETED',
  actualCollectedAt: '2026-12-09T14:25:00',
  verifiedAt: '2026-12-09T14:25:00',
  verificationMethod: 'QR_TOKEN',
  tokenConsumed: true,
};

test('verifyCollection sends only { verificationToken } and unwraps response payload', async () => {
  let capturedUrl = null;
  let capturedBody = null;

  const client = {
    async post(url, body) {
      capturedUrl = url;
      capturedBody = body;
      return {
        data: {
          success: true,
          data: SAMPLE_VERIFICATION_RESPONSE,
        },
      };
    },
  };

  const result = await verifyCollection('  valid-qr-token-xyz  ', client);
  assert.equal(capturedUrl, '/ngo/pickups/verify-collection');
  assert.deepEqual(capturedBody, { verificationToken: 'valid-qr-token-xyz' });
  assert.equal('pickupId' in capturedBody, false);
  assert.equal('ngoOrganisationId' in capturedBody, false);
  assert.equal(result.pickupStatus, 'COMPLETED');
  assert.equal(result.tokenConsumed, true);
});

test('verifyCollection rejects blank or invalid tokens before hitting network', async () => {
  const noopClient = {
    async post() {
      throw new Error('Should not execute HTTP call');
    },
  };

  await assert.rejects(() => verifyCollection('   ', noopClient), /required/i);
  await assert.rejects(() => verifyCollection('', noopClient), /required/i);
  await assert.rejects(() => verifyCollection(null, noopClient), /required/i);
});

test('verifyCollection rejects incomplete verification response DTOs', async () => {
  const client = {
    async post() {
      return {
        data: {
          success: true,
          data: {
            pickupStatus: 'COMPLETED',
          },
        },
      };
    },
  };

  await assert.rejects(
    () => verifyCollection('valid-token', client),
    /Unexpected collection verification response/i,
  );
});
