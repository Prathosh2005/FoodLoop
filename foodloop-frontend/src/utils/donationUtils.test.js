import assert from 'node:assert/strict';
import test from 'node:test';
import {
  DONATION_STATUSES,
  FOOD_CATEGORIES,
  ORGANISATION_VERIFICATION_STATUSES,
  QUANTITY_UNITS,
} from '../constants/apiConfig.js';
import {
  buildDonationPayload,
  canCancelDonation,
  canEditDonation,
  canPublishDonation,
  formatAnalyticsQuantityDisplay,
  parseLocalDateTime,
  sortDonationsNewestFirst,
  toBackendLocalDateTime,
  toLocalDateTimeInputValue,
  validateDonationForm,
} from './donationUtils.js';

const FIXED_NOW = new Date(2026, 11, 9, 12, 0, 0, 0); // Dec 9, 2026 12:00:00 local

test('local datetime helpers preserve wall-clock time without UTC conversion', () => {
  const localSample = new Date(2026, 11, 9, 14, 45, 0, 0);
  const inputVal = toLocalDateTimeInputValue(localSample);
  assert.equal(inputVal, '2026-12-09T14:45');

  const backendVal = toBackendLocalDateTime(inputVal);
  assert.equal(backendVal, '2026-12-09T14:45:00');
  assert.equal(backendVal.endsWith('Z'), false);

  const reparsed = parseLocalDateTime('2026-12-09T14:45:30');
  assert.equal(reparsed.getFullYear(), 2026);
  assert.equal(reparsed.getMonth(), 11);
  assert.equal(reparsed.getDate(), 9);
  assert.equal(reparsed.getHours(), 14);
  assert.equal(reparsed.getMinutes(), 45);
  assert.equal(reparsed.getSeconds(), 30);

  // Rejects timezone-suffixed UTC strings
  assert.equal(parseLocalDateTime('2026-12-09T14:45:00Z'), null);
});

test('edit, publish, and cancel eligibility follow backend rules including expired cancellation restrictions', () => {
  const futureDeadline = '2026-12-09T18:00:00';
  const pastDeadline = '2026-12-09T10:00:00';

  const validDraft = {
    status: DONATION_STATUSES.DRAFT,
    foodSafetyConfirmed: true,
    availableUntil: futureDeadline,
  };
  assert.equal(canEditDonation(validDraft), true);
  assert.equal(canPublishDonation(validDraft, FIXED_NOW), true);
  assert.equal(
    canPublishDonation(validDraft, FIXED_NOW, {
      verificationStatus: ORGANISATION_VERIFICATION_STATUSES.PENDING,
    }),
    false,
  );
  assert.equal(canCancelDonation(validDraft, FIXED_NOW), true);

  // Unconfirmed safety blocks publish
  assert.equal(
    canPublishDonation(
      { ...validDraft, foodSafetyConfirmed: false },
      FIXED_NOW,
    ),
    false,
  );

  // Expired DRAFT cannot publish, CAN cancel
  const expiredDraft = { ...validDraft, availableUntil: pastDeadline };
  assert.equal(canPublishDonation(expiredDraft, FIXED_NOW), false);
  assert.equal(canCancelDonation(expiredDraft, FIXED_NOW), true);

  // AVAILABLE / FULLY_RESERVED before deadline can cancel, cannot edit/publish
  const activeAvailable = {
    status: DONATION_STATUSES.AVAILABLE,
    availableUntil: futureDeadline,
  };
  assert.equal(canEditDonation(activeAvailable), false);
  assert.equal(canPublishDonation(activeAvailable, FIXED_NOW), false);
  assert.equal(canCancelDonation(activeAvailable, FIXED_NOW), true);

  // Expired AVAILABLE / FULLY_RESERVED MUST NOT allow cancellation
  assert.equal(
    canCancelDonation(
      { status: DONATION_STATUSES.AVAILABLE, availableUntil: pastDeadline },
      FIXED_NOW,
    ),
    false,
  );
  assert.equal(
    canCancelDonation(
      { status: DONATION_STATUSES.FULLY_RESERVED, availableUntil: pastDeadline },
      FIXED_NOW,
    ),
    false,
  );

  // Terminal states disallow all actions
  for (const terminal of [
    DONATION_STATUSES.EXPIRED,
    DONATION_STATUSES.CANCELLED,
    DONATION_STATUSES.COMPLETED,
  ]) {
    const item = { status: terminal, availableUntil: futureDeadline, foodSafetyConfirmed: true };
    assert.equal(canEditDonation(item), false);
    assert.equal(canPublishDonation(item, FIXED_NOW), false);
    assert.equal(canCancelDonation(item, FIXED_NOW), false);
  }
});

