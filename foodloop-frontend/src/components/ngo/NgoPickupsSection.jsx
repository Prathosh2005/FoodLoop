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
import { getMyNgoPickups } from '../../services/ngoPickupService';
import { formatDisplayDateTime, getQuantityUnitLabel } from '../../utils/donationUtils';
import {
  classifyPickupError,
  getPickupStatusMeta,
  PICKUP_STATUS_FILTER_OPTIONS,
  shouldFetchNgoPickups,
} from '../../utils/ngoPickupUtils';
import { canVerifyCollection } from '../../utils/ngoVerificationUtils';
import { getPaginationMeta, resolveRecoveryPage } from '../../utils/paginationUtils';
import { COMMUNITY_REDISTRIBUTION_MEDIA } from '../../constants/foodMedia';
import { Button, Card, LoadingIndicator, Select } from '../ui';
import { NgoCollectionVerificationModal } from './NgoCollectionVerificationModal';
import { NgoPickupDetailModal } from './NgoPickupDetailModal';
import { PickupStatusBadge } from './PickupStatusBadge';

const PAGE_SIZE = 20;

export function NgoPickupsSection({
  verificationStatus,
  externalRefreshTick = 0,
  onPickupMutated,
}) {
  const isVerifiedNgo = shouldFetchNgoPickups(verificationStatus);

  const [query, setQuery] = useState({
    statusFilter: '',
    page: 0,
    refreshTick: 0,
  });
  const [pickupsPage, setPickupsPage] = useState(null);
  const [isLoading, setIsLoading] = useState(isVerifiedNgo);
  const [loadError, setLoadError] = useState('');
  const [selectedPickupId, setSelectedPickupId] = useState(null);
  const [verifyPickupTarget, setVerifyPickupTarget] = useState(null);

  const isMountedRef = useRef(true);
  const listSeqRef = useRef(0);

  useEffect(() => {
    isMountedRef.current = true;
    return () => {
      isMountedRef.current = false;
    };
  }, []);

  const fetchMyPickups = useCallback(async (statusFilter, page) => {
    const seq = ++listSeqRef.current;
    setIsLoading(true);
    setLoadError('');

    try {
      const paged = await getMyNgoPickups({
        status: statusFilter || undefined,
        page,
        size: PAGE_SIZE,
      });

      if (isMountedRef.current && seq === listSeqRef.current) {
        const recoveryPage = resolveRecoveryPage(paged, page);
        if (recoveryPage !== null) {
          setQuery((prev) => ({
            ...prev,
            page: recoveryPage,
          }));
          return;
        }
        setPickupsPage(paged);
      }
    } catch (err) {
      if (isMountedRef.current && seq === listSeqRef.current) {
        setLoadError(classifyPickupError(err).message);
      }
    } finally {
      if (isMountedRef.current && seq === listSeqRef.current) {
        setIsLoading(false);
      }
    }
  }, []);

  useEffect(() => {
    if (!isVerifiedNgo) {
      listSeqRef.current += 1;
      setPickupsPage(null);
      setIsLoading(false);
      setLoadError('');
      setSelectedPickupId(null);
      setVerifyPickupTarget(null);
      return;
    }

    fetchMyPickups(query.statusFilter, query.page);
  }, [
    isVerifiedNgo,
    query.statusFilter,
    query.page,
    query.refreshTick,
    externalRefreshTick,
    fetchMyPickups,
  ]);

  const handleStatusFilterChange = (event) => {
    const nextStatus = event.target.value;
    setQuery((prev) => ({
      ...prev,
      statusFilter: nextStatus,
      page: 0,
    }));
  };

  const handleRefresh = () => {
    if (!isVerifiedNgo || isLoading) {
      return;
    }
    setQuery((prev) => ({
      ...prev,
      refreshTick: prev.refreshTick + 1,
    }));
  };

  const handlePageChange = (nextPage) => {
    if (!isVerifiedNgo || nextPage < 0 || isLoading) {
      return;
    }
    setQuery((prev) => ({
      ...prev,
      page: nextPage,
    }));
  };

  const handleDetailMutated = (updatedPickup, action) => {
    setQuery((prev) => ({
      ...prev,
      refreshTick: prev.refreshTick + 1,
    }));
    if (onPickupMutated) {
      onPickupMutated(updatedPickup, action);
    }
  };

  if (!isVerifiedNgo) {
    return (
      <Card className="border-amber-200 bg-amber-50/70" padding="lg">
        <div className="flex items-start gap-3">
          <ShieldAlert className="mt-0.5 h-5 w-5 shrink-0 text-amber-700" aria-hidden="true" />
          <div className="space-y-1">
            <h2 className="text-base font-semibold text-amber-950">
              Pickup Management Unavailable Until Verification
            </h2>
            <p className="text-sm leading-relaxed text-amber-900">
              Your NGO organisation currently has{' '}
              <strong>{verificationStatus || 'UNKNOWN'}</strong> status. Only{' '}
              <strong>VERIFIED</strong> NGO organisations can schedule, track, or manage pickups.
            </p>
          </div>
        </div>
      </Card>
    );
  }

  const items = pickupsPage?.content || [];
  const {
    currentPage,
    totalElements,
    hasPrevious,
    hasNext,
    shouldShowPagination,
    displayTotalPages,
  } = getPaginationMeta(pickupsPage, query.page);

  return (
    <section aria-label="My NGO pickups" className="space-y-5">
      <Card padding="none" className="overflow-hidden border-brand-200/80">
        <div className="flex flex-col sm:flex-row sm:items-center">
          <img
            src={COMMUNITY_REDISTRIBUTION_MEDIA.src}
            alt={COMMUNITY_REDISTRIBUTION_MEDIA.alt}
            loading="lazy"
            decoding="async"
            className="h-28 w-full shrink-0 object-cover object-center sm:h-24 sm:w-44"
          />
          <div className="p-4 sm:px-6">
            <p className="text-xs font-semibold uppercase tracking-wider text-brand-700">
              Pickup &amp; Handover Operations
            </p>
            <p className="mt-0.5 text-sm font-semibold text-slate-900">
              Coordinate active collection schedules and verify handovers via one-time QR tokens
            </p>
          </div>
        </div>
      </Card>

      <Card padding="md" className="border-surface-border bg-white">
        <div className="flex flex-col gap-3 sm:flex-row sm:items-end sm:justify-between">
          <div className="w-full sm:max-w-xs">
            <Select
              label="Filter by Status"
              name="pickupStatusFilter"
              value={query.statusFilter}
              options={PICKUP_STATUS_FILTER_OPTIONS}
              onChange={handleStatusFilterChange}
            />
          </div>

          <div className="flex items-center justify-between gap-3 sm:justify-end">
            <span className="text-xs font-medium text-slate-600">
              {totalElements} {totalElements === 1 ? 'pickup' : 'pickups'} found
            </span>
            <Button variant="outline" size="sm" onClick={handleRefresh} disabled={isLoading}>
              <RefreshCw
                className={`h-3.5 w-3.5 ${isLoading ? 'animate-spin' : ''}`}
                aria-hidden="true"
              />
              <span>Refresh</span>
            </Button>
          </div>
        </div>
      </Card>

      {loadError && (
        <Card className="border-red-200 bg-red-50/70" padding="md">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div className="flex items-start gap-2.5 text-sm text-red-900">
              <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-red-700" aria-hidden="true" />
              <div>
                <p className="font-semibold">Unable to load your pickups</p>
                <p className="text-xs text-red-800">{loadError}</p>
              </div>
            </div>
            <Button variant="secondary" size="sm" onClick={handleRefresh}>
              <RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />
              <span>Retry</span>
            </Button>
          </div>
        </Card>
      )}

      {isLoading && !pickupsPage ? (
        <Card padding="lg">
          <div className="flex justify-center py-12">
            <LoadingIndicator size="lg" label="Loading your scheduled pickups..." />
          </div>
        </Card>
      ) : !isLoading && !loadError && items.length === 0 ? (
        <Card padding="lg" className="text-center">
          <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-xl bg-brand-50 text-brand-700">
            <Truck className="h-6 w-6" aria-hidden="true" />
          </div>
          <h3 className="mt-4 text-base font-bold text-slate-900">No pickups found</h3>
          <p className="mx-auto mt-1.5 max-w-md text-sm text-slate-600">
            {query.statusFilter
              ? `No pickups currently match "${query.statusFilter}" status.`
              : 'Schedule a pickup from any APPROVED request inside the My Requests tab.'}
          </p>
        </Card>
      ) : items.length > 0 ? (
        <>
          <div className="space-y-3" role="list" aria-label="NGO pickups list">
            {items.map((pickup) => {
              const statusMeta = getPickupStatusMeta(pickup.status);
              return (
                <Card
                  key={pickup.id}
                  padding="md"
                  className="transition-shadow hover:shadow-elevated"
                >
                  <div className="flex flex-col gap-4 lg:flex-row lg:items-start lg:justify-between">
                    <div className="min-w-0 flex-1 space-y-2.5">
                      <div className="flex flex-wrap items-center gap-2.5">
                        <h3 className="text-base font-bold text-slate-900">
                          {pickup.donationTitle}
                        </h3>
                        <PickupStatusBadge status={pickup.status} />
                      </div>

                      <p className="text-xs font-medium text-slate-700">
                        {statusMeta.description}
                      </p>

                      <div className="flex flex-wrap gap-x-6 gap-y-1.5 text-xs text-slate-600">
                        <span className="inline-flex items-center gap-1">
                          <Building2 className="h-3.5 w-3.5 text-brand-700" aria-hidden="true" />
                          <strong className="font-semibold text-slate-800">Provider:</strong>{' '}
                          {pickup.providerOrganisationName || 'Verified Provider'}
                        </span>
                        {pickup.ngoOrganisationName && (
                          <span>
                            <strong className="font-semibold text-slate-800">NGO:</strong>{' '}
                            {pickup.ngoOrganisationName}
                          </span>
                        )}
                        <span>
                          <strong className="font-semibold text-slate-800">Quantity:</strong>{' '}
                          {pickup.requestedQuantity} {getQuantityUnitLabel(pickup.quantityUnit)}
                        </span>
                        <span className="inline-flex items-center gap-1">
                          <CalendarClock
                            className="h-3.5 w-3.5 text-brand-700"
                            aria-hidden="true"
                          />
                          <strong className="font-semibold text-slate-800">Scheduled:</strong>{' '}
                          {formatDisplayDateTime(pickup.scheduledPickupAt)}
                        </span>
                      </div>

                      <div className="flex flex-wrap gap-x-6 gap-y-1 text-xs text-slate-600">
                        <span className="inline-flex items-start gap-1">
                          <MapPin
                            className="mt-0.5 h-3.5 w-3.5 shrink-0 text-brand-700"
                            aria-hidden="true"
                          />
                          <span>
                            <strong className="font-semibold text-slate-800">Address:</strong>{' '}
                            {pickup.collectionAddress}
                          </span>
                        </span>
                        <span>
                          <strong className="font-semibold text-slate-800">Created:</strong>{' '}
                          {formatDisplayDateTime(pickup.createdAt)}
                        </span>
                        <span>
                          <strong className="font-semibold text-slate-800">Updated:</strong>{' '}
                          {formatDisplayDateTime(pickup.updatedAt)}
                        </span>
                      </div>
                    </div>

                    <div className="flex items-center gap-2">
                      {canVerifyCollection(pickup, verificationStatus) && (
                        <Button
                          variant="primary"
                          size="sm"
                          onClick={() => setVerifyPickupTarget(pickup)}
                        >
                          <QrCode className="h-3.5 w-3.5" aria-hidden="true" />
                          <span>Verify Collection</span>
                        </Button>
                      )}
                      <Button
                        variant="outline"
                        size="sm"
                        onClick={() => setSelectedPickupId(pickup.id)}
                      >
                        <Eye className="h-3.5 w-3.5" aria-hidden="true" />
                        <span>View Details</span>
                      </Button>
                    </div>
                  </div>
                </Card>
              );
            })}
          </div>

          {shouldShowPagination && (
            <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-surface-border bg-white px-4 py-3 text-xs text-slate-600">
              <span>
                Page {currentPage + 1} of {displayTotalPages} &bull; {totalElements}{' '}
                {totalElements === 1 ? 'pickup' : 'pickups'}
              </span>
              <div className="flex items-center gap-2">
                <Button
                  variant="outline"
                  size="sm"
                  onClick={() => handlePageChange(Math.max(0, currentPage - 1))}
                  disabled={!hasPrevious || isLoading}
                >
                  <ChevronLeft className="h-3.5 w-3.5" aria-hidden="true" />
                  <span>Previous</span>
                </Button>
                <Button
                  variant="outline"
                  size="sm"
                  onClick={() => handlePageChange(currentPage + 1)}
                  disabled={!hasNext || isLoading}
                >
                  <span>Next</span>
                  <ChevronRight className="h-3.5 w-3.5" aria-hidden="true" />
                </Button>
              </div>
            </div>
          )}
        </>
      ) : null}

      {!isLoading && items.length === 0 && shouldShowPagination && (
        <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-surface-border bg-white px-4 py-3 text-xs text-slate-600">
          <span>
            Page {currentPage + 1} of {displayTotalPages} &bull; {totalElements}{' '}
            {totalElements === 1 ? 'pickup' : 'pickups'}
          </span>
          <div className="flex items-center gap-2">
            <Button
              variant="outline"
              size="sm"
              onClick={() => handlePageChange(Math.max(0, currentPage - 1))}
              disabled={!hasPrevious || isLoading}
            >
              <ChevronLeft className="h-3.5 w-3.5" aria-hidden="true" />
              <span>Previous</span>
            </Button>
            <Button
              variant="outline"
              size="sm"
              onClick={() => handlePageChange(currentPage + 1)}
              disabled={!hasNext || isLoading}
            >
              <span>Next</span>
              <ChevronRight className="h-3.5 w-3.5" aria-hidden="true" />
            </Button>
          </div>
        </div>
      )}

      <NgoPickupDetailModal
        pickupId={selectedPickupId}
        isVerifiedNgo={isVerifiedNgo}
        verificationStatus={verificationStatus}
        onClose={() => setSelectedPickupId(null)}
        onPickupMutated={handleDetailMutated}
      />

      <NgoCollectionVerificationModal
        pickup={verifyPickupTarget}
        verificationStatus={verificationStatus}
        onClose={() => setVerifyPickupTarget(null)}
        onVerified={(result) => handleDetailMutated(result, 'verify')}
      />
    </section>
  );
}
