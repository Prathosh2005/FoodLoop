import assert from 'node:assert/strict';
import test from 'node:test';
import {
  DONATION_REQUEST_STATUSES,
  ORGANISATION_VERIFICATION_STATUSES,
  PICKUP_ENDPOINTS,
  PICKUP_STATUSES,
} from '../constants/apiConfig.js';
import { ApiClientError } from './errorUtils.js';
import {
  canCancelPickup,
  canFailPickup,
  canReschedulePickup,
  canSchedulePickupForRequest,
  canStartPickup,
  classifyPickupError,
  getPickupStatusMeta,
  isPickupTerminal,
  permitsReplacementPickup,
  PICKUP_STATUS_META,
  shouldFetchNgoPickups,
  validatePickupReason,
  validateReschedulePickupForm,
  validateSchedulePickupForm,
} from './ngoPickupUtils.js';

const FIXED_NOW = new Date(2026, 11, 9, 12, 0, 0, 0);

test('shouldFetchNgoPickups and canSchedulePickupForRequest enforce VERIFIED NGO and APPROVED request', () => {
  assert.equal(shouldFetchNgoPickups(ORGANISATION_VERIFICATION_STATUSES.VERIFIED), true);
  for (const unverified of [
    ORGANISATION_VERIFICATION_STATUSES.PENDING,
    ORGANISATION_VERIFICATION_STATUSES.REJECTED,
    ORGANISATION_VERIFICATION_STATUSES.SUSPENDED,
    null,
  ]) {
    assert.equal(shouldFetchNgoPickups(unverified), false);
    assert.equal(
      canSchedulePickupForRequest(
        { id: 'r1', status: DONATION_REQUEST_STATUSES.APPROVED },
        unverified,
      ),
      false,
    );
  }

  assert.equal(
    canSchedulePickupForRequest(
      { id: 'r1', status: DONATION_REQUEST_STATUSES.APPROVED },
      ORGANISATION_VERIFICATION_STATUSES.VERIFIED,
    ),
    true,
  );
  for (const nonApproved of [
    DONATION_REQUEST_STATUSES.PENDING,
    DONATION_REQUEST_STATUSES.REJECTED,
    DONATION_REQUEST_STATUSES.CANCELLED,
  ]) {
    assert.equal(
      canSchedulePickupForRequest(
        { id: 'r1', status: nonApproved },
        ORGANISATION_VERIFICATION_STATUSES.VERIFIED,
      ),
      false,
    );
  }
});

test('NGO pickup lifecycle permissions and replacement rules match exact backend matrix across all 6 statuses', () => {
  const verified = ORGANISATION_VERIFICATION_STATUSES.VERIFIED;
  const allStatuses = Object.values(PICKUP_STATUSES);

  const expectations = {
    [PICKUP_STATUSES.SCHEDULED]: {
      reschedule: false,
      start: false,
      cancel: true,
      fail: true,
      terminal: false,
      replace: false,
    },
    [PICKUP_STATUSES.CONFIRMED]: {
      reschedule: true,
      start: true,
      cancel: true,
      fail: true,
      terminal: false,
      replace: false,
    },
    [PICKUP_STATUSES.IN_PROGRESS]: {
      reschedule: false,
      start: false,
      cancel: false,
      fail: true,
      terminal: false,
      replace: false,
    },
    [PICKUP_STATUSES.COMPLETED]: {
      reschedule: false,
      start: false,
      cancel: false,
      fail: false,
      terminal: true,
      replace: false,
    },
    [PICKUP_STATUSES.CANCELLED]: {
      reschedule: false,
      start: false,
      cancel: false,
      fail: false,
      terminal: true,
      replace: true,
    },
    [PICKUP_STATUSES.FAILED]: {
      reschedule: false,
      start: false,
      cancel: false,
      fail: false,
      terminal: true,
      replace: true,
    },
  };

  for (const status of allStatuses) {
    const pickup = { id: `p-${status}`, status };
    const exp = expectations[status];
    assert.equal(canReschedulePickup(pickup, verified), exp.reschedule, `reschedule ${status}`);
    assert.equal(canStartPickup(pickup, verified), exp.start, `start ${status}`);
    assert.equal(canCancelPickup(pickup, verified), exp.cancel, `cancel ${status}`);
    assert.equal(canFailPickup(pickup, verified), exp.fail, `fail ${status}`);
    assert.equal(isPickupTerminal(pickup), exp.terminal, `terminal ${status}`);
    assert.equal(permitsReplacementPickup(pickup), exp.replace, `replace ${status}`);

    // Unverified NGO cannot execute any action
    assert.equal(canCancelPickup(pickup, ORGANISATION_VERIFICATION_STATUSES.PENDING), false);
    assert.equal(canFailPickup(pickup, ORGANISATION_VERIFICATION_STATUSES.SUSPENDED), false);
  }

  // No manual completion endpoint or status description claiming manual NGO completion
  assert.equal('COMPLETE' in PICKUP_ENDPOINTS, false);
  assert.equal('CONFIRM' in PICKUP_ENDPOINTS, false);
  assert.equal(PICKUP_STATUS_META[PICKUP_STATUSES.COMPLETED].description, 'Collection verified.');
  assert.match(
    getPickupStatusMeta(PICKUP_STATUSES.IN_PROGRESS).description,
    /provider QR verification is required to complete/i,
  );
});

