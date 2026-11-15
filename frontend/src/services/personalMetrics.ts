import { apiRequest } from './api';
import type { MetricSnapshot } from './dashboards';

export type PersonalMetricsRange = { inicio: string; fim: string };

type PersonalMetricsResponse = {
  formulaVersion: string;
  periodo: { inicioInclusivo: string; fimExclusivo: string };
  metricas: MetricSnapshot[];
};

// O mês de fim é exclusivo no endpoint de métricas pessoais.
export function getPersonalMetrics(companyId: string, range: PersonalMetricsRange, signal?: AbortSignal) {
  const query = new URLSearchParams({
    inicio: `${range.inicio}-01T00:00:00`,
    fim: `${range.fim}-01T00:00:00`,
  });
  return apiRequest<PersonalMetricsResponse>(
    `/api/v1/empresas/${encodeURIComponent(companyId)}/metricas/meu-uso?${query}`,
    { signal },
  );
}
