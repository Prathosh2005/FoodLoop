import { useCallback, useEffect, useRef, useState } from 'react';
import {
  AlertCircle,
  AlertTriangle,
  Building2,
  CalendarClock,
  CheckCircle2,
  MapPin,
  Play,
  QrCode,
  RefreshCw,
  X,
  XCircle,
} from 'lucide-react';
import { MAX_PICKUP_TEXT_LENGTH, PICKUP_STATUSES } from '../../constants/apiConfig';
import {
  cancelPickup,
  failPickup,
  getPickupById,
  reschedulePickup,
  startPickup,
} from '../../services/ngoPickupService';
import {
  formatDisplayDateTime,
  getQuantityUnitLabel,
  toLocalDateTimeInputValue,
} from '../../utils/donationUtils';
import {
  canCancelPickup,
  canFailPickup,
  canReschedulePickup,
  canStartPickup,
  classifyPickupError,
  getPickupStatusMeta,
  permitsReplacementPickup,
  validatePickupReason,
  validateReschedulePickupForm,
} from '../../utils/ngoPickupUtils';
import { canVerifyCollection } from '../../utils/ngoVerificationUtils';
import { Button, Input, LoadingIndicator, Modal, Textarea } from '../ui';
import { NgoCollectionVerificationModal } from './NgoCollectionVerificationModal';
import { PickupStatusBadge } from './PickupStatusBadge';

