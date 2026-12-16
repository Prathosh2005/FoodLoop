import assert from 'node:assert/strict';
import test from 'node:test';
import {
  DONATION_REQUEST_STATUSES,
  DONATION_STATUSES,
  ORGANISATION_VERIFICATION_STATUSES,
} from '../constants/apiConfig.js';
import {
  applyRequestStatusFilter,
  canDecideDonationRequest,
  canDonationHaveRequests,
  createInitialIncomingRequestsModalState,
  getRequestStatusMeta,
  reconcileSelectedRequest,
  shouldFetchIncomingRequests,
  validateRejectReasonInput,
} from './donationRequestUtils.js';

test('eligibility helpers prevent requests on DRAFT donations or unverified provider orgs', () => {
  const draft = { id: 'd1', status: DONATION_STATUSES.DRAFT };
  const available = { id: 'd2', status: DONATION_STATUSES.AVAILABLE };

  assert.equal(canDonationHaveRequests(null), false);
  assert.equal(canDonationHaveRequests(draft), false);
  assert.equal(canDonationHaveRequests(available), true);

  // Only VERIFIED provider + non-DRAFT fetches requests
  assert.equal(
    shouldFetchIncomingRequests(available, ORGANISATION_VERIFICATION_STATUSES.VERIFIED),
    true,
  );
  for (const unverified of [
    ORGANISATION_VERIFICATION_STATUSES.PENDING,
    ORGANISATION_VERIFICATION_STATUSES.REJECTED,
    ORGANISATION_VERIFICATION_STATUSES.SUSPENDED,
  ]) {
    assert.equal(shouldFetchIncomingRequests(available, unverified), false);
  }
  assert.equal(
    shouldFetchIncomingRequests(draft, ORGANISATION_VERIFICATION_STATUSES.VERIFIED),
    false,
  );
});

test('decision permissions allow only PENDING requests for VERIFIED providers', () => {
  const pending = { id: 'r1', status: DONATION_REQUEST_STATUSES.PENDING };
  assert.equal(
    canDecideDonationRequest(pending, ORGANISATION_VERIFICATION_STATUSES.VERIFIED),
    true,
  );
  assert.equal(
    canDecideDonationRequest(pending, ORGANISATION_VERIFICATION_STATUSES.PENDING),
    false,
  );

  for (const terminal of [
    DONATION_REQUEST_STATUSES.APPROVED,
    DONATION_REQUEST_STATUSES.REJECTED,
    DONATION_REQUEST_STATUSES.CANCELLED,
  ]) {
    assert.equal(
      canDecideDonationRequest(
        { id: 'r-term', status: terminal },
        ORGANISATION_VERIFICATION_STATUSES.VERIFIED,
      ),
      false,
    );
  }

  assert.equal(getRequestStatusMeta(DONATION_REQUEST_STATUSES.APPROVED).variant, 'success');
  assert.equal(getRequestStatusMeta(DONATION_REQUEST_STATUSES.REJECTED).variant, 'danger');
});

test('validateRejectReasonInput allows blank and up to 500 trimmed chars, rejects > 500', () => {
  assert.deepEqual(validateRejectReasonInput(''), {
    valid: true,
    error: '',
    normalizedReason: null,
  });
  assert.deepEqual(validateRejectReasonInput('   '), {
    valid: true,
    error: '',
    normalizedReason: null,
  });
  assert.equal(validateRejectReasonInput(`  ${'a'.repeat(500)}  `).valid, true);

  const oversized = validateRejectReasonInput('a'.repeat(501));
  assert.equal(oversized.valid, false);
  assert.match(oversized.error, /500 characters/);
});

test('applyRequestStatusFilter resets page to 0 and clears active confirmation state', () => {
  const dirtyState = {
    ...createInitialIncomingRequestsModalState(),
    statusFilter: DONATION_REQUEST_STATUSES.PENDING,
    page: 3,
    pendingDecision: 'reject',
    rejectReason: 'Draft text',
    rejectFieldError: 'Some error',
    mutationError: 'Conflict',
  };

  const resetState = applyRequestStatusFilter(dirtyState, DONATION_REQUEST_STATUSES.APPROVED);
  assert.equal(resetState.statusFilter, DONATION_REQUEST_STATUSES.APPROVED);
  assert.equal(resetState.page, 0);
  assert.equal(resetState.pendingDecision, null);
  assert.equal(resetState.rejectReason, '');
  assert.equal(resetState.rejectFieldError, '');
  assert.equal(resetState.mutationError, '');
});

test('reconcileSelectedRequest preserves updated mutation response even when excluded from filtered page', () => {
  const updatedApproved = {
    id: 'r1',
    status: DONATION_REQUEST_STATUSES.APPROVED,
    ngoOrganisationName: 'Helping Hands',
    message: 'Arriving at 5 PM',
  };
  const remainingPending = [{ id: 'r2', status: DONATION_REQUEST_STATUSES.PENDING }];

  // When filtered by PENDING, approved item disappears from list, yet returned response stays visible
  const kept = reconcileSelectedRequest(remainingPending, updatedApproved, updatedApproved);
  assert.equal(kept.id, 'r1');
  assert.equal(kept.status, DONATION_REQUEST_STATUSES.APPROVED);
  assert.equal(kept.message, 'Arriving at 5 PM');

  // When refreshed under All statuses, merges updated item cleanly
  const merged = reconcileSelectedRequest(
    [{ id: 'r1', status: DONATION_REQUEST_STATUSES.APPROVED }, ...remainingPending],
    null,
    updatedApproved,
  );
  assert.equal(merged.id, 'r1');
  assert.equal(merged.message, 'Arriving at 5 PM');
});
