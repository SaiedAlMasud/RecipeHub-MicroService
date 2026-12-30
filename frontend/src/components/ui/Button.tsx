import type { ButtonHTMLAttributes, PropsWithChildren, ReactNode, Ref } from 'react';

export type ButtonVariant = 'dark' | 'accent' | 'outline' | 'icon' | 'text';
export type ButtonSize = 'sm' | 'md' | 'lg';

export interface ButtonProps
  extends ButtonHTMLAttributes<HTMLButtonElement>,
    PropsWithChildren {
  variant?: ButtonVariant;
  size?: ButtonSize;
  loading?: boolean;
  loadingLabel?: string;
  leftIcon?: ReactNode;
  rightIcon?: ReactNode;
  fullWidth?: boolean;
  ref?: Ref<HTMLButtonElement>;
}

const baseClass =
  'inline-flex items-center justify-center gap-2 rounded-pill font-medium disabled:cursor-not-allowed disabled:opacity-50';

const variantClasses: Record<ButtonVariant, string> = {
  dark: 'bg-ink text-page hover:bg-accent hover:text-page',
  accent: 'bg-accent text-white hover:bg-accent-hover',
  outline:
    'border border-ink bg-transparent text-ink hover:bg-ink hover:text-page',
  icon: 'border border-line bg-surface text-ink hover:border-ink',
  text: 'rounded-none px-0 text-ink underline-offset-4 hover:underline',
};

const sizeClasses: Record<ButtonSize, string> = {
  sm: 'min-h-11 px-5 text-[15px]',
  md: 'min-h-12 px-6 text-[15px]',
  lg: 'min-h-14 px-8 text-base',
};

const iconSizeClasses: Record<ButtonSize, string> = {
  sm: 'h-11 w-11 p-0',
  md: 'h-12 w-12 p-0',
  lg: 'h-14 w-14 p-0',
};

export function Button({
  variant = 'dark',
  size = 'md',
  loading = false,
  loadingLabel,
  leftIcon,
  rightIcon,
  fullWidth = false,
  ref,
  disabled,
  className = '',
  children,
  type = 'button',
  ...rest
}: ButtonProps) {
  const isDisabled = disabled || loading;
  const sizeClass =
    variant === 'icon'
      ? iconSizeClasses[size]
      : variant === 'text'
        ? ''
        : sizeClasses[size];

  const classes = [
    baseClass,
    variantClasses[variant],
    sizeClass,
    fullWidth ? 'w-full' : '',
    className,
  ]
    .filter(Boolean)
    .join(' ');

  const content = loading && loadingLabel ? loadingLabel : children;

  return (
    <button
      {...rest}
      ref={ref}
      type={type}
      className={classes}
      disabled={isDisabled}
      aria-busy={loading || undefined}
    >
      {loading ? (
        <span
          aria-hidden="true"
          className="inline-block h-4 w-4 shrink-0 animate-spin rounded-full border-2 border-current border-t-transparent"
        />
      ) : (
        leftIcon
      )}
      {loading && !children && !loadingLabel ? null : content}
      {!loading && rightIcon}
    </button>
  );
}
