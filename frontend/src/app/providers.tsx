import type { PropsWithChildren } from 'react';
import { ErrorBoundary } from '../components/ui/ErrorBoundary';

export function AppProviders({ children }: PropsWithChildren) {
  return <ErrorBoundary>{children}</ErrorBoundary>;
}
