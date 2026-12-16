import { useCallback, useEffect, useRef, useState } from 'react';
import {
  AlertCircle,
  CalendarPlus,
  CheckCircle2,
  ChevronLeft,
  ChevronRight,
  ClipboardList,
  Eye,
  MessageSquareReply,
  RefreshCw,
  ShieldAlert,
  XCircle,
} from 'lucide-react';
import {
  cancelMyDonationRequest,
  getMyDonationRequests,
} from '../../services/ngoRequestService';
import { REQUEST_STATUS_FILTER_OPTIONS } from '../../utils/donationRequestUtils';
import { formatDisplayDateTime, getQuantityUnitLabel } from '../../utils/donationUtils';
import { normalizeApiError } from '../../utils/errorUtils';
import { canSchedulePickupForRequest } from '../../utils/ngoPickupUtils';
import {
  canCancelNgoRequest,
  classifyNgoRequestCancelError,
  shouldFetchNgoRequests,
} from '../../utils/ngoRequestUtils';
import { getPaginationMeta, resolveRecoveryPage } from '../../utils/paginationUtils';
import { RequestStatusBadge } from '../provider/RequestStatusBadge';
import { Button, Card, LoadingIndicator, Select } from '../ui';
import { NgoRequestDetailModal } from './NgoRequestDetailModal';
import { SchedulePickupModal } from './SchedulePickupModal';

const PAGE_SIZE = 10;

