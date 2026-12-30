import type { ApiErrorBody, ApiErrorDetail } from '../types/api';

export class ApiError extends Error {
  readonly status: number;
  readonly code: string;
  readonly details: ApiErrorDetail[];
  readonly requestId?: string;

  constructor(
    status: number,
    code: string,
    message: string,
    details: ApiErrorDetail[] = [],
    requestId?: string,
  ) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.code = code;
    this.details = details;
    this.requestId = requestId;
  }
}

export function normalizeApiError(status: number, body: unknown): ApiError {
  const parsed = isErrorBody(body) ? body : null;
  const code = parsed?.code ?? defaultCodeForStatus(status);
  const message = parsed?.message ?? defaultMessageForStatus(status);
  const details = Array.isArray(parsed?.details) ? parsed.details : [];
  return new ApiError(status, code, message, details, parsed?.requestId);
}

export function networkError(): ApiError {
  return new ApiError(0, 'NETWORK_ERROR', 'Unable to reach the server. Please try again.');
}

export function isApiError(error: unknown): error is ApiError {
  return error instanceof ApiError;
}

function isErrorBody(value: unknown): value is ApiErrorBody {
  return typeof value === 'object' && value !== null;
}

function defaultCodeForStatus(status: number): string {
  if (status === 400) return 'VALIDATION_FAILED';
  if (status === 401) return 'AUTHENTICATION_REQUIRED';
  if (status === 403) return 'FORBIDDEN';
  if (status === 404) return 'RESOURCE_NOT_FOUND';
  if (status === 409) return 'CONFLICT';
  if (status === 429) return 'RATE_LIMITED';
  if (status === 503) return 'DEPENDENCY_UNAVAILABLE';
  if (status === 504) return 'GATEWAY_TIMEOUT';
  return status >= 500 ? 'INTERNAL_ERROR' : 'REQUEST_FAILED';
}

function defaultMessageForStatus(status: number): string {
  if (status === 400) return 'Request validation failed';
  if (status === 401) return 'Authentication required';
  if (status === 403) return 'Forbidden';
  if (status === 404) return 'Resource not found';
  if (status === 409) return 'Conflict';
  if (status === 429) return 'Too many requests';
  if (status === 503) return 'Service unavailable';
  if (status === 504) return 'Gateway timeout';
  return status >= 500 ? 'Unexpected server error' : 'Request failed';
}
