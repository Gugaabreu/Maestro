import { render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import * as dashboards from '../../services/dashboards';
import * as budget from '../../services/budgetSeries';
import * as policy from '../../services/policyTokenSeries';
import * as adoption from '../../services/adoptionDepartments';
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
vi.mock('../../services/departments');

describe('dashboard de análises do administrador', () => {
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
  });

  it('mostra apenas a adoção atual por departamento', async () => {
    vi.mocked(adoption.getDepartmentAdoption).mockResolvedValue([{ departamentoId: 'DEP-1',
      departamentoNome: 'Dados', colaboradoresAtivos: 4, colaboradoresComUso: 3, percentual: 75 }]);
    render(<AdminAnalyticsDashboard />);
    expect(await screen.findByRole('img', { name: 'Dados: 75%' })).toBeInTheDocument();
    expect(screen.queryByRole('tab', { name: 'Histórica' })).not.toBeInTheDocument();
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
