import { ApiError } from './apiError';

export function genericErrorMessage(
  error: unknown,
  fallback = 'Something went wrong. Please try again.',
): string {
  if (!(error instanceof ApiError)) return fallback;
  if (error.status === 0) return 'Unable to reach the server. Please try again.';
  if (error.status === 401) return 'Your session has expired. Please log in again.';
  if (error.status === 403) return 'You do not have permission to do that.';
  if (error.status === 404) return 'The requested item could not be found.';
  if (error.status === 503) return 'This service is temporarily unavailable. Please try again.';
  return fallback;
}
