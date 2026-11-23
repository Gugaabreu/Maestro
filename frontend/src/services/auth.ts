/**
 * Camada de autenticação do frontend.
 *
 * Este arquivo reúne as chamadas relacionadas ao acesso do usuário:
 * - pesquisa de empresas disponíveis;
 * - pesquisa de perfis dentro da empresa escolhida;
 * - envio das credenciais para o login.
 *
 * A responsabilidade de fazer o HTTP fica em `api.ts`. Aqui ficam apenas os
 * contratos dos dados e os endpoints específicos da autenticação.
 */
import { apiRequest } from './api';
import type { TokenResponse } from './session';

/** Item mínimo retornado pelos catálogos de autenticação. */
export interface AuthenticationOption {
  id: string;
  name: string;
}

interface AuthenticationOptionsResponse {
  items: AuthenticationOption[];
}

export interface LoginRequest {
  email: string;
  password: string;
}

/**
 * Busca empresas que combinam com o texto digitado no formulário.
 *
 * `signal` vem de um `AbortController` usado pelo campo de busca. Quando o
 * usuário digita novamente, a pesquisa anterior pode ser cancelada para que
 * uma resposta antiga não substitua uma resposta mais recente.
 */
export function searchCompanies(query: string, signal?: AbortSignal) {
  const params = new URLSearchParams({ query });
  return apiRequest<AuthenticationOptionsResponse>(`/api/auth/companies?${params}`, {
    signal,
    authenticated: false,
  })
    .then((response) => response.items);
}

/**
 * Busca os perfis de acesso disponíveis dentro da empresa escolhida.
 *
 * A empresa é enviada no parâmetro `companyId` porque um mesmo perfil pode
 * existir em empresas diferentes. Assim, o backend retorna somente opções
 * válidas para o contexto selecionado.
 */
export function searchAccessProfiles(companyId: string, query: string, signal?: AbortSignal) {
  const params = new URLSearchParams({ companyId, query });
  return apiRequest<AuthenticationOptionsResponse>(`/api/auth/access-profiles?${params}`, {
    signal,
    authenticated: false,
  })
    .then((response) => response.items);
}

/** Envia as credenciais e o contexto de acesso para o endpoint de login. */
export function login(request: LoginRequest) {
  return apiRequest<TokenResponse>('/api/login', {
    method: 'POST',
    body: JSON.stringify(request),
    authenticated: false,
    // Não deixa o botão de login permanecer carregando indefinidamente se
    // o proxy ou o backend não concluir a requisição.
    signal: AbortSignal.timeout(20000),
  });
}
