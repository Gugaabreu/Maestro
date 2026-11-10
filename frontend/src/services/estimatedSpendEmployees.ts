import { ApiError, apiRequest } from './api';

export interface EstimatedSpendEmployee {
  colaboradorId: string;
  colaboradorNome: string;
  chamadas: number;
  tokens: number;
  custoEstimadoUsd: number | null;
  registrosSemPreco: number;
}

export function getEstimatedSpendEmployees(companyId: string, from: string, to: string,
  departmentId: string, toolId: string, signal?: AbortSignal) {
  const params = new URLSearchParams({ inicio: from, fim: to });
  if (departmentId) params.set('departamentoId', departmentId);
  if (toolId) params.set('ferramentaId', toolId);
  return apiRequest<EstimatedSpendEmployee[]>(`/api/v1/empresas/${encodeURIComponent(companyId)}/gastos-estimados-colaboradores?${params}`, {
    signal,
    parseResponse: async (response) => {
      const value: unknown = await response.json();
      if (!response.ok) return value;
      if (!Array.isArray(value) || value.length > 500 || value.some((item) =>
        !item || typeof item !== 'object' || typeof item.colaboradorId !== 'string'
        || typeof item.colaboradorNome !== 'string' || !Number.isSafeInteger(item.chamadas) || item.chamadas < 0
        || !Number.isSafeInteger(item.tokens) || item.tokens < 0
        || !(item.custoEstimadoUsd === null || typeof item.custoEstimadoUsd === 'number' && Number.isFinite(item.custoEstimadoUsd) && item.custoEstimadoUsd >= 0)
        || !Number.isSafeInteger(item.registrosSemPreco) || item.registrosSemPreco < 0)) {
        throw new ApiError('Não foi possível carregar gastos estimados por colaborador.', 502, value);
      }
      return value as EstimatedSpendEmployee[];
    },
  });
}
