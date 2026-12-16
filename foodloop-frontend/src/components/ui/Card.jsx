import { forwardRef } from 'react';
import { cn } from '../../utils/cn';

export const Card = forwardRef(function Card(
  { children, className = '', padding = 'md', ...props },
  ref,
) {
  const paddingClasses = {
    none: '',
    sm: 'p-4',
    md: 'p-6',
    lg: 'p-8',
  };

  return (
    <div
      ref={ref}
      className={cn(
        'rounded-2xl border border-surface-border bg-white shadow-card',
        paddingClasses[padding] ?? paddingClasses.md,
        className,
      )}
      {...props}
    >
      {children}
    </div>
  );
});
