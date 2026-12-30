import { Link } from 'react-router-dom';
import { PageContainer } from '../../../components/layout/PageContainer';

export function MyKitchenPage() {
  return (
    <PageContainer>
      <section className="py-20 md:py-28">
        <div className="max-w-3xl">
          <p className="text-eyebrow m-0 mb-4 text-accent">Account</p>
          <h1 className="m-0 text-[clamp(40px,6vw,72px)] leading-[0.98] font-medium tracking-[-0.035em]">
            My kitchen
          </h1>
          <p className="mt-5 mb-0 max-w-2xl text-[17px] leading-relaxed text-muted">
            Your recipes, saved recipes, and profile live here.
          </p>
        </div>

        <div className="mt-10 flex flex-wrap gap-3">
          <Link
            to="/dashboard/profile"
            className="inline-flex min-h-11 items-center rounded-pill bg-ink px-5 text-[15px] font-medium text-page no-underline hover:bg-ink/90"
          >
            View profile
          </Link>
          <Link
            to="/dashboard/profile/edit"
            className="inline-flex min-h-11 items-center rounded-pill border border-line px-5 text-[15px] font-medium text-ink no-underline hover:border-ink"
          >
            Edit profile
          </Link>
        </div>

        <div className="mt-8 rounded-card border border-line bg-surface p-8 md:p-10">
          <p className="m-0 text-[15px] leading-relaxed text-muted">
            Recipe and saved-recipe lists will be added in the recipe phase.
          </p>
        </div>
      </section>
    </PageContainer>
  );
}
