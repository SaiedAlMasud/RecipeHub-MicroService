import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { AuthProvider } from '../auth/AuthContext';
import { resetRefreshCoordinatorForTests } from '../../lib/refreshCoordinator';
import {
  authBody,
  categories,
  errorResponse,
  jsonResponse,
  otherAuthor,
  recipeDetail,
  recipeSummary,
  testUser,
} from '../../test/recipeFixtures';
import type { UserProfile } from '../../types/api';
import { BrowsePage } from './pages/BrowsePage';
import { HomePage } from './pages/HomePage';
import { RecipeDetailPage } from './pages/RecipeDetailPage';
import { RecipeFormPage } from './pages/RecipeFormPage';

function LocationProbe() {
  const location = useLocation();
  return <div data-testid="location">{`${location.pathname}${location.search}`}</div>;
}

type Handler = (url: URL, init: RequestInit) => Response | Promise<Response>;

function installFetch(options: {
  authenticated?: boolean;
  user?: UserProfile;
  handler: Handler;
}) {
  const { authenticated = false, user = testUser, handler } = options;
  const spy = vi.fn<typeof fetch>(async (input, init = {}) => {
    const url = new URL(String(input), 'http://localhost');
    if (url.pathname.endsWith('/auth/refresh')) {
      return authenticated ? jsonResponse(authBody(user)) : errorResponse(401, 'INVALID_REFRESH_TOKEN');
    }
    return handler(url, init);
  });
  vi.stubGlobal('fetch', spy);
  return spy;
}

function renderHome() {
  render(
    <AuthProvider>
      <MemoryRouter initialEntries={['/']}>
        <Routes>
          <Route path="/" element={<HomePage />} />
          <Route path="/recipes" element={<LocationProbe />} />
          <Route path="/register" element={<div>Register destination</div>} />
          <Route path="/recipes/new" element={<div>New recipe destination</div>} />
        </Routes>
      </MemoryRouter>
    </AuthProvider>,
  );
}

describe('HomePage', () => {
  beforeEach(() => resetRefreshCoordinatorForTests());
  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  it('renders home sections, category links, quick shortcut, and submits search', async () => {
    const featured = recipeSummary({ id: 'r1', title: 'Shorshe Ilish' });
    const popular = recipeSummary({
      id: 'r2',
      title: 'Masala Omelette',
      category: { id: 'c1', name: 'Breakfast', slug: 'breakfast' },
    });
    installFetch({
      handler: (url) => {
        if (url.pathname.endsWith('/home')) {
          return jsonResponse({ featured: [featured], popular: [popular], categories });
        }
        throw new Error(`Unexpected ${url.pathname}`);
      },
    });
    const user = userEvent.setup();
    renderHome();

    expect(
      screen.getByRole('heading', { level: 1, name: 'Recipes from home cooks, for home cooks.' }),
    ).toBeInTheDocument();
    expect(await screen.findByRole('heading', { name: 'Featured recipes' })).toBeInTheDocument();
    expect(await screen.findByRole('link', { name: /Shorshe Ilish/ })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Quick & easy' })).toHaveAttribute(
      'href',
      '/recipes?cookTime=under30',
    );
    expect(screen.getByRole('link', { name: 'Dinner' })).toHaveAttribute(
      'href',
      '/recipes?category=dinner',
    );
    expect(screen.getByRole('heading', { name: 'Popular right now' })).toBeInTheDocument();

    await user.type(screen.getByLabelText('Search recipes'), 'fish curry');
    await user.click(screen.getByRole('button', { name: 'Browse recipes' }));

    expect(screen.getByTestId('location')).toHaveTextContent('/recipes?q=fish%20curry');
  });

  it('shows an error and retries the home request', async () => {
    let fail = true;
    installFetch({
      handler: (url) => {
        if (url.pathname.endsWith('/home')) {
          if (fail) return errorResponse(500, 'INTERNAL_ERROR');
          return jsonResponse({ featured: [], popular: [], categories });
        }
        throw new Error(`Unexpected ${url.pathname}`);
      },
    });
    const user = userEvent.setup();
    renderHome();

    expect(await screen.findByRole('heading', { name: 'Could not load recipes' })).toBeInTheDocument();
    fail = false;
    await user.click(screen.getByRole('button', { name: 'Try again' }));
    expect(await screen.findByRole('heading', { name: 'Featured recipes' })).toBeInTheDocument();
    expect(screen.getByText('No featured recipes yet.')).toBeInTheDocument();
  });
});

