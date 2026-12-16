import assert from 'node:assert/strict';
import test from 'node:test';
import {
  DONATION_REQUEST_STATUSES,
  DONATION_STATUSES,
  ORGANISATION_VERIFICATION_STATUSES,
  QUANTITY_UNITS,
} from '../constants/apiConfig.js';
import { ApiClientError } from './errorUtils.js';
import {
  applyNgoRequestStatusFilter,
  canCancelNgoRequest,
  canSubmitDonationRequest,
  classifyNgoRequestCancelError,
  classifyNgoRequestSubmitError,
  createInitialNgoRequestFormState,
  normalizeNgoRequestMessage,
  parseDecimalToHundredths,
  reconcileRequestHistorySelection,
  shouldFetchNgoRequests,
  validateNgoRequestForm,
} from './ngoRequestUtils.js';

const SAMPLE_DONATION = {
  id: 'don-1',
  quantity: 20,
  quantityUnit: 'KG',
  status: DONATION_STATUSES.AVAILABLE,
};

test('canSubmitDonationRequest enforces verified NGO and AVAILABLE donation status', () => {
  assert.equal(canSubmitDonationRequest(SAMPLE_DONATION, true), true);
  assert.equal(canSubmitDonationRequest(SAMPLE_DONATION, false), false);
  assert.equal(canSubmitDonationRequest(null, true), false);

  for (const status of [
    DONATION_STATUSES.DRAFT,
    DONATION_STATUSES.FULLY_RESERVED,
    DONATION_STATUSES.EXPIRED,
    DONATION_STATUSES.CANCELLED,
    DONATION_STATUSES.COMPLETED,
  ]) {
    assert.equal(
      canSubmitDonationRequest({ ...SAMPLE_DONATION, status }, true),
      false,
    );
  }
});

test('validateNgoRequestForm enforces decimal bounds, total donation maximum, and unit matching', () => {
  // Minimum boundary 0.01 and exact max boundary
  const minValid = validateNgoRequestForm(
    { requestedQuantity: '0.01', quantityUnit: 'KG', message: '  Afternoon pickup  ' },
    SAMPLE_DONATION,
  );
  assert.equal(minValid.valid, true);
  assert.deepEqual(minValid.payload, {
    requestedQuantity: '0.01',
    quantityUnit: 'KG',
    message: 'Afternoon pickup',
  });

  const maxValid = validateNgoRequestForm(
    { requestedQuantity: '20.00', quantityUnit: 'KG', message: '   ' },
    SAMPLE_DONATION,
  );
  assert.equal(maxValid.valid, true);
  assert.equal(maxValid.payload.message, null);

  // Max BigDecimal(10,2) precision without donation cap
  const maxPrecision = validateNgoRequestForm(
    { requestedQuantity: '99999999.99', quantityUnit: 'KG', message: '' },
    null,
  );
  assert.equal(maxPrecision.valid, true);
  assert.equal(parseDecimalToHundredths('99999999.99'), 9999999999);

  // Empty, zero, negative, excess decimals, excess integer digits, > donation total
  assert.ok(validateNgoRequestForm({ requestedQuantity: '', quantityUnit: 'KG' }, SAMPLE_DONATION).fieldErrors.requestedQuantity);
  assert.ok(validateNgoRequestForm({ requestedQuantity: '0', quantityUnit: 'KG' }, SAMPLE_DONATION).fieldErrors.requestedQuantity);
  assert.ok(validateNgoRequestForm({ requestedQuantity: '0.00', quantityUnit: 'KG' }, SAMPLE_DONATION).fieldErrors.requestedQuantity);
  assert.ok(validateNgoRequestForm({ requestedQuantity: '-5', quantityUnit: 'KG' }, SAMPLE_DONATION).fieldErrors.requestedQuantity);
  assert.ok(validateNgoRequestForm({ requestedQuantity: '1.234', quantityUnit: 'KG' }, SAMPLE_DONATION).fieldErrors.requestedQuantity);
  assert.ok(validateNgoRequestForm({ requestedQuantity: '123456789', quantityUnit: 'KG' }, null).fieldErrors.requestedQuantity);

  const exceedsTotal = validateNgoRequestForm(
    { requestedQuantity: '20.01', quantityUnit: 'KG' },
    SAMPLE_DONATION,
  );
  assert.equal(exceedsTotal.valid, false);
  assert.match(exceedsTotal.fieldErrors.requestedQuantity, /Total Donation Quantity/);

  // Unit mismatch rejected
  const mismatch = validateNgoRequestForm(
    { requestedQuantity: '5', quantityUnit: QUANTITY_UNITS[1] },
    SAMPLE_DONATION,
  );
  assert.equal(mismatch.valid, false);
  assert.match(mismatch.fieldErrors.quantityUnit, /must match donation unit/i);

  // Message length boundaries
  assert.equal(normalizeNgoRequestMessage('  hello  '), 'hello');
  assert.equal(normalizeNgoRequestMessage('   '), null);
  assert.equal(
    validateNgoRequestForm(
      { requestedQuantity: '5', quantityUnit: 'KG', message: 'm'.repeat(500) },
      SAMPLE_DONATION,
    ).valid,
    true,
  );
  assert.ok(
    validateNgoRequestForm(
      { requestedQuantity: '5', quantityUnit: 'KG', message: 'm'.repeat(501) },
      SAMPLE_DONATION,
    ).fieldErrors.message,
  );
});

