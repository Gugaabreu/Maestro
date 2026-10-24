import type { DashboardData, MetricSnapshot } from '../../services/dashboards';

const metricIds = Array.from({ length: 10 }, (_, index) => `MET-${String(index + 1).padStart(2, '0')}`);

function snapshot(metricId: string, value: number | null, unit: string): MetricSnapshot {
  return {
    metricId,
    valor: value,
    unidade: unit,
    status: value === null ? 'INCONCLUSIVO' : 'CONCLUSIVO',
    cobertura: {
      total: value === null ? 0 : 10,
      comDadosObrigatorios: value === null ? 0 : 10,
      percentual: value === null ? null : 100,
      completa: value !== null,
      observacao: value === null ? 'Fonte sem registros.' : null,
    },
  };
}

export function dashboardFixture(overrides: Partial<DashboardData> = {}): DashboardData {
  const values: Array<[number | null, string]> = [
    [120, 'CHAMADAS'], [75, 'PERCENTUAL'], [500, 'TOKENS_POR_CHAMADA'], [98, 'PERCENTUAL'],
    [120, 'USD'], [1, 'USD_POR_CHAMADA'], [20, 'PERCENTUAL'], [5, 'PERCENTUAL_CUSTO_SEM_MODELO'],
    [2, 'PERCENTUAL'], [1, 'EVENTOS_POR_10000_CHAMADAS'],
  ];
  const metrics = values.map(([value, unit], index) => {
    const metricId = metricIds[index];
    return {
      metricId,
      atual: snapshot(metricId, value, unit),
      anterior: snapshot(metricId, typeof value === 'number' ? value - 1 : null, unit),
    };
  });

  return {
    period: 'BIMONTHLY',
    formulaVersion: '1.0-rc6',
    previousFormulaVersion: '1.0-rc6',
    currentPeriod: { from: '2026-08-01T00:00:00', to: '2026-10-01T00:00:00', label: '01/08/2026 a 30/09/2026' },
    previousPeriod: { from: '2026-06-01T00:00:00', to: '2026-08-01T00:00:00', label: '01/06/2026 a 31/07/2026' },
    metrics,
    ...overrides,
  };
}

export function dashboardApiResponse() {
  const dashboard = dashboardFixture();
  return {
    ...dashboard,
    currentPeriod: { inicioInclusivo: dashboard.currentPeriod.from, fimExclusivo: dashboard.currentPeriod.to },
    previousPeriod: { inicioInclusivo: dashboard.previousPeriod.from, fimExclusivo: dashboard.previousPeriod.to },
  };
}
