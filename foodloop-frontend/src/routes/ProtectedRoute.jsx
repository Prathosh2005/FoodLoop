import { Navigate, Outlet, useLocation } from 'react-router-dom';
import { ThemeBackground } from '../components/layout/ThemeBackground';
import { Card } from '../components/ui/Card';
import { LoadingIndicator } from '../components/ui/LoadingIndicator';
import { ROUTE_PATHS } from '../constants/routes';
import { useAuth } from '../hooks/useAuth';
import { ROUTE_ACCESS, evaluateRouteAccess, resolvePostLoginRedirect } from './routeAccess';

/**
 * Route protection boundary evaluating decoupled {@code userRole} and
 * {@code organisationType} restrictions. Waits until auth initialization completes.
 */
export function ProtectedRoute({
  allowedRoles = [],
  allowedOrganisationTypes = [],
  enforceAuth = true,
  children = null,
}) {
  const {
    isAuthenticated,
    isLoading,
    isAuthReady,
    user,
    organisation,
    userRole,
    organisationType,
  } = useAuth();
  const location = useLocation();

  const resolvedUserRole = userRole ?? user?.role ?? null;
  const resolvedOrganisationType = organisationType ?? organisation?.type ?? null;

  const decision = evaluateRouteAccess({
    isAuthenticated,
    isLoading,
    isAuthReady,
    enforceAuth,
    userRole: resolvedUserRole,
    organisationType: resolvedOrganisationType,
    allowedRoles,
    allowedOrganisationTypes,
  });

  if (decision === ROUTE_ACCESS.LOADING) {
    return (
      <div className="relative isolate flex min-h-screen items-center justify-center px-4">
        <ThemeBackground variant="dashboard" />
        <Card padding="lg" className="shadow-elevated">
          <LoadingIndicator label="Verifying workspace access..." />
        </Card>
      </div>
    );
  }

  if (decision === ROUTE_ACCESS.UNAUTHENTICATED) {
    return <Navigate to={ROUTE_PATHS.LOGIN} state={{ from: location }} replace />;
  }

  if (decision === ROUTE_ACCESS.UNAUTHORIZED) {
    return <Navigate to={ROUTE_PATHS.UNAUTHORIZED} replace />;
  }

  return children || <Outlet />;
}

/**
 * Redirects already-authenticated users away from guest-only pages (/login, /register)
 * to their appropriate workspace without creating redirect loops.
 */
export function PublicOnlyRoute({ children = null }) {
  const { isAuthenticated, isAuthReady, user, organisation, userRole, organisationType } = useAuth();
  const location = useLocation();

  if (!isAuthReady) {
    return (
      <div className="flex min-h-[40vh] items-center justify-center px-4">
        <Card padding="lg" className="shadow-elevated">
          <LoadingIndicator label="Checking session..." />
        </Card>
      </div>
    );
  }

  if (isAuthenticated) {
    const destination = resolvePostLoginRedirect({
      fromLocation: location.state?.from,
      userRole: userRole ?? user?.role ?? null,
      organisationType: organisationType ?? organisation?.type ?? null,
    });
    return <Navigate to={destination} replace />;
  }

  return children || <Outlet />;
}
