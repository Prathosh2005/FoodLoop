import { useCallback, useEffect, useRef, useState } from 'react';
import {
  AlertCircle,
  Building2,
  CalendarPlus,
  CheckCircle2,
  Eye,
  MessageSquareReply,
  MessageSquareText,
  RefreshCw,
  X,
  XCircle,
} from 'lucide-react';
import {
  cancelMyDonationRequest,
  getMyDonationRequestById,
} from '../../services/ngoRequestService';
import {
  formatDisplayDateTime,
  getFoodCategoryLabel,
  getQuantityUnitLabel,
} from '../../utils/donationUtils';
import { normalizeApiError } from '../../utils/errorUtils';
import { canSchedulePickupForRequest } from '../../utils/ngoPickupUtils';
import {
  canCancelNgoRequest,
  classifyNgoRequestCancelError,
} from '../../utils/ngoRequestUtils';
import { RequestStatusBadge } from '../provider/RequestStatusBadge';
import { Button, LoadingIndicator, Modal } from '../ui';

export function NgoRequestDetailModal({
  requestId,
  isVerifiedNgo,
  verificationStatus,
  onClose,
  onRequestCancelled,
  onSchedulePickup,
  onViewDonation,
}) {
  const [request, setRequest] = useState(null);
  const [isLoading, setIsLoading] = useState(false);
  const [loadError, setLoadError] = useState('');
  const [reloadKey, setReloadKey] = useState(0);

  const [confirmCancel, setConfirmCancel] = useState(false);
  const [isCancelling, setIsCancelling] = useState(false);
  const [cancelError, setCancelError] = useState(null);
  const [cancelFeedback, setCancelFeedback] = useState('');

  const isMountedRef = useRef(true);
  const requestSeqRef = useRef(0);
  const cancelSeqRef = useRef(0);
  const isCancellingRef = useRef(false);

  useEffect(() => {
    isMountedRef.current = true;
    return () => {
      isMountedRef.current = false;
    };
  }, []);

  const fetchDetail = useCallback(async (targetId) => {
    const seq = ++requestSeqRef.current;
    setIsLoading(true);
    setLoadError('');

    try {
      const data = await getMyDonationRequestById(targetId);
      if (isMountedRef.current && seq === requestSeqRef.current) {
        setRequest(data);
      }
    } catch (err) {
      if (isMountedRef.current && seq === requestSeqRef.current) {
        setLoadError(normalizeApiError(err).message);
        setRequest(null);
      }
    } finally {
      if (isMountedRef.current && seq === requestSeqRef.current) {
        setIsLoading(false);
      }
    }
  }, []);

  useEffect(() => {
    cancelSeqRef.current += 1;
    isCancellingRef.current = false;
    setConfirmCancel(false);
    setIsCancelling(false);
    setCancelError(null);
    setCancelFeedback('');

    if (!requestId || !isVerifiedNgo) {
      requestSeqRef.current += 1;
      setRequest(null);
      setIsLoading(false);
      setLoadError('');
      return;
    }

    fetchDetail(requestId);
  }, [requestId, isVerifiedNgo, reloadKey, fetchDetail]);

  if (!requestId) {
    return null;
  }

  const cancellable = canCancelNgoRequest(request, verificationStatus);
  const schedulable = canSchedulePickupForRequest(request, verificationStatus);

  const handleConfirmCancel = async () => {
    if (!cancellable || isCancellingRef.current) {
      return;
    }

    const activeSeq = ++cancelSeqRef.current;
    isCancellingRef.current = true;
    setIsCancelling(true);
    setCancelError(null);
    setCancelFeedback('');

    try {
      const updated = await cancelMyDonationRequest(request.id);
      if (!isMountedRef.current || activeSeq !== cancelSeqRef.current) {
        return;
      }

      setRequest(updated);
      setConfirmCancel(false);
      setCancelError(null);
      setCancelFeedback('Request cancelled successfully.');

      if (onRequestCancelled) {
        onRequestCancelled(updated);
      }
    } catch (err) {
      if (!isMountedRef.current || activeSeq !== cancelSeqRef.current) {
        return;
      }
      setCancelError(classifyNgoRequestCancelError(err));
      setConfirmCancel(false);
    } finally {
      if (isMountedRef.current && activeSeq === cancelSeqRef.current) {
        isCancellingRef.current = false;
        setIsCancelling(false);
      }
    }
  };

  return (
    <Modal
      isOpen={Boolean(requestId)}
      onClose={onClose}
      closeDisabled={isCancelling}
      labelledBy="ngo-request-detail-title"
      maxWidthClass="max-w-2xl"
    >
        <div className="sticky top-0 z-10 flex items-center justify-between border-b border-surface-border bg-white px-6 py-4">
          <h2 id="ngo-request-detail-title" className="text-lg font-bold text-slate-900">
            Donation Request Details
          </h2>
          <button
            type="button"
            onClick={onClose}
            disabled={isCancelling}
            className="rounded-lg p-1.5 text-slate-500 hover:bg-surface-warm hover:text-slate-800 disabled:opacity-50"
            aria-label="Close request details"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <div className="p-6">
          {isLoading ? (
            <div className="flex justify-center py-12">
              <LoadingIndicator label="Loading request details..." />
            </div>
          ) : loadError ? (
            <div className="space-y-4">
              <div
                role="alert"
                className="flex items-start gap-2.5 rounded-xl border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-900"
              >
                <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-red-700" aria-hidden="true" />
                <span>{loadError}</span>
              </div>
              <div className="flex justify-end gap-2">
                <Button
                  variant="secondary"
                  size="sm"
                  onClick={() => setReloadKey((k) => k + 1)}
                >
                  <RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />
                  <span>Retry</span>
                </Button>
                <Button variant="outline" size="sm" onClick={onClose}>
                  Close
                </Button>
              </div>
            </div>
          ) : request ? (
            <div className="space-y-5">
              <div className="flex flex-wrap items-start justify-between gap-3">
                <div className="space-y-1">
                  <h3 className="text-xl font-bold text-slate-900">{request.donationTitle}</h3>
                  <p className="flex flex-wrap items-center gap-1.5 text-xs text-slate-600">
                    {request.providerOrganisationName && (
                      <>
                        <Building2 className="h-3.5 w-3.5 text-brand-700" aria-hidden="true" />
                        <span className="font-semibold text-slate-800">
                          {request.providerOrganisationName}
                        </span>
                        <span>&bull;</span>
                      </>
                    )}
                    <span className="font-mono text-slate-500">Request ID: {request.id}</span>
                  </p>
                  {request.foodDonationId && (
                    <p className="font-mono text-[11px] text-slate-500">
                      Donation ID: {request.foodDonationId}
                    </p>
                  )}
                </div>
                <RequestStatusBadge status={request.status} />
              </div>

              {cancelFeedback && (
                <div
                  role="status"
                  className="flex items-start gap-2.5 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm text-emerald-900"
                >
                  <CheckCircle2
                    className="mt-0.5 h-4 w-4 shrink-0 text-emerald-700"
                    aria-hidden="true"
                  />
                  <span>{cancelFeedback}</span>
                </div>
              )}

              {cancelError && (
                <div
                  role="alert"
                  className="flex flex-wrap items-start justify-between gap-3 rounded-xl border border-red-200 bg-red-50 px-4 py-3 text-xs text-red-900"
                >
                  <div className="flex items-start gap-2">
                    <AlertCircle
                      className="mt-0.5 h-4 w-4 shrink-0 text-red-700"
                      aria-hidden="true"
                    />
                    <span>{cancelError.message}</span>
                  </div>
                  {(cancelError.isInvalidLifecycle ||
                    cancelError.isNotFound ||
                    cancelError.isConflict) && (
                    <Button
                      variant="secondary"
                      size="sm"
                      onClick={() => setReloadKey((k) => k + 1)}
                    >
                      <RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />
                      <span>Refresh Request</span>
                    </Button>
                  )}
                </div>
              )}

              {confirmCancel && cancellable && (
                <div
                  role="alertdialog"
                  className="space-y-3 rounded-xl border border-amber-200 bg-amber-50 p-4 text-sm text-amber-950"
                >
                  <p className="font-semibold">Confirm Request Cancellation</p>
                  <p className="text-xs leading-relaxed">
                    Cancelling moves this request permanently to <strong>CANCELLED</strong> and{' '}
                    <strong>cannot be undone</strong>. If you need portions from this donation
                    later, you will have to submit a new request while the donation remains
                    available.
                  </p>
                  <div className="flex flex-wrap gap-2">
                    <Button
                      variant="danger"
                      size="sm"
                      onClick={handleConfirmCancel}
                      disabled={isCancelling}
                    >
                      {isCancelling ? (
                        <LoadingIndicator
                          size="sm"
                          label="Cancelling..."
                          className="text-white"
                        />
                      ) : (
                        'Yes, Cancel Request'
                      )}
                    </Button>
                    <Button
                      variant="outline"
                      size="sm"
                      onClick={() => setConfirmCancel(false)}
                      disabled={isCancelling}
                    >
                      Back
                    </Button>
                  </div>
                </div>
              )}

              <dl className="grid gap-4 rounded-xl border border-surface-border bg-surface-warm p-4 text-sm sm:grid-cols-2">
                <div>
                  <dt className="text-xs font-semibold uppercase tracking-wider text-slate-500">
                    Requested Quantity
                  </dt>
                  <dd className="mt-1 font-bold text-slate-900">
                    {request.requestedQuantity} {getQuantityUnitLabel(request.quantityUnit)}
                  </dd>
                </div>
                {request.donationTotalQuantity !== undefined &&
                  request.donationTotalQuantity !== null && (
                    <div>
                      <dt className="text-xs font-semibold uppercase tracking-wider text-slate-500">
                        Original Donation Total
                      </dt>
                      <dd className="mt-1 font-medium text-slate-900">
                        {request.donationTotalQuantity}{' '}
                        {getQuantityUnitLabel(request.quantityUnit)}
                      </dd>
                    </div>
                  )}
                {request.foodCategory && (
                  <div>
                    <dt className="text-xs font-semibold uppercase tracking-wider text-slate-500">
                      Food Category
                    </dt>
                    <dd className="mt-1 font-medium text-slate-900">
                      {getFoodCategoryLabel(request.foodCategory)}
                    </dd>
                  </div>
                )}
                <div>
                  <dt className="text-xs font-semibold uppercase tracking-wider text-slate-500">
                    Submitted At
                  </dt>
                  <dd className="mt-1 font-medium text-slate-900">
                    {formatDisplayDateTime(request.createdAt)}
                  </dd>
                </div>
                <div>
                  <dt className="text-xs font-semibold uppercase tracking-wider text-slate-500">
                    Last Updated
                  </dt>
                  <dd className="mt-1 font-medium text-slate-900">
                    {formatDisplayDateTime(request.updatedAt)}
                  </dd>
                </div>
              </dl>

              {request.message && (
                <div className="space-y-1 rounded-xl border border-surface-border bg-slate-50/70 p-3.5">
                  <p className="flex items-center gap-1.5 text-xs font-semibold uppercase tracking-wider text-slate-500">
                    <MessageSquareText className="h-3.5 w-3.5 text-brand-700" aria-hidden="true" />
                    <span>Your Request Message</span>
                  </p>
                  <p className="text-sm text-slate-800">{request.message}</p>
                </div>
              )}

              {request.providerResponse && (
                <div className="space-y-1 rounded-xl border border-amber-200 bg-amber-50/70 p-3.5">
                  <p className="flex items-center gap-1.5 text-xs font-semibold uppercase tracking-wider text-amber-900">
                    <MessageSquareReply className="h-3.5 w-3.5 text-amber-700" aria-hidden="true" />
                    <span>Provider Response</span>
                  </p>
                  <p className="text-sm text-amber-950">{request.providerResponse}</p>
                </div>
              )}

              <div className="flex flex-wrap items-center justify-between gap-2 border-t border-surface-border pt-4">
                <div>
                  {request.foodDonationId && onViewDonation && (
                    <Button
                      variant="outline"
                      size="sm"
                      onClick={() => onViewDonation(request.foodDonationId)}
                      disabled={isCancelling}
                    >
                      <Eye className="h-3.5 w-3.5" aria-hidden="true" />
                      <span>View Live Donation</span>
                    </Button>
                  )}
                </div>

                <div className="flex flex-wrap items-center gap-2">
                  {schedulable && onSchedulePickup && !confirmCancel && (
                    <Button
                      variant="primary"
                      size="sm"
                      onClick={() => onSchedulePickup(request)}
                      disabled={isCancelling}
                    >
                      <CalendarPlus className="h-3.5 w-3.5" aria-hidden="true" />
                      <span>Schedule Pickup</span>
                    </Button>
                  )}
                  {cancellable && !confirmCancel && (
                    <Button
                      variant="danger"
                      size="sm"
                      onClick={() => {
                        setCancelError(null);
                        setConfirmCancel(true);
                      }}
                      disabled={isCancelling}
                    >
                      <XCircle className="h-3.5 w-3.5" aria-hidden="true" />
                      <span>Cancel Request</span>
                    </Button>
                  )}
                  <Button variant="outline" size="sm" onClick={onClose} disabled={isCancelling}>
                    Close
                  </Button>
                </div>
              </div>
            </div>
          ) : null}
        </div>
    </Modal>
  );
}
