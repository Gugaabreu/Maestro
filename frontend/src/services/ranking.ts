import { apiRequest } from './api';
import type { DashboardPeriod } from './dashboards';

export interface RankingWeights {
  met03: number;
  met04: number;
  met09: number;
  configurado: boolean;
}

export interface RankingPerson {
  funcionarioId: string;
  nome: string | null;
  posicao: number | null;
  dentroDoTop: boolean;
  pontuacaoFinal: number | null;
  estadoDados: 'ELEGIVEL' | 'INELEGIVEL_DADOS_INSUFICIENTES';
  metricasInconclusivas: string[];
}

export interface DepartmentRanking {
  formulaVersion: string;
  periodo: { inicioInclusivo: string; fimExclusivo: string };
  pesos: RankingWeights;
  metricas: Array<{ metricId: string; unidade: string; direcao: 'MAIOR_MELHOR' | 'MENOR_MELHOR' }>;
  quantidadePosicoes: number;
  colaboradores: RankingPerson[];
}

export type RankingWeightsRequest = Pick<RankingWeights, 'met03' | 'met04' | 'met09'>;

function query(period: DashboardPeriod, departmentId?: string) {
  const params = new URLSearchParams({ period });
  if (departmentId) params.set('departmentId', departmentId);
  return params.toString();
}

export function getManagerRanking(period: DashboardPeriod, signal?: AbortSignal) {
  return apiRequest<DepartmentRanking>(`/api/bff/ranking/manager?${query(period)}`, { signal });
}

export function getCompanyAdminRanking(period: DashboardPeriod, departmentId: string, signal?: AbortSignal) {
  return apiRequest<DepartmentRanking>(`/api/bff/ranking/company-admin?${query(period, departmentId)}`, { signal });
}

export function getRankingWeights(signal?: AbortSignal) {
  return apiRequest<RankingWeights>('/api/bff/ranking/company-admin/weights', { signal });
}

export function saveRankingWeights(weights: RankingWeightsRequest) {
  return apiRequest<RankingWeights>('/api/bff/ranking/company-admin/weights', {
    method: 'PUT', body: JSON.stringify(weights),
  });
}
