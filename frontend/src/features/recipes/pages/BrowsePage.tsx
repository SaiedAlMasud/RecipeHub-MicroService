import { useEffect, useState, type FormEvent } from 'react';
import { useSearchParams } from 'react-router-dom';
import { ErrorState } from '../../../components/ui/ErrorState';
import { EmptyState } from '../../../components/ui/EmptyState';
import { LoadingState } from '../../../components/ui/LoadingState';
import { Pagination } from '../../../components/ui/Pagination';
import { genericErrorMessage } from '../../../lib/errorMessages';
import type {
  Category,
  CookTimeFilter,
  Difficulty,
  PageResponse,
  RecipeSort,
  RecipeSummary,
} from '../../../types/api';
import { recipeApi } from '../api/recipeApi';
import { RecipeCard } from '../components/RecipeCard';

const DIFFICULTIES: Array<{ value: Difficulty; label: string }> = [
  { value: 'EASY', label: 'Easy' },
  { value: 'MEDIUM', label: 'Medium' },
  { value: 'HARD', label: 'Hard' },
];

const COOK_TIMES: Array<{ value: CookTimeFilter; label: string }> = [
  { value: 'under30', label: 'Under 30 min' },
  { value: '30to60', label: '30 to 60 min' },
  { value: 'over60', label: 'Over 60 min' },
];

const SORTS: Array<{ value: RecipeSort; label: string }> = [
  { value: 'newest', label: 'Newest first' },
  { value: 'popular', label: 'Most popular' },
  { value: 'quickest', label: 'Quickest' },
];

function splitValues(values: string[]): string[] {
  return values
    .flatMap((value) => value.split(','))
    .map((value) => value.trim())
    .filter(Boolean);
}

function parsePositiveInt(value: string | null, fallback: number): number {
  if (!value) return fallback;
  const parsed = Number(value);
  if (!Number.isInteger(parsed) || parsed < 1) return fallback;
  return parsed;
}

function parseSort(value: string | null): RecipeSort {
  return value === 'popular' || value === 'quickest' ? value : 'newest';
}

