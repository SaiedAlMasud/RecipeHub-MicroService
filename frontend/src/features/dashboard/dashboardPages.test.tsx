import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { AuthProvider } from '../auth/AuthContext';
import { resetRefreshCoordinatorForTests } from '../../lib/refreshCoordinator';
import {
  authBody,
  errorResponse,
  favoriteItem,
  jsonResponse,
  recipeSummary,
  testUser,
} from '../../test/recipeFixtures';
import type { FavoriteItem } from '../../types/api';
import { MyKitchenPage } from './pages/MyKitchenPage';
import { SavedRecipesPage } from './pages/SavedRecipesPage';

type Handler = (url: URL, init: RequestInit) => Response | Promise<Response>;

function installFetch(handler: Handler, authenticated = true) {
  const spy = vi.fn<typeof fetch>(async (input, init = {}) => {
    const url = new URL(String(input), 'http://localhost');
    if (url.pathname.endsWith('/auth/refresh')) {
      return authenticated
        ? jsonResponse(authBody(testUser))
        : errorResponse(401, 'INVALID_REFRESH_TOKEN');
    }
    return handler(url, init);
  });
  vi.stubGlobal('fetch', spy);
  return spy;
}

function renderKitchen(path: '/dashboard' | '/dashboard/saved', handler: Handler) {
  const fetchSpy = installFetch(handler);
  render(
    <AuthProvider>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route path="/dashboard" element={<MyKitchenPage />} />
          <Route path="/dashboard/saved" element={<SavedRecipesPage />} />
          <Route path="/dashboard/profile" element={<div>Profile destination</div>} />
          <Route path="/recipes/new" element={<div>New recipe destination</div>} />
          <Route path="/recipes" element={<div>Browse destination</div>} />
          <Route path="/recipes/:id" element={<div>Recipe destination</div>} />
        </Routes>
      </MemoryRouter>
    </AuthProvider>,
  );
  return fetchSpy;
}

function pageOf<T>(content: T[], page = 1, size = 10, totalElements = content.length, totalPages = 1) {
  return { content, page, size, totalElements, totalPages };
}

