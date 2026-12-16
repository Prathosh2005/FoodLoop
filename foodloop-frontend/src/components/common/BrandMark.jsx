import { Link } from 'react-router-dom';
import { Sprout } from 'lucide-react';
import { ROUTE_PATHS } from '../../constants/routes';
import { cn } from '../../utils/cn';

export function BrandMark({ to = ROUTE_PATHS.HOME, showTagline = false, className = '' }) {
  const content = (
    <span className={cn('inline-flex items-center gap-2.5', className)}>
      <span className="flex h-9 w-9 items-center justify-center rounded-xl bg-brand-700 text-white shadow-sm">
        <Sprout className="h-5 w-5" aria-hidden="true" />
      </span>
      <span className="flex flex-col leading-none">
        <span className="text-lg font-bold tracking-tight text-slate-900">FoodLoop</span>
        {showTagline && (
          <span className="mt-0.5 text-[11px] font-medium text-brand-700">
            Smart Food Rescue
          </span>
        )}
      </span>
    </span>
  );

  if (!to) {
    return content;
  }

  return (
    <Link to={to} className="inline-flex items-center rounded-lg focus-visible:outline-brand-700">
      {content}
    </Link>
  );
}
