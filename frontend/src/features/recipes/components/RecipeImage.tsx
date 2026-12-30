const BACKGROUNDS = ['#F2E8D8', '#E9EEE2', '#F6E1D6', '#F4ECCB', '#EFE4EA', '#E6EAEE'];
const FOODS = [
  '#D9A441',
  '#E0A33A',
  '#E8D9BD',
  '#D8B947',
  '#8A3B1F',
  '#E9B93A',
  '#EADFC9',
  '#7C9A5B',
  '#B5532B',
  '#C9A55B',
];

function hashSeed(seed: string): number {
  let hash = 0;
  for (let index = 0; index < seed.length; index += 1) {
    hash = (hash * 31 + seed.charCodeAt(index)) >>> 0;
  }
  return hash;
}

export interface RecipeImageProps {
  recipeId: string;
  title: string;
  imageUrl: string | null;
  variant?: 'featured' | 'grid' | 'saved' | 'hero' | 'thumbnail' | 'preview';
  className?: string;
}

const variantClasses: Record<NonNullable<RecipeImageProps['variant']>, string> = {
  featured: 'aspect-[5/4] rounded-card',
  grid: 'aspect-[4/3] rounded-[20px]',
  saved: 'aspect-[16/10] rounded-[20px]',
  hero: 'aspect-[2.2/1] rounded-[28px]',
  thumbnail: 'h-[52px] w-[52px] rounded-[14px]',
  preview: 'aspect-[4/3] rounded-[20px]',
};

const plateClasses: Record<NonNullable<RecipeImageProps['variant']>, string> = {
  featured: 'w-[62%]',
  grid: 'w-[62%]',
  saved: 'w-[46%]',
  hero: 'w-[34%]',
  thumbnail: 'w-[76%]',
  preview: 'w-[52%]',
};

export function RecipeImage({
  recipeId,
  title,
  imageUrl,
  variant = 'grid',
  className = '',
}: RecipeImageProps) {
  const base = `relative overflow-hidden ${variantClasses[variant]} ${className}`.trim();

  if (imageUrl) {
    return (
      <div className={base}>
        <img
          src={imageUrl}
          alt={title}
          loading="lazy"
          className="h-full w-full object-cover"
        />
      </div>
    );
  }

  const hash = hashSeed(recipeId || title);
  const background = BACKGROUNDS[hash % BACKGROUNDS.length];
  const food = FOODS[(Math.floor(hash / 7) + 3) % FOODS.length];

  return (
    <div
      className={base}
      style={{ backgroundColor: background }}
      role="img"
      aria-label={`Illustration for ${title}`}
    >
      <div
        className={`absolute top-1/2 left-1/2 aspect-square -translate-x-1/2 -translate-y-1/2 rounded-full bg-white/75 ${plateClasses[variant]}`}
      >
        <div
          className="absolute inset-[20%] rounded-full"
          style={{ backgroundColor: food }}
        />
      </div>
    </div>
  );
}
