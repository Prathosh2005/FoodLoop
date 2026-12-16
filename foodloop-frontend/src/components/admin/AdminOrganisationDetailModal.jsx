import { useCallback, useEffect, useRef, useState } from 'react';
import {
  AlertCircle,
  AlertTriangle,
  Building2,
  CalendarClock,
  CheckCircle2,
  FileBadge2,
  Mail,
  MapPin,
  Phone,
  ShieldCheck,
  UserCheck,
  X,
  XCircle,
} from 'lucide-react';
import { MAX_ADMIN_REVIEW_TEXT_LENGTH } from '../../constants/apiConfig';
import {
  approveAdminOrganisation,
  getAdminOrganisationById,
  rejectAdminOrganisation,
} from '../../services/adminOrganisationService';
import {
  canApproveOrganisation,
  canRejectOrganisation,
  classifyAdminOrganisationError,
  getAdminOrganisationStatusMeta,
  getAdminOrganisationTypeLabel,
  validateAdminApprovalNote,
  validateAdminRejectionReason,
} from '../../utils/adminOrganisationUtils';
import { formatDisplayDateTime } from '../../utils/donationUtils';
import { Badge, Button, LoadingIndicator, Modal, Textarea } from '../ui';

export function AdminOrganisationDetailModal({
  organisationId,
  onClose,
  onReviewed,
}) {
  const [organisation, setOrganisation] = useState(null);
  const [isLoading, setIsLoading] = useState(false);
  const [loadError, setLoadError] = useState('');

  // activeDecision: null | 'approve' | 'reject'
  const [activeDecision, setActiveDecision] = useState(null);
  const [reviewText, setReviewText] = useState('');
  const [fieldError, setFieldError] = useState('');
  const [actionError, setActionError] = useState('');
  const [actionSuccess, setActionSuccess] = useState('');
  const [isMutating, setIsMutating] = useState(false);

  const mountedRef = useRef(true);
  const detailSeqRef = useRef(0);
  const isMutatingRef = useRef(false);

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
      detailSeqRef.current += 1;
    };
  }, []);

  const resetDecisionPanel = useCallback(() => {
    setActiveDecision(null);
    setReviewText('');
    setFieldError('');
    setActionError('');
  }, []);

  const loadDetail = useCallback(async (targetId, options = {}) => {
    if (!targetId) {
      return;
    }

    const seq = ++detailSeqRef.current;
    if (!options.silent) {
      setIsLoading(true);
    }
    setLoadError('');

    try {
      const data = await getAdminOrganisationById(targetId);
      if (!mountedRef.current || detailSeqRef.current !== seq) {
        return;
      }
      setOrganisation(data);
    } catch (err) {
      if (!mountedRef.current || detailSeqRef.current !== seq) {
        return;
      }
      const normalized = classifyAdminOrganisationError(err);
      setLoadError(normalized.message);
    } finally {
      if (mountedRef.current && detailSeqRef.current === seq) {
        setIsLoading(false);
      }
    }
  }, []);

  useEffect(() => {
    if (!organisationId) {
      detailSeqRef.current += 1;
      isMutatingRef.current = false;
      setOrganisation(null);
      setIsLoading(false);
      setLoadError('');
      setActionSuccess('');
      setIsMutating(false);
      resetDecisionPanel();
      return;
    }

    setActionSuccess('');
    resetDecisionPanel();
    loadDetail(organisationId);
  }, [organisationId, loadDetail, resetDecisionPanel]);

  if (!organisationId) {
    return null;
  }

  const openDecisionPanel = (mode) => {
    if (isMutatingRef.current || !organisation) {
      return;
    }
    setActiveDecision(mode);
    setReviewText('');
    setFieldError('');
    setActionError('');
    setActionSuccess('');
  };

  const handleSubmitDecision = async (event) => {
    event.preventDefault();
    if (!organisation || !activeDecision || isMutatingRef.current) {
      return;
    }

    if (activeDecision === 'approve') {
      const check = validateAdminApprovalNote(reviewText);
      if (!check.valid) {
        setFieldError(check.error);
        return;
      }

      isMutatingRef.current = true;
      setIsMutating(true);
      setActionError('');
      try {
        const updated = await approveAdminOrganisation(organisation.id, {
          reviewNote: check.normalizedReviewNote,
        });
        if (!mountedRef.current) {
          return;
        }
        setOrganisation(updated);
        resetDecisionPanel();
        setActionSuccess(
          `${updated.name} has been approved and verified for FoodLoop operations.`,
        );
        onReviewed?.(updated);
      } catch (err) {
        if (!mountedRef.current) {
          return;
        }
        const normalized = classifyAdminOrganisationError(err);
        if (normalized.fieldErrors?.reviewNote) {
          setFieldError(normalized.fieldErrors.reviewNote);
        }
        setActionError(normalized.message);
        if (normalized.status === 409) {
          loadDetail(organisation.id, { silent: true });
          onReviewed?.(null);
        }
      } finally {
        if (mountedRef.current) {
          isMutatingRef.current = false;
          setIsMutating(false);
        }
      }
      return;
    }

    const check = validateAdminRejectionReason(reviewText);
    if (!check.valid) {
      setFieldError(check.error);
      return;
    }

    isMutatingRef.current = true;
    setIsMutating(true);
    setActionError('');
    try {
      const updated = await rejectAdminOrganisation(organisation.id, {
        reason: check.normalizedReason,
      });
      if (!mountedRef.current) {
        return;
      }
      setOrganisation(updated);
      resetDecisionPanel();
      setActionSuccess(
        `${updated.name} verification has been rejected and the reason recorded.`,
      );
      onReviewed?.(updated);
    } catch (err) {
      if (!mountedRef.current) {
        return;
      }
      const normalized = classifyAdminOrganisationError(err);
      if (normalized.fieldErrors?.reason) {
        setFieldError(normalized.fieldErrors.reason);
      }
      setActionError(normalized.message);
      if (normalized.status === 409) {
        loadDetail(organisation.id, { silent: true });
        onReviewed?.(null);
      }
    } finally {
      if (mountedRef.current) {
        isMutatingRef.current = false;
        setIsMutating(false);
      }
    }
  };

  const statusMeta = getAdminOrganisationStatusMeta(organisation?.verificationStatus);
  const typeLabel = getAdminOrganisationTypeLabel(organisation?.type);
  const allowApprove = canApproveOrganisation(organisation);
  const allowReject = canRejectOrganisation(organisation);
  const remainingChars = Math.max(
    0,
    MAX_ADMIN_REVIEW_TEXT_LENGTH - reviewText.length,
  );

  const hasReviewMetadata = Boolean(
    organisation &&
      (organisation.reviewedAt ||
        organisation.verifiedAt ||
        organisation.reviewReason ||
        organisation.reviewedByUserId ||
        organisation.reviewedByName ||
        organisation.reviewedByEmail),
  );

  return (
    <Modal
      isOpen={Boolean(organisationId)}
      onClose={onClose}
      closeDisabled={isMutating}
      labelledBy="admin-org-detail-title"
      maxWidthClass="max-w-2xl"
      backdropClassName="bg-slate-900/60"
      padding="lg"
    >
        <div className="flex items-start justify-between gap-4 border-b border-surface-border pb-4">
          <div className="min-w-0 space-y-1">
            <div className="flex flex-wrap items-center gap-2">
              {organisation && (
                <>
                  <Badge variant={statusMeta.variant}>{statusMeta.label}</Badge>
                  <Badge variant="neutral">{typeLabel}</Badge>
                </>
              )}
              <span className="font-mono text-xs text-slate-500">
                ID: {organisationId}
              </span>
            </div>
            <h2
              id="admin-org-detail-title"
              className="truncate text-xl font-bold text-slate-900"
            >
              {organisation?.name || 'Organisation Review Details'}
            </h2>
          </div>

          <Button
            variant="ghost"
            size="sm"
            onClick={onClose}
            aria-label="Close organisation details"
            disabled={isMutating}
          >
            <X className="h-4 w-4" aria-hidden="true" />
          </Button>
        </div>

        <div className="mt-4">
          {isLoading ? (
            <div className="py-10">
              <LoadingIndicator label="Loading organisation details..." />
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
                  onClick={() => loadDetail(organisationId)}
                >
                  Retry
                </Button>
                <Button variant="outline" size="sm" onClick={onClose}>
                  Close
                </Button>
              </div>
            </div>
          ) : organisation ? (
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

              <div className="rounded-xl border border-surface-border bg-surface-warm px-4 py-2.5 text-xs text-slate-700">
                {statusMeta.description}
              </div>

              {/* Organisation Identity & Contact */}
              <div className="grid gap-4 rounded-xl border border-surface-border bg-surface-warm/70 p-4 sm:grid-cols-2">
                <div>
                  <p className="text-xs font-semibold uppercase tracking-wide text-slate-500">
                    Organisation Type
                  </p>
                  <p className="mt-1 inline-flex items-center gap-1.5 text-sm font-semibold text-slate-900">
                    <Building2
                      className="h-4 w-4 text-slate-500"
                      aria-hidden="true"
                    />
                    <span>{typeLabel}</span>
                  </p>
                </div>

                <div>
                  <p className="text-xs font-semibold uppercase tracking-wide text-slate-500">
                    Registration Number
                  </p>
                  <p className="mt-1 inline-flex items-center gap-1.5 font-mono text-sm font-semibold text-slate-900">
                    <FileBadge2
                      className="h-4 w-4 text-slate-500"
                      aria-hidden="true"
                    />
                    <span>{organisation.registrationNumber || '—'}</span>
                  </p>
                </div>

                <div>
                  <p className="text-xs font-semibold uppercase tracking-wide text-slate-500">
                    Official Email
                  </p>
                  <p className="mt-1 inline-flex items-center gap-1.5 break-all text-sm text-slate-900">
                    <Mail
                      className="h-4 w-4 shrink-0 text-slate-500"
                      aria-hidden="true"
                    />
                    <span>{organisation.email || '—'}</span>
                  </p>
                </div>

                <div>
                  <p className="text-xs font-semibold uppercase tracking-wide text-slate-500">
                    Phone Number
                  </p>
                  <p className="mt-1 inline-flex items-center gap-1.5 text-sm text-slate-900">
                    <Phone
                      className="h-4 w-4 text-slate-500"
                      aria-hidden="true"
                    />
                    <span>{organisation.phoneNumber || 'Not provided'}</span>
                  </p>
                </div>

                <div className="sm:col-span-2">
                  <p className="text-xs font-semibold uppercase tracking-wide text-slate-500">
                    Registered Address
                  </p>
                  <p className="mt-1 inline-flex items-start gap-1.5 text-sm text-slate-900">
                    <MapPin
                      className="mt-0.5 h-4 w-4 shrink-0 text-slate-500"
                      aria-hidden="true"
                    />
                    <span>{organisation.address || 'Not provided'}</span>
                  </p>
                </div>
              </div>

              {organisation.description && (
                <div className="rounded-xl border border-surface-border p-4">
                  <p className="text-xs font-semibold uppercase tracking-wide text-slate-500">
                    Organisation Description
                  </p>
                  <p className="mt-1 whitespace-pre-line text-sm text-slate-800">
                    {organisation.description}
                  </p>
                </div>
              )}

              {/* Registration & Review Audit */}
              <div className="grid gap-3 rounded-xl border border-surface-border p-4 text-xs text-slate-600 sm:grid-cols-2">
                <div className="flex items-center gap-1.5">
                  <CalendarClock
                    className="h-3.5 w-3.5 text-slate-500"
                    aria-hidden="true"
                  />
                  <span>
                    <strong className="text-slate-800">Registered:</strong>{' '}
                    {formatDisplayDateTime(organisation.createdAt)}
                  </span>
                </div>
                <div className="flex items-center gap-1.5">
                  <CalendarClock
                    className="h-3.5 w-3.5 text-slate-500"
                    aria-hidden="true"
                  />
                  <span>
                    <strong className="text-slate-800">Last Updated:</strong>{' '}
                    {formatDisplayDateTime(organisation.updatedAt)}
                  </span>
                </div>
                {organisation.verifiedAt && (
                  <div className="flex items-center gap-1.5">
                    <ShieldCheck
                      className="h-3.5 w-3.5 text-emerald-700"
                      aria-hidden="true"
                    />
                    <span>
                      <strong className="text-slate-800">Verified At:</strong>{' '}
                      {formatDisplayDateTime(organisation.verifiedAt)}
                    </span>
                  </div>
                )}
                {organisation.reviewedAt && (
                  <div className="flex items-center gap-1.5">
                    <UserCheck
                      className="h-3.5 w-3.5 text-slate-500"
                      aria-hidden="true"
                    />
                    <span>
                      <strong className="text-slate-800">Reviewed At:</strong>{' '}
                      {formatDisplayDateTime(organisation.reviewedAt)}
                    </span>
                  </div>
                )}
              </div>

              {hasReviewMetadata && (
                <div className="space-y-2 rounded-xl border border-surface-border bg-surface-sand/60 p-4 text-xs">
                  <p className="font-semibold uppercase tracking-wide text-slate-700">
                    Administrative Review Record
                  </p>
                  <div className="grid gap-2 sm:grid-cols-2">
                    <div>
                      <span className="font-semibold text-slate-700">
                        Reviewer:
                      </span>{' '}
                      <span className="text-slate-900">
                        {organisation.reviewedByName || '—'}
                      </span>
                    </div>
                    <div>
                      <span className="font-semibold text-slate-700">
                        Reviewer Email:
                      </span>{' '}
                      <span className="text-slate-900">
                        {organisation.reviewedByEmail || '—'}
                      </span>
                    </div>
                    {organisation.reviewedByUserId && (
                      <div className="sm:col-span-2">
                        <span className="font-semibold text-slate-700">
                          Reviewer User ID:
                        </span>{' '}
                        <span className="font-mono text-slate-800">
                          {organisation.reviewedByUserId}
                        </span>
                      </div>
                    )}
                    {organisation.reviewReason && (
                      <div className="sm:col-span-2">
                        <span className="font-semibold text-slate-700">
                          {organisation.verificationStatus === 'REJECTED'
                            ? 'Rejection Reason:'
                            : 'Review Note:'}
                        </span>
                        <p className="mt-1 whitespace-pre-line rounded-lg border border-surface-border bg-white p-2.5 text-slate-900">
                          {organisation.reviewReason}
                        </p>
                      </div>
                    )}
                  </div>
                </div>
              )}

              {/* Approve Confirmation Form */}
              {activeDecision === 'approve' && (
                <form
                  onSubmit={handleSubmitDecision}
                  className="space-y-3 rounded-xl border border-emerald-200 bg-emerald-50 p-4"
                  noValidate
                >
                  <div className="flex items-start gap-2 text-xs text-emerald-900">
                    <ShieldCheck
                      className="mt-0.5 h-4 w-4 shrink-0 text-emerald-700"
                      aria-hidden="true"
                    />
                    <div>
                      <p className="text-sm font-semibold">
                        Approve {organisation.name}?
                      </p>
                      <p className="mt-0.5">
                        Approving sets verification status to{' '}
                        <strong>VERIFIED</strong> and enables this organisation&apos;s
                        verified operational workflows (donations, requests,
                        pickups, QR verification, and impact analytics).
                      </p>
                    </div>
                  </div>

                  <Textarea
                    id="admin-approve-note-input"
                    name="reviewNote"
                    label="Optional Review Note"
                    rows={3}
                    maxLength={MAX_ADMIN_REVIEW_TEXT_LENGTH}
                    value={reviewText}
                    onChange={(e) => {
                      setReviewText(e.target.value);
                      if (fieldError) {
                        setFieldError('');
                      }
                    }}
                    placeholder="Optional note confirming verification documents..."
                    error={fieldError}
                    helperText={`${remainingChars} characters remaining`}
                    disabled={isMutating}
                  />

                  <div className="flex flex-wrap justify-end gap-2">
                    <Button
                      type="button"
                      variant="outline"
                      size="sm"
                      onClick={resetDecisionPanel}
                      disabled={isMutating}
                    >
                      Cancel
                    </Button>
                    <Button
                      type="submit"
                      variant="primary"
                      size="sm"
                      disabled={isMutating}
                    >
                      <CheckCircle2 className="h-3.5 w-3.5" aria-hidden="true" />
                      <span>
                        {isMutating ? 'Approving...' : 'Confirm Approval'}
                      </span>
                    </Button>
                  </div>
                </form>
              )}

              {/* Reject Confirmation Form */}
              {activeDecision === 'reject' && (
                <form
                  onSubmit={handleSubmitDecision}
                  className="space-y-3 rounded-xl border border-red-200 bg-red-50/80 p-4"
                  noValidate
                >
                  <div className="flex items-start gap-2 text-xs text-red-900">
                    <AlertTriangle
                      className="mt-0.5 h-4 w-4 shrink-0 text-red-700"
                      aria-hidden="true"
                    />
                    <div>
                      <p className="text-sm font-semibold">
                        Reject {organisation.name}?
                      </p>
                      <p className="mt-0.5">
                        Rejecting permanently sets verification status to{' '}
                        <strong>REJECTED</strong> and prevents this organisation
                        from participating in verified food rescue workflows. The
                        rejection reason will be visible to the organisation.
                      </p>
                    </div>
                  </div>

                  <Textarea
                    id="admin-reject-reason-input"
                    name="reason"
                    label="Rejection Reason *"
                    rows={3}
                    maxLength={MAX_ADMIN_REVIEW_TEXT_LENGTH}
                    value={reviewText}
                    onChange={(e) => {
                      setReviewText(e.target.value);
                      if (fieldError) {
                        setFieldError('');
                      }
                    }}
                    placeholder="Explain clearly why verification was rejected..."
                    error={fieldError}
                    helperText={`${remainingChars} characters remaining`}
                    disabled={isMutating}
                  />

                  <div className="flex flex-wrap justify-end gap-2">
                    <Button
                      type="button"
                      variant="outline"
                      size="sm"
                      onClick={resetDecisionPanel}
                      disabled={isMutating}
                    >
                      Cancel
                    </Button>
                    <Button
                      type="submit"
                      variant="danger"
                      size="sm"
                      disabled={isMutating}
                    >
                      <XCircle className="h-3.5 w-3.5" aria-hidden="true" />
                      <span>
                        {isMutating ? 'Rejecting...' : 'Confirm Rejection'}
                      </span>
                    </Button>
                  </div>
                </form>
              )}

              {/* Footer Actions */}
              <div className="flex flex-wrap items-center justify-end gap-2 border-t border-surface-border pt-4">
                {!activeDecision && allowApprove && (
                  <Button
                    variant="primary"
                    size="sm"
                    onClick={() => openDecisionPanel('approve')}
                    disabled={isMutating}
                  >
                    <CheckCircle2 className="h-3.5 w-3.5" aria-hidden="true" />
                    <span>Approve Organisation</span>
                  </Button>
                )}

                {!activeDecision && allowReject && (
                  <Button
                    variant="danger"
                    size="sm"
                    onClick={() => openDecisionPanel('reject')}
                    disabled={isMutating}
                  >
                    <XCircle className="h-3.5 w-3.5" aria-hidden="true" />
                    <span>Reject Organisation</span>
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
  );
}
