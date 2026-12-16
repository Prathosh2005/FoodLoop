import {
  AlertCircle,
  BarChart3,
  HeartHandshake,
  Info,
  PackageCheck,
  RefreshCw,
  Scale,
  ShieldAlert,
} from 'lucide-react';
import { Button, Card, LoadingIndicator } from '../ui';
import { ORGANISATION_TYPES, ORGANISATION_VERIFICATION_STATUSES } from '../../constants/apiConfig';
import { ANALYTICS_QUANTITY_SEMANTICS_NOTE, getAnalyticsCopy } from '../../utils/analyticsUtils';
import { formatAnalyticsQuantityDisplay, getQuantityUnitLabel } from '../../utils/donationUtils';

export function AnalyticsSummaryCards({
  verificationStatus,
  organisationType = ORGANISATION_TYPES.PROVIDER,
  overview,
  isLoading,
  error,
  onRetry,
}) {
  const copy = getAnalyticsCopy(organisationType);

  if (verificationStatus !== ORGANISATION_VERIFICATION_STATUSES.VERIFIED) {
    return (
      <Card className="border-amber-200 bg-amber-50/60" padding="md">
        <div className="flex items-start gap-3">
          <ShieldAlert className="mt-0.5 h-5 w-5 shrink-0 text-amber-700" aria-hidden="true" />
          <div className="space-y-1">
            <h2 className="text-sm font-semibold text-amber-950">
              Impact Analytics Available After Verification
            </h2>
            <p className="text-xs leading-relaxed text-amber-900">
              {copy.unverifiedDescription} (Current status:{' '}
              <strong>{verificationStatus || 'UNKNOWN'}</strong>.)
            </p>
          </div>
        </div>
      </Card>
    );
  }

  if (isLoading) {
    return (
      <Card padding="md">
        <div className="flex items-center justify-center py-6">
          <LoadingIndicator label="Loading impact analytics..." />
        </div>
      </Card>
    );
  }

  if (error) {
    return (
      <Card className="border-red-200 bg-red-50/70" padding="md">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-start gap-2.5 text-sm text-red-900">
            <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-red-700" aria-hidden="true" />
            <div>
              <p className="font-semibold">Unable to load impact analytics</p>
              <p className="text-xs text-red-800">{error}</p>
            </div>
          </div>
          {onRetry && (
            <Button variant="secondary" size="sm" onClick={onRetry}>
              <RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />
              <span>Retry</span>
            </Button>
          )}
        </div>
      </Card>
    );
  }

  const quantityDisplay = formatAnalyticsQuantityDisplay(overview);

  return (
    <section aria-label="Impact analytics summary" className="space-y-3">
      <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
        <Card padding="md">
          <div className="flex items-center justify-between">
            <p className="text-xs font-semibold uppercase tracking-wider text-slate-500">
              Verified Collections
            </p>
            <span className="flex h-8 w-8 items-center justify-center rounded-lg bg-brand-50 text-brand-700">
              <BarChart3 className="h-4 w-4" aria-hidden="true" />
            </span>
          </div>
          <p className="mt-3 text-3xl font-bold text-slate-900">
            {overview?.totalVerifiedCollections ?? 0}
          </p>
          <p className="mt-1 text-xs text-slate-500">QR-verified completed pickups</p>
        </Card>

        <Card padding="md">
          <div className="flex items-center justify-between">
            <p className="text-xs font-semibold uppercase tracking-wider text-slate-500">
              Recorded Collected Quantity
            </p>
            <span className="flex h-8 w-8 items-center justify-center rounded-lg bg-brand-50 text-brand-700">
              <Scale className="h-4 w-4" aria-hidden="true" />
            </span>
          </div>

          {quantityDisplay.isMultiUnit ? (
            <ul className="mt-3 space-y-1.5" aria-label="Collected quantities separated by unit">
              {quantityDisplay.unitRows.map((row) => (
                <li
                  key={row.quantityUnit}
                  className="flex items-baseline justify-between text-sm text-slate-900"
                >
                  <span className="font-bold">
                    {row.recordedCollectedQuantity} {getQuantityUnitLabel(row.quantityUnit)}
                  </span>
                  <span className="text-xs text-slate-500">
                    ({row.verifiedCollectionCount} collections)
                  </span>
                </li>
              ))}
            </ul>
          ) : (
            <p className="mt-3 text-3xl font-bold text-slate-900">{quantityDisplay.scalarText}</p>
          )}

          <p className="mt-1 text-xs text-slate-500">
            {quantityDisplay.isMultiUnit
              ? 'Shown separately per unit (not summed across units)'
              : 'Sum of approved request quantities'}
          </p>
        </Card>

        <Card padding="md">
          <div className="flex items-center justify-between">
            <p className="text-xs font-semibold uppercase tracking-wider text-slate-500">
              {copy.partnerTitle}
            </p>
            <span className="flex h-8 w-8 items-center justify-center rounded-lg bg-brand-50 text-brand-700">
              <HeartHandshake className="h-4 w-4" aria-hidden="true" />
            </span>
          </div>
          <p className="mt-3 text-3xl font-bold text-slate-900">
            {overview?.distinctPartnerOrganisations ?? 0}
          </p>
          <p className="mt-1 text-xs text-slate-500">{copy.partnerSubtitle}</p>
        </Card>

        <Card padding="md">
          <div className="flex items-center justify-between">
            <p className="text-xs font-semibold uppercase tracking-wider text-slate-500">
              {copy.donationsTitle}
            </p>
            <span className="flex h-8 w-8 items-center justify-center rounded-lg bg-brand-50 text-brand-700">
              <PackageCheck className="h-4 w-4" aria-hidden="true" />
            </span>
          </div>
          <p className="mt-3 text-3xl font-bold text-slate-900">
            {overview?.distinctDonationsContributed ?? 0}
          </p>
          <p className="mt-1 text-xs text-slate-500">{copy.donationsSubtitle}</p>
        </Card>
      </div>

      <p className="flex items-center gap-1.5 text-xs text-slate-500">
        <Info className="h-3.5 w-3.5 shrink-0 text-brand-700" aria-hidden="true" />
        <span>{ANALYTICS_QUANTITY_SEMANTICS_NOTE}</span>
      </p>
    </section>
  );
}
