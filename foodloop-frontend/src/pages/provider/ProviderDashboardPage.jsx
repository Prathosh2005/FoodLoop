import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { AlertCircle, Bell, CheckCircle2, Package, PackagePlus, Truck, X } from 'lucide-react';
import { NotificationsSection } from '../../components/notifications/NotificationsSection';
import { Button, Card, LoadingIndicator, PageHeading } from '../../components/ui';
import { AnalyticsSummaryCards } from '../../components/provider/AnalyticsSummaryCards';
import { DonationDetailModal } from '../../components/provider/DonationDetailModal';
import { DonationFormModal } from '../../components/provider/DonationFormModal';
import { DonationList } from '../../components/provider/DonationList';
import { IncomingRequestsModal } from '../../components/provider/IncomingRequestsModal';
import { ProviderPickupsSection } from '../../components/provider/ProviderPickupsSection';
import { ORGANISATION_VERIFICATION_STATUSES } from '../../constants/apiConfig';
import { FOOD_CATEGORY_MEDIA } from '../../constants/foodMedia';
import { useNotifications } from '../../context/NotificationContext';
import { useAuth } from '../../hooks/useAuth';
import {
  getMyImpactOverview,
  shouldFetchAnalyticsOverview,
} from '../../services/analyticsService';
import {
  cancelDonation,
  getMyDonations,
  publishDonation,
} from '../../services/donationService';
import { sortDonationsNewestFirst } from '../../utils/donationUtils';
import { normalizeApiError } from '../../utils/errorUtils';
import { formatUnreadBadgeCount } from '../../utils/notificationUtils';

const VALID_PROVIDER_TABS = new Set(['donations', 'pickups', 'notifications']);

