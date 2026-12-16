import freshHarvestAmbient from '../../assets/backgrounds/fresh-harvest-ambient.jpg';
import { cn } from '../../utils/cn';

const VARIANT_CONFIG = Object.freeze({
  public: {
    imageClassName: 'scale-[1.02] opacity-75 sm:opacity-80',
    scrimStyle: {
      background: [
        'radial-gradient(ellipse 78% 72% at 50% 42%, rgba(250, 249, 245, 0.90) 0%, rgba(250, 249, 245, 0.72) 56%, rgba(241, 248, 244, 0.44) 100%)',
        'linear-gradient(180deg, rgba(255, 255, 255, 0.56) 0%, rgba(250, 249, 245, 0.25) 36%, rgba(243, 241, 234, 0.50) 100%)',
      ].join(', '),
    },
  },
  dashboard: {
    imageClassName: 'scale-[1.03] opacity-55 sm:opacity-65',
    scrimStyle: {
      background: [
        'radial-gradient(ellipse 84% 78% at 54% 44%, rgba(250, 249, 245, 0.94) 0%, rgba(250, 249, 245, 0.84) 60%, rgba(220, 238, 227, 0.54) 100%)',
        'linear-gradient(180deg, rgba(255, 255, 255, 0.65) 0%, rgba(250, 249, 245, 0.35) 32%, rgba(243, 241, 234, 0.52) 100%)',
      ].join(', '),
    },
  },
});

/**
 * Reusable non-interactive backdrop displaying subtle, edge-framed produce and
 * eco-packaging imagery softened by warm cream and pale-sage readability overlays.
 */
export function ThemeBackground({ variant = 'dashboard', className = '' }) {
  const config = VARIANT_CONFIG[variant] || VARIANT_CONFIG.dashboard;

  return (
    <div
      aria-hidden="true"
      className={cn(
        'pointer-events-none fixed inset-0 -z-10 overflow-hidden select-none bg-surface-warm',
        className,
      )}
    >
      <div
        className={cn(
          'absolute inset-0 bg-cover bg-center bg-no-repeat transition-opacity duration-300',
          config.imageClassName,
        )}
        style={{ backgroundImage: `url(${freshHarvestAmbient})` }}
      />

      <div className="absolute inset-0" style={config.scrimStyle} />

      <div className="absolute -right-24 -top-24 h-80 w-80 rounded-full bg-brand-100/40 blur-3xl" />
      <div className="absolute -bottom-24 -left-24 h-80 w-80 rounded-full bg-surface-sand/65 blur-3xl" />
    </div>
  );
}
