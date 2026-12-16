import { Link, useLocation } from 'react-router-dom';
import {
  BarChart3,
  Bell,
  ClipboardList,
  Home,
  LayoutDashboard,
  MapPin,
  ShieldCheck,
  Truck,
} from 'lucide-react';
import { BrandMark } from '../common/BrandMark';
import { Badge } from '../ui/Badge';
import { ROUTE_PATHS } from '../../constants/routes';
import { useNotifications } from '../../context/NotificationContext';
import { cn } from '../../utils/cn';
import { formatUnreadBadgeCount } from '../../utils/notificationUtils';
import {
  getSidebarItemsForWorkspace,
  resolveWorkspaceActiveTab,
} from './dashboardNavigationUtils';

const ICON_MAP = {
  BarChart3,
  Bell,
  ClipboardList,
  LayoutDashboard,
  MapPin,
  ShieldCheck,
  Truck,
};

export function DashboardSidebar({
  workspace = 'provider',
  isMobileOpen = false,
  onCloseMobile,
}) {
  const location = useLocation();
  const { unreadCount } = useNotifications();
  const isProvider = workspace === 'provider';
  const isAdmin = workspace === 'admin';
  const navItems = getSidebarItemsForWorkspace(workspace);
  const portalBadge = isAdmin ? 'Admin' : isProvider ? 'Provider' : 'NGO';
  const portalLabel = isAdmin
    ? 'Platform Admin'
    : isProvider
      ? 'Provider Portal'
      : 'NGO Portal';

  const resolvedTab = resolveWorkspaceActiveTab(workspace, location.search);
  const badgeText = formatUnreadBadgeCount(unreadCount);

  return (
    <aside
      id="dashboard-sidebar-nav"
      className={cn(
        'w-full flex-col border-b border-surface-border bg-white/95 backdrop-blur-sm lg:flex lg:min-h-screen lg:w-64 lg:border-b-0 lg:border-r',
        isMobileOpen ? 'flex' : 'hidden',
      )}
    >
      <div className="hidden items-center justify-between border-b border-surface-border px-5 py-4 lg:flex">
        <BrandMark />
        <Badge variant="brand">{portalBadge}</Badge>
      </div>

      <nav className="flex flex-1 flex-col gap-1 p-4" aria-label="Workspace navigation">
        <p className="px-3 pb-2 text-[11px] font-semibold uppercase tracking-wider text-slate-500">
          {portalLabel}
        </p>
        {navItems.map((item) => {
          const Icon = ICON_MAP[item.iconName] || LayoutDashboard;
          const isActive = item.tab === resolvedTab;

          return (
            <Link
              key={item.label}
              to={item.to}
              aria-current={isActive ? 'page' : undefined}
              onClick={() => onCloseMobile?.()}
              className={cn(
                'flex items-center justify-between rounded-lg px-3 py-2.5 text-sm font-medium transition-colors',
                'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-brand-600 focus-visible:ring-offset-1',
                isActive
                  ? 'bg-brand-50 font-semibold text-brand-800'
                  : 'text-slate-600 hover:bg-surface-warm hover:text-brand-800',
              )}
            >
              <span className="flex items-center gap-3">
                <Icon className="h-4 w-4 shrink-0" aria-hidden="true" />
                <span>{item.label}</span>
              </span>
              {item.isNotifications && badgeText && (
                <span
                  className="inline-flex min-w-[1.35rem] items-center justify-center rounded-full bg-brand-700 px-1.5 py-0.5 text-[11px] font-bold leading-none text-white"
                  aria-label={`${unreadCount} unread notifications`}
                >
                  {badgeText}
                </span>
              )}
            </Link>
          );
        })}
      </nav>

      <div className="border-t border-surface-border p-4">
        <Link
          to={ROUTE_PATHS.HOME}
          onClick={() => onCloseMobile?.()}
          className="flex items-center gap-2.5 rounded-lg px-3 py-2 text-sm font-medium text-slate-600 transition-colors hover:bg-surface-warm hover:text-brand-800 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-brand-600 focus-visible:ring-offset-1"
        >
          <Home className="h-4 w-4" aria-hidden="true" />
          <span>Back to Landing Page</span>
        </Link>
      </div>
    </aside>
  );
}
