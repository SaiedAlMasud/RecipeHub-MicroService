import {
  createContext,
  useContext,
  useEffect,
  useState,
  type PropsWithChildren,
} from 'react';
import type { LoginInput, RegisterInput, UserProfile } from '../../types/api';
import { authApi } from './api/authApi';
import { tokenStore } from '../../lib/tokenStore';
import {
  clearAuthSession,
  configureAuthCallbacks,
  refreshAccessToken,
} from '../../lib/refreshCoordinator';

export type AuthStatus = 'loading' | 'authenticated' | 'guest';

export interface AuthContextValue {
  status: AuthStatus;
  user: UserProfile | null;
  login(input: LoginInput): Promise<void>;
  register(input: RegisterInput): Promise<void>;
  logout(): Promise<void>;
  logoutAll(): Promise<void>;
  refresh(): Promise<boolean>;
  changePassword(currentPassword: string, newPassword: string): Promise<void>;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: PropsWithChildren) {
  const [status, setStatus] = useState<AuthStatus>('loading');
  const [user, setUser] = useState<UserProfile | null>(null);

  useEffect(() => {
    let active = true;
    const unsubscribe = configureAuthCallbacks({
      onRefreshed: (response) => {
        if (active) {
          setUser(response.user);
          setStatus('authenticated');
        }
      },
      onCleared: () => {
        if (active) {
          setUser(null);
          setStatus('guest');
        }
      },
    });

    refreshAccessToken()
      .then((response) => {
        if (active) {
          setUser(response.user);
          setStatus('authenticated');
        }
      })
      .catch(() => {
        if (active) {
          setUser(null);
          setStatus('guest');
        }
      });

    return () => {
      active = false;
      unsubscribe();
    };
  }, []);

  const applySession = (accessToken: string, profile: UserProfile) => {
    tokenStore.setAccessToken(accessToken);
    setUser(profile);
    setStatus('authenticated');
  };

  const value: AuthContextValue = {
    status,
    user,
    async login(input) {
      const response = await authApi.login(input);
      applySession(response.accessToken, response.user);
    },
    async register(input) {
      const response = await authApi.register(input);
      applySession(response.accessToken, response.user);
    },
    async logout() {
      try {
        await authApi.logout();
      } catch {
        // Logout always clears local state, even if the server is unreachable.
      } finally {
        clearAuthSession();
        setUser(null);
        setStatus('guest');
      }
    },
    async logoutAll() {
      try {
        await authApi.logoutAll();
      } finally {
        clearAuthSession();
        setUser(null);
        setStatus('guest');
      }
    },
    async refresh() {
      try {
        const response = await refreshAccessToken();
        setUser(response.user);
        setStatus('authenticated');
        return true;
      } catch {
        return false;
      }
    },
    async changePassword(currentPassword, newPassword) {
      await authApi.changePassword(currentPassword, newPassword);
      clearAuthSession();
      setUser(null);
      setStatus('guest');
    },
  };

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextValue {
  const value = useContext(AuthContext);
  if (!value) {
    throw new Error('useAuth must be used within an AuthProvider');
  }
  return value;
}
