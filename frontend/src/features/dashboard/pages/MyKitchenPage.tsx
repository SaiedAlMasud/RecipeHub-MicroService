import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { ConfirmDialog } from '../../../components/ui/ConfirmDialog';
import { EmptyState } from '../../../components/ui/EmptyState';
import { ErrorState } from '../../../components/ui/ErrorState';
import { LoadingState } from '../../../components/ui/LoadingState';
import { Pagination } from '../../../components/ui/Pagination';
import { StatusBadge } from '../../../components/ui/StatusBadge';
import { genericErrorMessage } from '../../../lib/errorMessages';
import { formatRelativeDate, formatRecipeMeta } from '../../../lib/format';
import type { FavoriteItem, PageResponse, RecipeSummary } from '../../../types/api';
import { favoriteApi } from '../../favorites/api/favoriteApi';
import { recipeApi } from '../../recipes/api/recipeApi';
import { RecipeCard } from '../../recipes/components/RecipeCard';
import { RecipeImage } from '../../recipes/components/RecipeImage';
import { DashboardTabs } from '../components/DashboardTabs';
import { KitchenHeader } from '../components/KitchenHeader';

const PAGE_SIZE = 10;

export function MyKitchenPage() {
  const [recipes, setRecipes] = useState<PageResponse<RecipeSummary> | null>(null);
  const [recipesLoading, setRecipesLoading] = useState(true);
  const [recipesError, setRecipesError] = useState<string | null>(null);
  const [recipesReload, setRecipesReload] = useState(0);
  const [page, setPage] = useState(1);

  const [saved, setSaved] = useState<PageResponse<FavoriteItem> | null>(null);
  const [savedError, setSavedError] = useState<string | null>(null);
  const [savedReload, setSavedReload] = useState(0);

  const [pendingDelete, setPendingDelete] = useState<RecipeSummary | null>(null);
  const [deleting, setDeleting] = useState(false);
  const [actionError, setActionError] = useState<string | null>(null);

  useEffect(() => {
    const controller = new AbortController();
    let alive = true;
    recipeApi
      .getMine({ page, size: PAGE_SIZE }, controller.signal)
      .then((response) => {
        if (alive) setRecipes(response);
      })
      .catch((fetchError: unknown) => {
        if (alive) {
          setRecipesError(genericErrorMessage(fetchError, 'We could not load your recipes. Please try again.'));
        }
      })
      .finally(() => {
        if (alive) setRecipesLoading(false);
      });
    return () => {
      alive = false;
      controller.abort();
    };
  }, [page, recipesReload]);

  useEffect(() => {
    const controller = new AbortController();
    let alive = true;
    favoriteApi
      .list(1, 3, controller.signal)
      .then((response) => {
        if (alive) setSaved(response);
      })
      .catch((fetchError: unknown) => {
        if (alive) {
          setSavedError(genericErrorMessage(fetchError, 'We could not load your saved recipes. Please try again.'));
        }
      });
    return () => {
      alive = false;
      controller.abort();
    };
  }, [savedReload]);

  const confirmDelete = async () => {
    if (!pendingDelete || deleting) return;
    setDeleting(true);
    setActionError(null);
    try {
      await recipeApi.deleteRecipe(pendingDelete.id);
      const removedFromPage = recipes?.content.length === 1 && page > 1;
      setPendingDelete(null);
      setRecipesLoading(true);
      setRecipesError(null);
      if (removedFromPage) setPage(page - 1);
      else setRecipesReload((value) => value + 1);
    } catch (deleteError) {
      setPendingDelete(null);
      setActionError(genericErrorMessage(deleteError, 'We could not delete this recipe. Please try again.'));
    } finally {
      setDeleting(false);
    }
  };

  const retryRecipes = () => {
    setRecipesError(null);
    setRecipesLoading(true);
    setRecipesReload((value) => value + 1);
  };

  const retrySaved = () => {
    setSavedError(null);
    setSavedReload((value) => value + 1);
  };

  const changePage = (nextPage: number) => {
    setRecipesError(null);
    setRecipesLoading(true);
    setPage(nextPage);
  };

  const myCount = recipes?.totalElements;
  const savedCount = saved?.totalElements;

  return (
    <>
      <KitchenHeader />
      <DashboardTabs active="recipes" myRecipeCount={myCount} savedCount={savedCount} />

      <section className="mx-auto max-w-[1280px] px-[clamp(20px,4vw,48px)] pt-10 pb-18">
        {actionError && (
          <div role="alert" className="mb-6 rounded-input border border-accent/30 bg-accent-tint px-4 py-3 text-[14px] leading-relaxed text-accent-tint-text">
            {actionError}
          </div>
        )}

        {recipesLoading && !recipes && (
          <LoadingState variant="list" count={4} label="Loading your recipes" />
        )}

        {!recipesLoading && recipesError && (
          <ErrorState
            title="Could not load your recipes"
            message={recipesError}
            onRetry={retryRecipes}
          />
        )}

        {!recipesError && recipes && recipes.content.length === 0 && (
          <EmptyState
            title="No recipes yet"
            description="Share your first dish with the RecipeHub community."
            action={
              <Link
                to="/recipes/new"
                className="inline-flex min-h-11 items-center justify-center rounded-pill bg-ink px-5 text-[15px] font-medium text-page no-underline hover:bg-accent"
              >
                Add a recipe
              </Link>
            }
          />
        )}

        {!recipesError && recipes && recipes.content.length > 0 && (
          <>
            {recipesLoading && <LoadingState variant="inline" label="Loading your recipes" />}
            <div className="overflow-x-auto">
              <table className="w-full min-w-[680px] border-collapse text-left">
                <thead>
                  <tr className="border-b border-line">
                    <th scope="col" className="w-[38%] py-3.5 pr-4 text-eyebrow font-semibold text-muted">Recipe</th>
                    <th scope="col" className="w-[16%] px-4 py-3.5 text-eyebrow font-semibold text-muted">Category</th>
                    <th scope="col" className="w-[16%] px-4 py-3.5 text-eyebrow font-semibold text-muted">Status</th>
                    <th scope="col" className="w-[16%] px-4 py-3.5 text-eyebrow font-semibold text-muted">Updated</th>
                    <th scope="col" className="w-[14%] px-4 py-3.5"><span className="sr-only">Actions</span></th>
                  </tr>
                </thead>
                <tbody>
                  {recipes.content.map((recipe) => (
                    <tr key={recipe.id} className="border-b border-line">
                      <td className="py-5 pr-4">
                        <div className="flex items-center gap-4">
                          <RecipeImage
                            recipeId={recipe.id}
                            title={recipe.title}
                            imageUrl={recipe.imageUrl}
                            variant="thumbnail"
                          />
                          <div className="flex min-w-0 flex-col gap-0.5">
                            <Link
                              to={`/recipes/${recipe.id}`}
                              className="font-display text-[20px] leading-tight font-medium tracking-[-0.015em] text-ink no-underline hover:text-accent"
                            >
                              {recipe.title}
                            </Link>
                            <span className="text-[13px] text-muted">{formatRecipeMeta(recipe)}</span>
                          </div>
                        </div>
                      </td>
                      <td className="px-4 py-5 text-[15px]">{recipe.category.name}</td>
                      <td className="px-4 py-5"><StatusBadge status={recipe.status} /></td>
                      <td className="px-4 py-5 text-[15px] text-muted">{formatRelativeDate(recipe.updatedAt)}</td>
                      <td className="px-4 py-5">
                        <div className="flex justify-end gap-1">
                          <Link
                            to={`/recipes/${recipe.id}/edit`}
                            aria-label={`Edit ${recipe.title}`}
                            className="inline-flex h-11 w-11 items-center justify-center rounded-full text-ink no-underline hover:bg-accent-tint"
                          >
                            <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.7" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
                              <path d="M4 20h4L19 9l-4-4L4 16v4zM13.5 6.5l4 4" />
                            </svg>
                          </Link>
                          <button
                            type="button"
                            aria-label={`Delete ${recipe.title}`}
                            onClick={() => setPendingDelete(recipe)}
                            className="inline-flex h-11 w-11 items-center justify-center rounded-full text-ink hover:bg-accent-tint hover:text-accent"
                          >
                            <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.7" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
                              <path d="M4 7h16M10 11v6M14 11v6M6 7l1 13h10l1-13M9 7V4h6v3" />
                            </svg>
                          </button>
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <Pagination page={page} totalPages={recipes.totalPages} onPageChange={changePage} />
          </>
        )}
      </section>

      <section className="mx-auto flex max-w-[1280px] flex-col gap-8 px-[clamp(20px,4vw,48px)] pb-28">
        <div className="flex flex-wrap items-baseline justify-between gap-3 border-t border-line pt-14">
          <h2 className="m-0 font-display text-[clamp(28px,3vw,40px)] leading-none font-medium tracking-[-0.03em]">
            Recently saved
          </h2>
          <Link
            to="/dashboard/saved"
            className="inline-flex min-h-11 items-center py-2.5 text-[15px] font-medium text-ink underline decoration-ink underline-offset-4 hover:text-accent"
          >
            See all saved
          </Link>
        </div>

        {savedError && (
          <ErrorState
            title="Could not load your saved recipes"
            message={savedError}
            onRetry={retrySaved}
          />
        )}

        {!savedError && !saved && (
          <LoadingState variant="cards" count={3} label="Loading saved recipes" />
        )}

        {!savedError && saved && saved.content.length === 0 && (
          <EmptyState
            title="Nothing saved yet"
            description="Tap Save on any recipe to keep it here for later."
            action={
              <Link
                to="/recipes"
                className="inline-flex min-h-11 items-center justify-center rounded-pill bg-ink px-5 text-[15px] font-medium text-page no-underline hover:bg-accent"
              >
                Browse recipes
              </Link>
            }
          />
        )}

        {!savedError && saved && saved.content.length > 0 && (
          <div className="grid grid-cols-1 gap-x-7 gap-y-9 sm:grid-cols-2 lg:grid-cols-3">
            {saved.content.map((item) => (
              <RecipeCard key={item.recipeId} recipe={item.recipe} variant="saved" />
            ))}
          </div>
        )}
      </section>

      <ConfirmDialog
        open={pendingDelete !== null}
        title="Delete recipe?"
        description={
          pendingDelete
            ? `This will remove “${pendingDelete.title}” from RecipeHub. Saved copies will disappear from favorites.`
            : ''
        }
        confirmLabel="Delete recipe"
        destructive
        loading={deleting}
        onConfirm={() => void confirmDelete()}
        onCancel={() => setPendingDelete(null)}
      />
    </>
  );
}
