import { Building2, CalendarClock, Eye, MapPin, ShieldCheck } from 'lucide-react';
import {
  formatDisplayDateTime,
  getFoodCategoryLabel,
  getQuantityUnitLabel,
} from '../../utils/donationUtils';
import { CategoryFoodPhoto } from '../common/CategoryFoodPhoto';
import { Button, Card } from '../ui';
import { DonationStatusBadge } from '../provider/DonationStatusBadge';

export function DiscoveryDonationCard({ donation, onViewDetails }) {
  return (
    <Card padding="md" className="flex h-full flex-col justify-between gap-4 transition-shadow hover:shadow-elevated">
      <div className="space-y-3">
        <CategoryFoodPhoto
          foodCategory={donation.foodCategory}
          aspectClass="aspect-[16/10]"
        />
        <div className="flex flex-wrap items-start justify-between gap-2">
          <div className="min-w-0 space-y-1">
            <h3 className="text-base font-bold text-slate-900">{donation.title}</h3>
            <p className="inline-flex items-center gap-1.5 text-xs font-medium text-slate-600">
              <Building2 className="h-3.5 w-3.5 shrink-0 text-brand-700" aria-hidden="true" />
              <span>{donation.providerOrganisationName || 'Verified Provider'}</span>
            </p>
          </div>
          <DonationStatusBadge status={donation.status} />
        </div>

        {donation.description && (
          <p className="line-clamp-2 text-xs leading-relaxed text-slate-600">
            {donation.description}
          </p>
        )}

        <dl className="grid grid-cols-2 gap-2.5 rounded-xl bg-surface-warm p-3 text-xs">
          <div>
            <dt className="font-semibold uppercase tracking-wider text-slate-500">Category</dt>
            <dd className="mt-0.5 font-medium text-slate-900">
              {getFoodCategoryLabel(donation.foodCategory)}
            </dd>
          </div>
          <div>
            <dt className="font-semibold uppercase tracking-wider text-slate-500">
              {donation.remainingQuantity !== undefined && donation.remainingQuantity !== null
                ? 'Remaining Quantity'
                : 'Total Donation Quantity'}
            </dt>
            <dd className="mt-0.5 font-bold text-brand-800">
              {donation.remainingQuantity !== undefined && donation.remainingQuantity !== null
                ? donation.remainingQuantity
                : donation.quantity}{' '}
              {getQuantityUnitLabel(donation.quantityUnit)}
            </dd>
            {donation.remainingQuantity !== undefined && donation.remainingQuantity !== null && (
              <dd className="text-[11px] text-slate-500">
                of {donation.quantity} {getQuantityUnitLabel(donation.quantityUnit)} total
              </dd>
            )}
          </div>
          <div>
            <dt className="font-semibold uppercase tracking-wider text-slate-500">Prepared At</dt>
            <dd className="mt-0.5 font-medium text-slate-800">
              {formatDisplayDateTime(donation.preparedAt)}
            </dd>
          </div>
          <div>
            <dt className="font-semibold uppercase tracking-wider text-slate-500">
              Collect Before
            </dt>
            <dd className="mt-0.5 inline-flex items-center gap-1 font-medium text-slate-900">
              <CalendarClock className="h-3.5 w-3.5 shrink-0 text-brand-700" aria-hidden="true" />
              <span>{formatDisplayDateTime(donation.availableUntil)}</span>
            </dd>
          </div>
        </dl>

        <div className="space-y-1.5 text-xs text-slate-600">
          <p className="flex items-start gap-1.5">
            <MapPin className="mt-0.5 h-3.5 w-3.5 shrink-0 text-brand-700" aria-hidden="true" />
            <span className="line-clamp-2">{donation.pickupAddress}</span>
          </p>
          <p className="flex items-center gap-1.5 text-slate-700">
            <ShieldCheck className="h-3.5 w-3.5 shrink-0 text-emerald-700" aria-hidden="true" />
            <span>
              {donation.foodSafetyConfirmed
                ? 'Provider self-confirmed food safety checklist'
                : 'Provider food safety confirmation not recorded'}
            </span>
          </p>
        </div>
      </div>

      <div className="flex items-center justify-end border-t border-surface-border pt-3">
        <Button variant="primary" size="sm" onClick={() => onViewDetails(donation.id)}>
          <Eye className="h-3.5 w-3.5" aria-hidden="true" />
          <span>View Details</span>
        </Button>
      </div>
    </Card>
  );
}
