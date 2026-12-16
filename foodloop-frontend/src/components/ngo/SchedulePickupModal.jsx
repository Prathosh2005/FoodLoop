import { useEffect, useRef, useState } from 'react';
import { AlertCircle, CalendarPlus, Info, X } from 'lucide-react';
import { MAX_PICKUP_TEXT_LENGTH } from '../../constants/apiConfig';
import { schedulePickup } from '../../services/ngoPickupService';
import { getQuantityUnitLabel } from '../../utils/donationUtils';
import {
  canSchedulePickupForRequest,
  classifyPickupError,
  validateSchedulePickupForm,
} from '../../utils/ngoPickupUtils';
import { Button, Input, LoadingIndicator, Modal, Textarea } from '../ui';

export function SchedulePickupModal({
  request,
  verificationStatus,
  onClose,
  onScheduled,
}) {
  const requestId = request?.id ?? null;
  const eligible = canSchedulePickupForRequest(request, verificationStatus);

  const [scheduledPickupAt, setScheduledPickupAt] = useState('');
  const [collectionAddress, setCollectionAddress] = useState('');
  const [pickupInstructions, setPickupInstructions] = useState('');
  const [fieldErrors, setFieldErrors] = useState({});
  const [submitError, setSubmitError] = useState(null);
  const [isSubmitting, setIsSubmitting] = useState(false);

  const isMountedRef = useRef(true);
  const submitSeqRef = useRef(0);
  const isSubmittingRef = useRef(false);

  useEffect(() => {
    isMountedRef.current = true;
    return () => {
      isMountedRef.current = false;
    };
  }, []);

  useEffect(() => {
    submitSeqRef.current += 1;
    isSubmittingRef.current = false;
    setScheduledPickupAt('');
    setCollectionAddress('');
    setPickupInstructions('');
    setFieldErrors({});
    setSubmitError(null);
    setIsSubmitting(false);
  }, [requestId]);

  if (!request) {
    return null;
  }

  const handleSubmit = async (event) => {
    event.preventDefault();
    if (!eligible || isSubmittingRef.current) {
      return;
    }

    const validation = validateSchedulePickupForm({
      scheduledPickupAt,
      collectionAddress,
      pickupInstructions,
    });

    if (!validation.valid) {
      setFieldErrors(validation.fieldErrors);
      setSubmitError(null);
      return;
    }

    const activeSeq = ++submitSeqRef.current;
    isSubmittingRef.current = true;
    setIsSubmitting(true);
    setFieldErrors({});
    setSubmitError(null);

    try {
      const createdPickup = await schedulePickup(request.id, {
        scheduledPickupAt,
        collectionAddress,
        pickupInstructions,
      });

      if (!isMountedRef.current || activeSeq !== submitSeqRef.current) {
        return;
      }

      if (onScheduled) {
        onScheduled(createdPickup);
      }
    } catch (err) {
      if (!isMountedRef.current || activeSeq !== submitSeqRef.current) {
        return;
      }
      const classified = classifyPickupError(err);
      setSubmitError(classified);
      if (classified.status === 400 && classified.fieldErrors) {
        setFieldErrors(classified.fieldErrors);
      }
    } finally {
      if (isMountedRef.current && activeSeq === submitSeqRef.current) {
        isSubmittingRef.current = false;
        setIsSubmitting(false);
      }
    }
  };

  return (
    <Modal
      isOpen={Boolean(request)}
      onClose={onClose}
      closeDisabled={isSubmitting}
      labelledBy="schedule-pickup-modal-title"
      maxWidthClass="max-w-xl"
    >
        <div className="sticky top-0 z-10 flex items-center justify-between border-b border-surface-border bg-white px-6 py-4">
          <div className="min-w-0">
            <h2 id="schedule-pickup-modal-title" className="text-lg font-bold text-slate-900">
              Schedule Pickup
            </h2>
            <p className="truncate text-xs text-slate-600">
              {request.donationTitle} &bull; {request.requestedQuantity}{' '}
              {getQuantityUnitLabel(request.quantityUnit)}
            </p>
          </div>
          <button
            type="button"
            onClick={onClose}
            disabled={isSubmitting}
            className="rounded-lg p-1.5 text-slate-500 hover:bg-surface-warm hover:text-slate-800 disabled:opacity-50"
            aria-label="Close schedule pickup modal"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <div className="space-y-4 p-6">
          <div className="flex items-start gap-2.5 rounded-xl border border-brand-200 bg-brand-50/60 px-4 py-3 text-xs text-brand-950">
            <Info className="mt-0.5 h-4 w-4 shrink-0 text-brand-700" aria-hidden="true" />
            <p>
              A newly scheduled pickup starts in <strong>SCHEDULED</strong> status and awaits
              provider confirmation. The backend enforces the donation collection deadline and
              blocks duplicate active pickups.
            </p>
          </div>

          {!eligible ? (
            <div
              role="alert"
              className="rounded-xl border border-amber-200 bg-amber-50 px-4 py-3 text-xs text-amber-950"
            >
              Only <strong>VERIFIED</strong> NGOs can schedule pickups for{' '}
              <strong>APPROVED</strong> donation requests.
            </div>
          ) : (
            <form onSubmit={handleSubmit} className="space-y-4">
              {submitError && (
                <div
                  role="alert"
                  className="flex items-start gap-2.5 rounded-xl border border-red-200 bg-red-50 px-4 py-3 text-xs text-red-900"
                >
                  <AlertCircle
                    className="mt-0.5 h-4 w-4 shrink-0 text-red-700"
                    aria-hidden="true"
                  />
                  <div className="space-y-0.5">
                    <p className="font-semibold">{submitError.message}</p>
                    {submitError.isConflict && (
                      <p className="text-red-800">
                        Check the My Pickups tab if an active or completed pickup already exists for
                        this request.
                      </p>
                    )}
                  </div>
                </div>
              )}

              <Input
                label="Scheduled Pickup Date & Time"
                name="scheduledPickupAt"
                type="datetime-local"
                required
                value={scheduledPickupAt}
                onChange={(e) => {
                  setScheduledPickupAt(e.target.value);
                  if (fieldErrors.scheduledPickupAt) {
                    setFieldErrors((prev) => ({ ...prev, scheduledPickupAt: undefined }));
                  }
                }}
                error={fieldErrors.scheduledPickupAt}
                helperText="Local date and time; must be in the future and no later than the donation deadline."
                disabled={isSubmitting}
              />

              <Input
                label="Collection Address"
                name="collectionAddress"
                required
                maxLength={MAX_PICKUP_TEXT_LENGTH}
                placeholder="Enter exact pickup street address or dock"
                value={collectionAddress}
                onChange={(e) => {
                  setCollectionAddress(e.target.value);
                  if (fieldErrors.collectionAddress) {
                    setFieldErrors((prev) => ({ ...prev, collectionAddress: undefined }));
                  }
                }}
                error={fieldErrors.collectionAddress}
                helperText={`${collectionAddress.trim().length}/${MAX_PICKUP_TEXT_LENGTH} characters`}
                disabled={isSubmitting}
              />

              <Textarea
                label="Pickup Instructions (Optional)"
                name="pickupInstructions"
                rows={3}
                maxLength={MAX_PICKUP_TEXT_LENGTH}
                placeholder="Vehicle access notes, driver contact, or crate requirements (max 500 characters)"
                value={pickupInstructions}
                onChange={(e) => {
                  setPickupInstructions(e.target.value);
                  if (fieldErrors.pickupInstructions) {
                    setFieldErrors((prev) => ({ ...prev, pickupInstructions: undefined }));
                  }
                }}
                error={fieldErrors.pickupInstructions}
                helperText={`${pickupInstructions.trim().length}/${MAX_PICKUP_TEXT_LENGTH} characters`}
                disabled={isSubmitting}
              />

              <div className="flex flex-wrap items-center justify-end gap-2 border-t border-surface-border pt-4">
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  onClick={onClose}
                  disabled={isSubmitting}
                >
                  Cancel
                </Button>
                <Button type="submit" variant="primary" size="sm" disabled={isSubmitting}>
                  {isSubmitting ? (
                    <LoadingIndicator
                      size="sm"
                      label="Scheduling..."
                      className="text-white"
                    />
                  ) : (
                    <>
                      <CalendarPlus className="h-3.5 w-3.5" aria-hidden="true" />
                      <span>Confirm Schedule</span>
                    </>
                  )}
                </Button>
              </div>
            </form>
          )}
        </div>
    </Modal>
  );
}
