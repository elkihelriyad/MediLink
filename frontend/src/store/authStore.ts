import { create } from 'zustand';
import type { SystemRole, UserProfileDto } from '../types/api';

interface AuthState {
  accessToken: string | null;
  refreshToken: string | null;
  user: UserProfileDto | null;
  setSession: (accessToken: string, refreshToken: string | undefined, user: UserProfileDto) => void;
  updateUser: (user: UserProfileDto) => void;
  clearSession: () => void;
}

const STORAGE_KEY = 'medilink_auth_v1';

function loadInitial(): Pick<AuthState, 'accessToken' | 'refreshToken' | 'user'> {
  try {
    const raw = sessionStorage.getItem(STORAGE_KEY) || localStorage.getItem(STORAGE_KEY);
    if (!raw) return { accessToken: null, refreshToken: null, user: null };
    const parsed = JSON.parse(raw);
    return {
      accessToken: parsed.accessToken ?? null,
      refreshToken: parsed.refreshToken ?? null,
      user: parsed.user ?? null,
    };
  } catch {
    return { accessToken: null, refreshToken: null, user: null };
  }
}

export const useAuthStore = create<AuthState>((set) => ({
  ...loadInitial(),
  setSession: (accessToken, refreshToken, user) => {
    const payload = { accessToken, refreshToken: refreshToken ?? null, user };
    sessionStorage.setItem(STORAGE_KEY, JSON.stringify(payload));
    localStorage.setItem(STORAGE_KEY, JSON.stringify(payload));
    set(payload);
  },
  updateUser: (user) =>
    set((state) => {
      const payload = {
        accessToken: state.accessToken,
        refreshToken: state.refreshToken,
        user,
      };
      sessionStorage.setItem(STORAGE_KEY, JSON.stringify(payload));
      localStorage.setItem(STORAGE_KEY, JSON.stringify(payload));
      return { user };
    }),
  clearSession: () => {
    sessionStorage.removeItem(STORAGE_KEY);
    localStorage.removeItem(STORAGE_KEY);
    set({ accessToken: null, refreshToken: null, user: null });
  },
}));

export function defaultRouteForRole(role?: SystemRole | null): string {
  switch (role) {
    case 'PATIENT':
      return '/patient';
    case 'DOCTOR':
      return '/medecin';
    case 'SECRETARY':
      return '/secretaire';
    case 'CLINIC_ADMIN':
      return '/admin-clinique';
    case 'SUPER_ADMIN':
      return '/super-admin';
    default:
      return '/connexion';
  }
}
