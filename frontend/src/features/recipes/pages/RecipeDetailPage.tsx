import { useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { Avatar } from '../../../components/ui/Avatar';
import { ConfirmDialog } from '../../../components/ui/ConfirmDialog';
import { EmptyState } from '../../../components/ui/EmptyState';
import { ErrorState } from '../../../components/ui/ErrorState';
import { LoadingState } from '../../../components/ui/LoadingState';
import { StatusBadge } from '../../../components/ui/StatusBadge';
import { ApiError } from '../../../lib/apiError';
import { genericErrorMessage } from '../../../lib/errorMessages';
import { formatDifficulty, formatMinutes } from '../../../lib/format';
import type { RecipeDetail, RecipeSummary } from '../../../types/api';
import { useAuth } from '../../auth/AuthContext';
import { favoriteApi } from '../../favorites/api/favoriteApi';
import { recipeApi } from '../api/recipeApi';
import { RecipeCard } from '../components/RecipeCard';
import { RecipeImage } from '../components/RecipeImage';
import { formatIngredient } from '../utils/scaling';

function RecipeMissing() {
  return (
    <div className="mx-auto max-w-[1280px] px-[clamp(20px,4vw,48px)] py-16">
      <EmptyState
        title="Recipe not found"
        description="This recipe may have been removed or is no longer available."
        action={
          <Link
            to="/recipes"
            className="inline-flex min-h-11 items-center justify-center rounded-pill bg-ink px-5 text-[15px] font-medium text-page no-underline hover:bg-accent"
          >
            Browse recipes
          </Link>
        }
      />
    </div>
  );
}

export function RecipeDetailPage() {
  const { id = '' } = useParams<{ id: string }>();
  if (!id) return <RecipeMissing />;
  return <RecipeDetailContent key={id} id={id} />;
}

function RecipeDetailContent({ id }: { id: string }) {
  const navigate = useNavigate();
  const { status, user } = useAuth();

  const [recipe, setRecipe] = useState<RecipeDetail | null>(null);
  const [loading, setLoading] = useState(true);
  const [notFound, setNotFound] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [reloadKey, setReloadKey] = useState(0);
  const [related, setRelated] = useState<RecipeSummary[]>([]);
  const [savedState, setSavedState] = useState(false);
  const [favoriteBusy, setFavoriteBusy] = useState(false);
  const [actionError, setActionError] = useState<string | null>(null);
  const [shareMessage, setShareMessage] = useState<string | null>(null);
  const [servings, setServings] = useState(1);
  const [checked, setChecked] = useState<Set<number>>(new Set());
  const [deleteOpen, setDeleteOpen] = useState(false);
  const [deleting, setDeleting] = useState(false);
  const saved = status === 'authenticated' && savedState;
  const recipeId = recipe?.id;
  const categorySlug = recipe?.category.slug;

  useEffect(() => {
    const controller = new AbortController();
    let alive = true;
    recipeApi
      .getRecipe(id, controller.signal)
      .then((response) => {
        if (!alive) return;
        setRecipe(response);
        setServings(response.servings);
      })
      .catch((fetchError: unknown) => {
        if (!alive) return;
        if (fetchError instanceof ApiError && fetchError.status === 404) {
          setNotFound(true);
        } else {
          setError(genericErrorMessage(fetchError, 'We could not load this recipe. Please try again.'));
        }
      })
      .finally(() => {
        if (alive) setLoading(false);
      });
    return () => {
      alive = false;
      controller.abort();
    };
  }, [id, reloadKey]);

  const retry = () => {
    setLoading(true);
    setNotFound(false);
    setError(null);
    setRecipe(null);
    setRelated([]);
    setActionError(null);
    setShareMessage(null);
    setChecked(new Set());
    setReloadKey((value) => value + 1);
  };

  useEffect(() => {
    if (!recipeId || !categorySlug) return;
    const controller = new AbortController();
    let alive = true;
    recipeApi
      .browseRecipes({ category: [categorySlug], page: 1, size: 4 }, controller.signal)
      .then((page) => {
        if (alive) setRelated(page.content.filter((item) => item.id !== recipeId).slice(0, 3));
      })
      .catch(() => {
        if (alive) setRelated([]);
      });
    return () => {
      alive = false;
      controller.abort();
    };
  }, [recipeId, categorySlug]);

  useEffect(() => {
    if (!recipeId || status !== 'authenticated') return;
    const controller = new AbortController();
    let alive = true;
    favoriteApi
      .status([recipeId], controller.signal)
      .then((response) => {
        if (alive) setSavedState(response.favoritedRecipeIds.includes(recipeId));
      })
      .catch(() => {
        if (alive) setSavedState(false);
      });
    return () => {
      alive = false;
      controller.abort();
    };
  }, [recipeId, status]);

  const toggleFavorite = async () => {
    if (!recipe || favoriteBusy) return;
    if (status !== 'authenticated') {
      navigate(`/login?redirect=${encodeURIComponent(`/recipes/${recipe.id}`)}`);
      return;
    }
    setFavoriteBusy(true);
    setActionError(null);
    try {
      if (saved) {
        await favoriteApi.remove(recipe.id);
        setSavedState(false);
        setRecipe((current) =>
          current ? { ...current, favoriteCount: Math.max(0, current.favoriteCount - 1) } : current,
        );
      } else {
        await favoriteApi.add(recipe.id);
        setSavedState(true);
        setRecipe((current) =>
          current ? { ...current, favoriteCount: current.favoriteCount + 1 } : current,
        );
      }
    } catch (favoriteError) {
      setActionError(genericErrorMessage(favoriteError, 'We could not update your saved recipes. Please try again.'));
    } finally {
      setFavoriteBusy(false);
    }
  };

  const shareRecipe = async () => {
    if (!recipe) return;
    const url = window.location.href;
    if (typeof navigator.share === 'function') {
      try {
        await navigator.share({ title: recipe.title, text: recipe.description, url });
        setShareMessage('Recipe shared.');
        return;
      } catch (shareError) {
        if (shareError instanceof DOMException && shareError.name === 'AbortError') return;
      }
    }
    try {
      if (!navigator.clipboard) throw new Error('Clipboard unavailable');
      await navigator.clipboard.writeText(url);
      setShareMessage('Link copied to clipboard.');
    } catch {
      setShareMessage('Could not copy the link. Copy the address from your browser.');
    }
  };

  const confirmDelete = async () => {
    if (!recipe || deleting) return;
    setDeleting(true);
    setActionError(null);
    try {
      await recipeApi.deleteRecipe(recipe.id);
      setDeleteOpen(false);
      navigate('/dashboard', { replace: true });
    } catch (deleteError) {
      setDeleteOpen(false);
      setActionError(genericErrorMessage(deleteError, 'We could not delete this recipe. Please try again.'));
    } finally {
      setDeleting(false);
    }
  };

  if (loading) {
    return (
      <div className="mx-auto max-w-[1280px] px-[clamp(20px,4vw,48px)] py-16">
        <LoadingState variant="page" label="Loading recipe" />
      </div>
    );
  }

  if (notFound) {
    return (
      <div className="mx-auto max-w-[1280px] px-[clamp(20px,4vw,48px)] py-16">
        <EmptyState
          title="Recipe not found"
          description="This recipe may have been removed or is no longer available."
          action={
            <Link
              to="/recipes"
              className="inline-flex min-h-11 items-center justify-center rounded-pill bg-ink px-5 text-[15px] font-medium text-page no-underline hover:bg-accent"
            >
              Browse recipes
            </Link>
          }
        />
      </div>
    );
  }

  if (error || !recipe) {
    return (
      <div className="mx-auto max-w-[1280px] px-[clamp(20px,4vw,48px)] py-16">
        <ErrorState
          title="Could not load recipe"
          message={error ?? 'Please try again.'}
          onRetry={retry}
        />
      </div>
    );
  }

  const isOwner = status === 'authenticated' && user?.id === recipe.author.id;
  const canDecrease = servings > 1;
  const canIncrease = servings < 100;

  return (
    <>
      <section className="mx-auto flex max-w-[1280px] flex-col gap-8 px-[clamp(20px,4vw,48px)] pt-6 pb-10">
        <Link
          to="/recipes"
          className="inline-flex min-h-11 items-center gap-2 self-start py-3 text-[15px] text-muted no-underline hover:text-ink"
        >
          <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
            <path d="M19 12H5M11 6l-6 6 6 6" />
          </svg>
          All recipes
        </Link>

        <div className="flex flex-wrap items-end justify-between gap-x-12 gap-y-8">
          <div className="flex min-w-0 flex-[1_1_520px] flex-col gap-5">
            <div className="flex flex-wrap items-center gap-3 self-start">
              <span className="rounded-pill bg-accent-tint px-3.5 py-1.5 text-[13px] font-medium text-accent-tint-text">
                {recipe.category.name}
              </span>
              {recipe.status !== 'PUBLISHED' && <StatusBadge status={recipe.status} />}
            </div>
            <h1 className="m-0 font-display text-[clamp(44px,6.2vw,92px)] leading-none font-medium tracking-[-0.035em]">
              {recipe.title}
            </h1>
            <p className="m-0 max-w-[34em] text-[clamp(18px,1.6vw,22px)] leading-[1.55] text-pretty text-muted">
              {recipe.description}
            </p>
            <div className="flex items-center gap-3 text-[15px]">
              <Avatar src={recipe.author.avatarUrl} name={recipe.author.displayName} size="sm" />
              <span className="flex flex-col">
                <span className="font-medium">{recipe.author.displayName}</span>
                <span className="text-[13px] text-muted">Home cook</span>
              </span>
            </div>
          </div>

          <div className="flex flex-wrap gap-3">
            <button
              type="button"
              onClick={() => void toggleFavorite()}
              disabled={favoriteBusy}
              aria-pressed={saved}
              className={`inline-flex min-h-12 items-center gap-2.5 rounded-pill border px-5.5 text-[15px] font-medium transition-colors disabled:cursor-not-allowed disabled:opacity-60 ${
                saved
                  ? 'border-accent bg-accent-tint text-accent-tint-text'
                  : 'border-ink bg-transparent text-ink hover:bg-ink hover:text-page'
              }`}
            >
              <svg width="18" height="18" viewBox="0 0 24 24" fill={saved ? 'currentColor' : 'none'} stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
                <path d="M12 20s-7-4.4-9-9.2C1.8 7.5 4 4.5 7 4.5c2 0 3.3 1 5 3 1.7-2 3-3 5-3 3 0 5.2 3 4 6.3C19 15.6 12 20 12 20z" />
              </svg>
              {saved ? 'Saved' : 'Save'}
            </button>
            <button
              type="button"
              onClick={() => void shareRecipe()}
              className="inline-flex min-h-12 items-center gap-2.5 rounded-pill border border-line bg-surface px-5.5 text-[15px] font-medium text-ink hover:border-ink"
            >
              <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
                <path d="M12 15V4M8 8l4-4 4 4M5 13v6h14v-6" />
              </svg>
              Share
            </button>
            {isOwner && (
              <>
                <Link
                  to={`/recipes/${recipe.id}/edit`}
                  className="inline-flex min-h-12 items-center rounded-pill border border-line bg-surface px-5.5 text-[15px] font-medium text-ink no-underline hover:border-ink"
                >
                  Edit
                </Link>
                <button
                  type="button"
                  onClick={() => setDeleteOpen(true)}
                  className="inline-flex min-h-12 items-center rounded-pill border border-line bg-surface px-5.5 text-[15px] font-medium text-accent hover:border-accent"
                >
                  Delete
                </button>
              </>
            )}
          </div>
        </div>

        {actionError && (
          <div role="alert" className="rounded-input border border-accent/30 bg-accent-tint px-4 py-3 text-[14px] leading-relaxed text-accent-tint-text">
            {actionError}
          </div>
        )}
        {shareMessage && (
          <p role="status" className="m-0 text-[14px] text-muted">
            {shareMessage}
          </p>
        )}
      </section>

      <section className="mx-auto max-w-[1280px] px-[clamp(20px,4vw,48px)]">
        <RecipeImage
          recipeId={recipe.id}
          title={recipe.title}
          imageUrl={recipe.imageUrl}
          variant="hero"
        />
      </section>

      <section className="mx-auto max-w-[1280px] px-[clamp(20px,4vw,48px)] pt-10">
        <div className="grid grid-cols-1 gap-6 border-y border-line py-7 sm:grid-cols-2 lg:grid-cols-4">
          <div className="flex flex-col gap-1.5">
            <span className="text-eyebrow text-muted">Prep</span>
            <span className="font-display text-[30px] tracking-[-0.02em]">{formatMinutes(recipe.prepMinutes)}</span>
          </div>
          <div className="flex flex-col gap-1.5">
            <span className="text-eyebrow text-muted">Cook</span>
            <span className="font-display text-[30px] tracking-[-0.02em]">{formatMinutes(recipe.cookMinutes)}</span>
          </div>
          <div className="flex flex-col gap-1.5">
            <span className="text-eyebrow text-muted">Serves</span>
            <span className="font-display text-[30px] tracking-[-0.02em]">
              {servings} {servings === 1 ? 'person' : 'people'}
            </span>
          </div>
          <div className="flex flex-col gap-1.5">
            <span className="text-eyebrow text-muted">Difficulty</span>
            <span className="font-display text-[30px] tracking-[-0.02em]">
              {formatDifficulty(recipe.difficulty)}
            </span>
          </div>
        </div>
      </section>

      <section className="mx-auto flex max-w-[1280px] flex-wrap items-start gap-x-18 gap-y-12 px-[clamp(20px,4vw,48px)] pt-16 pb-24">
        <aside className="box-border flex w-full max-w-full flex-[0_0_360px] flex-col gap-4 rounded-card border border-line bg-surface p-7">
          <div className="flex items-center justify-between gap-3">
            <h2 className="m-0 font-display text-[28px] font-medium tracking-[-0.02em]">Ingredients</h2>
            <div className="inline-flex items-center gap-1 rounded-pill border border-line p-0.5">
              <button
                type="button"
                aria-label="Fewer servings"
                disabled={!canDecrease}
                onClick={() => setServings((value) => Math.max(1, value - 1))}
                className="h-9 w-9 rounded-full text-[20px] text-ink disabled:cursor-not-allowed disabled:opacity-40"
              >
                −
              </button>
              <span className="min-w-6 text-center text-[15px] font-medium" aria-live="polite">
                {servings}
              </span>
              <button
                type="button"
                aria-label="More servings"
                disabled={!canIncrease}
                onClick={() => setServings((value) => Math.min(100, value + 1))}
                className="h-9 w-9 rounded-full text-[20px] text-ink disabled:cursor-not-allowed disabled:opacity-40"
              >
                +
              </button>
            </div>
          </div>
          <div className="flex flex-col">
            {recipe.ingredients.map((ingredient) => (
              <label
                key={ingredient.position}
                className="flex min-h-12 cursor-pointer items-center gap-3.5 border-b border-line px-0 py-1.5 text-[16px] last:border-b-0"
              >
                <input
                  type="checkbox"
                  checked={checked.has(ingredient.position)}
                  onChange={(event) => {
                    setChecked((current) => {
                      const next = new Set(current);
                      if (event.target.checked) next.add(ingredient.position);
                      else next.delete(ingredient.position);
                      return next;
                    });
                  }}
                  className="m-0 h-5 w-5 flex-none accent-[#C73E1D]"
                />
                <span className={checked.has(ingredient.position) ? 'text-muted line-through' : ''}>
                  {formatIngredient(ingredient, recipe.servings, servings)}
                </span>
              </label>
            ))}
          </div>
        </aside>

        <div className="flex min-w-0 flex-[1_1_520px] flex-col gap-10">
          <h2 className="m-0 font-display text-[clamp(30px,3vw,40px)] font-medium tracking-[-0.025em]">Method</h2>
          <ol className="m-0 flex list-none flex-col p-0">
            {recipe.steps.map((step) => (
              <li
                key={step.position}
                className="flex gap-7 border-t border-line py-7 last:border-b"
              >
                <span className="flex-[0_0_40px] font-display text-[36px] leading-none text-accent">
                  {step.position}
                </span>
                <p className="m-0 text-[18px] leading-[1.65] text-pretty">{step.instruction}</p>
              </li>
            ))}
          </ol>
          {recipe.cookTip && (
            <div className="flex flex-col gap-2 rounded-[20px] bg-accent-tint px-7 py-6">
              <span className="text-eyebrow text-accent-tint-text">Cook’s tip</span>
              <p className="m-0 text-[16px] leading-[1.6]">{recipe.cookTip}</p>
            </div>
          )}
        </div>
      </section>

      {related.length > 0 && (
        <section className="mx-auto flex max-w-[1280px] flex-col gap-10 px-[clamp(20px,4vw,48px)] pb-28">
          <h2 className="m-0 border-t border-line pt-18 font-display text-[clamp(30px,3.2vw,44px)] font-medium tracking-[-0.03em]">
            More to cook
          </h2>
          <div className="grid grid-cols-1 gap-x-7 gap-y-10 sm:grid-cols-2 lg:grid-cols-3">
            {related.map((item) => (
              <RecipeCard key={item.id} recipe={item} variant="grid" />
            ))}
          </div>
        </section>
      )}

      <ConfirmDialog
        open={deleteOpen}
        title="Delete recipe?"
        description={`This will remove “${recipe.title}” from RecipeHub. Saved copies will disappear from favorites.`}
        confirmLabel="Delete recipe"
        destructive
        loading={deleting}
        onConfirm={() => void confirmDelete()}
        onCancel={() => setDeleteOpen(false)}
      />
    </>
  );
}
