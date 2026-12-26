import { Link } from 'react-router-dom';
import { Logo } from '../ui/Logo';

const exploreLinks = [
  { label: 'Home', to: '/' },
  { label: 'Browse recipes', to: '/recipes' },
  { label: 'Featured recipes', to: '/#featured' },
  { label: 'Popular recipes', to: '/#popular' },
];

export function SiteFooter() {
  return (
    <footer className="w-full bg-page text-ink">
      <div className="page-container">
        <div className="flex flex-wrap gap-x-16 gap-y-12 border-t border-line pt-16 pb-10">
          <div className="flex min-w-[280px] flex-[1.4_1_280px] flex-col gap-4">
            <Logo className="w-fit py-0" />
            <p className="m-0 max-w-[26em] text-[15px] leading-relaxed text-muted">
              Share. Discover. Cook. A home for recipes from passionate home
              cooks and professional chefs.
            </p>
          </div>

          <div className="flex min-w-[160px] flex-[1_1_160px] flex-col gap-3 text-[15px]">
            <span className="text-eyebrow text-muted">Explore</span>
            {exploreLinks.map((link) => (
              <Link
                key={link.label}
                to={link.to}
                className="inline-flex min-h-11 items-center text-ink opacity-80 no-underline hover:opacity-100"
              >
                {link.label}
              </Link>
            ))}
          </div>

          <div className="flex min-w-[220px] flex-[1.2_1_220px] flex-col gap-3 text-[15px]">
            <span className="text-eyebrow text-muted">Contact</span>
            <p className="m-0 text-muted">Contact details coming soon.</p>
          </div>
        </div>

        <div className="flex flex-wrap items-center justify-between gap-x-6 gap-y-3 border-t border-line py-6 pb-10 text-sm text-muted">
          <span>© 2026 RecipeHub. All rights reserved.</span>
          <span>Social links coming soon.</span>
        </div>
      </div>
    </footer>
  );
}
