import { cn } from '../../utils/cn';

export function PageHeading({
  eyebrow,
  title,
  description,
  actions = null,
  className = '',
}) {
  return (
    <div
      className={cn(
        'flex flex-col gap-4 rounded-2xl border border-surface-border bg-white/90 px-5 py-4 shadow-card backdrop-blur-sm sm:flex-row sm:items-end sm:justify-between sm:px-6 sm:py-5',
        className,
      )}
    >
      <div className="space-y-1.5">
        {eyebrow && (
          <p className="text-xs font-semibold uppercase tracking-wider text-brand-700">
            {eyebrow}
          </p>
        )}
        <h1 className="text-2xl font-bold tracking-tight text-slate-900 sm:text-3xl">{title}</h1>
        {description && <p className="max-w-2xl text-sm text-slate-600 sm:text-base">{description}</p>}
      </div>
      {actions && <div className="flex flex-wrap items-center gap-3">{actions}</div>}
    </div>
  );
}