export function NgoPickupDetailModal({
  pickupId,
  isVerifiedNgo,
  verificationStatus,
  onClose,
  onPickupMutated,
}) {
  const [pickup, setPickup] = useState(null);
  const [isLoading, setIsLoading] = useState(false);
  const [loadError, setLoadError] = useState('');
  const [reloadKey, setReloadKey] = useState(0);

  const [activeAction, setActiveAction] = useState(null); // 'reschedule' | 'start' | 'cancel' | 'fail' | null
  const [rescheduleTime, setRescheduleTime] = useState('');
  const [reasonInput, setReasonInput] = useState('');
  const [fieldErrors, setFieldErrors] = useState({});
  const [mutationError, setMutationError] = useState(null);
  const [mutationFeedback, setMutationFeedback] = useState('');
  const [isMutating, setIsMutating] = useState(false);
  const [showVerifyModal, setShowVerifyModal] = useState(false);

  const isMountedRef = useRef(true);
  const detailSeqRef = useRef(0);
  const mutationSeqRef = useRef(0);
  const isMutatingRef = useRef(false);

  useEffect(() => {
    isMountedRef.current = true;
    return () => {
      isMountedRef.current = false;
    };
  }, []);

  const resetActionState = useCallback(() => {
    setActiveAction(null);
    setRescheduleTime('');
    setReasonInput('');
    setFieldErrors({});
    setMutationError(null);
  }, []);

  const fetchDetail = useCallback(async (targetId) => {
    const seq = ++detailSeqRef.current;
    setIsLoading(true);
    setLoadError('');

    try {
      const data = await getPickupById(targetId);
      if (isMountedRef.current && seq === detailSeqRef.current) {
        setPickup(data);
      }
    } catch (err) {
      if (isMountedRef.current && seq === detailSeqRef.current) {
        setLoadError(classifyPickupError(err).message);
        setPickup(null);
      }
    } finally {
      if (isMountedRef.current && seq === detailSeqRef.current) {
        setIsLoading(false);
      }
    }
  }, []);

  useEffect(() => {
    setShowVerifyModal(false);
  }, [pickupId, isVerifiedNgo]);

  useEffect(() => {
    mutationSeqRef.current += 1;
    isMutatingRef.current = false;
    setIsMutating(false);
    setMutationFeedback('');
    resetActionState();

    if (!pickupId || !isVerifiedNgo) {
      detailSeqRef.current += 1;
      setPickup(null);
      setIsLoading(false);
      setLoadError('');
      return;
    }

    fetchDetail(pickupId);
  }, [pickupId, isVerifiedNgo, reloadKey, fetchDetail, resetActionState]);

  if (!pickupId) {
    return null;
  }

  const allowReschedule = canReschedulePickup(pickup, verificationStatus);
  const allowStart = canStartPickup(pickup, verificationStatus);
  const allowVerify = canVerifyCollection(pickup, verificationStatus);
  const allowCancel = canCancelPickup(pickup, verificationStatus);
  const allowFail = canFailPickup(pickup, verificationStatus);
  const canReplace = permitsReplacementPickup(pickup);
  const statusMeta = getPickupStatusMeta(pickup?.status);

  const openActionPanel = (action) => {
    if (isMutatingRef.current || !pickup) {
      return;
    }
    setActiveAction(action);
    setMutationError(null);
    setMutationFeedback('');
    setFieldErrors({});
    setReasonInput('');
    if (action === 'reschedule') {
      setRescheduleTime(toLocalDateTimeInputValue(pickup.scheduledPickupAt));
    } else {
      setRescheduleTime('');
    }
  };

  const handleExecuteAction = async () => {
    if (!pickup || !activeAction || isMutatingRef.current) {
      return;
    }

    const currentAction = activeAction;

    if (currentAction === 'reschedule') {
      const validation = validateReschedulePickupForm({
        scheduledPickupAt: rescheduleTime,
        reason: reasonInput,
      });
      if (!validation.valid) {
        setFieldErrors(validation.fieldErrors);
        return;
      }
    } else if (currentAction === 'cancel' || currentAction === 'fail') {
      const check = validatePickupReason(reasonInput);
      if (!check.valid) {
        setFieldErrors({ reason: check.error });
        return;
      }
    }

    const activeSeq = ++mutationSeqRef.current;
    isMutatingRef.current = true;
    setIsMutating(true);
    setFieldErrors({});
    setMutationError(null);
    setMutationFeedback('');

    try {
      let updated;
      if (currentAction === 'reschedule') {
        updated = await reschedulePickup(pickup.id, {
          scheduledPickupAt: rescheduleTime,
          reason: reasonInput,
        });
      } else if (currentAction === 'start') {
        updated = await startPickup(pickup.id);
      } else if (currentAction === 'cancel') {
        updated = await cancelPickup(pickup.id, { reason: reasonInput });
      } else if (currentAction === 'fail') {
        updated = await failPickup(pickup.id, { reason: reasonInput });
      }

      if (!isMountedRef.current || activeSeq !== mutationSeqRef.current) {
        return;
      }

      setPickup(updated);
      resetActionState();

      if (currentAction === 'reschedule') {
        setMutationFeedback(
          'The pickup has been rescheduled. It is now awaiting provider reconfirmation.',
        );
      } else if (currentAction === 'start') {
        setMutationFeedback(
          'Pickup is now IN_PROGRESS. Scan the provider verification QR code on site to complete collection.',
        );
      } else if (currentAction === 'cancel') {
        setMutationFeedback(
          'Pickup cancelled. You may schedule a replacement pickup from the approved request in My Requests.',
        );
      } else if (currentAction === 'fail') {
        setMutationFeedback(
          'Pickup marked as FAILED. You may schedule a replacement pickup from the approved request in My Requests.',
        );
      }

      if (onPickupMutated) {
        onPickupMutated(updated, currentAction);
      }
    } catch (err) {
      if (!isMountedRef.current || activeSeq !== mutationSeqRef.current) {
        return;
      }
      const classified = classifyPickupError(err);
      setMutationError(classified);
      if (classified.status === 400 && classified.fieldErrors) {
        setFieldErrors(classified.fieldErrors);
      }
    } finally {
      if (isMountedRef.current && activeSeq === mutationSeqRef.current) {
        isMutatingRef.current = false;
        setIsMutating(false);
      }
    }
  };

  return (
    <>
      <Modal
        isOpen={Boolean(pickupId)}
        onClose={onClose}
        closeDisabled={isMutating}
        labelledBy="ngo-pickup-detail-title"
        maxWidthClass="max-w-2xl"
      >
        <div className="sticky top-0 z-10 flex items-center justify-between border-b border-surface-border bg-white px-6 py-4">
          <h2 id="ngo-pickup-detail-title" className="text-lg font-bold text-slate-900">
            Pickup Details
          </h2>
          <button
            type="button"
            onClick={onClose}
            disabled={isMutating}
            className="rounded-lg p-1.5 text-slate-500 hover:bg-surface-warm hover:text-slate-800 disabled:opacity-50"
            aria-label="Close pickup details"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <div className="p-6">
          {isLoading ? (
            <div className="flex justify-center py-12">
              <LoadingIndicator label="Loading pickup details..." />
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
          ) : pickup ? (
            <div className="space-y-5">
              <div className="flex flex-wrap items-start justify-between gap-3">
                <div className="space-y-1">
                  <h3 className="text-xl font-bold text-slate-900">{pickup.donationTitle}</h3>
                  <p className="flex flex-wrap items-center gap-1.5 text-xs text-slate-600">
                    <Building2 className="h-3.5 w-3.5 text-brand-700" aria-hidden="true" />
                    <span className="font-semibold text-slate-800">
                      {pickup.providerOrganisationName || 'Provider Organisation'}
                    </span>
                    {pickup.ngoOrganisationName && (
                      <>
                        <span>&rarr;</span>
                        <span>{pickup.ngoOrganisationName}</span>
                      </>
                    )}
                  </p>
                  <p className="font-mono text-[11px] text-slate-500">Pickup ID: {pickup.id}</p>
                </div>
                <PickupStatusBadge status={pickup.status} />
              </div>

              <div className="rounded-xl border border-surface-border bg-surface-warm/80 px-4 py-2.5 text-xs text-slate-700">
                <strong>Status:</strong> {statusMeta.description}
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
                  className="flex flex-wrap items-start justify-between gap-3 rounded-xl border border-red-200 bg-red-50 px-4 py-3 text-xs text-red-900"
                >
                  <div className="flex items-start gap-2">
                    <AlertCircle
                      className="mt-0.5 h-4 w-4 shrink-0 text-red-700"
                      aria-hidden="true"
                    />
                    <span>{mutationError.message}</span>
                  </div>
                  {(mutationError.isConflict || mutationError.isNotFound) && (
                    <Button
                      variant="secondary"
                      size="sm"
                      onClick={() => setReloadKey((k) => k + 1)}
                    >
                      <RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />
                      <span>Refresh Pickup</span>
                    </Button>
                  )}
                </div>
              )}

              <dl className="grid gap-4 rounded-xl border border-surface-border bg-surface-warm p-4 text-sm sm:grid-cols-2">
                <div>
                  <dt className="text-xs font-semibold uppercase tracking-wider text-slate-500">
                    Requested Quantity
                  </dt>
                  <dd className="mt-1 font-bold text-slate-900">
                    {pickup.requestedQuantity} {getQuantityUnitLabel(pickup.quantityUnit)}
                  </dd>
                </div>
                <div>
                  <dt className="text-xs font-semibold uppercase tracking-wider text-slate-500">
                    Scheduled Pickup Time
                  </dt>
                  <dd className="mt-1 flex items-center gap-1.5 font-medium text-slate-900">
                    <CalendarClock className="h-4 w-4 shrink-0 text-brand-700" aria-hidden="true" />
                    <span>{formatDisplayDateTime(pickup.scheduledPickupAt)}</span>
                  </dd>
                </div>
                <div className="sm:col-span-2">
                  <dt className="text-xs font-semibold uppercase tracking-wider text-slate-500">
                    Collection Address
                  </dt>
                  <dd className="mt-1 flex items-start gap-1.5 font-medium text-slate-900">
                    <MapPin className="mt-0.5 h-4 w-4 shrink-0 text-brand-700" aria-hidden="true" />
                    <span>{pickup.collectionAddress}</span>
                  </dd>
                </div>
                {pickup.pickupInstructions && (
                  <div className="sm:col-span-2">
                    <dt className="text-xs font-semibold uppercase tracking-wider text-slate-500">
                      Pickup Instructions
                    </dt>
                    <dd className="mt-1 text-slate-800">{pickup.pickupInstructions}</dd>
                  </div>
                )}
                {pickup.statusReason && (
                  <div className="sm:col-span-2">
                    <dt className="text-xs font-semibold uppercase tracking-wider text-slate-500">
                      Status Reason
                    </dt>
                    <dd className="mt-1 text-slate-800">{pickup.statusReason}</dd>
                  </div>
                )}
                <div>
                  <dt className="text-xs font-semibold uppercase tracking-wider text-slate-500">
                    Created At
                  </dt>
                  <dd className="mt-1 text-xs font-medium text-slate-800">
                    {formatDisplayDateTime(pickup.createdAt)}
                  </dd>
                </div>
                <div>
                  <dt className="text-xs font-semibold uppercase tracking-wider text-slate-500">
                    Last Updated
                  </dt>
                  <dd className="mt-1 text-xs font-medium text-slate-800">
                    {formatDisplayDateTime(pickup.updatedAt)}
                  </dd>
                </div>
              </dl>

              {canReplace && (
                <div className="rounded-xl border border-amber-200 bg-amber-50/70 px-4 py-3 text-xs text-amber-950">
                  A replacement pickup may be scheduled from the approved request in{' '}
                  <strong>My Requests</strong>.
                </div>
              )}

              {pickup.status === PICKUP_STATUSES.COMPLETED && (
                <div className="rounded-xl border border-emerald-200 bg-emerald-50/70 px-4 py-3 text-xs text-emerald-950">
                  This collection has been completed and verified via QR collection verification.
                </div>
              )}

              {/* Active lifecycle action form / confirmation */}
              {activeAction && (
                <div
                  role="alertdialog"
                  className="space-y-3 rounded-xl border border-amber-200 bg-amber-50 p-4 text-sm text-amber-950"
                >
                  {activeAction === 'reschedule' && (
                    <>
                      <p className="font-semibold">Reschedule Confirmed Pickup</p>
                      <p className="text-xs leading-relaxed">
                        Rescheduling moves this pickup back to <strong>SCHEDULED</strong> status.
                        The provider must confirm the new pickup time before collection can start.
                      </p>
                      <Input
                        label="New Scheduled Pickup Date & Time"
                        name="rescheduleAt"
                        type="datetime-local"
                        required
                        value={rescheduleTime}
                        onChange={(e) => {
                          setRescheduleTime(e.target.value);
                          if (fieldErrors.scheduledPickupAt) {
                            setFieldErrors((prev) => ({
                              ...prev,
                              scheduledPickupAt: undefined,
                            }));
                          }
                        }}
                        error={fieldErrors.scheduledPickupAt}
                        disabled={isMutating}
                      />
                      <Textarea
                        label="Reason (Optional)"
                        name="rescheduleReason"
                        rows={2}
                        maxLength={MAX_PICKUP_TEXT_LENGTH}
                        placeholder="Optional note explaining why the time changed (max 500 characters)"
                        value={reasonInput}
                        onChange={(e) => {
                          setReasonInput(e.target.value);
                          if (fieldErrors.reason) {
                            setFieldErrors((prev) => ({ ...prev, reason: undefined }));
                          }
                        }}
                        error={fieldErrors.reason}
                        helperText={`${reasonInput.trim().length}/${MAX_PICKUP_TEXT_LENGTH} characters`}
                        disabled={isMutating}
                      />
                    </>
                  )}

                  {activeAction === 'start' && (
                    <>
                      <p className="font-semibold">Confirm Starting Collection</p>
                      <p className="text-xs leading-relaxed">
                        Starting collection changes the pickup to <strong>IN_PROGRESS</strong>. It
                        does not complete or verify the collection. The provider must generate a
                        verification QR code, which the NGO will scan in the collection verification
                        workflow.
                      </p>
                    </>
                  )}

                  {activeAction === 'cancel' && (
                    <>
                      <p className="font-semibold">Confirm Pickup Cancellation</p>
                      <ul className="list-disc space-y-0.5 pl-4 text-xs">
                        <li>Cancellation is permanent and cannot be undone.</li>
                        <li>Approved donation quantity is not released.</li>
                        <li>
                          A replacement pickup can be scheduled for the approved request in My
                          Requests.
                        </li>
                      </ul>
                      <Textarea
                        label="Cancellation Reason"
                        name="cancelReason"
                        rows={2}
                        required
                        maxLength={MAX_PICKUP_TEXT_LENGTH}
                        placeholder="Explain why the pickup is being cancelled (required, max 500 chars)"
                        value={reasonInput}
                        onChange={(e) => {
                          setReasonInput(e.target.value);
                          if (fieldErrors.reason) {
                            setFieldErrors((prev) => ({ ...prev, reason: undefined }));
                          }
                        }}
                        error={fieldErrors.reason}
                        helperText={`${reasonInput.trim().length}/${MAX_PICKUP_TEXT_LENGTH} characters`}
                        disabled={isMutating}
                      />
                    </>
                  )}

                  {activeAction === 'fail' && (
                    <>
                      <p className="font-semibold">Confirm Marking Pickup Failed</p>
                      <ul className="list-disc space-y-0.5 pl-4 text-xs">
                        <li>Failure is permanent and cannot be undone.</li>
                        <li>Approved donation quantity is not released.</li>
                        <li>
                          A replacement pickup can be scheduled for the approved request in My
                          Requests.
                        </li>
                      </ul>
                      <Textarea
                        label="Failure Reason"
                        name="failReason"
                        rows={2}
                        required
                        maxLength={MAX_PICKUP_TEXT_LENGTH}
                        placeholder="Explain why collection could not be completed (required, max 500 chars)"
                        value={reasonInput}
                        onChange={(e) => {
                          setReasonInput(e.target.value);
                          if (fieldErrors.reason) {
                            setFieldErrors((prev) => ({ ...prev, reason: undefined }));
                          }
                        }}
                        error={fieldErrors.reason}
                        helperText={`${reasonInput.trim().length}/${MAX_PICKUP_TEXT_LENGTH} characters`}
                        disabled={isMutating}
                      />
                    </>
                  )}

                  <div className="flex flex-wrap gap-2">
                    <Button
                      variant={
                        activeAction === 'cancel' || activeAction === 'fail' ? 'danger' : 'primary'
                      }
                      size="sm"
                      onClick={handleExecuteAction}
                      disabled={isMutating}
                    >
                      {isMutating ? (
                        <LoadingIndicator
                          size="sm"
                          label="Updating..."
                          className="text-white"
                        />
                      ) : activeAction === 'reschedule' ? (
                        'Confirm Reschedule'
                      ) : activeAction === 'start' ? (
                        'Confirm Start Collection'
                      ) : activeAction === 'cancel' ? (
                        'Yes, Cancel Pickup'
                      ) : (
                        'Yes, Mark Failed'
                      )}
                    </Button>
                    <Button
                      variant="outline"
                      size="sm"
                      onClick={resetActionState}
                      disabled={isMutating}
                    >
                      Back
                    </Button>
                  </div>
                </div>
              )}

              {/* Footer buttons */}
              <div className="flex flex-wrap items-center justify-end gap-2 border-t border-surface-border pt-4">
                {!activeAction && allowVerify && (
                  <Button
                    variant="primary"
                    size="sm"
                    onClick={() => setShowVerifyModal(true)}
                    disabled={isMutating}
                  >
                    <QrCode className="h-3.5 w-3.5" aria-hidden="true" />
                    <span>Verify Collection</span>
                  </Button>
                )}
                {!activeAction && allowStart && (
                  <Button
                    variant="primary"
                    size="sm"
                    onClick={() => openActionPanel('start')}
                    disabled={isMutating}
                  >
                    <Play className="h-3.5 w-3.5" aria-hidden="true" />
                    <span>Start Collection</span>
                  </Button>
                )}

                {!activeAction && allowReschedule && (
                  <Button
                    variant="secondary"
                    size="sm"
                    onClick={() => openActionPanel('reschedule')}
                    disabled={isMutating}
                  >
                    <CalendarClock className="h-3.5 w-3.5" aria-hidden="true" />
                    <span>Reschedule</span>
                  </Button>
                )}

                {!activeAction && allowCancel && (
                  <Button
                    variant="danger"
                    size="sm"
                    onClick={() => openActionPanel('cancel')}
                    disabled={isMutating}
                  >
                    <XCircle className="h-3.5 w-3.5" aria-hidden="true" />
                    <span>Cancel Pickup</span>
                  </Button>
                )}

                {!activeAction && allowFail && (
                  <Button
                    variant="outline"
                    size="sm"
                    onClick={() => openActionPanel('fail')}
                    disabled={isMutating}
                  >
                    <AlertTriangle className="h-3.5 w-3.5 text-red-700" aria-hidden="true" />
                    <span className="text-red-700">Mark Failed</span>
                  </Button>
                )}

                <Button variant="outline" size="sm" onClick={onClose} disabled={isMutating}>
                  Close
                </Button>
              </div>
            </div>
          ) : null}
        </div>
      </Modal>

      {showVerifyModal && pickup && (
        <NgoCollectionVerificationModal
          pickup={pickup}
          verificationStatus={verificationStatus}
          onClose={() => setShowVerifyModal(false)}
          onVerified={(result) => {
            setMutationFeedback(
              `Collection verified via QR code. Pickup status is now ${result.pickupStatus}.`,
            );
            fetchDetail(pickup.id);
            onPickupMutated?.(result, 'verify');
          }}
        />
      )}
    </>
  );
}
