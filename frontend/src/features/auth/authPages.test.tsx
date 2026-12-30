import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { resetRefreshCoordinatorForTests } from '../../lib/refreshCoordinator';
import { AuthProvider } from './AuthContext';
import { LoginPage } from './pages/LoginPage';
import { RegisterPage } from './pages/RegisterPage';

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(body === undefined ? null : JSON.stringify(body), {
    status,
    headers: { 'content-type': 'application/json' },
  });
}

function errorResponse(status: number, code: string, details: unknown[] = []): Response {
  return jsonResponse({ status, code, message: 'error', details }, status);
}

const profile = {
  id: '11111111-1111-1111-1111-111111111111',
  email: 'cook@example.com',
  displayName: 'Test Cook',
  avatarUrl: null,
  roles: ['ROLE_USER'],
  createdAt: '2026-12-26T10:00:00Z',
};

function authResponse() {
  return {
    accessToken: 'access-token',
    tokenType: 'Bearer',
    expiresIn: 900,
    user: profile,
  };
}

type Handler = (url: string, init: RequestInit) => Response | Promise<Response>;

function installFetch(handler?: Handler) {
  const spy = vi.fn<typeof fetch>(async (input, init = {}) => {
    const url = String(input);
    if (url.endsWith('/auth/refresh')) {
      return errorResponse(401, 'INVALID_REFRESH_TOKEN');
    }
    if (!handler) {
      throw new Error(`Unexpected request: ${url}`);
    }
    return handler(url, init);
  });
  vi.stubGlobal('fetch', spy);
  return spy;
}

function renderLogin(path = '/login') {
  return render(
    <AuthProvider>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route path="/login" element={<LoginPage />} />
          <Route path="/register" element={<span>Register destination</span>} />
          <Route path="/dashboard" element={<span>Dashboard destination</span>} />
          <Route path="/recipes" element={<span>Recipes destination</span>} />
        </Routes>
      </MemoryRouter>
    </AuthProvider>,
  );
}

function renderRegister() {
  return render(
    <AuthProvider>
      <MemoryRouter initialEntries={['/register']}>
        <Routes>
          <Route path="/register" element={<RegisterPage />} />
          <Route path="/login" element={<span>Login destination</span>} />
          <Route path="/dashboard" element={<span>Dashboard destination</span>} />
        </Routes>
      </MemoryRouter>
    </AuthProvider>,
  );
}

async function waitForGuest() {
  await waitFor(() => expect(screen.getByRole('button', { name: /login|create account/i })).toBeEnabled());
}

