import { ApiError, apiRequest } from './api';

export interface CollaboratorToolModelUsage {
  ferramentaId: string;
  ferramentaNome: string;
  modeloId: string;
  modeloNome: string;
  chamadas: number;
  tokens: number | null;
  chamadasComTokens: number;
}

export function getCollaboratorToolModelUsage(companyId: string, from: string, to: string, signal?: AbortSignal) {
  const params = new URLSearchParams({ inicio: from, fim: to });
  return apiRequest<CollaboratorToolModelUsage[]>(`/api/v1/empresas/${encodeURIComponent(companyId)}/meu-uso/ferramentas-modelos?${params}`, {
    signal,
    parseResponse: async (response) => {
      const value: unknown = await response.json();
      if (!response.ok) return value;
      if (!Array.isArray(value) || value.length > 500 || value.some((item) =>
        !item || typeof item !== 'object' || typeof item.ferramentaId !== 'string'
        || typeof item.ferramentaNome !== 'string' || typeof item.modeloId !== 'string'
        || typeof item.modeloNome !== 'string' || !Number.isSafeInteger(item.chamadas) || item.chamadas < 0
        || !(item.tokens === null || (Number.isSafeInteger(item.tokens) && item.tokens >= 0))
        || !Number.isSafeInteger(item.chamadasComTokens) || item.chamadasComTokens < 0
        || item.chamadasComTokens > item.chamadas)) {
        throw new ApiError('Não foi possível carregar seu uso por ferramenta e modelo.', 502, value);
      }
      return value as CollaboratorToolModelUsage[];
    },
  });
}
