import { ApiError, apiRequest } from './api';

export interface BudgetMonth {
  mes: string;
  orcadoUsd: number | null;
  executadoUsd: number | null;
  diferencaUsd: number | null;
}

function parseBudgetSeries(value: unknown): BudgetMonth[] {
  if (!Array.isArray(value) || value.length > 12 || value.some((item) =>
    !item || typeof item !== 'object' || !/^\d{4}-(0[1-9]|1[0-2])$/.test(item.mes)
    || !['orcadoUsd', 'executadoUsd', 'diferencaUsd'].every((key) =>
      item[key] === null || (typeof item[key] === 'number' && Number.isFinite(item[key]))))) {
    throw new ApiError('Não foi possível carregar o orçamento.', 502, value);
  }
  return value as BudgetMonth[];
}

export function getBudgetSeries(companyId: string, from: string, to: string, signal?: AbortSignal) {
  const params = new URLSearchParams({ inicio: from, fim: to });
  return apiRequest<BudgetMonth[]>(`/api/v1/empresas/${encodeURIComponent(companyId)}/orcamento-executado?${params}`, {
    signal,
    parseResponse: async (response) => {
      const value: unknown = await response.json();
      return response.ok ? parseBudgetSeries(value) : value;
    },
  });
}
