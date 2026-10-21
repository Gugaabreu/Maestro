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

  it('treats exactly 100 percent of budget as within the limit and above 100 as a signal', () => {
    const fixture = dashboardFixture();
    const atLimit = { ...fixture, metrics: fixture.metrics.map((metric) => metric.metricId === 'MET-07'
      ? { ...metric, atual: { ...metric.atual!, valor: 100 } } : metric) };
    const aboveLimit = { ...fixture, metrics: fixture.metrics.map((metric) => metric.metricId === 'MET-07'
      ? { ...metric, atual: { ...metric.atual!, valor: 100.01 } } : metric) };
    expect(deriveDashboardRiskSignals(atLimit)[0].state).toBe('clear');
    expect(deriveDashboardRiskSignals(aboveLimit)[0].state).toBe('risk');
  });

  it('marks an absent or inconclusive metric as unknown instead of clear', () => {
    const fixture = dashboardFixture();
    const unavailable = { ...fixture, metrics: fixture.metrics.filter((metric) => metric.metricId !== 'MET-10') };
    const inconclusive = { ...fixture, metrics: fixture.metrics.map((metric) => metric.metricId === 'MET-10'
      ? { ...metric, atual: { ...metric.atual!, valor: null, status: 'INCONCLUSIVO' as const } } : metric) };
    expect(deriveDashboardRiskSignals(unavailable)[2]).toMatchObject({ state: 'unknown', result: 'Indicador não retornado pela API' });
    expect(deriveDashboardRiskSignals(inconclusive)[2]).toMatchObject({ state: 'unknown', result: 'Resultado inconclusivo neste período' });
  });

  it('reports percentage metric changes in percentage points without labeling them as risk', () => {
    const metric = dashboardFixture().metrics.find(({ metricId }) => metricId === 'MET-04')!;
    expect(deriveMetricTrend(metric)).toMatchObject({ available: true, direction: 'increase', text: expect.stringContaining('1 p.p.') });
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
});
