import { ApiError } from './apiError';
import { sendHttp, type HttpOptions } from './http';
import { clearAuthSession, refreshAccessToken } from './refreshCoordinator';

export interface ApiRequestOptions extends Omit<HttpOptions, 'auth'> {
  auth?: 'optional' | 'required';
  skipAuthRetry?: boolean;
}

export async function apiRequest<T>(
  path: string,
  options: ApiRequestOptions = {},
): Promise<T> {
  const { skipAuthRetry = false, auth = 'optional', ...httpOptions } = options;
  try {
    return await sendHttp<T>(path, { ...httpOptions, auth });
  } catch (error) {
    if (error instanceof ApiError && error.status === 401 && !skipAuthRetry) {
      await refreshAccessToken();
      try {
        return await sendHttp<T>(path, { ...httpOptions, auth });
      } catch (retryError) {
        if (retryError instanceof ApiError && retryError.status === 401) {
          clearAuthSession();
        }
        throw retryError;
      }
    }
    throw error;
  }
}
