import { describe, expect, it } from 'vitest';
import { dashboardFixture } from '../../test/fixtures/dashboard';
import { deriveDashboardRiskSignals, deriveMetricTrend } from './dashboardInsights';

describe('dashboard insights', () => {
  it('applies the three approved risk rules and includes the source coverage', () => {
    const signals = deriveDashboardRiskSignals(dashboardFixture());
    expect(signals.map(({ metricId, state }) => [metricId, state])).toEqual([
      ['MET-07', 'clear'], ['MET-09', 'risk'], ['MET-10', 'risk'],
    ]);
    expect(signals[1].coverage).toBe('Cobertura 100%');
    expect(signals[1].rule).toContain('maior que zero');
  });

  it.each([
    [0, 'clear'],
    [69.99, 'clear'],
    [70, 'warning'],
    [89.99, 'warning'],
    [90, 'critical'],
    [100, 'critical'],
    [100.01, 'critical'],
  ] as const)('classifies budget usage of %s%% as %s', (value, expectedState) => {
    const fixture = dashboardFixture();
    const withBudgetUsage = { ...fixture, metrics: fixture.metrics.map((metric) => metric.metricId === 'MET-07'
      ? { ...metric, atual: { ...metric.atual!, valor: value } } : metric) };
    expect(deriveDashboardRiskSignals(withBudgetUsage)[0].state).toBe(expectedState);
  });

  it('marks an absent or inconclusive metric as unknown instead of clear', () => {
    const fixture = dashboardFixture();
    const unavailable = { ...fixture, metrics: fixture.metrics.filter((metric) => metric.metricId !== 'MET-10') };
    const inconclusive = { ...fixture, metrics: fixture.metrics.map((metric) => metric.metricId === 'MET-10'
      ? { ...metric, atual: { ...metric.atual!, valor: null, status: 'INCONCLUSIVO' as const } } : metric) };
    expect(deriveDashboardRiskSignals(unavailable)[2]).toMatchObject({ state: 'unknown', result: 'Indicador indisponível neste período' });
    expect(deriveDashboardRiskSignals(inconclusive)[2]).toMatchObject({ state: 'unknown', result: 'Resultado inconclusivo neste período' });
  });

  it('does not present a negative metric as a safe result', () => {
    const fixture = dashboardFixture();
    const invalid = { ...fixture, metrics: fixture.metrics.map((metric) => metric.metricId === 'MET-09'
      ? { ...metric, atual: { ...metric.atual!, valor: -1 } } : metric) };
    expect(deriveDashboardRiskSignals(invalid)[1]).toMatchObject({ state: 'unknown', result: 'Não foi possível apresentar este valor' });
  });

  it('reports percentage metric changes in percentage points without labeling them as risk', () => {
    const metric = dashboardFixture().metrics.find(({ metricId }) => metricId === 'MET-04')!;
    expect(deriveMetricTrend(metric)).toMatchObject({ available: true, direction: 'increase', text: expect.stringContaining('1 ponto percentual') });
  });

  it('does not calculate a relative change from a zero baseline', () => {
    const metric = dashboardFixture().metrics.find(({ metricId }) => metricId === 'MET-01')!;
    const trend = deriveMetricTrend({ ...metric, anterior: { ...metric.anterior!, valor: 0 } });
    expect(trend.text).toContain('base anterior igual a zero');
    expect(trend.text).not.toContain('(Infinity%)');
  });

  it('does not compare periods when a value is inconclusive or units differ', () => {
    const metric = dashboardFixture().metrics.find(({ metricId }) => metricId === 'MET-04')!;
    expect(deriveMetricTrend({ ...metric, atual: { ...metric.atual!, valor: null, status: 'INCONCLUSIVO' } }).available).toBe(false);
    expect(deriveMetricTrend({ ...metric, anterior: { ...metric.anterior!, unidade: 'CHAMADAS' } }).available).toBe(false);
  });

  it('does not compare periods calculated with different formula versions', () => {
    const metric = dashboardFixture().metrics.find(({ metricId }) => metricId === 'MET-01')!;
    expect(deriveMetricTrend(metric, '1.0-rc6', '1.0-rc5').available).toBe(false);
  });
});
