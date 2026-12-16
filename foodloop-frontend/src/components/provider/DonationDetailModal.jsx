import { useEffect, useState } from 'react';
import {
  AlertCircle,
  CheckCircle2,
  ClipboardList,
  Edit3,
  MapPin,
  Send,
  ShieldCheck,
  X,
  XCircle,
} from 'lucide-react';
import { Button, LoadingIndicator, Modal } from '../ui';
import { CategoryFoodPhoto } from '../common/CategoryFoodPhoto';
import { cancelDonation, getDonationById, publishDonation } from '../../services/donationService';
import { canDonationHaveRequests } from '../../utils/donationRequestUtils';
import {
  canCancelDonation,
  canEditDonation,
  canPublishDonation,
  formatDisplayDateTime,
  getFoodCategoryLabel,
  getQuantityUnitLabel,
} from '../../utils/donationUtils';
import { normalizeApiError } from '../../utils/errorUtils';
import { DonationStatusBadge } from './DonationStatusBadge';

export function DonationDetailModal({
  donationId,
  isVerifiedProvider,
  onClose,
  onEditRequested,
  onViewRequests,
  onActionCompleted,
}) {
  const [donation, setDonation] = useState(null);
  const [isLoading, setIsLoading] = useState(false);
  const [loadError, setLoadError] = useState('');
  const [actionError, setActionError] = useState('');
  const [pendingConfirm, setPendingConfirm] = useState(null); // 'publish' | 'cancel' | null
  const [isMutating, setIsMutating] = useState(false);
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    if (!donationId) {
      setDonation(null);
      setIsLoading(false);
      setLoadError('');
      setActionError('');
      setPendingConfirm(null);
      setIsMutating(false);
      return;
    }

    let active = true;
    setIsLoading(true);
    setLoadError('');
    setActionError('');
    setPendingConfirm(null);

    getDonationById(donationId)
      .then((data) => {
        if (active) {
          setDonation(data);
        }
      })
      .catch((err) => {
        if (active) {
          const normalized = normalizeApiError(err);
          setLoadError(normalized.message);
          setDonation(null);
        }
      })
      .finally(() => {
        if (active) {
          setIsLoading(false);
        }
      });

    return () => {
      active = false;
    };
  }, [donationId, reloadKey]);

  if (!donationId) {
    return null;
  }

  const handleConfirmAction = async () => {
    if (!donation || !pendingConfirm || isMutating) {
      return;
    }
    setActionError('');
    setIsMutating(true);

    try {
      const updated =
        pendingConfirm === 'publish'
          ? await publishDonation(donation.id)
          : await cancelDonation(donation.id);
      setDonation(updated);
      const completedAction = pendingConfirm;
      setPendingConfirm(null);
      onActionCompleted(updated, completedAction);
    } catch (err) {
      const normalized = normalizeApiError(err);
      if (normalized.status === 403 && pendingConfirm === 'publish' && !isVerifiedProvider) {
        setActionError(
          'Your organisation must have VERIFIED status before publishing donations.',
        );
      } else {
        setActionError(normalized.message);
      }
      setPendingConfirm(null);
    } finally {
      setIsMutating(false);
    }
  };

  const editable = canEditDonation(donation);
  const publishReady = canPublishDonation(donation);
  const cancellable = canCancelDonation(donation);

  return (
    <Modal
      isOpen={Boolean(donationId)}
      onClose={onClose}
      closeDisabled={isMutating}
      labelledBy="donation-detail-title"
      maxWidthClass="max-w-2xl"
    >
        <div className="sticky top-0 z-10 flex items-center justify-between border-b border-surface-border bg-white px-6 py-4">
          <h2 id="donation-detail-title" className="text-lg font-bold text-slate-900">
            Donation Details
          </h2>
          <button
            type="button"
            onClick={onClose}
            disabled={isMutating}
            className="rounded-lg p-1.5 text-slate-500 hover:bg-surface-warm hover:text-slate-800 disabled:opacity-50"
            aria-label="Close details"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <div className="p-6">
          {isLoading ? (
            <div className="flex justify-center py-12">
              <LoadingIndicator label="Loading donation details..." />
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
                <Button variant="secondary" size="sm" onClick={() => setReloadKey((k) => k + 1)}>
                  Retry
                </Button>
                <Button variant="outline" size="sm" onClick={onClose}>
                  Close
                </Button>
              </div>
            </div>
          ) : donation ? (
            <div className="space-y-6">
              <div className="flex flex-wrap items-start justify-between gap-3">
                <div className="space-y-1">
                  <h3 className="text-xl font-bold text-slate-900">{donation.title}</h3>
                  <p className="text-xs text-slate-500">
                    {donation.providerOrganisationName || 'Your Provider Organisation'} &bull; ID:{' '}
                    <span className="font-mono">{donation.id}</span>
                  </p>
                </div>
                <DonationStatusBadge status={donation.status} />
              </div>

              <CategoryFoodPhoto
                foodCategory={donation.foodCategory}
                aspectClass="aspect-[21/9]"
              />

              {actionError && (
                <div
                  role="alert"
                  className="flex items-start gap-2.5 rounded-xl border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-900"
                >
                  <AlertCircle
                    className="mt-0.5 h-4 w-4 shrink-0 text-red-700"
                    aria-hidden="true"
                  />
                  <span>{actionError}</span>
                </div>
              )}

              {pendingConfirm && (
                <div
                  role="alertdialog"
                  className="space-y-3 rounded-xl border border-amber-200 bg-amber-50 p-4 text-sm text-amber-950"
                >
                  <p className="font-semibold">
                    {pendingConfirm === 'publish'
                      ? 'Confirm Publishing Donation'
                      : 'Confirm Cancelling Donation'}
                  </p>
                  <p className="text-xs leading-relaxed">
                    {pendingConfirm === 'publish'
                      ? 'Publishing transitions this donation from DRAFT to AVAILABLE so verified NGOs can discover and request portions.'
                      : 'Cancelling moves this donation permanently to CANCELLED and cannot be undone.'}
                  </p>
                  <div className="flex flex-wrap gap-2">
                    <Button
                      variant={pendingConfirm === 'publish' ? 'primary' : 'danger'}
                      size="sm"
                      onClick={handleConfirmAction}
                      disabled={isMutating}
                    >
                      {isMutating ? (
                        <LoadingIndicator
                          size="sm"
                          label="Processing..."
                          className="text-white"
                        />
                      ) : pendingConfirm === 'publish' ? (
                        'Yes, Publish Now'
                      ) : (
                        'Yes, Cancel Donation'
                      )}
                    </Button>
                    <Button
                      variant="outline"
                      size="sm"
                      onClick={() => setPendingConfirm(null)}
                      disabled={isMutating}
                    >
                      Keep As Is
                    </Button>
                  </div>
                </div>
              )}

              <dl className="grid gap-4 rounded-xl border border-surface-border bg-surface-warm p-4 text-sm sm:grid-cols-2">
                <div>
                  <dt className="text-xs font-semibold uppercase tracking-wider text-slate-500">
                    Food Category
                  </dt>
                  <dd className="mt-1 font-medium text-slate-900">
                    {getFoodCategoryLabel(donation.foodCategory)}
                  </dd>
                </div>
                <div>
                  <dt className="text-xs font-semibold uppercase tracking-wider text-slate-500">
                    Total Donation Quantity
                  </dt>
                  <dd className="mt-1 font-medium text-slate-900">
                    {donation.quantity} {getQuantityUnitLabel(donation.quantityUnit)}
                  </dd>
                </div>
                {donation.remainingQuantity !== undefined &&
                  donation.remainingQuantity !== null && (
                    <div>
                      <dt className="text-xs font-semibold uppercase tracking-wider text-slate-500">
                        Remaining Unreserved Quantity
                      </dt>
                      <dd className="mt-1 font-bold text-brand-800">
                        {donation.remainingQuantity}{' '}
                        {getQuantityUnitLabel(donation.quantityUnit)}
                      </dd>
                    </div>
                  )}
                <div>
                  <dt className="text-xs font-semibold uppercase tracking-wider text-slate-500">
                    Prepared At
                  </dt>
                  <dd className="mt-1 font-medium text-slate-900">
                    {formatDisplayDateTime(donation.preparedAt)}
                  </dd>
                </div>
                <div>
                  <dt className="text-xs font-semibold uppercase tracking-wider text-slate-500">
                    Collection Deadline
                  </dt>
                  <dd className="mt-1 font-medium text-slate-900">
                    {formatDisplayDateTime(donation.availableUntil)}
                  </dd>
                </div>
                <div className="sm:col-span-2">
                  <dt className="text-xs font-semibold uppercase tracking-wider text-slate-500">
                    Pickup Address
                  </dt>
                  <dd className="mt-1 flex items-start gap-1.5 font-medium text-slate-900">
                    <MapPin className="mt-0.5 h-4 w-4 shrink-0 text-brand-700" aria-hidden="true" />
                    <span>{donation.pickupAddress}</span>
                  </dd>
                </div>
                <div className="sm:col-span-2">
                  <dt className="text-xs font-semibold uppercase tracking-wider text-slate-500">
                    Food Safety Confirmation
                  </dt>
                  <dd className="mt-1 flex items-center gap-1.5 font-medium">
                    {donation.foodSafetyConfirmed ? (
                      <>
                        <CheckCircle2
                          className="h-4 w-4 text-emerald-700"
                          aria-hidden="true"
                        />
                        <span className="text-emerald-800">Confirmed</span>
                      </>
                    ) : (
                      <>
                        <ShieldCheck className="h-4 w-4 text-amber-700" aria-hidden="true" />
                        <span className="text-amber-800">
                          Not confirmed yet (required before publishing)
                        </span>
                      </>
                    )}
                  </dd>
                </div>
              </dl>

              {(donation.description ||
                donation.storageInstructions ||
                donation.allergenInformation) && (
                <dl className="space-y-3 text-sm">
                  {donation.description && (
                    <div>
                      <dt className="text-xs font-semibold uppercase tracking-wider text-slate-500">
                        Description
                      </dt>
                      <dd className="mt-1 text-slate-700">{donation.description}</dd>
                    </div>
                  )}
                  {donation.storageInstructions && (
                    <div>
                      <dt className="text-xs font-semibold uppercase tracking-wider text-slate-500">
                        Storage Instructions
                      </dt>
                      <dd className="mt-1 text-slate-700">{donation.storageInstructions}</dd>
                    </div>
                  )}
                  {donation.allergenInformation && (
                    <div>
                      <dt className="text-xs font-semibold uppercase tracking-wider text-slate-500">
                        Allergen Information
                      </dt>
                      <dd className="mt-1 text-slate-700">{donation.allergenInformation}</dd>
                    </div>
                  )}
                </dl>
              )}

              <div className="flex flex-wrap justify-between gap-2 border-t border-surface-border pt-4 text-xs text-slate-500">
                <span>Created: {formatDisplayDateTime(donation.createdAt)}</span>
                <span>Updated: {formatDisplayDateTime(donation.updatedAt)}</span>
              </div>

              <div className="flex flex-wrap items-center justify-end gap-2 border-t border-surface-border pt-4">
                {editable && (
                  <Button
                    variant="secondary"
                    size="sm"
                    onClick={() => onEditRequested(donation)}
                    disabled={isMutating}
                  >
                    <Edit3 className="h-3.5 w-3.5" aria-hidden="true" />
                    <span>Edit Draft</span>
                  </Button>
                )}

                {publishReady && (
                  <Button
                    variant="primary"
                    size="sm"
                    onClick={() => setPendingConfirm('publish')}
                    disabled={isMutating || !isVerifiedProvider}
                    title={
                      !isVerifiedProvider
                        ? 'Organisation must be VERIFIED to publish donations'
                        : 'Publish donation'
                    }
                  >
                    <Send className="h-3.5 w-3.5" aria-hidden="true" />
                    <span>Publish</span>
                  </Button>
                )}

                {cancellable && (
                  <Button
                    variant="danger"
                    size="sm"
                    onClick={() => setPendingConfirm('cancel')}
                    disabled={isMutating}
                  >
                    <XCircle className="h-3.5 w-3.5" aria-hidden="true" />
                    <span>Cancel Donation</span>
                  </Button>
                )}

                {canDonationHaveRequests(donation) && onViewRequests && (
                  <Button
                    variant="outline"
                    size="sm"
                    onClick={() => onViewRequests(donation)}
                    disabled={isMutating}
                    title={
                      !isVerifiedProvider
                        ? 'Organisation must be VERIFIED to view incoming requests'
                        : 'View incoming NGO requests'
                    }
                  >
                    <ClipboardList className="h-3.5 w-3.5" aria-hidden="true" />
                    <span>Incoming Requests</span>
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
  );
}
