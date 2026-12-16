import { useCallback, useEffect, useRef, useState } from 'react';
import {
  AlertCircle,
  CheckCircle2,
  ChevronLeft,
  ChevronRight,
  ClipboardList,
  MessageSquareText,
  RefreshCw,
  ShieldAlert,
  ThumbsDown,
  ThumbsUp,
  X,
} from 'lucide-react';
import {
  DONATION_REQUEST_STATUSES,
  MAX_PROVIDER_RESPONSE_LENGTH,
  ORGANISATION_VERIFICATION_STATUSES,
} from '../../constants/apiConfig';
import {
  approveDonationRequest,
  getIncomingDonationRequests,
  rejectDonationRequest,
} from '../../services/donationRequestService';
import {
  canDecideDonationRequest,
  canDonationHaveRequests,
  reconcileSelectedRequest,
  REQUEST_STATUS_FILTER_OPTIONS,
  shouldFetchIncomingRequests,
  validateRejectReasonInput,
} from '../../utils/donationRequestUtils';
import { formatDisplayDateTime, getQuantityUnitLabel } from '../../utils/donationUtils';
import { extractFormErrors, normalizeApiError } from '../../utils/errorUtils';
import { getPaginationMeta, resolveRecoveryPage } from '../../utils/paginationUtils';
import { Button, Card, LoadingIndicator, Modal, Select, Textarea } from '../ui';
import { DonationStatusBadge } from './DonationStatusBadge';
import { RequestStatusBadge } from './RequestStatusBadge';

const PAGE_SIZE = 10;

