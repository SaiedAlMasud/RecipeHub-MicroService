import { useEffect, useState, type FormEvent } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { PageContainer } from '../../../components/layout/PageContainer';
import { ErrorState } from '../../../components/ui/ErrorState';
import { LoadingState } from '../../../components/ui/LoadingState';
import { formatMinutes, formatDifficulty } from '../../../lib/format';
import { genericErrorMessage } from '../../../lib/errorMessages';
import type { HomeResponse } from '../../../types/api';
import { useAuth } from '../../auth/AuthContext';
import { recipeApi } from '../api/recipeApi';
import { RecipeCard } from '../components/RecipeCard';
import { RecipeImage } from '../components/RecipeImage';

const HOW_IT_WORKS = [
  {
    number: '1',
    title: 'Create your account',
    description: 'Sign up with your email in a few seconds.',
  },
  {
    number: '2',
    title: 'Add your recipe',
    description: 'Write the ingredients and steps, add a photo, and publish.',
  },
  {
    number: '3',
    title: 'Let people cook it',
    description: 'Cooks everywhere can discover, save and make your dish.',
  },
];

export function HomePage() {
  const navigate = useNavigate();
  const { status } = useAuth();
  const [query, setQuery] = useState('');
  const [home, setHome] = useState<HomeResponse | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    const alive = { current: true };
    recipeApi
      .getHome(controller.signal)
      .then((response) => {
        if (alive.current) setHome(response);
      })
      .catch((fetchError: unknown) => {
        if (alive.current) {
          setError(genericErrorMessage(fetchError, 'We could not load the home page. Please try again.'));
        }
      })
      .finally(() => {
        if (alive.current) setLoading(false);
      });
    return () => {
      alive.current = false;
      controller.abort();
    };
  }, [reloadKey]);

  const retry = () => {
    setHome(null);
    setError(null);
    setLoading(true);
    setReloadKey((value) => value + 1);
  };

  const onSearch = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const trimmed = query.trim();
    navigate(trimmed ? `/recipes?q=${encodeURIComponent(trimmed)}` : '/recipes');
  };

  const featured = home?.featured ?? [];
  const popular = home?.popular ?? [];
  const showcase = featured[0];

  return (
    <>
      <section className="mx-auto flex max-w-[1280px] flex-wrap items-center gap-x-16 gap-y-14 px-[clamp(20px,4vw,48px)] pt-16 pb-24">
        <div className="flex min-w-0 flex-[1_1_480px] flex-col gap-7">
          <p className="text-eyebrow m-0 text-accent">Share · Discover · Cook</p>
          <h1 className="m-0 font-display text-[clamp(44px,5.8vw,84px)] leading-none font-medium tracking-[-0.035em] text-balance">
            Recipes from home cooks, for home cooks.
          </h1>
          <p className="m-0 max-w-[30em] text-[clamp(17px,1.4vw,20px)] leading-[1.6] text-pretty text-muted">
            Discover, share, and enjoy thousands of delicious recipes from passionate home cooks and professional chefs around the world.
          </p>
          <form onSubmit={onSearch} className="flex max-w-[560px] flex-wrap gap-3" role="search">
            <label htmlFor="home-search" className="sr-only">
              Search recipes
            </label>
            <input
              id="home-search"
              type="search"
              value={query}
              onChange={(event) => setQuery(event.target.value)}
              placeholder="Search recipes or ingredients"
              className="min-h-14 min-w-[260px] flex-[1_1_260px] rounded-pill border border-line bg-surface px-5.5 text-[16px] text-ink placeholder:text-muted focus:border-ink focus:outline-none focus:ring-3 focus:ring-ink/12"
            />
            <button
              type="submit"
              className="inline-flex min-h-14 items-center justify-center rounded-pill bg-ink px-7 text-[16px] font-medium text-page hover:bg-accent hover:text-page"
            >
              Browse recipes
            </button>
          </form>
        </div>

        <div className="relative mx-auto aspect-[1/1.02] w-full min-w-0 max-w-[560px] flex-[1_1_380px]" aria-hidden="true">
          <div className="absolute top-[6%] left-0 aspect-[4/5] w-[60%] overflow-hidden rounded-panel bg-[#F2E8D8]">
            <div className="absolute top-1/2 left-1/2 aspect-square w-[78%] -translate-x-1/2 -translate-y-1/2 rounded-full bg-white/75">
              <div className="absolute inset-[20%] rounded-full bg-[#D9A441]" />
            </div>
          </div>
          <div className="absolute top-0 right-0 aspect-square w-[36%] overflow-hidden rounded-panel bg-[#E9EEE2]">
            <div className="absolute top-1/2 left-1/2 aspect-square w-[76%] -translate-x-1/2 -translate-y-1/2 rounded-full bg-white/75">
              <div className="absolute inset-[22%] rounded-full bg-[#7C9A5B]" />
            </div>
          </div>
          <div className="absolute right-[4%] bottom-0 aspect-[1/1.1] w-[46%] overflow-hidden rounded-panel bg-[#F6E1D6]">
            <div className="absolute top-1/2 left-1/2 aspect-square w-[76%] -translate-x-1/2 -translate-y-1/2 rounded-full bg-white/75">
              <div className="absolute inset-[20%] rounded-full bg-[#B5532B]" />
            </div>
          </div>
          <div className="absolute bottom-[6%] left-[6%] flex flex-col gap-0.5 rounded-[18px] border border-line bg-surface px-4.5 py-3.5">
            <span className="font-display text-[17px] font-medium tracking-[-0.01em]">
              {showcase?.title ?? 'Shorshe Ilish'}
            </span>
            <span className="text-[13px] text-muted">
              {showcase
                ? `${formatMinutes(showcase.totalMinutes)} · ${formatDifficulty(showcase.difficulty)}`
                : '40 min · Medium'}
            </span>
          </div>
        </div>
      </section>

      {loading && (
        <PageContainer className="pb-24">
          <LoadingState variant="cards" count={3} label="Loading recipes" />
        </PageContainer>
      )}

      {!loading && error && (
        <PageContainer className="pb-24">
          <ErrorState
            title="Could not load recipes"
            message={error}
            onRetry={retry}
          />
        </PageContainer>
      )}

      {!loading && !error && home && (
        <>
          <section className="mx-auto flex max-w-[1280px] flex-wrap items-center gap-x-5 gap-y-4 px-[clamp(20px,4vw,48px)] pb-24">
            <span className="mr-2 text-[14px] text-muted">Browse by</span>
            {home.categories.map((category) => (
              <Link
                key={category.id}
                to={`/recipes?category=${encodeURIComponent(category.slug)}`}
                className="inline-flex min-h-11 items-center rounded-pill border border-line bg-surface px-5 text-[15px] text-ink no-underline hover:border-ink hover:bg-ink hover:text-page"
              >
                {category.name}
              </Link>
            ))}
            <Link
              to="/recipes?cookTime=under30"
              className="inline-flex min-h-11 items-center rounded-pill border border-line bg-surface px-5 text-[15px] text-ink no-underline hover:border-ink hover:bg-ink hover:text-page"
            >
              Quick &amp; easy
            </Link>
          </section>

          <section id="featured" className="mx-auto flex max-w-[1280px] flex-col gap-10 px-[clamp(20px,4vw,48px)] pb-28">
            <div className="flex flex-wrap items-baseline justify-between gap-3">
              <h2 className="m-0 font-display text-[clamp(32px,3.6vw,48px)] leading-[1.05] font-medium tracking-[-0.03em]">
                Featured recipes
              </h2>
              <Link
                to="/recipes"
                className="inline-flex min-h-11 items-center py-2.5 text-[15px] font-medium text-ink underline decoration-ink underline-offset-4 hover:text-accent"
              >
                View all
              </Link>
            </div>
            {featured.length > 0 ? (
              <div className="grid grid-cols-1 gap-x-7 gap-y-10 sm:grid-cols-2 lg:grid-cols-3">
                {featured.map((recipe) => (
                  <RecipeCard key={recipe.id} recipe={recipe} variant="featured" />
                ))}
              </div>
            ) : (
              <p className="m-0 text-[15px] text-muted">No featured recipes yet.</p>
            )}
          </section>

          <section id="popular" className="mx-auto flex max-w-[1280px] flex-wrap gap-x-16 gap-y-10 px-[clamp(20px,4vw,48px)] pb-28">
            <div className="flex max-w-[380px] flex-[1_1_280px] flex-col gap-5">
              <h2 className="m-0 font-display text-[clamp(32px,3.6vw,48px)] leading-[1.05] font-medium tracking-[-0.03em]">
                Popular right now
              </h2>
              <p className="m-0 text-[16px] leading-[1.6] text-muted">
                The recipes cooks are saving and making this week.
              </p>
            </div>
            <div className="flex min-w-0 flex-[2_1_520px] flex-col border-t border-line">
              {popular.map((recipe, index) => (
                <Link
                  key={recipe.id}
                  to={`/recipes/${recipe.id}`}
                  className="group flex items-center gap-x-6 gap-y-5 border-b border-line py-5 text-ink no-underline transition-all hover:bg-surface hover:px-5"
                >
                  <span className="flex-[0_0_44px] font-display text-[28px] text-muted">
                    {String(index + 1).padStart(2, '0')}
                  </span>
                  <div className="flex-[0_0_72px]">
                    <RecipeImage
                      recipeId={recipe.id}
                      title={recipe.title}
                      imageUrl={recipe.imageUrl}
                      variant="thumbnail"
                      className="!h-[72px] !w-[72px] !rounded-[16px]"
                    />
                  </div>
                  <div className="flex min-w-0 flex-[1_1_200px] flex-col gap-1">
                    <span className="font-display text-[24px] leading-[1.15] font-medium tracking-[-0.02em]">
                      {recipe.title}
                    </span>
                    <span className="text-[14px] text-muted">
                      {recipe.category.name} · {formatMinutes(recipe.totalMinutes)} · {formatDifficulty(recipe.difficulty)}
                    </span>
                  </div>
                  <svg
                    width="24"
                    height="24"
                    viewBox="0 0 24 24"
                    fill="none"
                    stroke="currentColor"
                    strokeWidth="1.6"
                    strokeLinecap="round"
                    strokeLinejoin="round"
                    aria-hidden="true"
                    className="transition-transform group-hover:translate-x-1 group-hover:-translate-y-1"
                  >
                    <path d="M7 17L17 7M8 7h9v9" />
                  </svg>
                </Link>
              ))}
            </div>
          </section>

          <section className="mx-auto max-w-[1280px] px-[clamp(20px,4vw,48px)] pb-28">
            <div className="grid grid-cols-1 gap-x-12 gap-y-10 border-t border-line pt-18 sm:grid-cols-2 lg:grid-cols-3">
              {HOW_IT_WORKS.map((step) => (
                <div key={step.number} className="flex flex-col gap-3.5">
                  <span className="font-display text-[56px] leading-none text-accent">
                    {step.number}
                  </span>
                  <h3 className="m-0 text-[20px] font-semibold tracking-[-0.01em]">
                    {step.title}
                  </h3>
                  <p className="m-0 text-[16px] leading-[1.6] text-muted">
                    {step.description}
                  </p>
                </div>
              ))}
            </div>
          </section>

          <section className="mx-auto max-w-[1280px] px-[clamp(20px,4vw,48px)] pb-28">
            <div className="flex flex-wrap items-center justify-between gap-x-12 gap-y-8 rounded-panel bg-ink p-[clamp(40px,6vw,88px)] text-page">
              <h2 className="m-0 flex-[1_1_420px] font-display text-[clamp(34px,4.4vw,60px)] leading-[1.02] font-medium tracking-[-0.035em] text-balance">
                Got a recipe worth sharing?
              </h2>
              <Link
                to={status === 'authenticated' ? '/recipes/new' : '/register'}
                className="inline-flex min-h-14 items-center justify-center rounded-pill bg-accent px-8 text-[16px] font-medium text-white no-underline hover:bg-accent-hover"
              >
                {status === 'authenticated' ? 'Share a recipe' : 'Create a free account'}
              </Link>
            </div>
          </section>
        </>
      )}
    </>
  );
}