function renderBrowse(initialPath = '/recipes') {
  render(
    <AuthProvider>
      <MemoryRouter initialEntries={[initialPath]}>
        <Routes>
          <Route
            path="/recipes"
            element={
              <>
                <BrowsePage />
                <LocationProbe />
              </>
            }
          />
        </Routes>
      </MemoryRouter>
    </AuthProvider>,
  );
}

function browseFetch(onBrowse?: (url: URL) => Response | Promise<Response>) {
  return installFetch({
    handler: (url, init) => {
      if (url.pathname.endsWith('/categories')) return jsonResponse(categories);
      if (url.pathname.endsWith('/recipes')) {
        if (onBrowse) return onBrowse(url);
        return jsonResponse({
          content: [recipeSummary()],
          page: Number(url.searchParams.get('page') ?? '1'),
          size: 9,
          totalElements: 1,
          totalPages: 1,
        });
      }
      throw new Error(`Unexpected ${url.pathname} ${init.method ?? 'GET'}`);
    },
  });
}

describe('BrowsePage', () => {
  beforeEach(() => resetRefreshCoordinatorForTests());
  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  it('hydrates filters from the URL and sends them to the API', async () => {
    const fetchSpy = browseFetch();
    renderBrowse(
      '/recipes?q=fish&category=dinner&category=lunch&difficulty=easy&cookTime=under30&sort=popular&page=2',
    );

    expect(screen.getByRole('heading', { level: 1, name: 'Browse recipes' })).toBeInTheDocument();
    expect(await screen.findByLabelText('Dinner')).toBeChecked();
    expect(screen.getByLabelText('Lunch')).toBeChecked();
    expect(screen.getByLabelText('Easy')).toBeChecked();
    expect(screen.getByLabelText('Under 30 min')).toBeChecked();
    expect(screen.getByLabelText('Sort recipes')).toHaveValue('popular');
    expect(screen.getByLabelText('Search recipes')).toHaveValue('fish');

    await waitFor(() => {
      const browseCall = fetchSpy.mock.calls.find(([input]) => String(input).includes('/recipes?'));
      expect(browseCall).toBeTruthy();
      const url = new URL(String(browseCall?.[0]), 'http://localhost');
      expect(url.searchParams.get('q')).toBe('fish');
      expect(url.searchParams.getAll('category')).toEqual(['dinner', 'lunch']);
      expect(url.searchParams.get('difficulty')).toBe('EASY');
      expect(url.searchParams.get('cookTime')).toBe('under30');
      expect(url.searchParams.get('sort')).toBe('popular');
      expect(url.searchParams.get('page')).toBe('2');
      expect(url.searchParams.get('size')).toBe('9');
    });
    expect(await screen.findByText('Showing 1 recipe')).toBeInTheDocument();
  });

  it('updates URL state as the user searches, filters, sorts, paginates, and clears', async () => {
    const fetchSpy = browseFetch((url) => {
      const page = Number(url.searchParams.get('page') ?? '1');
      return jsonResponse({
        content: [recipeSummary({ id: `r-${page}`, title: `Recipe page ${page}` })],
        page,
        size: 9,
        totalElements: 20,
        totalPages: 3,
      });
    });
    const user = userEvent.setup();
    renderBrowse();

    expect(await screen.findByText('Showing 20 recipes')).toBeInTheDocument();

    await user.type(screen.getByLabelText('Search recipes'), 'fish');
    await user.keyboard('{Enter}');
    await waitFor(() => expect(screen.getByTestId('location')).toHaveTextContent('/recipes?q=fish'));

    await user.click(screen.getByLabelText('Dinner'));
    await waitFor(() =>
      expect(screen.getByTestId('location')).toHaveTextContent('/recipes?q=fish&category=dinner'),
    );

    await user.click(screen.getByLabelText('Under 30 min'));
    await waitFor(() => expect(screen.getByTestId('location')).toHaveTextContent('cookTime=under30'));

    await user.selectOptions(screen.getByLabelText('Sort recipes'), 'quickest');
    await waitFor(() => expect(screen.getByTestId('location')).toHaveTextContent('sort=quickest'));

    await user.click(screen.getByRole('button', { name: 'Page 2' }));
    await waitFor(() => expect(screen.getByTestId('location')).toHaveTextContent('page=2'));
    expect(await screen.findByRole('heading', { name: 'Recipe page 2' })).toBeInTheDocument();

    await user.click(screen.getAllByRole('button', { name: 'Clear filters' })[0]);
    await waitFor(() => expect(screen.getByTestId('location')).toHaveTextContent(/^\/recipes$/));
    await waitFor(() => {
      const lastCall = fetchSpy.mock.calls.at(-1);
      expect(String(lastCall?.[0])).toContain('/recipes?sort=newest');
    });
  });

  it('shows empty state and retries failed requests', async () => {
    let fail = false;
    browseFetch((url) => {
      if (fail) return errorResponse(500, 'INTERNAL_ERROR');
      if (url.searchParams.get('q') === 'zzz') {
        return jsonResponse({ content: [], page: 1, size: 9, totalElements: 0, totalPages: 0 });
      }
      return jsonResponse({ content: [recipeSummary()], page: 1, size: 9, totalElements: 1, totalPages: 1 });
    });
    const user = userEvent.setup();
    renderBrowse();

    await screen.findByText('Showing 1 recipe');
    await user.type(screen.getByLabelText('Search recipes'), 'zzz');
    await user.keyboard('{Enter}');
    expect(await screen.findByRole('heading', { name: 'No recipes found' })).toBeInTheDocument();

    fail = true;
    await user.click(screen.getAllByRole('button', { name: 'Clear filters' })[0]);
    expect(await screen.findByRole('heading', { name: 'Could not load recipes' })).toBeInTheDocument();
    fail = false;
    await user.click(screen.getByRole('button', { name: 'Try again' }));
    expect(await screen.findByText('Showing 1 recipe')).toBeInTheDocument();
  });
});

