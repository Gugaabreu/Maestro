import { ApiError, apiRequest } from './api';

export interface CollaboratorMonthlyCalls {
  mes: string;
  chamadas: number;
}

export function getCollaboratorMonthlyCalls(companyId: string, from: string, to: string, signal?: AbortSignal) {
  const params = new URLSearchParams({ inicio: from, fim: to });
  return apiRequest<CollaboratorMonthlyCalls[]>(`/api/v1/empresas/${encodeURIComponent(companyId)}/meu-uso/chamadas-mensais?${params}`, {
    signal,
    parseResponse: async (response) => {
      const value: unknown = await response.json();
      if (!response.ok) return value;
      if (!Array.isArray(value) || value.length > 6 || value.some((item) =>
        !item || typeof item !== 'object' || !/^\d{4}-(0[1-9]|1[0-2])$/.test(item.mes)
        || !Number.isSafeInteger(item.chamadas) || item.chamadas < 0)) {
        throw new ApiError('Não foi possível carregar suas chamadas por mês.', 502, value);
      }
      return value as CollaboratorMonthlyCalls[];
    },
  });
}
