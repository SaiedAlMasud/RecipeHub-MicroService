import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { EmptyState } from '../../../components/ui/EmptyState';
import { ErrorState } from '../../../components/ui/ErrorState';
import { LoadingState } from '../../../components/ui/LoadingState';
import { Pagination } from '../../../components/ui/Pagination';
import { genericErrorMessage } from '../../../lib/errorMessages';
import type { FavoriteItem, PageResponse } from '../../../types/api';
import { favoriteApi } from '../../favorites/api/favoriteApi';
import { RecipeCard } from '../../recipes/components/RecipeCard';
import { DashboardTabs } from '../components/DashboardTabs';
import { KitchenHeader } from '../components/KitchenHeader';

const PAGE_SIZE = 9;

export function SavedRecipesPage() {
  const [page, setPage] = useState(1);
  const [saved, setSaved] = useState<PageResponse<FavoriteItem> | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [reloadKey, setReloadKey] = useState(0);
  const [removingId, setRemovingId] = useState<string | null>(null);
  const [actionError, setActionError] = useState<string | null>(null);

  useEffect(() => {
    const controller = new AbortController();
    let alive = true;
    favoriteApi
      .list(page, PAGE_SIZE, controller.signal)
      .then((response) => {
        if (alive) setSaved(response);
      })
      .catch((fetchError: unknown) => {
        if (alive) {
          setError(genericErrorMessage(fetchError, 'We could not load your saved recipes. Please try again.'));
        }
      })
      .finally(() => {
        if (alive) setLoading(false);
      });
    return () => {
      alive = false;
      controller.abort();
    };
  }, [page, reloadKey]);

  const removeFavorite = async (item: FavoriteItem) => {
    if (removingId) return;
    setRemovingId(item.recipeId);
    setActionError(null);
    try {
      await favoriteApi.remove(item.recipeId);
      const emptyPageAfterRemoval = saved?.content.length === 1 && page > 1;
      setLoading(true);
      setError(null);
      if (emptyPageAfterRemoval) setPage(page - 1);
      else setReloadKey((value) => value + 1);
    } catch (removeError) {
      setActionError(genericErrorMessage(removeError, 'We could not remove this recipe from your saved recipes. Please try again.'));
    } finally {
      setRemovingId(null);
    }
  };

  const retry = () => {
    setError(null);
    setLoading(true);
    setReloadKey((value) => value + 1);
  };

  const changePage = (nextPage: number) => {
    setError(null);
    setLoading(true);
    setPage(nextPage);
  };

  return (
    <>
      <KitchenHeader />
      <DashboardTabs active="saved" savedCount={saved?.totalElements} myRecipeCount={null} />

      <section className="mx-auto flex max-w-[1280px] flex-col gap-8 px-[clamp(20px,4vw,48px)] pt-10 pb-28">
        <div className="flex flex-wrap items-baseline justify-between gap-3">
          <div className="flex flex-col gap-2">
            <h2 className="m-0 font-display text-[clamp(32px,4vw,52px)] leading-none font-medium tracking-[-0.03em]">
              Saved recipes
            </h2>
            <p className="m-0 text-[15px] text-muted">
              {saved ? `${saved.totalElements} ${saved.totalElements === 1 ? 'recipe' : 'recipes'} saved for later` : 'Recipes you saved for later'}
            </p>
          </div>
          <Link
            to="/recipes"
            className="inline-flex min-h-11 items-center gap-2 py-2.5 text-[15px] font-medium text-ink underline decoration-ink underline-offset-4 no-underline hover:text-accent"
          >
            Browse more recipes
          </Link>
        </div>

        {actionError && (
          <div role="alert" className="rounded-input border border-accent/30 bg-accent-tint px-4 py-3 text-[14px] leading-relaxed text-accent-tint-text">
            {actionError}
          </div>
        )}

        {loading && !saved && (
          <LoadingState variant="cards" count={6} label="Loading saved recipes" />
        )}

        {!loading && error && (
          <ErrorState
            title="Could not load your saved recipes"
            message={error}
            onRetry={retry}
          />
        )}

        {!error && saved && saved.content.length === 0 && (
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

        {!error && saved && saved.content.length > 0 && (
          <>
            {loading && <LoadingState variant="inline" label="Loading saved recipes" />}
            <div className="grid grid-cols-1 gap-x-7 gap-y-9 sm:grid-cols-2 lg:grid-cols-3">
              {saved.content.map((item) => (
                <div key={item.recipeId} className="flex flex-col gap-3">
                  <RecipeCard recipe={item.recipe} variant="saved" />
                  <button
                    type="button"
                    disabled={removingId === item.recipeId}
                    aria-label={`Remove ${item.recipe.title} from saved recipes`}
                    onClick={() => void removeFavorite(item)}
                    className="inline-flex min-h-11 items-center gap-2 self-start rounded-pill border border-line bg-surface px-4 text-[14px] font-medium text-ink hover:border-accent hover:text-accent disabled:cursor-not-allowed disabled:opacity-50"
                  >
                    <svg width="16" height="16" viewBox="0 0 24 24" fill="currentColor" stroke="currentColor" strokeWidth="1.6" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
                      <path d="M12 20s-7-4.4-9-9.2C1.8 7.5 4 4.5 7 4.5c2 0 3.3 1 5 3 1.7-2 3-3 5-3 3 0 5.2 3 4 6.3C19 15.6 12 20 12 20z" />
                    </svg>
                    {removingId === item.recipeId ? 'Removing…' : 'Remove from saved'}
                  </button>
                </div>
              ))}
            </div>
            <Pagination page={page} totalPages={saved.totalPages} onPageChange={changePage} />
          </>
        )}
      </section>
    </>
  );
}
