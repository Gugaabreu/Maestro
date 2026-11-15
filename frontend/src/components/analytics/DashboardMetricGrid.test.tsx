import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { dashboardFixture } from '../../test/fixtures/dashboard';
import { DashboardMetricGrid } from './DashboardMetricGrid';

describe('DashboardMetricGrid', () => {
  it('apresenta variação entre períodos nas unidades corretas', () => {
    render(<DashboardMetricGrid data={dashboardFixture()} showTrends />);

    const callsCard = screen.getByRole('heading', { name: 'Chamadas de IA' }).closest('article');
    expect(callsCard).toHaveTextContent(/Aumento de 1 chamadas/);
    expect(screen.getAllByText(/Aumento de 1 ponto percentual/).length).toBeGreaterThan(0);
  });

  it('não calcula variação quando um dos períodos é inconclusivo', () => {
    const dashboard = dashboardFixture({
      metrics: dashboardFixture().metrics.map((metric) => metric.metricId === 'MET-01'
        ? { ...metric, anterior: { ...metric.anterior!, status: 'INCONCLUSIVO' as const, valor: null } }
        : metric),
    });

    render(<DashboardMetricGrid data={dashboard} showTrends />);

    const callsCard = screen.getByRole('heading', { name: 'Chamadas de IA' }).closest('article');
    expect(callsCard).toHaveTextContent('Variação indisponível: um dos períodos não tem dados comparáveis.');
  });

  it('não compara períodos calculados por versões diferentes da fórmula', () => {
    render(<DashboardMetricGrid data={dashboardFixture({ previousFormulaVersion: '1.0-rc5' })} showTrends />);

    const callsCard = screen.getByRole('heading', { name: 'Chamadas de IA' }).closest('article');
    expect(callsCard).toHaveTextContent('Variação indisponível: um dos períodos não tem dados comparáveis.');
  });

  it('distingue zero valido, indicador inconclusivo e metrica ausente', () => {
    const fixture = dashboardFixture();
    const metrics = fixture.metrics
      .filter((metric) => metric.metricId !== 'MET-03')
      .map((metric) => {
        if (metric.metricId === 'MET-01') {
          return {
            ...metric,
            atual: {
              ...metric.atual!, valor: 0, status: 'CONCLUSIVO' as const,
              cobertura: { ...metric.atual!.cobertura, total: 1, comDadosObrigatorios: 1, percentual: 100, completa: true },
            },
          };
        }
        if (metric.metricId === 'MET-02') {
          return {
            ...metric,
            atual: {
              ...metric.atual!, valor: null, status: 'INCONCLUSIVO' as const,
              cobertura: {
                ...metric.atual!.cobertura, total: 0, comDadosObrigatorios: 0,
                percentual: null, completa: false, observacao: 'Fonte sem registros no período.',
              },
            },
          };
        }
        return metric;
      });

    render(<DashboardMetricGrid data={dashboardFixture({ metrics })} />);

    const zero = screen.getByRole('heading', { name: 'Chamadas de IA' }).closest('article');
    const inconclusive = screen.getByRole('heading', { name: 'Adoção de IA' }).closest('article');
    expect(zero).toHaveTextContent('0 chamadas');
    expect(zero).not.toHaveTextContent('Inconclusivo');
    expect(inconclusive).toHaveTextContent('Inconclusivo');
    expect(inconclusive).toHaveTextContent('Sem registros válidos suficientes neste período.');
    const absent = screen.getByRole('heading', { name: 'Tokens por chamada' }).closest('article');
    expect(absent).toHaveTextContent('Não retornado');
    expect(absent).not.toHaveTextContent('0 tokens/chamada');
  });
});
