import { Link } from 'react-router-dom';

interface LogoProps {
  className?: string;
}

export function Logo({ className = '' }: LogoProps) {
  return (
    <Link
      to="/"
      className={`inline-flex items-center gap-2.5 py-3 text-ink no-underline ${className}`.trim()}
      aria-label="RecipeHub home"
    >
      <span
        aria-hidden="true"
        className="inline-flex h-7 w-7 items-center justify-center rounded-full bg-accent"
      >
        <span className="h-3 w-3 rounded-full bg-page" />
      </span>
      <span className="font-display text-[22px] font-semibold tracking-[-0.02em]">
        RecipeHub
      </span>
    </Link>
  );
}
