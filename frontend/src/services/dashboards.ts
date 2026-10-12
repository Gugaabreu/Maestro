/**
 * Serviços responsáveis por solicitar os dados dos dashboards.
 *
 * Cada função representa o endpoint de um papel. O tipo da resposta é
 * genérico porque os contratos detalhados de cada dashboard ainda serão
 * definidos pelo backend.
 */
import { apiRequest } from './api';

export type DashboardPeriod = 'BIMONTHLY' | 'QUARTERLY' | 'SEMESTERLY';

/** Shared period filter accepted by the dashboard BFF routes. */
export interface DashboardFilters {
  period?: DashboardPeriod;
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
export function getAdminDashboard<T>(filters?: DashboardFilters) {
  return apiRequest<T>(`/api/bff/dashboards/company-admin${queryString(filters)}`);
}

export function getManagerDashboard<T>(filters?: DashboardFilters) {
  return apiRequest<T>(`/api/bff/dashboards/manager${queryString(filters)}`);
}

export function getCollaboratorDashboard<T>(filters?: DashboardFilters) {
  return apiRequest<T>(`/api/bff/dashboards/collaborator${queryString(filters)}`);
}
