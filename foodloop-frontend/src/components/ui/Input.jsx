import { useId } from 'react';
import { cn } from '../../utils/cn';

export function Input({
  label,
  id,
  error,
  helperText,
  endAdornment = null,
  className = '',
  inputClassName = '',
  ...props
}) {
  const generatedId = useId();
  const inputId = id || generatedId;

  return (
    <div className={cn('space-y-1.5', className)}>
      {label && (
        <label htmlFor={inputId} className="block text-sm font-medium text-slate-800">
          {label}
          {props.required && (
            <span className="ml-0.5 text-red-700" aria-hidden="true">
              *
            </span>
          )}
        </label>
      )}
      <div className="relative">
        <input
          id={inputId}
          className={cn(
            'w-full rounded-lg border bg-white px-3.5 py-2.5 text-sm text-slate-900 placeholder:text-slate-400',
            'transition-colors duration-150 focus:outline-none focus:ring-2',
            endAdornment ? 'pr-10' : '',
            error
              ? 'border-red-400 focus:border-red-600 focus:ring-red-200'
              : 'border-surface-border focus:border-brand-600 focus:ring-brand-100',
            inputClassName,
          )}
          aria-invalid={Boolean(error)}
          aria-describedby={error ? `${inputId}-error` : helperText ? `${inputId}-helper` : undefined}
          {...props}
        />
        {endAdornment && (
          <div className="absolute inset-y-0 right-0 flex items-center pr-2.5">
            {endAdornment}
          </div>
        )}
      </div>
      {error && (
        <p id={`${inputId}-error`} className="text-xs font-medium text-red-700" role="alert">
          {error}
        </p>
      )}
      {!error && helperText && (
        <p id={`${inputId}-helper`} className="text-xs text-slate-500">
          {helperText}
        </p>
      )}
    </div>
  );
}
