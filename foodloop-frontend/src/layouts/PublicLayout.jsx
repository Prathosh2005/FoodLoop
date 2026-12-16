import { Outlet } from 'react-router-dom';
import { PublicNavbar } from '../components/layout/PublicNavbar';
import { PublicFooter } from '../components/layout/PublicFooter';
import { ThemeBackground } from '../components/layout/ThemeBackground';

export function PublicLayout() {
  return (
    <div className="relative isolate flex min-h-screen flex-col text-slate-900">
      <ThemeBackground variant="public" />
      <PublicNavbar />
      <main className="flex-1">
        <Outlet />
      </main>
      <PublicFooter />
    </div>
  );
}