describe('MyKitchenPage', () => {
  beforeEach(() => resetRefreshCoordinatorForTests());
  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  it('renders the kitchen header, tabs, recipes table, and recently saved recipes', async () => {
    const published = recipeSummary({
      id: 'r1',
      title: 'Shorshe Ilish',
      status: 'PUBLISHED',
    });
    const draft = recipeSummary({
      id: 'r2',
      title: 'Chitoi Pitha',
      status: 'DRAFT',
      category: { id: 'c4', name: 'Dessert', slug: 'dessert' },
    });
    const saved = [
      favoriteItem({ recipeId: 's1', recipe: recipeSummary({ id: 's1', title: 'Kacchi Biryani' }) }),
      favoriteItem({ recipeId: 's2', recipe: recipeSummary({ id: 's2', title: 'Khichuri' }) }),
      favoriteItem({ recipeId: 's3', recipe: recipeSummary({ id: 's3', title: 'Beef Bhuna' }) }),
    ];
    renderKitchen('/dashboard', (url) => {
      if (url.pathname.endsWith('/recipes/mine')) {
        return jsonResponse(pageOf([published, draft], 1, 10, 2, 1));
      }
      if (url.pathname.endsWith('/favorites')) {
        expect(url.searchParams.get('page')).toBe('1');
        expect(url.searchParams.get('size')).toBe('3');
        return jsonResponse(pageOf(saved, 1, 3, 3, 1));
      }
      throw new Error(`Unexpected ${url.pathname}`);
    });

    expect(await screen.findByRole('heading', { level: 1, name: 'Your kitchen' })).toBeInTheDocument();
    expect(await screen.findByRole('link', { name: 'Shorshe Ilish' })).toHaveAttribute('href', '/recipes/r1');
    expect(screen.getByRole('link', { name: 'Chitoi Pitha' })).toHaveAttribute('href', '/recipes/r2');
    expect(screen.getByText('Published')).toBeInTheDocument();
    expect(screen.getByText('Draft')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Edit Shorshe Ilish' })).toHaveAttribute(
      'href',
      '/recipes/r1/edit',
    );
    expect(screen.getByRole('button', { name: 'Delete Chitoi Pitha' })).toBeInTheDocument();

    const nav = screen.getByRole('navigation', { name: 'Dashboard sections' });
    expect(within(nav).getByRole('link', { name: /My recipes, 2/ })).toHaveAttribute('aria-current', 'page');
    expect(within(nav).getByRole('link', { name: /Saved recipes, 3/ })).toHaveAttribute(
      'href',
      '/dashboard/saved',
    );
    expect(within(nav).getByRole('link', { name: 'Profile' })).toHaveAttribute('href', '/dashboard/profile');
    expect(screen.getByRole('link', { name: 'Edit profile' })).toHaveAttribute('href', '/dashboard/profile');
    expect(screen.getByRole('link', { name: 'New recipe' })).toHaveAttribute('href', '/recipes/new');

    expect(await screen.findByRole('heading', { name: 'Recently saved' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'See all saved' })).toHaveAttribute('href', '/dashboard/saved');
    expect(await screen.findByRole('link', { name: /Kacchi Biryani/ })).toHaveAttribute('href', '/recipes/s1');
  });

  it('deletes a recipe only after confirmation and refreshes the list', async () => {
    const first = recipeSummary({ id: 'r1', title: 'Shorshe Ilish' });
    const second = recipeSummary({ id: 'r2', title: 'Beef Bhuna' });
    let deleted = false;
    const fetchSpy = renderKitchen('/dashboard', (url, init) => {
      if (url.pathname.endsWith('/recipes/mine')) {
        return jsonResponse(pageOf(deleted ? [second] : [first, second], 1, 10, deleted ? 1 : 2, 1));
      }
      if (url.pathname.endsWith('/favorites')) return jsonResponse(pageOf([] as FavoriteItem[], 1, 3, 0, 0));
      if (url.pathname.endsWith('/recipes/r1') && init.method === 'DELETE') {
        deleted = true;
        return jsonResponse(undefined, 204);
      }
      throw new Error(`Unexpected ${url.pathname} ${init.method ?? ''}`);
    });
    const user = userEvent.setup();
    await screen.findByRole('link', { name: 'Shorshe Ilish' });

    await user.click(screen.getByRole('button', { name: 'Delete Shorshe Ilish' }));
    const dialog = screen.getByRole('dialog', { name: 'Delete recipe?' });
    expect(within(dialog).getByText(/Shorshe Ilish/)).toBeInTheDocument();
    await user.click(within(dialog).getByRole('button', { name: 'Cancel' }));
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(fetchSpy.mock.calls.some(([, init]) => init?.method === 'DELETE')).toBe(false);

    await user.click(screen.getByRole('button', { name: 'Delete Shorshe Ilish' }));
    await user.click(
      within(screen.getByRole('dialog', { name: 'Delete recipe?' })).getByRole('button', {
        name: 'Delete recipe',
      }),
    );

    await waitFor(() => {
      expect(screen.queryByRole('link', { name: 'Shorshe Ilish' })).not.toBeInTheDocument();
    });
    expect(screen.getByRole('link', { name: 'Beef Bhuna' })).toBeInTheDocument();
    expect(
      fetchSpy.mock.calls.some(
        ([input, init]) => String(input).endsWith('/recipes/r1') && init?.method === 'DELETE',
      ),
    ).toBe(true);
  });

  it('shows empty states for no recipes and no saved recipes', async () => {
    renderKitchen('/dashboard', (url) => {
      if (url.pathname.endsWith('/recipes/mine')) {
        return jsonResponse(pageOf([], 1, 10, 0, 0));
      }
      if (url.pathname.endsWith('/favorites')) return jsonResponse(pageOf([], 1, 3, 0, 0));
      throw new Error(`Unexpected ${url.pathname}`);
    });

    expect(await screen.findByRole('heading', { name: 'No recipes yet' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Add a recipe' })).toHaveAttribute('href', '/recipes/new');
    expect(await screen.findByRole('heading', { name: 'Nothing saved yet' })).toBeInTheDocument();
  });

  it('shows recipe errors with retry and surfaces delete errors', async () => {
    const recipe = recipeSummary({ id: 'r1', title: 'Shorshe Ilish' });
    let failList = true;
    let failDelete = true;
    renderKitchen('/dashboard', (url, init) => {
      if (url.pathname.endsWith('/recipes/mine')) {
        if (failList) return errorResponse(500, 'INTERNAL_ERROR');
        return jsonResponse(pageOf([recipe], 1, 10, 1, 1));
      }
      if (url.pathname.endsWith('/favorites')) return jsonResponse(pageOf([], 1, 3, 0, 0));
      if (url.pathname.endsWith('/recipes/r1') && init.method === 'DELETE') {
        if (failDelete) return errorResponse(500, 'INTERNAL_ERROR');
        return jsonResponse(undefined, 204);
      }
      throw new Error(`Unexpected ${url.pathname}`);
    });
    const user = userEvent.setup();

    expect(await screen.findByRole('heading', { name: 'Could not load your recipes' })).toBeInTheDocument();
    failList = false;
    await user.click(screen.getByRole('button', { name: 'Try again' }));
    expect(await screen.findByRole('link', { name: 'Shorshe Ilish' })).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Delete Shorshe Ilish' }));
    await user.click(
      within(screen.getByRole('dialog', { name: 'Delete recipe?' })).getByRole('button', {
        name: 'Delete recipe',
      }),
    );
    expect(await screen.findByRole('alert')).toHaveTextContent('We could not delete this recipe.');
    failDelete = false;
  });
});

describe('SavedRecipesPage', () => {
  beforeEach(() => resetRefreshCoordinatorForTests());
  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  it('renders saved recipes, paginates, and removes a favorite', async () => {
    let removed = false;
    const first = favoriteItem({
      recipeId: 's1',
      recipe: recipeSummary({ id: 's1', title: 'Kacchi Biryani' }),
    });
    const second = favoriteItem({
      recipeId: 's2',
      recipe: recipeSummary({ id: 's2', title: 'Khichuri' }),
    });
    const fetchSpy = renderKitchen('/dashboard/saved', (url, init) => {
      if (url.pathname.endsWith('/favorites/status')) return jsonResponse({ favoritedRecipeIds: [] });
      if (url.pathname.endsWith('/favorites/s1') && init.method === 'DELETE') {
        removed = true;
        return jsonResponse(undefined, 204);
      }
      if (url.pathname.endsWith('/favorites')) {
        const page = Number(url.searchParams.get('page') ?? '1');
        if (page === 2) {
          return jsonResponse(pageOf([second], 2, 9, 10, 2));
        }
        return jsonResponse(pageOf(removed ? [first] : [first, second], 1, 9, 10, 2));
      }
      throw new Error(`Unexpected ${url.pathname} ${init.method ?? ''}`);
    });
    const user = userEvent.setup();

    expect(await screen.findByRole('heading', { name: 'Saved recipes' })).toBeInTheDocument();
    expect(await screen.findByRole('link', { name: /Kacchi Biryani/ })).toBeInTheDocument();
    expect(screen.getByText('10 recipes saved for later')).toBeInTheDocument();
    expect(screen.getByRole('navigation', { name: 'Dashboard sections' })).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Page 2' }));
    expect(await screen.findByRole('link', { name: /Khichuri/ })).toBeInTheDocument();
    expect(
      fetchSpy.mock.calls.some(([input]) => String(input).includes('/favorites?page=2&size=9')),
    ).toBe(true);

    await user.click(screen.getByRole('button', { name: 'Page 1' }));
    await screen.findByRole('link', { name: /Kacchi Biryani/ });
    await user.click(screen.getByRole('button', { name: 'Remove Kacchi Biryani from saved recipes' }));
    await waitFor(() =>
      expect(
        fetchSpy.mock.calls.some(
          ([input, init]) => String(input).endsWith('/favorites/s1') && init?.method === 'DELETE',
        ),
      ).toBe(true),
    );
    expect(await screen.findByRole('button', { name: 'Remove Kacchi Biryani from saved recipes' })).toBeInTheDocument();
  });

  it('shows an error and retries to the empty state', async () => {
    let mode: 'error' | 'empty' = 'error';
    renderKitchen('/dashboard/saved', (url) => {
      if (url.pathname.endsWith('/favorites/status')) return jsonResponse({ favoritedRecipeIds: [] });
      if (url.pathname.endsWith('/favorites')) {
        if (mode === 'error') return errorResponse(500, 'INTERNAL_ERROR');
        return jsonResponse(pageOf([], 1, 9, 0, 0));
      }
      throw new Error(`Unexpected ${url.pathname}`);
    });
    const user = userEvent.setup();

    expect(await screen.findByRole('heading', { name: 'Could not load your saved recipes' })).toBeInTheDocument();
    mode = 'empty';
    await user.click(screen.getByRole('button', { name: 'Try again' }));
    expect(await screen.findByRole('heading', { name: 'Nothing saved yet' })).toBeInTheDocument();
  });

  it('shows an error when removing a saved recipe fails', async () => {
    renderKitchen('/dashboard/saved', (url, init) => {
      if (url.pathname.endsWith('/favorites/status')) return jsonResponse({ favoritedRecipeIds: [] });
      if (url.pathname.endsWith('/favorites/s1') && init.method === 'DELETE') {
        return errorResponse(500, 'INTERNAL_ERROR');
      }
      if (url.pathname.endsWith('/favorites')) {
        return jsonResponse(
          pageOf(
            [favoriteItem({ recipeId: 's1', recipe: recipeSummary({ id: 's1', title: 'Kacchi Biryani' }) })],
            1,
            9,
            1,
            1,
          ),
        );
      }
      throw new Error(`Unexpected ${url.pathname}`);
    });
    const user = userEvent.setup();

    await user.click(await screen.findByRole('button', { name: 'Remove Kacchi Biryani from saved recipes' }));
    expect(await screen.findByRole('alert')).toHaveTextContent(
      'We could not remove this recipe from your saved recipes.',
    );
  });
});
