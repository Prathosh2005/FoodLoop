import { Link } from 'react-router-dom';
import { Compass } from 'lucide-react';
import { Button, Card } from '../../components/ui';
import { ROUTE_PATHS } from '../../constants/routes';

export function NotFoundPage() {
  return (
    <section className="mx-auto max-w-lg px-4 py-20 text-center sm:px-6">
      <Card padding="lg" className="shadow-elevated">
        <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-xl bg-brand-50 text-brand-700">
          <Compass className="h-6 w-6" aria-hidden="true" />
        </div>
        <p className="mt-4 text-xs font-bold uppercase tracking-widest text-brand-700">404</p>
        <h1 className="mt-1 text-2xl font-bold text-slate-900">Page Not Found</h1>
        <p className="mt-2 text-sm text-slate-600">
          The page you requested does not exist or may have moved.
        </p>
        <div className="mt-6 flex justify-center">
          <Link to={ROUTE_PATHS.HOME}>
            <Button variant="primary">Back to Landing Page</Button>
          </Link>
        </div>
      </Card>
    </section>
  );
}
