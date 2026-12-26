import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import { describe, expect, it } from 'vitest';
import { routes } from './router';

function renderRoute(path: string) {
  const router = createMemoryRouter(routes, { initialEntries: [path] });
  render(<RouterProvider router={router} />);
  return router;
}

describe('application routes', () => {
  it.each([
    ['/', 'Home'],
    ['/recipes', 'Browse recipes'],
    ['/recipes/example-id', 'Recipe details'],
    ['/recipes/new', 'Add a recipe'],
    ['/dashboard', 'My kitchen'],
  ])('renders the main-layout placeholder for %s', (path, heading) => {
    renderRoute(path);

    expect(
      screen.getByRole('heading', { level: 1, name: heading }),
    ).toBeInTheDocument();
    expect(
      screen.getByRole('navigation', { name: 'Primary navigation' }),
    ).toBeInTheDocument();
    expect(screen.getByRole('contentinfo')).toBeInTheDocument();
  });

  it.each([
    ['/login', 'Login', 'Share. Discover. Cook.'],
    ['/register', 'Create account', 'Your recipes deserve a table.'],
  ])('renders the auth-layout placeholder for %s', (path, heading, tagline) => {
    renderRoute(path);

    expect(
      screen.getByRole('heading', { level: 1, name: heading }),
    ).toBeInTheDocument();
    expect(screen.getByText(tagline)).toBeInTheDocument();
    expect(
      screen.queryByRole('navigation', { name: 'Primary navigation' }),
    ).not.toBeInTheDocument();
    expect(screen.queryByRole('contentinfo')).not.toBeInTheDocument();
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
      screen.getByRole('heading', { level: 1, name: 'Home' }),
    ).toBeInTheDocument();
  });
});
