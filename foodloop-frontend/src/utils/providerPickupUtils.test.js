import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import test from 'node:test';
import { fileURLToPath } from 'node:url';
import {
  ORGANISATION_VERIFICATION_STATUSES,
  PICKUP_STATUSES,
} from '../constants/apiConfig.js';
import { PICKUP_STATUS_FILTER_OPTIONS } from './ngoPickupUtils.js';
import {
  canCancelProviderPickup,
  canConfirmProviderPickup,
  canFailProviderPickup,
  canGenerateVerificationQr,
  classifyProviderPickupError,
  didPickupStatusChange,
  formatQrExpiry,
  getProviderPickupStatusMeta,
  getQrRemainingTime,
  shouldFetchProviderPickups,
  shouldRefreshOnQrModalClose,
  validateProviderPickupReason,
} from './providerPickupUtils.js';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const SRC_ROOT = path.resolve(__dirname, '..');

const { VERIFIED, PENDING, REJECTED, SUSPENDED } =
  ORGANISATION_VERIFICATION_STATUSES;
const { SCHEDULED, CONFIRMED, IN_PROGRESS, COMPLETED, CANCELLED, FAILED } =
  PICKUP_STATUSES;

test('shouldFetchProviderPickups allows only VERIFIED providers', () => {
  assert.equal(shouldFetchProviderPickups(VERIFIED), true);
  assert.equal(shouldFetchProviderPickups(PENDING), false);
  assert.equal(shouldFetchProviderPickups(REJECTED), false);
  assert.equal(shouldFetchProviderPickups(SUSPENDED), false);
  assert.equal(shouldFetchProviderPickups(undefined), false);
});

test('canConfirmProviderPickup allows confirmation only for VERIFIED + SCHEDULED pickups', () => {
  assert.equal(canConfirmProviderPickup({ status: SCHEDULED }, VERIFIED), true);

  for (const status of [CONFIRMED, IN_PROGRESS, COMPLETED, CANCELLED, FAILED]) {
    assert.equal(canConfirmProviderPickup({ status }, VERIFIED), false);
  }

  for (const orgStatus of [PENDING, REJECTED, SUSPENDED]) {
    assert.equal(
      canConfirmProviderPickup({ status: SCHEDULED }, orgStatus),
      false,
    );
  }

  assert.equal(canConfirmProviderPickup(null, VERIFIED), false);
});

test('canGenerateVerificationQr allows QR generation only for VERIFIED + IN_PROGRESS pickups', () => {
  assert.equal(
    canGenerateVerificationQr({ status: IN_PROGRESS }, VERIFIED),
    true,
  );

  for (const status of [SCHEDULED, CONFIRMED, COMPLETED, CANCELLED, FAILED]) {
    assert.equal(canGenerateVerificationQr({ status }, VERIFIED), false);
  }

  for (const orgStatus of [PENDING, REJECTED, SUSPENDED]) {
    assert.equal(
      canGenerateVerificationQr({ status: IN_PROGRESS }, orgStatus),
      false,
    );
  }
});

test('canCancelProviderPickup and canFailProviderPickup respect lifecycle rules', () => {
  assert.equal(canCancelProviderPickup({ status: SCHEDULED }, VERIFIED), true);
  assert.equal(canCancelProviderPickup({ status: CONFIRMED }, VERIFIED), true);
  assert.equal(
    canCancelProviderPickup({ status: IN_PROGRESS }, VERIFIED),
    false,
  );
  assert.equal(canCancelProviderPickup({ status: COMPLETED }, VERIFIED), false);

  assert.equal(canFailProviderPickup({ status: SCHEDULED }, VERIFIED), true);
  assert.equal(canFailProviderPickup({ status: CONFIRMED }, VERIFIED), true);
  assert.equal(canFailProviderPickup({ status: IN_PROGRESS }, VERIFIED), true);
  assert.equal(canFailProviderPickup({ status: COMPLETED }, VERIFIED), false);
  assert.equal(canFailProviderPickup({ status: CANCELLED }, VERIFIED), false);
  assert.equal(canFailProviderPickup({ status: FAILED }, VERIFIED), false);
});

test('getProviderPickupStatusMeta returns metadata and fallback for unknown status', () => {
  assert.equal(getProviderPickupStatusMeta(SCHEDULED).label, 'Scheduled');
  assert.equal(getProviderPickupStatusMeta(IN_PROGRESS).label, 'In Progress');
  assert.equal(getProviderPickupStatusMeta('CUSTOM').variant, 'neutral');
});