export function IncomingRequestsModal({
  donation,
  verificationStatus,
  onClose,
  onRequestMutated,
}) {
  const donationId = donation?.id ?? null;
  const isVerifiedProvider =
    verificationStatus === ORGANISATION_VERIFICATION_STATUSES.VERIFIED;
  const donationEligible = canDonationHaveRequests(donation);
  const canFetch = shouldFetchIncomingRequests(donation, verificationStatus);

  const [query, setQuery] = useState({
    donationId: null,
    statusFilter: '',
    page: 0,
    refreshTick: 0,
  });
  const [requestsPage, setRequestsPage] = useState(null);
  const [isLoading, setIsLoading] = useState(false);
  const [loadError, setLoadError] = useState('');
  const [selectedRequest, setSelectedRequest] = useState(null);

  const [pendingDecision, setPendingDecision] = useState(null); // 'approve' | 'reject' | null
  const [rejectReason, setRejectReason] = useState('');
  const [rejectFieldError, setRejectFieldError] = useState('');
  const [mutationError, setMutationError] = useState('');
  const [mutationFeedback, setMutationFeedback] = useState('');
  const [isMutating, setIsMutating] = useState(false);

  const isMountedRef = useRef(true);
  const requestsSeqRef = useRef(0);
  const selectedRequestRef = useRef(null);
  const pendingUpdatedRequestRef = useRef(null);

  useEffect(() => {
    selectedRequestRef.current = selectedRequest;
  }, [selectedRequest]);

  useEffect(() => {
    isMountedRef.current = true;
    return () => {
      isMountedRef.current = false;
    };
  }, []);

  // Reset all internal state cleanly when closing or switching donations
  useEffect(() => {
    requestsSeqRef.current += 1;
    pendingUpdatedRequestRef.current = null;
    selectedRequestRef.current = null;

    setRequestsPage(null);
    setIsLoading(false);
    setLoadError('');
    setSelectedRequest(null);
    setPendingDecision(null);
    setRejectReason('');
    setRejectFieldError('');
    setMutationError('');
    setMutationFeedback('');
    setIsMutating(false);

    setQuery({
      donationId,
      statusFilter: '',
      page: 0,
      refreshTick: 0,
    });
  }, [donationId]);

  const fetchRequests = useCallback(async (targetDonationId, statusFilter, page) => {
    const requestSeq = ++requestsSeqRef.current;
    setIsLoading(true);
    setLoadError('');

    try {
      const paged = await getIncomingDonationRequests(targetDonationId, {
        status: statusFilter || undefined,
        page,
        size: PAGE_SIZE,
      });

      if (!isMountedRef.current || requestSeq !== requestsSeqRef.current) {
        return;
      }

      const recoveryPage = resolveRecoveryPage(paged, page);
      if (recoveryPage !== null) {
        setQuery((prev) => ({
          ...prev,
          page: recoveryPage,
        }));
        return;
      }

      const items = paged.content;
      const pendingUpdated = pendingUpdatedRequestRef.current;
      pendingUpdatedRequestRef.current = null;

      setRequestsPage(paged);
      setSelectedRequest(
        reconcileSelectedRequest(items, selectedRequestRef.current, pendingUpdated),
      );
    } catch (err) {
      if (!isMountedRef.current || requestSeq !== requestsSeqRef.current) {
        return;
      }
      pendingUpdatedRequestRef.current = null;
      setLoadError(normalizeApiError(err).message);
    } finally {
      if (isMountedRef.current && requestSeq === requestsSeqRef.current) {
        setIsLoading(false);
      }
    }
  }, []);

  useEffect(() => {
    if (!donationId || !canFetch || query.donationId !== donationId) {
      return;
    }
    fetchRequests(donationId, query.statusFilter, query.page);
  }, [
    donationId,
    canFetch,
    query.donationId,
    query.statusFilter,
    query.page,
    query.refreshTick,
    fetchRequests,
  ]);

  if (!donation) {
    return null;
  }

  const items = requestsPage?.content || [];
  const canDecideSelected = canDecideDonationRequest(selectedRequest, verificationStatus);

  const handleStatusFilterChange = (event) => {
    const nextStatus = event.target.value;
    pendingUpdatedRequestRef.current = null;
    setPendingDecision(null);
    setRejectReason('');
    setRejectFieldError('');
    setMutationError('');
    setMutationFeedback('');
    setQuery((prev) => ({
      ...prev,
      statusFilter: nextStatus,
      page: 0,
    }));
  };

  const handlePageChange = (nextPage) => {
    if (nextPage < 0 || isLoading || isMutating) {
      return;
    }
    pendingUpdatedRequestRef.current = null;
    setPendingDecision(null);
    setRejectReason('');
    setRejectFieldError('');
    setMutationError('');
    setQuery((prev) => ({
      ...prev,
      page: nextPage,
    }));
  };

  const handleSelectRequest = (req) => {
    if (isMutating) {
      return;
    }
    setSelectedRequest(req);
    setPendingDecision(null);
    setRejectReason('');
    setRejectFieldError('');
    setMutationError('');
    setMutationFeedback('');
  };

  const handleOpenDecision = (decision) => {
    if (!canDecideSelected || isMutating) {
      return;
    }
    setPendingDecision(decision);
    setRejectReason('');
    setRejectFieldError('');
    setMutationError('');
    setMutationFeedback('');
  };

  const handleCancelDecision = () => {
    if (isMutating) {
      return;
    }
    setPendingDecision(null);
    setRejectReason('');
    setRejectFieldError('');
    setMutationError('');
  };

  const handleRefresh = () => {
    if (!canFetch || isLoading || isMutating) {
      return;
    }
    setQuery((prev) => ({
      ...prev,
      refreshTick: prev.refreshTick + 1,
    }));
  };

  const handleConfirmDecision = async () => {
    if (!selectedRequest || !pendingDecision || isMutating || !isVerifiedProvider) {
      return;
    }

    if (pendingDecision === 'reject') {
      const check = validateRejectReasonInput(rejectReason);
      if (!check.valid) {
        setRejectFieldError(check.error);
        return;
      }
    }

    const activeDecision = pendingDecision;
    const targetRequestId = selectedRequest.id;
    setMutationError('');
    setMutationFeedback('');
    setRejectFieldError('');
    setIsMutating(true);

    try {
      const updated =
        activeDecision === 'approve'
          ? await approveDonationRequest(targetRequestId)
          : await rejectDonationRequest(targetRequestId, { providerResponse: rejectReason });

      if (!isMountedRef.current) {
        return;
      }

      pendingUpdatedRequestRef.current = updated;
      setSelectedRequest(updated);
      setPendingDecision(null);
      setRejectReason('');
      setRejectFieldError('');
      setMutationFeedback(
        activeDecision === 'approve'
          ? `Approved request from ${updated.ngoOrganisationName || 'NGO'} for ${updated.requestedQuantity} ${getQuantityUnitLabel(updated.quantityUnit)}.`
          : `Rejected request from ${updated.ngoOrganisationName || 'NGO'}.`,
      );

      setQuery((prev) => ({
        ...prev,
        refreshTick: prev.refreshTick + 1,
      }));

      if (onRequestMutated) {
        onRequestMutated(updated, activeDecision);
      }
    } catch (err) {
      if (!isMountedRef.current) {
        return;
      }
      const extracted = extractFormErrors(err);
      if (extracted.status === 400 && extracted.fieldErrors?.providerResponse) {
        setRejectFieldError(extracted.fieldErrors.providerResponse);
      }
      setMutationError(extracted.message);
    } finally {
      if (isMountedRef.current) {
        setIsMutating(false);
      }
    }
  };

  const {
    currentPage,
    totalElements,
    hasPrevious,
    hasNext,
    shouldShowPagination,
    displayTotalPages,
  } = getPaginationMeta(requestsPage, query.page);

  return (
    <Modal
      isOpen={Boolean(donation)}
      onClose={onClose}
      closeDisabled={isMutating}
      labelledBy="incoming-requests-modal-title"
      maxWidthClass="max-w-4xl"
      cardClassName="flex flex-col overflow-hidden"
    >
        <div className="flex items-start justify-between gap-4 border-b border-surface-border bg-white px-6 py-4">
          <div className="min-w-0 space-y-1">
            <div className="flex flex-wrap items-center gap-2.5">
              <h2
                id="incoming-requests-modal-title"
                className="text-lg font-bold text-slate-900"
              >
                Incoming NGO Requests
              </h2>
              <DonationStatusBadge status={donation.status} />
            </div>
            <p className="truncate text-xs text-slate-600">
              <strong className="font-semibold text-slate-800">{donation.title}</strong> &bull; Total
              Quantity: {donation.quantity} {getQuantityUnitLabel(donation.quantityUnit)}
              {donation.remainingQuantity !== undefined && donation.remainingQuantity !== null && (
                <>
                  {' '}
                  &bull; Remaining:{' '}
                  <strong className="font-semibold text-brand-800">
                    {donation.remainingQuantity} {getQuantityUnitLabel(donation.quantityUnit)}
                  </strong>
                </>
              )}
            </p>
          </div>

          <button
            type="button"
            onClick={onClose}
            disabled={isMutating}
            className="rounded-lg p-1.5 text-slate-500 hover:bg-surface-warm hover:text-slate-800 disabled:opacity-50"
            aria-label="Close incoming requests"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <div className="flex-1 overflow-y-auto p-6">
          {!isVerifiedProvider ? (
            <div
              role="alert"
              className="flex items-start gap-3 rounded-xl border border-amber-200 bg-amber-50 p-4 text-sm text-amber-950"
            >
              <ShieldAlert className="mt-0.5 h-5 w-5 shrink-0 text-amber-700" aria-hidden="true" />
              <div className="space-y-1">
                <p className="font-semibold">Organisation Verification Required</p>
                <p className="text-xs leading-relaxed text-amber-900">
                  Your provider organisation currently has{' '}
                  <strong>{verificationStatus || 'UNKNOWN'}</strong> status. Only{' '}
                  <strong>VERIFIED</strong> provider organisations can view, approve, or reject
                  incoming NGO donation requests.
                </p>
              </div>
            </div>
          ) : !donationEligible ? (
            <div className="flex items-start gap-3 rounded-xl border border-surface-border bg-surface-warm p-4 text-sm text-slate-800">
              <ClipboardList className="mt-0.5 h-5 w-5 shrink-0 text-slate-500" aria-hidden="true" />
              <div className="space-y-1">
                <p className="font-semibold">Draft Donations Cannot Receive Requests</p>
                <p className="text-xs text-slate-600">
                  Publish this donation to make it discoverable to verified NGOs before incoming
                  requests can be submitted.
                </p>
              </div>
            </div>
          ) : (
            <div className="space-y-5">
              {/* Filter & Refresh toolbar */}
              <div className="flex flex-col gap-3 rounded-xl border border-surface-border bg-surface-warm p-3.5 sm:flex-row sm:items-end sm:justify-between">
                <div className="w-full sm:max-w-xs">
                  <Select
                    label="Filter by Status"
                    value={query.statusFilter}
                    options={REQUEST_STATUS_FILTER_OPTIONS}
                    onChange={handleStatusFilterChange}
                    disabled={isMutating}
                  />
                </div>

                <div className="flex items-center justify-between gap-3 sm:justify-end">
                  <span className="text-xs font-medium text-slate-600">
                    {totalElements} {totalElements === 1 ? 'request' : 'requests'} found
                  </span>
                  <Button
                    variant="outline"
                    size="sm"
                    onClick={handleRefresh}
                    disabled={isLoading || isMutating}
                  >
                    <RefreshCw
                      className={`h-3.5 w-3.5 ${isLoading ? 'animate-spin' : ''}`}
                      aria-hidden="true"
                    />
                    <span>Refresh</span>
                  </Button>
                </div>
              </div>

              {mutationFeedback && (
                <div
                  role="status"
                  className="flex items-start gap-2.5 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm text-emerald-900"
                >
                  <CheckCircle2
                    className="mt-0.5 h-4 w-4 shrink-0 text-emerald-700"
                    aria-hidden="true"
                  />
                  <span>{mutationFeedback}</span>
                </div>
              )}

              {mutationError && (
                <div
                  role="alert"
                  className="flex flex-wrap items-start justify-between gap-3 rounded-xl border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-900"
                >
                  <div className="flex items-start gap-2.5">
                    <AlertCircle
                      className="mt-0.5 h-4 w-4 shrink-0 text-red-700"
                      aria-hidden="true"
                    />
                    <span>{mutationError}</span>
                  </div>
                  <Button
                    variant="secondary"
                    size="sm"
                    onClick={handleRefresh}
                    disabled={isLoading || isMutating}
                  >
                    Refresh List
                  </Button>
                </div>
              )}

              {loadError && !requestsPage ? (
                <Card className="border-red-200 bg-red-50/70" padding="md">
                  <div className="flex flex-wrap items-center justify-between gap-3">
                    <div className="flex items-start gap-2.5 text-sm text-red-900">
                      <AlertCircle
                        className="mt-0.5 h-4 w-4 shrink-0 text-red-700"
                        aria-hidden="true"
                      />
                      <div>
                        <p className="font-semibold">Unable to load incoming requests</p>
                        <p className="text-xs text-red-800">{loadError}</p>
                      </div>
                    </div>
                    <Button variant="secondary" size="sm" onClick={handleRefresh}>
                      <RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />
                      <span>Retry</span>
                    </Button>
                  </div>
                </Card>
              ) : isLoading && !requestsPage ? (
                <div className="flex justify-center py-12">
                  <LoadingIndicator label="Loading incoming NGO requests..." />
                </div>
              ) : (
                <>
                  {loadError && (
                    <div
                      role="alert"
                      className="flex items-center justify-between gap-2 rounded-xl border border-red-200 bg-red-50 px-4 py-2.5 text-xs text-red-900"
                    >
                      <span>Refresh failed: {loadError}</span>
                      <Button variant="outline" size="sm" onClick={handleRefresh}>
                        Retry
                      </Button>
                    </div>
                  )}

                  {items.length === 0 && !selectedRequest ? (
                    <Card padding="lg" className="text-center">
                      <div className="mx-auto flex h-11 w-11 items-center justify-center rounded-xl bg-brand-50 text-brand-700">
                        <ClipboardList className="h-5 w-5" aria-hidden="true" />
                      </div>
                      <h3 className="mt-3 text-sm font-bold text-slate-900">
                        No incoming requests found
                      </h3>
                      <p className="mx-auto mt-1 max-w-md text-xs text-slate-600">
                        {query.statusFilter
                          ? `No requests currently match the "${query.statusFilter}" filter for this donation.`
                          : 'Verified NGOs have not submitted any requests for this donation yet.'}
                      </p>
                    </Card>
                  ) : (
                    <div className="grid gap-5 lg:grid-cols-12">
                      {/* Request list column */}
                      <div className="space-y-3 lg:col-span-6">
                        {items.length === 0 ? (
                          <Card padding="md" className="text-center text-xs text-slate-600">
                            No remaining requests match the active filter on this page.
                          </Card>
                        ) : (
                          <div className="space-y-2.5" role="list" aria-label="Incoming request list">
                            {items.map((req) => {
                              const isSelected = selectedRequest?.id === req.id;
                              return (
                                <button
                                  key={req.id}
                                  type="button"
                                  onClick={() => handleSelectRequest(req)}
                                  disabled={isMutating}
                                  className={`w-full rounded-xl border p-3.5 text-left transition-colors focus:outline-none focus:ring-2 focus:ring-brand-200 ${
                                    isSelected
                                      ? 'border-brand-600 bg-brand-50/50 shadow-sm'
                                      : 'border-surface-border bg-white hover:border-brand-300 hover:bg-surface-warm/60'
                                  }`}
                                >
                                  <div className="flex flex-wrap items-start justify-between gap-2">
                                    <div className="min-w-0">
                                      <p className="truncate text-sm font-bold text-slate-900">
                                        {req.ngoOrganisationName || 'Verified NGO'}
                                      </p>
                                      <p className="mt-0.5 text-xs font-medium text-slate-700">
                                        Requested:{' '}
                                        <span className="font-bold text-brand-800">
                                          {req.requestedQuantity}{' '}
                                          {getQuantityUnitLabel(req.quantityUnit)}
                                        </span>
                                      </p>
                                    </div>
                                    <RequestStatusBadge status={req.status} />
                                  </div>

                                  {req.message && (
                                    <p className="mt-2 line-clamp-2 text-xs text-slate-600">
                                      &ldquo;{req.message}&rdquo;
                                    </p>
                                  )}

                                  <p className="mt-2 text-[11px] text-slate-500">
                                    Submitted: {formatDisplayDateTime(req.createdAt)}
                                  </p>
                                </button>
                              );
                            })}
                          </div>
                        )}

                        {shouldShowPagination && (
                          <div className="flex items-center justify-between border-t border-surface-border pt-3 text-xs text-slate-600">
                            <span>
                              Page {currentPage + 1} of {displayTotalPages}
                            </span>
                            <div className="flex items-center gap-1.5">
                              <Button
                                variant="outline"
                                size="sm"
                                onClick={() => handlePageChange(Math.max(0, currentPage - 1))}
                                disabled={!hasPrevious || isLoading || isMutating}
                              >
                                <ChevronLeft className="h-3.5 w-3.5" aria-hidden="true" />
                                <span>Prev</span>
                              </Button>
                              <Button
                                variant="outline"
                                size="sm"
                                onClick={() => handlePageChange(currentPage + 1)}
                                disabled={!hasNext || isLoading || isMutating}
                              >
                                <span>Next</span>
                                <ChevronRight className="h-3.5 w-3.5" aria-hidden="true" />
                              </Button>
                            </div>
                          </div>
                        )}
                      </div>

                      {/* Selected request detail + actions column */}
                      <div className="lg:col-span-6">
                        {selectedRequest ? (
                          <Card padding="md" className="space-y-4 border-surface-border bg-white">
                            <div className="flex flex-wrap items-start justify-between gap-2 border-b border-surface-border pb-3">
                              <div>
                                <h3 className="text-base font-bold text-slate-900">
                                  {selectedRequest.ngoOrganisationName || 'Verified NGO'}
                                </h3>
                                <p className="font-mono text-[11px] text-slate-500">
                                  Request ID: {selectedRequest.id}
                                </p>
                              </div>
                              <RequestStatusBadge status={selectedRequest.status} />
                            </div>

                            <dl className="grid grid-cols-2 gap-3 rounded-xl bg-surface-warm p-3 text-xs">
                              <div>
                                <dt className="font-semibold uppercase tracking-wider text-slate-500">
                                  Requested Quantity
                                </dt>
                                <dd className="mt-1 text-sm font-bold text-slate-900">
                                  {selectedRequest.requestedQuantity}{' '}
                                  {getQuantityUnitLabel(selectedRequest.quantityUnit)}
                                </dd>
                              </div>
                              <div>
                                <dt className="font-semibold uppercase tracking-wider text-slate-500">
                                  Requested On
                                </dt>
                                <dd className="mt-1 font-medium text-slate-900">
                                  {formatDisplayDateTime(selectedRequest.createdAt)}
                                </dd>
                              </div>
                              {selectedRequest.updatedAt && (
                                <div className="col-span-2">
                                  <dt className="font-semibold uppercase tracking-wider text-slate-500">
                                    Last Updated
                                  </dt>
                                  <dd className="mt-0.5 font-medium text-slate-800">
                                    {formatDisplayDateTime(selectedRequest.updatedAt)}
                                  </dd>
                                </div>
                              )}
                            </dl>

                            {selectedRequest.message && (
                              <div className="space-y-1 rounded-xl border border-surface-border bg-slate-50/60 p-3">
                                <p className="flex items-center gap-1.5 text-xs font-semibold uppercase tracking-wider text-slate-500">
                                  <MessageSquareText className="h-3.5 w-3.5 text-brand-700" aria-hidden="true" />
                                  <span>NGO Message</span>
                                </p>
                                <p className="text-sm text-slate-800">{selectedRequest.message}</p>
                              </div>
                            )}

                            {selectedRequest.providerResponse && (
                              <div className="space-y-1 rounded-xl border border-surface-border bg-surface-warm p-3">
                                <p className="text-xs font-semibold uppercase tracking-wider text-slate-500">
                                  Provider Response
                                </p>
                                <p className="text-sm text-slate-800">
                                  {selectedRequest.providerResponse}
                                </p>
                              </div>
                            )}

                            {/* Decision confirmation box */}
                            {pendingDecision && (
                              <div
                                role="alertdialog"
                                className="space-y-3 rounded-xl border border-amber-200 bg-amber-50 p-4 text-sm text-amber-950"
                              >
                                <p className="font-semibold">
                                  {pendingDecision === 'approve'
                                    ? 'Confirm Request Approval'
                                    : 'Confirm Request Rejection'}
                                </p>

                                {pendingDecision === 'approve' ? (
                                  <p className="text-xs leading-relaxed">
                                    Approving reserves{' '}
                                    <strong>
                                      {selectedRequest.requestedQuantity}{' '}
                                      {getQuantityUnitLabel(selectedRequest.quantityUnit)}
                                    </strong>{' '}
                                    of this donation for{' '}
                                    <strong>{selectedRequest.ngoOrganisationName}</strong> and{' '}
                                    <strong>cannot be undone</strong>. If total approved requests
                                    reach the donation quantity, the donation will become{' '}
                                    <strong>FULLY_RESERVED</strong>.
                                  </p>
                                ) : (
                                  <div className="space-y-2">
                                    <p className="text-xs leading-relaxed">
                                      Rejecting moves this request permanently to{' '}
                                      <strong>REJECTED</strong> without reserving donation
                                      quantity.
                                    </p>
                                    <Textarea
                                      label="Reason for Rejection (Optional)"
                                      rows={3}
                                      maxLength={MAX_PROVIDER_RESPONSE_LENGTH}
                                      placeholder="Explain why this request cannot be fulfilled (max 500 characters)"
                                      value={rejectReason}
                                      onChange={(e) => {
                                        setRejectReason(e.target.value);
                                        if (rejectFieldError) {
                                          setRejectFieldError('');
                                        }
                                      }}
                                      error={rejectFieldError}
                                      helperText={`${rejectReason.trim().length}/${MAX_PROVIDER_RESPONSE_LENGTH} characters`}
                                      disabled={isMutating}
                                    />
                                  </div>
                                )}

                                <div className="flex flex-wrap gap-2">
                                  <Button
                                    variant={pendingDecision === 'approve' ? 'primary' : 'danger'}
                                    size="sm"
                                    onClick={handleConfirmDecision}
                                    disabled={isMutating}
                                  >
                                    {isMutating ? (
                                      <LoadingIndicator
                                        size="sm"
                                        label="Processing..."
                                        className="text-white"
                                      />
                                    ) : pendingDecision === 'approve' ? (
                                      'Yes, Approve Request'
                                    ) : (
                                      'Yes, Reject Request'
                                    )}
                                  </Button>
                                  <Button
                                    variant="outline"
                                    size="sm"
                                    onClick={handleCancelDecision}
                                    disabled={isMutating}
                                  >
                                    Cancel
                                  </Button>
                                </div>
                              </div>
                            )}

                            {/* Approve / Reject buttons */}
                            {canDecideSelected && !pendingDecision ? (
                              <div className="flex flex-wrap gap-2 border-t border-surface-border pt-3">
                                <Button
                                  variant="primary"
                                  size="sm"
                                  onClick={() => handleOpenDecision('approve')}
                                  disabled={isMutating}
                                >
                                  <ThumbsUp className="h-3.5 w-3.5" aria-hidden="true" />
                                  <span>Approve Request</span>
                                </Button>
                                <Button
                                  variant="danger"
                                  size="sm"
                                  onClick={() => handleOpenDecision('reject')}
                                  disabled={isMutating}
                                >
                                  <ThumbsDown className="h-3.5 w-3.5" aria-hidden="true" />
                                  <span>Reject Request</span>
                                </Button>
                              </div>
                            ) : (
                              !pendingDecision &&
                              selectedRequest.status !== DONATION_REQUEST_STATUSES.PENDING && (
                                <p className="border-t border-surface-border pt-3 text-xs text-slate-500">
                                  This request is <strong>{selectedRequest.status}</strong> (final
                                  status) and cannot be modified.
                                </p>
                              )
                            )}
                          </Card>
                        ) : (
                          <Card padding="md" className="text-center text-xs text-slate-600">
                            Select a request from the list to inspect its details and take action.
                          </Card>
                        )}
                      </div>
                    </div>
                  )}
                </>
              )}
            </div>
          )}
        </div>

        <div className="flex items-center justify-end border-t border-surface-border bg-white px-6 py-3.5">
          <Button variant="outline" size="sm" onClick={onClose} disabled={isMutating}>
            Close
          </Button>
        </div>
    </Modal>
  );
}
