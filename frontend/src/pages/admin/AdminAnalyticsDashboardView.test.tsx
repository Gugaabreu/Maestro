import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import * as dashboards from '../../services/dashboards';
import * as budget from '../../services/budgetSeries';
import * as policy from '../../services/policyTokenSeries';
import * as adoption from '../../services/adoptionDepartments';
import * as history from '../../services/adoptionHistory';
import * as departments from '../../services/departments';
import { useAuthStore } from '../../store/authStore';
import { dashboardFixture } from '../../test/fixtures/dashboard';
import { AdminAnalyticsDashboard } from './AdminAnalyticsDashboard';
import { useAnalysisFilters } from '../../store/analysisFilters';

vi.mock('../../components/layout/AppShell', () => ({ AppShell: ({ children }: { children: React.ReactNode }) => <>{children}</> }));
vi.mock('../../services/dashboards');
vi.mock('../../services/budgetSeries');
vi.mock('../../services/policyTokenSeries');
vi.mock('../../services/adoptionDepartments');
vi.mock('../../services/adoptionHistory');
vi.mock('../../services/departments');

describe('visão histórica do dashboard', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    useAnalysisFilters.getState().clear();
    useAuthStore.setState({ token: 'token', initialized: true,
      user: { id: 'ADMIN-1', name: 'Admin', role: 'ADMIN', accessRole: 'TENANT_ADMIN', company: { id: 'EMP-1', name: 'Empresa' } } });
    vi.mocked(dashboards.getAdminDashboard).mockResolvedValue(dashboardFixture());
    vi.mocked(dashboards.getAdminDashboardFilterOptions).mockResolvedValue({ tools: [] });
    vi.mocked(departments.listDepartments).mockResolvedValue({ itens: [], total: 0, pagina: 0, tamanho: 100, totalPaginas: 0 });
    vi.mocked(budget.getBudgetSeries).mockResolvedValue([]);
    vi.mocked(policy.getPolicyTokenSeries).mockResolvedValue([]);
    vi.mocked(adoption.getDepartmentAdoption).mockResolvedValue([]);
    vi.mocked(history.getAdoptionHistory).mockResolvedValue({ historicoDisponivel: false,
      inicioHistoricoConfiavel: '2026-11-07T12:00:00', inicioAnterior: '2025-11-01T00:00:00',
      inicioAtual: '2026-05-01T00:00:00', fimAtual: '2026-11-01T00:00:00', departamentos: [] });
  });

  it('troca de bolhas para histórico e explica a falta de dados antigos', async () => {
    render(<AdminAnalyticsDashboard />);
    fireEvent.click(screen.getByRole('tab', { name: 'Histórica' }));
    expect(await screen.findByText('Histórico ainda indisponível para estes períodos.')).toBeInTheDocument();
    expect(history.getAdoptionHistory).toHaveBeenCalledWith('EMP-1', expect.any(String), 6, '', '', expect.any(AbortSignal));
  });

  it('mostra a comparação anterior e escolhida quando o histórico é confiável', async () => {
    vi.mocked(history.getAdoptionHistory).mockResolvedValue({ historicoDisponivel: true,
      inicioHistoricoConfiavel: '2026-05-01T00:00:00', inicioAnterior: '2026-06-01T00:00:00',
      inicioAtual: '2026-09-01T00:00:00', fimAtual: '2026-12-01T00:00:00',
      departamentos: [{ departamentoId: 'DEP-1', departamentoNome: 'Dados', percentualAnterior: 50,
        percentualAtual: 75, ativosAnterior: 4, ativosAtual: 4 }] });
    render(<AdminAnalyticsDashboard />);
    fireEvent.click(screen.getByRole('tab', { name: 'Histórica' }));
    expect(await screen.findByText('50% → 75%')).toBeInTheDocument();
    expect(screen.getByRole('img', { name: 'Dados: anterior 50%, escolhido 75%' })).toBeInTheDocument();
  });

  it('aplica os filtros compartilhados de uso sem atribuir orçamento ao departamento', async () => {
    useAnalysisFilters.getState().setReferenceMonth('2026-08');
    useAnalysisFilters.getState().setMonths(3);
    useAnalysisFilters.getState().setDepartmentId('DEP-1');
    render(<AdminAnalyticsDashboard />);
    await waitFor(() => expect(adoption.getDepartmentAdoption).toHaveBeenCalledWith('EMP-1',
      '2026-06', '2026-08', 'DEP-1', '', expect.any(AbortSignal)));
    expect(policy.getPolicyTokenSeries).toHaveBeenCalledWith('EMP-1',
      '2026-06', '2026-08', 'DEP-1', '', expect.any(AbortSignal));
    expect(screen.getByText('Empresa inteira · filtros de departamento e ferramenta não se aplicam')).toBeInTheDocument();
    expect(budget.getBudgetSeries).toHaveBeenLastCalledWith('EMP-1',
      '2026-06', '2026-08', expect.any(AbortSignal));
  });
});
