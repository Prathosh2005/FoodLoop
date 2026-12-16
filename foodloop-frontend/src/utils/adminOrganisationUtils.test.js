import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import test from 'node:test';
import { fileURLToPath } from 'node:url';
import {
  ORGANISATION_TYPES,
  ORGANISATION_VERIFICATION_STATUSES,
} from '../constants/apiConfig.js';
import {
  canApproveOrganisation,
  canRejectOrganisation,
  classifyAdminOrganisationError,
  createDefaultAdminFilters,
  getAdminOrganisationStatusMeta,
  getAdminOrganisationTypeLabel,
  parseAdminSortOption,
  validateAdminApprovalNote,
  validateAdminRejectionReason,
} from './adminOrganisationUtils.js';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const SRC_ROOT = path.resolve(__dirname, '..');

test('admin status metadata and type labels cover all domain enums', () => {
  assert.equal(getAdminOrganisationStatusMeta(ORGANISATION_VERIFICATION_STATUSES.PENDING).variant, 'warning');
  assert.equal(getAdminOrganisationStatusMeta(ORGANISATION_VERIFICATION_STATUSES.VERIFIED).variant, 'success');
  assert.equal(getAdminOrganisationStatusMeta(ORGANISATION_VERIFICATION_STATUSES.REJECTED).variant, 'danger');
  assert.equal(getAdminOrganisationStatusMeta(ORGANISATION_VERIFICATION_STATUSES.SUSPENDED).variant, 'danger');
  assert.equal(getAdminOrganisationStatusMeta('UNKNOWN').variant, 'neutral');

  assert.equal(getAdminOrganisationTypeLabel(ORGANISATION_TYPES.PROVIDER), 'Provider');
  assert.equal(getAdminOrganisationTypeLabel(ORGANISATION_TYPES.NGO), 'NGO');
});

test('approve and reject eligibility are restricted strictly to PENDING organisations', () => {
  assert.equal(canApproveOrganisation({ verificationStatus: ORGANISATION_VERIFICATION_STATUSES.PENDING }), true);
  assert.equal(canRejectOrganisation({ verificationStatus: ORGANISATION_VERIFICATION_STATUSES.PENDING }), true);

  for (const status of [
    ORGANISATION_VERIFICATION_STATUSES.VERIFIED,
    ORGANISATION_VERIFICATION_STATUSES.REJECTED,
    ORGANISATION_VERIFICATION_STATUSES.SUSPENDED,
  ]) {
    assert.equal(canApproveOrganisation({ verificationStatus: status }), false);
    assert.equal(canRejectOrganisation({ verificationStatus: status }), false);
  }

  assert.equal(canApproveOrganisation(null), false);
  assert.equal(canRejectOrganisation(null), false);
});

test('admin note and rejection reason validation enforce trimming and 500-char limit', () => {
  assert.deepEqual(validateAdminApprovalNote(null), {
    valid: true,
    error: '',
    normalizedReviewNote: null,
  });
  assert.deepEqual(validateAdminApprovalNote('   '), {
    valid: true,
    error: '',
    normalizedReviewNote: null,
  });
  assert.deepEqual(validateAdminApprovalNote('  All good  '), {
    valid: true,
    error: '',
    normalizedReviewNote: 'All good',
  });
  assert.equal(validateAdminApprovalNote('x'.repeat(501)).valid, false);

  assert.equal(validateAdminRejectionReason('').valid, false);
  assert.equal(validateAdminRejectionReason('   ').valid, false);
  assert.equal(validateAdminRejectionReason('x'.repeat(501)).valid, false);
  assert.deepEqual(validateAdminRejectionReason('  Missing document  '), {
    valid: true,
    error: '',
    normalizedReason: 'Missing document',
  });
});

test('filter defaults, sort parsing, and error classification behave consistently', () => {
  const defaults = createDefaultAdminFilters();
  assert.equal(defaults.status, '');
  assert.equal(defaults.type, '');
  assert.equal(defaults.keyword, '');
  assert.deepEqual(parseAdminSortOption(defaults.sortOption), {
    sortBy: 'createdAt',
    sortDir: 'DESC',
  });
  assert.deepEqual(parseAdminSortOption('name:ASC'), {
    sortBy: 'name',
    sortDir: 'ASC',
  });

  const conflict = classifyAdminOrganisationError({ response: { status: 409, data: {} } });
  assert.equal(conflict.kind, 'CONFLICT');
  assert.match(conflict.message, /another administrator/i);

  const forbidden = classifyAdminOrganisationError({ response: { status: 403, data: {} } });
  assert.equal(forbidden.kind, 'FORBIDDEN');
  assert.match(forbidden.message, /PLATFORM_ADMIN/i);
});

test('AdminDashboardPage and AdminOrganisationDetailModal enforce stale-response guards, page reset, double-submit lock, and valid Tailwind tokens', () => {
  const dashboardSource = fs.readFileSync(
    path.join(SRC_ROOT, 'pages/admin/AdminDashboardPage.jsx'),
    'utf8',
  );
  const modalSource = fs.readFileSync(
    path.join(SRC_ROOT, 'components/admin/AdminOrganisationDetailModal.jsx'),
    'utf8',
  );

  assert.match(dashboardSource, /listSeqRef/);
  assert.match(dashboardSource, /page:\s*0/);
  assert.match(dashboardSource, /resolveRecoveryPage/);
  assert.match(dashboardSource, /getPaginationMeta/);

  assert.match(modalSource, /isMutatingRef/);
  assert.match(modalSource, /detailSeqRef/);
  assert.match(modalSource, /canApproveOrganisation/);
  assert.match(modalSource, /canRejectOrganisation/);

  for (const source of [dashboardSource, modalSource]) {
    assert.equal(
      /\b(ink-primary|ink-secondary|ink-muted|surface-muted|backdrop-blur-xs)\b/.test(
        source,
      ),
      false,
    );
  }
});
