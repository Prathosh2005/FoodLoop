import { useState } from 'react';
import { Link } from 'react-router-dom';
import {
  AlertCircle,
  ArrowRight,
  Building2,
  CheckCircle2,
  Clock3,
  Eye,
  EyeOff,
  HeartHandshake,
} from 'lucide-react';
import { Badge, Button, Card, Input, LoadingIndicator } from '../../components/ui';
import { HERO_FOOD_RESCUE_MEDIA } from '../../constants/foodMedia';
import { ORGANISATION_TYPES } from '../../constants/apiConfig';
import { ROUTE_PATHS } from '../../constants/routes';
import { useAuth } from '../../hooks/useAuth';
import { buildRegisterPayload, validateRegistrationForm } from '../../utils/authFormValidation';
import { extractFormErrors } from '../../utils/errorUtils';
import { cn } from '../../utils/cn';

const INITIAL_VALUES = {
  firstName: '',
  lastName: '',
  email: '',
  password: '',
  phoneNumber: '',
  organisationName: '',
  organisationType: ORGANISATION_TYPES.PROVIDER,
  organisationEmail: '',
  organisationPhone: '',
  registrationNumber: '',
  address: '',
  description: '',
};

const ORG_TYPE_OPTIONS = [
  {
    value: ORGANISATION_TYPES.PROVIDER,
    label: 'Food Provider',
    hint: 'Restaurant, bakery, caterer, hotel, or grocery',
    icon: Building2,
  },
  {
    value: ORGANISATION_TYPES.NGO,
    label: 'Charitable NGO',
    hint: 'Food bank, shelter, or community relief partner',
    icon: HeartHandshake,
  },
];

