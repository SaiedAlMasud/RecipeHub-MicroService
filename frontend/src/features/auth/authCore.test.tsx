import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { apiRequest } from '../../lib/apiClient';
import { ApiError, normalizeApiError } from '../../lib/apiError';
import { safeReturnPath } from '../../lib/navigation';
import {
  clearAuthSession,
  configureAuthCallbacks,
  refreshAccessToken,
  resetRefreshCoordinatorForTests,
} from '../../lib/refreshCoordinator';
import { tokenStore } from '../../lib/tokenStore';
import { authApi } from './api/authApi';
import { AuthProvider, useAuth } from './AuthContext';
import { GuestOnly, RequireAuth } from './guards';

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'content-type': 'application/json' },
  });
}

function errorResponse(status: number, code: string): Response {
  return jsonResponse({ status, code, message: 'error', requestId: 'req-1' }, status);
}

const profile = {
  id: '11111111-1111-1111-1111-111111111111',
  email: 'cook@example.com',
  displayName: 'Test Cook',
  avatarUrl: null,
  roles: ['ROLE_USER'],
  createdAt: '2026-12-26T10:00:00Z',
};

function authBody(token = 'access-token') {
  return {
    accessToken: token,
    tokenType: 'Bearer',
    expiresIn: 900,
    user: profile,
  };
}

function fetchMock() {
  return vi.fn<typeof fetch>();
}