test('validateSchedulePickupForm and validateReschedulePickupForm enforce future local times without UTC Z and 500-char limits', () => {
  const validSchedule = validateSchedulePickupForm(
    {
      scheduledPickupAt: '2026-12-09T15:30',
      collectionAddress: '  22 Market Lane, Gate 2  ',
      pickupInstructions: '   ',
    },
    FIXED_NOW,
  );
  assert.equal(validSchedule.valid, true);
  assert.deepEqual(validSchedule.payload, {
    scheduledPickupAt: '2026-12-09T15:30:00',
    collectionAddress: '22 Market Lane, Gate 2',
  });
  assert.equal(validSchedule.payload.scheduledPickupAt.endsWith('Z'), false);
  assert.equal('pickupInstructions' in validSchedule.payload, false);

  const pastSchedule = validateSchedulePickupForm(
    {
      scheduledPickupAt: '2026-12-09T12:00',
      collectionAddress: '22 Market Lane',
    },
    FIXED_NOW,
  );
  assert.equal(pastSchedule.valid, false);
  assert.match(pastSchedule.fieldErrors.scheduledPickupAt, /future/i);

  const invalidBounds = validateSchedulePickupForm(
    {
      scheduledPickupAt: '2026-12-09T15:00:00Z',
      collectionAddress: 'a'.repeat(501),
      pickupInstructions: 'i'.repeat(501),
    },
    FIXED_NOW,
  );
  assert.equal(invalidBounds.valid, false);
  assert.ok(invalidBounds.fieldErrors.scheduledPickupAt);
  assert.ok(invalidBounds.fieldErrors.collectionAddress);
  assert.ok(invalidBounds.fieldErrors.pickupInstructions);

  // Reschedule omits blank optional reason and serializes local time
  const validReschedule = validateReschedulePickupForm(
    {
      scheduledPickupAt: '2026-12-10T09:15',
      reason: '   ',
    },
    FIXED_NOW,
  );
  assert.equal(validReschedule.valid, true);
  assert.deepEqual(validReschedule.payload, {
    scheduledPickupAt: '2026-12-10T09:15:00',
  });
  assert.equal('reason' in validReschedule.payload, false);

  const rescheduleWithReason = validateReschedulePickupForm(
    {
      scheduledPickupAt: '2026-12-10T09:15',
      reason: `  ${'r'.repeat(500)}  `,
    },
    FIXED_NOW,
  );
  assert.equal(rescheduleWithReason.valid, true);
  assert.equal(rescheduleWithReason.payload.reason.length, 500);
});

test('validatePickupReason and classifyPickupError handle required reasons and 400/403/404/409 errors', () => {
  assert.equal(validatePickupReason('   ').valid, false);
  assert.equal(validatePickupReason('r'.repeat(501)).valid, false);
  assert.deepEqual(validatePickupReason('  Traffic delay  '), {
    valid: true,
    error: '',
    normalizedReason: 'Traffic delay',
  });

  assert.equal(
    classifyPickupError(new ApiClientError({ status: 400, message: 'Bad time' })).kind,
    'VALIDATION_OR_RULE',
  );
  assert.equal(
    classifyPickupError(new ApiClientError({ status: 403, message: 'Access denied' })).isForbidden,
    true,
  );
  assert.equal(
    classifyPickupError(new ApiClientError({ status: 404, message: 'Pickup not found' })).isNotFound,
    true,
  );
  const conflict409 = classifyPickupError(
    new ApiClientError({
      status: 409,
      message: 'An active or completed pickup already exists for this donation request',
    }),
  );
  assert.equal(conflict409.isConflict, true);
  assert.equal(conflict409.isExistingPickupConflict, true);
});
