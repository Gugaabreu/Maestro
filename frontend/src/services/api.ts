/**
 * Cliente HTTP compartilhado pela aplicação.
 *
 * Os serviços específicos, como `auth.ts`, chamam `apiRequest` em vez de
 * repetir `fetch`, headers e tratamento de erros em cada arquivo.
 */
import { useAuthStore } from '../store/authStore';
import { refreshSession } from './session';

const apiBaseUrl = import.meta.env.VITE_API_URL ?? '';
const traceIdHeader = 'X-Trace-Id';

function createTraceId() {
  return globalThis.crypto?.randomUUID?.() ?? `${Date.now()}-${Math.random().toString(16).slice(2)}`;
}

export class ApiError extends Error {
  constructor(
    message: string,
    public readonly status: number,
    public readonly details?: unknown,
  ) {
    super(message);
    this.name = 'ApiError';
  }
}

function getErrorMessage(status: number, payload: unknown) {
  if (payload && typeof payload === 'object') {
    if ('detail' in payload && typeof payload.detail === 'string') {
      return payload.detail;
    }

    if ('message' in payload && typeof payload.message === 'string') {
      return payload.message;
    }
  }

  switch (status) {
    case 400:
      return 'Os dados informados são inválidos.';
    case 401:
      return 'Sua sessão expirou ou as credenciais são inválidas.';
    case 403:
      return 'Você não tem permissão para realizar esta ação.';
    case 404:
      return 'Recurso não encontrado.';
    case 409:
      return 'Existe um conflito com os dados informados.';
    case 422:
      return 'Não foi possível processar os dados informados.';
    case 500:
    case 503:
      return 'O servidor está indisponível. Tente novamente mais tarde.';
    default:
      return 'Não foi possível concluir a requisição.';
  }
}

function isJsonBody(body: BodyInit | null | undefined) {
  if (typeof body !== 'string') return false;

  try {
    JSON.parse(body);
    return true;
  } catch {
    return false;
  }
}

export interface ApiRequestOptions extends RequestInit {
  parseResponse?: (response: Response) => Promise<unknown>;
  authenticated?: boolean;
  retryOnUnauthorized?: boolean;
}

export async function apiRequest<T>(path: string, options: ApiRequestOptions = {}): Promise<T> {
  const { parseResponse, authenticated = true, retryOnUnauthorized = true, ...requestOptions } = options;
  const token = authenticated ? useAuthStore.getState().token : null;
  const headers = new Headers(requestOptions.headers);

  if (!headers.has('Accept')) {
    headers.set('Accept', 'application/json');
  }

  if (isJsonBody(requestOptions.body) && !headers.has('Content-Type')) {
    headers.set('Content-Type', 'application/json');
  }

  if (token && !headers.has('Authorization')) {
    headers.set('Authorization', `Bearer ${token}`);
  }

  if (!headers.has(traceIdHeader)) {
    headers.set(traceIdHeader, createTraceId());
  }

  let response: Response;

  try {
    response = await fetch(`${apiBaseUrl}${path}`, {
      ...requestOptions,
      headers,
    });
  } catch (caughtError) {
    // AbortError é intencional em buscas canceláveis e deve continuar sendo
    // tratado pelo componente que iniciou a requisição.
    if (caughtError instanceof DOMException && caughtError.name === 'AbortError') {
      throw caughtError;
    }

    throw new ApiError(
      'Não foi possível conectar ao servidor. Verifique sua conexão e tente novamente.',
      0,
      caughtError,
    );
  }

  let payload: unknown = null;

  const respostaSemConteudo = response.status === 204 || response.status === 205;

  if (!respostaSemConteudo) {
    try {
      payload = parseResponse ? await parseResponse(response) : await response.json();
    } catch (error) {
      if (response.ok) {
        // Validadores de contrato podem lançar ApiError com um status mais
        // preciso que o HTTP 2xx recebido. Preservá-lo permite à interface
        // tratar resposta incompatível como falha controlada.
        if (error instanceof ApiError) throw error;
        throw new ApiError(
          'A resposta do servidor não contém JSON válido.',
          response.status,
          error,
        );
      }
    }
  }

  if (response.status === 401 && authenticated && retryOnUnauthorized) {
    try {
      await refreshSession();
      const retryHeaders = new Headers(headers);
      retryHeaders.delete('Authorization');
      return apiRequest<T>(path, {
        ...options,
        headers: retryHeaders,
        retryOnUnauthorized: false,
      });
    } catch {
      throw new ApiError(getErrorMessage(response.status, payload), response.status, payload);
    }
  }

  if (!response.ok) {
    // Centralizar esta conversão faz todos os serviços tratarem erros da mesma
    // maneira e permite ao componente consultar o status em `ApiError`.
    throw new ApiError(getErrorMessage(response.status, payload), response.status, payload);
  }

  return payload as T;
}
