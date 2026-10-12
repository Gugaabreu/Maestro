import { apiRequest } from './api';

export type DashboardPeriod = 'BIMONTHLY' | 'QUARTERLY' | 'SEMESTERLY';
export type MetricStatus = 'AVAILABLE' | 'NO_DATA' | 'INCONCLUSIVE';
export type DashboardDataSource = 'LIVE' | 'DEMO';

export interface PeriodRange {
  label: string;
  from: string;
  to: string;
}

export interface CollaboratorMetric {
  value: number | null;
  previousValue: number | null;
  status: MetricStatus;
  coveragePercent: number | null;
}

export interface CollaboratorDashboardData {
  period: DashboardPeriod;
  currentPeriod: PeriodRange;
  previousPeriod: PeriodRange;
  metrics: {
    aiCalls: CollaboratorMetric;
    tokensPerCall: CollaboratorMetric;
    successRate: CollaboratorMetric;
  };
  dataSource: DashboardDataSource;
}

/**
 * Loads only the authenticated collaborator's data. The employee identity is
 * derived by the BFF/backend from the access token and is never sent as a query
 * parameter by the browser.
 */
export function getCollaboratorDashboard(period: DashboardPeriod, signal?: AbortSignal) {
  const params = new URLSearchParams({ period });
  return apiRequest<CollaboratorDashboardData>(`/api/bff/dashboards/collaborator?${params}`, { signal });
}
