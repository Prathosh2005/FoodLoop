import { useEffect, useState } from 'react';
import { AlertCircle, X } from 'lucide-react';
import { Button, Input, LoadingIndicator, Modal, Select, Textarea } from '../ui';
import { FOOD_CATEGORIES, QUANTITY_UNITS } from '../../constants/apiConfig';
import { createDonation, updateDonation } from '../../services/donationService';
import {
  buildDonationPayload,
  getFoodCategoryLabel,
  getQuantityUnitLabel,
  toLocalDateTimeInputValue,
  validateDonationForm,
} from '../../utils/donationUtils';
import { extractFormErrors } from '../../utils/errorUtils';

const CATEGORY_OPTIONS = FOOD_CATEGORIES.map((value) => ({
  value,
  label: getFoodCategoryLabel(value),
}));

const UNIT_OPTIONS = QUANTITY_UNITS.map((value) => ({
  value,
  label: `${value} (${getQuantityUnitLabel(value)})`,
}));

function buildInitialFormValues(donation) {
  if (donation) {
    return {
      title: donation.title ?? '',
      description: donation.description ?? '',
      foodCategory: donation.foodCategory ?? FOOD_CATEGORIES[0],
      quantity: donation.quantity !== undefined && donation.quantity !== null ? String(donation.quantity) : '',
      quantityUnit: donation.quantityUnit ?? QUANTITY_UNITS[0],
      preparedAt: toLocalDateTimeInputValue(donation.preparedAt),
      availableUntil: toLocalDateTimeInputValue(donation.availableUntil),
      storageInstructions: donation.storageInstructions ?? '',
      allergenInformation: donation.allergenInformation ?? '',
      foodSafetyConfirmed: Boolean(donation.foodSafetyConfirmed),
      pickupAddress: donation.pickupAddress ?? '',
    };
  }

  const now = new Date();
  const fourHoursLater = new Date(now.getTime() + 4 * 60 * 60 * 1000);
  return {
    title: '',
    description: '',
    foodCategory: FOOD_CATEGORIES[0],
    quantity: '',
    quantityUnit: QUANTITY_UNITS[0],
    preparedAt: toLocalDateTimeInputValue(now),
    availableUntil: toLocalDateTimeInputValue(fourHoursLater),
    storageInstructions: '',
    allergenInformation: '',
    foodSafetyConfirmed: false,
    pickupAddress: '',
  };
}

