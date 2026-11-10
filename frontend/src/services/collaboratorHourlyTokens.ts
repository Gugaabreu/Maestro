import { ApiError, apiRequest } from './api';

export interface HourlyTokens {
  dia: string;
  hora: number;
  tokens: number | null;
  registrosSemTokens: number;
}

export function getCollaboratorHourlyTokens(companyId: string, from: string, to: string, signal?: AbortSignal) {
  const params = new URLSearchParams({ inicio: from, fim: to });
  return apiRequest<HourlyTokens[]>(`/api/v1/empresas/${encodeURIComponent(companyId)}/meu-uso/tokens-por-hora?${params}`, {
    signal,
    parseResponse: async (response) => {
      const value: unknown = await response.json();
      if (!response.ok) return value;
      if (!Array.isArray(value) || value.length > 4500 || value.some((item) =>
        !item || typeof item !== 'object' || !/^\d{4}-(0[1-9]|1[0-2])-[0-3]\d$/.test(item.dia)
        || !Number.isInteger(item.hora) || item.hora < 0 || item.hora > 23
        || !(item.tokens === null || Number.isSafeInteger(item.tokens) && item.tokens >= 0)
        || !Number.isSafeInteger(item.registrosSemTokens) || item.registrosSemTokens < 0)) {
        throw new ApiError('Não foi possível carregar seus tokens por hora.', 502, value);
      }
      return value as HourlyTokens[];
    },
  });
}
