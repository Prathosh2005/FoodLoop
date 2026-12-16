import { useCallback, useEffect, useRef, useState } from 'react';
import {
  AlertCircle,
  AlertTriangle,
  Building2,
  CalendarClock,
  CheckCircle2,
  MapPin,
  QrCode,
  X,
  XCircle,
} from 'lucide-react';
import { MAX_PICKUP_TEXT_LENGTH } from '../../constants/apiConfig';
import {
  cancelProviderPickup,
  confirmPickup,
  failProviderPickup,
  getProviderPickupById,
} from '../../services/providerPickupService';
import { formatDisplayDateTime, getQuantityUnitLabel } from '../../utils/donationUtils';
import {
  canCancelProviderPickup,
  canConfirmProviderPickup,
  canFailProviderPickup,
  canGenerateVerificationQr,
  classifyProviderPickupError,
  didPickupStatusChange,
  getProviderPickupStatusMeta,
  shouldRefreshOnQrModalClose,
  validateProviderPickupReason,
} from '../../utils/providerPickupUtils';
import { Badge, Button, LoadingIndicator, Modal, Textarea } from '../ui';
import { ProviderQrModal } from './ProviderQrModal';

export function ProviderPickupDetailModal({
  pickupId,
  verificationStatus,
  onClose,
  onPickupMutated,
}) {
  const [pickup, setPickup] = useState(null);
  const [isLoading, setIsLoading] = useState(false);
  const [loadError, setLoadError] = useState('');

  // activeAction: null | 'confirm' | 'cancel' | 'fail'
  const [activeAction, setActiveAction] = useState(null);
  const [reason, setReason] = useState('');
  const [reasonError, setReasonError] = useState('');
  const [actionError, setActionError] = useState('');
  const [actionSuccess, setActionSuccess] = useState('');
  const [isMutating, setIsMutating] = useState(false);

  const [showQrModal, setShowQrModal] = useState(false);

  const mountedRef = useRef(true);
  const requestSeqRef = useRef(0);

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
      requestSeqRef.current += 1;
    };
  }, []);

  const resetActionPanels = useCallback(() => {
    setActiveAction(null);
    setReason('');
    setReasonError('');
    setActionError('');
  }, []);

  const loadPickupDetail = useCallback(
    async (targetId, options = {}) => {
      if (!targetId) {
        return null;
      }

      const seq = ++requestSeqRef.current;
      if (!options.silent) {
        setIsLoading(true);
      }
      setLoadError('');

      try {
        const result = await getProviderPickupById(targetId);
        if (!mountedRef.current || requestSeqRef.current !== seq) {
          return null;
        }
        setPickup(result);
        return result;
      } catch (err) {
        if (!mountedRef.current || requestSeqRef.current !== seq) {
          return null;
        }
        const normalized = classifyProviderPickupError(err);
        setLoadError(normalized.message);
        return null;
      } finally {
        if (mountedRef.current && requestSeqRef.current === seq) {
          setIsLoading(false);
        }
      }
    },
    [],
  );

  useEffect(() => {
    if (!pickupId) {
      requestSeqRef.current += 1;
      setPickup(null);
      setLoadError('');
      setActionSuccess('');
      setShowQrModal(false);
      resetActionPanels();
      return;
    }

    setActionSuccess('');
    setShowQrModal(false);
    resetActionPanels();
    loadPickupDetail(pickupId);
  }, [pickupId, loadPickupDetail, resetActionPanels]);

  if (!pickupId) {
    return null;
  }

  const openActionPanel = (action) => {
    setActiveAction(action);
    setReason('');
    setReasonError('');
    setActionError('');
    setActionSuccess('');
  };

  const handleConfirm = async () => {
    if (!pickup || isMutating) {
      return;
    }
    setIsMutating(true);
    setActionError('');
    try {
      const updated = await confirmPickup(pickup.id);
      if (!mountedRef.current) {
        return;
      }
      setPickup(updated);
      resetActionPanels();
      setActionSuccess(
        'Pickup confirmed. The NGO can now start collection when ready.',
      );
      onPickupMutated?.(updated);
    } catch (err) {
      if (!mountedRef.current) {
        return;
      }
      const normalized = classifyProviderPickupError(err);
      setActionError(normalized.message);
      if (normalized.status === 404 || normalized.status === 409) {
        loadPickupDetail(pickup.id, { silent: true });
      }
    } finally {
      if (mountedRef.current) {
        setIsMutating(false);
      }
    }
  };

  const handleCancelOrFail = async (event, mode) => {
    event.preventDefault();
    if (!pickup || isMutating) {
      return;
    }

    const validation = validateProviderPickupReason(reason);
    if (!validation.valid) {
      setReasonError(validation.error);
      return;
    }

    setIsMutating(true);
    setActionError('');
    try {
      const mutationFn =
        mode === 'cancel' ? cancelProviderPickup : failProviderPickup;
      const updated = await mutationFn(pickup.id, {
        reason: validation.normalizedReason,
      });
      if (!mountedRef.current) {
        return;
      }
      setPickup(updated);
      resetActionPanels();
      setActionSuccess(
        mode === 'cancel'
          ? 'Pickup cancelled. Approved donation quantities remain reserved.'
          : 'Pickup marked as failed. Approved donation quantities remain reserved.',
      );
      onPickupMutated?.(updated);
    } catch (err) {
      if (!mountedRef.current) {
        return;
      }
      const normalized = classifyProviderPickupError(err);
      if (normalized.fieldErrors?.reason) {
        setReasonError(normalized.fieldErrors.reason);
      }
      setActionError(normalized.message);
      if (normalized.status === 404 || normalized.status === 409) {
        loadPickupDetail(pickup.id, { silent: true });
      }
    } finally {
      if (mountedRef.current) {
        setIsMutating(false);
      }
    }
  };

  const handleQrModalClose = async (closePayload) => {
    const previousPickup = pickup;
    setShowQrModal(false);

    if (!previousPickup?.id || !shouldRefreshOnQrModalClose(closePayload)) {
      return;
    }

    const refreshed = await loadPickupDetail(previousPickup.id, { silent: true });
    if (!mountedRef.current || !refreshed) {
      return;
    }

    if (didPickupStatusChange(previousPickup, refreshed)) {
      if (refreshed.status === 'COMPLETED') {
        setActionSuccess(
          'Collection verified via QR code. Pickup is now COMPLETED.',
        );
      }
      onPickupMutated?.(refreshed);
    }
  };

  const statusMeta = getProviderPickupStatusMeta(pickup?.status);
  const allowConfirm = canConfirmProviderPickup(pickup, verificationStatus);
  const allowQr = canGenerateVerificationQr(pickup, verificationStatus);
  const allowCancel = canCancelProviderPickup(pickup, verificationStatus);
  const allowFail = canFailProviderPickup(pickup, verificationStatus);

  return (
    <>
      <Modal
        isOpen={Boolean(pickupId)}
        onClose={onClose}
        closeDisabled={isMutating}
        labelledBy="provider-pickup-detail-title"
        maxWidthClass="max-w-2xl"
        padding="lg"
      >
          <div className="flex items-start justify-between gap-4 border-b border-surface-border pb-4">
            <div className="space-y-1">
              <div className="flex flex-wrap items-center gap-2">
                {pickup && (
                  <Badge variant={statusMeta.variant}>{statusMeta.label}</Badge>
                )}
                <span className="font-mono text-xs text-slate-500">
                  Pickup ID: {pickupId}
                </span>
              </div>
              <h2
                id="provider-pickup-detail-title"
                className="text-xl font-bold text-slate-900"
              >
                {pickup?.donationTitle || 'Incoming Pickup Details'}
              </h2>
            </div>
            <Button
              variant="ghost"
              size="sm"
              onClick={onClose}
              aria-label="Close pickup details"
              disabled={isMutating}
            >
              <X className="h-4 w-4" aria-hidden="true" />
            </Button>
          </div>

          <div className="mt-4">
            {isLoading ? (
              <div className="py-10">
                <LoadingIndicator label="Loading pickup details..." />
              </div>
            ) : loadError ? (
              <div className="space-y-3 py-4">
                <div
                  role="alert"
                  className="flex items-start gap-2 rounded-xl border border-red-200 bg-red-50 p-3 text-sm text-red-700"
                >
                  <AlertCircle
                    className="mt-0.5 h-4 w-4 shrink-0"
                    aria-hidden="true"
                  />
                  <span>{loadError}</span>
                </div>
                <div className="flex justify-end gap-2">
                  <Button
                    variant="outline"
                    size="sm"
                    onClick={() => loadPickupDetail(pickupId)}
                  >
                    Retry
                  </Button>
                  <Button variant="outline" size="sm" onClick={onClose}>
                    Close
                  </Button>
                </div>
              </div>
            ) : pickup ? (
              <div className="space-y-5">
                {actionSuccess && (
                  <div
                    role="status"
                    className="flex items-start gap-2 rounded-xl border border-emerald-200 bg-emerald-50 p-3 text-sm text-emerald-800"
                  >
                    <CheckCircle2
                      className="mt-0.5 h-4 w-4 shrink-0"
                      aria-hidden="true"
                    />
                    <span>{actionSuccess}</span>
                  </div>
                )}

                {actionError && (
                  <div
                    role="alert"
                    className="flex items-start gap-2 rounded-xl border border-red-200 bg-red-50 p-3 text-sm text-red-700"
                  >
                    <AlertCircle
                      className="mt-0.5 h-4 w-4 shrink-0"
                      aria-hidden="true"
                    />
                    <span>{actionError}</span>
                  </div>
                )}

                <div className="rounded-xl border border-surface-border bg-surface-warm p-3 text-xs text-slate-700">
                  {statusMeta.description}
                </div>

                <div className="grid gap-4 rounded-xl border border-surface-border bg-surface-warm/70 p-4 sm:grid-cols-2">
                  <div>
                    <p className="text-xs font-semibold uppercase tracking-wide text-slate-500">
                      Approved Quantity
                    </p>
                    <p className="mt-1 text-base font-bold text-slate-900">
                      {pickup.requestedQuantity ?? '—'}{' '}
                      {getQuantityUnitLabel(pickup.quantityUnit)}
                    </p>
                  </div>
                  <div>
                    <p className="text-xs font-semibold uppercase tracking-wide text-slate-500">
                      Collecting NGO
                    </p>
                    <p className="mt-1 inline-flex items-center gap-1.5 text-sm font-semibold text-slate-900">
                      <Building2
                        className="h-4 w-4 text-slate-500"
                        aria-hidden="true"
                      />
                      <span>{pickup.ngoOrganisationName || '—'}</span>
                    </p>
                  </div>
                  <div>
                    <p className="text-xs font-semibold uppercase tracking-wide text-slate-500">
                      Scheduled Pickup Time
                    </p>
                    <p className="mt-1 inline-flex items-center gap-1.5 text-sm font-medium text-slate-900">
                      <CalendarClock
                        className="h-4 w-4 text-slate-500"
                        aria-hidden="true"
                      />
                      <span>
                        {formatDisplayDateTime(pickup.scheduledPickupAt)}
                      </span>
                    </p>
                  </div>
                  <div>
                    <p className="text-xs font-semibold uppercase tracking-wide text-slate-500">
                      Collection Address
                    </p>
                    <p className="mt-1 inline-flex items-start gap-1.5 text-sm text-slate-900">
                      <MapPin
                        className="mt-0.5 h-4 w-4 shrink-0 text-slate-500"
                        aria-hidden="true"
                      />
                      <span>{pickup.collectionAddress || '—'}</span>
                    </p>
                  </div>
                </div>

                {pickup.pickupInstructions && (
                  <div className="rounded-xl border border-surface-border p-4">
                    <p className="text-xs font-semibold uppercase tracking-wide text-slate-500">
                      NGO Pickup Instructions
                    </p>
                    <p className="mt-1 whitespace-pre-line text-sm text-slate-900">
                      {pickup.pickupInstructions}
                    </p>
                  </div>
                )}

                {pickup.statusReason && (
                  <div className="rounded-xl border border-surface-border bg-amber-50/70 p-4">
                    <p className="text-xs font-semibold uppercase tracking-wide text-amber-900">
                      Status Reason / Note
                    </p>
                    <p className="mt-1 whitespace-pre-line text-sm text-amber-900">
                      {pickup.statusReason}
                    </p>
                  </div>
                )}

                <div className="grid gap-3 text-xs text-slate-500 sm:grid-cols-2">
                  <div>
                    <span className="font-semibold text-slate-700">
                      Created:
                    </span>{' '}
                    {formatDisplayDateTime(pickup.createdAt)}
                  </div>
                  <div>
                    <span className="font-semibold text-slate-700">
                      Last Updated:
                    </span>{' '}
                    {formatDisplayDateTime(pickup.updatedAt)}
                  </div>
                </div>

                {activeAction === 'confirm' && (
                  <div className="space-y-3 rounded-xl border border-emerald-200 bg-emerald-50 p-4">
                    <p className="text-sm font-semibold text-emerald-900">
                      Confirm this scheduled pickup?
                    </p>
                    <p className="text-xs text-emerald-800">
                      Confirming signals to {pickup.ngoOrganisationName} that the
                      surplus food will be ready for collection at{' '}
                      {formatDisplayDateTime(pickup.scheduledPickupAt)}. Once
                      confirmed, the NGO can start collection or request a
                      reschedule if needed.
                    </p>
                    <div className="flex flex-wrap justify-end gap-2">
                      <Button
                        variant="outline"
                        size="sm"
                        onClick={resetActionPanels}
                        disabled={isMutating}
                      >
                        Cancel
                      </Button>
                      <Button
                        variant="primary"
                        size="sm"
                        onClick={handleConfirm}
                        disabled={isMutating}
                      >
                        {isMutating ? 'Confirming...' : 'Confirm Pickup'}
                      </Button>
                    </div>
                  </div>
                )}

                {(activeAction === 'cancel' || activeAction === 'fail') && (
                  <form
                    onSubmit={(e) => handleCancelOrFail(e, activeAction)}
                    className="space-y-3 rounded-xl border border-red-200 bg-red-50/70 p-4"
                    noValidate
                  >
                    <div className="flex items-start gap-2 text-xs text-red-800">
                      <AlertTriangle
                        className="mt-0.5 h-4 w-4 shrink-0"
                        aria-hidden="true"
                      />
                      <div>
                        <p className="text-sm font-semibold text-red-900">
                          {activeAction === 'cancel'
                            ? 'Cancel Pickup'
                            : 'Mark Pickup as Failed'}
                        </p>
                        <p className="mt-0.5 font-medium">
                          {activeAction === 'cancel'
                            ? 'Cancelling this pickup does NOT release approved donation quantities.'
                            : 'Marking this pickup as failed does NOT release approved donation quantities.'}
                        </p>
                      </div>
                    </div>

                    <Textarea
                      id="provider-pickup-reason-input"
                      name="reason"
                      label="Reason *"
                      rows={3}
                      maxLength={MAX_PICKUP_TEXT_LENGTH}
                      value={reason}
                      onChange={(e) => {
                        setReason(e.target.value);
                        if (reasonError) {
                          setReasonError('');
                        }
                      }}
                      placeholder={
                        activeAction === 'cancel'
                          ? 'Explain why this pickup is being cancelled...'
                          : 'Explain why collection could not be completed...'
                      }
                      error={reasonError}
                      disabled={isMutating}
                    />

                    <div className="flex flex-wrap justify-end gap-2">
                      <Button
                        type="button"
                        variant="outline"
                        size="sm"
                        onClick={resetActionPanels}
                        disabled={isMutating}
                      >
                        Back
                      </Button>
                      <Button
                        type="submit"
                        variant="danger"
                        size="sm"
                        disabled={isMutating}
                      >
                        {isMutating
                          ? 'Saving...'
                          : activeAction === 'cancel'
                            ? 'Confirm Cancellation'
                            : 'Confirm Failure'}
                      </Button>
                    </div>
                  </form>
                )}

                <div className="flex flex-wrap items-center justify-end gap-2 border-t border-surface-border pt-4">
                  {!activeAction && allowConfirm && (
                    <Button
                      variant="primary"
                      size="sm"
                      onClick={() => openActionPanel('confirm')}
                      disabled={isMutating}
                    >
                      <CheckCircle2
                        className="h-3.5 w-3.5"
                        aria-hidden="true"
                      />
                      <span>Confirm Pickup</span>
                    </Button>
                  )}

                  {!activeAction && allowQr && (
                    <Button
                      variant="primary"
                      size="sm"
                      onClick={() => setShowQrModal(true)}
                      disabled={isMutating}
                    >
                      <QrCode className="h-3.5 w-3.5" aria-hidden="true" />
                      <span>Generate Verification QR</span>
                    </Button>
                  )}

                  {!activeAction && allowCancel && (
                    <Button
                      variant="outline"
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
                      variant="danger"
                      size="sm"
                      onClick={() => openActionPanel('fail')}
                      disabled={isMutating}
                    >
                      <AlertTriangle
                        className="h-3.5 w-3.5"
                        aria-hidden="true"
                      />
                      <span>Mark Failed</span>
                    </Button>
                  )}

                  <Button
                    variant="outline"
                    size="sm"
                    onClick={onClose}
                    disabled={isMutating}
                  >
                    Close
                  </Button>
                </div>
              </div>
            ) : null}
          </div>
      </Modal>

      {showQrModal && pickup && (
        <ProviderQrModal
          pickup={pickup}
          verificationStatus={verificationStatus}
          onClose={handleQrModalClose}
        />
      )}
    </>
  );
}
