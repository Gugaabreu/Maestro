import { useAuthStore } from '../store/authStore';
import { userFromAccessToken } from './token';

const apiBaseUrl = import.meta.env.VITE_API_URL ?? '';
const refreshTokenKey = 'maestro.refreshToken';
let refreshInFlight: Promise<string> | null = null;
let sessionRevision = 0;

export interface TokenResponse {
  accessToken: string;
  refreshToken: string;
  tokenType: string;
  accessTokenExpiresAt: string;
  refreshTokenExpiresAt: string;
}

function storedRefreshToken() {
  return sessionStorage.getItem(refreshTokenKey);
}

export function establishSession(payload: TokenResponse) {
  if (!payload.accessToken?.trim() || !payload.refreshToken?.trim()) {
    throw new Error('Não foi possível entrar. Tente novamente.');
  }
  const accessToken = payload.accessToken.trim();
  const user = userFromAccessToken(accessToken);
  sessionStorage.setItem(refreshTokenKey, payload.refreshToken.trim());
  useAuthStore.getState().setSession(accessToken, user);
  return user;
}

export function clearLocalSession() {
  sessionRevision += 1;
  sessionStorage.removeItem(refreshTokenKey);
  useAuthStore.getState().clearSession();
}

async function requestRefresh() {
  const refreshToken = storedRefreshToken();
  if (!refreshToken) throw new Error('Não existe uma sessão renovável.');
  const revisionAtRequest = sessionRevision;

  const response = await fetch(`${apiBaseUrl}/api/refresh`, {
    method: 'POST',
    headers: { Accept: 'application/json', 'Content-Type': 'application/json' },
    body: JSON.stringify({ refreshToken }),
  });
  if (!response.ok) throw new Error('Não foi possível renovar a sessão.');
  const payload = await response.json() as TokenResponse;
  if (revisionAtRequest !== sessionRevision) {
    throw new Error('A sessão foi encerrada durante a renovação.');
  }
  establishSession(payload);
  return payload.accessToken.trim();
}

/** Deduplica refreshes simultâneos porque o backend rotaciona o token a cada uso. */
export function refreshSession(): Promise<string> {
  if (!refreshInFlight) {
    refreshInFlight = requestRefresh()
      .catch((error) => {
        clearLocalSession();
        throw error;
      })
      .finally(() => { refreshInFlight = null; });
  }
  return refreshInFlight;
}

export async function restoreSession() {
  if (!storedRefreshToken()) {
    useAuthStore.getState().markInitialized();
    return;
  }
  try {
    await refreshSession();
  } catch {
    // refreshSession já remove a sessão inválida.
  }
}

export async function endSession() {
  const refreshToken = storedRefreshToken();
  clearLocalSession();
  try {
    if (refreshToken) {
      await fetch(`${apiBaseUrl}/api/logout`, {
        method: 'POST',
        headers: { Accept: 'application/json', 'Content-Type': 'application/json' },
        body: JSON.stringify({ refreshToken }),
      });
    }
  } catch {
    // A saída local não pode ficar bloqueada por indisponibilidade da API.
  }
}
