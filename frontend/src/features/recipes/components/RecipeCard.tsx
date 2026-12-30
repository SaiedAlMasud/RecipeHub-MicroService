import { Link } from 'react-router-dom';
import type { RecipeSummary } from '../../../types/api';
import { formatRecipeMeta } from '../../../lib/format';
import { RecipeImage } from './RecipeImage';

export interface RecipeCardProps {
  recipe: RecipeSummary;
  variant?: 'featured' | 'grid' | 'saved';
  showCategory?: boolean;
}

export function RecipeCard({
  recipe,
  variant = 'grid',
  showCategory = true,
}: RecipeCardProps) {
  const imageVariant = variant === 'featured' ? 'featured' : variant;
  const titleClass =
    variant === 'featured'
      ? 'text-[26px]'
      : variant === 'saved'
        ? 'text-[21px]'
        : 'text-[22px]';
  const gapClass = variant === 'featured' ? 'gap-[18px]' : variant === 'saved' ? 'gap-3.5' : 'gap-4';

  return (
    <Link
      to={`/recipes/${recipe.id}`}
      className={`group flex flex-col text-ink no-underline ${gapClass}`.trim()}
    >
      <div className="relative">
        <RecipeImage
          recipeId={recipe.id}
          title={recipe.title}
          imageUrl={recipe.imageUrl}
          variant={imageVariant}
        />
        {showCategory && variant !== 'saved' && (
          <span
            className={`absolute rounded-pill bg-surface font-medium text-ink ${
              variant === 'featured'
                ? 'top-4 left-4 px-3.5 py-1.5 text-[13px]'
                : 'top-3.5 left-3.5 px-3 py-1.25 text-xs'
            }`}
          >
            {recipe.category.name}
          </span>
        )}
      </div>
      <div className="flex flex-col gap-1.5">
        <h3
          className={`m-0 font-display leading-[1.15] font-medium tracking-[-0.02em] transition-colors group-hover:text-accent ${titleClass}`}
        >
          {recipe.title}
        </h3>
        <p className="m-0 text-[14px] text-muted">{formatRecipeMeta(recipe)}</p>
      </div>
    </Link>
  );
}