export function NgoRequestsSection({
  verificationStatus,
  externalRefreshTick = 0,
  onViewDonation,
  onPickupScheduled,
}) {
  const isVerifiedNgo = shouldFetchNgoRequests(verificationStatus);

  const [query, setQuery] = useState({
    statusFilter: '',
    page: 0,
    refreshTick: 0,
  });
  const [requestsPage, setRequestsPage] = useState(null);
  const [isLoading, setIsLoading] = useState(isVerifiedNgo);
  const [loadError, setLoadError] = useState('');

  const [selectedRequestId, setSelectedRequestId] = useState(null);
  const [scheduleRequest, setScheduleRequest] = useState(null);
  const [pendingCancelRequest, setPendingCancelRequest] = useState(null);
  const [busyRequestId, setBusyRequestId] = useState(null);
  const [actionFeedback, setActionFeedback] = useState('');
  const [actionError, setActionError] = useState(null);

  const isMountedRef = useRef(true);
  const listSeqRef = useRef(0);
  const isCancellingRef = useRef(false);

  useEffect(() => {
    isMountedRef.current = true;
    return () => {
      isMountedRef.current = false;
    };
  }, []);

  const fetchMyRequests = useCallback(async (statusFilter, page) => {
    const seq = ++listSeqRef.current;
    setIsLoading(true);
    setLoadError('');

    try {
      const paged = await getMyDonationRequests({
        status: statusFilter || undefined,
        page,
        size: PAGE_SIZE,
      });

      if (isMountedRef.current && seq === listSeqRef.current) {
        const recoveryPage = resolveRecoveryPage(paged, page);
        if (recoveryPage !== null) {
          setQuery((prev) => ({
            ...prev,
            page: recoveryPage,
          }));
          return;
        }
        setRequestsPage(paged);
      }
    } catch (err) {
      if (isMountedRef.current && seq === listSeqRef.current) {
        setLoadError(normalizeApiError(err).message);
      }
    } finally {
      if (isMountedRef.current && seq === listSeqRef.current) {
        setIsLoading(false);
      }
    }
  }, []);

  useEffect(() => {
    if (!isVerifiedNgo) {
      listSeqRef.current += 1;
      isCancellingRef.current = false;
      setRequestsPage(null);
      setIsLoading(false);
      setLoadError('');
      setSelectedRequestId(null);
      setScheduleRequest(null);
      setPendingCancelRequest(null);
      setBusyRequestId(null);
      return;
    }

    fetchMyRequests(query.statusFilter, query.page);
  }, [
    isVerifiedNgo,
    query.statusFilter,
    query.page,
    query.refreshTick,
    externalRefreshTick,
    fetchMyRequests,
  ]);

  const handleStatusFilterChange = (event) => {
    const nextStatus = event.target.value;
    setPendingCancelRequest(null);
    setActionError(null);
    setActionFeedback('');
    setQuery((prev) => ({
      ...prev,
      statusFilter: nextStatus,
      page: 0,
    }));
  };

  const handleRefresh = () => {
    if (!isVerifiedNgo || isLoading) {
      return;
    }
    setActionError(null);
    setQuery((prev) => ({
      ...prev,
      refreshTick: prev.refreshTick + 1,
    }));
  };

  const handlePageChange = (nextPage) => {
    if (!isVerifiedNgo || nextPage < 0 || isLoading || Boolean(busyRequestId)) {
      return;
    }
    setPendingCancelRequest(null);
    setActionError(null);
    setQuery((prev) => ({
      ...prev,
      page: nextPage,
    }));
  };

  const handleConfirmInlineCancel = async () => {
    if (
      !pendingCancelRequest ||
      isCancellingRef.current ||
      !canCancelNgoRequest(pendingCancelRequest, verificationStatus)
    ) {
      return;
    }

    const targetId = pendingCancelRequest.id;
    isCancellingRef.current = true;
    setBusyRequestId(targetId);
    setActionError(null);
    setActionFeedback('');

    try {
      const updated = await cancelMyDonationRequest(targetId);
      if (!isMountedRef.current) {
        return;
      }
      setPendingCancelRequest(null);
      setActionFeedback(
        `Cancelled request for "${updated.donationTitle || pendingCancelRequest.donationTitle}".`,
      );
      setQuery((prev) => ({
        ...prev,
        refreshTick: prev.refreshTick + 1,
      }));
    } catch (err) {
      if (!isMountedRef.current) {
        return;
      }
      setPendingCancelRequest(null);
      setActionError(classifyNgoRequestCancelError(err));
    } finally {
      if (isMountedRef.current) {
        isCancellingRef.current = false;
        setBusyRequestId(null);
      }
    }
  };

  const handleModalCancelled = (updated) => {
    setPendingCancelRequest(null);
    setActionError(null);
    setActionFeedback(
      `Cancelled request for "${updated?.donationTitle || 'donation'}".`,
    );
    setQuery((prev) => ({
      ...prev,
      refreshTick: prev.refreshTick + 1,
    }));
  };

  if (!isVerifiedNgo) {
    return (
      <Card className="border-amber-200 bg-amber-50/70" padding="lg">
        <div className="flex items-start gap-3">
          <ShieldAlert className="mt-0.5 h-5 w-5 shrink-0 text-amber-700" aria-hidden="true" />
          <div className="space-y-1">
            <h2 className="text-base font-semibold text-amber-950">
              Request Tracking Unavailable Until Verification
            </h2>
            <p className="text-sm leading-relaxed text-amber-900">
              Your NGO organisation currently has{' '}
              <strong>{verificationStatus || 'UNKNOWN'}</strong> status. Only{' '}
              <strong>VERIFIED</strong> NGO organisations can view and manage submitted donation
              requests.
            </p>
          </div>
        </div>
      </Card>
    );
  }

  const items = requestsPage?.content || [];
  const {
    currentPage,
    totalElements,
    hasPrevious,
    hasNext,
    shouldShowPagination,
    displayTotalPages,
  } = getPaginationMeta(requestsPage, query.page);

  return (
    <section aria-label="My donation requests" className="space-y-5">
      <Card padding="md" className="border-surface-border bg-white">
        <div className="flex flex-col gap-3 sm:flex-row sm:items-end sm:justify-between">
          <div className="w-full sm:max-w-xs">
            <Select
              label="Filter by Status"
              name="requestStatusFilter"
              value={query.statusFilter}
              options={REQUEST_STATUS_FILTER_OPTIONS}
              onChange={handleStatusFilterChange}
              disabled={Boolean(busyRequestId)}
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
              disabled={isLoading || Boolean(busyRequestId)}
            >
              <RefreshCw
                className={`h-3.5 w-3.5 ${isLoading ? 'animate-spin' : ''}`}
                aria-hidden="true"
              />
              <span>Refresh</span>
            </Button>
          </div>
        </div>
      </Card>

      {actionFeedback && (
        <div
          role="status"
          className="flex items-start gap-2.5 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm text-emerald-900"
        >
          <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0 text-emerald-700" aria-hidden="true" />
          <span>{actionFeedback}</span>
        </div>
      )}

      {actionError && (
        <div
          role="alert"
          className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-900"
        >
          <div className="flex items-start gap-2.5">
            <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-red-700" aria-hidden="true" />
            <span>{actionError.message}</span>
          </div>
          <Button variant="secondary" size="sm" onClick={handleRefresh}>
            <RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />
            <span>Refresh List</span>
          </Button>
        </div>
      )}

      {pendingCancelRequest && (
        <Card className="border-amber-200 bg-amber-50/80" padding="md">
          <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
            <div className="space-y-1 text-sm text-amber-950">
              <p className="font-semibold">
                Cancel request for &ldquo;{pendingCancelRequest.donationTitle}&rdquo;?
              </p>
              <p className="text-xs text-amber-900">
                Cancelling permanently transitions this request to CANCELLED and cannot be undone.
              </p>
            </div>
            <div className="flex flex-wrap items-center gap-2">
              <Button
                variant="danger"
                size="sm"
                onClick={handleConfirmInlineCancel}
                disabled={Boolean(busyRequestId)}
              >
                {busyRequestId === pendingCancelRequest.id ? (
                  <LoadingIndicator size="sm" label="Cancelling..." className="text-white" />
                ) : (
                  'Yes, Cancel Request'
                )}
              </Button>
              <Button
                variant="outline"
                size="sm"
                onClick={() => setPendingCancelRequest(null)}
                disabled={Boolean(busyRequestId)}
              >
                Back
              </Button>
            </div>
          </div>
        </Card>
      )}

      {loadError && (
        <Card className="border-red-200 bg-red-50/70" padding="md">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div className="flex items-start gap-2.5 text-sm text-red-900">
              <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-red-700" aria-hidden="true" />
              <div>
                <p className="font-semibold">Unable to load your donation requests</p>
                <p className="text-xs text-red-800">{loadError}</p>
              </div>
            </div>
            <Button variant="secondary" size="sm" onClick={handleRefresh}>
              <RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />
              <span>Retry</span>
            </Button>
          </div>
        </Card>
      )}

      {isLoading && !requestsPage ? (
        <Card padding="lg">
          <div className="flex justify-center py-12">
            <LoadingIndicator size="lg" label="Loading your donation requests..." />
          </div>
        </Card>
      ) : !isLoading && !loadError && items.length === 0 ? (
        <Card padding="lg" className="text-center">
          <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-xl bg-brand-50 text-brand-700">
            <ClipboardList className="h-6 w-6" aria-hidden="true" />
          </div>
          <h3 className="mt-4 text-base font-bold text-slate-900">
            No donation requests found
          </h3>
          <p className="mx-auto mt-1.5 max-w-md text-sm text-slate-600">
            {query.statusFilter
              ? `No requests currently match "${query.statusFilter}" status.`
              : 'Your organisation has not submitted any food donation requests yet.'}
          </p>
        </Card>
      ) : items.length > 0 ? (
        <>
          <div className="space-y-3" role="list" aria-label="Submitted donation requests">
            {items.map((req) => {
              const cancellable = canCancelNgoRequest(req, verificationStatus);
              const schedulable = canSchedulePickupForRequest(req, verificationStatus);
              const isBusy = busyRequestId === req.id;

              return (
                <Card key={req.id} padding="md" className="transition-shadow hover:shadow-elevated">
                  <div className="flex flex-col gap-4 lg:flex-row lg:items-start lg:justify-between">
                    <div className="min-w-0 flex-1 space-y-2.5">
                      <div className="flex flex-wrap items-center gap-2.5">
                        <h3 className="text-base font-bold text-slate-900">{req.donationTitle}</h3>
                        <RequestStatusBadge status={req.status} />
                      </div>

                      <div className="flex flex-wrap gap-x-6 gap-y-1.5 text-xs text-slate-600">
                        <span>
                          <strong className="font-semibold text-slate-800">
                            Requested Quantity:
                          </strong>{' '}
                          {req.requestedQuantity} {getQuantityUnitLabel(req.quantityUnit)}
                        </span>
                        <span>
                          <strong className="font-semibold text-slate-800">Submitted:</strong>{' '}
                          {formatDisplayDateTime(req.createdAt)}
                        </span>
                        <span>
                          <strong className="font-semibold text-slate-800">Last Updated:</strong>{' '}
                          {formatDisplayDateTime(req.updatedAt)}
                        </span>
                      </div>

                      {req.message && (
                        <p className="text-xs text-slate-600">
                          <strong className="font-semibold text-slate-700">Your note:</strong>{' '}
                          &ldquo;{req.message}&rdquo;
                        </p>
                      )}

                      {req.providerResponse && (
                        <div className="flex items-start gap-2 rounded-lg border border-amber-200 bg-amber-50/70 px-3 py-2 text-xs text-amber-950">
                          <MessageSquareReply
                            className="mt-0.5 h-3.5 w-3.5 shrink-0 text-amber-700"
                            aria-hidden="true"
                          />
                          <span>
                            <strong>Provider response:</strong> {req.providerResponse}
                          </span>
                        </div>
                      )}
                    </div>

                    <div className="flex flex-wrap items-center gap-2">
                      <Button
                        variant="outline"
                        size="sm"
                        onClick={() => setSelectedRequestId(req.id)}
                        disabled={isBusy}
                      >
                        <Eye className="h-3.5 w-3.5" aria-hidden="true" />
                        <span>View Details</span>
                      </Button>

                      {schedulable && (
                        <Button
                          variant="primary"
                          size="sm"
                          onClick={() => {
                            setActionError(null);
                            setActionFeedback('');
                            setScheduleRequest(req);
                          }}
                          disabled={Boolean(busyRequestId)}
                        >
                          <CalendarPlus className="h-3.5 w-3.5" aria-hidden="true" />
                          <span>Schedule Pickup</span>
                        </Button>
                      )}

                      {cancellable && (
                        <Button
                          variant="danger"
                          size="sm"
                          onClick={() => {
                            setActionError(null);
                            setActionFeedback('');
                            setPendingCancelRequest(req);
                          }}
                          disabled={Boolean(busyRequestId)}
                        >
                          <XCircle className="h-3.5 w-3.5" aria-hidden="true" />
                          <span>Cancel</span>
                        </Button>
                      )}
                    </div>
                  </div>
                </Card>
              );
            })}
          </div>

          {shouldShowPagination && (
            <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-surface-border bg-white px-4 py-3 text-xs text-slate-600">
              <span>
                Page {currentPage + 1} of {displayTotalPages} &bull; {totalElements}{' '}
                {totalElements === 1 ? 'request' : 'requests'}
              </span>
              <div className="flex items-center gap-2">
                <Button
                  variant="outline"
                  size="sm"
                  onClick={() => handlePageChange(Math.max(0, currentPage - 1))}
                  disabled={!hasPrevious || isLoading || Boolean(busyRequestId)}
                >
                  <ChevronLeft className="h-3.5 w-3.5" aria-hidden="true" />
                  <span>Previous</span>
                </Button>
                <Button
                  variant="outline"
                  size="sm"
                  onClick={() => handlePageChange(currentPage + 1)}
                  disabled={!hasNext || isLoading || Boolean(busyRequestId)}
                >
                  <span>Next</span>
                  <ChevronRight className="h-3.5 w-3.5" aria-hidden="true" />
                </Button>
              </div>
            </div>
          )}
        </>
      ) : null}

      {!isLoading && items.length === 0 && shouldShowPagination && (
        <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-surface-border bg-white px-4 py-3 text-xs text-slate-600">
          <span>
            Page {currentPage + 1} of {displayTotalPages} &bull; {totalElements}{' '}
            {totalElements === 1 ? 'request' : 'requests'}
          </span>
          <div className="flex items-center gap-2">
            <Button
              variant="outline"
              size="sm"
              onClick={() => handlePageChange(Math.max(0, currentPage - 1))}
              disabled={!hasPrevious || isLoading || Boolean(busyRequestId)}
            >
              <ChevronLeft className="h-3.5 w-3.5" aria-hidden="true" />
              <span>Previous</span>
            </Button>
            <Button
              variant="outline"
              size="sm"
              onClick={() => handlePageChange(currentPage + 1)}
              disabled={!hasNext || isLoading || Boolean(busyRequestId)}
            >
              <span>Next</span>
              <ChevronRight className="h-3.5 w-3.5" aria-hidden="true" />
            </Button>
          </div>
        </div>
      )}

      <NgoRequestDetailModal
        requestId={selectedRequestId}
        isVerifiedNgo={isVerifiedNgo}
        verificationStatus={verificationStatus}
        onClose={() => setSelectedRequestId(null)}
        onRequestCancelled={handleModalCancelled}
        onSchedulePickup={(req) => {
          setSelectedRequestId(null);
          setScheduleRequest(req);
        }}
        onViewDonation={(donationId) => {
          setSelectedRequestId(null);
          if (onViewDonation) {
            onViewDonation(donationId);
          }
        }}
      />

      <SchedulePickupModal
        request={scheduleRequest}
        verificationStatus={verificationStatus}
        onClose={() => setScheduleRequest(null)}
        onScheduled={(createdPickup) => {
          setScheduleRequest(null);
          setActionError(null);
          setActionFeedback(
            `Pickup scheduled for "${createdPickup.donationTitle || 'donation'}" (status: ${createdPickup.status}, awaiting provider confirmation).`,
          );
          setQuery((prev) => ({
            ...prev,
            refreshTick: prev.refreshTick + 1,
          }));
          if (onPickupScheduled) {
            onPickupScheduled(createdPickup);
          }
        }}
      />
    </section>
  );
}
