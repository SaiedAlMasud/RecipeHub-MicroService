import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { describe, expect, it } from 'vitest';
import { SiteFooter } from './SiteFooter';
import { SiteHeader } from './SiteHeader';

describe('layout shell components', () => {
  it('renders the guest header navigation and actions', () => {
    render(
      <MemoryRouter>
        <SiteHeader user={false} active="home" />
      </MemoryRouter>,
    );

    expect(
      screen.getByRole('navigation', { name: 'Primary navigation' }),
    ).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Home' })).toHaveAttribute(
      'aria-current',
      'page',
    );
    expect(screen.getByRole('link', { name: 'Recipes' })).toBeInTheDocument();
    expect(
      screen.queryByRole('link', { name: 'My kitchen' }),
    ).not.toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Log in' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Register' })).toBeInTheDocument();
  });

  it('renders the authenticated header navigation and actions', () => {
    render(
      <MemoryRouter>
        <SiteHeader user active="kitchen" />
      </MemoryRouter>,
    );

    expect(
      screen.getByRole('link', { name: 'My kitchen' }),
    ).toHaveAttribute('aria-current', 'page');
    expect(
      screen.getByRole('link', { name: 'New recipe' }),
    ).toBeInTheDocument();
    expect(
      screen.getByRole('link', { name: 'Your account' }),
    ).toBeInTheDocument();
    expect(
      screen.queryByRole('link', { name: 'Log in' }),
    ).not.toBeInTheDocument();
  });

  it('renders the footer without fake contact details', () => {
    render(
      <MemoryRouter>
        <SiteFooter />
      </MemoryRouter>,
    );

    expect(screen.getByRole('contentinfo')).toBeInTheDocument();
    expect(screen.getByText('Explore')).toBeInTheDocument();
    expect(screen.getByText('Contact details coming soon.')).toBeInTheDocument();
    expect(screen.getByText('Social links coming soon.')).toBeInTheDocument();
    expect(screen.queryByText(/@recipehub\.com/)).not.toBeInTheDocument();
  });
});