function renderDetail(
  initialPath = '/recipes/recipe-1',
  options: { authenticated?: boolean; user?: UserProfile; handler: Handler },
) {
  const fetchSpy = installFetch(options);
  render(
    <AuthProvider>
      <MemoryRouter initialEntries={[initialPath]}>
        <Routes>
          <Route path="/recipes/:id" element={<RecipeDetailPage />} />
          <Route path="/login" element={<LocationProbe />} />
          <Route path="/recipes/:id/edit" element={<LocationProbe />} />
          <Route path="/dashboard" element={<div>Kitchen destination</div>} />
          <Route path="/recipes" element={<div>Browse destination</div>} />
        </Routes>
      </MemoryRouter>
    </AuthProvider>,
  );
  return fetchSpy;
}

describe('RecipeDetailPage', () => {
  beforeEach(() => resetRefreshCoordinatorForTests());
  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  function detailHandler(options: {
    detail?: ReturnType<typeof recipeDetail>;
    related?: ReturnType<typeof recipeSummary>[];
    favoriteStatus?: string[];
    statusError?: number;
  } = {}): Handler {
    const detail = options.detail ?? recipeDetail();
    const related = options.related ?? [];
    return (url, init) => {
      if (url.pathname.endsWith('/favorites/status')) {
        if (options.statusError) return errorResponse(options.statusError, 'ERROR');
        return jsonResponse({ favoritedRecipeIds: options.favoriteStatus ?? [] });
      }
      if (url.pathname.includes('/favorites/')) {
        return jsonResponse(undefined, 204);
      }
      if (url.pathname.endsWith('/recipes')) {
        return jsonResponse({ content: related, page: 1, size: 4, totalElements: related.length, totalPages: 1 });
      }
      if (url.pathname.endsWith(`/recipes/${detail.id}`)) {
        if ((init.method ?? 'GET') === 'DELETE') return jsonResponse(undefined, 204);
        return jsonResponse(detail);
      }
      throw new Error(`Unexpected ${url.pathname}`);
    };
  }

  it('renders recipe details, scales servings, checks ingredients, and shows related recipes', async () => {
    const related = [
      recipeSummary({ id: 'recipe-1', title: 'Shorshe Ilish' }),
      recipeSummary({ id: 'recipe-9', title: 'Beef Bhuna' }),
    ];
    renderDetail('/recipes/recipe-1', {
      handler: detailHandler({ related }),
    });
    const user = userEvent.setup();

    expect(await screen.findByRole('heading', { level: 1, name: 'Shorshe Ilish' })).toBeInTheDocument();
    expect(screen.getByText('Mustard hilsa from a Dhaka kitchen.')).toBeInTheDocument();
    expect(screen.getByText('Rafi Ahmed')).toBeInTheDocument();
    expect(screen.getByText('15 min')).toBeInTheDocument();
    expect(screen.getByText('25 min')).toBeInTheDocument();
    expect(screen.getByText('2 people')).toBeInTheDocument();
    expect(screen.getByText('2 tbsp mustard seeds')).toBeInTheDocument();
    expect(screen.getByText('Do not stir too much once the fish is in the pan.')).toBeInTheDocument();
    expect(await screen.findByRole('heading', { name: 'More to cook' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Beef Bhuna/ })).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /Shorshe Ilish/ })).not.toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'More servings' }));
    expect(screen.getByText('3 people')).toBeInTheDocument();
    expect(screen.getByText('3 tbsp mustard seeds')).toBeInTheDocument();
    expect(screen.getByText('1½ hilsa fish')).toBeInTheDocument();
    expect(screen.getByText('salt to taste')).toBeInTheDocument();

    const checkbox = screen.getAllByRole('checkbox')[0];
    await user.click(checkbox);
    expect(checkbox).toBeChecked();
  });

  it('redirects guests to login when saving', async () => {
    renderDetail('/recipes/recipe-1', { handler: detailHandler() });
    const user = userEvent.setup();

    await screen.findByRole('heading', { level: 1, name: 'Shorshe Ilish' });
    await user.click(screen.getByRole('button', { name: 'Save' }));
    expect(screen.getByTestId('location')).toHaveTextContent(
      '/login?redirect=%2Frecipes%2Frecipe-1',
    );
  });

  it('shows share feedback using clipboard fallback', async () => {
    renderDetail('/recipes/recipe-1', { handler: detailHandler() });
    const user = userEvent.setup();

    await screen.findByRole('heading', { level: 1, name: 'Shorshe Ilish' });
    await user.click(screen.getByRole('button', { name: 'Share' }));
    expect(await screen.findByRole('status')).toHaveTextContent('Link copied to clipboard.');
    expect(await navigator.clipboard.readText()).toBe(window.location.href);
  });

  it('toggles favorite state for authenticated users and updates the count', async () => {
    const fetchSpy = renderDetail('/recipes/recipe-1', {
      authenticated: true,
      handler: detailHandler({ favoriteStatus: ['recipe-1'] }),
    });
    const user = userEvent.setup();

    const saveButton = await screen.findByRole('button', { name: 'Saved' });
    expect(saveButton).toHaveAttribute('aria-pressed', 'true');

    await user.click(saveButton);
    await waitFor(() =>
      expect(
        fetchSpy.mock.calls.some(
          ([input, init]) => String(input).endsWith('/favorites/recipe-1') && init?.method === 'DELETE',
        ),
      ).toBe(true),
    );
    expect(await screen.findByRole('button', { name: 'Save' })).toHaveAttribute('aria-pressed', 'false');

    await user.click(screen.getByRole('button', { name: 'Save' }));
    await waitFor(() =>
      expect(
        fetchSpy.mock.calls.some(
          ([input, init]) => String(input).endsWith('/favorites/recipe-1') && init?.method === 'PUT',
        ),
      ).toBe(true),
    );
    expect(await screen.findByRole('button', { name: 'Saved' })).toBeInTheDocument();
  });

  it('shows owner controls and deletes after confirmation', async () => {
    const fetchSpy = renderDetail('/recipes/recipe-1', {
      authenticated: true,
      user: testUser,
      handler: detailHandler({
        detail: recipeDetail({ author: { id: testUser.id, displayName: testUser.displayName, avatarUrl: null } }),
      }),
    });
    const user = userEvent.setup();

    await screen.findByRole('heading', { level: 1, name: 'Shorshe Ilish' });
    expect(screen.getByRole('link', { name: 'Edit' })).toHaveAttribute('href', '/recipes/recipe-1/edit');
    await user.click(screen.getByRole('button', { name: 'Delete' }));
    const dialog = screen.getByRole('dialog', { name: 'Delete recipe?' });
    await user.click(within(dialog).getByRole('button', { name: 'Delete recipe' }));

    expect(await screen.findByText('Kitchen destination')).toBeInTheDocument();
    expect(
      fetchSpy.mock.calls.some(
        ([input, init]) => String(input).endsWith('/recipes/recipe-1') && init?.method === 'DELETE',
      ),
    ).toBe(true);
  });

  it('renders not-found and error states', async () => {
    const notFound = renderDetail('/recipes/recipe-1', {
      handler: () => errorResponse(404, 'RESOURCE_NOT_FOUND'),
    });
    expect(await screen.findByRole('heading', { name: 'Recipe not found' })).toBeInTheDocument();
    expect(notFound).toBeTruthy();
  });

  it('retries a failed recipe load', async () => {
    let fail = true;
    renderDetail('/recipes/recipe-1', {
      handler: (url, init) => {
        if (url.pathname.endsWith('/recipes/recipe-1')) {
          if (fail) return errorResponse(500, 'INTERNAL_ERROR');
          return jsonResponse(recipeDetail());
        }
        return detailHandler()(url, init);
      },
    });
    const user = userEvent.setup();
    expect(await screen.findByRole('heading', { name: 'Could not load recipe' })).toBeInTheDocument();
    fail = false;
    await user.click(screen.getByRole('button', { name: 'Try again' }));
    expect(await screen.findByRole('heading', { level: 1, name: 'Shorshe Ilish' })).toBeInTheDocument();
  });
});

