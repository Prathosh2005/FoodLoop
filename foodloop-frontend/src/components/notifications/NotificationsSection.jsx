import { useCallback, useEffect, useRef, useState } from 'react';
import {
  AlertCircle,
  ArrowRight,
  Bell,
  Check,
  CheckCheck,
  CheckCircle2,
  ChevronLeft,
  ChevronRight,
  RefreshCw,
} from 'lucide-react';
import { NOTIFICATION_DEFAULT_PAGE_SIZE } from '../../constants/apiConfig';
import { useNotifications } from '../../context/NotificationContext';
import { useAuth } from '../../hooks/useAuth';
import {
  getMyNotifications,
  markAllNotificationsAsRead,
  markNotificationAsRead,
} from '../../services/notificationService';
import { formatDisplayDateTime } from '../../utils/donationUtils';
import {
  NOTIFICATION_FILTER_OPTIONS,
  NOTIFICATION_READ_FILTER_VALUES,
  applyMarkAllReadToPage,
  applyNotificationReadUpdate,
  classifyNotificationError,
  getNotificationTypeMeta,
  getNotificationWorkspaceTab,
  resolveNotificationReadParam,
} from '../../utils/notificationUtils';
import { getPaginationMeta, resolveRecoveryPage } from '../../utils/paginationUtils';
import { Badge, Button, Card, LoadingIndicator, Select } from '../ui';

