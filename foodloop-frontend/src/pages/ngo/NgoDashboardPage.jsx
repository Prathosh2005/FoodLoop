import { Suspense, lazy, useCallback, useEffect, useRef, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import {
  AlertCircle,
  BarChart3,
  Bell,
  ChevronLeft,
  ChevronRight,
  ClipboardList,
  PackageSearch,
  RefreshCw,
  ShieldAlert,
  Truck,
} from 'lucide-react';
import { NotificationsSection } from '../../components/notifications/NotificationsSection';
import { DiscoveryDonationCard } from '../../components/ngo/DiscoveryDonationCard';
import { DiscoveryFilters } from '../../components/ngo/DiscoveryFilters';
import { NgoDonationDetailModal } from '../../components/ngo/NgoDonationDetailModal';
import { NgoPickupsSection } from '../../components/ngo/NgoPickupsSection';
import { NgoRequestsSection } from '../../components/ngo/NgoRequestsSection';
import { Button, Card, LoadingIndicator, PageHeading } from '../../components/ui';
import { useNotifications } from '../../context/NotificationContext';
import { useAuth } from '../../hooks/useAuth';
import { browseAvailableDonations } from '../../services/ngoDonationService';
import { normalizeApiError } from '../../utils/errorUtils';
import {
  createDefaultDiscoveryFilters,
  shouldFetchNgoDiscovery,
  validateDiscoveryFilters,
} from '../../utils/ngoDiscoveryUtils';
import { formatUnreadBadgeCount } from '../../utils/notificationUtils';
import { getPaginationMeta, resolveRecoveryPage } from '../../utils/paginationUtils';

const NgoAnalyticsSection = lazy(() =>
  import('../../components/ngo/NgoAnalyticsSection').then((m) => ({
    default: m.NgoAnalyticsSection,
  })),
);

const PAGE_SIZE = 10;
const VALID_NGO_TABS = new Set(['discover', 'requests', 'pickups', 'analytics', 'notifications']);

export function NgoDashboardPage() {
  const { user, organisation, organisationVerificationStatus } = useAuth();
  const { unreadCount, triggerNotificationsRefresh } = useNotifications();
  const [searchParams, setSearchParams] = useSearchParams();

  const rawTab = searchParams.get('tab');
  const activeTab = rawTab && VALID_NGO_TABS.has(rawTab) ? rawTab : 'discover';

  const handleSelectTab = (nextTab) => {
    setSearchParams(nextTab === 'discover' ? {} : { tab: nextTab });
  };

  const isVerifiedNgo = shouldFetchNgoDiscovery(organisationVerificationStatus);

  const [requestsRefreshTick, setRequestsRefreshTick] = useState(0);
  const [pickupsRefreshTick, setPickupsRefreshTick] = useState(0);
  const [analyticsRefreshTick, setAnalyticsRefreshTick] = useState(0);

  const [draftFilters, setDraftFilters] = useState(() => createDefaultDiscoveryFilters());
  const [filterErrors, setFilterErrors] = useState({});
  const [appliedQuery, setAppliedQuery] = useState(() => ({
    filters: createDefaultDiscoveryFilters(),
    page: 0,
    refreshTick: 0,
  }));

  const [discoveryPage, setDiscoveryPage] = useState(null);
  const [isLoading, setIsLoading] = useState(isVerifiedNgo);
  const [loadError, setLoadError] = useState('');
  const [selectedDonationId, setSelectedDonationId] = useState(null);

  const isMountedRef = useRef(true);
  const discoverySeqRef = useRef(0);

  useEffect(() => {
    isMountedRef.current = true;
    return () => {
      isMountedRef.current = false;
    };
  }, []);

  const loadDonations = useCallback(async (filters, page) => {
    const requestSeq = ++discoverySeqRef.current;
    setIsLoading(true);
    setLoadError('');

    try {
      const paged = await browseAvailableDonations({
        ...filters,
        page,
        size: PAGE_SIZE,
      });

      if (isMountedRef.current && requestSeq === discoverySeqRef.current) {
        const recoveryPage = resolveRecoveryPage(paged, page);
        if (recoveryPage !== null) {
          setAppliedQuery((prev) => ({
            ...prev,
            page: recoveryPage,
          }));
          return;
        }
        setDiscoveryPage(paged);
      }
    } catch (err) {
      if (isMountedRef.current && requestSeq === discoverySeqRef.current) {
        setLoadError(normalizeApiError(err).message);
      }
    } finally {
      if (isMountedRef.current && requestSeq === discoverySeqRef.current) {
        setIsLoading(false);
      }
    }
  }, []);

  useEffect(() => {
    if (!isVerifiedNgo) {
      discoverySeqRef.current += 1;
      setDiscoveryPage(null);
      setIsLoading(false);
      setLoadError('');
      setSelectedDonationId(null);
      return;
    }

    loadDonations(appliedQuery.filters, appliedQuery.page);
  }, [
    isVerifiedNgo,
    appliedQuery.filters,
    appliedQuery.page,
    appliedQuery.refreshTick,
    loadDonations,
  ]);

  const handleFilterFieldChange = (field, value) => {
    setDraftFilters((prev) => ({ ...prev, [field]: value }));
    if (filterErrors[field]) {
      setFilterErrors((prev) => ({ ...prev, [field]: undefined }));
    }
  };

  const handleApplyFilters = () => {
    const errors = validateDiscoveryFilters(draftFilters);
    if (Object.keys(errors).length > 0) {
      setFilterErrors(errors);
      return;
    }
    setFilterErrors({});
    setAppliedQuery((prev) => ({
      filters: { ...draftFilters },
      page: 0,
      refreshTick: prev.refreshTick + 1,
    }));
  };

  const handleResetFilters = () => {
    const defaults = createDefaultDiscoveryFilters();
    setDraftFilters(defaults);
    setFilterErrors({});
    setAppliedQuery((prev) => ({
      filters: defaults,
      page: 0,
      refreshTick: prev.refreshTick + 1,
    }));
  };

  const handleRefresh = () => {
    if (!isVerifiedNgo || isLoading) {
      return;
    }
    setAppliedQuery((prev) => ({
      ...prev,
      refreshTick: prev.refreshTick + 1,
    }));
    setRequestsRefreshTick((t) => t + 1);
  };

  const handlePageChange = (nextPage) => {
    if (!isVerifiedNgo || nextPage < 0 || isLoading) {
      return;
    }
    setAppliedQuery((prev) => ({
      ...prev,
      page: nextPage,
    }));
  };

  const organisationDisplayName =
    organisation?.name || user?.organizationName || 'NGO Workspace';
  const donations = discoveryPage?.content || [];
  const {
    currentPage,
    totalElements,
    hasPrevious,
    hasNext,
    shouldShowPagination,
    displayTotalPages,
  } = getPaginationMeta(discoveryPage, appliedQuery.page);

  return (
    <div className="space-y-6">
      <PageHeading
        eyebrow="NGO Workspace"
        title={
          activeTab === 'requests'
            ? 'My Donation Requests'
            : activeTab === 'pickups'
              ? 'My Scheduled Pickups'
              : activeTab === 'analytics'
                ? 'NGO Impact Analytics'
                : activeTab === 'notifications'
                  ? 'Notifications'
                  : 'Surplus Food Discovery'
        }
        description={`${organisationDisplayName}${user?.fullName || user?.email ? ` • Signed in as ${user.fullName || user.email}` : ''}`}
        actions={
          isVerifiedNgo && activeTab === 'discover' ? (
            <Button
              variant="outline"
              size="sm"
              onClick={handleRefresh}
              disabled={isLoading}
            >
              <RefreshCw
                className={`h-4 w-4 ${isLoading ? 'animate-spin' : ''}`}
                aria-hidden="true"
              />
              <span>Refresh Listings</span>
            </Button>
          ) : null
        }
      />

      <div
        role="tablist"
        aria-label="NGO workspace views"
        className="inline-flex flex-wrap gap-2 rounded-xl border border-surface-border bg-white p-1.5"
      >
        <button
          type="button"
          role="tab"
          aria-selected={activeTab === 'discover'}
          onClick={() => handleSelectTab('discover')}
          className={`inline-flex items-center gap-2 rounded-lg px-4 py-2 text-sm font-semibold transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-brand-600 ${
            activeTab === 'discover'
              ? 'bg-brand-700 text-white shadow-sm'
              : 'text-slate-600 hover:bg-surface-warm hover:text-slate-900'
          }`}
        >
          <PackageSearch className="h-4 w-4" aria-hidden="true" />
          <span>Discover Donations</span>
        </button>
        <button
          type="button"
          role="tab"
          aria-selected={activeTab === 'requests'}
          onClick={() => handleSelectTab('requests')}
          className={`inline-flex items-center gap-2 rounded-lg px-4 py-2 text-sm font-semibold transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-brand-600 ${
            activeTab === 'requests'
              ? 'bg-brand-700 text-white shadow-sm'
              : 'text-slate-600 hover:bg-surface-warm hover:text-slate-900'
          }`}
        >
          <ClipboardList className="h-4 w-4" aria-hidden="true" />
          <span>My Requests</span>
        </button>
        <button
          type="button"
          role="tab"
          aria-selected={activeTab === 'pickups'}
          onClick={() => handleSelectTab('pickups')}
          className={`inline-flex items-center gap-2 rounded-lg px-4 py-2 text-sm font-semibold transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-brand-600 ${
            activeTab === 'pickups'
              ? 'bg-brand-700 text-white shadow-sm'
              : 'text-slate-600 hover:bg-surface-warm hover:text-slate-900'
          }`}
        >
          <Truck className="h-4 w-4" aria-hidden="true" />
          <span>My Pickups</span>
        </button>
        <button
          type="button"
          role="tab"
          aria-selected={activeTab === 'analytics'}
          onClick={() => handleSelectTab('analytics')}
          className={`inline-flex items-center gap-2 rounded-lg px-4 py-2 text-sm font-semibold transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-brand-600 ${
            activeTab === 'analytics'
              ? 'bg-brand-700 text-white shadow-sm'
              : 'text-slate-600 hover:bg-surface-warm hover:text-slate-900'
          }`}
        >
          <BarChart3 className="h-4 w-4" aria-hidden="true" />
          <span>Impact Analytics</span>
        </button>
        <button
          type="button"
          role="tab"
          aria-selected={activeTab === 'notifications'}
          onClick={() => handleSelectTab('notifications')}
          className={`inline-flex items-center gap-2 rounded-lg px-4 py-2 text-sm font-semibold transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-brand-600 ${
            activeTab === 'notifications'
              ? 'bg-brand-700 text-white shadow-sm'
              : 'text-slate-600 hover:bg-surface-warm hover:text-slate-900'
          }`}
        >
          <Bell className="h-4 w-4" aria-hidden="true" />
          <span>Notifications</span>
          {formatUnreadBadgeCount(unreadCount) && (
            <span
              className={`rounded-full px-1.5 py-0.5 text-[10px] font-bold leading-none ${
                activeTab === 'notifications'
                  ? 'bg-white text-brand-800'
                  : 'bg-brand-700 text-white'
              }`}
            >
              {formatUnreadBadgeCount(unreadCount)}
            </span>
          )}
        </button>
      </div>

      {activeTab === 'notifications' ? (
        <NotificationsSection onNavigateTab={handleSelectTab} />
      ) : activeTab === 'analytics' ? (
        <Suspense
          fallback={
            <Card padding="lg">
              <div className="flex justify-center py-12">
                <LoadingIndicator size="lg" label="Loading analytics charts..." />
              </div>
            </Card>
          }
        >
          <NgoAnalyticsSection
            verificationStatus={organisationVerificationStatus}
            externalRefreshTick={analyticsRefreshTick}
          />
        </Suspense>
      ) : activeTab === 'requests' ? (
        <NgoRequestsSection
          verificationStatus={organisationVerificationStatus}
          externalRefreshTick={requestsRefreshTick}
          onViewDonation={(donationId) => setSelectedDonationId(donationId)}
          onPickupScheduled={() => {
            setPickupsRefreshTick((t) => t + 1);
            triggerNotificationsRefresh();
          }}
        />
      ) : activeTab === 'pickups' ? (
        <NgoPickupsSection
          verificationStatus={organisationVerificationStatus}
          externalRefreshTick={pickupsRefreshTick}
          onPickupMutated={() => {
            setRequestsRefreshTick((t) => t + 1);
            setAnalyticsRefreshTick((t) => t + 1);
            triggerNotificationsRefresh();
          }}
        />
      ) : !isVerifiedNgo ? (
        <Card className="border-amber-200 bg-amber-50/70" padding="lg">
          <div className="flex items-start gap-3">
            <ShieldAlert className="mt-0.5 h-5 w-5 shrink-0 text-amber-700" aria-hidden="true" />
            <div className="space-y-1">
              <h2 className="text-base font-semibold text-amber-950">
                Donation Discovery Unavailable Until Verification
              </h2>
              <p className="text-sm leading-relaxed text-amber-900">
                Your NGO organisation currently has{' '}
                <strong>{organisationVerificationStatus || 'UNKNOWN'}</strong> status. Only{' '}
                <strong>VERIFIED</strong> NGO organisations can browse and inspect available
                surplus food donations.
              </p>
            </div>
          </div>
        </Card>
      ) : (
        <>
          <DiscoveryFilters
            draftFilters={draftFilters}
            fieldErrors={filterErrors}
            isLoading={isLoading}
            onFieldChange={handleFilterFieldChange}
            onApply={handleApplyFilters}
            onReset={handleResetFilters}
          />

          <section aria-label="Available donations" className="space-y-4">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div>
                <h2 className="text-lg font-bold text-slate-900">
                  Available Donations ({totalElements})
                </h2>
                <p className="text-xs text-slate-500">
                  Only non-expired AVAILABLE donations from verified providers are displayed.
                </p>
              </div>
            </div>

            {loadError && (
              <Card className="border-red-200 bg-red-50/70" padding="md">
                <div className="flex flex-wrap items-center justify-between gap-3">
                  <div className="flex items-start gap-2.5 text-sm text-red-900">
                    <AlertCircle
                      className="mt-0.5 h-4 w-4 shrink-0 text-red-700"
                      aria-hidden="true"
                    />
                    <div>
                      <p className="font-semibold">Unable to load available donations</p>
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

            {isLoading && !discoveryPage ? (
              <Card padding="lg">
                <div className="flex justify-center py-12">
                  <LoadingIndicator size="lg" label="Searching available surplus donations..." />
                </div>
              </Card>
            ) : !isLoading && !loadError && donations.length === 0 ? (
              <Card padding="lg" className="text-center">
                <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-xl bg-brand-50 text-brand-700">
                  <PackageSearch className="h-6 w-6" aria-hidden="true" />
                </div>
                <h3 className="mt-4 text-base font-bold text-slate-900">
                  No matching surplus donations available
                </h3>
                <p className="mx-auto mt-1.5 max-w-md text-sm text-slate-600">
                  Try widening your keyword, category, quantity, or collection deadline filters, or
                  refresh to check for newly published donations.
                </p>
                <div className="mt-5 flex flex-wrap justify-center gap-2">
                  <Button variant="outline" size="sm" onClick={handleResetFilters}>
                    Clear Filters
                  </Button>
                  <Button variant="secondary" size="sm" onClick={handleRefresh}>
                    Refresh
                  </Button>
                </div>
              </Card>
            ) : donations.length > 0 ? (
              <>
                <div className="grid gap-4 md:grid-cols-2">
                  {donations.map((donation) => (
                    <DiscoveryDonationCard
                      key={donation.id}
                      donation={donation}
                      onViewDetails={(id) => setSelectedDonationId(id)}
                    />
                  ))}
                </div>

                {shouldShowPagination && (
                  <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-surface-border bg-white px-4 py-3 text-xs text-slate-600">
                    <span>
                      Page {currentPage + 1} of {displayTotalPages} &bull; {totalElements}{' '}
                      {totalElements === 1 ? 'donation' : 'donations'}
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

            {!isLoading && donations.length === 0 && shouldShowPagination && (
              <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-surface-border bg-white px-4 py-3 text-xs text-slate-600">
                <span>
                  Page {currentPage + 1} of {displayTotalPages} &bull; {totalElements}{' '}
                  {totalElements === 1 ? 'donation' : 'donations'}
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
          </section>
        </>
      )}

      <NgoDonationDetailModal
        donationId={selectedDonationId}
        isVerifiedNgo={isVerifiedNgo}
        onClose={() => setSelectedDonationId(null)}
        onRefreshList={handleRefresh}
      />
    </div>
  );
}
