import { useCallback, useEffect, useRef, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import {
  AlertCircle,
  Bell,
  Building2,
  CalendarClock,
  CheckCircle2,
  ChevronLeft,
  ChevronRight,
  Clock3,
  Eye,
  FileBadge2,
  Mail,
  RefreshCw,
  Search,
  ShieldCheck,
  XCircle,
} from 'lucide-react';
import { AdminOrganisationDetailModal } from '../../components/admin/AdminOrganisationDetailModal';
import { NotificationsSection } from '../../components/notifications/NotificationsSection';
import {
  Badge,
  Button,
  Card,
  Input,
  LoadingIndicator,
  PageHeading,
  Select,
} from '../../components/ui';
import {
  MAX_ADMIN_KEYWORD_LENGTH,
  ORGANISATION_VERIFICATION_STATUSES,
} from '../../constants/apiConfig';
import { COMMUNITY_REDISTRIBUTION_MEDIA } from '../../constants/foodMedia';
import { useNotifications } from '../../context/NotificationContext';
import { useAuth } from '../../hooks/useAuth';
import { listAdminOrganisations } from '../../services/adminOrganisationService';
import {
  ADMIN_ORG_SORT_OPTIONS,
  ADMIN_ORG_STATUS_FILTER_OPTIONS,
  ADMIN_ORG_TYPE_FILTER_OPTIONS,
  classifyAdminOrganisationError,
  createDefaultAdminFilters,
  getAdminOrganisationStatusMeta,
  getAdminOrganisationTypeLabel,
  parseAdminSortOption,
} from '../../utils/adminOrganisationUtils';
import { formatDisplayDateTime } from '../../utils/donationUtils';
import { formatUnreadBadgeCount } from '../../utils/notificationUtils';
import { getPaginationMeta, resolveRecoveryPage } from '../../utils/paginationUtils';

const PAGE_SIZE = 20;
const VALID_ADMIN_TABS = new Set(['queue', 'notifications']);

export function AdminDashboardPage() {
  const { user } = useAuth();
  const { unreadCount, triggerNotificationsRefresh } = useNotifications();
  const [searchParams, setSearchParams] = useSearchParams();

  const rawTab = searchParams.get('tab');
  const activeTab = rawTab && VALID_ADMIN_TABS.has(rawTab) ? rawTab : 'queue';

  const handleSelectTab = (nextTab) => {
    setSearchParams(nextTab === 'queue' ? {} : { tab: nextTab });
  };

  const [draftFilters, setDraftFilters] = useState(() =>
    createDefaultAdminFilters(),
  );
  const [appliedQuery, setAppliedQuery] = useState(() => ({
    filters: createDefaultAdminFilters(),
    page: 0,
    refreshTick: 0,
  }));
  const [summaryTick, setSummaryTick] = useState(0);

  const [orgPage, setOrgPage] = useState(null);
  const [isLoading, setIsLoading] = useState(true);
  const [loadError, setLoadError] = useState('');

  const [summaryCounts, setSummaryCounts] = useState(null);
  const [summaryLoading, setSummaryLoading] = useState(true);
  const [summaryError, setSummaryError] = useState('');

  const [selectedOrganisationId, setSelectedOrganisationId] = useState(null);

  const mountedRef = useRef(true);
  const listSeqRef = useRef(0);
  const summarySeqRef = useRef(0);

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
      listSeqRef.current += 1;
      summarySeqRef.current += 1;
    };
  }, []);

  const loadSummaryCounts = useCallback(async () => {
    const seq = ++summarySeqRef.current;
    setSummaryLoading(true);
    setSummaryError('');

    try {
      // Bounded size=1 queries reading backend totalElements across key verification queues
      const [allRes, pendingRes, verifiedRes, rejectedRes] = await Promise.all([
        listAdminOrganisations({ page: 0, size: 1 }),
        listAdminOrganisations({
          status: ORGANISATION_VERIFICATION_STATUSES.PENDING,
          page: 0,
          size: 1,
        }),
        listAdminOrganisations({
          status: ORGANISATION_VERIFICATION_STATUSES.VERIFIED,
          page: 0,
          size: 1,
        }),
        listAdminOrganisations({
          status: ORGANISATION_VERIFICATION_STATUSES.REJECTED,
          page: 0,
          size: 1,
        }),
      ]);

      if (!mountedRef.current || summarySeqRef.current !== seq) {
        return;
      }

      setSummaryCounts({
        total: allRes.totalElements,
        pending: pendingRes.totalElements,
        verified: verifiedRes.totalElements,
        rejected: rejectedRes.totalElements,
      });
    } catch (err) {
      if (!mountedRef.current || summarySeqRef.current !== seq) {
        return;
      }
      setSummaryError(classifyAdminOrganisationError(err).message);
    } finally {
      if (mountedRef.current && summarySeqRef.current === seq) {
        setSummaryLoading(false);
      }
    }
  }, []);

  const loadOrganisations = useCallback(async (filters, page) => {
    const seq = ++listSeqRef.current;
    setIsLoading(true);
    setLoadError('');

    try {
      const { sortBy, sortDir } = parseAdminSortOption(filters.sortOption);
      const data = await listAdminOrganisations({
        status: filters.status || undefined,
        type: filters.type || undefined,
        keyword: filters.keyword || undefined,
        page,
        size: PAGE_SIZE,
        sortBy,
        sortDir,
      });

      if (!mountedRef.current || listSeqRef.current !== seq) {
        return;
      }

      const recoveryPage = resolveRecoveryPage(data, page);
      if (recoveryPage !== null) {
        setAppliedQuery((prev) => ({
          ...prev,
          page: recoveryPage,
        }));
        return;
      }

      setOrgPage(data);
    } catch (err) {
      if (!mountedRef.current || listSeqRef.current !== seq) {
        return;
      }
      setLoadError(classifyAdminOrganisationError(err).message);
    } finally {
      if (mountedRef.current && listSeqRef.current === seq) {
        setIsLoading(false);
      }
    }
  }, []);

  useEffect(() => {
    loadSummaryCounts();
  }, [summaryTick, loadSummaryCounts]);

  useEffect(() => {
    loadOrganisations(appliedQuery.filters, appliedQuery.page);
  }, [
    appliedQuery.filters,
    appliedQuery.page,
    appliedQuery.refreshTick,
    loadOrganisations,
  ]);

  const handleSelectFilterChange = (field, value) => {
    const nextFilters = { ...draftFilters, [field]: value };
    setDraftFilters(nextFilters);
    setAppliedQuery((q) => ({
      filters: nextFilters,
      page: 0,
      refreshTick: q.refreshTick + 1,
    }));
  };

  const handleKeywordSubmit = (event) => {
    event.preventDefault();
    setAppliedQuery((prev) => ({
      filters: { ...draftFilters },
      page: 0,
      refreshTick: prev.refreshTick + 1,
    }));
  };

  const handleResetFilters = () => {
    const defaults = createDefaultAdminFilters();
    setDraftFilters(defaults);
    setAppliedQuery((prev) => ({
      filters: defaults,
      page: 0,
      refreshTick: prev.refreshTick + 1,
    }));
  };

  const handleRefreshAll = () => {
    setAppliedQuery((prev) => ({
      ...prev,
      refreshTick: prev.refreshTick + 1,
    }));
    setSummaryTick((t) => t + 1);
  };

  const handleOrganisationReviewed = () => {
    setAppliedQuery((prev) => ({
      ...prev,
      refreshTick: prev.refreshTick + 1,
    }));
    setSummaryTick((t) => t + 1);
    triggerNotificationsRefresh();
  };

  const handlePageChange = (nextPage) => {
    if (nextPage < 0 || isLoading) {
      return;
    }
    setAppliedQuery((prev) => ({
      ...prev,
      page: nextPage,
    }));
  };

  const organisations = orgPage?.content || [];
  const {
    currentPage,
    totalElements,
    hasPrevious,
    hasNext,
    shouldShowPagination,
    displayTotalPages,
  } = getPaginationMeta(orgPage, appliedQuery.page);

  return (
    <div className="space-y-6">
      <PageHeading
        eyebrow="Platform Administration"
        title={
          activeTab === 'notifications'
            ? 'Notifications'
            : 'Organisation Verification Queue'
        }
        description={`Signed in as ${user?.fullName || user?.email || 'Platform Administrator'} • Review pending Provider and NGO registrations against live backend records.`}
        actions={
          activeTab === 'queue' ? (
            <Button
              variant="outline"
              size="sm"
              onClick={handleRefreshAll}
              disabled={isLoading || summaryLoading}
            >
              <RefreshCw
                className={`h-4 w-4 ${isLoading || summaryLoading ? 'animate-spin' : ''}`}
                aria-hidden="true"
              />
              <span>Refresh Queue</span>
            </Button>
          ) : null
        }
      />

      <div
        role="tablist"
        aria-label="Platform admin workspace views"
        className="inline-flex flex-wrap gap-2 rounded-xl border border-surface-border bg-white p-1.5"
      >
        <button
          type="button"
          role="tab"
          aria-selected={activeTab === 'queue'}
          onClick={() => handleSelectTab('queue')}
          className={`inline-flex items-center gap-2 rounded-lg px-4 py-2 text-sm font-semibold transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-brand-600 ${
            activeTab === 'queue'
              ? 'bg-brand-700 text-white shadow-sm'
              : 'text-slate-600 hover:bg-surface-warm hover:text-slate-900'
          }`}
        >
          <ShieldCheck className="h-4 w-4" aria-hidden="true" />
          <span>Organisation Queue</span>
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
      ) : (
        <>

      <Card padding="sm" className="border-brand-200/70 bg-white">
        <div className="flex items-center gap-4">
          <img
            src={COMMUNITY_REDISTRIBUTION_MEDIA.src}
            alt={COMMUNITY_REDISTRIBUTION_MEDIA.alt}
            loading="lazy"
            decoding="async"
            className="hidden h-14 w-24 shrink-0 rounded-lg border border-surface-border object-cover object-center sm:block"
          />
          <div className="space-y-0.5">
            <p className="text-xs font-semibold uppercase tracking-wider text-brand-700">
              Trust &amp; Verification Governance
            </p>
            <p className="text-xs text-slate-600">
              Verify legitimate food providers and charitable NGOs before marketplace and pickup
              operations become active.
            </p>
          </div>
        </div>
      </Card>

      {/* Overview Summary Cards backed strictly by backend totalElements */}
      {summaryError ? (
        <Card className="border-amber-200 bg-amber-50/70" padding="md">
          <div className="flex flex-wrap items-center justify-between gap-3 text-xs text-amber-950">
            <span>Unable to load queue summary counts: {summaryError}</span>
            <Button variant="outline" size="sm" onClick={loadSummaryCounts}>
              Retry Counts
            </Button>
          </div>
        </Card>
      ) : (
        <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
          <Card padding="md">
            <div className="flex items-center justify-between">
              <p className="text-xs font-semibold uppercase tracking-wider text-slate-500">
                Total Registered
              </p>
              <span className="flex h-8 w-8 items-center justify-center rounded-lg bg-brand-50 text-brand-700">
                <Building2 className="h-4 w-4" aria-hidden="true" />
              </span>
            </div>
            <p className="mt-3 text-3xl font-bold text-slate-900">
              {summaryLoading ? '—' : (summaryCounts?.total ?? '—')}
            </p>
            <p className="mt-1 text-xs text-slate-500">All organisations</p>
          </Card>

          <Card padding="md">
            <div className="flex items-center justify-between">
              <p className="text-xs font-semibold uppercase tracking-wider text-slate-500">
                Pending Review
              </p>
              <span className="flex h-8 w-8 items-center justify-center rounded-lg bg-amber-50 text-amber-700">
                <Clock3 className="h-4 w-4" aria-hidden="true" />
              </span>
            </div>
            <p className="mt-3 text-3xl font-bold text-slate-900">
              {summaryLoading ? '—' : (summaryCounts?.pending ?? '—')}
            </p>
            <p className="mt-1 text-xs text-slate-500">Awaiting decision</p>
          </Card>

          <Card padding="md">
            <div className="flex items-center justify-between">
              <p className="text-xs font-semibold uppercase tracking-wider text-slate-500">
                Verified Orgs
              </p>
              <span className="flex h-8 w-8 items-center justify-center rounded-lg bg-emerald-50 text-emerald-700">
                <CheckCircle2 className="h-4 w-4" aria-hidden="true" />
              </span>
            </div>
            <p className="mt-3 text-3xl font-bold text-slate-900">
              {summaryLoading ? '—' : (summaryCounts?.verified ?? '—')}
            </p>
            <p className="mt-1 text-xs text-slate-500">Approved &amp; active</p>
          </Card>

          <Card padding="md">
            <div className="flex items-center justify-between">
              <p className="text-xs font-semibold uppercase tracking-wider text-slate-500">
                Rejected Orgs
              </p>
              <span className="flex h-8 w-8 items-center justify-center rounded-lg bg-red-50 text-red-700">
                <XCircle className="h-4 w-4" aria-hidden="true" />
              </span>
            </div>
            <p className="mt-3 text-3xl font-bold text-slate-900">
              {summaryLoading ? '—' : (summaryCounts?.rejected ?? '—')}
            </p>
            <p className="mt-1 text-xs text-slate-500">Blocked from operations</p>
          </Card>
        </div>
      )}

      {/* Filters Toolbar */}
      <Card padding="md" className="border-surface-border bg-white">
        <form
          onSubmit={handleKeywordSubmit}
          className="grid gap-3 md:grid-cols-12 md:items-end"
          noValidate
        >
          <div className="md:col-span-4">
            <Input
              id="admin-org-keyword-search"
              name="keyword"
              label="Search Organisation"
              value={draftFilters.keyword}
              maxLength={MAX_ADMIN_KEYWORD_LENGTH}
              onChange={(e) =>
                setDraftFilters((prev) => ({ ...prev, keyword: e.target.value }))
              }
              placeholder="Name, email, or registration #..."
            />
          </div>

          <div className="md:col-span-2">
            <Select
              id="admin-org-status-filter"
              name="status"
              label="Status"
              value={draftFilters.status}
              options={ADMIN_ORG_STATUS_FILTER_OPTIONS}
              onChange={(e) => handleSelectFilterChange('status', e.target.value)}
            />
          </div>

          <div className="md:col-span-2">
            <Select
              id="admin-org-type-filter"
              name="type"
              label="Type"
              value={draftFilters.type}
              options={ADMIN_ORG_TYPE_FILTER_OPTIONS}
              onChange={(e) => handleSelectFilterChange('type', e.target.value)}
            />
          </div>

          <div className="md:col-span-2">
            <Select
              id="admin-org-sort"
              name="sortOption"
              label="Sort By"
              value={draftFilters.sortOption}
              options={ADMIN_ORG_SORT_OPTIONS}
              onChange={(e) =>
                handleSelectFilterChange('sortOption', e.target.value)
              }
            />
          </div>

          <div className="flex flex-wrap gap-2 md:col-span-2 md:justify-end">
            <Button type="submit" variant="primary" size="sm" disabled={isLoading}>
              <Search className="h-3.5 w-3.5" aria-hidden="true" />
              <span>Search</span>
            </Button>
            <Button
              type="button"
              variant="outline"
              size="sm"
              onClick={handleResetFilters}
              disabled={isLoading}
            >
              Reset
            </Button>
          </div>
        </form>
      </Card>

      {/* Error State */}
      {loadError && (
        <Card className="border-red-200 bg-red-50/80" padding="md">
          <div className="flex flex-wrap items-center justify-between gap-3 text-sm text-red-900">
            <div className="flex items-start gap-2">
              <AlertCircle
                className="mt-0.5 h-4 w-4 shrink-0 text-red-700"
                aria-hidden="true"
              />
              <span>{loadError}</span>
            </div>
            <Button
              variant="outline"
              size="sm"
              onClick={() =>
                loadOrganisations(appliedQuery.filters, appliedQuery.page)
              }
            >
              Retry
            </Button>
          </div>
        </Card>
      )}

      {/* Listing */}
      {isLoading ? (
        <Card padding="lg">
          <LoadingIndicator label="Loading organisations..." />
        </Card>
      ) : organisations.length === 0 ? (
        <Card padding="lg" className="text-center">
          <div className="mx-auto flex max-w-md flex-col items-center space-y-2 py-4">
            <ShieldCheck className="h-8 w-8 text-slate-400" aria-hidden="true" />
            <p className="text-sm font-semibold text-slate-900">
              No matching organisations found
            </p>
            <p className="text-xs text-slate-600">
              Try adjusting your verification status, organisation type, or search
              keyword filters.
            </p>
          </div>
        </Card>
      ) : (
        <div className="space-y-3">
          {organisations.map((org) => {
            const statusMeta = getAdminOrganisationStatusMeta(
              org.verificationStatus,
            );
            const typeLabel = getAdminOrganisationTypeLabel(org.type);
            const isPending =
              org.verificationStatus ===
              ORGANISATION_VERIFICATION_STATUSES.PENDING;

            return (
              <Card
                key={org.id}
                padding="md"
                className="transition hover:border-brand-300"
              >
                <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
                  <div className="min-w-0 space-y-1.5">
                    <div className="flex flex-wrap items-center gap-2">
                      <Badge variant={statusMeta.variant}>
                        {statusMeta.label}
                      </Badge>
                      <Badge variant="neutral">{typeLabel}</Badge>
                      <span className="inline-flex items-center gap-1 font-mono text-xs text-slate-500">
                        <FileBadge2 className="h-3.5 w-3.5" aria-hidden="true" />
                        {org.registrationNumber}
                      </span>
                    </div>

                    <h3 className="truncate text-base font-semibold text-slate-900">
                      {org.name}
                    </h3>

                    <div className="flex flex-wrap items-center gap-x-4 gap-y-1 text-xs text-slate-600">
                      <span className="inline-flex items-center gap-1 break-all">
                        <Mail
                          className="h-3.5 w-3.5 shrink-0 text-slate-500"
                          aria-hidden="true"
                        />
                        {org.email}
                      </span>
                      <span className="inline-flex items-center gap-1">
                        <CalendarClock
                          className="h-3.5 w-3.5 text-slate-500"
                          aria-hidden="true"
                        />
                        Registered: {formatDisplayDateTime(org.createdAt)}
                      </span>
                      {org.reviewedAt && (
                        <span className="inline-flex items-center gap-1">
                          <ShieldCheck
                            className="h-3.5 w-3.5 text-slate-500"
                            aria-hidden="true"
                          />
                          Reviewed: {formatDisplayDateTime(org.reviewedAt)}
                        </span>
                      )}
                    </div>
                  </div>

                  <div className="flex shrink-0 items-center gap-2">
                    <Button
                      variant={isPending ? 'primary' : 'outline'}
                      size="sm"
                      onClick={() => setSelectedOrganisationId(org.id)}
                    >
                      <Eye className="h-3.5 w-3.5" aria-hidden="true" />
                      <span>{isPending ? 'Review Decision' : 'View Details'}</span>
                    </Button>
                  </div>
                </div>
              </Card>
            );
          })}
        </div>
      )}

      {/* Pagination Bar (visible whenever totalPages > 1 or currentPage > 0) */}
      {!isLoading && shouldShowPagination && (
        <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-surface-border bg-white px-4 py-3 text-xs text-slate-600">
          <span>
            Page {currentPage + 1} of {displayTotalPages} &bull; {totalElements}{' '}
            {totalElements === 1 ? 'organisation' : 'organisations'}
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

      <AdminOrganisationDetailModal
        organisationId={selectedOrganisationId}
        onClose={() => setSelectedOrganisationId(null)}
        onReviewed={handleOrganisationReviewed}
      />
        </>
      )}
    </div>
  );
}