export function NotificationsSection({ onNavigateTab }) {
  const { organisationType } = useAuth();
  const {
    unreadCount,
    unreadError,
    notificationsRefreshTick,
    refreshUnreadCount,
    setUnreadCountExact,
    decrementUnreadCount,
  } = useNotifications();

  const [query, setQuery] = useState({
    readFilter: NOTIFICATION_READ_FILTER_VALUES.ALL,
    page: 0,
    refreshTick: 0,
  });
  const [notificationsPage, setNotificationsPage] = useState(null);
  const [isLoading, setIsLoading] = useState(true);
  const [loadError, setLoadError] = useState('');
  const [actionError, setActionError] = useState('');
  const [actionSuccess, setActionSuccess] = useState('');
  const [markingId, setMarkingId] = useState(null);
  const [isMarkingAll, setIsMarkingAll] = useState(false);

  const mountedRef = useRef(true);
  const listSeqRef = useRef(0);
  const markingAllRef = useRef(false);

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
      listSeqRef.current += 1;
    };
  }, []);

  const loadNotifications = useCallback(async (readFilter, page) => {
    const seq = ++listSeqRef.current;
    setIsLoading(true);
    setLoadError('');

    try {
      const readParam = resolveNotificationReadParam(readFilter);
      const data = await getMyNotifications({
        read: readParam,
        page,
        size: NOTIFICATION_DEFAULT_PAGE_SIZE,
      });

      if (!mountedRef.current || listSeqRef.current !== seq) {
        return;
      }

      const recoveryPage = resolveRecoveryPage(data, page);
      if (recoveryPage !== null) {
        setQuery((prev) => ({
          ...prev,
          page: recoveryPage,
        }));
        return;
      }

      setNotificationsPage(data);
    } catch (err) {
      if (!mountedRef.current || listSeqRef.current !== seq) {
        return;
      }
      setLoadError(classifyNotificationError(err).message);
    } finally {
      if (mountedRef.current && listSeqRef.current === seq) {
        setIsLoading(false);
      }
    }
  }, []);

  useEffect(() => {
    loadNotifications(query.readFilter, query.page);
  }, [
    query.readFilter,
    query.page,
    query.refreshTick,
    notificationsRefreshTick,
    loadNotifications,
  ]);

  const handleFilterChange = (event) => {
    const nextFilter = event.target.value;
    setActionError('');
    setActionSuccess('');
    setQuery((prev) => ({
      ...prev,
      readFilter: nextFilter,
      page: 0,
      refreshTick: prev.refreshTick + 1,
    }));
  };

  const handleRefresh = () => {
    setActionError('');
    setActionSuccess('');
    setQuery((prev) => ({
      ...prev,
      refreshTick: prev.refreshTick + 1,
    }));
    refreshUnreadCount();
  };

  const handleMarkAsRead = async (notification) => {
    if (!notification?.id || notification.read || markingId || markingAllRef.current) {
      return;
    }

    setMarkingId(notification.id);
    setActionError('');
    setActionSuccess('');

    try {
      const updated = await markNotificationAsRead(notification.id);
      if (!mountedRef.current) {
        return;
      }

      setNotificationsPage((prev) => applyNotificationReadUpdate(prev, updated));
      decrementUnreadCount(1);
      refreshUnreadCount();

      if (query.readFilter === NOTIFICATION_READ_FILTER_VALUES.UNREAD) {
        setQuery((prev) => ({
          ...prev,
          refreshTick: prev.refreshTick + 1,
        }));
      }
    } catch (err) {
      if (!mountedRef.current) {
        return;
      }
      setActionError(classifyNotificationError(err).message);
    } finally {
      if (mountedRef.current) {
        setMarkingId(null);
      }
    }
  };

  const handleMarkAllRead = async () => {
    if (markingAllRef.current || markingId || unreadCount === 0) {
      return;
    }

    markingAllRef.current = true;
    setIsMarkingAll(true);
    setActionError('');
    setActionSuccess('');

    try {
      const result = await markAllNotificationsAsRead();
      if (!mountedRef.current) {
        return;
      }

      setNotificationsPage((prev) => applyMarkAllReadToPage(prev));
      setUnreadCountExact(0);
      setActionSuccess(
        result.updatedCount > 0
          ? `Marked ${result.updatedCount} notification${result.updatedCount === 1 ? '' : 's'} as read.`
          : 'All notifications are already marked as read.',
      );
      refreshUnreadCount();

      if (query.readFilter === NOTIFICATION_READ_FILTER_VALUES.UNREAD) {
        setQuery((prev) => ({
          ...prev,
          page: 0,
          refreshTick: prev.refreshTick + 1,
        }));
      }
    } catch (err) {
      if (!mountedRef.current) {
        return;
      }
      setActionError(classifyNotificationError(err).message);
    } finally {
      markingAllRef.current = false;
      if (mountedRef.current) {
        setIsMarkingAll(false);
      }
    }
  };

  const handlePageChange = (nextPage) => {
    if (nextPage < 0 || isLoading) {
      return;
    }
    setQuery((prev) => ({
      ...prev,
      page: nextPage,
    }));
  };

  const notifications = notificationsPage?.content || [];
  const {
    currentPage,
    totalElements,
    hasPrevious,
    hasNext,
    shouldShowPagination,
    displayTotalPages,
  } = getPaginationMeta(notificationsPage, query.page);

  return (
    <section aria-label="In-app notifications" className="space-y-5">
      <Card padding="md">
        <div className="flex flex-col gap-4 sm:flex-row sm:items-end sm:justify-between">
          <div className="space-y-1">
            <div className="flex flex-wrap items-center gap-2">
              <h2 className="text-lg font-bold text-slate-900">Your Notifications</h2>
              <Badge variant={unreadCount > 0 ? 'brand' : 'neutral'}>
                {unreadCount} unread
              </Badge>
            </div>
            <p className="text-xs text-slate-600">
              Workflow alerts for donation requests, pickups, collection verification, and
              organisation status updates belonging strictly to your account.
            </p>
            {unreadError && (
              <p className="text-xs text-amber-800" role="status">
                Unable to refresh unread badge: {unreadError}
              </p>
            )}
          </div>

          <div className="flex flex-wrap items-end gap-2.5">
            <Select
              label="Filter"
              id="notifications-read-filter"
              value={query.readFilter}
              options={NOTIFICATION_FILTER_OPTIONS}
              onChange={handleFilterChange}
              disabled={isLoading || isMarkingAll}
              className="min-w-[175px]"
            />

            <Button
              variant="outline"
              size="sm"
              onClick={handleRefresh}
              disabled={isLoading || isMarkingAll}
            >
              <RefreshCw
                className={`h-3.5 w-3.5 ${isLoading ? 'animate-spin' : ''}`}
                aria-hidden="true"
              />
              <span>Refresh</span>
            </Button>

            <Button
              variant="secondary"
              size="sm"
              onClick={handleMarkAllRead}
              disabled={isLoading || isMarkingAll || Boolean(markingId) || unreadCount === 0}
            >
              {isMarkingAll ? (
                <LoadingIndicator size="sm" label="Updating..." />
              ) : (
                <>
                  <CheckCheck className="h-3.5 w-3.5" aria-hidden="true" />
                  <span>Mark All Read</span>
                </>
              )}
            </Button>
          </div>
        </div>
      </Card>

      {actionSuccess && (
        <div
          role="status"
          className="flex items-start gap-2.5 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm text-emerald-900"
        >
          <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0 text-emerald-700" aria-hidden="true" />
          <span>{actionSuccess}</span>
        </div>
      )}

      {actionError && (
        <div
          role="alert"
          className="flex items-start gap-2.5 rounded-xl border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-900"
        >
          <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-red-700" aria-hidden="true" />
          <span>{actionError}</span>
        </div>
      )}

      {loadError && (
        <Card className="border-red-200 bg-red-50/70" padding="md">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div className="flex items-start gap-2.5 text-sm text-red-900">
              <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-red-700" aria-hidden="true" />
              <div>
                <p className="font-semibold">Unable to load notifications</p>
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

      {isLoading && !notificationsPage ? (
        <Card padding="lg">
          <div className="flex justify-center py-12">
            <LoadingIndicator size="lg" label="Loading your notifications..." />
          </div>
        </Card>
      ) : !isLoading && !loadError && notifications.length === 0 ? (
        <Card padding="lg" className="text-center">
          <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-xl bg-brand-50 text-brand-700">
            <Bell className="h-6 w-6" aria-hidden="true" />
          </div>
          <h3 className="mt-4 text-base font-bold text-slate-900">
            {query.readFilter === NOTIFICATION_READ_FILTER_VALUES.UNREAD
              ? 'No unread notifications'
              : query.readFilter === NOTIFICATION_READ_FILTER_VALUES.READ
                ? 'No read notifications yet'
                : 'No notifications yet'}
          </h3>
          <p className="mx-auto mt-1.5 max-w-md text-sm text-slate-600">
            {query.readFilter === NOTIFICATION_READ_FILTER_VALUES.UNREAD
              ? 'You are all caught up. Switch to All Notifications to browse older activity.'
              : 'Updates on requests, pickups, QR verifications, and account reviews will appear here.'}
          </p>
          {query.readFilter !== NOTIFICATION_READ_FILTER_VALUES.ALL && (
            <div className="mt-4">
              <Button
                variant="outline"
                size="sm"
                onClick={() =>
                  setQuery((prev) => ({
                    ...prev,
                    readFilter: NOTIFICATION_READ_FILTER_VALUES.ALL,
                    page: 0,
                  }))
                }
              >
                View All Notifications
              </Button>
            </div>
          )}
        </Card>
      ) : (
        <div className="space-y-3">
          {notifications.map((item) => {
            const typeMeta = getNotificationTypeMeta(item.type);
            const target = getNotificationWorkspaceTab(item, organisationType);
            const isItemMarking = markingId === item.id;

            return (
              <Card
                key={item.id}
                padding="md"
                className={
                  item.read
                    ? 'border-surface-border bg-white'
                    : 'border-brand-300 bg-brand-50/40 shadow-card'
                }
              >
                <div className="flex flex-col gap-3 sm:flex-row sm:items-start sm:justify-between">
                  <div className="min-w-0 flex-1 space-y-1.5">
                    <div className="flex flex-wrap items-center gap-2">
                      {!item.read && (
                        <span
                          className="inline-flex h-2.5 w-2.5 rounded-full bg-brand-600"
                          aria-label="Unread notification"
                        />
                      )}
                      <Badge variant={typeMeta.variant}>{typeMeta.label}</Badge>
                      <span className="text-xs text-slate-500">
                        {formatDisplayDateTime(item.createdAt)}
                      </span>
                      {item.read && item.readAt && (
                        <span className="text-[11px] text-slate-400">
                          &bull; Read {formatDisplayDateTime(item.readAt)}
                        </span>
                      )}
                    </div>

                    <h3 className="text-sm font-bold text-slate-900">{item.title}</h3>
                    <p className="text-sm leading-relaxed text-slate-700">{item.message}</p>
                  </div>

                  <div className="flex shrink-0 flex-wrap items-center gap-2">
                    {!item.read && (
                      <Button
                        variant="outline"
                        size="sm"
                        onClick={() => handleMarkAsRead(item)}
                        disabled={isItemMarking || isMarkingAll || Boolean(markingId)}
                      >
                        {isItemMarking ? (
                          <LoadingIndicator size="sm" label="Marking..." />
                        ) : (
                          <>
                            <Check className="h-3.5 w-3.5" aria-hidden="true" />
                            <span>Mark Read</span>
                          </>
                        )}
                      </Button>
                    )}

                    {target && onNavigateTab && (
                      <Button
                        variant="secondary"
                        size="sm"
                        onClick={() => onNavigateTab(target.tab)}
                      >
                        <span>{target.label}</span>
                        <ArrowRight className="h-3.5 w-3.5" aria-hidden="true" />
                      </Button>
                    )}
                  </div>
                </div>
              </Card>
            );
          })}
        </div>
      )}

      {shouldShowPagination && (
        <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-surface-border bg-white px-4 py-3 text-xs text-slate-600">
          <span>
            Page {currentPage + 1} of {displayTotalPages} &bull; {totalElements}{' '}
            {totalElements === 1 ? 'notification' : 'notifications'}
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
  );
}
