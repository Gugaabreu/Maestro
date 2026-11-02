import { ApiError, apiRequest } from './api';

export type DashboardPeriod = 'MONTHLY' | 'BIMONTHLY' | 'QUARTERLY' | 'SEMESTERLY';

export interface DashboardFilters {
  period?: DashboardPeriod;
  referenceMonth?: string;
  departmentId?: string;
  toolId?: string;
  companyId?: string;
}

export interface DashboardFilterOption {
  id: string;
  name: string;
  provider?: string;
}

export interface DashboardFilterOptions {
  tools: DashboardFilterOption[];
}

export interface MetricCoverage {
  total: number;
  comDadosObrigatorios: number;
  percentual: number | null;
  completa: boolean;
  observacao: string | null;
}

export interface MetricSnapshot {
  metricId: string;
  valor: number | null;
  unidade: string;
  status: 'CONCLUSIVO' | 'INCONCLUSIVO';
  cobertura: MetricCoverage;
}

export interface DashboardMetric {
  metricId: string;
  atual: MetricSnapshot | null;
  anterior: MetricSnapshot | null;
}

export interface DashboardData {
  period: DashboardPeriod;
  formulaVersion: string;
  previousFormulaVersion: string;
  currentPeriod: { from: string; to: string; label: string };
  previousPeriod: { from: string; to: string; label: string };
  metrics: DashboardMetric[];
}

const allowedPeriods: DashboardPeriod[] = ['MONTHLY', 'BIMONTHLY', 'QUARTERLY', 'SEMESTERLY'];
const allowedMetricIds = new Set(Array.from({ length: 10 }, (_, index) => `MET-${String(index + 1).padStart(2, '0')}`));

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

function isFiniteNumber(value: unknown): value is number {
  return typeof value === 'number' && Number.isFinite(value);
}

function parseSnapshot(value: unknown): MetricSnapshot | null {
  if (!isRecord(value) || typeof value.metricId !== 'string' || !allowedMetricIds.has(value.metricId)
    || !(value.valor === null || isFiniteNumber(value.valor))
    || typeof value.unidade !== 'string'
    || (value.status !== 'CONCLUSIVO' && value.status !== 'INCONCLUSIVO')
    || (value.status === 'CONCLUSIVO' && value.valor === null)
    || (value.status === 'INCONCLUSIVO' && value.valor !== null)
    || !isRecord(value.cobertura)) return null;

  const coverage = value.cobertura;
  if (!Number.isInteger(coverage.total) || (coverage.total as number) < 0
    || !Number.isInteger(coverage.comDadosObrigatorios) || (coverage.comDadosObrigatorios as number) < 0
    || (coverage.comDadosObrigatorios as number) > (coverage.total as number)
    || !(coverage.percentual === null || isFiniteNumber(coverage.percentual))
    || (coverage.percentual !== null && ((coverage.percentual as number) < 0 || (coverage.percentual as number) > 100))
    || typeof coverage.completa !== 'boolean'
    || !(coverage.observacao === null || typeof coverage.observacao === 'string')) return null;

  return {
    metricId: value.metricId,
    valor: value.valor,
    unidade: value.unidade,
    status: value.status,
    cobertura: {
      total: coverage.total as number,
      comDadosObrigatorios: coverage.comDadosObrigatorios as number,
      percentual: coverage.percentual,
      completa: coverage.completa,
      observacao: coverage.observacao,
    },
  };
}

function parsePeriod(value: unknown) {
  if (!isRecord(value) || typeof value.inicioInclusivo !== 'string' || typeof value.fimExclusivo !== 'string') return null;
  const exclusiveEnd = new Date(value.fimExclusivo);
  if (Number.isNaN(exclusiveEnd.valueOf())) return null;
  exclusiveEnd.setDate(exclusiveEnd.getDate() - 1);
  return {
    from: value.inicioInclusivo,
    to: value.fimExclusivo,
    label: `${new Date(value.inicioInclusivo).toLocaleDateString('pt-BR')} a ${exclusiveEnd.toLocaleDateString('pt-BR')}`,
  };
}

