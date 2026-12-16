import { useCallback, useEffect, useRef, useState } from 'react';
import {
  AlertCircle,
  Building2,
  CheckCircle2,
  MapPin,
  RefreshCw,
  Send,
  ShieldCheck,
  X,
} from 'lucide-react';
import {
  DONATION_STATUSES,
  MAX_NGO_REQUEST_MESSAGE_LENGTH,
} from '../../constants/apiConfig';
import { getDiscoverableDonationById } from '../../services/ngoDonationService';
import { submitDonationRequest } from '../../services/ngoRequestService';
import {
  formatDisplayDateTime,
  getFoodCategoryLabel,
  getQuantityUnitLabel,
} from '../../utils/donationUtils';
import { normalizeApiError } from '../../utils/errorUtils';
import { FOOD_SAFETY_ATTESTATION_NOTE } from '../../utils/ngoDiscoveryUtils';
import {
  canSubmitDonationRequest,
  classifyNgoRequestSubmitError,
  validateNgoRequestForm,
} from '../../utils/ngoRequestUtils';
import { DonationStatusBadge } from '../provider/DonationStatusBadge';
import { RequestStatusBadge } from '../provider/RequestStatusBadge';
import { CategoryFoodPhoto } from '../common/CategoryFoodPhoto';
import { Button, Card, Input, LoadingIndicator, Modal, Textarea } from '../ui';

