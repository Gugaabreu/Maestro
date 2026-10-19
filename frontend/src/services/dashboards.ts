/**
 * Serviços responsáveis por solicitar os dados dos dashboards.
 *
 * Cada função representa o endpoint de um papel. Identidade e escopo
 * organizacional são sempre derivados do token no backend.
 */
import { ApiError, apiRequest } from './api';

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

const dashboardPeriods: DashboardPeriod[] = ['BIMONTHLY', 'QUARTERLY', 'SEMESTERLY'];
const metricStatuses: MetricStatus[] = ['AVAILABLE', 'NO_DATA', 'INCONCLUSIVE'];

function isObject(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

function isNullableFiniteNumber(value: unknown): value is number | null {
  return value === null || (typeof value === 'number' && Number.isFinite(value));
}

function parsePeriodRange(value: unknown): PeriodRange | null {
  if (!isObject(value)) return null;
  const { label, from, to } = value;
  if (typeof label !== 'string' || !label.trim()
    || typeof from !== 'string' || !from.trim()
    || typeof to !== 'string' || !to.trim()) return null;
  return { label, from, to };
}

function parseMetric(value: unknown): DashboardMetric | null {
  if (!isObject(value)) return null;
  const { value: metricValue, previousValue, status, coveragePercent } = value;
  if (!isNullableFiniteNumber(metricValue)
    || !isNullableFiniteNumber(previousValue)
    || typeof status !== 'string'
    || !metricStatuses.includes(status as MetricStatus)
    || !isNullableFiniteNumber(coveragePercent)
    || (coveragePercent !== null && (coveragePercent < 0 || coveragePercent > 100))
    || (status === 'AVAILABLE' && metricValue === null)) return null;
  return { value: metricValue, previousValue, status: status as MetricStatus, coveragePercent };
}

export function parseDashboardData(payload: unknown): DashboardData {
  if (!isObject(payload) || typeof payload.period !== 'string'
    || !dashboardPeriods.includes(payload.period as DashboardPeriod)
    || !isObject(payload.metrics)) {
    throw new ApiError('A API retornou um contrato de dashboard inválido.', 502, payload);
  }

  const currentPeriod = parsePeriodRange(payload.currentPeriod);
  const previousPeriod = parsePeriodRange(payload.previousPeriod);
  const aiCalls = parseMetric(payload.metrics.aiCalls);
  const tokensPerCall = parseMetric(payload.metrics.tokensPerCall);
  const successRate = parseMetric(payload.metrics.successRate);
  if (!currentPeriod || !previousPeriod || !aiCalls || !tokensPerCall || !successRate) {
    throw new ApiError('A API retornou um contrato de dashboard inválido.', 502, payload);
  }

  return {
    period: payload.period as DashboardPeriod,
    currentPeriod,
    previousPeriod,
    metrics: { aiCalls, tokensPerCall, successRate },
  };
}

async function parseDashboardResponse(response: Response) {
  const payload: unknown = await response.json();
  return response.ok ? parseDashboardData(payload) : payload;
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
  return apiRequest<DashboardData>(`/api/bff/dashboards/company-admin${queryString(filters)}`, {
    signal, parseResponse: parseDashboardResponse,
  });
}

export function getManagerDashboard(filters?: DashboardFilters, signal?: AbortSignal) {
  return apiRequest<DashboardData>(`/api/bff/dashboards/manager${queryString(filters)}`, {
    signal, parseResponse: parseDashboardResponse,
  });
}

export function getCollaboratorDashboard(filters?: DashboardFilters, signal?: AbortSignal) {
  return apiRequest<DashboardData>(`/api/bff/dashboards/collaborator${queryString(filters)}`, {
    signal, parseResponse: parseDashboardResponse,
  });
}
