import { useState } from 'react';
import { Link, NavLink } from 'react-router-dom';
import { LayoutDashboard, LogOut, Menu, X } from 'lucide-react';
import { BrandMark } from '../common/BrandMark';
import { Button } from '../ui/Button';
import { ROUTE_PATHS } from '../../constants/routes';
import { useAuth } from '../../hooks/useAuth';
import { getDefaultDashboardRoute } from '../../routes/routeAccess';

export function PublicNavbar() {
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);
  const { isAuthenticated, user, userRole, organisationType, logout } = useAuth();

  const workspaceRoute = getDefaultDashboardRoute({ userRole, organisationType });

  const navLinkClass = ({ isActive }) =>
    isActive
      ? 'rounded px-1 text-sm font-semibold text-brand-800 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-brand-600 focus-visible:ring-offset-2'
      : 'rounded px-1 text-sm font-medium text-slate-600 transition-colors hover:text-brand-800 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-brand-600 focus-visible:ring-offset-2';

  return (
    <header className="sticky top-0 z-40 border-b border-surface-border bg-white/95 backdrop-blur-sm">
      <div className="mx-auto flex h-16 max-w-7xl items-center justify-between px-4 sm:px-6 lg:px-8">
        <BrandMark showTagline />

        <nav className="hidden items-center gap-7 md:flex" aria-label="Primary navigation">
          <a
            href="/#how-it-works"
            className="text-sm font-medium text-slate-600 transition-colors hover:text-brand-800"
          >
            How It Works
          </a>
          <a
            href="/#benefits"
            className="text-sm font-medium text-slate-600 transition-colors hover:text-brand-800"
          >
            Benefits
          </a>
          <NavLink to={ROUTE_PATHS.PROVIDER_DASHBOARD} className={navLinkClass}>
            For Providers
          </NavLink>
          <NavLink to={ROUTE_PATHS.NGO_DASHBOARD} className={navLinkClass}>
            For NGOs
          </NavLink>
        </nav>

        <div className="hidden items-center gap-3 md:flex">
          {isAuthenticated ? (
            <>
              <span className="text-xs font-medium text-slate-600">
                {user?.fullName || user?.email}
              </span>
              <Link to={workspaceRoute}>
                <Button variant="secondary" size="sm">
                  <LayoutDashboard className="h-4 w-4" aria-hidden="true" />
                  <span>Workspace</span>
                </Button>
              </Link>
              <Button variant="outline" size="sm" onClick={() => logout(ROUTE_PATHS.LOGIN)}>
                <LogOut className="h-4 w-4" aria-hidden="true" />
                <span>Sign Out</span>
              </Button>
            </>
          ) : (
            <>
              <Link to={ROUTE_PATHS.LOGIN}>
                <Button variant="ghost" size="sm">
                  Sign In
                </Button>
              </Link>
              <Link to={ROUTE_PATHS.REGISTER}>
                <Button variant="primary" size="sm">
                  Register Organisation
                </Button>
              </Link>
            </>
          )}
        </div>

        <button
          type="button"
          className="inline-flex items-center justify-center rounded-lg p-2 text-slate-700 hover:bg-brand-50 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-brand-600 md:hidden"
          onClick={() => setMobileMenuOpen((prev) => !prev)}
          aria-expanded={mobileMenuOpen}
          aria-label={mobileMenuOpen ? 'Close navigation menu' : 'Open navigation menu'}
        >
          {mobileMenuOpen ? <X className="h-5 w-5" /> : <Menu className="h-5 w-5" />}
        </button>
      </div>

      {mobileMenuOpen && (
        <div className="border-t border-surface-border bg-white px-4 py-4 md:hidden">
          <nav className="flex flex-col gap-3" aria-label="Mobile navigation">
            <a
              href="/#how-it-works"
              onClick={() => setMobileMenuOpen(false)}
              className="rounded-lg px-3 py-2 text-sm font-medium text-slate-700 hover:bg-brand-50"
            >
              How It Works
            </a>
            <a
              href="/#benefits"
              onClick={() => setMobileMenuOpen(false)}
              className="rounded-lg px-3 py-2 text-sm font-medium text-slate-700 hover:bg-brand-50"
            >
              Benefits
            </a>
            <Link
              to={ROUTE_PATHS.PROVIDER_DASHBOARD}
              onClick={() => setMobileMenuOpen(false)}
              className="rounded-lg px-3 py-2 text-sm font-medium text-slate-700 hover:bg-brand-50"
            >
              Provider Workspace
            </Link>
            <Link
              to={ROUTE_PATHS.NGO_DASHBOARD}
              onClick={() => setMobileMenuOpen(false)}
              className="rounded-lg px-3 py-2 text-sm font-medium text-slate-700 hover:bg-brand-50"
            >
              NGO Workspace
            </Link>
            <div className="mt-2 flex flex-col gap-2 border-t border-surface-border pt-3">
              {isAuthenticated ? (
                <>
                  <Link to={workspaceRoute} onClick={() => setMobileMenuOpen(false)}>
                    <Button variant="secondary" className="w-full">
                      Go to Workspace
                    </Button>
                  </Link>
                  <Button
                    variant="outline"
                    className="w-full"
                    onClick={() => {
                      setMobileMenuOpen(false);
                      logout(ROUTE_PATHS.LOGIN);
                    }}
                  >
                    Sign Out
                  </Button>
                </>
              ) : (
                <>
                  <Link to={ROUTE_PATHS.LOGIN} onClick={() => setMobileMenuOpen(false)}>
                    <Button variant="secondary" className="w-full">
                      Sign In
                    </Button>
                  </Link>
                  <Link to={ROUTE_PATHS.REGISTER} onClick={() => setMobileMenuOpen(false)}>
                    <Button variant="primary" className="w-full">
                      Register Organisation
                    </Button>
                  </Link>
                </>
              )}
            </div>
          </nav>
        </div>
      )}
    </header>
  );
}