describe('LoginPage', () => {
  beforeEach(() => {
    resetRefreshCoordinatorForTests();
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  it('validates input, focuses the first invalid field, and exposes accessible errors', async () => {
    const fetchSpy = installFetch();
    const user = userEvent.setup();
    renderLogin();
    await waitForGuest();

    await user.click(screen.getByRole('button', { name: 'Login' }));

    const email = screen.getByLabelText('Email');
    expect(email).toHaveAccessibleDescription('Email is required.');
    expect(email).toHaveAttribute('aria-invalid', 'true');
    expect(email).toHaveFocus();
    expect(screen.getByLabelText('Password')).toHaveAccessibleDescription('Password is required.');

    await user.type(email, 'not-an-email');
    await user.type(screen.getByLabelText('Password'), 'secret');
    await user.click(screen.getByRole('button', { name: 'Login' }));
    expect(screen.getByLabelText('Email')).toHaveAccessibleDescription('Enter a valid email address.');
    expect(fetchSpy.mock.calls.filter(([url]) => String(url).endsWith('/auth/login'))).toHaveLength(0);
  });

  it('submits credentials, navigates to a validated internal return path, and never logs the password', async () => {
    const consoleSpy = vi.spyOn(console, 'log').mockImplementation(() => undefined);
    const warnSpy = vi.spyOn(console, 'warn').mockImplementation(() => undefined);
    const errorSpy = vi.spyOn(console, 'error').mockImplementation(() => undefined);
    const fetchSpy = installFetch((url, init) => {
      if (url.endsWith('/auth/login') && init.method === 'POST') {
        return jsonResponse(authResponse());
      }
      throw new Error(`Unexpected request: ${url}`);
    });
    const user = userEvent.setup();
    renderLogin('/login?redirect=%2Frecipes%3Fq%3Dsoup');
    await waitForGuest();

    await user.type(screen.getByLabelText('Email'), ' cook@example.com ');
    await user.type(screen.getByLabelText('Password'), 'correct horse battery');
    await user.click(screen.getByRole('button', { name: 'Login' }));

    expect(await screen.findByText('Recipes destination')).toBeInTheDocument();
    const loginCall = fetchSpy.mock.calls.find(([url]) => String(url).endsWith('/auth/login'))!;
    const init = loginCall[1] as RequestInit;
    expect(init.credentials).toBe('include');
    expect(JSON.parse(String(init.body))).toEqual({
      email: 'cook@example.com',
      password: 'correct horse battery',
    });

    const logged = [consoleSpy, warnSpy, errorSpy].flatMap((spy) =>
      spy.mock.calls.map((args) => args.map(String).join(' ')),
    );
    expect(logged.join('\n')).not.toContain('correct horse battery');
  });

  it('rejects an external return path and falls back to the dashboard', async () => {
    installFetch((url) => {
      if (url.endsWith('/auth/login')) return jsonResponse(authResponse());
      throw new Error(`Unexpected request: ${url}`);
    });
    const user = userEvent.setup();
    renderLogin('/login?redirect=%2F%2Fevil.example');
    await waitForGuest();

    await user.type(screen.getByLabelText('Email'), 'cook@example.com');
    await user.type(screen.getByLabelText('Password'), 'correct horse battery');
    await user.click(screen.getByRole('button', { name: 'Login' }));

    expect(await screen.findByText('Dashboard destination')).toBeInTheDocument();
  });

  it.each([
    ['400 field error', errorResponse(400, 'VALIDATION_FAILED', [{ field: 'email', message: 'must be valid' }]), 'must be valid'],
    ['401 generic credentials', errorResponse(401, 'INVALID_CREDENTIALS'), 'Invalid email or password.'],
    ['429 throttled', errorResponse(429, 'RATE_LIMITED'), 'Too many attempts. Please wait a moment and try again.'],
    ['500 fallback', jsonResponse({ status: 500, code: 'INTERNAL_ERROR' }, 500), 'Something went wrong. Please try again.'],
  ])('maps %s errors', async (_label, response, expected) => {
    installFetch((url) => {
      if (url.endsWith('/auth/login')) return response;
      throw new Error(`Unexpected request: ${url}`);
    });
    const user = userEvent.setup();
    renderLogin();
    await waitForGuest();

    await user.type(screen.getByLabelText('Email'), 'cook@example.com');
    await user.type(screen.getByLabelText('Password'), 'wrong password');
    await user.click(screen.getByRole('button', { name: 'Login' }));

    expect(await screen.findByText(expected)).toBeInTheDocument();
  });

  it('maps network failures to a form alert', async () => {
    installFetch(() => Promise.reject(new TypeError('offline')));
    const user = userEvent.setup();
    renderLogin();
    await waitForGuest();

    await user.type(screen.getByLabelText('Email'), 'cook@example.com');
    await user.type(screen.getByLabelText('Password'), 'wrong password');
    await user.click(screen.getByRole('button', { name: 'Login' }));

    expect(
      await screen.findByRole('alert'),
    ).toHaveTextContent('Unable to reach the server. Please try again.');
  });

  it('prevents duplicate submits and shows a loading state', async () => {
    let resolveLogin: (response: Response) => void = () => undefined;
    const fetchSpy = installFetch((url) => {
      if (url.endsWith('/auth/login')) {
        return new Promise<Response>((resolve) => {
          resolveLogin = resolve;
        });
      }
      throw new Error(`Unexpected request: ${url}`);
    });
    const user = userEvent.setup();
    renderLogin();
    await waitForGuest();

    await user.type(screen.getByLabelText('Email'), 'cook@example.com');
    await user.type(screen.getByLabelText('Password'), 'correct horse battery');
    const button = screen.getByRole('button', { name: 'Login' });
    await user.click(button);
    await user.click(button);

    const loginCalls = fetchSpy.mock.calls.filter(([url]) => String(url).endsWith('/auth/login'));
    expect(loginCalls).toHaveLength(1);
    expect(screen.getByRole('button', { name: /logging in/i })).toBeDisabled();

    resolveLogin(jsonResponse(authResponse()));
    expect(await screen.findByText('Dashboard destination')).toBeInTheDocument();
  });
});

describe('RegisterPage', () => {
  beforeEach(() => {
    resetRefreshCoordinatorForTests();
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  it('validates password confirmation, password bytes, avatar URL, and focuses the first invalid field', async () => {
    const fetchSpy = installFetch();
    const user = userEvent.setup();
    renderRegister();
    await waitForGuest();

    const password = screen.getByLabelText('Password');
    const confirm = screen.getByLabelText('Confirm password');

    await user.type(screen.getByLabelText('Name'), 'A');
    await user.type(screen.getByLabelText('Email'), 'bad');
    await user.type(screen.getByLabelText('Profile image URL'), 'ftp://example.com/a.png');
    await user.type(password, 'short');
    await user.type(confirm, 'different');
    await user.click(screen.getByRole('button', { name: 'Create account' }));

    expect(screen.getByLabelText('Name')).toHaveAccessibleDescription('Name must be between 2 and 100 characters.');
    expect(screen.getByLabelText('Name')).toHaveFocus();
    expect(screen.getByLabelText('Email')).toHaveAccessibleDescription('Enter a valid email address.');
    expect(screen.getByLabelText('Profile image URL')).toHaveAccessibleDescription('Enter an http or https URL.');
    expect(password).toHaveAccessibleDescription('At least 8 characters. Password must be at least 8 characters.');
    expect(confirm).toHaveAccessibleDescription('Passwords do not match.');
    expect(fetchSpy.mock.calls.filter(([url]) => String(url).endsWith('/auth/register'))).toHaveLength(0);

    const longPassword = 'a'.repeat(73);
    await user.clear(password);
    await user.type(password, longPassword);
    await user.clear(confirm);
    await user.type(confirm, longPassword);
    await user.click(screen.getByRole('button', { name: 'Create account' }));
    expect(password).toHaveAccessibleDescription('At least 8 characters. Password must be at most 72 bytes.');
  });

  it('submits registration with optional avatar URL and navigates to the dashboard', async () => {
    const fetchSpy = installFetch((url, init) => {
      if (url.endsWith('/auth/register') && init.method === 'POST') {
        return jsonResponse(authResponse(), 201);
      }
      throw new Error(`Unexpected request: ${url}`);
    });
    const user = userEvent.setup();
    renderRegister();
    await waitForGuest();

    await user.type(screen.getByLabelText('Name'), ' Test Cook ');
    await user.type(screen.getByLabelText('Email'), 'cook@example.com');
    await user.type(screen.getByLabelText('Profile image URL'), 'https://example.com/a.png');
    await user.type(screen.getByLabelText('Password'), 'correct horse battery');
    await user.type(screen.getByLabelText('Confirm password'), 'correct horse battery');
    await user.click(screen.getByRole('button', { name: 'Create account' }));

    expect(await screen.findByText('Dashboard destination')).toBeInTheDocument();
    const call = fetchSpy.mock.calls.find(([url]) => String(url).endsWith('/auth/register'))!;
    const init = call[1] as RequestInit;
    expect(init.credentials).toBe('include');
    expect(JSON.parse(String(init.body))).toEqual({
      displayName: 'Test Cook',
      email: 'cook@example.com',
      avatarUrl: 'https://example.com/a.png',
      password: 'correct horse battery',
    });
  });

  it('omits empty optional avatar URL', async () => {
    const fetchSpy = installFetch((url) => {
      if (url.endsWith('/auth/register')) return jsonResponse(authResponse(), 201);
      throw new Error(`Unexpected request: ${url}`);
    });
    const user = userEvent.setup();
    renderRegister();
    await waitForGuest();

    await user.type(screen.getByLabelText('Name'), 'Test Cook');
    await user.type(screen.getByLabelText('Email'), 'cook@example.com');
    await user.type(screen.getByLabelText('Password'), 'correct horse battery');
    await user.type(screen.getByLabelText('Confirm password'), 'correct horse battery');
    await user.click(screen.getByRole('button', { name: 'Create account' }));

    await screen.findByText('Dashboard destination');
    const call = fetchSpy.mock.calls.find(([url]) => String(url).endsWith('/auth/register'))!;
    expect(JSON.parse(String(call[1]?.body))).not.toHaveProperty('avatarUrl');
  });

  it.each([
    ['409 duplicate email', errorResponse(409, 'EMAIL_ALREADY_EXISTS'), 'An account with this email already exists.'],
    ['400 field error', errorResponse(400, 'VALIDATION_FAILED', [{ field: 'password', message: 'must be strong' }]), 'must be strong'],
    ['429 throttled', errorResponse(429, 'RATE_LIMITED'), 'Too many attempts. Please wait a moment and try again.'],
  ])('maps %s errors', async (_label, response, expected) => {
    installFetch((url) => {
      if (url.endsWith('/auth/register')) return response;
      throw new Error(`Unexpected request: ${url}`);
    });
    const user = userEvent.setup();
    renderRegister();
    await waitForGuest();

    await user.type(screen.getByLabelText('Name'), 'Test Cook');
    await user.type(screen.getByLabelText('Email'), 'cook@example.com');
    await user.type(screen.getByLabelText('Password'), 'correct horse battery');
    await user.type(screen.getByLabelText('Confirm password'), 'correct horse battery');
    await user.click(screen.getByRole('button', { name: 'Create account' }));

    expect(await screen.findByText(expected)).toBeInTheDocument();
  });

  it('prevents duplicate registration submits', async () => {
    let resolveRegister: (response: Response) => void = () => undefined;
    const fetchSpy = installFetch((url) => {
      if (url.endsWith('/auth/register')) {
        return new Promise<Response>((resolve) => {
          resolveRegister = resolve;
        });
      }
      throw new Error(`Unexpected request: ${url}`);
    });
    const user = userEvent.setup();
    renderRegister();
    await waitForGuest();

    await user.type(screen.getByLabelText('Name'), 'Test Cook');
    await user.type(screen.getByLabelText('Email'), 'cook@example.com');
    await user.type(screen.getByLabelText('Password'), 'correct horse battery');
    await user.type(screen.getByLabelText('Confirm password'), 'correct horse battery');
    const button = screen.getByRole('button', { name: 'Create account' });
    await user.click(button);
    await user.click(button);

    expect(fetchSpy.mock.calls.filter(([url]) => String(url).endsWith('/auth/register'))).toHaveLength(1);
    expect(screen.getByRole('button', { name: /creating account/i })).toBeDisabled();

    resolveRegister(jsonResponse(authResponse(), 201));
    expect(await screen.findByText('Dashboard destination')).toBeInTheDocument();
  });
});