test('validateDonationForm and buildDonationPayload enforce backend constraints and DTO field contract', () => {
  const invalidErrors = validateDonationForm(
    {
      title: 'A',
      foodCategory: 'INVALID',
      quantity: '-5',
      quantityUnit: 'INVALID',
      preparedAt: '2026-12-20T12:00', // > 7 days after Dec 9
      availableUntil: '2026-12-09T11:00', // in past
      pickupAddress: '',
      foodSafetyConfirmed: 'yes',
    },
    FIXED_NOW,
  );
  assert.ok(invalidErrors.title);
  assert.ok(invalidErrors.foodCategory);
  assert.ok(invalidErrors.quantity);
  assert.ok(invalidErrors.quantityUnit);
  assert.ok(invalidErrors.preparedAt);
  assert.ok(invalidErrors.availableUntil);
  assert.ok(invalidErrors.pickupAddress);
  assert.ok(invalidErrors.foodSafetyConfirmed);

  // Deadline before preparedAt
  const orderingErrs = validateDonationForm(
    {
      title: 'Fresh Bread',
      foodCategory: FOOD_CATEGORIES[1],
      quantity: '15.50',
      quantityUnit: QUANTITY_UNITS[0],
      preparedAt: '2026-12-09T16:00',
      availableUntil: '2026-12-09T15:00',
      pickupAddress: '10 Main St',
      foodSafetyConfirmed: false,
    },
    FIXED_NOW,
  );
  assert.match(orderingErrs.availableUntil, /after preparation time/i);

  // Valid payload omits no required fields and includes no remainingQuantity/orgId
  const validValues = {
    title: '  Bakery Loaves ',
    description: '',
    foodCategory: 'BAKERY',
    quantity: '20.5',
    quantityUnit: 'KG',
    preparedAt: '2026-12-09T13:00',
    availableUntil: '2026-12-09T19:00',
    storageInstructions: 'Keep dry',
    allergenInformation: '',
    foodSafetyConfirmed: false,
    pickupAddress: '100 Market St',
  };
  assert.deepEqual(validateDonationForm(validValues, FIXED_NOW), {});
  const payload = buildDonationPayload(validValues);
  assert.deepEqual(payload, {
    title: 'Bakery Loaves',
    description: null,
    foodCategory: 'BAKERY',
    quantity: 20.5,
    quantityUnit: 'KG',
    preparedAt: '2026-12-09T13:00:00',
    availableUntil: '2026-12-09T19:00:00',
    storageInstructions: 'Keep dry',
    allergenInformation: null,
    foodSafetyConfirmed: false,
    pickupAddress: '100 Market St',
  });
  assert.equal('remainingQuantity' in payload, false);
  assert.equal('providerOrganisationId' in payload, false);
});

test('sortDonationsNewestFirst copies array cleanly and formatAnalyticsQuantityDisplay preserves multi-unit separation', () => {
  const raw = [
    { id: 'old', createdAt: '2026-12-08T10:00:00' },
    { id: 'new', createdAt: '2026-12-09T11:00:00' },
  ];
  const sorted = sortDonationsNewestFirst(raw);
  assert.deepEqual(
    sorted.map((d) => d.id),
    ['new', 'old'],
  );
  assert.equal(raw[0].id, 'old', 'Original server response array must not be mutated');

  // Multi-unit overview (recordedCollectedQuantity omitted by backend)
  const multi = formatAnalyticsQuantityDisplay({
    totalVerifiedCollections: 3,
    totalsByUnit: [
      { quantityUnit: 'BOX', verifiedCollectionCount: 1, recordedCollectedQuantity: 4 },
      { quantityUnit: 'KG', verifiedCollectionCount: 2, recordedCollectedQuantity: 16 },
    ],
  });
  assert.equal(multi.isMultiUnit, true);
  assert.equal(multi.scalarText, null);
  assert.equal(multi.unitRows.length, 2);

  // Single-unit overview
  const single = formatAnalyticsQuantityDisplay({
    totalVerifiedCollections: 2,
    totalsByUnit: [
      { quantityUnit: 'KG', verifiedCollectionCount: 2, recordedCollectedQuantity: 12.5 },
    ],
  });
  assert.equal(single.isMultiUnit, false);
  assert.equal(single.scalarText, '12.5 kg');

  // Empty overview
  const empty = formatAnalyticsQuantityDisplay({
    totalVerifiedCollections: 0,
    recordedCollectedQuantity: 0,
    totalsByUnit: [],
  });
  assert.equal(empty.hasData, false);
  assert.equal(empty.scalarText, '0');
});

test('validateDonationForm enforces BigDecimal(10,2) quantity precision and string max lengths', () => {
  const baseValues = {
    title: 'Rice Packs',
    description: '',
    foodCategory: 'COOKED_MEALS',
    quantity: '99999999.99',
    quantityUnit: 'PACKET',
    preparedAt: '2026-12-09T13:00',
    availableUntil: '2026-12-09T19:00',
    storageInstructions: '',
    allergenInformation: '',
    foodSafetyConfirmed: true,
    pickupAddress: '42 Green Rd',
  };
  assert.deepEqual(validateDonationForm(baseValues, FIXED_NOW), {});

  const tooManyDecimals = validateDonationForm({ ...baseValues, quantity: '12.345' }, FIXED_NOW);
  assert.ok(tooManyDecimals.quantity);

  const tooManyIntegers = validateDonationForm({ ...baseValues, quantity: '123456789' }, FIXED_NOW);
  assert.ok(tooManyIntegers.quantity);

  const tooLongDesc = validateDonationForm(
    { ...baseValues, description: 'x'.repeat(2001), storageInstructions: 's'.repeat(501) },
    FIXED_NOW,
  );
  assert.ok(tooLongDesc.description);
  assert.ok(tooLongDesc.storageInstructions);
});