export function NgoDonationDetailModal({
  donationId,
  isVerifiedNgo,
  onClose,
  onRefreshList,
}) {
  const [donation, setDonation] = useState(null);
  const [isLoading, setIsLoading] = useState(false);
  const [loadError, setLoadError] = useState('');
  const [errorStatus, setErrorStatus] = useState(0);
  const [reloadKey, setReloadKey] = useState(0);

  const [requestedQuantity, setRequestedQuantity] = useState('');
  const [message, setMessage] = useState('');
  const [fieldErrors, setFieldErrors] = useState({});
  const [isConfirming, setIsConfirming] = useState(false);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState(null);
  const [submittedRequest, setSubmittedRequest] = useState(null);

  const isMountedRef = useRef(true);
  const requestSeqRef = useRef(0);
  const submissionSeqRef = useRef(0);
  const isSubmittingRef = useRef(false);

  const resetSubmissionState = useCallback(() => {
    submissionSeqRef.current += 1;
    isSubmittingRef.current = false;
    setRequestedQuantity('');
    setMessage('');
    setFieldErrors({});
    setIsConfirming(false);
    setIsSubmitting(false);
    setSubmitError(null);
    setSubmittedRequest(null);
  }, []);

  useEffect(() => {
    isMountedRef.current = true;
    return () => {
      isMountedRef.current = false;
    };
  }, []);

  const fetchDetails = useCallback(async (targetId) => {
    const requestSeq = ++requestSeqRef.current;
    setIsLoading(true);
    setLoadError('');
    setErrorStatus(0);

    try {
      const data = await getDiscoverableDonationById(targetId);
      if (isMountedRef.current && requestSeq === requestSeqRef.current) {
        setDonation(data);
      }
    } catch (err) {
      if (isMountedRef.current && requestSeq === requestSeqRef.current) {
        const normalized = normalizeApiError(err);
        setLoadError(normalized.message);
        setErrorStatus(normalized.status);
        setDonation(null);
      }
    } finally {
      if (isMountedRef.current && requestSeq === requestSeqRef.current) {
        setIsLoading(false);
      }
    }
  }, []);

  useEffect(() => {
    resetSubmissionState();

    if (!donationId || !isVerifiedNgo) {
      requestSeqRef.current += 1;
      setDonation(null);
      setIsLoading(false);
      setLoadError('');
      setErrorStatus(0);
      return;
    }

    fetchDetails(donationId);
  }, [donationId, isVerifiedNgo, reloadKey, fetchDetails, resetSubmissionState]);

  if (!donationId) {
    return null;
  }

  const eligibleForRequest = canSubmitDonationRequest(donation, isVerifiedNgo);
  const hasRemainingQuantity =
    donation?.remainingQuantity !== undefined && donation?.remainingQuantity !== null;
  const maxRequestQuantity = hasRemainingQuantity
    ? donation.remainingQuantity
    : donation?.quantity;
  const maxQuantityLabel = hasRemainingQuantity
    ? 'Remaining Quantity'
    : 'Total Donation Quantity';

  const handleRequestSubmitStep = (event) => {
    event.preventDefault();
    if (!eligibleForRequest || isSubmittingRef.current || submittedRequest) {
      return;
    }

    const validation = validateNgoRequestForm(
      {
        requestedQuantity,
        quantityUnit: donation.quantityUnit,
        message,
      },
      donation,
    );

    if (!validation.valid) {
      setFieldErrors(validation.fieldErrors);
      setSubmitError(null);
      return;
    }

    setFieldErrors({});
    setSubmitError(null);
    setIsConfirming(true);
  };

  const handleConfirmSubmission = async () => {
    if (!eligibleForRequest || isSubmittingRef.current || submittedRequest) {
      return;
    }

    const validation = validateNgoRequestForm(
      {
        requestedQuantity,
        quantityUnit: donation.quantityUnit,
        message,
      },
      donation,
    );

    if (!validation.valid) {
      setFieldErrors(validation.fieldErrors);
      setIsConfirming(false);
      return;
    }

    const activeSeq = ++submissionSeqRef.current;
    isSubmittingRef.current = true;
    setIsSubmitting(true);
    setSubmitError(null);
    setFieldErrors({});

    try {
      const created = await submitDonationRequest(donation.id, validation.payload);
      if (!isMountedRef.current || activeSeq !== submissionSeqRef.current) {
        return;
      }

      setSubmittedRequest(created);
      setIsConfirming(false);
      setFieldErrors({});
      setSubmitError(null);

      if (onRefreshList) {
        onRefreshList();
      }
    } catch (err) {
      if (!isMountedRef.current || activeSeq !== submissionSeqRef.current) {
        return;
      }

      const classified = classifyNgoRequestSubmitError(err);
      setSubmitError(classified);
      if (classified.status === 400 && classified.fieldErrors) {
        setFieldErrors(classified.fieldErrors);
        setIsConfirming(false);
      }
    } finally {
      if (isMountedRef.current && activeSeq === submissionSeqRef.current) {
        isSubmittingRef.current = false;
        setIsSubmitting(false);
      }
    }
  };

  return (
    <Modal
      isOpen={Boolean(donationId)}
      onClose={onClose}
      closeDisabled={isSubmitting}
      labelledBy="ngo-donation-detail-title"
      maxWidthClass="max-w-2xl"
    >
        <div className="sticky top-0 z-10 flex items-center justify-between border-b border-surface-border bg-white px-6 py-4">
          <h2 id="ngo-donation-detail-title" className="text-lg font-bold text-slate-900">
            Donation Details
          </h2>
          <button
            type="button"
            onClick={onClose}
            disabled={isSubmitting}
            className="rounded-lg p-1.5 text-slate-500 hover:bg-surface-warm hover:text-slate-800 disabled:opacity-50"
            aria-label="Close donation details"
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
                <div className="space-y-1">
                  <p>{loadError}</p>
                  {errorStatus === 404 && (
                    <p className="text-xs text-red-800">
                      This donation may have expired, been cancelled, or become fully reserved.
                    </p>
                  )}
                </div>
              </div>
              <div className="flex flex-wrap justify-end gap-2">
                {errorStatus === 404 && onRefreshList ? (
                  <Button
                    variant="secondary"
                    size="sm"
                    onClick={() => {
                      onClose();
                      onRefreshList();
                    }}
                  >
                    <RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />
                    <span>Refresh Discovery List</span>
                  </Button>
                ) : (
                  <Button
                    variant="secondary"
                    size="sm"
                    onClick={() => setReloadKey((k) => k + 1)}
                  >
                    <RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />
                    <span>Retry</span>
                  </Button>
                )}
                <Button variant="outline" size="sm" onClick={onClose}>
                  Close
                </Button>
              </div>
            </div>
          ) : donation ? (
            <div className="space-y-5">
              <div className="flex flex-wrap items-start justify-between gap-3">
                <div className="space-y-1">
                  <h3 className="text-xl font-bold text-slate-900">{donation.title}</h3>
                  <p className="flex flex-wrap items-center gap-1.5 text-xs text-slate-600">
                    <Building2 className="h-3.5 w-3.5 text-brand-700" aria-hidden="true" />
                    <span className="font-semibold text-slate-800">
                      {donation.providerOrganisationName || 'Verified Provider'}
                    </span>
                    <span>&bull;</span>
                    <span className="font-mono text-slate-500">ID: {donation.id}</span>
                  </p>
                </div>
                <DonationStatusBadge status={donation.status} />
              </div>

              <CategoryFoodPhoto
                foodCategory={donation.foodCategory}
                aspectClass="aspect-[21/9]"
              />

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
                  <dd className="mt-1 font-bold text-slate-900">
                    {donation.quantity} {getQuantityUnitLabel(donation.quantityUnit)}
                  </dd>
                </div>
                {hasRemainingQuantity && (
                  <div>
                    <dt className="text-xs font-semibold uppercase tracking-wider text-slate-500">
                      Remaining Quantity
                    </dt>
                    <dd className="mt-1 font-bold text-brand-800">
                      {donation.remainingQuantity} {getQuantityUnitLabel(donation.quantityUnit)}
                    </dd>
                    <dd className="mt-0.5 text-[11px] text-slate-500">
                      Available after already approved reservations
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
                    Available Until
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
                    Provider Food Safety Self-Confirmation
                  </dt>
                  <dd className="mt-1 space-y-1">
                    <p className="flex items-center gap-1.5 font-medium">
                      <ShieldCheck
                        className={`h-4 w-4 ${
                          donation.foodSafetyConfirmed ? 'text-emerald-700' : 'text-amber-700'
                        }`}
                        aria-hidden="true"
                      />
                      <span
                        className={
                          donation.foodSafetyConfirmed ? 'text-emerald-800' : 'text-amber-800'
                        }
                      >
                        {donation.foodSafetyConfirmed
                          ? 'Provider self-confirmed food safety compliance'
                          : 'Provider self-confirmation not recorded'}
                      </span>
                    </p>
                    <p className="text-xs text-slate-500">{FOOD_SAFETY_ATTESTATION_NOTE}</p>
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

              {/* Module 8.4B: Inline NGO Donation Request Submission */}
              <section
                aria-label="Donation request submission"
                className="space-y-4 border-t border-surface-border pt-5"
              >
                {submittedRequest ? (
                  <Card
                    padding="md"
                    className="space-y-3 border-emerald-200 bg-emerald-50/70"
                  >
                    <div className="flex flex-wrap items-start justify-between gap-2">
                      <div className="flex items-start gap-2.5 text-emerald-950">
                        <CheckCircle2
                          className="mt-0.5 h-5 w-5 shrink-0 text-emerald-700"
                          aria-hidden="true"
                        />
                        <div>
                          <h4 className="text-sm font-bold">Donation Request Submitted</h4>
                          <p className="text-xs text-emerald-900">
                            Your request starts in PENDING status and does not reserve portions
                            until approved by the provider.
                          </p>
                        </div>
                      </div>
                      <RequestStatusBadge status={submittedRequest.status} />
                    </div>

                    <dl className="grid gap-2.5 rounded-lg border border-emerald-200/80 bg-white/80 p-3 text-xs sm:grid-cols-2">
                      <div>
                        <dt className="font-semibold uppercase tracking-wider text-slate-500">
                          Request ID
                        </dt>
                        <dd className="mt-0.5 font-mono text-slate-800">{submittedRequest.id}</dd>
                      </div>
                      <div>
                        <dt className="font-semibold uppercase tracking-wider text-slate-500">
                          Requested Quantity
                        </dt>
                        <dd className="mt-0.5 font-bold text-slate-900">
                          {submittedRequest.requestedQuantity}{' '}
                          {getQuantityUnitLabel(submittedRequest.quantityUnit)}
                        </dd>
                      </div>
                      {submittedRequest.createdAt && (
                        <div>
                          <dt className="font-semibold uppercase tracking-wider text-slate-500">
                            Submitted At
                          </dt>
                          <dd className="mt-0.5 text-slate-800">
                            {formatDisplayDateTime(submittedRequest.createdAt)}
                          </dd>
                        </div>
                      )}
                      {submittedRequest.message && (
                        <div className="sm:col-span-2">
                          <dt className="font-semibold uppercase tracking-wider text-slate-500">
                            Your Message
                          </dt>
                          <dd className="mt-0.5 text-slate-800">{submittedRequest.message}</dd>
                        </div>
                      )}
                    </dl>
                  </Card>
                ) : !isVerifiedNgo ? (
                  <p className="rounded-xl border border-amber-200 bg-amber-50 px-4 py-3 text-xs text-amber-900">
                    Only VERIFIED NGO organisations can submit donation requests.
                  </p>
                ) : donation.status !== DONATION_STATUSES.AVAILABLE ? (
                  <p className="rounded-xl border border-surface-border bg-surface-warm px-4 py-3 text-xs text-slate-700">
                    Requests can only be submitted while a donation is AVAILABLE (current status:{' '}
                    <strong>{donation.status}</strong>).
                  </p>
                ) : (
                  <div className="space-y-4 rounded-xl border border-surface-border bg-surface-warm/50 p-4">
                    <div className="space-y-1">
                      <h4 className="text-sm font-bold text-slate-900">
                        Request Surplus Food Portions
                      </h4>
                      <p className="text-xs text-slate-600">
                        Enter how much your NGO can collect up to the{' '}
                        <strong>{maxQuantityLabel}</strong> ({maxRequestQuantity}{' '}
                        {getQuantityUnitLabel(donation.quantityUnit)}). Final remaining
                        quantity is re-verified under lock when the provider approves your request.
                      </p>
                    </div>

                    {submitError && (
                      <div
                        role="alert"
                        className="flex flex-wrap items-start justify-between gap-3 rounded-xl border border-red-200 bg-red-50 px-4 py-3 text-xs text-red-900"
                      >
                        <div className="flex items-start gap-2">
                          <AlertCircle
                            className="mt-0.5 h-4 w-4 shrink-0 text-red-700"
                            aria-hidden="true"
                          />
                          <div className="space-y-0.5">
                            <p className="font-semibold">{submitError.message}</p>
                            {submitError.status === 403 && (
                              <p className="text-red-800">
                                Verify your NGO organisation account status and role permissions.
                              </p>
                            )}
                            {submitError.isUnavailableNotFound && (
                              <p className="text-red-800">
                                This donation may have expired, been cancelled, or become fully
                                reserved.
                              </p>
                            )}
                          </div>
                        </div>
                        {submitError.isUnavailableNotFound && onRefreshList && (
                          <Button
                            variant="secondary"
                            size="sm"
                            onClick={() => {
                              onClose();
                              onRefreshList();
                            }}
                          >
                            <RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />
                            <span>Refresh Discovery List</span>
                          </Button>
                        )}
                      </div>
                    )}

                    {isConfirming ? (
                      <div
                        role="alertdialog"
                        className="space-y-3 rounded-xl border border-amber-200 bg-amber-50 p-4 text-sm text-amber-950"
                      >
                        <p className="font-semibold">Confirm Donation Request Submission</p>
                        <ul className="space-y-1 text-xs">
                          <li>
                            <strong>Donation:</strong> {donation.title}
                          </li>
                          <li>
                            <strong>Provider:</strong>{' '}
                            {donation.providerOrganisationName || 'Verified Provider'}
                          </li>
                          <li>
                            <strong>Requested Quantity:</strong> {requestedQuantity.trim()}{' '}
                            {getQuantityUnitLabel(donation.quantityUnit)}
                          </li>
                          {message.trim() && (
                            <li>
                              <strong>Message:</strong> {message.trim()}
                            </li>
                          )}
                        </ul>
                        <p className="text-xs leading-relaxed">
                          Your request starts in <strong>PENDING</strong> status. Pending requests{' '}
                          <strong>do not reserve food</strong>; the provider must approve your
                          request and available quantity is verified at approval time.
                        </p>
                        <div className="flex flex-wrap gap-2">
                          <Button
                            variant="primary"
                            size="sm"
                            onClick={handleConfirmSubmission}
                            disabled={isSubmitting}
                          >
                            {isSubmitting ? (
                              <LoadingIndicator
                                size="sm"
                                label="Submitting..."
                                className="text-white"
                              />
                            ) : (
                              'Confirm & Submit'
                            )}
                          </Button>
                          <Button
                            variant="outline"
                            size="sm"
                            onClick={() => {
                              setIsConfirming(false);
                              setSubmitError(null);
                            }}
                            disabled={isSubmitting}
                          >
                            Back
                          </Button>
                        </div>
                      </div>
                    ) : (
                      <form onSubmit={handleRequestSubmitStep} className="space-y-4">
                        <div className="grid gap-4 sm:grid-cols-2">
                          <Input
                            label="Requested Quantity"
                            name="requestedQuantity"
                            type="number"
                            min="0.01"
                            step="0.01"
                            max={maxRequestQuantity}
                            required
                            placeholder="e.g. 5.00"
                            value={requestedQuantity}
                            onChange={(e) => {
                              setRequestedQuantity(e.target.value);
                              if (fieldErrors.requestedQuantity) {
                                setFieldErrors((prev) => ({
                                  ...prev,
                                  requestedQuantity: undefined,
                                }));
                              }
                            }}
                            error={fieldErrors.requestedQuantity}
                            helperText={`Max against ${maxQuantityLabel}: ${maxRequestQuantity} ${getQuantityUnitLabel(donation.quantityUnit)}`}
                            disabled={isSubmitting}
                          />

                          <Input
                            label="Quantity Unit (Locked to Donation)"
                            name="quantityUnit"
                            value={`${donation.quantityUnit} (${getQuantityUnitLabel(donation.quantityUnit)})`}
                            readOnly
                            disabled
                            error={fieldErrors.quantityUnit}
                            helperText="Requests must use the donation's unit"
                          />
                        </div>

                        <Textarea
                          label="Collection Note / Message (Optional)"
                          name="message"
                          rows={3}
                          maxLength={MAX_NGO_REQUEST_MESSAGE_LENGTH}
                          placeholder="Share pickup readiness or vehicle details (max 500 characters)"
                          value={message}
                          onChange={(e) => {
                            setMessage(e.target.value);
                            if (fieldErrors.message) {
                              setFieldErrors((prev) => ({ ...prev, message: undefined }));
                            }
                          }}
                          error={fieldErrors.message}
                          helperText={`${message.trim().length}/${MAX_NGO_REQUEST_MESSAGE_LENGTH} characters (blank omitted)`}
                          disabled={isSubmitting}
                        />

                        <div className="flex justify-end">
                          <Button type="submit" variant="primary" size="sm" disabled={isSubmitting}>
                            <Send className="h-3.5 w-3.5" aria-hidden="true" />
                            <span>Submit Request</span>
                          </Button>
                        </div>
                      </form>
                    )}
                  </div>
                )}
              </section>

              <div className="flex justify-end border-t border-surface-border pt-4">
                <Button variant="outline" size="sm" onClick={onClose} disabled={isSubmitting}>
                  Close
                </Button>
              </div>
            </div>
          ) : null}
        </div>
    </Modal>
  );
}
