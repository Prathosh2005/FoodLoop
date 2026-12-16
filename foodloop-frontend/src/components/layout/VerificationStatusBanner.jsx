import { useEffect, useRef, useState } from 'react';
import {
  AlertCircle,
  AlertTriangle,
  CheckCircle2,
  Clock3,
  RefreshCw,
  ShieldX,
  X,
} from 'lucide-react';
import { ORGANISATION_VERIFICATION_STATUSES } from '../../constants/apiConfig';
import { useAuth } from '../../hooks/useAuth';
import { Button } from '../ui';
import { getVerificationBannerState } from './verificationBannerUtils';

export function VerificationStatusBanner({
  status: propStatus,
  reviewReason: propReviewReason,
  onRefresh,
}) {
  const {
    organisationVerificationStatus,
    reviewReason: contextReviewReason,
    refreshSession,
  } = useAuth();

  const resolvedStatus = propStatus !== undefined ? propStatus : organisationVerificationStatus;
  const resolvedReason =
    propReviewReason !== undefined ? propReviewReason : contextReviewReason;
  const refreshFn = onRefresh || refreshSession;

  const [isRefreshing, setIsRefreshing] = useState(false);
  const [refreshError, setRefreshError] = useState('');
  const [verifiedNoticeVisible, setVerifiedNoticeVisible] = useState(false);

  const mountedRef = useRef(true);
  const refreshingRef = useRef(false);

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
    };
  }, []);

  useEffect(() => {
    if (resolvedStatus !== ORGANISATION_VERIFICATION_STATUSES.VERIFIED) {
      setVerifiedNoticeVisible(false);
    }
  }, [resolvedStatus]);

  const handleRefresh = async () => {
    if (!refreshFn || refreshingRef.current) {
      return;
    }

    refreshingRef.current = true;
    setIsRefreshing(true);
    setRefreshError('');

    try {
      const nextSession = await refreshFn();
      if (!mountedRef.current) {
        return;
      }
      const nextStatus = nextSession?.organisationVerificationStatus;
      if (nextStatus === ORGANISATION_VERIFICATION_STATUSES.VERIFIED) {
        setVerifiedNoticeVisible(true);
      }
    } catch (err) {
      if (!mountedRef.current) {
        return;
      }
      setRefreshError(
        err?.message || 'Unable to refresh verification status right now.',
      );
    } finally {
      refreshingRef.current = false;
      if (mountedRef.current) {
        setIsRefreshing(false);
      }
    }
  };

  const banner = getVerificationBannerState(resolvedStatus, resolvedReason);

  if (!banner) {
    if (!verifiedNoticeVisible) {
      return null;
    }
    return (
      <div
        role="status"
        className="mb-6 flex items-start justify-between gap-3 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-emerald-900"
      >
        <div className="flex items-start gap-2.5">
          <CheckCircle2
            className="mt-0.5 h-5 w-5 shrink-0 text-emerald-700"
            aria-hidden="true"
          />
          <div className="space-y-0.5">
            <p className="text-sm font-semibold">Organisation Verified</p>
            <p className="text-xs leading-relaxed text-emerald-800">
              Your organisation status is now VERIFIED. Operational food rescue
              features are unlocked.
            </p>
          </div>
        </div>
        <button
          type="button"
          onClick={() => setVerifiedNoticeVisible(false)}
          className="rounded p-0.5 text-emerald-700 opacity-75 hover:opacity-100"
          aria-label="Dismiss verification confirmation"
        >
          <X className="h-4 w-4" aria-hidden="true" />
        </button>
      </div>
    );
  }

  const isDanger = banner.tone === 'danger';
  const Icon =
    resolvedStatus === ORGANISATION_VERIFICATION_STATUSES.PENDING
      ? Clock3
      : isDanger
        ? ShieldX
        : AlertTriangle;

  return (
    <div
      role="status"
      className={
        isDanger
          ? 'mb-6 rounded-xl border border-red-200 bg-red-50 px-4 py-3.5 text-red-900'
          : 'mb-6 rounded-xl border border-amber-200 bg-amber-50 px-4 py-3.5 text-amber-950'
      }
    >
      <div className="flex flex-col gap-3 sm:flex-row sm:items-start sm:justify-between">
        <div className="flex items-start gap-3">
          <Icon
            className={
              isDanger
                ? 'mt-0.5 h-5 w-5 shrink-0 text-red-700'
                : 'mt-0.5 h-5 w-5 shrink-0 text-amber-700'
            }
            aria-hidden="true"
          />
          <div className="space-y-1.5">
            <p className="text-sm font-semibold">{banner.title}</p>
            <p className="text-xs leading-relaxed opacity-90">{banner.message}</p>
            {banner.reviewReason && (
              <div className="rounded-lg border border-red-200/80 bg-white/80 px-3 py-2 text-xs text-red-900">
                <span className="font-semibold">Administrator Reason:</span>{' '}
                <span>{banner.reviewReason}</span>
              </div>
            )}
            {refreshError && (
              <p
                role="alert"
                className="inline-flex items-center gap-1.5 text-xs font-medium text-red-700"
              >
                <AlertCircle className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
                <span>{refreshError}</span>
              </p>
            )}
          </div>
        </div>

        {refreshFn && (
          <div className="shrink-0">
            <Button
              type="button"
              variant="outline"
              size="sm"
              onClick={handleRefresh}
              disabled={isRefreshing}
            >
              <RefreshCw
                className={`h-3.5 w-3.5 ${isRefreshing ? 'animate-spin' : ''}`}
                aria-hidden="true"
              />
              <span>
                {isRefreshing ? 'Refreshing...' : 'Refresh Status'}
              </span>
            </Button>
          </div>
        )}
      </div>
    </div>
  );
}
