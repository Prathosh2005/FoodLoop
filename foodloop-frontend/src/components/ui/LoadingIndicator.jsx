import { Loader2 } from 'lucide-react';
import { cn } from '../../utils/cn';

export function LoadingIndicator({ label = 'Loading...', size = 'md', className = '' }) {
  const iconSizes = {
    sm: 'h-4 w-4',
    md: 'h-6 w-6',
    lg: 'h-8 w-8',
  };

  return (
    <div
      className={cn('inline-flex items-center gap-2.5 text-sm font-medium text-brand-800', className)}
      role="status"
      aria-live="polite"
    >
      <Loader2
        className={cn('shrink-0 animate-spin text-current', iconSizes[size] || iconSizes.md)}
        aria-hidden="true"
      />
      {label && <span>{label}</span>}
    </div>
  );
}
