export interface ApiErrorDetail {
  field: string;
  message: string;
}

export interface ApiErrorBody {
  timestamp?: string;
  status?: number;
  code?: string;
  message?: string;
  details?: ApiErrorDetail[];
  path?: string;
  requestId?: string;
}

export interface UserProfile {
  id: string;
  email: string;
  displayName: string;
  avatarUrl: string | null;
  roles: string[];
  createdAt: string;
}

export interface AuthResponse {
  accessToken: string;
  tokenType: string;
  expiresIn: number;
  user: UserProfile;
}

export interface RegisterInput {
  displayName: string;
  email: string;
  password: string;
  avatarUrl?: string | null;
}

export interface LoginInput {
  email: string;
  password: string;
}

export interface UpdateProfileInput {
  displayName?: string;
  avatarUrl?: string | null;
}

export interface ChangePasswordInput {
  currentPassword: string;
  newPassword: string;
}

export type Difficulty = 'EASY' | 'MEDIUM' | 'HARD';
export type RecipeStatus = 'DRAFT' | 'PUBLISHED';
export type RecipeSort = 'newest' | 'popular' | 'quickest';
export type MineSort = 'updated' | 'created' | 'title';
export type CookTimeFilter = 'under30' | '30to60' | 'over60';

export interface Category {
  id: string;
  name: string;
  slug: string;
  sortOrder: number;
}

export interface RecipeCategoryRef {
  id: string;
  name: string;
  slug: string;
}

export interface AuthorSummary {
  id: string;
  displayName: string;
  avatarUrl: string | null;
}

export interface RecipeSummary {
  id: string;
  title: string;
  description: string;
  category: RecipeCategoryRef;
  difficulty: Difficulty;
  prepMinutes: number;
  cookMinutes: number;
  totalMinutes: number;
  servings: number;
  imageUrl: string | null;
  status: RecipeStatus;
  author: AuthorSummary;
  favoriteCount: number;
  publishedAt: string | null;
  updatedAt: string;
}

export interface RecipeIngredient {
  position: number;
  quantity: number | null;
  unit: string | null;
  item: string;
}

export interface RecipeStep {
  position: number;
  instruction: string;
}

export interface RecipeDetail extends RecipeSummary {
  cookTip: string | null;
  ingredients: RecipeIngredient[];
  steps: RecipeStep[];
  createdAt: string;
}

export interface PageResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface HomeResponse {
  featured: RecipeSummary[];
  popular: RecipeSummary[];
  categories: Category[];
}

export interface IngredientInput {
  quantity: number | null;
  unit: string | null;
  item: string;
}

export interface RecipeUpsertInput {
  title: string;
  description: string;
  categoryId: string;
  difficulty: Difficulty;
  prepMinutes: number;
  cookMinutes: number;
  servings: number;
  cookTip: string | null;
  imageUrl: string | null;
  status: RecipeStatus;
  ingredients: IngredientInput[];
  steps: string[];
}

export interface FavoriteItem {
  recipeId: string;
  favoritedAt: string;
  recipe: RecipeSummary;
}

export interface FavoriteStatusResponse {
  favoritedRecipeIds: string[];
}
