import type {
  AuthResponse,
  ChangePasswordInput,
  LoginInput,
  RegisterInput,
  UpdateProfileInput,
  UserProfile,
} from '../../../types/api';
import { apiRequest } from '../../../lib/apiClient';
import { sendHttp } from '../../../lib/http';
import { refreshAccessToken } from '../../../lib/refreshCoordinator';

const AUTH_ONLY = { auth: 'none' as const };

export const authApi = {
  register(input: RegisterInput): Promise<AuthResponse> {
    return sendHttp<AuthResponse>('/auth/register', {
      ...AUTH_ONLY,
      method: 'POST',
      body: input,
      credentials: 'include',
    });
  },
  login(input: LoginInput): Promise<AuthResponse> {
    return sendHttp<AuthResponse>('/auth/login', {
      ...AUTH_ONLY,
      method: 'POST',
      body: input,
      credentials: 'include',
    });
  },
  refresh(): Promise<AuthResponse> {
    return refreshAccessToken();
  },
  logout(): Promise<void> {
    return sendHttp<void>('/auth/logout', {
      ...AUTH_ONLY,
      method: 'POST',
      credentials: 'include',
      headers: { 'X-CSRF-Header': '1' },
    });
  },
  logoutAll(): Promise<void> {
    return sendHttp<void>('/auth/logout-all', {
      method: 'POST',
      auth: 'required',
      credentials: 'omit',
    });
  },
  getMe(): Promise<UserProfile> {
    return apiRequest<UserProfile>('/users/me');
  },
  updateMe(input: UpdateProfileInput): Promise<UserProfile> {
    return apiRequest<UserProfile>('/users/me', { method: 'PATCH', body: input });
  },
  changePassword(currentPassword: string, newPassword: string): Promise<void> {
    const input: ChangePasswordInput = { currentPassword, newPassword };
    return apiRequest<void>('/users/me/password', { method: 'PUT', body: input });
  },
};
