import { ORGANISATION_TYPES, USER_ROLES } from '../constants/apiConfig.js';
import { ROUTE_PATHS } from '../constants/routes.js';

export const ROUTE_ACCESS = Object.freeze({
  LOADING: 'LOADING',
  ALLOW: 'ALLOW',
  UNAUTHENTICATED: 'UNAUTHENTICATED',
  UNAUTHORIZED: 'UNAUTHORIZED',
});

/**
 * Evaluates whether an authenticated or pending session may access a protected route
 * using decoupled {@code userRole} and {@code organisationType} restrictions.
 */
export function evaluateRouteAccess({
  isAuthenticated = false,
  isLoading = false,
  isAuthReady = false,
  enforceAuth = false,
  userRole = null,
  organisationType = null,
  allowedRoles = [],
  allowedOrganisationTypes = [],
}) {
  if (!enforceAuth) {
    return ROUTE_ACCESS.ALLOW;
  }

  if (isLoading || !isAuthReady) {
    return ROUTE_ACCESS.LOADING;
  }

  if (!isAuthenticated) {
    return ROUTE_ACCESS.UNAUTHENTICATED;
  }

  if (allowedOrganisationTypes.length > 0) {
    if (userRole === USER_ROLES.PLATFORM_ADMIN) {
      return ROUTE_ACCESS.UNAUTHORIZED;
    }

    if (!organisationType || !allowedOrganisationTypes.includes(organisationType)) {
      return ROUTE_ACCESS.UNAUTHORIZED;
    }
  }

  if (allowedRoles.length > 0 && (!userRole || !allowedRoles.includes(userRole))) {
    return ROUTE_ACCESS.UNAUTHORIZED;
  }

  return ROUTE_ACCESS.ALLOW;
}

/**
 * Resolves the authenticated home route for a given userRole + organisationType.
 */
export function getDefaultDashboardRoute({ userRole = null, organisationType = null } = {}) {
  if (organisationType === ORGANISATION_TYPES.PROVIDER) {
    return ROUTE_PATHS.PROVIDER_DASHBOARD;
  }
  if (organisationType === ORGANISATION_TYPES.NGO) {
    return ROUTE_PATHS.NGO_DASHBOARD;
  }
  if (userRole === USER_ROLES.PLATFORM_ADMIN) {
    return ROUTE_PATHS.ADMIN_DASHBOARD;
  }
  return ROUTE_PATHS.UNAUTHORIZED;
}

/**
 * Validates any saved redirect location after login so external URLs or incompatible
 * organisation/admin routes are never honored.
 */
export function resolvePostLoginRedirect({
  fromLocation = null,
  userRole = null,
  organisationType = null,
} = {}) {
  const defaultRoute = getDefaultDashboardRoute({ userRole, organisationType });
  const rawPathname = typeof fromLocation?.pathname === 'string' ? fromLocation.pathname : '';

  if (
    !rawPathname ||
    !rawPathname.startsWith('/') ||
    rawPathname.startsWith('//') ||
    rawPathname.includes('\\')
  ) {
    return defaultRoute;
  }

  if (rawPathname === ROUTE_PATHS.PROVIDER_DASHBOARD) {
    const canAccess = evaluateRouteAccess({
      isAuthenticated: true,
      isLoading: false,
      isAuthReady: true,
      enforceAuth: true,
      userRole,
      organisationType,
      allowedRoles: [USER_ROLES.ORGANIZATION_ADMIN, USER_ROLES.ORGANIZATION_MEMBER],
      allowedOrganisationTypes: [ORGANISATION_TYPES.PROVIDER],
    });
    return canAccess === ROUTE_ACCESS.ALLOW ? rawPathname : defaultRoute;
  }

  if (rawPathname === ROUTE_PATHS.NGO_DASHBOARD) {
    const canAccess = evaluateRouteAccess({
      isAuthenticated: true,
      isLoading: false,
      isAuthReady: true,
      enforceAuth: true,
      userRole,
      organisationType,
      allowedRoles: [USER_ROLES.ORGANIZATION_ADMIN, USER_ROLES.ORGANIZATION_MEMBER],
      allowedOrganisationTypes: [ORGANISATION_TYPES.NGO],
    });
    return canAccess === ROUTE_ACCESS.ALLOW ? rawPathname : defaultRoute;
  }

  if (
    rawPathname === ROUTE_PATHS.ADMIN_DASHBOARD ||
    rawPathname === ROUTE_PATHS.ADMIN_NOTICE
  ) {
    const canAccess = evaluateRouteAccess({
      isAuthenticated: true,
      isLoading: false,
      isAuthReady: true,
      enforceAuth: true,
      userRole,
      organisationType,
      allowedRoles: [USER_ROLES.PLATFORM_ADMIN],
    });
    return canAccess === ROUTE_ACCESS.ALLOW ? rawPathname : defaultRoute;
  }

  return defaultRoute;
}