export function ProviderDashboardPage() {
  const { user, organisation, organisationVerificationStatus } = useAuth();
  const { unreadCount, triggerNotificationsRefresh } = useNotifications();
  const [searchParams, setSearchParams] = useSearchParams();

  const rawTab = searchParams.get('tab');
  const activeTab = rawTab && VALID_PROVIDER_TABS.has(rawTab) ? rawTab : 'donations';

  const handleSelectTab = (nextTab) => {
    setListConfirm(null);
    setSearchParams(nextTab === 'donations' ? {} : { tab: nextTab });
  };

  const isVerifiedProvider =
    organisationVerificationStatus === ORGANISATION_VERIFICATION_STATUSES.VERIFIED;

  const [donations, setDonations] = useState([]);
  const [donationsLoading, setDonationsLoading] = useState(true);
  const [donationsError, setDonationsError] = useState('');

  const [overview, setOverview] = useState(null);
  const [analyticsLoading, setAnalyticsLoading] = useState(false);
  const [analyticsError, setAnalyticsError] = useState('');

  const [formState, setFormState] = useState({
    isOpen: false,
    mode: 'create',
    donation: null,
  });
  const [detailDonationId, setDetailDonationId] = useState(null);
  const [requestsDonationId, setRequestsDonationId] = useState(null);

  // List-level inline confirmation for Publish / Cancel actions
  const [listConfirm, setListConfirm] = useState(null); // { action: 'publish'|'cancel', donation }
  const [busyActionId, setBusyActionId] = useState(null);
  const [feedback, setFeedback] = useState(null); // { type: 'success'|'error', message }

  const isMountedRef = useRef(true);
  const donationsRequestIdRef = useRef(0);
  const analyticsRequestIdRef = useRef(0);

  useEffect(() => {
    isMountedRef.current = true;
    return () => {
      isMountedRef.current = false;
    };
  }, []);

  const loadDonations = useCallback(async () => {
    const requestId = ++donationsRequestIdRef.current;
    setDonationsLoading(true);
    setDonationsError('');
    try {
      const items = await getMyDonations();
      if (isMountedRef.current && requestId === donationsRequestIdRef.current) {
        setDonations(items);
      }
    } catch (err) {
      if (isMountedRef.current && requestId === donationsRequestIdRef.current) {
        setDonationsError(normalizeApiError(err).message);
      }
    } finally {
      if (isMountedRef.current && requestId === donationsRequestIdRef.current) {
        setDonationsLoading(false);
      }
    }
  }, []);

  const loadAnalytics = useCallback(async () => {
    const requestId = ++analyticsRequestIdRef.current;
    if (!shouldFetchAnalyticsOverview(organisationVerificationStatus)) {
      setOverview(null);
      setAnalyticsError('');
      setAnalyticsLoading(false);
      return;
    }

    setAnalyticsLoading(true);
    setAnalyticsError('');
    try {
      const data = await getMyImpactOverview();
      if (isMountedRef.current && requestId === analyticsRequestIdRef.current) {
        setOverview(data);
      }
    } catch (err) {
      if (isMountedRef.current && requestId === analyticsRequestIdRef.current) {
        setAnalyticsError(normalizeApiError(err).message);
      }
    } finally {
      if (isMountedRef.current && requestId === analyticsRequestIdRef.current) {
        setAnalyticsLoading(false);
      }
    }
  }, [organisationVerificationStatus]);

  useEffect(() => {
    loadDonations();
  }, [loadDonations]);

  useEffect(() => {
    loadAnalytics();
  }, [loadAnalytics]);

  const sortedDonations = useMemo(
    () => sortDonationsNewestFirst(donations),
    [donations],
  );

  const requestsDonation = useMemo(
    () => donations.find((d) => d.id === requestsDonationId) || null,
    [donations, requestsDonationId],
  );

  const handleOpenCreate = () => {
    setFeedback(null);
    setListConfirm(null);
    setRequestsDonationId(null);
    setFormState({ isOpen: true, mode: 'create', donation: null });
  };

  const handleOpenEdit = (donation) => {
    setFeedback(null);
    setListConfirm(null);
    setDetailDonationId(null);
    setRequestsDonationId(null);
    setFormState({ isOpen: true, mode: 'edit', donation });
  };

  const handleOpenRequests = (donation) => {
    setFeedback(null);
    setListConfirm(null);
    setDetailDonationId(null);
    setRequestsDonationId(donation?.id ?? null);
  };

  const handleRequestMutated = () => {
    loadDonations();
    loadAnalytics();
    triggerNotificationsRefresh();
  };

  const handleFormSuccess = (savedDonation, mode) => {
    setFormState({ isOpen: false, mode: 'create', donation: null });
    setFeedback({
      type: 'success',
      message:
        mode === 'edit'
          ? `Donation "${savedDonation.title}" updated successfully.`
          : `Draft donation "${savedDonation.title}" created successfully.`,
    });
    loadDonations();
  };

  const handleDetailActionCompleted = (updatedDonation, action) => {
    setFeedback({
      type: 'success',
      message:
        action === 'publish'
          ? `Donation "${updatedDonation.title}" published and is now AVAILABLE.`
          : `Donation "${updatedDonation.title}" has been cancelled.`,
    });
    loadDonations();
    loadAnalytics();
    triggerNotificationsRefresh();
  };

  const handleConfirmListAction = async () => {
    if (!listConfirm || busyActionId) {
      return;
    }

    const { action, donation } = listConfirm;
    setBusyActionId(donation.id);
    setFeedback(null);

    try {
      const updated =
        action === 'publish'
          ? await publishDonation(donation.id)
          : await cancelDonation(donation.id);

      setListConfirm(null);
      setFeedback({
        type: 'success',
        message:
          action === 'publish'
            ? `Donation "${updated.title}" published and is now AVAILABLE.`
            : `Donation "${updated.title}" has been cancelled.`,
      });
      loadDonations();
      loadAnalytics();
    } catch (err) {
      const normalized = normalizeApiError(err);
      setListConfirm(null);
      setFeedback({
        type: 'error',
        message:
          normalized.status === 403 && action === 'publish' && !isVerifiedProvider
            ? 'Your organisation must be VERIFIED before publishing donations.'
            : normalized.message,
      });
    } finally {
      setBusyActionId(null);
    }
  };

  const orgName = organisation?.name || user?.organizationName || 'Provider Organisation';
  const welcomeName = user?.fullName || user?.email || 'Team Member';

  return (
    <div className="space-y-8">
      <PageHeading
        eyebrow={orgName}
        title={`Welcome, ${welcomeName}`}
        description="Manage surplus food drafts, publish verified donations for NGOs, and review verified collection analytics."
        actions={
          <Button variant="primary" onClick={handleOpenCreate}>
            <PackagePlus className="h-4 w-4" aria-hidden="true" />
            <span>Create Donation</span>
          </Button>
        }
      />

      <div
        role="tablist"
        aria-label="Provider workspace views"
        className="inline-flex flex-wrap gap-2 rounded-xl border border-surface-border bg-white p-1.5"
      >
        <button
          type="button"
          role="tab"
          aria-selected={activeTab === 'donations'}
          onClick={() => handleSelectTab('donations')}
          className={`inline-flex items-center gap-2 rounded-lg px-4 py-2 text-sm font-semibold transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-brand-600 ${
            activeTab === 'donations'
              ? 'bg-brand-700 text-white shadow-sm'
              : 'text-slate-600 hover:bg-surface-warm hover:text-slate-900'
          }`}
        >
          <Package className="h-4 w-4" aria-hidden="true" />
          <span>Donations & Overview</span>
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
          <span>Incoming Pickups</span>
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
      ) : activeTab === 'pickups' ? (
        <ProviderPickupsSection
          verificationStatus={organisationVerificationStatus}
          onPickupMutated={() => {
            loadDonations();
            loadAnalytics();
            triggerNotificationsRefresh();
          }}
        />
      ) : (
        <>

      {feedback && (
        <div
          role={feedback.type === 'error' ? 'alert' : 'status'}
          className={
            feedback.type === 'error'
              ? 'flex items-start justify-between gap-3 rounded-xl border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-900'
              : 'flex items-start justify-between gap-3 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm text-emerald-900'
          }
        >
          <div className="flex items-start gap-2.5">
            {feedback.type === 'error' ? (
              <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-red-700" aria-hidden="true" />
            ) : (
              <CheckCircle2
                className="mt-0.5 h-4 w-4 shrink-0 text-emerald-700"
                aria-hidden="true"
              />
            )}
            <span>{feedback.message}</span>
          </div>
          <button
            type="button"
            onClick={() => setFeedback(null)}
            className="rounded p-0.5 opacity-70 hover:opacity-100"
            aria-label="Dismiss message"
          >
            <X className="h-4 w-4" />
          </button>
        </div>
      )}

      {listConfirm && (
        <Card className="border-amber-200 bg-amber-50/80" padding="md">
          <div
            role="alertdialog"
            className="flex flex-col justify-between gap-3 sm:flex-row sm:items-center"
          >
            <div className="space-y-1 text-amber-950">
              <p className="text-sm font-semibold">
                {listConfirm.action === 'publish'
                  ? `Publish "${listConfirm.donation.title}"?`
                  : `Cancel "${listConfirm.donation.title}"?`}
              </p>
              <p className="text-xs">
                {listConfirm.action === 'publish'
                  ? 'Verified NGOs will be able to discover and request portions of this donation.'
                  : 'This permanently marks the donation as CANCELLED.'}
              </p>
            </div>
            <div className="flex flex-wrap gap-2">
              <Button
                variant={listConfirm.action === 'publish' ? 'primary' : 'danger'}
                size="sm"
                onClick={handleConfirmListAction}
                disabled={Boolean(busyActionId)}
              >
                {busyActionId ? (
                  <LoadingIndicator size="sm" label="Processing..." className="text-white" />
                ) : listConfirm.action === 'publish' ? (
                  'Confirm Publish'
                ) : (
                  'Confirm Cancel'
                )}
              </Button>
              <Button
                variant="outline"
                size="sm"
                onClick={() => setListConfirm(null)}
                disabled={Boolean(busyActionId)}
              >
                Dismiss
              </Button>
            </div>
          </div>
        </Card>
      )}

      <Card padding="none" className="overflow-hidden border-brand-200/80">
        <div className="flex flex-col sm:flex-row sm:items-center">
          <img
            src={FOOD_CATEGORY_MEDIA.COOKED_MEALS.src}
            alt={FOOD_CATEGORY_MEDIA.COOKED_MEALS.alt}
            loading="lazy"
            decoding="async"
            className="h-32 w-full shrink-0 object-cover object-center sm:h-28 sm:w-48"
          />
          <div className="flex flex-1 flex-wrap items-center justify-between gap-3 p-4 sm:px-6">
            <div className="space-y-1">
              <p className="text-xs font-semibold uppercase tracking-wider text-brand-700">
                Provider Surplus Dispatch
              </p>
              <h2 className="text-base font-bold text-slate-900">
                Track batches from kitchen prep to verified NGO pickup
              </h2>
              <p className="text-xs text-slate-600">
                Category thumbnails accompany each batch so teams scan donations clearly.
              </p>
            </div>
          </div>
        </div>
      </Card>

      <AnalyticsSummaryCards
        verificationStatus={organisationVerificationStatus}
        overview={overview}
        isLoading={analyticsLoading}
        error={analyticsError}
        onRetry={loadAnalytics}
      />

      <DonationList
        donations={sortedDonations}
        isLoading={donationsLoading}
        error={donationsError}
        isVerifiedProvider={isVerifiedProvider}
        busyActionId={busyActionId}
        onRetry={loadDonations}
        onRefresh={() => {
          loadDonations();
          loadAnalytics();
        }}
        onCreateClick={handleOpenCreate}
        onViewDetails={(id) => {
          setListConfirm(null);
          setRequestsDonationId(null);
          setDetailDonationId(id);
        }}
        onViewRequests={handleOpenRequests}
        onEdit={handleOpenEdit}
        onPublish={(donation) => setListConfirm({ action: 'publish', donation })}
        onCancel={(donation) => setListConfirm({ action: 'cancel', donation })}
      />
        </>
      )}

      <DonationFormModal
        isOpen={formState.isOpen}
        mode={formState.mode}
        initialDonation={formState.donation}
        onClose={() => setFormState({ isOpen: false, mode: 'create', donation: null })}
        onSuccess={handleFormSuccess}
      />

      <DonationDetailModal
        donationId={detailDonationId}
        isVerifiedProvider={isVerifiedProvider}
        onClose={() => setDetailDonationId(null)}
        onEditRequested={handleOpenEdit}
        onViewRequests={handleOpenRequests}
        onActionCompleted={handleDetailActionCompleted}
      />

      <IncomingRequestsModal
        donation={requestsDonation}
        verificationStatus={organisationVerificationStatus}
        onClose={() => setRequestsDonationId(null)}
        onRequestMutated={handleRequestMutated}
      />
    </div>
  );
}
