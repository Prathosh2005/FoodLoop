import { useId } from 'react';
import { cn } from '../../utils/cn';

export function Textarea({
  label,
  id,
  rows = 3,
  error,
  helperText,
  className = '',
  textareaClassName = '',
  ...props
}) {
  const generatedId = useId();
  const textareaId = id || generatedId;

  return (
    <div className={cn('space-y-1.5', className)}>
      {label && (
        <label htmlFor={textareaId} className="block text-sm font-medium text-slate-800">
          {label}
          {props.required && (
            <span className="ml-0.5 text-red-700" aria-hidden="true">
              *
            </span>
          )}
        </label>
      )}
      <textarea
        id={textareaId}
        rows={rows}
        className={cn(
          'w-full rounded-lg border bg-white px-3.5 py-2.5 text-sm text-slate-900 placeholder:text-slate-400',
          'transition-colors duration-150 focus:outline-none focus:ring-2',
          error
            ? 'border-red-400 focus:border-red-600 focus:ring-red-200'
            : 'border-surface-border focus:border-brand-600 focus:ring-brand-100',
          textareaClassName,
        )}
        aria-invalid={Boolean(error)}
        aria-describedby={
          error ? `${textareaId}-error` : helperText ? `${textareaId}-helper` : undefined
        }
        {...props}
      />
      {error && (
        <p id={`${textareaId}-error`} className="text-xs font-medium text-red-700" role="alert">
          {error}
        </p>
      )}
      {!error && helperText && (
        <p id={`${textareaId}-helper`} className="text-xs text-slate-500">
          {helperText}
        </p>
      )}
    </div>
  );
}
