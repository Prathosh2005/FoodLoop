import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import test from 'node:test';
import { ORGANISATION_TYPES, USER_ROLES } from '../constants/apiConfig.js';
import { ROUTE_PATHS } from '../constants/routes.js';
import {
  ROUTE_ACCESS,
  evaluateRouteAccess,
  getDefaultDashboardRoute,
  resolvePostLoginRedirect,
} from './routeAccess.js';

const PROVIDER_DASHBOARD_GUARD = {
  allowedRoles: [USER_ROLES.ORGANIZATION_ADMIN, USER_ROLES.ORGANIZATION_MEMBER],
  allowedOrganisationTypes: [ORGANISATION_TYPES.PROVIDER],
};

const NGO_DASHBOARD_GUARD = {
  allowedRoles: [USER_ROLES.ORGANIZATION_ADMIN, USER_ROLES.ORGANIZATION_MEMBER],
  allowedOrganisationTypes: [ORGANISATION_TYPES.NGO],
};

const ADMIN_NOTICE_GUARD = {
  allowedRoles: [USER_ROLES.PLATFORM_ADMIN],
  allowedOrganisationTypes: [],
};

test('USER_ROLES and ORGANISATION_TYPES match backend domain enums', () => {
  assert.deepEqual(USER_ROLES, {
    PLATFORM_ADMIN: 'PLATFORM_ADMIN',
    ORGANIZATION_ADMIN: 'ORGANIZATION_ADMIN',
    ORGANIZATION_MEMBER: 'ORGANIZATION_MEMBER',
  });
  assert.equal('PROVIDER' in USER_ROLES, false);
  assert.equal('NGO' in USER_ROLES, false);

  assert.deepEqual(ORGANISATION_TYPES, {
    PROVIDER: 'PROVIDER',
    NGO: 'NGO',
  });
});

test('access matrix enforces decoupled userRole and organisationType across all 6 combinations and admin notice', () => {
  const matrix = [
    {
      userRole: USER_ROLES.ORGANIZATION_ADMIN,
      organisationType: ORGANISATION_TYPES.PROVIDER,
      expectedProvider: ROUTE_ACCESS.ALLOW,
      expectedNgo: ROUTE_ACCESS.UNAUTHORIZED,
      expectedAdmin: ROUTE_ACCESS.UNAUTHORIZED,
    },
    {
      userRole: USER_ROLES.ORGANIZATION_MEMBER,
      organisationType: ORGANISATION_TYPES.PROVIDER,
      expectedProvider: ROUTE_ACCESS.ALLOW,
      expectedNgo: ROUTE_ACCESS.UNAUTHORIZED,
      expectedAdmin: ROUTE_ACCESS.UNAUTHORIZED,
    },
    {
      userRole: USER_ROLES.ORGANIZATION_ADMIN,
      organisationType: ORGANISATION_TYPES.NGO,
      expectedProvider: ROUTE_ACCESS.UNAUTHORIZED,
      expectedNgo: ROUTE_ACCESS.ALLOW,
      expectedAdmin: ROUTE_ACCESS.UNAUTHORIZED,
    },
    {
      userRole: USER_ROLES.ORGANIZATION_MEMBER,
      organisationType: ORGANISATION_TYPES.NGO,
      expectedProvider: ROUTE_ACCESS.UNAUTHORIZED,
      expectedNgo: ROUTE_ACCESS.ALLOW,
      expectedAdmin: ROUTE_ACCESS.UNAUTHORIZED,
    },
    {
      userRole: USER_ROLES.PLATFORM_ADMIN,
      organisationType: null,
      expectedProvider: ROUTE_ACCESS.UNAUTHORIZED,
      expectedNgo: ROUTE_ACCESS.UNAUTHORIZED,
      expectedAdmin: ROUTE_ACCESS.ALLOW,
    },
    {
      userRole: USER_ROLES.ORGANIZATION_ADMIN,
      organisationType: null,
      expectedProvider: ROUTE_ACCESS.UNAUTHORIZED,
      expectedNgo: ROUTE_ACCESS.UNAUTHORIZED,
      expectedAdmin: ROUTE_ACCESS.UNAUTHORIZED,
    },
  ];

  for (const row of matrix) {
    assert.equal(
      evaluateRouteAccess({
        isAuthenticated: true,
        isLoading: false,
        isAuthReady: true,
        enforceAuth: true,
        userRole: row.userRole,
        organisationType: row.organisationType,
        ...PROVIDER_DASHBOARD_GUARD,
      }),
      row.expectedProvider,
    );

    assert.equal(
      evaluateRouteAccess({
        isAuthenticated: true,
        isLoading: false,
        isAuthReady: true,
        enforceAuth: true,
        userRole: row.userRole,
        organisationType: row.organisationType,
        ...NGO_DASHBOARD_GUARD,
      }),
      row.expectedNgo,
    );

    assert.equal(
      evaluateRouteAccess({
        isAuthenticated: true,
        isLoading: false,
        isAuthReady: true,
        enforceAuth: true,
        userRole: row.userRole,
        organisationType: row.organisationType,
        ...ADMIN_NOTICE_GUARD,
      }),
      row.expectedAdmin,
    );
  }
});

