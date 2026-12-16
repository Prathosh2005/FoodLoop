import { Suspense, lazy } from 'react';
import { Navigate, Route, Routes } from 'react-router-dom';
import { ThemeBackground } from '../components/layout/ThemeBackground';
import { Card } from '../components/ui/Card';
import { LoadingIndicator } from '../components/ui/LoadingIndicator';
import { ORGANISATION_TYPES, USER_ROLES } from '../constants/apiConfig';
import { ROUTE_PATHS } from '../constants/routes';
import { DashboardLayout } from '../layouts/DashboardLayout';
import { PublicLayout } from '../layouts/PublicLayout';
import { ProtectedRoute, PublicOnlyRoute } from './ProtectedRoute';

const LandingPage = lazy(() =>
  import('../pages/shared/LandingPage').then((m) => ({ default: m.LandingPage })),
);
const LoginPage = lazy(() =>
  import('../pages/auth/LoginPage').then((m) => ({ default: m.LoginPage })),
);
const RegisterPage = lazy(() =>
  import('../pages/auth/RegisterPage').then((m) => ({ default: m.RegisterPage })),
);
const ProviderDashboardPage = lazy(() =>
  import('../pages/provider/ProviderDashboardPage').then((m) => ({
    default: m.ProviderDashboardPage,
  })),
);
const NgoDashboardPage = lazy(() =>
  import('../pages/ngo/NgoDashboardPage').then((m) => ({ default: m.NgoDashboardPage })),
);
const AdminDashboardPage = lazy(() =>
  import('../pages/admin/AdminDashboardPage').then((m) => ({
    default: m.AdminDashboardPage,
  })),
);
const NotFoundPage = lazy(() =>
  import('../pages/shared/NotFoundPage').then((m) => ({ default: m.NotFoundPage })),
);
const UnauthorizedPage = lazy(() =>
  import('../pages/shared/UnauthorizedPage').then((m) => ({
    default: m.UnauthorizedPage,
  })),
);

function RouteLoadingFallback() {
  return (
    <div className="relative isolate flex min-h-screen items-center justify-center px-4">
      <ThemeBackground variant="public" />
      <Card padding="lg" className="shadow-elevated">
        <LoadingIndicator label="Loading page..." />
      </Card>
    </div>
  );
}

export function AppRoutes() {
  return (
    <Suspense fallback={<RouteLoadingFallback />}>
      <Routes>
        <Route element={<PublicLayout />}>
          <Route path={ROUTE_PATHS.HOME} element={<LandingPage />} />
          <Route path={ROUTE_PATHS.UNAUTHORIZED} element={<UnauthorizedPage />} />

          <Route element={<PublicOnlyRoute />}>
            <Route path={ROUTE_PATHS.LOGIN} element={<LoginPage />} />
            <Route path={ROUTE_PATHS.REGISTER} element={<RegisterPage />} />
          </Route>

          <Route path="*" element={<NotFoundPage />} />
        </Route>

        <Route
          element={
            <ProtectedRoute
              allowedRoles={[USER_ROLES.PLATFORM_ADMIN]}
              enforceAuth={true}
            />
          }
        >
          <Route element={<DashboardLayout workspace="admin" />}>
            <Route path={ROUTE_PATHS.ADMIN_DASHBOARD} element={<AdminDashboardPage />} />
            <Route
              path={ROUTE_PATHS.ADMIN_NOTICE}
              element={<Navigate to={ROUTE_PATHS.ADMIN_DASHBOARD} replace />}
            />
          </Route>
        </Route>

        <Route
          element={
            <ProtectedRoute
              allowedRoles={[USER_ROLES.ORGANIZATION_ADMIN, USER_ROLES.ORGANIZATION_MEMBER]}
              allowedOrganisationTypes={[ORGANISATION_TYPES.PROVIDER]}
              enforceAuth={true}
            />
          }
        >
          <Route element={<DashboardLayout workspace="provider" />}>
            <Route path={ROUTE_PATHS.PROVIDER_DASHBOARD} element={<ProviderDashboardPage />} />
          </Route>
        </Route>

        <Route
          element={
            <ProtectedRoute
              allowedRoles={[USER_ROLES.ORGANIZATION_ADMIN, USER_ROLES.ORGANIZATION_MEMBER]}
              allowedOrganisationTypes={[ORGANISATION_TYPES.NGO]}
              enforceAuth={true}
            />
          }
        >
          <Route element={<DashboardLayout workspace="ngo" />}>
            <Route path={ROUTE_PATHS.NGO_DASHBOARD} element={<NgoDashboardPage />} />
          </Route>
        </Route>
      </Routes>
    </Suspense>
  );
}
