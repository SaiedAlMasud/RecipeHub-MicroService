import { Outlet, useLocation } from 'react-router-dom';
import { Logo } from '../ui/Logo';

interface DecorativePanelProps {
  variant: 'login' | 'register';
}

function DecorativePanel({ variant }: DecorativePanelProps) {
  const isRegister = variant === 'register';

  return (
    <aside
      aria-hidden="true"
      className={`relative flex min-h-[420px] min-w-0 flex-[1_1_440px] flex-col justify-end gap-4 overflow-hidden rounded-panel p-[clamp(28px,4vw,56px)] md:min-h-[560px] ${
        isRegister ? 'bg-[#E9EEE2]' : 'bg-[#F2E8D8]'
      }`}
    >
      <div className="absolute top-[36%] left-1/2 aspect-square w-[66%] max-w-[520px] -translate-x-1/2 -translate-y-1/2 rounded-full bg-white/75">
        <div
          className={`absolute inset-[16%] rounded-full ${
            isRegister ? 'bg-[#7C9A5B]' : 'bg-[#D9A441]'
          }`}
        />
        <div className="absolute top-[32%] left-[32%] aspect-square w-[15%] rounded-full bg-[#E0A33A]" />
        <div className="absolute top-[52%] left-[56%] aspect-square w-[11%] rounded-full bg-accent" />
      </div>

      <div className="relative flex flex-col gap-2">
        <p className="m-0 font-display text-[clamp(30px,3vw,44px)] leading-[1.05] font-medium tracking-[-0.03em]">
          {isRegister
            ? 'Your recipes deserve a table.'
            : 'Share. Discover. Cook.'}
        </p>
        <p
          className={`m-0 max-w-[28em] text-base leading-[1.55] ${
            isRegister ? 'text-[#4A4F44]' : 'text-[#4F4B44]'
          }`}
        >
          {isRegister
            ? 'Join RecipeHub and share your delicious recipes with cooks everywhere.'
            : 'Your saved recipes and your own dishes are waiting.'}
        </p>
      </div>
    </aside>
  );
}

export function AuthLayout() {
  const { pathname } = useLocation();
  const variant = pathname.startsWith('/register') ? 'register' : 'login';

  return (
    <div className="flex min-h-screen flex-wrap gap-6 bg-page p-6 text-ink">
      {variant === 'register' && <DecorativePanel variant={variant} />}

      <main className="flex min-w-0 flex-[1_1_440px] flex-col px-[clamp(8px,4vw,64px)] pt-2 pb-6">
        <Logo className="self-start" />
        <div className="mx-auto flex w-full max-w-[440px] flex-1 flex-col justify-center py-8">
          <Outlet />
        </div>
      </main>

      {variant === 'login' && <DecorativePanel variant={variant} />}
    </div>
  );
}
