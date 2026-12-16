import { ROUTE_PATHS } from '../../constants/routes.js';

export function getSidebarItemsForWorkspace(workspace = 'provider') {
  if (workspace === 'admin') {
    return [
      {
        label: 'Organisation Queue',
        to: `${ROUTE_PATHS.ADMIN_DASHBOARD}?tab=queue`,
        tab: 'queue',
        defaultTab: true,
        iconName: 'ShieldCheck',
      },
      {
        label: 'Notifications',
        to: `${ROUTE_PATHS.ADMIN_DASHBOARD}?tab=notifications`,
        tab: 'notifications',
        iconName: 'Bell',
        isNotifications: true,
      },
    ];
  }

  if (workspace === 'ngo') {
    return [
      {
        label: 'Discover Donations',
        to: `${ROUTE_PATHS.NGO_DASHBOARD}?tab=discover`,
        tab: 'discover',
        defaultTab: true,
        iconName: 'MapPin',
      },
      {
        label: 'My Requests',
        to: `${ROUTE_PATHS.NGO_DASHBOARD}?tab=requests`,
        tab: 'requests',
        iconName: 'ClipboardList',
      },
      {
        label: 'Pickups & QR Scan',
        to: `${ROUTE_PATHS.NGO_DASHBOARD}?tab=pickups`,
        tab: 'pickups',
        iconName: 'Truck',
      },
      {
        label: 'Impact Analytics',
        to: `${ROUTE_PATHS.NGO_DASHBOARD}?tab=analytics`,
        tab: 'analytics',
        iconName: 'BarChart3',
      },
      {
        label: 'Notifications',
        to: `${ROUTE_PATHS.NGO_DASHBOARD}?tab=notifications`,
        tab: 'notifications',
        iconName: 'Bell',
        isNotifications: true,
      },
    ];
  }

  return [
    {
      label: 'Donations & Overview',
      to: `${ROUTE_PATHS.PROVIDER_DASHBOARD}?tab=donations`,
      tab: 'donations',
      defaultTab: true,
      iconName: 'LayoutDashboard',
    },
    {
      label: 'Pickups & QR Verify',
      to: `${ROUTE_PATHS.PROVIDER_DASHBOARD}?tab=pickups`,
      tab: 'pickups',
      iconName: 'Truck',
    },
    {
      label: 'Notifications',
      to: `${ROUTE_PATHS.PROVIDER_DASHBOARD}?tab=notifications`,
      tab: 'notifications',
      iconName: 'Bell',
      isNotifications: true,
    },
  ];
}

export function resolveWorkspaceActiveTab(workspace, search = '') {
  const navItems = getSidebarItemsForWorkspace(workspace);
  const currentTab = new URLSearchParams(search).get('tab');
  const validTabs = new Set(navItems.map((item) => item.tab));
  if (currentTab && validTabs.has(currentTab)) {
    return currentTab;
  }
  return navItems.find((item) => item.defaultTab)?.tab || '';
}
