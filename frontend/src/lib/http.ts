import { config } from './config';
import { ApiError, networkError, normalizeApiError } from './apiError';
import { tokenStore } from './tokenStore';

export type AuthMode = 'none' | 'optional' | 'required';

export interface HttpOptions {
  method?: string;
  body?: unknown;
  headers?: Record<string, string>;
  auth?: AuthMode;
  credentials?: RequestCredentials;
  signal?: AbortSignal;
}

function buildUrl(path: string): string {
  const base = config.apiBaseUrl.replace(/\/$/, '');
  const normalizedPath = path.startsWith('/') ? path : `/${path}`;
  return `${base}${normalizedPath}`;
}

export async function sendHttp<T>(
  path: string,
  options: HttpOptions = {},
): Promise<T> {
  const {
    method = 'GET',
    body,
    headers = {},
    auth = 'optional',
    credentials = 'omit',
    signal,
  } = options;

  const requestHeaders: Record<string, string> = { ...headers };
  if (body !== undefined) {
    requestHeaders['Content-Type'] = 'application/json';
  }
  if (auth !== 'none') {
    const token = tokenStore.getAccessToken();
    if (token) {
      requestHeaders.Authorization = `Bearer ${token}`;
    }
  }

  let response: Response;
  try {
    response = await fetch(buildUrl(path), {
      method,
      headers: requestHeaders,
      body: body === undefined ? undefined : JSON.stringify(body),
      credentials,
      signal,
    });
  } catch {
    throw networkError();
  }

  if (response.status === 204) {
    return undefined as T;
  }

  const contentType = response.headers.get('content-type') ?? '';
  let payload: unknown;
  if (contentType.includes('application/json')) {
    try {
      payload = await response.json();
    } catch {
      payload = undefined;
    }
  } else {
    const text = await response.text().catch(() => '');
    payload = text.length > 0 ? text : undefined;
  }

  if (!response.ok) {
    throw normalizeApiError(response.status, payload);
  }
  return payload as T;
}

export function statusIs(error: unknown, status: number): error is ApiError {
  return error instanceof ApiError && error.status === status;
}
