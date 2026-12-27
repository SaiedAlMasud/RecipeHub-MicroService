import { Button } from './Button';

export interface ErrorStateProps {
  title?: string;
  message?: string;
  onRetry?: () => void;
  retryLabel?: string;
  className?: string;
}

export function ErrorState({
  title = 'Something went wrong',
  message = "We couldn't load this content. Please try again.",
  onRetry,
  retryLabel = 'Try again',
  className = '',
}: ErrorStateProps) {
  return (
    <div
      role="alert"
      className={`rounded-card border border-line bg-surface p-8 text-center md:p-10 ${className}`.trim()}
    >
      <p className="text-eyebrow m-0 mb-3 text-accent">Error</p>
      <h2 className="m-0 font-display text-[clamp(24px,3vw,32px)] leading-tight font-medium tracking-[-0.03em] text-ink">
        {title}
      </h2>
      <p className="mx-auto mt-3 mb-0 max-w-md text-[15px] leading-relaxed text-muted">
        {message}
      </p>
      {onRetry && (
        <div className="mt-6 flex justify-center">
          <Button variant="dark" size="md" onClick={onRetry}>
            {retryLabel}
          </Button>
        </div>
      )}
    </div>
  );
}
