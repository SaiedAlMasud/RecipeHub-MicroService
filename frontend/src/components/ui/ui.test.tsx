import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { Button } from './Button';
import { EmptyState } from './EmptyState';
import { ErrorBoundary } from './ErrorBoundary';
import { ErrorState } from './ErrorState';
import { LoadingState } from './LoadingState';

describe('Button', () => {
  it('renders children and applies the requested variant', () => {
    render(
      <Button variant="accent" size="lg">
        Publish recipe
      </Button>,
    );

    const button = screen.getByRole('button', { name: 'Publish recipe' });
    expect(button).toHaveAttribute('type', 'button');
    expect(button).toHaveClass('bg-accent');
    expect(button).toHaveClass('min-h-14');
  });

  it('keeps at least a 44px target for small buttons', () => {
    render(
      <Button variant="outline" size="sm">
        Cancel
      </Button>,
    );

    expect(screen.getByRole('button', { name: 'Cancel' })).toHaveClass(
      'min-h-11',
    );
  });

  it('supports disabled buttons and prevents clicks', async () => {
    const user = userEvent.setup();
    const onClick = vi.fn();
    render(
      <Button disabled onClick={onClick}>
        Save
      </Button>,
    );

    const button = screen.getByRole('button', { name: 'Save' });
    expect(button).toBeDisabled();
    await user.click(button);
    expect(onClick).not.toHaveBeenCalled();
  });

  it('shows a busy state and prevents clicks while loading', async () => {
    const user = userEvent.setup();
    const onClick = vi.fn();
    render(
      <Button loading loadingLabel="Saving…" onClick={onClick}>
        Save
      </Button>,
    );

    const button = screen.getByRole('button', { name: 'Saving…' });
    expect(button).toBeDisabled();
    expect(button).toHaveAttribute('aria-busy', 'true');
    await user.click(button);
    expect(onClick).not.toHaveBeenCalled();
  });
});

describe('LoadingState', () => {
  it('exposes an accessible status label by default', () => {
    render(<LoadingState />);

    const status = screen.getByRole('status');
    expect(status).toHaveAttribute('aria-busy', 'true');
    expect(status).toHaveTextContent('Loading…');
  });

  it('renders the requested number of skeleton cards', () => {
    const { container } = render(<LoadingState variant="cards" count={4} />);

    expect(
      container.querySelectorAll('.aspect-\\[4\\/3\\]'),
    ).toHaveLength(4);
  });

  it('uses the provided label for inline loading', () => {
    render(<LoadingState variant="inline" label="Loading recipes" />);

    expect(screen.getByRole('status')).toHaveTextContent('Loading recipes');
  });
});

describe('ErrorState', () => {
  it('renders the error message and retry action', async () => {
    const user = userEvent.setup();
    const onRetry = vi.fn();
    render(
      <ErrorState
        title="Could not load recipes"
        message="Check your connection and try again."
        onRetry={onRetry}
      />,
    );

    expect(screen.getByRole('alert')).toBeInTheDocument();
    expect(
      screen.getByRole('heading', { name: 'Could not load recipes' }),
    ).toBeInTheDocument();
    expect(
      screen.getByText('Check your connection and try again.'),
    ).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Try again' }));
    expect(onRetry).toHaveBeenCalledTimes(1);
  });

  it('omits the retry button when no retry handler is provided', () => {
    render(<ErrorState />);

    expect(
      screen.getByRole('heading', { name: 'Something went wrong' }),
    ).toBeInTheDocument();
    expect(
      screen.queryByRole('button', { name: 'Try again' }),
    ).not.toBeInTheDocument();
  });
});

describe('EmptyState', () => {
  it('renders a title, description, and action', async () => {
    const user = userEvent.setup();
    const onClick = vi.fn();
    render(
      <EmptyState
        title="No recipes yet"
        description="Create your first recipe to see it here."
        action={<Button onClick={onClick}>Create recipe</Button>}
      />,
    );

    expect(
      screen.getByRole('heading', { name: 'No recipes yet' }),
    ).toBeInTheDocument();
    expect(
      screen.getByText('Create your first recipe to see it here.'),
    ).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Create recipe' }));
    expect(onClick).toHaveBeenCalledTimes(1);
  });
});

function Bomb({ explode }: { explode: boolean }) {
  if (explode) {
    throw new Error('Render failed');
  }
  return <p>Recovered content</p>;
}

describe('ErrorBoundary', () => {
  let consoleError: ReturnType<typeof vi.spyOn>;

  beforeEach(() => {
    consoleError = vi.spyOn(console, 'error').mockImplementation(() => {});
  });

  afterEach(() => {
    consoleError.mockRestore();
  });

  it('renders children when there is no error', () => {
    render(
      <ErrorBoundary>
        <p>All good</p>
      </ErrorBoundary>,
    );

    expect(screen.getByText('All good')).toBeInTheDocument();
  });

  it('catches render errors, reports them, and can reset', async () => {
    const user = userEvent.setup();
    const onError = vi.fn();
    const { rerender } = render(
      <ErrorBoundary onError={onError}>
        <Bomb explode />
      </ErrorBoundary>,
    );

    expect(screen.getByRole('alert')).toBeInTheDocument();
    expect(
      screen.getByRole('heading', { name: 'Something went wrong' }),
    ).toBeInTheDocument();
    expect(onError).toHaveBeenCalledTimes(1);

    rerender(
      <ErrorBoundary onError={onError}>
        <Bomb explode={false} />
      </ErrorBoundary>,
    );
    await user.click(screen.getByRole('button', { name: 'Try again' }));

    expect(screen.getByText('Recovered content')).toBeInTheDocument();
  });

  it('supports a custom fallback render function with reset', async () => {
    const user = userEvent.setup();
    const { rerender } = render(
      <ErrorBoundary
        fallback={({ error, reset }) => (
          <div>
            <p>{error.message}</p>
            <button type="button" onClick={reset}>
              Reset
            </button>
          </div>
        )}
      >
        <Bomb explode />
      </ErrorBoundary>,
    );

    expect(screen.getByText('Render failed')).toBeInTheDocument();

    rerender(
      <ErrorBoundary
        fallback={({ error, reset }) => (
          <div>
            <p>{error.message}</p>
            <button type="button" onClick={reset}>
              Reset
            </button>
          </div>
        )}
      >
        <Bomb explode={false} />
      </ErrorBoundary>,
    );
    await user.click(screen.getByRole('button', { name: 'Reset' }));

    expect(screen.getByText('Recovered content')).toBeInTheDocument();
  });
});
