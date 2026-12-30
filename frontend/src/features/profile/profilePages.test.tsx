import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { MainLayout } from '../../components/layout/MainLayout';
import { resetRefreshCoordinatorForTests } from '../../lib/refreshCoordinator';
import { tokenStore } from '../../lib/tokenStore';
import { LoginPage } from '../auth/pages/LoginPage';
import { AuthProvider } from '../auth/AuthContext';
import { RequireAuth } from '../auth/guards';
import { EditProfilePage } from './pages/EditProfilePage';
import { ProfilePage } from './pages/ProfilePage';
import type { UserProfile } from '../../types/api';

const baseProfile: UserProfile = {
  id: '11111111-1111-1111-1111-111111111111',
  email: 'cook@example.com',
  displayName: 'Test Cook',
  avatarUrl: null,
  roles: ['ROLE_USER'],
  createdAt: '2026-12-26T10:00:00Z',
};

function profileWith(overrides: Partial<UserProfile> = {}): UserProfile {
  return { ...baseProfile, ...overrides };
}

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(body === undefined ? null : JSON.stringify(body), {
    status,
    headers: { 'content-type': 'application/json' },
  });
}

function errorResponse(status: number, code: string, details: unknown[] = []): Response {
  return jsonResponse({ status, code, message: 'error', details }, status);
}

function authBody(user: UserProfile = baseProfile) {
  return {
    accessToken: 'access-token',
    tokenType: 'Bearer',
    expiresIn: 900,
    user,
  };
}

type Handler = (url: string, init: RequestInit) => Response | Promise<Response>;

function installFetch(options: { authenticated?: boolean; user?: UserProfile; handler?: Handler } = {}) {
  const { authenticated = true, user = baseProfile, handler } = options;
  const spy = vi.fn<typeof fetch>(async (input, init = {}) => {
    const url = String(input);
    if (url.endsWith('/auth/refresh')) {
      return authenticated ? jsonResponse(authBody(user)) : errorResponse(401, 'INVALID_REFRESH_TOKEN');
    }
    if (!handler) throw new Error(`Unexpected request: ${url}`);
    return handler(url, init);
  });
  vi.stubGlobal('fetch', spy);
  return spy;
}

function renderProtected(initialPath: string, options: Parameters<typeof installFetch>[0] = {}) {
  const fetchSpy = installFetch(options);
  render(
    <AuthProvider>
      <MemoryRouter initialEntries={[initialPath]}>
        <Routes>
          <Route path="/" element={<span>Home destination</span>} />
          <Route path="/login" element={<LoginPage />} />
          <Route path="/dashboard" element={<span>Kitchen destination</span>} />
          <Route
            path="/dashboard/profile"
            element={
              <RequireAuth>
                <ProfilePage />
              </RequireAuth>
            }
          />
          <Route
            path="/dashboard/profile/edit"
            element={
              <RequireAuth>
                <EditProfilePage />
              </RequireAuth>
            }
          />
        </Routes>
      </MemoryRouter>
    </AuthProvider>,
  );
  return fetchSpy;
}

