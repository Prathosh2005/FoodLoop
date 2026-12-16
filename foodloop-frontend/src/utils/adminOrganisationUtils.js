import {
  ADMIN_ORGANISATION_SORT_FIELDS,
  MAX_ADMIN_KEYWORD_LENGTH,
  MAX_ADMIN_REVIEW_TEXT_LENGTH,
  ORGANISATION_TYPES,
  ORGANISATION_VERIFICATION_STATUSES,
} from '../constants/apiConfig.js';
import { extractFormErrors } from './errorUtils.js';

export const ADMIN_ORG_STATUS_META = Object.freeze({
  [ORGANISATION_VERIFICATION_STATUSES.PENDING]: {
    label: 'Pending',
    variant: 'warning',
    description: 'Awaiting administrative verification review.',
  },
  [ORGANISATION_VERIFICATION_STATUSES.VERIFIED]: {
    label: 'Verified',
    variant: 'success',
    description: 'Verified and permitted to participate in operations.',
  },
  [ORGANISATION_VERIFICATION_STATUSES.REJECTED]: {
    label: 'Rejected',
    variant: 'danger',
    description: 'Verification rejected and blocked from operational workflows.',
  },
  [ORGANISATION_VERIFICATION_STATUSES.SUSPENDED]: {
    label: 'Suspended',
    variant: 'danger',
    description: 'Organisation operations suspended.',
  },
});

export const ADMIN_ORG_TYPE_LABELS = Object.freeze({
  [ORGANISATION_TYPES.PROVIDER]: 'Provider',
  [ORGANISATION_TYPES.NGO]: 'NGO',
});

export const ADMIN_ORG_STATUS_FILTER_OPTIONS = Object.freeze([
  { value: '', label: 'All Statuses' },
  { value: ORGANISATION_VERIFICATION_STATUSES.PENDING, label: 'Pending' },
  { value: ORGANISATION_VERIFICATION_STATUSES.VERIFIED, label: 'Verified' },
  { value: ORGANISATION_VERIFICATION_STATUSES.REJECTED, label: 'Rejected' },
  { value: ORGANISATION_VERIFICATION_STATUSES.SUSPENDED, label: 'Suspended' },
]);

export const ADMIN_ORG_TYPE_FILTER_OPTIONS = Object.freeze([
  { value: '', label: 'All Types' },
  { value: ORGANISATION_TYPES.PROVIDER, label: 'Provider' },
  { value: ORGANISATION_TYPES.NGO, label: 'NGO' },
]);

export const ADMIN_ORG_SORT_OPTIONS = Object.freeze([
  { value: 'createdAt:DESC', label: 'Registered: Newest First' },
  { value: 'createdAt:ASC', label: 'Registered: Oldest First' },
  { value: 'updatedAt:DESC', label: 'Recently Updated' },
  { value: 'name:ASC', label: 'Name (A–Z)' },
  { value: 'name:DESC', label: 'Name (Z–A)' },
]);

const ALLOWED_STATUSES = new Set(Object.values(ORGANISATION_VERIFICATION_STATUSES));
const ALLOWED_TYPES = new Set(Object.values(ORGANISATION_TYPES));
const ALLOWED_SORT_FIELDS = new Set(Object.values(ADMIN_ORGANISATION_SORT_FIELDS));

export function createDefaultAdminFilters() {
  return {
    status: '',
    type: '',
    keyword: '',
    sortOption: 'createdAt:DESC',
  };
}

export function parseAdminSortOption(sortOption = 'createdAt:DESC') {
  const [rawField, rawDir] = String(sortOption || '').split(':');
  const sortBy = ALLOWED_SORT_FIELDS.has(rawField)
    ? rawField
    : ADMIN_ORGANISATION_SORT_FIELDS.CREATED_AT;
  const sortDir = String(rawDir || '').toUpperCase() === 'ASC' ? 'ASC' : 'DESC';
  return { sortBy, sortDir };
}

export function getAdminOrganisationStatusMeta(status) {
  return (
    ADMIN_ORG_STATUS_META[status] || {
      label: status || 'Unknown',
      variant: 'neutral',
      description: 'Verification status unavailable.',
    }
  );
}

export function getAdminOrganisationTypeLabel(type) {
  return ADMIN_ORG_TYPE_LABELS[type] || type || 'Unknown';
}

export function canApproveOrganisation(organisation) {
  return Boolean(
    organisation &&
      organisation.verificationStatus === ORGANISATION_VERIFICATION_STATUSES.PENDING,
  );
}

export function canRejectOrganisation(organisation) {
  return Boolean(
    organisation &&
      organisation.verificationStatus === ORGANISATION_VERIFICATION_STATUSES.PENDING,
  );
}

