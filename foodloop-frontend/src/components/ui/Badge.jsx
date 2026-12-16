import { cn } from '../../utils/cn';

const BADGE_VARIANTS = {
  brand: 'bg-brand-50 text-brand-800 border-brand-200',
  neutral: 'bg-surface-sand text-slate-700 border-surface-border',
  success: 'bg-emerald-50 text-emerald-800 border-emerald-200',
  warning: 'bg-amber-50 text-amber-800 border-amber-200',
  danger: 'bg-red-50 text-red-800 border-red-200',
};

export function Badge({ children, variant = 'brand', className = '' }) {
  return (
    <span
      className={cn(
        'inline-flex items-center gap-1.5 rounded-full border px-3 py-1 text-xs font-semibold tracking-wide',
        BADGE_VARIANTS[variant] || BADGE_VARIANTS.brand,
        className,
      )}
    >
      {children}
    </span>
  );
}
