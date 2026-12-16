import { useEffect, useState } from 'react';
import { Link, Outlet, useLocation } from 'react-router-dom';
import { Bell, LogOut, Menu, UserCheck, X } from 'lucide-react';
import { BrandMark } from '../components/common/BrandMark';
import { DashboardSidebar } from '../components/layout/DashboardSidebar';
import { ThemeBackground } from '../components/layout/ThemeBackground';
import { VerificationStatusBanner } from '../components/layout/VerificationStatusBanner';
import { Badge, Button } from '../components/ui';
import { ORGANISATION_VERIFICATION_STATUSES } from '../constants/apiConfig';
import { ROUTE_PATHS } from '../constants/routes';
import { NotificationProvider, useNotifications } from '../context/NotificationContext';
import { useAuth } from '../hooks/useAuth';
import { formatUnreadBadgeCount } from '../utils/notificationUtils';

function DashboardShell({ workspace = 'provider' }) {
  const { user, organisation, userRole, organisationVerificationStatus, logout } = useAuth();
  const { unreadCount } = useNotifications();
  const location = useLocation();
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);

  const isAdmin = workspace === 'admin';
  const baseDashboardPath = isAdmin
    ? ROUTE_PATHS.ADMIN_DASHBOARD
    : workspace === 'ngo'
      ? ROUTE_PATHS.NGO_DASHBOARD
      : ROUTE_PATHS.PROVIDER_DASHBOARD;

  useEffect(() => {
    setMobileMenuOpen(false);
  }, [location.pathname, location.search]);

  useEffect(() => {
    if (!mobileMenuOpen) {
      return undefined;
    }
    const handleKeyDown = (event) => {
      if (event.key === 'Escape') {
        setMobileMenuOpen(false);
      }
    };
    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [mobileMenuOpen]);

  const verificationBadgeVariant =
    organisationVerificationStatus === ORGANISATION_VERIFICATION_STATUSES.VERIFIED
      ? 'success'
      : organisationVerificationStatus === ORGANISATION_VERIFICATION_STATUSES.PENDING
        ? 'warning'
        : 'danger';

  const headerTitle = isAdmin
    ? 'Platform Administration'
    : organisation?.name || user?.organizationName || 'Organisation Workspace';
  const badgeText = formatUnreadBadgeCount(unreadCount);

  return (
    <div className="relative isolate flex min-h-screen flex-col lg:flex-row">
      <ThemeBackground variant="dashboard" />
      <div className="flex items-center justify-between border-b border-surface-border bg-white/95 px-4 py-3 backdrop-blur-sm lg:hidden">
        <BrandMark />
        <button
          type="button"
          onClick={() => setMobileMenuOpen((prev) => !prev)}
          aria-expanded={mobileMenuOpen}
          aria-controls="dashboard-sidebar-nav"
          aria-label={mobileMenuOpen ? 'Close workspace menu' : 'Open workspace menu'}
          className="inline-flex items-center gap-1.5 rounded-lg border border-surface-border px-3 py-1.5 text-xs font-semibold text-slate-700 hover:bg-surface-warm focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-brand-600"
        >
          {mobileMenuOpen ? (
            <>
              <X className="h-4 w-4" aria-hidden="true" />
              <span>Close</span>
            </>
          ) : (
            <>
              <Menu className="h-4 w-4" aria-hidden="true" />
              <span>Menu</span>
            </>
          )}
        </button>
      </div>

      <DashboardSidebar
        workspace={workspace}
        isMobileOpen={mobileMenuOpen}
        onCloseMobile={() => setMobileMenuOpen(false)}
      />

      <div className="flex flex-1 flex-col">
        <header className="flex flex-wrap items-center justify-between gap-3 border-b border-surface-border bg-white/95 px-4 py-3.5 backdrop-blur-sm sm:px-8">
          <div className="flex flex-wrap items-center gap-2.5">
            <span className="inline-flex items-center gap-1.5 text-sm font-semibold text-slate-900">
              <UserCheck className="h-4 w-4 text-brand-700" aria-hidden="true" />
              <span>{headerTitle}</span>
            </span>
            {!isAdmin && organisationVerificationStatus && (
              <Badge variant={verificationBadgeVariant}>{organisationVerificationStatus}</Badge>
            )}
            {userRole && <Badge variant="neutral">{userRole}</Badge>}
          </div>

          <div className="flex items-center gap-2.5 sm:gap-3">
            {user && (
              <span className="hidden text-xs text-slate-600 sm:inline">
                {user.fullName || user.email}
              </span>
            )}
            <Link
              to={`${baseDashboardPath}?tab=notifications`}
              aria-label={`Notifications (${unreadCount} unread)`}
              className="relative inline-flex items-center gap-1.5 rounded-lg border border-surface-border bg-white px-2.5 py-1.5 text-xs font-semibold text-slate-700 transition-colors hover:bg-surface-warm hover:text-brand-800 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-brand-600 focus-visible:ring-offset-1"
            >
              <Bell className="h-4 w-4 text-brand-700" aria-hidden="true" />
              <span className="hidden sm:inline">Notifications</span>
              {badgeText && (
                <span className="inline-flex min-w-[1.25rem] items-center justify-center rounded-full bg-brand-700 px-1.5 py-0.5 text-[10px] font-bold leading-none text-white">
                  {badgeText}
                </span>
              )}
            </Link>
            <Button
              variant="outline"
              size="sm"
              onClick={() => logout(ROUTE_PATHS.LOGIN)}
            >
              <LogOut className="h-3.5 w-3.5" aria-hidden="true" />
              <span>Sign Out</span>
            </Button>
          </div>
        </header>

        <main className="flex-1 p-4 sm:p-8">
          <div className="mx-auto max-w-6xl">
            {!isAdmin && <VerificationStatusBanner status={organisationVerificationStatus} />}
            <Outlet />
          </div>
        </main>
      </div>
    </div>
  );
}

export function DashboardLayout({ workspace = 'provider' }) {
  return (
    <NotificationProvider>
      <DashboardShell workspace={workspace} />
    </NotificationProvider>
  );
}
