import { PageContainer } from '../layout/PageContainer';

interface PlaceholderPageProps {
  eyebrow: string;
  title: string;
  description: string;
}

export function PlaceholderPage({
  eyebrow,
  title,
  description,
}: PlaceholderPageProps) {
  return (
    <PageContainer>
      <section className="py-20 md:py-28">
        <div className="max-w-3xl">
          <p className="text-eyebrow m-0 mb-4 text-accent">{eyebrow}</p>
          <h1 className="m-0 text-[clamp(40px,6vw,72px)] leading-[0.98] font-medium tracking-[-0.035em]">
            {title}
          </h1>
          <p className="mt-5 mb-0 max-w-2xl text-[17px] leading-relaxed text-muted">
            {description}
          </p>
        </div>

        <div className="mt-10 rounded-card border border-line bg-surface p-8 md:p-10">
          <p className="m-0 text-[15px] leading-relaxed text-muted">
            This is a Foundation route placeholder. The full page will be
            implemented in a later approved phase.
          </p>
        </div>
      </section>
    </PageContainer>
  );
}
