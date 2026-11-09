import { ApiError, apiRequest } from './api';

export interface DepartmentAdoption {
  departamentoId: string;
  departamentoNome: string;
  colaboradoresAtivos: number;
  colaboradoresComUso: number;
  percentual: number | null;
}

export function getDepartmentAdoption(companyId: string, from: string, to: string,
  departmentId: string, toolId: string, signal?: AbortSignal) {
  const params = new URLSearchParams({ inicio: from, fim: to });
  if (departmentId) params.set('departamentoId', departmentId);
  if (toolId) params.set('ferramentaId', toolId);
  return apiRequest<DepartmentAdoption[]>(`/api/v1/empresas/${encodeURIComponent(companyId)}/adocao-departamentos?${params}`, {
    signal,
    parseResponse: async (response) => {
      const value: unknown = await response.json();
      if (!response.ok) return value;
      if (!Array.isArray(value) || value.length > 1000 || value.some((item) =>
        !item || typeof item !== 'object' || typeof item.departamentoId !== 'string'
        || typeof item.departamentoNome !== 'string'
        || !Number.isSafeInteger(item.colaboradoresAtivos) || item.colaboradoresAtivos < 0
        || !Number.isSafeInteger(item.colaboradoresComUso) || item.colaboradoresComUso < 0
        || item.colaboradoresComUso > item.colaboradoresAtivos
        || !(item.percentual === null || typeof item.percentual === 'number'
          && Number.isFinite(item.percentual) && item.percentual >= 0 && item.percentual <= 100))) {
        throw new ApiError('Não foi possível carregar a adoção por departamento.', 502, value);
      }
      return value as DepartmentAdoption[];
    },
  });
}