describe('auth core', () => {
  beforeEach(() => {
    resetRefreshCoordinatorForTests();
    window.localStorage.clear();
    window.sessionStorage.clear();
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  it('keeps access tokens only in memory and normalizes error envelopes', () => {
    tokenStore.setAccessToken('in-memory-only');
    expect(tokenStore.getAccessToken()).toBe('in-memory-only');
    expect(window.localStorage.length).toBe(0);
    expect(window.sessionStorage.length).toBe(0);

    const error = normalizeApiError(429, {
      status: 429,
      code: 'RATE_LIMITED',
      message: 'Too many requests',
      requestId: 'r-1',
    });
    expect(error).toBeInstanceOf(ApiError);
    expect(error.status).toBe(429);
    expect(error.code).toBe('RATE_LIMITED');
    expect(error.requestId).toBe('r-1');
  });

  it('scopes credentials, CSRF headers, and bearer tokens per endpoint', async () => {
    const fetchSpy = fetchMock();
    vi.stubGlobal('fetch', fetchSpy);
    tokenStore.setAccessToken('existing-token');

    fetchSpy.mockResolvedValueOnce(jsonResponse(authBody('new-token')));
    await authApi.register({
      displayName: 'Test Cook',
      email: 'cook@example.com',
      password: 'correct horse battery',
    });
    let [, init] = fetchSpy.mock.calls[0] as [string, RequestInit];
    let headers = init.headers as Record<string, string>;
    expect(init.credentials).toBe('include');
    expect(headers.Authorization).toBeUndefined();
    expect(headers['X-CSRF-Header']).toBeUndefined();

    fetchSpy.mockResolvedValueOnce(new Response(null, { status: 204 }));
    await authApi.logout();
    [, init] = fetchSpy.mock.calls[1] as [string, RequestInit];
    headers = init.headers as Record<string, string>;
    expect(init.credentials).toBe('include');
    expect(headers['X-CSRF-Header']).toBe('1');
    expect(headers.Authorization).toBeUndefined();

    tokenStore.setAccessToken('existing-token');
    fetchSpy.mockResolvedValueOnce(new Response(null, { status: 204 }));
    await authApi.logoutAll();
    [, init] = fetchSpy.mock.calls[2] as [string, RequestInit];
    headers = init.headers as Record<string, string>;
    expect(init.credentials).toBe('omit');
    expect(headers.Authorization).toBe('Bearer existing-token');
    expect(headers['X-CSRF-Header']).toBeUndefined();

    fetchSpy.mockResolvedValueOnce(jsonResponse(profile));
    await apiRequest('/users/me');
    [, init] = fetchSpy.mock.calls[3] as [string, RequestInit];
    headers = init.headers as Record<string, string>;
    expect(init.credentials).toBe('omit');
    expect(headers.Authorization).toBe('Bearer existing-token');
  });

  it('performs one silent single-flight refresh with cookie and CSRF header', async () => {
    const fetchSpy = fetchMock();
    vi.stubGlobal('fetch', fetchSpy);
    let resolveFetch: (response: Response) => void = () => undefined;
    fetchSpy.mockReturnValueOnce(
      new Promise<Response>((resolve) => {
        resolveFetch = resolve;
      }),
    );

    const first = refreshAccessToken();
    const second = refreshAccessToken();
    expect(fetchSpy).toHaveBeenCalledTimes(1);
    const [url, init] = fetchSpy.mock.calls[0] as [string, RequestInit];
    expect(url).toBe('/api/v1/auth/refresh');
    expect(init.credentials).toBe('include');
    expect((init.headers as Record<string, string>)['X-CSRF-Header']).toBe('1');

    resolveFetch(jsonResponse(authBody('refreshed')));
    await expect(first).resolves.toMatchObject({ accessToken: 'refreshed' });
    await expect(second).resolves.toMatchObject({ accessToken: 'refreshed' });
    expect(fetchSpy).toHaveBeenCalledTimes(1);
    expect(tokenStore.getAccessToken()).toBe('refreshed');
  });

  it('retries a refresh conflict exactly once and clears state on terminal 401', async () => {
    const fetchSpy = fetchMock();
    vi.stubGlobal('fetch', fetchSpy);
    fetchSpy
      .mockResolvedValueOnce(errorResponse(409, 'REFRESH_CONFLICT'))
      .mockResolvedValueOnce(jsonResponse(authBody('after-conflict')));
    await expect(refreshAccessToken()).resolves.toMatchObject({
      accessToken: 'after-conflict',
    });
    expect(fetchSpy).toHaveBeenCalledTimes(2);

    resetRefreshCoordinatorForTests();
    const onCleared = vi.fn();
    configureAuthCallbacks({ onCleared });
    tokenStore.setAccessToken('stale');
    fetchSpy.mockResolvedValueOnce(errorResponse(401, 'INVALID_REFRESH_TOKEN'));
    await expect(refreshAccessToken()).rejects.toBeInstanceOf(ApiError);
    expect(onCleared).toHaveBeenCalledTimes(1);
    expect(tokenStore.getAccessToken()).toBeNull();

    clearAuthSession();
  });

  it('retries an original request once after refresh and never loops or refreshes on 403', async () => {
    const fetchSpy = fetchMock();
    vi.stubGlobal('fetch', fetchSpy);
    tokenStore.setAccessToken('expired');
    fetchSpy
      .mockResolvedValueOnce(errorResponse(401, 'TOKEN_EXPIRED'))
      .mockResolvedValueOnce(jsonResponse(authBody('fresh')))
      .mockResolvedValueOnce(jsonResponse({ id: profile.id }));
    await expect(apiRequest('/users/me')).resolves.toEqual({ id: profile.id });
    expect(fetchSpy).toHaveBeenCalledTimes(3);
    const retryHeaders = (fetchSpy.mock.calls[2] as [string, RequestInit])[1]
      .headers as Record<string, string>;
    expect(retryHeaders.Authorization).toBe('Bearer fresh');

    resetRefreshCoordinatorForTests();
    tokenStore.setAccessToken('expired');
    fetchSpy.mockClear();
    fetchSpy
      .mockResolvedValueOnce(errorResponse(401, 'TOKEN_EXPIRED'))
      .mockResolvedValueOnce(errorResponse(401, 'INVALID_REFRESH_TOKEN'));
    await expect(apiRequest('/users/me')).rejects.toMatchObject({ status: 401 });
    expect(fetchSpy).toHaveBeenCalledTimes(2);

    resetRefreshCoordinatorForTests();
    fetchSpy.mockClear();
    fetchSpy.mockResolvedValueOnce(errorResponse(403, 'FORBIDDEN'));
    await expect(apiRequest('/users/me')).rejects.toMatchObject({ status: 403 });
    expect(fetchSpy).toHaveBeenCalledTimes(1);
  });

  it('validates internal return paths', () => {
    expect(safeReturnPath('/recipes?q=soup')).toBe('/recipes?q=soup');
    expect(safeReturnPath(null)).toBe('/dashboard');
    expect(safeReturnPath('https://evil.example')).toBe('/dashboard');
    expect(safeReturnPath('//evil.example')).toBe('/dashboard');
    expect(safeReturnPath('/\\evil')).toBe('/dashboard');
    expect(safeReturnPath('/ok\r\nLocation: x')).toBe('/dashboard');
  });
});

function AuthProbe() {
  const auth = useAuth();
  return (
    <div>
      <span data-testid="status">{auth.status}</span>
      <span data-testid="user">{auth.user?.email ?? 'none'}</span>
      <button onClick={() => void auth.login({ email: 'cook@example.com', password: 'correct horse battery' })}>
        Login
      </button>
      <button onClick={() => void auth.logout()}>Logout</button>
      <button onClick={() => void auth.changePassword('old password', 'new strong password')}>
        Change password
      </button>
    </div>
  );
}

describe('AuthProvider and guards', () => {
  beforeEach(() => {
    resetRefreshCoordinatorForTests();
    window.localStorage.clear();
    window.sessionStorage.clear();
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  it('keeps startup refresh failure silent and updates state on login/logout/password change', async () => {
    const fetchSpy = fetchMock();
    vi.stubGlobal('fetch', fetchSpy);
    fetchSpy.mockResolvedValueOnce(errorResponse(401, 'INVALID_REFRESH_TOKEN'));
    const user = userEvent.setup();

    render(
      <AuthProvider>
        <AuthProbe />
      </AuthProvider>,
    );

    await waitFor(() => expect(screen.getByTestId('status')).toHaveTextContent('guest'));
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();

    fetchSpy.mockResolvedValueOnce(jsonResponse(authBody('login-token')));
    await user.click(screen.getByRole('button', { name: 'Login' }));
    await waitFor(() => expect(screen.getByTestId('status')).toHaveTextContent('authenticated'));
    expect(screen.getByTestId('user')).toHaveTextContent('cook@example.com');
    expect(tokenStore.getAccessToken()).toBe('login-token');

    fetchSpy.mockResolvedValueOnce(new Response(null, { status: 204 }));
    await user.click(screen.getByRole('button', { name: 'Logout' }));
    await waitFor(() => expect(screen.getByTestId('status')).toHaveTextContent('guest'));
    expect(tokenStore.getAccessToken()).toBeNull();

    fetchSpy.mockResolvedValueOnce(jsonResponse(authBody('login-token-2')));
    await user.click(screen.getByRole('button', { name: 'Login' }));
    await waitFor(() => expect(screen.getByTestId('status')).toHaveTextContent('authenticated'));
    fetchSpy.mockResolvedValueOnce(new Response(null, { status: 204 }));
    await user.click(screen.getByRole('button', { name: 'Change password' }));
    await waitFor(() => expect(screen.getByTestId('status')).toHaveTextContent('guest'));
    expect(tokenStore.getAccessToken()).toBeNull();
  });

  it('redirects guests from protected routes with a safe return path', async () => {
    const fetchSpy = fetchMock();
    vi.stubGlobal('fetch', fetchSpy);
    fetchSpy.mockResolvedValueOnce(errorResponse(401, 'INVALID_REFRESH_TOKEN'));

    render(
      <AuthProvider>
        <MemoryRouter initialEntries={['/dashboard']}>
          <Routes>
            <Route element={<RequireAuth />}>
              <Route path="/dashboard" element={<div>Protected</div>} />
            </Route>
            <Route path="/login" element={<div>Login page</div>} />
          </Routes>
        </MemoryRouter>
      </AuthProvider>,
    );

    await waitFor(() => expect(screen.getByText('Login page')).toBeInTheDocument());
  });

  it('redirects authenticated guests-only routes to the dashboard', async () => {
    const fetchSpy = fetchMock();
    vi.stubGlobal('fetch', fetchSpy);
    fetchSpy.mockResolvedValueOnce(jsonResponse(authBody('valid')));

    render(
      <AuthProvider>
        <MemoryRouter initialEntries={['/login']}>
          <Routes>
            <Route element={<GuestOnly />}>
              <Route path="/login" element={<div>Login page</div>} />
            </Route>
            <Route path="/dashboard" element={<div>Dashboard</div>} />
          </Routes>
        </MemoryRouter>
      </AuthProvider>,
    );

    await waitFor(() => expect(screen.getByText('Dashboard')).toBeInTheDocument());
  });
});
