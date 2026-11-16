/** Estado global e efêmero da sessão autenticada. */
import { create } from 'zustand';
import type { AuthenticatedUser } from '../types/auth';

interface AuthState {
  token: string | null;
  user: AuthenticatedUser | null;
  initialized: boolean;
  setSession: (token: string, user: AuthenticatedUser) => void;
  updateUser: (changes: Partial<Pick<AuthenticatedUser, 'name' | 'avatarDataUrl' | 'company' | 'department'>>) => void;
  clearSession: () => void;
  markInitialized: () => void;
}

export const useAuthStore = create<AuthState>((set) => ({
  token: null,
  user: null,
  initialized: false,
  setSession: (token, user) => set({ token, user, initialized: true }),
  updateUser: (changes) => set((state) => ({ user: state.user ? { ...state.user, ...changes } : null })),
  clearSession: () => set({ token: null, user: null, initialized: true }),
  markInitialized: () => set({ initialized: true }),
}));