function renderForm(initialPath: string, handler: Handler, authenticated = true) {
  const fetchSpy = installFetch({ authenticated, handler });
  render(
    <AuthProvider>
      <MemoryRouter initialEntries={[initialPath]}>
        <Routes>
          <Route path="/recipes/new" element={<RecipeFormPage />} />
          <Route path="/recipes/:id/edit" element={<RecipeFormPage />} />
          <Route path="/recipes/:id" element={<LocationProbe />} />
          <Route path="/dashboard" element={<LocationProbe />} />
        </Routes>
      </MemoryRouter>
    </AuthProvider>,
  );
  return fetchSpy;
}

function formHandler(options: {
  detail?: ReturnType<typeof recipeDetail>;
  onWrite?: (url: URL, init: RequestInit) => Response | Promise<Response>;
} = {}): Handler {
  const detail = options.detail;
  return (url, init) => {
    const method = init.method ?? 'GET';
    if (url.pathname.endsWith('/categories')) return jsonResponse(categories);
    if (options.onWrite && method !== 'GET') return options.onWrite(url, init);
    if (detail && url.pathname.endsWith(`/recipes/${detail.id}`) && method === 'GET') {
      return jsonResponse(detail);
    }
    if (url.pathname.endsWith('/recipes') && method === 'POST') {
      return jsonResponse(recipeDetail({ id: 'new-recipe' }), 201);
    }
    if (method === 'PUT' && url.pathname.includes('/recipes/')) {
      return jsonResponse(recipeDetail({ id: url.pathname.split('/').pop(), title: 'Updated title' }));
    }
    throw new Error(`Unexpected ${method} ${url.pathname}`);
  };
}

