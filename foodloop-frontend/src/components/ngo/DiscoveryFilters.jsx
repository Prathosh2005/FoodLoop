import { RotateCcw, Search, SlidersHorizontal } from 'lucide-react';
import { MAX_DISCOVERY_KEYWORD_LENGTH } from '../../constants/apiConfig';
import {
  NGO_DISCOVERY_CATEGORY_OPTIONS,
  NGO_DISCOVERY_DIRECTION_OPTIONS,
  NGO_DISCOVERY_SORT_OPTIONS,
} from '../../utils/ngoDiscoveryUtils';
import { Button, Card, Input, Select } from '../ui';

export function DiscoveryFilters({
  draftFilters,
  fieldErrors = {},
  isLoading = false,
  onFieldChange,
  onApply,
  onReset,
}) {
  const handleSubmit = (event) => {
    event.preventDefault();
    onApply();
  };

  return (
    <Card padding="md" className="border-surface-border bg-white">
      <form onSubmit={handleSubmit} className="space-y-4" aria-label="Donation discovery filters">
        <div className="flex flex-wrap items-center justify-between gap-2 border-b border-surface-border pb-3">
          <div className="flex items-center gap-2 text-sm font-semibold text-slate-900">
            <SlidersHorizontal className="h-4 w-4 text-brand-700" aria-hidden="true" />
            <span>Filter & Sort Available Donations</span>
          </div>
          <p className="text-xs text-slate-500">
            Showing verified provider listings currently marked AVAILABLE
          </p>
        </div>

        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          <Input
            label="Keyword Search"
            name="keyword"
            value={draftFilters.keyword}
            maxLength={MAX_DISCOVERY_KEYWORD_LENGTH}
            placeholder="Search title or description..."
            onChange={(e) => onFieldChange('keyword', e.target.value)}
            error={fieldErrors.keyword}
          />

          <Select
            label="Food Category"
            name="category"
            value={draftFilters.category}
            options={NGO_DISCOVERY_CATEGORY_OPTIONS}
            onChange={(e) => onFieldChange('category', e.target.value)}
            error={fieldErrors.category}
          />

          <Input
            label="Minimum Total Quantity"
            name="minQuantity"
            type="number"
            min="0"
            step="0.01"
            placeholder="e.g. 5"
            value={draftFilters.minQuantity}
            onChange={(e) => onFieldChange('minQuantity', e.target.value)}
            error={fieldErrors.minQuantity}
            helperText="Numeric filter on total donation quantity"
          />

          <Input
            label="Collection Deadline Before"
            name="availableBefore"
            type="datetime-local"
            value={draftFilters.availableBefore}
            onChange={(e) => onFieldChange('availableBefore', e.target.value)}
            error={fieldErrors.availableBefore}
            helperText="Local date and time upper bound"
          />

          <Select
            label="Sort By"
            name="sortBy"
            value={draftFilters.sortBy}
            options={NGO_DISCOVERY_SORT_OPTIONS}
            onChange={(e) => onFieldChange('sortBy', e.target.value)}
            error={fieldErrors.sortBy}
          />

          <Select
            label="Sort Order"
            name="sortDirection"
            value={draftFilters.sortDirection}
            options={NGO_DISCOVERY_DIRECTION_OPTIONS}
            onChange={(e) => onFieldChange('sortDirection', e.target.value)}
            error={fieldErrors.sortDirection}
          />
        </div>

        <div className="flex flex-wrap items-center justify-end gap-2 pt-1">
          <Button
            type="button"
            variant="outline"
            size="sm"
            onClick={onReset}
            disabled={isLoading}
          >
            <RotateCcw className="h-3.5 w-3.5" aria-hidden="true" />
            <span>Reset Filters</span>
          </Button>

          <Button type="submit" variant="primary" size="sm" disabled={isLoading}>
            <Search className="h-3.5 w-3.5" aria-hidden="true" />
            <span>Apply Filters</span>
          </Button>
        </div>
      </form>
    </Card>
  );
}