test('PLATFORM_ADMIN is denied on organisation routes even without allowedRoles filter', () => {
  const result = evaluateRouteAccess({
    isAuthenticated: true,
    isLoading: false,
    isAuthReady: true,
    enforceAuth: true,
    userRole: USER_ROLES.PLATFORM_ADMIN,
    organisationType: ORGANISATION_TYPES.PROVIDER,
    allowedRoles: [],
    allowedOrganisationTypes: [ORGANISATION_TYPES.PROVIDER],
  });
  assert.equal(result, ROUTE_ACCESS.UNAUTHORIZED);
});

test('loading or uninitialized auth state waits without premature redirect', () => {
  assert.equal(
    evaluateRouteAccess({
      isAuthenticated: false,
      isLoading: true,
      isAuthReady: true,
      enforceAuth: true,
      ...PROVIDER_DASHBOARD_GUARD,
    }),
    ROUTE_ACCESS.LOADING,
  );

  assert.equal(
    evaluateRouteAccess({
      isAuthenticated: false,
      isLoading: false,
      isAuthReady: false,
      enforceAuth: true,
      ...NGO_DASHBOARD_GUARD,
    }),
    ROUTE_ACCESS.LOADING,
  );

  assert.equal(
    evaluateRouteAccess({
      isAuthenticated: false,
      isLoading: false,
      isAuthReady: true,
      enforceAuth: true,
      ...PROVIDER_DASHBOARD_GUARD,
    }),
    ROUTE_ACCESS.UNAUTHENTICATED,
  );
});

