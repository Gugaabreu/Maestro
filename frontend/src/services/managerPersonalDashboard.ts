import { parseDashboardData, type DashboardData, type DashboardPeriod } from './dashboards';
import { getPersonalMetrics, type PersonalMetricsRange } from './personalMetrics';

export async function getManagerPersonalDashboard(
  companyId: string,
  period: DashboardPeriod,
  currentRange: PersonalMetricsRange,
  previousRange: PersonalMetricsRange,
  signal?: AbortSignal,
): Promise<DashboardData> {
  const [current, previous] = await Promise.all([
    getPersonalMetrics(companyId, currentRange, signal),
    getPersonalMetrics(companyId, previousRange, signal),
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
