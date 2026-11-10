import { ApiError, apiRequest } from './api';

export interface AdoptionHistory {
  historicoDisponivel: boolean;
  inicioHistoricoConfiavel: string;
  inicioAnterior: string;
  inicioAtual: string;
  fimAtual: string;
  departamentos: Array<{
    departamentoId: string;
    departamentoNome: string;
    percentualAnterior: number | null;
    percentualAtual: number | null;
    ativosAnterior: number;
    ativosAtual: number;
  }>;
}

export function getAdoptionHistory(companyId: string, referenceMonth: string, months: number,
  departmentId: string, toolId: string, signal?: AbortSignal) {
  const params = new URLSearchParams({ fim: referenceMonth, meses: String(months) });
  if (departmentId) params.set('departamentoId', departmentId);
  if (toolId) params.set('ferramentaId', toolId);
  return apiRequest<AdoptionHistory>(`/api/v1/empresas/${encodeURIComponent(companyId)}/adocao-departamentos/historico?${params}`, {
    signal,
    parseResponse: async (response) => {
      const value: unknown = await response.json();
      if (!response.ok) return value;
      const payload = value && typeof value === 'object' && !Array.isArray(value)
        ? value as Record<string, unknown> : null;
      if (!payload
        || typeof payload.historicoDisponivel !== 'boolean'
        || !['inicioHistoricoConfiavel', 'inicioAnterior', 'inicioAtual', 'fimAtual']
          .every((key) => typeof payload[key] === 'string')
        || !Array.isArray(payload.departamentos)
        || payload.departamentos.some((item: unknown) => {
          if (!item || typeof item !== 'object' || Array.isArray(item)) return true;
          const entry = item as Record<string, unknown>;
          return typeof entry.departamentoId !== 'string' || typeof entry.departamentoNome !== 'string'
            || !['percentualAnterior', 'percentualAtual'].every((key) => entry[key] === null
              || typeof entry[key] === 'number' && Number.isFinite(entry[key]) && (entry[key] as number) >= 0 && (entry[key] as number) <= 100)
            || !['ativosAnterior', 'ativosAtual'].every((key) => Number.isSafeInteger(entry[key]) && (entry[key] as number) >= 0);
        })) throw new ApiError('Não foi possível carregar o histórico de adoção.', 502, value);
      return value as AdoptionHistory;
    },
  });
}
