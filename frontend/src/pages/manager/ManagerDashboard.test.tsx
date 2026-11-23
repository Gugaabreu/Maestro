import { act, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import * as dashboards from '../../services/dashboards';
import { efetivarOfertasContextuais } from '../../services/aprendizado';
import * as ranking from '../../services/ranking';
import { dashboardFixture } from '../../test/fixtures/dashboard';
import { useAuthStore } from '../../store/authStore';
import { useManagerFilters } from '../../store/managerFilters';
import { ManagerDashboard } from './ManagerDashboard';

vi.mock('../../components/layout/AppShell', () => ({
  AppShell: ({ children }: { children: React.ReactNode }) => <>{children}</>,
}));
vi.mock('../../services/dashboards');
vi.mock('../../services/ranking');
vi.mock('../../services/aprendizado');

describe('ManagerDashboard', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(efetivarOfertasContextuais).mockResolvedValue({ ofertas: [], catalogo: [] });
    useManagerFilters.getState().clear();
    const dashboard = dashboardFixture({ metrics: dashboardFixture().metrics.map((metric) => metric.metricId === 'MET-01'
      ? { ...metric, atual: { ...metric.atual!, valor: 45 } } : metric) });
    vi.mocked(dashboards.getManagerDashboard).mockResolvedValue(dashboard);
    vi.mocked(dashboards.getManagerDashboardFilterOptions).mockResolvedValue({ tools: [] });
    vi.mocked(ranking.getManagerRanking).mockResolvedValue({
      formulaVersion: 'ranking-v2-zscore-1',
      periodo: { inicioInclusivo: '2026-08-01T00:00:00', fimExclusivo: '2026-10-01T00:00:00' },
      pesos: { met03: 3, met04: 3, met09: 3, configurado: false },
      metricas: [], quantidadePosicoes: 1, colaboradores: [],
    });
    useAuthStore.setState({
      token: 'token', initialized: true,
      user: {
        id: 'MANAGER-1', name: 'Gestor', role: 'MANAGER', accessRole: 'MANAGER',
        company: { id: 'COMP-1', name: 'Empresa' },
        department: { id: 'DEP-1', name: 'Dados e Analytics' },
      },
    });
  });

  it('consulta somente a rota do gestor e propaga o período selecionado', async () => {
    render(<MemoryRouter><ManagerDashboard /></MemoryRouter>);

    expect(await screen.findByRole('heading', { name: 'Segurança e utilidade' })).toBeInTheDocument();
    expect(screen.getByText('O departamento Dados e Analytics em perspectiva')).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Olá, Gestor' })).toBeInTheDocument();
    expect(screen.getByText(/Os indicadores abaixo representam o departamento/)).toBeInTheDocument();
    expect(screen.getByRole('region', { name: 'Indicadores da equipe' })).toHaveTextContent('Tokens estimados');
    expect(dashboards.getManagerDashboard).toHaveBeenCalledWith({ period: 'QUARTERLY', referenceMonth: useManagerFilters.getState().referenceMonth }, expect.any(AbortSignal));
    expect(screen.queryByLabelText('Departamento')).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Aprender com o Maestro' })).toBeInTheDocument();
    expect(efetivarOfertasContextuais).toHaveBeenCalledWith({
      tela: 'PAINEL_GESTOR', from: '2026-08-01', to: '2026-10-01',
    }, expect.any(AbortSignal));
    vi.mocked(dashboards.getManagerDashboard).mockResolvedValueOnce(dashboardFixture({
      currentPeriod: { from: '2025-11-01T00:00:00', to: '2026-05-01T00:00:00', label: '01/11/2025 a 30/04/2026' },
    }));
    act(() => { useManagerFilters.getState().setReferenceMonth('2026-04'); useManagerFilters.getState().setMonths(6); });
    await waitFor(() => expect(dashboards.getManagerDashboard).toHaveBeenLastCalledWith(
      { period: 'SEMESTERLY', referenceMonth: '2026-04' }, expect.any(AbortSignal),
    ));
    expect(ranking.getManagerRanking).toHaveBeenLastCalledWith('SEMESTERLY', expect.any(AbortSignal), '2026-04');
    await waitFor(() => expect(efetivarOfertasContextuais).toHaveBeenLastCalledWith({
      tela: 'PAINEL_GESTOR', from: '2025-11-01', to: '2026-05-01',
    }, expect.any(AbortSignal)));
    const pathArguments = vi.mocked(dashboards.getManagerDashboard).mock.calls;
    expect(JSON.stringify(pathArguments)).not.toMatch(/companyId|departmentId|employeeId|userId/i);
  });

  it('aguarda o resultado do painel antes de consultar ofertas contextuais', () => {
    vi.mocked(dashboards.getManagerDashboard).mockImplementationOnce(() => new Promise(() => undefined));
    render(<MemoryRouter><ManagerDashboard /></MemoryRouter>);

    expect(screen.queryByRole('button', { name: 'Aprender com o Maestro' })).not.toBeInTheDocument();
    expect(efetivarOfertasContextuais).not.toHaveBeenCalled();
  });
});
