import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { dashboardFixture } from '../../test/fixtures/dashboard';
import { DashboardMetricGrid } from './DashboardMetricGrid';

describe('DashboardMetricGrid', () => {
  it('apresenta variação entre períodos nas unidades corretas', () => {
    render(<DashboardMetricGrid data={dashboardFixture()} showTrends />);

    const callsCard = screen.getByRole('heading', { name: 'Chamadas de IA' }).closest('article');
    expect(callsCard).toHaveTextContent(/Aumento de 1 chamadas/);
    expect(screen.getAllByText(/Aumento de 1 p\.p\./).length).toBeGreaterThan(0);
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
});
