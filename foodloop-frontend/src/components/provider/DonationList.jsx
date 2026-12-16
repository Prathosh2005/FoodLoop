import { AlertCircle, PackagePlus, RefreshCw, Utensils } from 'lucide-react';
import { Button, Card, LoadingIndicator } from '../ui';
import { DonationListItem } from './DonationListItem';

export function DonationList({
  donations,
  isLoading,
  error,
  isVerifiedProvider,
  busyActionId,
  onRetry,
  onRefresh,
  onCreateClick,
  onViewDetails,
  onViewRequests,
  onEdit,
  onPublish,
  onCancel,
}) {
  if (isLoading) {
    return (
      <Card padding="lg">
        <div className="flex flex-col items-center justify-center py-10">
          <LoadingIndicator size="lg" label="Loading your food donations..." />
        </div>
      </Card>
    );
  }

  if (error) {
    return (
      <Card className="border-red-200 bg-red-50/70" padding="lg">
        <div className="flex flex-col items-start justify-between gap-4 sm:flex-row sm:items-center">
          <div className="flex items-start gap-3 text-red-900">
            <AlertCircle className="mt-0.5 h-5 w-5 shrink-0 text-red-700" aria-hidden="true" />
            <div className="space-y-1">
              <h2 className="text-base font-semibold">Could not load your donations</h2>
              <p className="text-sm text-red-800">{error}</p>
            </div>
          </div>
          <Button variant="secondary" size="sm" onClick={onRetry}>
            <RefreshCw className="h-4 w-4" aria-hidden="true" />
            <span>Retry</span>
          </Button>
        </div>
      </Card>
    );
  }

  return (
    <section aria-label="My donations" className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="text-lg font-bold text-slate-900">
            My Donations ({donations.length})
          </h2>
          <p className="text-xs text-slate-500">
            Sorted newest first. Edit or publish drafts, inspect details, or cancel eligible
            listings.
          </p>
        </div>

        <Button variant="outline" size="sm" onClick={onRefresh}>
          <RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />
          <span>Refresh</span>
        </Button>
      </div>

      {donations.length === 0 ? (
        <Card padding="lg" className="text-center">
          <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-xl bg-brand-50 text-brand-700">
            <Utensils className="h-6 w-6" aria-hidden="true" />
          </div>
          <h3 className="mt-4 text-base font-bold text-slate-900">No surplus donations yet</h3>
          <p className="mx-auto mt-1.5 max-w-md text-sm text-slate-600">
            Create your first donation draft with quantity, food safety confirmation, and pickup
            window details.
          </p>
          <div className="mt-5">
            <Button variant="primary" onClick={onCreateClick}>
              <PackagePlus className="h-4 w-4" aria-hidden="true" />
              <span>Create First Donation</span>
            </Button>
          </div>
        </Card>
      ) : (
        <div className="space-y-3">
          {donations.map((donation) => (
            <DonationListItem
              key={donation.id}
              donation={donation}
              isVerifiedProvider={isVerifiedProvider}
              busyActionId={busyActionId}
              onViewDetails={onViewDetails}
              onViewRequests={onViewRequests}
              onEdit={onEdit}
              onPublish={onPublish}
              onCancel={onCancel}
            />
          ))}
        </div>
      )}
    </section>
  );
}