test('classifyNgoRequestSubmitError distinguishes duplicate 409 from general 409 conflicts and maps 400/404', () => {
  const duplicate409 = classifyNgoRequestSubmitError(
    new ApiClientError({
      status: 409,
      message: 'Your organisation already has an active request for this donation',
    }),
  );
  assert.equal(duplicate409.isDuplicateActiveRequest, true);
  assert.match(duplicate409.message, /already has an active request/i);

  const concurrent409 = classifyNgoRequestSubmitError(
    new ApiClientError({
      status: 409,
      message: 'Conflict: The resource was modified concurrently. Please refresh and try again.',
    }),
  );
  assert.equal(concurrent409.isDuplicateActiveRequest, false);
  assert.match(concurrent409.message, /concurrently/i);

  const notFound404 = classifyNgoRequestSubmitError(
    new ApiClientError({ status: 404, message: 'FoodDonation not found' }),
  );
  assert.equal(notFound404.isUnavailableNotFound, true);

  const cleanReset = createInitialNgoRequestFormState(SAMPLE_DONATION);
  assert.equal(cleanReset.isConfirming, false);
  assert.equal(cleanReset.isSubmitting, false);
  assert.equal(cleanReset.submittedRequest, null);
  assert.equal(cleanReset.quantityUnit, 'KG');
});

test('NGO request tracking gating, cancellation eligibility, filter reset, and selection reconciliation', () => {
  assert.equal(shouldFetchNgoRequests(ORGANISATION_VERIFICATION_STATUSES.VERIFIED), true);
  for (const blocked of [
    ORGANISATION_VERIFICATION_STATUSES.PENDING,
    ORGANISATION_VERIFICATION_STATUSES.REJECTED,
    ORGANISATION_VERIFICATION_STATUSES.SUSPENDED,
    null,
  ]) {
    assert.equal(shouldFetchNgoRequests(blocked), false);
  }

  // Only PENDING + VERIFIED allows cancellation
  assert.equal(
    canCancelNgoRequest(
      { id: 'r1', status: DONATION_REQUEST_STATUSES.PENDING },
      ORGANISATION_VERIFICATION_STATUSES.VERIFIED,
    ),
    true,
  );
  assert.equal(
    canCancelNgoRequest(
      { id: 'r1', status: DONATION_REQUEST_STATUSES.PENDING },
      ORGANISATION_VERIFICATION_STATUSES.PENDING,
    ),
    false,
  );
  for (const terminal of [
    DONATION_REQUEST_STATUSES.APPROVED,
    DONATION_REQUEST_STATUSES.REJECTED,
    DONATION_REQUEST_STATUSES.CANCELLED,
  ]) {
    assert.equal(
      canCancelNgoRequest(
        { id: 'r-term', status: terminal },
        ORGANISATION_VERIFICATION_STATUSES.VERIFIED,
      ),
      false,
    );
  }

  // Filter status change resets page to 0 and clears active confirmation state
  const filtered = applyNgoRequestStatusFilter(
    {
      statusFilter: '',
      page: 2,
      actionError: { message: 'Old error' },
      actionFeedback: 'Old ok',
      pendingCancelId: 'r1',
    },
    DONATION_REQUEST_STATUSES.PENDING,
  );
  assert.equal(filtered.statusFilter, DONATION_REQUEST_STATUSES.PENDING);
  assert.equal(filtered.page, 0);
  assert.equal(filtered.actionError, null);
  assert.equal(filtered.actionFeedback, '');
  assert.equal(filtered.pendingCancelId, null);

  // Cancelled request stays visible even when PENDING filter excludes it from refreshed list
  const cancelledResponse = {
    id: 'r1',
    status: DONATION_REQUEST_STATUSES.CANCELLED,
    providerOrganisationName: 'City Bakery',
  };
  const preserved = reconcileRequestHistorySelection(
    [{ id: 'r2', status: DONATION_REQUEST_STATUSES.PENDING }],
    cancelledResponse,
    cancelledResponse,
  );
  assert.equal(preserved.id, 'r1');
  assert.equal(preserved.status, DONATION_REQUEST_STATUSES.CANCELLED);
  assert.equal(preserved.providerOrganisationName, 'City Bakery');

  // Distinct 409 classification (concurrency vs generic conflict)
  const concurrent = classifyNgoRequestCancelError(
    new ApiClientError({
      status: 409,
      message: 'Conflict: The resource was modified concurrently. Please refresh and try again.',
    }),
  );
  assert.equal(concurrent.isConflict, true);
  assert.equal(concurrent.isConcurrencyConflict, true);

  const genericConflict = classifyNgoRequestCancelError(
    new ApiClientError({
      status: 409,
      message: 'Operation conflict occurred',
    }),
  );
  assert.equal(genericConflict.isConflict, true);
  assert.equal(genericConflict.isConcurrencyConflict, false);
});

test('remainingQuantity validation caps NGO requests accurately and rejects zero remaining capacity', () => {
  const partialDonation = {
    id: 'don-partial',
    quantity: 20,
    remainingQuantity: 7.5,
    quantityUnit: 'KG',
    status: DONATION_STATUSES.AVAILABLE,
  };

  assert.equal(canSubmitDonationRequest(partialDonation, true), true);
  assert.equal(
    canSubmitDonationRequest({ ...partialDonation, remainingQuantity: 0 }, true),
    false,
  );

  const withinRemaining = validateNgoRequestForm(
    { requestedQuantity: '7.50', quantityUnit: 'KG' },
    partialDonation,
  );
  assert.equal(withinRemaining.valid, true);

  const exceedsRemaining = validateNgoRequestForm(
    { requestedQuantity: '7.51', quantityUnit: 'KG' },
    partialDonation,
  );
  assert.equal(exceedsRemaining.valid, false);
  assert.match(exceedsRemaining.fieldErrors.requestedQuantity, /Remaining Quantity \(7\.5\)/);
});
