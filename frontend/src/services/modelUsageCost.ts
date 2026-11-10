import { ApiError, apiRequest } from './api';

export interface ModelUsageCost {
  ferramentaId: string;
  ferramentaNome: string;
  modeloId: string;
  modeloNome: string;
  chamadas: number;
  custoFaturadoUsd: number | null;
  registrosFaturamento: number;
  registrosFaturamentoSemModelo: number;
}

export function getModelUsageCost(companyId: string, from: string, to: string, toolId: string, signal?: AbortSignal) {
  const params = new URLSearchParams({ inicio: from, fim: to });
  if (toolId) params.set('ferramentaId', toolId);
  return apiRequest<ModelUsageCost[]>(`/api/v1/empresas/${encodeURIComponent(companyId)}/uso-custo-modelos?${params}`, {
    signal,
    parseResponse: async (response) => {
      const value: unknown = await response.json();
      if (!response.ok) return value;
      if (!Array.isArray(value) || value.length > 500 || value.some((item) =>
        !item || typeof item !== 'object' || typeof item.ferramentaId !== 'string'
        || typeof item.ferramentaNome !== 'string' || typeof item.modeloId !== 'string'
        || typeof item.modeloNome !== 'string' || !Number.isSafeInteger(item.chamadas) || item.chamadas < 0
        || !(item.custoFaturadoUsd === null || typeof item.custoFaturadoUsd === 'number' && Number.isFinite(item.custoFaturadoUsd) && item.custoFaturadoUsd >= 0)
        || !Number.isSafeInteger(item.registrosFaturamento) || item.registrosFaturamento < 0
        || !Number.isSafeInteger(item.registrosFaturamentoSemModelo) || item.registrosFaturamentoSemModelo < 0)) {
        throw new ApiError('Não foi possível carregar uso e custo por modelo.', 502, value);
      }
      return value as ModelUsageCost[];
    },
  });
}
