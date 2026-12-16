import { useCallback, useEffect, useRef, useState } from 'react';
import {
  AlertCircle,
  Building2,
  CalendarClock,
  ChevronLeft,
  ChevronRight,
  Eye,
  MapPin,
  QrCode,
  RefreshCw,
  ShieldAlert,
  Truck,
} from 'lucide-react';
import {
  ORGANISATION_VERIFICATION_STATUSES,
  PICKUP_STATUSES,
} from '../../constants/apiConfig';
import { getMyProviderPickups } from '../../services/providerPickupService';
import { formatDisplayDateTime, getQuantityUnitLabel } from '../../utils/donationUtils';
import { PICKUP_STATUS_FILTER_OPTIONS } from '../../utils/ngoPickupUtils';
import { getPaginationMeta, resolveRecoveryPage } from '../../utils/paginationUtils';
import {
  classifyProviderPickupError,
  getProviderPickupStatusMeta,
  shouldFetchProviderPickups,
} from '../../utils/providerPickupUtils';
import { Badge, Button, Card, LoadingIndicator, Select } from '../ui';
import { ProviderPickupDetailModal } from './ProviderPickupDetailModal';

const PAGE_SIZE = 20;

export function ProviderPickupsSection({ verificationStatus, onPickupMutated }) {
  const [statusFilter, setStatusFilter] = useState('');
  const [page, setPage] = useState(0);

  const [pickupsPage, setPickupsPage] = useState(null);
  const [isLoading, setIsLoading] = useState(false);
  const [error, setError] = useState('');

  const [selectedPickupId, setSelectedPickupId] = useState(null);

  const mountedRef = useRef(true);
  const requestSeqRef = useRef(0);

  const canFetch = shouldFetchProviderPickups(verificationStatus);

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
      requestSeqRef.current += 1;
    };
  }, []);

  const loadPickups = useCallback(async () => {
    if (!canFetch) {
      requestSeqRef.current += 1;
      setPickupsPage(null);
      setIsLoading(false);
      setError('');
      return;
    }

    const seq = ++requestSeqRef.current;
    setIsLoading(true);
    setError('');

    try {
      const data = await getMyProviderPickups({
        status: statusFilter || undefined,
        page,
        size: PAGE_SIZE,
      });

      if (!mountedRef.current || requestSeqRef.current !== seq) {
        return;
      }
      const recoveryPage = resolveRecoveryPage(data, page);
      if (recoveryPage !== null) {
        setPage(recoveryPage);
        return;
      }
      setPickupsPage(data);
    } catch (err) {
      if (!mountedRef.current || requestSeqRef.current !== seq) {
        return;
      }
      const normalized = classifyProviderPickupError(err);
      setError(normalized.message);
    } finally {
      if (mountedRef.current && requestSeqRef.current === seq) {
        setIsLoading(false);
      }
    }
  }, [canFetch, statusFilter, page]);

  useEffect(() => {
    loadPickups();
  }, [loadPickups]);

  const handleStatusChange = (event) => {
    setStatusFilter(event.target.value);
    setPage(0);
  };

  const handleDetailMutated = (updated) => {
    loadPickups();
    onPickupMutated?.(updated);
  };

  const pickups = pickupsPage?.content || [];
  const {
    currentPage,
    totalPages,
    totalElements,
    hasPrevious,
    hasNext,
    shouldShowPagination,
    displayTotalPages,
  } = getPaginationMeta(pickupsPage, page);

  if (!canFetch) {
    return (
      <Card padding="lg" className="border-amber-200 bg-amber-50/70">
        <div className="flex items-start gap-3">
          <ShieldAlert
            className="mt-0.5 h-5 w-5 shrink-0 text-amber-700"
            aria-hidden="true"
          />
          <div className="space-y-1">
            <h2 className="text-base font-semibold text-amber-950">
              Verification required to manage incoming pickups
            </h2>
            <p className="text-sm text-amber-900">
              Your provider organisation status is currently{' '}
              <span className="font-semibold">
                {verificationStatus || ORGANISATION_VERIFICATION_STATUSES.PENDING}
              </span>
              . Only <span className="font-semibold">VERIFIED</span> provider
              organisations can view incoming pickups, confirm schedules, or
              generate on-site collection verification QR codes.
            </p>
          </div>
        </div>
      </Card>
    );
  }

  return (
    <section aria-labelledby="provider-pickups-heading" className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2
            id="provider-pickups-heading"
            className="text-lg font-semibold text-slate-900"
          >
            Incoming Pickups
          </h2>
          <p className="text-sm text-slate-600">
            Confirm NGO pickup schedules and generate single-use QR codes once an
            NGO arrives and starts collection.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-3">
          <div className="w-48">
            <Select
              id="provider-pickup-status-filter"
              name="status"
              aria-label="Filter pickups by status"
              value={statusFilter}
              options={PICKUP_STATUS_FILTER_OPTIONS}
              onChange={handleStatusChange}
              disabled={isLoading}
            />
          </div>

          <Button
            variant="outline"
            size="sm"
            onClick={loadPickups}
            disabled={isLoading}
          >
            <RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />
            <span>Refresh</span>
          </Button>
        </div>
      </div>

      {error && (
        <Card padding="md" className="border-red-200 bg-red-50">
          <div className="flex flex-wrap items-center justify-between gap-3 text-sm text-red-700">
            <div className="flex items-start gap-2">
              <AlertCircle
                className="mt-0.5 h-4 w-4 shrink-0"
                aria-hidden="true"
              />
              <span>{error}</span>
            </div>
            <Button variant="outline" size="sm" onClick={loadPickups}>
              Retry
            </Button>
          </div>
        </Card>
      )}

      {isLoading ? (
        <Card padding="lg">
          <LoadingIndicator label="Loading incoming pickups..." />
        </Card>
      ) : pickups.length === 0 ? (
        <Card padding="lg" className="text-center">
          <div className="mx-auto flex max-w-md flex-col items-center space-y-2 py-4">
            <Truck className="h-8 w-8 text-slate-400" aria-hidden="true" />
            <p className="text-sm font-semibold text-slate-900">
              {statusFilter
                ? `No ${statusFilter.toLowerCase().replace('_', ' ')} pickups found`
                : 'No incoming pickups scheduled yet'}
            </p>
            <p className="text-xs text-slate-600">
              {statusFilter
                ? 'Try clearing or changing the status filter to inspect other pickups.'
                : 'When an NGO schedules a pickup for an approved donation request, it will appear here for confirmation.'}
            </p>
          </div>
        </Card>
      ) : null}

      {!isLoading && pickups.length > 0 && (
        <div className="space-y-3">
          {pickups.map((pickup) => {
            const statusMeta = getProviderPickupStatusMeta(pickup.status);
            const isAwaitingConfirm =
              pickup.status === PICKUP_STATUSES.SCHEDULED;
            const isReadyForQr = pickup.status === PICKUP_STATUSES.IN_PROGRESS;

            return (
              <Card
                key={pickup.id}
                padding="md"
                className="transition hover:border-brand-300"
              >
                <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
                  <div className="min-w-0 space-y-1.5">
                    <div className="flex flex-wrap items-center gap-2">
                      <Badge variant={statusMeta.variant}>
                        {statusMeta.label}
                      </Badge>
                      {isAwaitingConfirm && (
                        <Badge variant="warning">Awaiting Confirmation</Badge>
                      )}
                      {isReadyForQr && (
                        <Badge variant="success">
                          <QrCode className="mr-1 h-3 w-3" aria-hidden="true" />
                          Ready for QR Verification
                        </Badge>
                      )}
                      <span className="text-xs font-medium text-slate-500">
                        {pickup.requestedQuantity ?? '—'}{' '}
                        {getQuantityUnitLabel(pickup.quantityUnit)}
                      </span>
                    </div>

                    <h3 className="truncate text-base font-semibold text-slate-900">
                      {pickup.donationTitle || 'Surplus Food Pickup'}
                    </h3>

                    <div className="flex flex-wrap items-center gap-x-4 gap-y-1 text-xs text-slate-600">
                      <span className="inline-flex items-center gap-1">
                        <Building2
                          className="h-3.5 w-3.5 text-slate-500"
                          aria-hidden="true"
                        />
                        {pickup.ngoOrganisationName || 'NGO Organisation'}
                      </span>
                      <span className="inline-flex items-center gap-1">
                        <CalendarClock
                          className="h-3.5 w-3.5 text-slate-500"
                          aria-hidden="true"
                        />
                        {formatDisplayDateTime(pickup.scheduledPickupAt)}
                      </span>
                      <span className="inline-flex items-center gap-1">
                        <MapPin
                          className="h-3.5 w-3.5 text-slate-500"
                          aria-hidden="true"
                        />
                        {pickup.collectionAddress}
                      </span>
                    </div>
                  </div>

                  <div className="flex shrink-0 items-center gap-2">
                    <Button
                      variant="outline"
                      size="sm"
                      onClick={() => setSelectedPickupId(pickup.id)}
                    >
                      <Eye className="h-3.5 w-3.5" aria-hidden="true" />
                      <span>
                        {isAwaitingConfirm
                          ? 'Review & Confirm'
                          : isReadyForQr
                            ? 'Open QR / Details'
                            : 'View Details'}
                      </span>
                    </Button>
                  </div>
                </div>
              </Card>
            );
          })}
        </div>
      )}

      {!isLoading && shouldShowPagination && (
        <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-surface-border bg-white px-4 py-3 text-xs text-slate-600">
          <p>
            Showing page {currentPage + 1} of {displayTotalPages} ({totalElements}{' '}
            pickups)
          </p>
          <div className="flex items-center gap-2">
            <Button
              variant="outline"
              size="sm"
              onClick={() => setPage(Math.max(0, currentPage - 1))}
              disabled={!hasPrevious || isLoading}
            >
              <ChevronLeft className="h-3.5 w-3.5" aria-hidden="true" />
              <span>Previous</span>
            </Button>
            <Button
              variant="outline"
              size="sm"
              onClick={() => setPage(currentPage + 1)}
              disabled={!hasNext || isLoading}
            >
              <span>Next</span>
              <ChevronRight className="h-3.5 w-3.5" aria-hidden="true" />
            </Button>
          </div>
        </div>
      )}

      <ProviderPickupDetailModal
        pickupId={selectedPickupId}
        verificationStatus={verificationStatus}
        onClose={() => setSelectedPickupId(null)}
        onPickupMutated={handleDetailMutated}
      />
    </section>
  );
}
