import { ApiError, apiRequest } from './api';

export function getMyRankingStatus(companyId: string, start: string, end: string, signal?: AbortSignal) {
  const params = new URLSearchParams({ inicio: start, fim: end });
  return apiRequest<{ dentroDoTop: boolean }>(
    `/api/v1/empresas/${encodeURIComponent(companyId)}/ranking/me/top-status?${params}`,
    { signal, parseResponse: async (response) => {
      const value: unknown = await response.json();
      if (!response.ok) return value;
      if (!value || typeof value !== 'object' || typeof (value as Record<string, unknown>).dentroDoTop !== 'boolean'
        || Object.keys(value).length !== 1) {
        throw new ApiError('Não foi possível consultar sua participação no ranking.', 502, value);
      }
      return value as { dentroDoTop: boolean };
    } },
  );
}