export function BrowsePage() {
  const [searchParams, setSearchParams] = useSearchParams();
  const searchKey = searchParams.toString();

  const q = searchParams.get('q')?.trim() ?? '';
  const selectedCategories = splitValues(searchParams.getAll('category'));
  const selectedDifficulties = splitValues(searchParams.getAll('difficulty'))
    .map((value) => value.toUpperCase())
    .filter((value): value is Difficulty => ['EASY', 'MEDIUM', 'HARD'].includes(value));
  const selectedCookTimes = splitValues(searchParams.getAll('cookTime')).filter(
    (value): value is CookTimeFilter => ['under30', '30to60', 'over60'].includes(value),
  );
  const sort = parseSort(searchParams.get('sort'));
  const page = parsePositiveInt(searchParams.get('page'), 1);
  const size = Math.min(50, parsePositiveInt(searchParams.get('size'), 9));

  const [categories, setCategories] = useState<Category[] | null>(null);
  const [categoriesError, setCategoriesError] = useState<string | null>(null);
  const [result, setResult] = useState<PageResponse<RecipeSummary> | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    let alive = true;
    recipeApi
      .getCategories(controller.signal)
      .then((response) => {
        if (alive) setCategories(response);
      })
      .catch((fetchError: unknown) => {
        if (alive) {
          setCategoriesError(genericErrorMessage(fetchError, 'We could not load the filters. Please try again.'));
        }
      });
    return () => {
      alive = false;
      controller.abort();
    };
  }, [reloadKey]);

  useEffect(() => {
    const controller = new AbortController();
    let alive = true;
    recipeApi
      .browseRecipes(
        {
          q: q || undefined,
          category: selectedCategories.length ? selectedCategories : undefined,
          difficulty: selectedDifficulties.length ? selectedDifficulties : undefined,
          cookTime: selectedCookTimes.length ? selectedCookTimes : undefined,
          sort,
          page,
          size,
        },
        controller.signal,
      )
      .then((response) => {
        if (alive) setResult(response);
      })
      .catch((fetchError: unknown) => {
        if (alive) {
          setError(genericErrorMessage(fetchError, 'We could not load recipes. Please try again.'));
        }
      })
      .finally(() => {
        if (alive) setLoading(false);
      });
    return () => {
      alive = false;
      controller.abort();
    };
    // URL search parameters fully determine the query.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [searchKey, reloadKey]);

  const updateParams = (mutate: (params: URLSearchParams) => void) => {
    const next = new URLSearchParams(searchParams);
    mutate(next);
    setLoading(true);
    setError(null);
    setSearchParams(next);
  };

  const retry = () => {
    setError(null);
    setCategoriesError(null);
    setLoading(true);
    setReloadKey((value) => value + 1);
  };

  const setList = (params: URLSearchParams, key: string, values: string[]) => {
    params.delete(key);
    values.forEach((value) => params.append(key, value));
  };

  const onSearch = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const data = new FormData(event.currentTarget);
    const raw = data.get('q');
    const trimmed = typeof raw === 'string' ? raw.trim() : '';
    updateParams((params) => {
      if (trimmed) params.set('q', trimmed);
      else params.delete('q');
      params.delete('page');
    });
  };

  const toggleCategory = (slug: string, checked: boolean) => {
    updateParams((params) => {
      const next = checked
        ? [...selectedCategories.filter((value) => value !== slug), slug]
        : selectedCategories.filter((value) => value !== slug);
      setList(params, 'category', next);
      params.delete('page');
    });
  };

  const toggleDifficulty = (value: Difficulty, checked: boolean) => {
    updateParams((params) => {
      const next = checked
        ? [...selectedDifficulties.filter((item) => item !== value), value]
        : selectedDifficulties.filter((item) => item !== value);
      setList(params, 'difficulty', next);
      params.delete('page');
    });
  };

  const selectCookTime = (value: CookTimeFilter) => {
    updateParams((params) => {
      setList(params, 'cookTime', [value]);
      params.delete('page');
    });
  };

  const clearFilters = () => {
    setLoading(true);
    setError(null);
    setSearchParams(new URLSearchParams());
  };

  const onSortChange = (value: RecipeSort) => {
    updateParams((params) => {
      if (value === 'newest') params.delete('sort');
      else params.set('sort', value);
      params.delete('page');
    });
  };

  const onPageChange = (nextPage: number) => {
    updateParams((params) => {
      if (nextPage <= 1) params.delete('page');
      else params.set('page', String(nextPage));
    });
    window.scrollTo?.({ top: 0, behavior: 'smooth' });
  };

  const totalElements = result?.totalElements ?? 0;

  return (
    <>
      <section className="mx-auto flex max-w-[1280px] flex-col gap-8 px-[clamp(20px,4vw,48px)] pt-12 pb-10">
        <div className="flex flex-col gap-3">
          <h1 className="m-0 font-display text-[clamp(40px,5vw,72px)] leading-none font-medium tracking-[-0.035em]">
            Browse recipes
          </h1>
          <p className="m-0 text-[17px] text-muted">Find your next favourite dish.</p>
        </div>

        <div className="flex flex-wrap gap-3">
          <form onSubmit={onSearch} className="flex min-w-0 flex-[1_1_320px] gap-3" role="search">
            <div className="relative flex-1">
              <label htmlFor="recipe-search" className="sr-only">
                Search recipes
              </label>
              <svg
                width="20"
                height="20"
                viewBox="0 0 24 24"
                fill="none"
                stroke="#6B6760"
                strokeWidth="1.8"
                strokeLinecap="round"
                strokeLinejoin="round"
                aria-hidden="true"
                className="absolute top-[18px] left-5"
              >
                <circle cx="11" cy="11" r="7" />
                <path d="M20 20l-4-4" />
              </svg>
              <input
                key={q}
                id="recipe-search"
                name="q"
                type="search"
                defaultValue={q}
                placeholder="Search by name or ingredient"
                className="min-h-14 w-full rounded-pill border border-line bg-surface pr-5.5 pl-13 text-[16px] text-ink placeholder:text-muted focus:border-ink focus:outline-none focus:ring-3 focus:ring-ink/12"
              />
            </div>
          </form>
          <div className="flex flex-[0_1_220px] flex-col">
            <label htmlFor="recipe-sort" className="sr-only">
              Sort recipes
            </label>
            <select
              id="recipe-sort"
              value={sort}
              onChange={(event) => onSortChange(event.target.value as RecipeSort)}
              className="min-h-14 rounded-pill border border-line bg-surface px-5 text-[16px] text-ink focus:border-ink focus:outline-none focus:ring-3 focus:ring-ink/12"
            >
              {SORTS.map((option) => (
                <option key={option.value} value={option.value}>
                  {option.label}
                </option>
              ))}
            </select>
          </div>
        </div>
      </section>

      <section className="mx-auto flex max-w-[1280px] flex-wrap items-start gap-x-14 gap-y-10 px-[clamp(20px,4vw,48px)] pb-24">
        <aside className="flex flex-[0_0_220px] flex-col gap-8 pt-2">
          <div className="flex flex-col gap-1.5">
            <span className="text-eyebrow mb-1.5 text-muted">Category</span>
            {categories?.map((category) => (
              <label key={category.id} className="flex min-h-9 cursor-pointer items-center gap-3 text-[15px]">
                <input
                  type="checkbox"
                  checked={selectedCategories.includes(category.slug)}
                  onChange={(event) => toggleCategory(category.slug, event.target.checked)}
                  className="m-0 h-[18px] w-[18px] accent-[#C73E1D]"
                />
                {category.name}
              </label>
            ))}
          </div>
          <div className="flex flex-col gap-1.5">
            <span className="text-eyebrow mb-1.5 text-muted">Difficulty</span>
            {DIFFICULTIES.map((difficulty) => (
              <label key={difficulty.value} className="flex min-h-9 cursor-pointer items-center gap-3 text-[15px]">
                <input
                  type="checkbox"
                  checked={selectedDifficulties.includes(difficulty.value)}
                  onChange={(event) => toggleDifficulty(difficulty.value, event.target.checked)}
                  className="m-0 h-[18px] w-[18px] accent-[#C73E1D]"
                />
                {difficulty.label}
              </label>
            ))}
          </div>
          <div className="flex flex-col gap-1.5">
            <span className="text-eyebrow mb-1.5 text-muted">Cooking time</span>
            {COOK_TIMES.map((option) => (
              <label key={option.value} className="flex min-h-9 cursor-pointer items-center gap-3 text-[15px]">
                <input
                  type="radio"
                  name="cookTime"
                  checked={selectedCookTimes[0] === option.value}
                  onChange={() => selectCookTime(option.value)}
                  className="m-0 h-[18px] w-[18px] accent-[#C73E1D]"
                />
                {option.label}
              </label>
            ))}
          </div>
          <button
            type="button"
            onClick={clearFilters}
            className="self-start border-b border-ink pb-0.5 text-[15px] text-ink hover:text-accent"
          >
            Clear filters
          </button>
        </aside>

        <div className="flex min-w-0 flex-[1_1_640px] flex-col gap-10">
          {(error || categoriesError) && (
            <ErrorState
              title="Could not load recipes"
              message={error ?? categoriesError ?? 'Please try again.'}
              onRetry={retry}
            />
          )}

          {!error && !categoriesError && loading && (
            <LoadingState variant="cards" count={9} label="Loading recipes" />
          )}

          {!error && !categoriesError && !loading && result && (
            <>
              <p className="m-0 text-[15px] text-muted">
                Showing {totalElements} {totalElements === 1 ? 'recipe' : 'recipes'}
              </p>
              {result.content.length === 0 ? (
                <EmptyState
                  title="No recipes found"
                  description="Try adjusting your search or filters to find your next dish."
                  action={
                    <button
                      type="button"
                      onClick={clearFilters}
                      className="inline-flex min-h-11 items-center justify-center rounded-pill bg-ink px-5 text-[15px] font-medium text-page hover:bg-accent"
                    >
                      Clear filters
                    </button>
                  }
                />
              ) : (
                <div className="grid grid-cols-1 gap-x-7 gap-y-11 sm:grid-cols-2 xl:grid-cols-3">
                  {result.content.map((recipe) => (
                    <RecipeCard key={recipe.id} recipe={recipe} variant="grid" />
                  ))}
                </div>
              )}
              <Pagination page={page} totalPages={result.totalPages} onPageChange={onPageChange} />
            </>
          )}
        </div>
      </section>
    </>
  );
}
