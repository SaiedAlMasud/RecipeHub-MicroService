import { Link } from 'react-router-dom';
import { PageContainer } from '../../components/layout/PageContainer';

export function NotFoundPage() {
  return (
    <PageContainer>
      <section className="py-24 md:py-32">
        <p className="text-eyebrow m-0 mb-4 text-accent">404</p>
        <h1 className="m-0 max-w-3xl text-[clamp(40px,6vw,72px)] leading-[0.98] font-medium tracking-[-0.035em]">
          Page not found
        </h1>
        <p className="mt-5 mb-0 max-w-xl text-[17px] leading-relaxed text-muted">
          The page you are looking for does not exist or may have moved.
        </p>
        <Link
          to="/"
          className="mt-8 inline-flex min-h-11 items-center rounded-pill bg-ink px-6 font-medium text-page no-underline hover:bg-ink/90"
        >
          Back to home
        </Link>
      </section>
    </PageContainer>
  );
}
