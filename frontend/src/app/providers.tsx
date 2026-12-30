import type { PropsWithChildren } from 'react';
import { ErrorBoundary } from '../components/ui/ErrorBoundary';
import { AuthProvider } from '../features/auth/AuthContext';

export function AppProviders({ children }: PropsWithChildren) {
  return (
    <ErrorBoundary>
      <AuthProvider>{children}</AuthProvider>
    </ErrorBoundary>
  );
}
