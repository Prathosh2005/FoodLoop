import { CalendarClock, ClipboardList, Edit3, Eye, Send, XCircle } from 'lucide-react';
import { CategoryFoodPhoto } from '../common/CategoryFoodPhoto';
import { Button, Card } from '../ui';
import { DONATION_STATUSES } from '../../constants/apiConfig';
import { canDonationHaveRequests } from '../../utils/donationRequestUtils';
import {
  canCancelDonation,
  canEditDonation,
  canPublishDonation,
  formatDisplayDateTime,
  getFoodCategoryLabel,
  getQuantityUnitLabel,
  isDonationDeadlinePassed,
} from '../../utils/donationUtils';
import { DonationStatusBadge } from './DonationStatusBadge';

export function DonationListItem({
  donation,
  isVerifiedProvider,
  busyActionId,
  onViewDetails,
  onViewRequests,
  onEdit,
  onPublish,
  onCancel,
}) {
  const isBusy = busyActionId === donation.id;
  const editable = canEditDonation(donation);
  const publishReady = canPublishDonation(donation);
  const canPublishNow = isVerifiedProvider && publishReady;
  const cancellable = canCancelDonation(donation);

  const isDeadlineExpired =
    (donation.status === DONATION_STATUSES.AVAILABLE ||
      donation.status === DONATION_STATUSES.FULLY_RESERVED) &&
    isDonationDeadlinePassed(donation);

  return (
    <Card padding="md" className="transition-shadow hover:shadow-elevated">
      <div className="flex flex-col gap-4 sm:flex-row sm:items-center lg:justify-between">
        <CategoryFoodPhoto
          foodCategory={donation.foodCategory}
          compact
          className="w-full shrink-0 sm:w-32 md:w-36"
        />
        <div className="min-w-0 flex-1 space-y-2">
          <div className="flex flex-wrap items-center gap-2.5">
            <h3 className="text-base font-bold text-slate-900">{donation.title}</h3>
            <DonationStatusBadge status={donation.status} />
            {isDeadlineExpired && (
              <span className="rounded-full border border-amber-200 bg-amber-50 px-2.5 py-0.5 text-[11px] font-medium text-amber-800">
                Deadline Passed
              </span>
            )}
          </div>

          <div className="flex flex-wrap gap-x-6 gap-y-1.5 text-xs text-slate-600">
            <span>
              <strong className="font-semibold text-slate-800">Category:</strong>{' '}
              {getFoodCategoryLabel(donation.foodCategory)}
            </span>
            <span>
              <strong className="font-semibold text-slate-800">Total Quantity:</strong>{' '}
              {donation.quantity} {getQuantityUnitLabel(donation.quantityUnit)}
            </span>
            {donation.remainingQuantity !== undefined && donation.remainingQuantity !== null && (
              <span>
                <strong className="font-semibold text-slate-800">Remaining:</strong>{' '}
                <span className="font-semibold text-brand-800">
                  {donation.remainingQuantity} {getQuantityUnitLabel(donation.quantityUnit)}
                </span>
              </span>
            )}
            <span className="inline-flex items-center gap-1">
              <CalendarClock className="h-3.5 w-3.5 text-brand-700" aria-hidden="true" />
              <strong className="font-semibold text-slate-800">Prepared:</strong>{' '}
              {formatDisplayDateTime(donation.preparedAt)}
            </span>
            <span>
              <strong className="font-semibold text-slate-800">Deadline:</strong>{' '}
              {formatDisplayDateTime(donation.availableUntil)}
            </span>
            <span>
              <strong className="font-semibold text-slate-800">Created:</strong>{' '}
              {formatDisplayDateTime(donation.createdAt)}
            </span>
          </div>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <Button
            variant="outline"
            size="sm"
            onClick={() => onViewDetails(donation.id)}
            disabled={isBusy}
          >
            <Eye className="h-3.5 w-3.5" aria-hidden="true" />
            <span>Details</span>
          </Button>

          {canDonationHaveRequests(donation) && onViewRequests && (
            <Button
              variant="outline"
              size="sm"
              onClick={() => onViewRequests(donation)}
              disabled={isBusy}
              title={
                !isVerifiedProvider
                  ? 'Organisation must be VERIFIED to view incoming requests'
                  : 'View incoming NGO requests for this donation'
              }
            >
              <ClipboardList className="h-3.5 w-3.5" aria-hidden="true" />
              <span>Requests</span>
            </Button>
          )}

          {editable && (
            <Button
              variant="secondary"
              size="sm"
              onClick={() => onEdit(donation)}
              disabled={isBusy}
            >
              <Edit3 className="h-3.5 w-3.5" aria-hidden="true" />
              <span>Edit</span>
            </Button>
          )}

          {publishReady && (
            <Button
              variant="primary"
              size="sm"
              onClick={() => onPublish(donation)}
              disabled={isBusy || !canPublishNow}
              title={
                !isVerifiedProvider
                  ? 'Organisation must be VERIFIED to publish donations'
                  : 'Publish donation to make it discoverable to NGOs'
              }
            >
              <Send className="h-3.5 w-3.5" aria-hidden="true" />
              <span>Publish</span>
            </Button>
          )}

          {cancellable && (
            <Button
              variant="danger"
              size="sm"
              onClick={() => onCancel(donation)}
              disabled={isBusy}
            >
              <XCircle className="h-3.5 w-3.5" aria-hidden="true" />
              <span>Cancel</span>
            </Button>
          )}
        </div>
      </div>
    </Card>
  );
}
