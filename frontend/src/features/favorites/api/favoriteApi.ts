import type { FavoriteItem, FavoriteStatusResponse, PageResponse } from '../../../types/api';
import { apiRequest } from '../../../lib/apiClient';

export const favoriteApi = {
  list(page = 1, size = 9, signal?: AbortSignal): Promise<PageResponse<FavoriteItem>> {
    const query = new URLSearchParams({ page: String(page), size: String(size) });
    return apiRequest<PageResponse<FavoriteItem>>(`/favorites?${query.toString()}`, {
      auth: 'required',
      signal,
    });
  },
  add(recipeId: string): Promise<void> {
    return apiRequest<void>(`/favorites/${encodeURIComponent(recipeId)}`, {
      method: 'PUT',
      auth: 'required',
    });
  },
  remove(recipeId: string): Promise<void> {
    return apiRequest<void>(`/favorites/${encodeURIComponent(recipeId)}`, {
      method: 'DELETE',
      auth: 'required',
    });
  },
  status(recipeIds: string[], signal?: AbortSignal): Promise<FavoriteStatusResponse> {
    const query = new URLSearchParams({ recipeIds: recipeIds.join(',') });
    return apiRequest<FavoriteStatusResponse>(`/favorites/status?${query.toString()}`, {
      auth: 'required',
      signal,
    });
  },
};
