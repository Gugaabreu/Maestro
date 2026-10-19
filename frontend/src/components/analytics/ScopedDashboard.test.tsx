import { act, cleanup, fireEvent, render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { ApiError } from '../../services/api';
import type { DashboardData, DashboardPeriod } from '../../services/dashboards';
import { ScopedDashboard } from './ScopedDashboard';

const dashboard: DashboardData = {
  period: 'BIMONTHLY',
  currentPeriod: { label: 'Período atual', from: '2026-08-01', to: '2026-09-30' },
  previousPeriod: { label: 'Período anterior', from: '2026-06-01', to: '2026-07-31' },
  metrics: {
    aiCalls: { value: 120, previousValue: 100, status: 'AVAILABLE', coveragePercent: 100 },
    tokensPerCall: { value: 500, previousValue: 520, status: 'AVAILABLE', coveragePercent: 95 },
    successRate: { value: 98, previousValue: 96, status: 'AVAILABLE', coveragePercent: 100 },
  },
};

function renderDashboard(load: (period: DashboardPeriod, signal?: AbortSignal) => Promise<DashboardData>) {
  render(
    <ScopedDashboard
      eyebrow="Indicadores"
      title="Visão do departamento"
      description="Descrição"
      scopeLabel="Escopo da sessão"
      load={load}
    />,
  );
}

describe('ScopedDashboard', () => {
  it('renderiza dados reais e envia o período selecionado à consulta', async () => {
    const load = vi.fn().mockResolvedValue(dashboard);
    renderDashboard(load);

    expect(await screen.findByText('120')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Trimestre' }));

    expect(load).toHaveBeenLastCalledWith('QUARTERLY', expect.any(AbortSignal));
    expect(await screen.findByText(/comparação: Período anterior/)).toBeInTheDocument();
  });

  it('diferencia ausência de dados de zero válido', async () => {
    const load = vi.fn().mockResolvedValue({
      ...dashboard,
      metrics: {
        ...dashboard.metrics,
        aiCalls: { value: 0, previousValue: 0, status: 'AVAILABLE', coveragePercent: 100 },
        successRate: { value: null, previousValue: null, status: 'NO_DATA', coveragePercent: 0 },
      },
    });
    renderDashboard(load);

    expect(await screen.findByText('0')).toBeInTheDocument();
    expect(screen.getByText('Sem dados')).toBeInTheDocument();
    expect(screen.getByText('Fonte sem registros no período')).toBeInTheDocument();
  });

  it('trata acesso negado sem manter dados anteriores nem oferecer repetição', async () => {
    const load = vi.fn().mockRejectedValue(new ApiError('Negado', 403));
    renderDashboard(load);

    expect(await screen.findByRole('alert')).toHaveTextContent('Acesso negado');
    expect(screen.getByRole('alert')).toHaveTextContent('não possui acesso');
    expect(screen.queryByRole('button', { name: /Tentar novamente/ })).not.toBeInTheDocument();
    expect(screen.queryByText('120')).not.toBeInTheDocument();
  });

  it('trata sessão expirada e filtro inválido como erros sem repetição automática', async () => {
    const load = vi.fn().mockRejectedValueOnce(new ApiError('Sessão expirada.', 401));
    renderDashboard(load);

    expect(await screen.findByRole('alert')).toHaveTextContent('Sessão expirada');
    expect(screen.queryByRole('button', { name: /Tentar novamente/ })).not.toBeInTheDocument();

    cleanup();
    const invalidLoad = vi.fn().mockRejectedValue(new ApiError('Período inválido.', 400));
    renderDashboard(invalidLoad);
    expect(await screen.findByRole('alert')).toHaveTextContent('Filtro inválido');
    expect(screen.getByRole('alert')).toHaveTextContent('Período inválido.');
  });

  it('mostra carregamento enquanto a consulta ainda está pendente', async () => {
    let resolveDashboard!: (value: DashboardData) => void;
    const load = vi.fn().mockReturnValue(new Promise<DashboardData>((resolve) => { resolveDashboard = resolve; }));
    renderDashboard(load);

    expect(screen.getByRole('status')).toHaveTextContent('Carregando indicadores');
    await act(async () => resolveDashboard(dashboard));
    expect(await screen.findByText('120')).toBeInTheDocument();
  });

  it('permite repetir uma consulta quando o serviço está indisponível', async () => {
    const load = vi.fn()
      .mockRejectedValueOnce(new ApiError('Serviço indisponível', 503))
      .mockResolvedValueOnce(dashboard);
    renderDashboard(load);

    fireEvent.click(await screen.findByRole('button', { name: /Tentar novamente/ }));
    expect(await screen.findByText('120')).toBeInTheDocument();
  });

  it('cancela a repetição anterior ao trocar o período e não sobrescreve o resultado novo', async () => {
    let resolveRetry!: (value: DashboardData) => void;
    const retryResult = new Promise<DashboardData>((resolve) => { resolveRetry = resolve; });
    const quarterlyDashboard: DashboardData = {
      ...dashboard,
      period: 'QUARTERLY',
      metrics: { ...dashboard.metrics, aiCalls: { ...dashboard.metrics.aiCalls, value: 300 } },
    };
    const load = vi.fn()
      .mockRejectedValueOnce(new ApiError('Serviço indisponível', 503))
      .mockReturnValueOnce(retryResult)
      .mockResolvedValueOnce(quarterlyDashboard);
    renderDashboard(load);

    fireEvent.click(await screen.findByRole('button', { name: /Tentar novamente/ }));
    fireEvent.click(screen.getByRole('button', { name: 'Trimestre' }));
    expect(await screen.findByText('300')).toBeInTheDocument();

    await act(async () => resolveRetry(dashboard));
    expect(screen.getByText('300')).toBeInTheDocument();
    expect(screen.queryByText('120')).not.toBeInTheDocument();
    expect(vi.mocked(load).mock.calls[1][1]?.aborted).toBe(true);
  });
});
