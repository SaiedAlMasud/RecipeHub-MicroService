export type LoadingStateVariant = 'page' | 'cards' | 'list' | 'inline';

export interface LoadingStateProps {
  label?: string;
  variant?: LoadingStateVariant;
  count?: number;
  className?: string;
}

export function LoadingState({
  label = 'Loading…',
  variant = 'cards',
  count = 3,
  className = '',
}: LoadingStateProps) {
  const items = Array.from({ length: Math.max(1, count) });

  return (
    <div
      role="status"
      aria-live="polite"
      aria-busy="true"
      className={`w-full ${className}`.trim()}
    >
      <span className="sr-only">{label}</span>

      {variant === 'inline' && (
        <span
          aria-hidden="true"
          className="inline-block h-5 w-5 animate-spin rounded-full border-2 border-line border-t-accent"
        />
      )}

      {variant === 'page' && (
        <div aria-hidden="true" className="flex flex-col gap-4">
          <div className="h-4 w-24 animate-pulse rounded-pill bg-line" />
          <div className="h-16 w-full max-w-xl animate-pulse rounded-card bg-line" />
          <div className="h-5 w-full max-w-2xl animate-pulse rounded-pill bg-line" />
          <div className="mt-4 grid gap-6 sm:grid-cols-2 lg:grid-cols-3">
            {items.map((_, index) => (
              <div
                key={index}
                className="h-64 animate-pulse rounded-card border border-line bg-surface"
              />
            ))}
          </div>
        </div>
      )}

      {variant === 'cards' && (
        <div
          aria-hidden="true"
          className="grid gap-7 sm:grid-cols-2 lg:grid-cols-3"
        >
          {items.map((_, index) => (
            <div
              key={index}
              className="overflow-hidden rounded-card border border-line bg-surface"
            >
              <div className="aspect-[4/3] animate-pulse bg-line" />
              <div className="flex flex-col gap-3 p-5">
                <div className="h-4 w-20 animate-pulse rounded-pill bg-accent-tint" />
                <div className="h-5 w-4/5 animate-pulse rounded-pill bg-line" />
                <div className="h-4 w-2/5 animate-pulse rounded-pill bg-line" />
              </div>
            </div>
          ))}
        </div>
      )}

      {variant === 'list' && (
        <div aria-hidden="true" className="flex flex-col gap-3">
          {items.map((_, index) => (
            <div
              key={index}
              className="flex items-center gap-4 rounded-card border border-line bg-surface p-4"
            >
              <div className="h-14 w-14 shrink-0 animate-pulse rounded-full bg-line" />
              <div className="flex flex-1 flex-col gap-2">
                <div className="h-4 w-1/3 animate-pulse rounded-pill bg-line" />
                <div className="h-4 w-1/4 animate-pulse rounded-pill bg-line" />
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
