/**
 * Serviços responsáveis por solicitar os dados dos dashboards.
 *
 * Cada função representa o endpoint de um papel. Identidade e escopo
 * organizacional são sempre derivados do token no backend.
 */
import { apiRequest } from './api';

export type DashboardPeriod = 'BIMONTHLY' | 'QUARTERLY' | 'SEMESTERLY';

/** Shared period filter accepted by the dashboard BFF routes. */
export interface DashboardFilters {
  period?: DashboardPeriod;
}

export type MetricStatus = 'AVAILABLE' | 'NO_DATA' | 'INCONCLUSIVE';

export interface PeriodRange {
  label: string;
  from: string;
  to: string;
}

export interface DashboardMetric {
  value: number | null;
  previousValue: number | null;
  status: MetricStatus;
  coveragePercent: number | null;
}

/** Contrato já exercitado pelo BFF enquanto a API MET-01..MET-10 é concluída. */
export interface DashboardData {
  period: DashboardPeriod;
  currentPeriod: PeriodRange;
  previousPeriod: PeriodRange;
  metrics: {
    aiCalls: DashboardMetric;
    tokensPerCall: DashboardMetric;
    successRate: DashboardMetric;
  };
}

function queryString(filters?: DashboardFilters) {
  // URLSearchParams codifica corretamente os parâmetros e evita montar a URL
  // manualmente com concatenações frágeis.
  const params = new URLSearchParams();
  if (filters?.period) params.set('period', filters.period);

  const query = params.toString();
  return query ? `?${query}` : '';
}

/**
 * Dashboard responses come through the BFF. The server derives identity and
 * organization scope from the authenticated token.
 */
export function getAdminDashboard(filters?: DashboardFilters, signal?: AbortSignal) {
  return apiRequest<DashboardData>(`/api/bff/dashboards/company-admin${queryString(filters)}`, { signal });
}

export function getManagerDashboard(filters?: DashboardFilters, signal?: AbortSignal) {
  return apiRequest<DashboardData>(`/api/bff/dashboards/manager${queryString(filters)}`, { signal });
}

export function getCollaboratorDashboard(filters?: DashboardFilters, signal?: AbortSignal) {
  return apiRequest<DashboardData>(`/api/bff/dashboards/collaborator${queryString(filters)}`, { signal });
}
