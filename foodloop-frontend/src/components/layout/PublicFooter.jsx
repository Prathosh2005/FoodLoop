import { Link } from 'react-router-dom';
import { BrandMark } from '../common/BrandMark';
import { ROUTE_PATHS } from '../../constants/routes';

export function PublicFooter() {
  return (
    <footer className="border-t border-surface-border bg-white/95 backdrop-blur-sm">
      <div className="mx-auto max-w-7xl px-4 py-12 sm:px-6 lg:px-8">
        <div className="grid gap-8 md:grid-cols-4">
          <div className="space-y-3 md:col-span-2">
            <BrandMark showTagline />
            <p className="max-w-md text-sm leading-relaxed text-slate-600">
              A verified surplus food redistribution platform connecting hospitality, retail, and
              catering providers with charitable NGOs through accountable pickup coordination and
              QR-verified handovers.
            </p>
          </div>

          <div>
            <h2 className="text-xs font-semibold uppercase tracking-wider text-slate-900">
              Platform
            </h2>
            <ul className="mt-3 space-y-2.5 text-sm text-slate-600">
              <li>
                <a href="/#how-it-works" className="hover:text-brand-800">
                  How It Works
                </a>
              </li>
              <li>
                <a href="/#benefits" className="hover:text-brand-800">
                  Benefits
                </a>
              </li>
              <li>
                <Link to={ROUTE_PATHS.PROVIDER_DASHBOARD} className="hover:text-brand-800">
                  Provider Dashboard
                </Link>
              </li>
              <li>
                <Link to={ROUTE_PATHS.NGO_DASHBOARD} className="hover:text-brand-800">
                  NGO Dashboard
                </Link>
              </li>
            </ul>
          </div>

          <div>
            <h2 className="text-xs font-semibold uppercase tracking-wider text-slate-900">
              Account Access
            </h2>
            <ul className="mt-3 space-y-2.5 text-sm text-slate-600">
              <li>
                <Link to={ROUTE_PATHS.LOGIN} className="hover:text-brand-800">
                  Sign In
                </Link>
              </li>
              <li>
                <Link to={ROUTE_PATHS.REGISTER} className="hover:text-brand-800">
                  Register Organisation
                </Link>
              </li>
            </ul>
          </div>
        </div>

        <div className="mt-10 flex flex-col items-start justify-between gap-4 border-t border-surface-border pt-6 text-xs text-slate-500 sm:flex-row sm:items-center">
          <p>&copy; {new Date().getFullYear()} FoodLoop. Surplus food rescue &amp; redistribution.</p>
          <p>Built for verified food providers and charitable NGOs.</p>
        </div>
      </div>
    </footer>
  );
}