describe('protected profile pages', () => {
  beforeEach(() => {
    resetRefreshCoordinatorForTests();
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  it('redirects guests from protected profile routes to login with a return path', async () => {
    installFetch({ authenticated: false });
    const { createMemoryRouter } = await import('react-router-dom');
    const { RouterProvider } = await import('react-router-dom');
    const router = createMemoryRouter(
      [
        {
          element: <RequireAuth />,
          children: [
            { path: '/dashboard/profile', element: <ProfilePage /> },
          ],
        },
        { path: '/login', element: <LoginPage /> },
      ],
      { initialEntries: ['/dashboard/profile'] },
    );
    render(
      <AuthProvider>
        <RouterProvider router={router} />
      </AuthProvider>,
    );

    expect(
      await screen.findByRole('heading', { level: 1, name: 'Welcome back' }),
    ).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/login');
    expect(router.state.location.search).toContain('redirect=%2Fdashboard%2Fprofile');
  });

  it('shows the profile details with read-only email and responsive layout', async () => {
    renderProtected('/dashboard/profile');
    expect(
      await screen.findByRole('heading', { level: 1, name: 'Profile' }),
    ).toBeInTheDocument();
    expect(screen.getByText('cook@example.com')).toBeInTheDocument();
    expect(screen.getByText('Email is read-only and cannot be changed.')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Edit profile' })).toHaveAttribute(
      'href',
      '/dashboard/profile/edit',
    );
    const grid = screen.getByRole('heading', { name: 'Profile' }).closest('section')
      ?.querySelector('.grid');
    expect(grid).toHaveClass('lg:grid-cols-[minmax(0,1fr)_minmax(0,1.1fr)]');
  });

  it('supports edit, cancel, and save with updated in-memory profile state', async () => {
    const user = userEvent.setup();
    const fetchSpy = renderProtected('/dashboard/profile/edit', {
      handler: (url, init) => {
        if (url.endsWith('/users/me') && init.method === 'PATCH') {
          return jsonResponse(
            profileWith({
              displayName: 'Updated Name',
              avatarUrl: 'https://example.com/new.png',
            }),
          );
        }
        throw new Error(`Unexpected request: ${url}`);
      },
    });

    expect(
      await screen.findByRole('heading', { level: 1, name: 'Edit profile' }),
    ).toBeInTheDocument();
    const email = screen.getByLabelText('Email');
    expect(email).toHaveAttribute('readonly');
    expect(email).toHaveValue('cook@example.com');

    await user.click(screen.getByRole('link', { name: 'Cancel' }));
    expect(
      await screen.findByRole('heading', { level: 1, name: 'Profile' }),
    ).toBeInTheDocument();

    await user.click(screen.getByRole('link', { name: 'Edit profile' }));
    await screen.findByRole('heading', { level: 1, name: 'Edit profile' });
    const nameInput = screen.getByLabelText('Name');
    await user.clear(nameInput);
    await user.type(nameInput, 'Updated Name');
    await user.type(
      screen.getByLabelText('Profile image URL'),
      'https://example.com/new.png',
    );
    await user.click(screen.getByRole('button', { name: 'Save changes' }));

    expect(
      await screen.findByRole('heading', { level: 1, name: 'Profile' }),
    ).toBeInTheDocument();
    expect(screen.getByRole('heading', { level: 2, name: 'Updated Name' })).toBeInTheDocument();
    expect(screen.getByText('https://example.com/new.png')).toBeInTheDocument();
    const patchCall = fetchSpy.mock.calls.find(
      ([url, init]) => String(url).endsWith('/users/me') && (init as RequestInit)?.method === 'PATCH',
    );
    expect(patchCall).toBeDefined();
    expect(JSON.parse(String((patchCall![1] as RequestInit).body))).toEqual({
      displayName: 'Updated Name',
      avatarUrl: 'https://example.com/new.png',
    });
  });

  it('saves an edited profile and clears the avatar explicitly with avatarUrl: null', async () => {
    const user = userEvent.setup();
    const oldAvatar = profileWith({ avatarUrl: 'https://example.com/old.png' });
    let patchBody: unknown;
    const fetchSpy = renderProtected('/dashboard/profile/edit', {
      user: oldAvatar,
      handler: (url, init) => {
        if (url.endsWith('/users/me') && init.method === 'PATCH') {
          patchBody = JSON.parse(String(init.body));
          return jsonResponse(profileWith({ displayName: 'Test Cook', avatarUrl: null }));
        }
        throw new Error(`Unexpected request: ${url}`);
      },
    });

    await screen.findByRole('heading', { level: 1, name: 'Edit profile' });
    await user.clear(screen.getByLabelText('Profile image URL'));
    await user.click(screen.getByRole('button', { name: 'Save changes' }));

    expect(
      await screen.findByRole('heading', { level: 1, name: 'Profile' }),
    ).toBeInTheDocument();
    expect(patchBody).toEqual({ displayName: 'Test Cook', avatarUrl: null });
    expect(screen.getByText('No profile image set')).toBeInTheDocument();
    expect(fetchSpy).toHaveBeenCalled();
  });

  it('validates edit profile fields and maps server field errors', async () => {
    const user = userEvent.setup();
    const fetchSpy = renderProtected('/dashboard/profile/edit', {
      handler: (url, init) => {
        if (url.endsWith('/users/me') && init.method === 'PATCH') {
          return errorResponse(400, 'VALIDATION_FAILED', [
            { field: 'displayName', message: 'must be between 2 and 100 characters' },
          ]);
        }
        throw new Error(`Unexpected request: ${url}`);
      },
    });

    await screen.findByRole('heading', { level: 1, name: 'Edit profile' });
    const nameInput = screen.getByLabelText('Name');
    await user.clear(nameInput);
    await user.type(nameInput, 'A');
    await user.type(screen.getByLabelText('Profile image URL'), 'ftp://example.com/a.png');
    await user.click(screen.getByRole('button', { name: 'Save changes' }));

    expect(nameInput).toHaveAccessibleDescription(
      'Name must be between 2 and 100 characters.',
    );
    expect(nameInput).toHaveFocus();
    expect(screen.getByLabelText('Profile image URL')).toHaveAccessibleDescription(
      'Leave blank to remove your profile image. Enter an http or https URL.',
    );
    expect(fetchSpy.mock.calls.filter(([url, init]) =>
      String(url).endsWith('/users/me') && (init as RequestInit)?.method === 'PATCH',
    )).toHaveLength(0);

    await user.clear(nameInput);
    await user.type(nameInput, 'Valid Name');
    await user.clear(screen.getByLabelText('Profile image URL'));
    await user.click(screen.getByRole('button', { name: 'Save changes' }));
    expect(
      screen.getByLabelText('Name'),
    ).toHaveAccessibleDescription('Name must be between 2 and 100 characters');
  });

  it('prevents duplicate profile saves', async () => {
    const user = userEvent.setup();
    let resolvePatch: (response: Response) => void = () => undefined;
    renderProtected('/dashboard/profile/edit', {
      handler: (url, init) => {
        if (url.endsWith('/users/me') && init.method === 'PATCH') {
          return new Promise<Response>((resolve) => {
            resolvePatch = resolve;
          });
        }
        throw new Error(`Unexpected request: ${url}`);
      },
    });
    await screen.findByRole('heading', { level: 1, name: 'Edit profile' });

    const button = screen.getByRole('button', { name: 'Save changes' });
    await user.click(button);
    await user.click(button);
    expect(screen.getByRole('button', { name: /saving/i })).toBeDisabled();
    resolvePatch(jsonResponse(profileWith()));
    expect(
      await screen.findByRole('heading', { level: 1, name: 'Profile' }),
    ).toBeInTheDocument();
  });

  it('validates password change and shows server current-password errors without signing out', async () => {
    const user = userEvent.setup();
    const fetchSpy = renderProtected('/dashboard/profile', {
      handler: (url, init) => {
        if (url.endsWith('/users/me/password') && init.method === 'PUT') {
          return errorResponse(400, 'VALIDATION_FAILED', [
            { field: 'currentPassword', message: 'is incorrect' },
          ]);
        }
        throw new Error(`Unexpected request: ${url}`);
      },
    });
    await screen.findByRole('heading', { level: 1, name: 'Profile' });

    await user.click(screen.getByRole('button', { name: 'Change password' }));
    expect(screen.getByLabelText('Current password')).toHaveAccessibleDescription(
      'Current password is required.',
    );
    expect(screen.getByLabelText('New password')).toHaveAccessibleDescription(
      'At least 8 characters. New password is required.',
    );
    expect(screen.getByLabelText('Confirm new password')).toHaveAccessibleDescription(
      'Please confirm your new password.',
    );
    expect(fetchSpy.mock.calls.filter(([url]) => String(url).endsWith('/users/me/password'))).toHaveLength(0);

    await user.type(screen.getByLabelText('Current password'), 'wrong password');
    await user.type(screen.getByLabelText('New password'), 'new strong password');
    await user.type(screen.getByLabelText('Confirm new password'), 'new strong password');
    await user.click(screen.getByRole('button', { name: 'Change password' }));

    const current = screen.getByLabelText('Current password');
    await waitFor(() =>
      expect(current).toHaveAccessibleDescription('Current password is incorrect.'),
    );
    expect(current).toHaveFocus();
    expect(screen.getByRole('heading', { level: 1, name: 'Profile' })).toBeInTheDocument();
    expect(tokenStore.getAccessToken()).toBe('access-token');
  });

  it('signs out after a successful password change and allows logging in with the new password', async () => {
    const user = userEvent.setup();
    const fetchSpy = renderProtected('/dashboard/profile', {
      handler: (url, init) => {
        if (url.endsWith('/users/me/password') && init.method === 'PUT') {
          return new Response(null, { status: 204 });
        }
        if (url.endsWith('/auth/login') && init.method === 'POST') {
          return jsonResponse(authBody());
        }
        throw new Error(`Unexpected request: ${url}`);
      },
    });
    await screen.findByRole('heading', { level: 1, name: 'Profile' });

    await user.type(screen.getByLabelText('Current password'), 'old strong password');
    await user.type(screen.getByLabelText('New password'), 'new strong password');
    await user.type(screen.getByLabelText('Confirm new password'), 'new strong password');
    await user.click(screen.getByRole('button', { name: 'Change password' }));

    expect(
      await screen.findByRole('heading', { level: 1, name: 'Welcome back' }),
    ).toBeInTheDocument();
    expect(tokenStore.getAccessToken()).toBeNull();

    await user.type(screen.getByLabelText('Email'), 'cook@example.com');
    await user.type(screen.getByLabelText('Password'), 'new strong password');
    await user.click(screen.getByRole('button', { name: 'Login' }));

    await waitFor(() => {
      const returnedToProfile = screen.queryByRole('heading', { level: 1, name: 'Profile' });
      const returnedToKitchen = screen.queryByText('Kitchen destination');
      expect(returnedToProfile ?? returnedToKitchen).toBeTruthy();
    });
    const loginCall = fetchSpy.mock.calls.find(([url]) => String(url).endsWith('/auth/login'))!;
    expect(JSON.parse(String((loginCall[1] as RequestInit).body))).toEqual({
      email: 'cook@example.com',
      password: 'new strong password',
    });
  });

  it('confirms and cancels logout and logout-all with accessible dialogs', async () => {
    const user = userEvent.setup();
    const fetchSpy = renderProtected('/dashboard/profile', {
      handler: (url, init) => {
        if (url.endsWith('/auth/logout') && init.method === 'POST') {
          return new Response(null, { status: 204 });
        }
        if (url.endsWith('/auth/logout-all') && init.method === 'POST') {
          return new Response(null, { status: 204 });
        }
        throw new Error(`Unexpected request: ${url}`);
      },
    });
    await screen.findByRole('heading', { level: 1, name: 'Profile' });

    await user.click(screen.getByRole('button', { name: 'Log out' }));
    let dialog = screen.getByRole('dialog', { name: 'Log out?' });
    expect(dialog).toHaveAttribute('aria-modal', 'true');
    expect(within(dialog).getByRole('button', { name: 'Cancel' })).toHaveFocus();
    await user.keyboard('{Escape}');
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(fetchSpy.mock.calls.filter(([url]) => String(url).endsWith('/auth/logout'))).toHaveLength(0);

    await user.click(screen.getByRole('button', { name: 'Log out' }));
    dialog = screen.getByRole('dialog', { name: 'Log out?' });
    await user.click(within(dialog).getByRole('button', { name: 'Log out' }));
    expect(await screen.findByText('Home destination')).toBeInTheDocument();
    const logoutCall = fetchSpy.mock.calls.find(([url]) => String(url).endsWith('/auth/logout'))!;
    const logoutInit = logoutCall[1] as RequestInit;
    expect(logoutInit.credentials).toBe('include');
    expect((logoutInit.headers as Record<string, string>)['X-CSRF-Header']).toBe('1');
  });

  it('logs out everywhere after confirmation', async () => {
    const user = userEvent.setup();
    const fetchSpy = renderProtected('/dashboard/profile', {
      handler: (url, init) => {
        if (url.endsWith('/auth/logout-all') && init.method === 'POST') {
          return new Response(null, { status: 204 });
        }
        throw new Error(`Unexpected request: ${url}`);
      },
    });
    await screen.findByRole('heading', { level: 1, name: 'Profile' });

    await user.click(screen.getByRole('button', { name: 'Log out everywhere' }));
    const dialog = screen.getByRole('dialog', { name: 'Log out everywhere?' });
    expect(within(dialog).getByRole('button', { name: 'Log out everywhere' })).toHaveClass(
      'bg-accent',
    );
    await user.click(within(dialog).getByRole('button', { name: 'Log out everywhere' }));
    expect(await screen.findByText('Home destination')).toBeInTheDocument();
    const logoutAllCall = fetchSpy.mock.calls.find(([url]) =>
      String(url).endsWith('/auth/logout-all'),
    )!;
    const init = logoutAllCall[1] as RequestInit;
    expect(init.credentials).toBe('omit');
    expect((init.headers as Record<string, string>).Authorization).toBe('Bearer access-token');
  });
});

describe('header account state', () => {
  beforeEach(() => {
    resetRefreshCoordinatorForTests();
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  function renderWithLayout(
    options: Parameters<typeof installFetch>[0],
    initialPath = '/dashboard/profile',
  ) {
    installFetch(options);
    render(
      <AuthProvider>
        <MemoryRouter initialEntries={[initialPath]}>
          <Routes>
            <Route element={<MainLayout />}>
              <Route path="/" element={<span>Home destination</span>} />
              <Route
                path="/dashboard/profile"
                element={
                  <RequireAuth>
                    <ProfilePage />
                  </RequireAuth>
                }
              />
            </Route>
            <Route path="/login" element={<LoginPage />} />
          </Routes>
        </MemoryRouter>
      </AuthProvider>,
    );
  }

  it('shows guest header actions on public pages', async () => {
    renderWithLayout({ authenticated: false }, '/');

    expect(await screen.findByText('Home destination')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Log in' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Register' })).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'New recipe' })).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Your account' })).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'My kitchen' })).not.toBeInTheDocument();
  });

  it('shows authenticated header controls with profile avatar link and transitions to guest after logout', async () => {
    const user = userEvent.setup();
    installFetch({
      user: profileWith({ avatarUrl: 'https://example.com/avatar.png' }),
      handler: (url, init) => {
        if (url.endsWith('/auth/logout') && init.method === 'POST') {
          return new Response(null, { status: 204 });
        }
        throw new Error(`Unexpected request: ${url}`);
      },
    });
    render(
      <AuthProvider>
        <MemoryRouter initialEntries={['/dashboard/profile']}>
          <Routes>
            <Route element={<MainLayout />}>
              <Route path="/" element={<span>Home destination</span>} />
              <Route
                path="/dashboard/profile"
                element={
                  <RequireAuth>
                    <ProfilePage />
                  </RequireAuth>
                }
              />
            </Route>
            <Route path="/login" element={<LoginPage />} />
          </Routes>
        </MemoryRouter>
      </AuthProvider>,
    );

    await screen.findByRole('heading', { level: 1, name: 'Profile' });
    const accountLink = screen.getByRole('link', { name: 'Your account' });
    expect(accountLink).toHaveAttribute('href', '/dashboard/profile');
    expect(accountLink.querySelector('img')).toHaveAttribute(
      'src',
      'https://example.com/avatar.png',
    );
    expect(screen.getByRole('link', { name: 'New recipe' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'My kitchen' })).toHaveAttribute(
      'href',
      '/dashboard',
    );
    expect(screen.queryByRole('link', { name: 'Log in' })).not.toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Log out' }));
    const dialog = screen.getByRole('dialog', { name: 'Log out?' });
    await user.click(within(dialog).getByRole('button', { name: 'Log out' }));

    expect(await screen.findByText('Home destination')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Log in' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Register' })).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Your account' })).not.toBeInTheDocument();
  });
});

