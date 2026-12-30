import type { RecipeStatus } from '../../types/api';

export interface StatusBadgeProps {
  status: RecipeStatus;
}

export function StatusBadge({ status }: StatusBadgeProps) {
  const published = status === 'PUBLISHED';
  return (
    <span
      className={`inline-block rounded-pill px-3 py-[5px] text-[13px] font-medium ${
        published
          ? 'bg-published-bg text-published-text'
          : 'bg-draft-bg text-draft-text'
      }`}
    >
      {published ? 'Published' : 'Draft'}
    </span>
  );
}
