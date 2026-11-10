import { apiRequest } from './api';
import { parseDashboardData, type DashboardData, type DashboardPeriod, type MetricSnapshot } from './dashboards';

type Range = { inicio: string; fim: string };
type MetricsResponse = {
  formulaVersion: string;
  periodo: { inicioInclusivo: string; fimExclusivo: string };
  metricas: MetricSnapshot[];
};

async function metrics(companyId: string, range: Range, signal?: AbortSignal) {
  const query = new URLSearchParams({
    inicio: `${range.inicio}-01T00:00:00`,
    fim: `${range.fim}-01T00:00:00`,
  });
  return apiRequest<MetricsResponse>(
    `/api/v1/empresas/${encodeURIComponent(companyId)}/metricas/meu-uso?${query}`,
    { signal },
  );
}

export async function getManagerPersonalDashboard(
  companyId: string,
  period: DashboardPeriod,
  currentRange: Range,
  previousRange: Range,
  signal?: AbortSignal,
): Promise<DashboardData> {
  const [current, previous] = await Promise.all([
    metrics(companyId, currentRange, signal),
    metrics(companyId, previousRange, signal),
  ]);
  const currentById = new Map((Array.isArray(current.metricas) ? current.metricas : []).map((item) => [item.metricId, item]));
  const previousById = new Map((Array.isArray(previous.metricas) ? previous.metricas : []).map((item) => [item.metricId, item]));
  const ids = new Set([...currentById.keys(), ...previousById.keys()]);
  return parseDashboardData({
    period,
    formulaVersion: current.formulaVersion,
    previousFormulaVersion: previous.formulaVersion,
    currentPeriod: current.periodo,
    previousPeriod: previous.periodo,
    metrics: [...ids].sort().map((metricId) => ({
      metricId,
      atual: currentById.get(metricId) ?? null,
      anterior: previousById.get(metricId) ?? null,
    })),
  });
}
