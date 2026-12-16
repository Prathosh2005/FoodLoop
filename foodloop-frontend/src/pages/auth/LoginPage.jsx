import { useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { AlertCircle, Eye, EyeOff, Info, Leaf, LockKeyhole } from 'lucide-react';
import { Button, Card, Input, LoadingIndicator } from '../../components/ui';
import { COMMUNITY_REDISTRIBUTION_MEDIA } from '../../constants/foodMedia';
import { ROUTE_PATHS } from '../../constants/routes';
import { useAuth } from '../../hooks/useAuth';
import { resolvePostLoginRedirect } from '../../routes/routeAccess';
import { validateLoginForm } from '../../utils/authFormValidation';
import { extractFormErrors } from '../../utils/errorUtils';

export function LoginPage() {
  const { login, isLoading } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();

  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [fieldErrors, setFieldErrors] = useState({});
  const [globalError, setGlobalError] = useState('');

  const sessionExpiredNotice = Boolean(location.state?.sessionExpired);

  const handleSubmit = async (event) => {
    event.preventDefault();
    if (isSubmitting) {
      return;
    }

    setGlobalError('');
    const validationErrors = validateLoginForm({ email, password });
    if (Object.keys(validationErrors).length > 0) {
      setFieldErrors(validationErrors);
      return;
    }

    setFieldErrors({});
    setIsSubmitting(true);

    try {
      const session = await login({
        email: email.trim(),
        password,
      });
      const destination = resolvePostLoginRedirect({
        fromLocation: location.state?.from,
        userRole: session.userRole,
        organisationType: session.organisationType,
      });
      navigate(destination, { replace: true });
    } catch (err) {
      const parsed = extractFormErrors(err);
      setFieldErrors(parsed.fieldErrors);
      setGlobalError(parsed.message);
      setPassword('');
    } finally {
      setIsSubmitting(false);
    }
  };

  const disabled = isSubmitting || isLoading;

  return (
    <section className="mx-auto max-w-4xl px-4 py-10 sm:px-6 sm:py-16">
      <Card padding="none" className="overflow-hidden shadow-elevated">
        <div className="grid md:grid-cols-12">
          <div className="relative min-h-[210px] bg-surface-sand md:col-span-5 md:min-h-full">
            <img
              src={COMMUNITY_REDISTRIBUTION_MEDIA.src}
              alt={COMMUNITY_REDISTRIBUTION_MEDIA.alt}
              decoding="async"
              className="h-full w-full object-cover object-center"
            />
            <div className="absolute inset-x-0 bottom-0 bg-gradient-to-t from-slate-950/85 via-slate-950/45 to-transparent p-5 text-white">
              <span className="inline-flex items-center gap-1.5 rounded-full bg-brand-700/90 px-2.5 py-0.5 text-[11px] font-semibold uppercase tracking-wider text-white">
                <Leaf className="h-3 w-3" aria-hidden="true" />
                FoodLoop Network
              </span>
              <p className="mt-2 text-sm font-semibold leading-snug">
                Verified surplus food coordination from kitchen to community.
              </p>
            </div>
          </div>

          <div className="p-6 sm:p-8 md:col-span-7">
            <div className="space-y-2 text-center md:text-left">
              <div className="mx-auto flex h-11 w-11 items-center justify-center rounded-xl bg-brand-50 text-brand-700 md:mx-0">
                <LockKeyhole className="h-5 w-5" aria-hidden="true" />
              </div>
              <h1 className="pt-1 text-2xl font-bold text-slate-900">Sign in to FoodLoop</h1>
              <p className="text-sm text-slate-600">
                Enter your organisation credentials to access your food rescue workspace.
              </p>
            </div>

            {sessionExpiredNotice && !globalError && (
              <div
                role="status"
                className="mt-5 flex items-start gap-2.5 rounded-xl border border-amber-200 bg-amber-50 px-3.5 py-3 text-xs text-amber-950"
              >
                <Info className="mt-0.5 h-4 w-4 shrink-0 text-amber-700" aria-hidden="true" />
                <span>Your session expired or could not be verified. Please sign in again.</span>
              </div>
            )}

            {globalError && (
              <div
                role="alert"
                className="mt-5 flex items-start gap-2.5 rounded-xl border border-red-200 bg-red-50 px-3.5 py-3 text-sm text-red-900"
              >
                <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-red-700" aria-hidden="true" />
                <span>{globalError}</span>
              </div>
            )}

            <form className="mt-6 space-y-4" onSubmit={handleSubmit} noValidate>
          <Input
            label="Work Email"
            name="email"
            type="email"
            placeholder="team@organisation.org"
            autoComplete="email"
            required
            value={email}
            onChange={(event) => {
              setEmail(event.target.value);
              if (fieldErrors.email) {
                setFieldErrors((prev) => ({ ...prev, email: undefined }));
              }
            }}
            error={fieldErrors.email}
            disabled={disabled}
          />

          <Input
            label="Password"
            name="password"
            type={showPassword ? 'text' : 'password'}
            placeholder="Enter your password"
            autoComplete="current-password"
            required
            value={password}
            onChange={(event) => {
              setPassword(event.target.value);
              if (fieldErrors.password) {
                setFieldErrors((prev) => ({ ...prev, password: undefined }));
              }
            }}
            error={fieldErrors.password}
            disabled={disabled}
            endAdornment={
              <button
                type="button"
                onClick={() => setShowPassword((prev) => !prev)}
                className="rounded p-1 text-slate-500 hover:bg-surface-warm hover:text-slate-800"
                aria-label={showPassword ? 'Hide password' : 'Show password'}
                disabled={disabled}
              >
                {showPassword ? (
                  <EyeOff className="h-4 w-4" aria-hidden="true" />
                ) : (
                  <Eye className="h-4 w-4" aria-hidden="true" />
                )}
              </button>
            }
          />

          <Button type="submit" variant="primary" className="w-full" disabled={disabled}>
            {isSubmitting ? (
              <LoadingIndicator size="sm" label="Signing in..." className="text-white" />
            ) : (
              'Sign In'
            )}
          </Button>
        </form>

            <div className="mt-6 flex items-center justify-between border-t border-surface-border pt-4 text-xs text-slate-600">
              <Link to={ROUTE_PATHS.HOME} className="font-medium hover:text-brand-800">
                Back to Home
              </Link>
              <Link to={ROUTE_PATHS.REGISTER} className="font-semibold text-brand-700 hover:underline">
                Register an Organisation
              </Link>
            </div>
          </div>
        </div>
      </Card>
    </section>
  );
}
