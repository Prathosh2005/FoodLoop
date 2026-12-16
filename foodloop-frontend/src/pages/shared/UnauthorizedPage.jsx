import { Link } from 'react-router-dom';
import { ShieldAlert } from 'lucide-react';
import { Button, Card } from '../../components/ui';
import { ROUTE_PATHS } from '../../constants/routes';

export function UnauthorizedPage() {
  return (
    <section className="mx-auto max-w-lg px-4 py-20 text-center sm:px-6">
      <Card padding="lg" className="shadow-elevated">
        <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-xl bg-amber-50 text-amber-700">
          <ShieldAlert className="h-6 w-6" aria-hidden="true" />
        </div>
        <h1 className="mt-4 text-2xl font-bold text-slate-900">Access Restricted</h1>
        <p className="mt-2 text-sm text-slate-600">
          Your organisation role does not have permission to view this workspace.
        </p>
        <div className="mt-6 flex flex-wrap justify-center gap-3">
          <Link to={ROUTE_PATHS.HOME}>
            <Button variant="primary">Return Home</Button>
          </Link>
          <Link to={ROUTE_PATHS.LOGIN}>
            <Button variant="secondary">Sign In</Button>
          </Link>
        </div>
      </Card>
    </section>
  );
}
