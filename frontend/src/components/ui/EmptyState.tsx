import type { ReactNode } from 'react';

export interface EmptyStateProps {
  title: string;
  description?: string;
  action?: ReactNode;
  className?: string;
}

export function EmptyState({
  title,
  description,
  action,
  className = '',
}: EmptyStateProps) {
  return (
    <div
      className={`rounded-card border border-line bg-surface p-8 text-center md:p-10 ${className}`.trim()}
    >
      <span
        aria-hidden="true"
        className="mx-auto mb-4 inline-flex h-12 w-12 items-center justify-center rounded-full bg-accent-tint text-accent-tint-text"
      >
        <svg
          width="22"
          height="22"
          viewBox="0 0 24 24"
          fill="none"
          stroke="currentColor"
          strokeWidth="1.8"
          strokeLinecap="round"
          strokeLinejoin="round"
        >
          <path d="M4 5h16v14H4z" />
          <path d="M8 9h8M8 13h5" />
        </svg>
      </span>
      <h2 className="m-0 font-display text-[clamp(24px,3vw,32px)] leading-tight font-medium tracking-[-0.03em] text-ink">
        {title}
      </h2>
      {description && (
        <p className="mx-auto mt-3 mb-0 max-w-md text-[15px] leading-relaxed text-muted">
          {description}
        </p>
      )}
      {action && <div className="mt-6 flex justify-center">{action}</div>}
    </div>
  );
}