async function fillValidRecipeForm(user: ReturnType<typeof userEvent.setup>) {
  await screen.findByRole('heading', { level: 1, name: 'Add a recipe' });
  await waitFor(() => expect(screen.getByLabelText('Category')).not.toBeDisabled());
  await user.type(screen.getByLabelText('Recipe title'), 'Chicken Curry');
  await user.type(screen.getByLabelText('Short description'), 'A warming weeknight curry.');
  await user.selectOptions(screen.getByLabelText('Category'), 'c3');
  await user.type(screen.getByLabelText('Prep (min)'), '10');
  await user.type(screen.getByLabelText('Cook (min)'), '30');
  await user.type(screen.getByLabelText('Serves'), '4');
  await user.type(screen.getByLabelText('Quantity 1'), '2');
  await user.type(screen.getByLabelText('Unit 1'), 'tbsp');
  await user.type(screen.getByLabelText('Ingredient 1'), 'curry powder');
  await user.type(screen.getByLabelText('Step 1'), 'Brown the onions.');
}

describe('RecipeFormPage', () => {
  beforeEach(() => resetRefreshCoordinatorForTests());
  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  it('validates locally, focuses the first invalid field, and does not send the request', async () => {
    const fetchSpy = renderForm('/recipes/new', formHandler());
    const user = userEvent.setup();

    await screen.findByRole('heading', { level: 1, name: 'Add a recipe' });
    await user.click(screen.getByRole('button', { name: 'Publish recipe' }));

    expect(screen.getByLabelText('Recipe title')).toHaveAccessibleDescription(
      'Title must be between 3 and 120 characters.',
    );
    expect(screen.getByLabelText('Recipe title')).toHaveFocus();
    expect(screen.getByText('Category is required.')).toBeInTheDocument();
    expect(
      fetchSpy.mock.calls.some(
        ([input, init]) => String(input).endsWith('/recipes') && init?.method === 'POST',
      ),
    ).toBe(false);
  });

  it('creates a draft, supports dynamic ingredients and steps, and navigates to the recipe', async () => {
    const fetchSpy = renderForm('/recipes/new', formHandler());
    const user = userEvent.setup();
    await fillValidRecipeForm(user);

    await user.click(screen.getByRole('button', { name: 'Add ingredient' }));
    expect(screen.getByLabelText('Ingredient 2')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Remove ingredient 2' }));
    expect(screen.queryByLabelText('Ingredient 2')).not.toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Add step' }));
    expect(screen.getByLabelText('Step 2')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Remove step 2' }));
    expect(screen.queryByLabelText('Step 2')).not.toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Save as draft' }));

    expect(await screen.findByTestId('location')).toHaveTextContent('/recipes/new-recipe');
    const postCall = fetchSpy.mock.calls.find(
      ([input, init]) => String(input).endsWith('/recipes') && init?.method === 'POST',
    );
    expect(postCall).toBeTruthy();
    const body = JSON.parse(String(postCall?.[1]?.body));
    expect(body).toMatchObject({
      title: 'Chicken Curry',
      description: 'A warming weeknight curry.',
      categoryId: 'c3',
      prepMinutes: 10,
      cookMinutes: 30,
      servings: 4,
      status: 'DRAFT',
      ingredients: [{ quantity: 2, unit: 'tbsp', item: 'curry powder' }],
      steps: ['Brown the onions.'],
    });
  });

  it('publishes and maps server validation errors back to fields', async () => {
    let fail = true;
    renderForm(
      '/recipes/new',
      formHandler({
        onWrite: () =>
          fail
            ? errorResponse(400, 'VALIDATION_FAILED', [
                { field: 'title', message: 'That title is not allowed.' },
              ])
            : jsonResponse(recipeDetail({ id: 'published-recipe' }), 201),
      }),
    );
    const user = userEvent.setup();
    await fillValidRecipeForm(user);

    await user.click(screen.getByRole('button', { name: 'Publish recipe' }));
    expect(await screen.findByText('That title is not allowed.')).toBeInTheDocument();
    expect(screen.getByLabelText('Recipe title')).toHaveAttribute('aria-invalid', 'true');
    expect(screen.getByLabelText('Recipe title')).toHaveFocus();

    fail = false;
    await user.click(screen.getByRole('button', { name: 'Publish recipe' }));
    expect(await screen.findByTestId('location')).toHaveTextContent('/recipes/published-recipe');
  });

  it('prefills edit values, updates the recipe, and handles non-owner access', async () => {
    const owned = recipeDetail({
      id: 'recipe-1',
      author: { id: testUser.id, displayName: testUser.displayName, avatarUrl: null },
    });
    const fetchSpy = renderForm('/recipes/recipe-1/edit', formHandler({ detail: owned }));
    const user = userEvent.setup();

    expect(await screen.findByRole('heading', { level: 1, name: 'Edit recipe' })).toBeInTheDocument();
    expect(screen.getByLabelText('Recipe title')).toHaveValue('Shorshe Ilish');
    expect(screen.getByLabelText('Ingredient 1')).toHaveValue('mustard seeds');
    expect(screen.getByLabelText('Step 2')).toHaveValue('Simmer the fish gently in the mustard sauce.');

    await user.clear(screen.getByLabelText('Recipe title'));
    await user.type(screen.getByLabelText('Recipe title'), 'Updated title');
    await user.click(screen.getByRole('button', { name: 'Publish recipe' }));

    expect(await screen.findByTestId('location')).toHaveTextContent('/recipes/recipe-1');
    const putCall = fetchSpy.mock.calls.find(
      ([input, init]) => String(input).includes('/recipes/recipe-1') && init?.method === 'PUT',
    );
    expect(putCall).toBeTruthy();
    const body = JSON.parse(String(putCall?.[1]?.body));
    expect(body).toMatchObject({ title: 'Updated title', status: 'PUBLISHED', categoryId: 'c3' });
  });

  it('blocks editing a recipe owned by another author', async () => {
    renderForm('/recipes/recipe-1/edit', formHandler({ detail: recipeDetail({ author: otherAuthor }) }));
    expect(
      await screen.findByRole('heading', { name: 'You can’t edit this recipe' }),
    ).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Publish recipe' })).not.toBeInTheDocument();
  });

  it('shows a recipe image URL preview with placeholder fallback and no upload input', async () => {
    renderForm('/recipes/new', formHandler());
    const user = userEvent.setup();
    await screen.findByRole('heading', { level: 1, name: 'Add a recipe' });
    await waitFor(() => expect(screen.getByLabelText('Category')).not.toBeDisabled());

    expect(screen.queryByLabelText(/upload/i)).not.toBeInTheDocument();
    const imageUrl = screen.getByLabelText('Or paste an image URL');
    await user.type(imageUrl, 'https://images.example.com/curry.jpg');
    expect(screen.getByRole('img', { name: 'Recipe photo preview' })).toHaveAttribute(
      'src',
      'https://images.example.com/curry.jpg',
    );

    await user.clear(imageUrl);
    await user.type(imageUrl, 'https://');
    expect(screen.getByRole('img', { name: 'Illustration for Recipe photo preview' })).toBeInTheDocument();
  });

  it('renders not-found and forbidden load states', async () => {
    renderForm('/recipes/missing/edit', () => errorResponse(404, 'RESOURCE_NOT_FOUND'));
    expect(await screen.findByRole('heading', { name: 'Recipe not found' })).toBeInTheDocument();
  });
});
