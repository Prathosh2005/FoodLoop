import {
  DONATION_REQUEST_STATUSES,
  DONATION_STATUSES,
  MAX_PROVIDER_RESPONSE_LENGTH,
  ORGANISATION_VERIFICATION_STATUSES,
} from '../constants/apiConfig.js';

export const REQUEST_STATUS_META = Object.freeze({
  [DONATION_REQUEST_STATUSES.PENDING]: { label: 'Pending', variant: 'warning' },
  [DONATION_REQUEST_STATUSES.APPROVED]: { label: 'Approved', variant: 'success' },
  [DONATION_REQUEST_STATUSES.REJECTED]: { label: 'Rejected', variant: 'danger' },
  [DONATION_REQUEST_STATUSES.CANCELLED]: { label: 'Cancelled', variant: 'neutral' },
});

export const REQUEST_STATUS_FILTER_OPTIONS = Object.freeze([
  { value: '', label: 'All Statuses' },
  { value: DONATION_REQUEST_STATUSES.PENDING, label: 'Pending' },
  { value: DONATION_REQUEST_STATUSES.APPROVED, label: 'Approved' },
  { value: DONATION_REQUEST_STATUSES.REJECTED, label: 'Rejected' },
  { value: DONATION_REQUEST_STATUSES.CANCELLED, label: 'Cancelled' },
]);

export function getRequestStatusMeta(status) {
  return (
    REQUEST_STATUS_META[status] || {
      label: status || 'Unknown',
      variant: 'neutral',
    }
  );
}

/**
 * Only non-DRAFT donations can have incoming NGO requests.
 */
export function canDonationHaveRequests(donation) {
  return Boolean(donation && donation.status && donation.status !== DONATION_STATUSES.DRAFT);
}

/**
 * Prevents guaranteed-403 fetches when the provider organisation is not VERIFIED.
 */
export function shouldFetchIncomingRequests(donation, verificationStatus) {
  return (
    canDonationHaveRequests(donation) &&
    verificationStatus === ORGANISATION_VERIFICATION_STATUSES.VERIFIED
  );
}

/**
 * Only PENDING requests can be approved or rejected by a VERIFIED provider.
 */
export function canDecideDonationRequest(request, verificationStatus) {
  return Boolean(
    request &&
      request.status === DONATION_REQUEST_STATUSES.PENDING &&
      verificationStatus === ORGANISATION_VERIFICATION_STATUSES.VERIFIED,
  );
}

export function validateRejectReasonInput(value) {
  if (value === undefined || value === null) {
    return { valid: true, error: '', normalizedReason: null };
  }
  const trimmed = String(value).trim();
  if (!trimmed) {
    return { valid: true, error: '', normalizedReason: null };
  }
  if (trimmed.length > MAX_PROVIDER_RESPONSE_LENGTH) {
    return {
      valid: false,
      error: `Provider response cannot exceed ${MAX_PROVIDER_RESPONSE_LENGTH} characters`,
      normalizedReason: trimmed,
    };
  }
  return { valid: true, error: '', normalizedReason: trimmed };
}

export function createInitialIncomingRequestsModalState() {
  return {
    statusFilter: '',
    page: 0,
    requestsPage: null,
    isLoading: false,
    loadError: '',
    selectedRequest: null,
    pendingDecision: null, // 'approve' | 'reject' | null
    rejectReason: '',
    rejectFieldError: '',
    mutationError: '',
    mutationFeedback: '',
    isMutating: false,
  };
}

/**
 * Resets pagination to page 0 and clears active confirmation state when changing status filters.
 */
export function applyRequestStatusFilter(prevState, nextStatus) {
  return {
    ...prevState,
    statusFilter: nextStatus || '',
    page: 0,
    pendingDecision: null,
    rejectReason: '',
    rejectFieldError: '',
    mutationError: '',
  };
}

/**
 * Reconciles selectedRequest after a paginated list refresh or mutation while keeping
 * returned details visible even if a status filter excludes the newly updated status.
 */
export function reconcileSelectedRequest(items = [], currentSelected = null, updatedRequest = null) {
  if (updatedRequest && updatedRequest.id) {
    const matchInList = items.find((item) => item.id === updatedRequest.id);
    if (matchInList) {
      return {
        ...matchInList,
        ...updatedRequest,
      };
    }
    return updatedRequest;
  }

  if (currentSelected && currentSelected.id) {
    const matchInList = items.find((item) => item.id === currentSelected.id);
    if (matchInList) {
      return matchInList;
    }
  }

  return items.length > 0 ? items[0] : null;
}
