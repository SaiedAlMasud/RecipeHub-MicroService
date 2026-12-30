import type { InputHTMLAttributes } from 'react';

export interface FormFieldProps extends InputHTMLAttributes<HTMLInputElement> {
  id: string;
  label: string;
  error?: string;
  hint?: string;
}

export function FormField({
  id,
  label,
  error,
  hint,
  className = '',
  ...inputProps
}: FormFieldProps) {
  const errorId = `${id}-error`;
  const hintId = `${id}-hint`;
  const describedBy = [hint ? hintId : null, error ? errorId : null]
    .filter(Boolean)
    .join(' ');

  return (
    <div className="flex flex-col gap-2">
      <label htmlFor={id} className="text-[14px] font-medium text-ink">
        {label}
      </label>
      <input
        {...inputProps}
        id={id}
        aria-invalid={error ? true : undefined}
        aria-describedby={describedBy || undefined}
        className={`min-h-14 w-full rounded-input border bg-surface px-5 text-[16px] text-ink transition-colors placeholder:text-muted focus:border-ink focus:outline-none focus:ring-3 focus:ring-ink/12 disabled:cursor-not-allowed disabled:opacity-60 ${
          error ? 'border-accent' : 'border-input-border'
        } ${className}`.trim()}
      />
      {hint && (
        <p id={hintId} className="m-0 text-[13px] leading-relaxed text-muted">
          {hint}
        </p>
      )}
      {error && (
        <p id={errorId} className="m-0 text-[13px] leading-relaxed text-accent">
          {error}
        </p>
      )}
    </div>
  );
}