export function RegisterPage() {
  const { register } = useAuth();

  const [values, setValues] = useState(INITIAL_VALUES);
  const [showPassword, setShowPassword] = useState(false);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [fieldErrors, setFieldErrors] = useState({});
  const [globalError, setGlobalError] = useState('');
  const [registrationResult, setRegistrationResult] = useState(null);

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
    const validationErrors = validateRegistrationForm(values);
    if (Object.keys(validationErrors).length > 0) {
      setFieldErrors(validationErrors);
      setGlobalError('Please correct the highlighted fields and try again.');
      return;
    }

    setFieldErrors({});
    setIsSubmitting(true);

    try {
      const payload = buildRegisterPayload(values);
      const responseData = await register(payload);
      setRegistrationResult(responseData);
    } catch (err) {
      const parsed = extractFormErrors(err);
      setFieldErrors(parsed.fieldErrors);
      setGlobalError(parsed.message);
      setValues((prev) => ({ ...prev, password: '' }));
    } finally {
      setIsSubmitting(false);
    }
  };

  if (registrationResult) {
    const org = registrationResult.organisation;
    return (
      <section className="mx-auto max-w-lg px-4 py-14 sm:px-6 sm:py-20">
        <Card padding="lg" className="shadow-elevated">
          <div className="space-y-3 text-center">
            <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-xl bg-emerald-50 text-emerald-700">
              <CheckCircle2 className="h-6 w-6" aria-hidden="true" />
            </div>
            <Badge variant="warning">
              <Clock3 className="h-3.5 w-3.5" aria-hidden="true" />
              {org?.verificationStatus || 'PENDING'} Verification
            </Badge>
            <h1 className="pt-1 text-2xl font-bold text-slate-900">Registration Submitted</h1>
            <p className="text-sm leading-relaxed text-slate-600">
              {registrationResult.message ||
                'Registration successful. Organisation verification is currently pending review.'}
            </p>
          </div>

          <div className="mt-6 rounded-xl border border-amber-200 bg-amber-50 p-4 text-xs leading-relaxed text-amber-950">
            <p className="font-semibold">What happens next?</p>
            <p className="mt-1">
              <strong>{org?.name || 'Your organisation'}</strong> ({org?.type || 'Organisation'})
              has been registered with status{' '}
              <strong>{org?.verificationStatus || 'PENDING'}</strong>. You can sign in to view your
              verification status, while operational features (publishing donations, requesting food,
              and QR collection) unlock once a platform administrator verifies your organisation.
            </p>
          </div>

          <div className="mt-6 flex flex-wrap items-center justify-center gap-3">
            <Link to={ROUTE_PATHS.LOGIN}>
              <Button variant="primary">
                Proceed to Sign In
                <ArrowRight className="h-4 w-4" aria-hidden="true" />
              </Button>
            </Link>
            <Link to={ROUTE_PATHS.HOME}>
              <Button variant="outline">Back to Home</Button>
            </Link>
          </div>
        </Card>
      </section>
    );
  }

  return (
    <section className="mx-auto max-w-2xl px-4 py-10 sm:px-6 sm:py-14">
      <Card padding="lg" className="shadow-elevated">
        <div className="relative mb-6 overflow-hidden rounded-2xl border border-surface-border bg-surface-sand">
          <img
            src={HERO_FOOD_RESCUE_MEDIA.src}
            alt={HERO_FOOD_RESCUE_MEDIA.alt}
            decoding="async"
            className="h-36 w-full object-cover object-center sm:h-44"
          />
          <div className="flex flex-wrap items-center justify-between gap-2 border-t border-surface-border bg-white/95 px-4 py-2.5 text-xs">
            <span className="font-semibold text-slate-900">
              Verified Surplus Food Network Onboarding
            </span>
            <span className="font-medium text-brand-800">Providers &amp; Charitable NGOs</span>
          </div>
        </div>

        <div className="space-y-2 text-center">
          <div className="mx-auto flex h-11 w-11 items-center justify-center rounded-xl bg-brand-50 text-brand-700">
            <Building2 className="h-5 w-5" aria-hidden="true" />
          </div>
          <h1 className="pt-1 text-2xl font-bold text-slate-900">Register Your Organisation</h1>
          <p className="text-sm text-slate-600">
            Create an organisation administrator account for your Food Provider or Charitable NGO.
            New organisations begin in pending verification status.
          </p>
        </div>

        {globalError && (
          <div
            role="alert"
            className="mt-6 flex items-start gap-2.5 rounded-xl border border-red-200 bg-red-50 px-3.5 py-3 text-sm text-red-900"
          >
            <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-red-700" aria-hidden="true" />
            <span>{globalError}</span>
          </div>
        )}

        <form className="mt-8 space-y-8" onSubmit={handleSubmit} noValidate>
          {/* Organisation Type Selector */}
          <fieldset className="space-y-3">
            <legend className="text-sm font-semibold text-slate-900">
              Organisation Role <span className="text-red-700">*</span>
            </legend>
            <div className="grid gap-3 sm:grid-cols-2">
              {ORG_TYPE_OPTIONS.map((option) => {
                const Icon = option.icon;
                const selected = values.organisationType === option.value;
                return (
                  <label
                    key={option.value}
                    className={cn(
                      'flex cursor-pointer items-start gap-3 rounded-xl border p-3.5 transition-colors',
                      selected
                        ? 'border-brand-700 bg-brand-50/60 ring-1 ring-brand-700'
                        : 'border-surface-border bg-white hover:bg-surface-warm',
                      isSubmitting ? 'pointer-events-none opacity-60' : '',
                    )}
                  >
                    <input
                      type="radio"
                      name="organisationType"
                      value={option.value}
                      checked={selected}
                      onChange={(event) => updateField('organisationType', event.target.value)}
                      disabled={isSubmitting}
                      className="mt-1 h-4 w-4 accent-brand-700"
                    />
                    <span className="space-y-0.5">
                      <span className="flex items-center gap-1.5 text-sm font-semibold text-slate-900">
                        <Icon className="h-4 w-4 text-brand-700" aria-hidden="true" />
                        {option.label}
                      </span>
                      <span className="block text-xs text-slate-500">{option.hint}</span>
                    </span>
                  </label>
                );
              })}
            </div>
            {fieldErrors.organisationType && (
              <p className="text-xs font-medium text-red-700" role="alert">
                {fieldErrors.organisationType}
              </p>
            )}
          </fieldset>

          {/* Personal Details */}
          <div className="space-y-4 border-t border-surface-border pt-6">
            <div>
              <h2 className="text-base font-semibold text-slate-900">
                Administrator Personal Details
              </h2>
              <p className="text-xs text-slate-500">
                The initial user will be created as the organisation administrator.
              </p>
            </div>

            <div className="grid gap-4 sm:grid-cols-2">
              <Input
                label="First Name"
                name="firstName"
                placeholder="Elena"
                maxLength={100}
                required
                value={values.firstName}
                onChange={(e) => updateField('firstName', e.target.value)}
                error={fieldErrors.firstName}
                disabled={isSubmitting}
              />
              <Input
                label="Last Name"
                name="lastName"
                placeholder="Green"
                maxLength={100}
                required
                value={values.lastName}
                onChange={(e) => updateField('lastName', e.target.value)}
                error={fieldErrors.lastName}
                disabled={isSubmitting}
              />
            </div>

            <div className="grid gap-4 sm:grid-cols-2">
              <Input
                label="Work Email"
                name="email"
                type="email"
                placeholder="elena@organisation.org"
                maxLength={255}
                autoComplete="email"
                required
                value={values.email}
                onChange={(e) => updateField('email', e.target.value)}
                error={fieldErrors.email}
                disabled={isSubmitting}
              />
              <Input
                label="Personal Phone (Optional)"
                name="phoneNumber"
                type="tel"
                placeholder="+1 555 010 1000"
                maxLength={50}
                value={values.phoneNumber}
                onChange={(e) => updateField('phoneNumber', e.target.value)}
                error={fieldErrors.phoneNumber}
                disabled={isSubmitting}
              />
            </div>

            <Input
              label="Password"
              name="password"
              type={showPassword ? 'text' : 'password'}
              placeholder="Minimum 8 characters"
              autoComplete="new-password"
              maxLength={100}
              required
              helperText="Use 8 to 100 characters."
              value={values.password}
              onChange={(e) => updateField('password', e.target.value)}
              error={fieldErrors.password}
              disabled={isSubmitting}
              endAdornment={
                <button
                  type="button"
                  onClick={() => setShowPassword((prev) => !prev)}
                  className="rounded p-1 text-slate-500 hover:bg-surface-warm hover:text-slate-800"
                  aria-label={showPassword ? 'Hide password' : 'Show password'}
                  disabled={isSubmitting}
                >
                  {showPassword ? (
                    <EyeOff className="h-4 w-4" aria-hidden="true" />
                  ) : (
                    <Eye className="h-4 w-4" aria-hidden="true" />
                  )}
                </button>
              }
            />
          </div>

          {/* Organisation Details */}
          <div className="space-y-4 border-t border-surface-border pt-6">
            <div>
              <h2 className="text-base font-semibold text-slate-900">Organisation Details</h2>
              <p className="text-xs text-slate-500">
                Used by FoodLoop administrators to verify your organisation before workflows unlock.
              </p>
            </div>

            <div className="grid gap-4 sm:grid-cols-2">
              <Input
                label="Organisation Name"
                name="organisationName"
                placeholder="Green Harvest Kitchen"
                maxLength={255}
                required
                value={values.organisationName}
                onChange={(e) => updateField('organisationName', e.target.value)}
                error={fieldErrors.organisationName}
                disabled={isSubmitting}
              />
              <Input
                label="Registration Number"
                name="registrationNumber"
                placeholder="REG-2026-1001"
                maxLength={100}
                required
                value={values.registrationNumber}
                onChange={(e) => updateField('registrationNumber', e.target.value)}
                error={fieldErrors.registrationNumber}
                disabled={isSubmitting}
              />
            </div>

            <div className="grid gap-4 sm:grid-cols-2">
              <Input
                label="Organisation Contact Email"
                name="organisationEmail"
                type="email"
                placeholder="contact@organisation.org"
                maxLength={255}
                required
                value={values.organisationEmail}
                onChange={(e) => updateField('organisationEmail', e.target.value)}
                error={fieldErrors.organisationEmail}
                disabled={isSubmitting}
              />
              <Input
                label="Organisation Phone (Optional)"
                name="organisationPhone"
                type="tel"
                placeholder="+1 555 010 2000"
                maxLength={50}
                value={values.organisationPhone}
                onChange={(e) => updateField('organisationPhone', e.target.value)}
                error={fieldErrors.organisationPhone}
                disabled={isSubmitting}
              />
            </div>

            <Input
              label="Street Address (Optional)"
              name="address"
              placeholder="100 Market Street, Suite 4"
              maxLength={500}
              value={values.address}
              onChange={(e) => updateField('address', e.target.value)}
              error={fieldErrors.address}
              disabled={isSubmitting}
            />

            <div className="space-y-1.5">
              <label
                htmlFor="organisation-description"
                className="block text-sm font-medium text-slate-800"
              >
                Organisation Description (Optional)
              </label>
              <textarea
                id="organisation-description"
                name="description"
                rows={3}
                maxLength={1000}
                placeholder="Briefly describe your kitchen operations or community redistribution mission"
                value={values.description}
                onChange={(e) => updateField('description', e.target.value)}
                disabled={isSubmitting}
                className={cn(
                  'w-full rounded-lg border bg-white px-3.5 py-2.5 text-sm text-slate-900 placeholder:text-slate-400',
                  'transition-colors duration-150 focus:outline-none focus:ring-2',
                  fieldErrors.description
                    ? 'border-red-400 focus:border-red-600 focus:ring-red-200'
                    : 'border-surface-border focus:border-brand-600 focus:ring-brand-100',
                )}
              />
              {fieldErrors.description && (
                <p className="text-xs font-medium text-red-700" role="alert">
                  {fieldErrors.description}
                </p>
              )}
            </div>
          </div>

          <Button type="submit" variant="primary" size="lg" className="w-full" disabled={isSubmitting}>
            {isSubmitting ? (
              <LoadingIndicator size="sm" label="Submitting registration..." className="text-white" />
            ) : (
              'Submit Organisation Registration'
            )}
          </Button>
        </form>

        <div className="mt-6 flex items-center justify-between border-t border-surface-border pt-4 text-xs text-slate-600">
          <Link to={ROUTE_PATHS.HOME} className="font-medium hover:text-brand-800">
            Back to Home
          </Link>
          <Link to={ROUTE_PATHS.LOGIN} className="font-semibold text-brand-700 hover:underline">
            Already registered? Sign In
          </Link>
        </div>
      </Card>
    </section>
  );
}
