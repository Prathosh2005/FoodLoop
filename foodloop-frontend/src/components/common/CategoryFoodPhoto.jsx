import { getFoodCategoryMedia } from '../../constants/foodMedia';
import { cn } from '../../utils/cn';

/**
 * Displays a consistent local category illustration thumbnail for a food donation.
 * Marked clearly as a category visual rather than a provider-uploaded batch photo.
 */
export function CategoryFoodPhoto({
  foodCategory,
  aspectClass = 'aspect-[4/3]',
  className = '',
  showBadge = true,
  compact = false,
}) {
  const media = getFoodCategoryMedia(foodCategory);

  return (
    <div
      className={cn(
        'relative overflow-hidden rounded-xl border border-surface-border bg-surface-sand shadow-sm',
        aspectClass,
        className,
      )}
    >
      <img
        src={media.src}
        alt={media.alt}
        loading="lazy"
        decoding="async"
        className="h-full w-full object-cover object-center"
      />
      <div
        aria-hidden="true"
        className="pointer-events-none absolute inset-x-0 bottom-0 h-12 bg-gradient-to-t from-slate-900/35 via-slate-900/10 to-transparent"
      />
      {showBadge && (
        <span
          className={cn(
            'absolute bottom-2 left-2 inline-flex items-center rounded-md border border-white/70 bg-white/95 font-semibold text-slate-800 shadow-sm',
            compact ? 'px-1.5 py-0.5 text-[10px]' : 'px-2 py-0.5 text-[11px]',
          )}
        >
          {compact ? 'Category Visual' : `${media.label} · Sample`}
        </span>
      )}
    </div>
  );
}
