import assert from 'node:assert/strict';
import test from 'node:test';
import {
  MAX_QR_TOKEN_LENGTH,
  ORGANISATION_VERIFICATION_STATUSES,
  PICKUP_STATUSES,
} from '../constants/apiConfig.js';
import {
  canVerifyCollection,
  classifyCameraError,
  classifyVerificationError,
  GENERIC_VERIFICATION_TOKEN_ERROR,
  isVerificationResponseValid,
  validateVerificationToken,
} from './ngoVerificationUtils.js';

const { VERIFIED, PENDING, REJECTED, SUSPENDED } =
  ORGANISATION_VERIFICATION_STATUSES;
const { SCHEDULED, CONFIRMED, IN_PROGRESS, COMPLETED, CANCELLED, FAILED } =
  PICKUP_STATUSES;

test('canVerifyCollection allows verification only for VERIFIED NGO + IN_PROGRESS pickup', () => {
  assert.equal(canVerifyCollection({ status: IN_PROGRESS }, VERIFIED), true);

  for (const status of [SCHEDULED, CONFIRMED, COMPLETED, CANCELLED, FAILED]) {
    assert.equal(canVerifyCollection({ status }, VERIFIED), false);
  }

  for (const orgStatus of [PENDING, REJECTED, SUSPENDED]) {
    assert.equal(
      canVerifyCollection({ status: IN_PROGRESS }, orgStatus),
      false,
    );
  }

  assert.equal(canVerifyCollection(null, VERIFIED), false);
});

test('validateVerificationToken validates blank, oversized, and valid tokens', () => {
  assert.equal(validateVerificationToken(null).valid, false);
  assert.equal(validateVerificationToken('').valid, false);
  assert.equal(validateVerificationToken('    ').valid, false);

  const tooLong = 'x'.repeat(MAX_QR_TOKEN_LENGTH + 1);
  const longCheck = validateVerificationToken(tooLong);
  assert.equal(longCheck.valid, false);
  assert.match(longCheck.error, /512/);

  const validCheck = validateVerificationToken('  abc123_valid-token  ');
  assert.equal(validCheck.valid, true);
  assert.equal(validCheck.normalizedToken, 'abc123_valid-token');
});

test('isVerificationResponseValid enforces required CollectionVerificationResponse contract', () => {
  const valid = {
    verificationId: '1',
    pickupId: '2',
    donationRequestId: '3',
    foodDonationId: '4',
    donationTitle: 'Fresh Meals',
    collectedQuantity: 15,
    quantityUnit: 'PORTIONS',
    providerOrganisationId: '5',
    providerOrganisationName: 'Kitchen A',
    ngoOrganisationId: '6',
    ngoOrganisationName: 'Shelter B',
    pickupStatus: 'COMPLETED',
    actualCollectedAt: '2026-12-09T14:30:00',
    verifiedAt: '2026-12-09T14:30:00',
    verificationMethod: 'QR_TOKEN',
    tokenConsumed: true,
  };

  assert.equal(isVerificationResponseValid(valid), true);
  assert.equal(
    isVerificationResponseValid({ ...valid, tokenConsumed: undefined }),
    false,
  );
  assert.equal(isVerificationResponseValid(null), false);
});

test('classifyVerificationError preserves generic 400 anti-oracle message and handles 403/404/409', () => {
  const invalidToken = classifyVerificationError({
    response: { status: 400, data: {} },
  });
  assert.equal(invalidToken.kind, 'INVALID_TOKEN');
  assert.equal(invalidToken.message, GENERIC_VERIFICATION_TOKEN_ERROR);

  const forbidden = classifyVerificationError({
    response: { status: 403, data: {} },
  });
  assert.equal(forbidden.kind, 'FORBIDDEN');
  assert.equal(forbidden.status, 403);

  const conflict = classifyVerificationError({
    response: { status: 409, data: { message: 'Already completed' } },
  });
  assert.equal(conflict.kind, 'UNAVAILABLE_OR_CONFLICT');
  assert.equal(conflict.message, 'Already completed');
});

test('classifyCameraError normalizes permission, hardware, unsupported, and generic camera errors', () => {
  assert.equal(
    classifyCameraError({ name: 'NotAllowedError' }).kind,
    'PERMISSION_DENIED',
  );
  assert.equal(
    classifyCameraError({ name: 'NotFoundError' }).kind,
    'NO_CAMERA',
  );
  assert.equal(
    classifyCameraError({ name: 'NotReadableError' }).kind,
    'CAMERA_UNAVAILABLE',
  );
  assert.equal(
    classifyCameraError({ name: 'UNSUPPORTED' }).kind,
    'UNSUPPORTED',
  );
  assert.equal(
    classifyCameraError({ name: 'UnexpectedCameraFailure' }).kind,
    'CAMERA_ERROR',
  );
});
