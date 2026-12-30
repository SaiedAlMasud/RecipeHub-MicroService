import type {
  Category,
  CookTimeFilter,
  Difficulty,
  HomeResponse,
  MineSort,
  PageResponse,
  RecipeDetail,
  RecipeSort,
  RecipeStatus,
  RecipeSummary,
  RecipeUpsertInput,
} from '../../../types/api';
import { apiRequest } from '../../../lib/apiClient';

export interface BrowseRecipesParams {
  q?: string;
  category?: string[];
  difficulty?: Difficulty[];
  cookTime?: CookTimeFilter[];
  sort?: RecipeSort;
  page?: number;
  size?: number;
}

export interface MineRecipesParams {
  status?: RecipeStatus;
  sort?: MineSort;
  page?: number;
  size?: number;
}

function appendMulti(params: URLSearchParams, key: string, values?: string[]) {
  for (const value of values ?? []) {
    if (value) params.append(key, value);
  }
}

export const recipeApi = {
  getHome(signal?: AbortSignal): Promise<HomeResponse> {
    return apiRequest<HomeResponse>('/home', { signal });
  },
  getCategories(signal?: AbortSignal): Promise<Category[]> {
    return apiRequest<Category[]>('/categories', { signal });
  },
  browseRecipes(params: BrowseRecipesParams = {}, signal?: AbortSignal): Promise<PageResponse<RecipeSummary>> {
    const query = new URLSearchParams();
    const q = params.q?.trim();
    if (q) query.set('q', q);
    appendMulti(query, 'category', params.category);
    appendMulti(query, 'difficulty', params.difficulty);
    appendMulti(query, 'cookTime', params.cookTime);
    if (params.sort) query.set('sort', params.sort);
    if (params.page !== undefined) query.set('page', String(params.page));
    if (params.size !== undefined) query.set('size', String(params.size));
    const suffix = query.toString();
    return apiRequest<PageResponse<RecipeSummary>>(`/recipes${suffix ? `?${suffix}` : ''}`, { signal });
  },
  getMine(params: MineRecipesParams = {}, signal?: AbortSignal): Promise<PageResponse<RecipeSummary>> {
    const query = new URLSearchParams();
    if (params.status) query.set('status', params.status);
    if (params.sort) query.set('sort', params.sort);
    if (params.page !== undefined) query.set('page', String(params.page));
    if (params.size !== undefined) query.set('size', String(params.size));
    const suffix = query.toString();
    return apiRequest<PageResponse<RecipeSummary>>(`/recipes/mine${suffix ? `?${suffix}` : ''}`, {
      auth: 'required',
      signal,
    });
  },
  getRecipe(id: string, signal?: AbortSignal): Promise<RecipeDetail> {
    return apiRequest<RecipeDetail>(`/recipes/${encodeURIComponent(id)}`, { signal });
  },
  createRecipe(input: RecipeUpsertInput): Promise<RecipeDetail> {
    return apiRequest<RecipeDetail>('/recipes', {
      method: 'POST',
      auth: 'required',
      body: input,
    });
  },
  updateRecipe(id: string, input: RecipeUpsertInput): Promise<RecipeDetail> {
    return apiRequest<RecipeDetail>(`/recipes/${encodeURIComponent(id)}`, {
      method: 'PUT',
      auth: 'required',
      body: input,
    });
  },
  deleteRecipe(id: string): Promise<void> {
    return apiRequest<void>(`/recipes/${encodeURIComponent(id)}`, {
      method: 'DELETE',
      auth: 'required',
    });
  },
};