export function parseDashboardData(payload: unknown): DashboardData {
  if (!isRecord(payload) || !allowedPeriods.includes(payload.period as DashboardPeriod)
    || typeof payload.formulaVersion !== 'string' || typeof payload.previousFormulaVersion !== 'string'
    || !Array.isArray(payload.metrics)) {
    throw new ApiError('A API retornou um contrato de dashboard inválido.', 502, payload);
  }

  const currentPeriod = parsePeriod(payload.currentPeriod);
  const previousPeriod = parsePeriod(payload.previousPeriod);
  const metrics = payload.metrics.map((entry) => {
    if (!isRecord(entry) || typeof entry.metricId !== 'string' || !allowedMetricIds.has(entry.metricId)) return null;
    const atual = entry.atual === null ? null : parseSnapshot(entry.atual);
    const anterior = entry.anterior === null ? null : parseSnapshot(entry.anterior);
    if ((entry.atual !== null && !atual) || (entry.anterior !== null && !anterior)
      || (!atual && !anterior) || (atual && atual.metricId !== entry.metricId)
      || (anterior && anterior.metricId !== entry.metricId)) return null;
    return { metricId: entry.metricId, atual, anterior };
  });
  if (!currentPeriod || !previousPeriod || metrics.some((metric) => !metric)) {
    throw new ApiError('A API retornou um contrato de dashboard inválido.', 502, payload);
  }
  const validMetrics = metrics as DashboardMetric[];
  if (new Set(validMetrics.map((metric) => metric.metricId)).size !== validMetrics.length) {
    throw new ApiError('A API retornou um contrato de dashboard inválido.', 502, payload);
  }

  return {
    period: payload.period as DashboardPeriod,
    formulaVersion: payload.formulaVersion,
    previousFormulaVersion: payload.previousFormulaVersion,
    currentPeriod,
    previousPeriod,
    metrics: validMetrics,
  };
}

function queryString(filters: DashboardFilters = {}, includeCompany = false) {
  const params = new URLSearchParams({ period: filters.period ?? 'BIMONTHLY' });
  if (filters.referenceMonth) params.set('referenceMonth', filters.referenceMonth);
  if (filters.departmentId) params.set('departmentId', filters.departmentId);
  if (filters.toolId) params.set('toolId', filters.toolId);
  if (includeCompany && filters.companyId) params.set('companyId', filters.companyId);
  return `?${params.toString()}`;
}

async function parseDashboardResponse(response: Response) {
  const payload: unknown = await response.json();
  return response.ok ? parseDashboardData(payload) : payload;
}

function dashboardRequest(path: string, filters?: DashboardFilters, signal?: AbortSignal, includeCompany = false) {
  return apiRequest<DashboardData>(`${path}${queryString(filters, includeCompany)}`, { signal, parseResponse: parseDashboardResponse });
}

function parseDashboardFilterOptions(payload: unknown): DashboardFilterOptions {
  if (!isRecord(payload) || !Array.isArray(payload.tools)) {
    throw new ApiError('A API retornou opções de filtro inválidas.', 502, payload);
  }
  const tools = payload.tools.map((tool) => {
    if (!isRecord(tool) || typeof tool.id !== 'string' || !tool.id.trim()
      || typeof tool.name !== 'string' || !tool.name.trim()
      || !(tool.provider === undefined || typeof tool.provider === 'string')) return null;
    return { id: tool.id, name: tool.name, ...(tool.provider === undefined ? {} : { provider: tool.provider }) };
  });
  if (tools.some((tool) => !tool) || new Set(tools.map((tool) => tool?.id)).size !== tools.length) {
    throw new ApiError('A API retornou opções de filtro inválidas.', 502, payload);
  }
  return { tools: tools as DashboardFilterOption[] };
}

async function parseDashboardFiltersResponse(response: Response) {
  const payload: unknown = await response.json();
  return response.ok ? parseDashboardFilterOptions(payload) : payload;
}

function dashboardFiltersRequest(path: string, signal?: AbortSignal, companyId?: string) {
  const query = companyId ? `?companyId=${encodeURIComponent(companyId)}` : '';
  return apiRequest<DashboardFilterOptions>(`${path}/filters${query}`, {
    signal, parseResponse: parseDashboardFiltersResponse,
  });
}

export function getAdminDashboard(filters?: DashboardFilters, signal?: AbortSignal) {
  return dashboardRequest('/api/bff/dashboards/company-admin', filters, signal);
}

export function getAdminDashboardFilterOptions(signal?: AbortSignal) {
  return dashboardFiltersRequest('/api/bff/dashboards/company-admin', signal);
}

export function getPlatformAdminDashboard(filters: DashboardFilters & { companyId: string }, signal?: AbortSignal) {
  return dashboardRequest('/api/bff/dashboards/platform-admin', filters, signal, true);
}

export function getPlatformAdminDashboardFilterOptions(companyId: string, signal?: AbortSignal) {
  return dashboardFiltersRequest('/api/bff/dashboards/platform-admin', signal, companyId);
}

export function getManagerDashboard(filters?: DashboardFilters, signal?: AbortSignal) {
  return dashboardRequest('/api/bff/dashboards/manager', filters, signal);
}

export function getManagerDashboardFilterOptions(signal?: AbortSignal) {
  return dashboardFiltersRequest('/api/bff/dashboards/manager', signal);
}

export function getCollaboratorDashboard(filters?: DashboardFilters, signal?: AbortSignal) {
  return dashboardRequest('/api/bff/dashboards/collaborator', filters, signal);
}

export function getCollaboratorDashboardFilterOptions(signal?: AbortSignal) {
  return dashboardFiltersRequest('/api/bff/dashboards/collaborator', signal);
}