test('post-login redirect routing honors compatible saved paths and blocks external or mismatched redirects', () => {
  assert.equal(
    getDefaultDashboardRoute({
      userRole: USER_ROLES.ORGANIZATION_ADMIN,
      organisationType: ORGANISATION_TYPES.PROVIDER,
    }),
    ROUTE_PATHS.PROVIDER_DASHBOARD,
  );
  assert.equal(
    getDefaultDashboardRoute({
      userRole: USER_ROLES.ORGANIZATION_MEMBER,
      organisationType: ORGANISATION_TYPES.NGO,
    }),
    ROUTE_PATHS.NGO_DASHBOARD,
  );
  assert.equal(
    getDefaultDashboardRoute({
      userRole: USER_ROLES.PLATFORM_ADMIN,
      organisationType: null,
    }),
    ROUTE_PATHS.ADMIN_DASHBOARD,
  );

  // Compatible ADMIN_DASHBOARD and legacy ADMIN_NOTICE redirect honored only for PLATFORM_ADMIN
  assert.equal(
    resolvePostLoginRedirect({
      fromLocation: { pathname: ROUTE_PATHS.ADMIN_DASHBOARD },
      userRole: USER_ROLES.PLATFORM_ADMIN,
      organisationType: null,
    }),
    ROUTE_PATHS.ADMIN_DASHBOARD,
  );
  assert.equal(
    resolvePostLoginRedirect({
      fromLocation: { pathname: ROUTE_PATHS.ADMIN_NOTICE },
      userRole: USER_ROLES.PLATFORM_ADMIN,
      organisationType: null,
    }),
    ROUTE_PATHS.ADMIN_NOTICE,
  );
  assert.equal(
    resolvePostLoginRedirect({
      fromLocation: { pathname: ROUTE_PATHS.ADMIN_DASHBOARD },
      userRole: USER_ROLES.ORGANIZATION_ADMIN,
      organisationType: ORGANISATION_TYPES.PROVIDER,
    }),
    ROUTE_PATHS.PROVIDER_DASHBOARD,
  );

  // External redirect rejected
  assert.equal(
    resolvePostLoginRedirect({
      fromLocation: { pathname: '//evil.example.com' },
      userRole: USER_ROLES.ORGANIZATION_ADMIN,
      organisationType: ORGANISATION_TYPES.PROVIDER,
    }),
    ROUTE_PATHS.PROVIDER_DASHBOARD,
  );

  // Incompatible NGO path ignored for Provider user
  assert.equal(
    resolvePostLoginRedirect({
      fromLocation: { pathname: ROUTE_PATHS.NGO_DASHBOARD },
      userRole: USER_ROLES.ORGANIZATION_ADMIN,
      organisationType: ORGANISATION_TYPES.PROVIDER,
    }),
    ROUTE_PATHS.PROVIDER_DASHBOARD,
  );

  // Compatible saved path respected
  assert.equal(
    resolvePostLoginRedirect({
      fromLocation: { pathname: ROUTE_PATHS.NGO_DASHBOARD },
      userRole: USER_ROLES.ORGANIZATION_MEMBER,
      organisationType: ORGANISATION_TYPES.NGO,
    }),
    ROUTE_PATHS.NGO_DASHBOARD,
  );
});

test('AppRoutes enforces authentication on dashboards and admin notice with AuthContext exposing full API', () => {
  const srcDir = path.resolve(import.meta.dirname, '..');
  const appRoutesSource = fs.readFileSync(path.join(srcDir, 'routes', 'AppRoutes.jsx'), 'utf8');
  assert.equal(appRoutesSource.includes('USER_ROLES.PROVIDER'), false);
  assert.equal(appRoutesSource.includes('USER_ROLES.NGO'), false);
  assert.equal(appRoutesSource.includes('enforceAuth={false}'), false);
  assert.match(appRoutesSource, /enforceAuth=\{true\}/);
  assert.match(appRoutesSource, /ORGANISATION_TYPES\.PROVIDER/);
  assert.match(appRoutesSource, /ORGANISATION_TYPES\.NGO/);
  assert.match(appRoutesSource, /PublicOnlyRoute/);
  assert.match(appRoutesSource, /ADMIN_DASHBOARD/);
  assert.match(appRoutesSource, /ADMIN_NOTICE/);
  assert.match(appRoutesSource, /AdminDashboardPage/);

  const sidebarSource = fs.readFileSync(path.join(srcDir, 'components', 'layout', 'DashboardSidebar.jsx'), 'utf8');
  const sidebarNavUtilsSource = fs.readFileSync(path.join(srcDir, 'components', 'layout', 'dashboardNavigationUtils.js'), 'utf8');
  assert.match(sidebarSource, /getSidebarItemsForWorkspace/);
  assert.match(sidebarNavUtilsSource, /ADMIN_DASHBOARD/);

  const authContextSource = fs.readFileSync(path.join(srcDir, 'context', 'AuthContext.jsx'), 'utf8');
  for (const field of [
    'user:',
    'organisation:',
    'userRole:',
    'organisationType:',
    'organisationVerificationStatus:',
    'reviewReason:',
    'isAuthenticated:',
    'isLoading,',
    'isAuthReady,',
    'login,',
    'register,',
    'logout,',
    'refreshSession,',
  ]) {
    assert.equal(authContextSource.includes(field), true, `Missing AuthContext export: ${field}`);
  }
});
