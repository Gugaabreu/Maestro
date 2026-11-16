import { act, cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ApiError } from '../../services/api';
import * as dashboardCsv from '../../services/dashboardCsv';
import type { DashboardData, DashboardFilters } from '../../services/dashboards';
import { dashboardFixture } from '../../test/fixtures/dashboard';
import { ScopedDashboard } from './ScopedDashboard';

const dashboard = dashboardFixture();

afterEach(() => vi.restoreAllMocks());

function renderDashboard(load: (filters: DashboardFilters, signal?: AbortSignal) => Promise<DashboardData>) {
  render(<ScopedDashboard eyebrow="Indicadores" title="Visão do departamento" description="Descrição"
    scopeLabel="Escopo da sessão" load={load}
    loadFilterOptions={vi.fn().mockResolvedValue({ tools: [{ id: 'TOOL-1', name: 'Ferramenta Um', provider: 'Fornecedor' }] })}
    departmentOptions={[{ id: 'DEP-1', name: 'Produto' }]}
    exportContext={{ view: 'Dashboard de teste', scope: 'Escopo da sessão', companyId: 'COMP-1', companyName: 'Empresa' }} />);
}

describe('ScopedDashboard', () => {
  it('renderiza dados reais e envia o período selecionado à consulta', async () => {
    const load = vi.fn().mockResolvedValue(dashboard);
    renderDashboard(load);
    expect(await screen.findByText(/120 chamadas/)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Baixar indicadores em CSV' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Sinais objetivos de atenção' })).toBeInTheDocument();
    expect(screen.getByText('Regra: Aviso a partir de 70% e crítico a partir de 90%.')).toBeInTheDocument();
    expect(screen.getByText(/20% — dentro do limite esperado/)).toBeInTheDocument();
    expect(screen.getByText('Regra: Sinalizar quando a taxa ou o volume for maior que zero.')).toBeInTheDocument();
    expect(screen.getAllByText(/Aumento de 1 ponto percentual em relação ao período anterior/)).toHaveLength(5);
    expect(screen.getByText(/não recomendam ações/)).toBeInTheDocument();
    fireEvent.change(screen.getByLabelText('Período'), { target: { value: 'QUARTERLY' } });
    expect(load).toHaveBeenLastCalledWith({ period: 'QUARTERLY' }, expect.any(AbortSignal));
    expect(await screen.findByText(/comparação: 01\/06\/2026 a 31\/07\/2026/)).toBeInTheDocument();
  });

  it('envia filtro de departamento e deixa a autorização para o backend', async () => {
    const load = vi.fn().mockResolvedValue(dashboard);
    renderDashboard(load);
    await screen.findByText(/120 chamadas/);
    fireEvent.change(screen.getByLabelText('Departamento'), { target: { value: 'DEP-1' } });
    await waitFor(() => expect(load).toHaveBeenLastCalledWith(
      { period: 'BIMONTHLY', departmentId: 'DEP-1' }, expect.any(AbortSignal),
    ));
  });

  it('oferece somente ferramentas do catálogo autorizado e aplica o recorte em toda a visão', async () => {
    const load = vi.fn().mockResolvedValue(dashboard);
    renderDashboard(load);
    const tool = await screen.findByLabelText('Ferramenta de IA');
    expect(screen.getByRole('option', { name: 'Ferramenta Um · Fornecedor' })).toBeInTheDocument();
    fireEvent.change(tool, { target: { value: 'TOOL-1' } });
    await waitFor(() => expect(load).toHaveBeenLastCalledWith(
      { period: 'BIMONTHLY', toolId: 'TOOL-1' }, expect.any(AbortSignal),
    ));
  });

  it('preserva o departamento aplicado e a origem ao exportar', async () => {
    const download = vi.spyOn(dashboardCsv, 'downloadDashboardCsv').mockImplementation(() => undefined);
    const load = vi.fn().mockResolvedValue(dashboard);
    renderDashboard(load);
    await screen.findByText(/120 chamadas/);
    fireEvent.change(screen.getByLabelText('Departamento'), { target: { value: 'DEP-1' } });
    fireEvent.change(await screen.findByLabelText('Ferramenta de IA'), { target: { value: 'TOOL-1' } });
    await waitFor(() => expect(load).toHaveBeenLastCalledWith(
      { period: 'BIMONTHLY', departmentId: 'DEP-1', toolId: 'TOOL-1' }, expect.any(AbortSignal),
    ));
    fireEvent.click(await screen.findByRole('button', { name: 'Baixar indicadores em CSV' }));

    expect(download).toHaveBeenCalledWith(dashboard, {
      view: 'Dashboard de teste',
      scope: 'Escopo da sessão',
      companyId: 'COMP-1',
      companyName: 'Empresa',
      departmentId: 'DEP-1',
      departmentName: 'Produto',
      toolId: 'TOOL-1',
      toolName: 'Ferramenta Um',
    });
  });

  it('diferencia ausência de fonte de zero válido', async () => {
    const withUnavailable = dashboardFixture({ metrics: dashboard.metrics.map((metric) => metric.metricId === 'MET-04'
      ? { ...metric, atual: { ...metric.atual!, valor: null, status: 'INCONCLUSIVO' as const, cobertura: { ...metric.atual!.cobertura, total: 0, comDadosObrigatorios: 0, percentual: null } } }
      : metric).map((metric) => metric.metricId === 'MET-01'
        ? { ...metric, atual: { ...metric.atual!, valor: 0 } }
        : metric) });
    const load = vi.fn().mockResolvedValue(withUnavailable);
    renderDashboard(load);
    const callsCard = (await screen.findByRole('heading', { name: 'Chamadas de IA' })).closest('article');
    expect(callsCard).toHaveTextContent('0 chamadas');
    expect(screen.getByText('Inconclusivo')).toBeInTheDocument();
    expect(screen.getByText(/Sem registros válidos suficientes neste período/)).toBeInTheDocument();
    expect(screen.getByText(/0 de 0 registros com dados obrigatórios/)).toBeInTheDocument();
  });

  it('apresenta uma fonte ausente como sinal desconhecido com a regra visível', async () => {
    const withoutSecurityMetric = dashboardFixture({ metrics: dashboard.metrics.filter((metric) => metric.metricId !== 'MET-10') });
    const load = vi.fn().mockResolvedValue(withoutSecurityMetric);
    renderDashboard(load);
    expect(await screen.findByText('Indicador indisponível neste período')).toBeInTheDocument();
    expect(screen.getByText('Regra: Sinalizar quando o indicador for maior que zero.')).toBeInTheDocument();
    expect(screen.getByText('Cobertura indisponível')).toBeInTheDocument();
  });

  it('trata acesso negado sem manter dados nem oferecer repetição', async () => {
    const load = vi.fn().mockRejectedValue(new ApiError('Negado', 403));
    renderDashboard(load);
    expect(await screen.findByRole('alert')).toHaveTextContent('Acesso negado');
    expect(screen.queryByRole('button', { name: /Tentar novamente/ })).not.toBeInTheDocument();
    expect(screen.queryByText(/120 chamadas/)).not.toBeInTheDocument();
  });

  it('trata sessão expirada e filtro inválido sem repetição', async () => {
    const load = vi.fn().mockRejectedValueOnce(new ApiError('Sessão expirada.', 401));
    renderDashboard(load);
    expect(await screen.findByRole('alert')).toHaveTextContent('Sessão expirada');
    cleanup();
    const invalidLoad = vi.fn().mockRejectedValue(new ApiError('Período inválido.', 400));
    renderDashboard(invalidLoad);
    expect(await screen.findByRole('alert')).toHaveTextContent('Filtro inválido');
  });

  it('mostra carregamento enquanto a consulta está pendente', async () => {
    let resolveDashboard!: (value: DashboardData) => void;
    const load = vi.fn().mockReturnValue(new Promise<DashboardData>((resolve) => { resolveDashboard = resolve; }));
    renderDashboard(load);
    expect(screen.getByRole('status')).toHaveTextContent('Carregando indicadores');
    await act(async () => resolveDashboard(dashboard));
    expect(await screen.findByText(/120 chamadas/)).toBeInTheDocument();
  });

  it('permite repetir uma consulta quando o serviço está indisponível', async () => {
    const load = vi.fn().mockRejectedValueOnce(new ApiError('Serviço indisponível', 503)).mockResolvedValueOnce(dashboard);
    renderDashboard(load);
    fireEvent.click(await screen.findByRole('button', { name: /Tentar novamente/ }));
    expect(await screen.findByText(/120 chamadas/)).toBeInTheDocument();
  });

  it('cancela a repetição anterior ao trocar o período', async () => {
    let resolveRetry!: (value: DashboardData) => void;
    const retryResult = new Promise<DashboardData>((resolve) => { resolveRetry = resolve; });
    const quarter = dashboardFixture({ period: 'QUARTERLY', metrics: dashboard.metrics.map((metric) => metric.metricId === 'MET-01'
      ? { ...metric, atual: { ...metric.atual!, valor: 300 } } : metric) });
    const load = vi.fn().mockRejectedValueOnce(new ApiError('Serviço indisponível', 503)).mockReturnValueOnce(retryResult).mockResolvedValueOnce(quarter);
    renderDashboard(load);
    fireEvent.click(await screen.findByRole('button', { name: /Tentar novamente/ }));
    fireEvent.change(screen.getByLabelText('Período'), { target: { value: 'QUARTERLY' } });
    expect(await screen.findByText(/300 chamadas/)).toBeInTheDocument();
    await act(async () => resolveRetry(dashboard));
    expect(screen.getByText(/300 chamadas/)).toBeInTheDocument();
    expect(screen.queryByText(/120 chamadas/)).not.toBeInTheDocument();
    expect(vi.mocked(load).mock.calls[1][1]?.aborted).toBe(true);
  });
});