test('validateProviderPickupReason delegates reason validation cleanly', () => {
  assert.equal(validateProviderPickupReason('   ').valid, false);
  const ok = validateProviderPickupReason('  Provider unavailable at gate  ');
  assert.equal(ok.valid, true);
  assert.equal(ok.normalizedReason, 'Provider unavailable at gate');
});

test('getQrRemainingTime calculates countdown accurately and marks expired tokens', () => {
  const now = new Date(2026, 11, 9, 14, 0, 0); // local 14:00:00
  const active = getQrRemainingTime('2026-12-09T14:05:30', now);
  assert.equal(active.isValid, true);
  assert.equal(active.isExpired, false);
  assert.equal(active.totalSeconds, 330);
  assert.equal(active.formatted, '05:30');

  const expired = getQrRemainingTime('2026-12-09T13:59:59', now);
  assert.equal(expired.isValid, true);
  assert.equal(expired.isExpired, true);
  assert.equal(expired.totalSeconds, 0);
  assert.equal(expired.formatted, '00:00 (Expired)');

  const invalid = getQrRemainingTime('not-a-timestamp', now);
  assert.equal(invalid.isValid, false);
  assert.equal(invalid.isExpired, true);
});

test('formatQrExpiry formats backend timestamp cleanly', () => {
  const formatted = formatQrExpiry('2026-12-09T14:15:00');
  assert.equal(typeof formatted, 'string');
  assert.ok(formatted.length > 0 && formatted !== '—');
});

test('classifyProviderPickupError preserves 403 error without hiding conflict messages', () => {
  const forbidden = classifyProviderPickupError({
    response: { status: 403, data: {} },
  });
  assert.equal(forbidden.status, 403);
  assert.match(forbidden.message, /VERIFIED PROVIDER/i);
});

test('shouldRefreshOnQrModalClose and didPickupStatusChange prevent redundant refreshes when QR was unused', () => {
  assert.equal(shouldRefreshOnQrModalClose(undefined), false);
  assert.equal(shouldRefreshOnQrModalClose({ qrGenerated: false }), false);
  assert.equal(shouldRefreshOnQrModalClose({ qrGenerated: true }), true);

  assert.equal(didPickupStatusChange(null, { status: COMPLETED }), false);
  assert.equal(
    didPickupStatusChange({ status: IN_PROGRESS }, { status: IN_PROGRESS }),
    false,
  );
  assert.equal(
    didPickupStatusChange({ status: IN_PROGRESS }, { status: COMPLETED }),
    true,
  );
  assert.equal(
    didPickupStatusChange({ status: IN_PROGRESS }, { status: FAILED }),
    true,
  );
});

test('ProviderPickupsSection passes options prop to Select with all expected pickup statuses', () => {
  const sectionSource = fs.readFileSync(
    path.join(SRC_ROOT, 'components/provider/ProviderPickupsSection.jsx'),
    'utf8',
  );

  assert.match(sectionSource, /options=\{PICKUP_STATUS_FILTER_OPTIONS\}/);
  assert.equal(/<option\b/.test(sectionSource), false);

  assert.deepEqual(
    PICKUP_STATUS_FILTER_OPTIONS.map((opt) => opt.value),
    ['', SCHEDULED, CONFIRMED, IN_PROGRESS, COMPLETED, CANCELLED, FAILED],
  );
});

test('ProviderQrModal and ProviderPickupDetailModal propagate qrGenerated close state and stay free of undefined Tailwind tokens', () => {
  const targetFiles = [
    'components/provider/ProviderPickupDetailModal.jsx',
    'components/provider/ProviderPickupsSection.jsx',
    'components/provider/ProviderQrModal.jsx',
    'components/ngo/NgoCollectionVerificationModal.jsx',
  ];

  for (const relPath of targetFiles) {
    const content = fs.readFileSync(path.join(SRC_ROOT, relPath), 'utf8');
    assert.equal(
      /\b(ink-primary|ink-secondary|ink-muted|surface-muted|backdrop-blur-xs)\b/.test(
        content,
      ),
      false,
      `Found undefined Tailwind class in ${relPath}`,
    );
  }

  const qrModalSource = fs.readFileSync(
    path.join(SRC_ROOT, 'components/provider/ProviderQrModal.jsx'),
    'utf8',
  );
  assert.match(qrModalSource, /onClose\?\.\(\{\s*qrGenerated\s*\}\)/);

  const detailModalSource = fs.readFileSync(
    path.join(SRC_ROOT, 'components/provider/ProviderPickupDetailModal.jsx'),
    'utf8',
  );
  assert.match(detailModalSource, /shouldRefreshOnQrModalClose/);
  assert.match(detailModalSource, /didPickupStatusChange/);
  assert.match(detailModalSource, /onPickupMutated\?\.\(refreshed\)/);
});