export function validateAdminApprovalNote(reviewNote) {
  if (reviewNote === undefined || reviewNote === null) {
    return { valid: true, error: '', normalizedReviewNote: null };
  }
  if (typeof reviewNote !== 'string') {
    return {
      valid: false,
      error: 'Review note must be text.',
      normalizedReviewNote: null,
    };
  }
  const trimmed = reviewNote.trim();
  if (!trimmed) {
    return { valid: true, error: '', normalizedReviewNote: null };
  }
  if (trimmed.length > MAX_ADMIN_REVIEW_TEXT_LENGTH) {
    return {
      valid: false,
      error: `Review note cannot exceed ${MAX_ADMIN_REVIEW_TEXT_LENGTH} characters.`,
      normalizedReviewNote: trimmed,
    };
  }
  return { valid: true, error: '', normalizedReviewNote: trimmed };
}

export function validateAdminRejectionReason(reason) {
  if (typeof reason !== 'string') {
    return {
      valid: false,
      error: 'Rejection reason is required.',
      normalizedReason: '',
    };
  }
  const trimmed = reason.trim();
  if (!trimmed) {
    return {
      valid: false,
      error: 'Rejection reason is required.',
      normalizedReason: '',
    };
  }
  if (trimmed.length > MAX_ADMIN_REVIEW_TEXT_LENGTH) {
    return {
      valid: false,
      error: `Rejection reason cannot exceed ${MAX_ADMIN_REVIEW_TEXT_LENGTH} characters.`,
      normalizedReason: trimmed,
    };
  }
  return { valid: true, error: '', normalizedReason: trimmed };
}

export function buildAdminOrganisationListParams({
  status,
  type,
  keyword,
  page = 0,
  size = 20,
  sortBy = ADMIN_ORGANISATION_SORT_FIELDS.CREATED_AT,
  sortDir = 'DESC',
} = {}) {
  if (!Number.isInteger(page) || page < 0) {
    throw new Error('Page index must be a non-negative integer.');
  }
  if (!Number.isInteger(size) || size < 1 || size > 50) {
    throw new Error('Page size must be between 1 and 50.');
  }

  const normalizedSortBy = String(sortBy || ADMIN_ORGANISATION_SORT_FIELDS.CREATED_AT).trim();
  if (!ALLOWED_SORT_FIELDS.has(normalizedSortBy)) {
    throw new Error(`Unsupported sort field: ${normalizedSortBy}`);
  }

  const normalizedSortDir = String(sortDir || 'DESC').trim().toUpperCase();
  if (normalizedSortDir !== 'ASC' && normalizedSortDir !== 'DESC') {
    throw new Error(`Unsupported sort direction: ${sortDir}`);
  }

  const params = {
    page,
    size,
    sortBy: normalizedSortBy,
    sortDir: normalizedSortDir,
  };

  if (status !== undefined && status !== null && String(status).trim() !== '') {
    const normalizedStatus = String(status).trim();
    if (!ALLOWED_STATUSES.has(normalizedStatus)) {
      throw new Error(`Unsupported verification status: ${normalizedStatus}`);
    }
    params.status = normalizedStatus;
  }

  if (type !== undefined && type !== null && String(type).trim() !== '') {
    const normalizedType = String(type).trim();
    if (!ALLOWED_TYPES.has(normalizedType)) {
      throw new Error(`Unsupported organisation type: ${normalizedType}`);
    }
    params.type = normalizedType;
  }

  if (keyword !== undefined && keyword !== null) {
    const trimmedKeyword = String(keyword).trim();
    if (trimmedKeyword.length > MAX_ADMIN_KEYWORD_LENGTH) {
      throw new Error(
        `Keyword cannot exceed ${MAX_ADMIN_KEYWORD_LENGTH} characters.`,
      );
    }
    if (trimmedKeyword) {
      params.keyword = trimmedKeyword;
    }
  }

  return params;
}

export function classifyAdminOrganisationError(error) {
  const extracted = extractFormErrors(error);

  if (extracted.status === 409) {
    return {
      ...extracted,
      kind: 'CONFLICT',
      message:
        'This organisation may have already been reviewed by another administrator. Refreshing the latest data is recommended.',
    };
  }

  if (extracted.status === 404) {
    return {
      ...extracted,
      kind: 'NOT_FOUND',
      message: extracted.message || 'Organisation was not found.',
    };
  }

  if (extracted.status === 403) {
    return {
      ...extracted,
      kind: 'FORBIDDEN',
      message:
        error?.response?.data?.message ||
        'Access denied. Active PLATFORM_ADMIN permissions are required.',
    };
  }

  if (extracted.status === 400) {
    return {
      ...extracted,
      kind: 'VALIDATION_OR_STATE',
    };
  }

  return {
    ...extracted,
    kind: 'ERROR',
  };
}