export function DonationFormModal({
  isOpen,
  mode = 'create',
  initialDonation = null,
  onClose,
  onSuccess,
}) {
  const isEditMode = mode === 'edit' && Boolean(initialDonation?.id);

  const [values, setValues] = useState(() => buildInitialFormValues(initialDonation));
  const [fieldErrors, setFieldErrors] = useState({});
  const [globalError, setGlobalError] = useState('');
  const [isSubmitting, setIsSubmitting] = useState(false);

  useEffect(() => {
    if (isOpen) {
      setValues(buildInitialFormValues(isEditMode ? initialDonation : null));
    } else {
      setValues(buildInitialFormValues(null));
    }
    setFieldErrors({});
    setGlobalError('');
    setIsSubmitting(false);
  }, [isOpen, isEditMode, initialDonation]);

  if (!isOpen) {
    return null;
  }

  const updateField = (name, nextValue) => {
    setValues((prev) => ({ ...prev, [name]: nextValue }));
    if (fieldErrors[name]) {
      setFieldErrors((prev) => ({ ...prev, [name]: undefined }));
    }
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    if (isSubmitting) {
      return;
    }

    setGlobalError('');
    const validationErrors = validateDonationForm(values);
    if (Object.keys(validationErrors).length > 0) {
      setFieldErrors(validationErrors);
      setGlobalError('Please fix the highlighted fields and try again.');
      return;
    }

    setFieldErrors({});
    setIsSubmitting(true);

    try {
      const payload = buildDonationPayload(values);
      const saved = isEditMode
        ? await updateDonation(initialDonation.id, payload)
        : await createDonation(payload);
      onSuccess(saved, isEditMode ? 'edit' : 'create');
    } catch (err) {
      const parsed = extractFormErrors(err);
      setFieldErrors(parsed.fieldErrors);
      setGlobalError(parsed.message);
    } finally {
      setIsSubmitting(false);
    }
  };

  return (
    <Modal
      isOpen={isOpen}
      onClose={onClose}
      closeDisabled={isSubmitting}
      labelledBy="donation-form-title"
      maxWidthClass="max-w-2xl"
    >
        <div className="sticky top-0 z-10 flex items-center justify-between border-b border-surface-border bg-white px-6 py-4">
          <div>
            <h2 id="donation-form-title" className="text-lg font-bold text-slate-900">
              {isEditMode ? 'Edit Donation Draft' : 'Create Surplus Food Donation'}
            </h2>
            <p className="text-xs text-slate-500">
              {isEditMode
                ? 'Only DRAFT donations can be updated.'
                : 'New donations are saved as DRAFT so you can review before publishing.'}
            </p>
          </div>
          <button
            type="button"
            onClick={onClose}
            disabled={isSubmitting}
            className="rounded-lg p-1.5 text-slate-500 hover:bg-surface-warm hover:text-slate-800 disabled:opacity-50"
            aria-label="Close modal"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <form onSubmit={handleSubmit} noValidate className="space-y-5 p-6">
          {globalError && (
            <div
              role="alert"
              className="flex items-start gap-2.5 rounded-xl border border-red-200 bg-red-50 px-3.5 py-3 text-sm text-red-900"
            >
              <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-red-700" aria-hidden="true" />
              <span>{globalError}</span>
            </div>
          )}

          <Input
            label="Donation Title"
            name="title"
            placeholder="Fresh Bakery Loaves or Surplus Rice & Curry"
            maxLength={200}
            required
            value={values.title}
            onChange={(e) => updateField('title', e.target.value)}
            error={fieldErrors.title}
            disabled={isSubmitting}
          />

          <Textarea
            label="Description (Optional)"
            name="description"
            rows={3}
            maxLength={2000}
            placeholder="Describe food type, packaging, or serving notes"
            value={values.description}
            onChange={(e) => updateField('description', e.target.value)}
            error={fieldErrors.description}
            disabled={isSubmitting}
          />

          <div className="grid gap-4 sm:grid-cols-3">
            <Select
              label="Food Category"
              name="foodCategory"
              required
              options={CATEGORY_OPTIONS}
              value={values.foodCategory}
              onChange={(e) => updateField('foodCategory', e.target.value)}
              error={fieldErrors.foodCategory}
              disabled={isSubmitting}
            />

            <Input
              label="Total Quantity"
              name="quantity"
              type="number"
              step="0.01"
              min="0.01"
              placeholder="25.00"
              required
              value={values.quantity}
              onChange={(e) => updateField('quantity', e.target.value)}
              error={fieldErrors.quantity}
              disabled={isSubmitting}
            />

            <Select
              label="Quantity Unit"
              name="quantityUnit"
              required
              options={UNIT_OPTIONS}
              value={values.quantityUnit}
              onChange={(e) => updateField('quantityUnit', e.target.value)}
              error={fieldErrors.quantityUnit}
              disabled={isSubmitting}
            />
          </div>

          <div className="grid gap-4 sm:grid-cols-2">
            <Input
              label="Preparation Time"
              name="preparedAt"
              type="datetime-local"
              required
              helperText="Up to 7 days in the future."
              value={values.preparedAt}
              onChange={(e) => updateField('preparedAt', e.target.value)}
              error={fieldErrors.preparedAt}
              disabled={isSubmitting}
            />

            <Input
              label="Collection Deadline"
              name="availableUntil"
              type="datetime-local"
              required
              helperText="Must be after preparation time and in the future."
              value={values.availableUntil}
              onChange={(e) => updateField('availableUntil', e.target.value)}
              error={fieldErrors.availableUntil}
              disabled={isSubmitting}
            />
          </div>

          <Input
            label="Pickup Address"
            name="pickupAddress"
            placeholder="100 Market Street, Loading Dock B"
            maxLength={500}
            required
            value={values.pickupAddress}
            onChange={(e) => updateField('pickupAddress', e.target.value)}
            error={fieldErrors.pickupAddress}
            disabled={isSubmitting}
          />

          <div className="grid gap-4 sm:grid-cols-2">
            <Input
              label="Storage Instructions (Optional)"
              name="storageInstructions"
              placeholder="Keep refrigerated below 4°C"
              maxLength={500}
              value={values.storageInstructions}
              onChange={(e) => updateField('storageInstructions', e.target.value)}
              error={fieldErrors.storageInstructions}
              disabled={isSubmitting}
            />

            <Input
              label="Allergen Information (Optional)"
              name="allergenInformation"
              placeholder="Contains dairy, wheat gluten"
              maxLength={500}
              value={values.allergenInformation}
              onChange={(e) => updateField('allergenInformation', e.target.value)}
              error={fieldErrors.allergenInformation}
              disabled={isSubmitting}
            />
          </div>

          <div className="rounded-xl border border-surface-border bg-surface-warm p-4">
            <label className="flex cursor-pointer items-start gap-3">
              <input
                type="checkbox"
                name="foodSafetyConfirmed"
                checked={values.foodSafetyConfirmed}
                onChange={(e) => updateField('foodSafetyConfirmed', e.target.checked)}
                disabled={isSubmitting}
                className="mt-0.5 h-4 w-4 rounded accent-brand-700"
              />
              <span className="space-y-0.5 text-sm">
                <span className="font-semibold text-slate-900">
                  Confirm Food Safety Compliance <span className="text-red-700">*</span>
                </span>
                <span className="block text-xs text-slate-600">
                  I confirm this food has been stored and handled safely. Required as a boolean flag
                  on drafts and must be checked before publishing.
                </span>
              </span>
            </label>
            {fieldErrors.foodSafetyConfirmed && (
              <p className="mt-2 text-xs font-medium text-red-700" role="alert">
                {fieldErrors.foodSafetyConfirmed}
              </p>
            )}
          </div>

          <div className="flex flex-wrap items-center justify-end gap-3 border-t border-surface-border pt-4">
            <Button type="button" variant="outline" onClick={onClose} disabled={isSubmitting}>
              Cancel
            </Button>
            <Button type="submit" variant="primary" disabled={isSubmitting}>
              {isSubmitting ? (
                <LoadingIndicator
                  size="sm"
                  label={isEditMode ? 'Saving changes...' : 'Creating draft...'}
                  className="text-white"
                />
              ) : isEditMode ? (
                'Save Changes'
              ) : (
                'Create Draft Donation'
              )}
            </Button>
          </div>
        </form>
    </Modal>
  );
}
