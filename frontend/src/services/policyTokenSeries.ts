import { ApiError, apiRequest } from './api';

export interface PolicyTokenMonth {
  mes: string;
  tokensForaPolitica: number | null;
  chamadas: number;
  chamadasForaPolitica: number;
  classificacaoCompleta: boolean;
}

export function getPolicyTokenSeries(companyId: string, from: string, to: string,
  departmentId: string, toolId: string, signal?: AbortSignal) {
  const params = new URLSearchParams({ inicio: from, fim: to });
  if (departmentId) params.set('departamentoId', departmentId);
  if (toolId) params.set('ferramentaId', toolId);
  return apiRequest<PolicyTokenMonth[]>(`/api/v1/empresas/${encodeURIComponent(companyId)}/tokens-fora-politica?${params}`, {
    signal,
    parseResponse: async (response) => {
      const value: unknown = await response.json();
      if (!response.ok) return value;
      if (!Array.isArray(value) || value.length > 12 || value.some((item) =>
        !item || typeof item !== 'object' || !/^\d{4}-(0[1-9]|1[0-2])$/.test(item.mes)
        || !(item.tokensForaPolitica === null || Number.isSafeInteger(item.tokensForaPolitica) && item.tokensForaPolitica >= 0)
        || !Number.isSafeInteger(item.chamadas) || item.chamadas < 0
        || !Number.isSafeInteger(item.chamadasForaPolitica) || item.chamadasForaPolitica < 0
        || typeof item.classificacaoCompleta !== 'boolean')) {
        throw new ApiError('Não foi possível carregar as chamadas fora das regras de uso.', 502, value);
      }
      return value as PolicyTokenMonth[];
    },
  });
}
