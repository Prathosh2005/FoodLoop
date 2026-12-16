import { cn } from '../../utils/cn';

const VARIANT_CLASSES = {
  primary:
    'bg-brand-700 text-white hover:bg-brand-800 active:bg-brand-900 border border-transparent shadow-sm',
  secondary:
    'bg-white text-brand-800 border border-brand-200 hover:bg-brand-50 active:bg-brand-100 shadow-sm',
  outline:
    'bg-transparent text-slate-700 border border-surface-border hover:bg-surface-sand active:bg-slate-100',
  ghost:
    'bg-transparent text-slate-700 border border-transparent hover:bg-brand-50 hover:text-brand-800',
  danger:
    'bg-red-700 text-white hover:bg-red-800 active:bg-red-900 border border-transparent shadow-sm',
};

const SIZE_CLASSES = {
  sm: 'px-3.5 py-2 text-sm rounded-lg',
  md: 'px-4 py-2.5 text-sm rounded-lg',
  lg: 'px-6 py-3 text-base rounded-xl',
};

export function Button({
  children,
  type = 'button',
  variant = 'primary',
  size = 'md',
  className = '',
  disabled = false,
  ...props
}) {
  return (
    <button
      type={type}
      disabled={disabled}
      className={cn(
        'inline-flex items-center justify-center gap-2 font-semibold transition-colors duration-150',
        'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-brand-600 focus-visible:ring-offset-2',
        'disabled:opacity-50 disabled:cursor-not-allowed',
        VARIANT_CLASSES[variant] || VARIANT_CLASSES.primary,
        SIZE_CLASSES[size] || SIZE_CLASSES.md,
        className,
      )}
      {...props}
    >
      {children}
    </button>
  );
}
