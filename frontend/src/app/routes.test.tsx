import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { AuthProvider } from '../features/auth/AuthContext';
import { resetRefreshCoordinatorForTests } from '../lib/refreshCoordinator';
import { authBody, categories, errorResponse, jsonResponse, recipeDetail, testUser } from '../test/recipeFixtures';
import { routes } from './router';

type Handler = (url: URL, init: RequestInit) => Response | Promise<Response>;

function installFetch(authenticated = false, handler?: Handler) {
  const spy = vi.fn<typeof fetch>(async (input, init = {}) => {
    const url = new URL(String(input), 'http://localhost');
    if (url.pathname.endsWith('/auth/refresh')) {
      return authenticated ? jsonResponse(authBody(testUser)) : errorResponse(401, 'INVALID_REFRESH_TOKEN');
    }
    if (handler) return handler(url, init);
    if (url.pathname.endsWith('/home')) {
      return jsonResponse({ featured: [], popular: [], categories: [] });
    }
    if (url.pathname.endsWith('/categories')) return jsonResponse(categories);
    if (url.pathname.endsWith('/recipes/mine')) {
      return jsonResponse({ content: [], page: 1, size: 10, totalElements: 0, totalPages: 0 });
    }
    if (url.pathname.endsWith('/favorites')) {
      return jsonResponse({ content: [], page: 1, size: 9, totalElements: 0, totalPages: 0 });
    }
    if (url.pathname.endsWith('/recipes/example-id')) {
      return jsonResponse(recipeDetail({ id: 'example-id' }));
    }
    if (url.pathname.endsWith('/recipes')) {
      return jsonResponse({ content: [], page: 1, size: 9, totalElements: 0, totalPages: 0 });
    }
    throw new Error(`Unexpected ${url.pathname}`);
  });
  vi.stubGlobal('fetch', spy);
  return spy;
}

function renderRoute(path: string, authenticated = false, handler?: Handler) {
  installFetch(authenticated, handler);
  const router = createMemoryRouter(routes, { initialEntries: [path] });
  render(
    <AuthProvider>
      <RouterProvider router={router} />
    </AuthProvider>,
  );
  return router;
}

describe('application routes', () => {
  beforeEach(() => {
    resetRefreshCoordinatorForTests();
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  it.each([
    ['/', 'Recipes from home cooks, for home cooks.'],
    ['/recipes', 'Browse recipes'],
  ])('renders the main layout for %s', (path, heading) => {
    renderRoute(path);

    expect(screen.getByRole('heading', { level: 1, name: heading })).toBeInTheDocument();
    expect(screen.getByRole('navigation', { name: 'Primary navigation' })).toBeInTheDocument();
    expect(screen.getByRole('contentinfo')).toBeInTheDocument();
  });

  it('renders recipe details inside the main layout', async () => {
    renderRoute('/recipes/example-id');

    expect(await screen.findByRole('heading', { level: 1, name: 'Shorshe Ilish' })).toBeInTheDocument();
    expect(screen.getByRole('navigation', { name: 'Primary navigation' })).toBeInTheDocument();
    expect(screen.getByRole('contentinfo')).toBeInTheDocument();
  });

  it('shows not found for a missing recipe inside the main layout', async () => {
    renderRoute('/recipes/missing-id', false, (url) => {
      if (url.pathname.endsWith('/recipes/missing-id')) {
        return errorResponse(404, 'RESOURCE_NOT_FOUND');
      }
      throw new Error(`Unexpected ${url.pathname}`);
    });

    expect(await screen.findByRole('heading', { name: 'Recipe not found' })).toBeInTheDocument();
    expect(screen.getByRole('contentinfo')).toBeInTheDocument();
  });

  it.each([
    ['/login', 'Welcome back', 'Share. Discover. Cook.'],
    ['/register', 'Create account', 'Your recipes deserve a table.'],
  ])('renders the auth layout for %s', async (path, heading, tagline) => {
    renderRoute(path);

    expect(
      await screen.findByRole('heading', { level: 1, name: heading }),
    ).toBeInTheDocument();
    expect(screen.getByText(tagline)).toBeInTheDocument();
    expect(
      screen.queryByRole('navigation', { name: 'Primary navigation' }),
    ).not.toBeInTheDocument();
    expect(screen.queryByRole('contentinfo')).not.toBeInTheDocument();
  });

  it('redirects guests from protected routes to login', async () => {
    renderRoute('/dashboard');

    expect(
      await screen.findByRole('heading', { level: 1, name: 'Welcome back' }),
    ).toBeInTheDocument();
  });

  it.each(['/recipes/new', '/recipes/example-id/edit', '/dashboard/saved'])(
    'redirects guests from %s to login',
    async (path) => {
      renderRoute(path);

      expect(
        await screen.findByRole('heading', { level: 1, name: 'Welcome back' }),
      ).toBeInTheDocument();
    },
  );

  it('renders the recipe form for authenticated users on /recipes/new', async () => {
    renderRoute('/recipes/new', true);

    expect(
      await screen.findByRole('heading', { level: 1, name: 'Add a recipe' }),
    ).toBeInTheDocument();
  });

  it('renders the kitchen and saved recipes routes for authenticated users', async () => {
    renderRoute('/dashboard', true);
    expect(
      await screen.findByRole('heading', { level: 1, name: 'Your kitchen' }),
    ).toBeInTheDocument();
  });

  it('renders saved recipes for authenticated users', async () => {
    renderRoute('/dashboard/saved', true);
    expect(
      await screen.findByRole('heading', { level: 2, name: 'Saved recipes' }),
    ).toBeInTheDocument();
  });

  it('renders the not-found page inside the main layout and links home', async () => {
    const user = userEvent.setup();
    renderRoute('/does-not-exist');

    expect(
      screen.getByRole('heading', { level: 1, name: 'Page not found' }),
    ).toBeInTheDocument();
    expect(screen.getByRole('contentinfo')).toBeInTheDocument();

    await user.click(screen.getByRole('link', { name: 'Back to home' }));

    expect(
      screen.getByRole('heading', {
        level: 1,
        name: 'Recipes from home cooks, for home cooks.',
      }),
    ).toBeInTheDocument();
  });
});
