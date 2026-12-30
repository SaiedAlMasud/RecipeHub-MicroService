import type { AuthResponse } from '../types/api';
import { ApiError } from './apiError';
import { sendHttp } from './http';
import { tokenStore } from './tokenStore';

type AuthCallbacks = {
  onRefreshed?: (response: AuthResponse) => void;
  onCleared?: () => void;
};

let callbacks: AuthCallbacks = {};
let inFlight: Promise<AuthResponse> | null = null;

export function configureAuthCallbacks(next: AuthCallbacks): () => void {
  callbacks = next;
  return () => {
    if (callbacks.onRefreshed === next.onRefreshed && callbacks.onCleared === next.onCleared) {
      callbacks = {};
    }
  };
}

function refreshRequest(): Promise<AuthResponse> {
  return sendHttp<AuthResponse>('/auth/refresh', {
    method: 'POST',
    auth: 'none',
    credentials: 'include',
    headers: { 'X-CSRF-Header': '1' },
  });
}

async function performRefresh(): Promise<AuthResponse> {
  let response: AuthResponse;
  try {
    response = await refreshRequest();
  } catch (error) {
    if (error instanceof ApiError && error.status === 409 && error.code === 'REFRESH_CONFLICT') {
      response = await refreshRequest();
    } else {
      if (error instanceof ApiError && error.status === 401) {
        clearAuthSession();
      }
      throw error;
    }
  }
  tokenStore.setAccessToken(response.accessToken);
  callbacks.onRefreshed?.(response);
  return response;
}

export function refreshAccessToken(): Promise<AuthResponse> {
  if (!inFlight) {
    inFlight = performRefresh().finally(() => {
      inFlight = null;
    });
  }
  return inFlight;
}

export function clearAuthSession(): void {
  tokenStore.clear();
  callbacks.onCleared?.();
}

export function resetRefreshCoordinatorForTests(): void {
  callbacks = {};
  inFlight = null;
  tokenStore.clear();
}
