import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import * as dashboards from '../../services/dashboards';
import { efetivarOfertasContextuais } from '../../services/aprendizado';
import * as people from '../../services/people';
import * as ranking from '../../services/ranking';
import * as departments from '../../services/departments';
import { dashboardFixture } from '../../test/fixtures/dashboard';
import { useAuthStore } from '../../store/authStore';
import { usePlatformCompanyStore } from '../../store/platformCompanyStore';
import { useAnalysisFilters } from '../../store/analysisFilters';
import { AdminDashboard } from './AdminDashboard';

vi.mock('../../components/layout/AppShell', () => ({
  AppShell: ({ children }: { children: React.ReactNode }) => <>{children}</>,
}));
vi.mock('../../services/dashboards');
vi.mock('../../services/people');
vi.mock('../../services/ranking');
vi.mock('../../services/departments');
vi.mock('../../services/aprendizado');

describe('AdminDashboard', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(efetivarOfertasContextuais).mockResolvedValue({ ofertas: [], catalogo: [] });
    usePlatformCompanyStore.getState().clearCompany();
    useAnalysisFilters.getState().clear();
    vi.mocked(dashboards.getAdminDashboardFilterOptions).mockResolvedValue({ tools: [] });
    vi.mocked(departments.listDepartments).mockResolvedValue({ itens: [{ id: 'DEP-1', nome: 'Produto', empresaId: 'COMP-1', empresaNome: 'Empresa', gerenteId: null, gerenteNome: null, gerenteEmail: null, colaboradoresAtivos: 3, ativo: true }], total: 1, pagina: 0, tamanho: 100, totalPaginas: 1 });
    vi.mocked(dashboards.getPlatformAdminDashboardFilterOptions).mockResolvedValue({ tools: [] });
  });

  it('permite ao administrador da plataforma selecionar qualquer empresa autorizada e consultar pelo BFF privilegiado', async () => {
    vi.mocked(people.getPeopleCatalogs).mockResolvedValue({
      empresas: [
        { id: 'COMP-1', nome: 'Empresa Um', empresaId: 'COMP-1' },
        { id: 'COMP-2', nome: 'Empresa Dois', empresaId: 'COMP-2' },
      ], departamentos: [], cargos: [],
    });
    vi.mocked(dashboards.getPlatformAdminDashboard).mockResolvedValue(dashboardFixture());
    useAuthStore.setState({
      token: 'token', initialized: true,
      user: { id: 'PLATFORM-1', name: 'Admin Plataforma', role: 'ADMIN', accessRole: 'PLATFORM_ADMIN', company: null },
    });

    render(<MemoryRouter><AdminDashboard /></MemoryRouter>);

    const selector = await screen.findByLabelText('Empresa');
    fireEvent.change(selector, { target: { value: 'COMP-2' } });
    expect(await screen.findByRole('heading', { name: 'Empresa Dois' })).toBeInTheDocument();
    expect(usePlatformCompanyStore.getState().selectedCompany).toEqual({ id: 'COMP-2', name: 'Empresa Dois' });
    expect(dashboards.getPlatformAdminDashboard).toHaveBeenCalledWith(
      { period: 'BIMONTHLY', companyId: 'COMP-2' }, expect.any(AbortSignal),
    );
    expect(dashboards.getAdminDashboard).not.toHaveBeenCalled();
    expect(screen.queryByRole('button', { name: 'Aprender com o Maestro' })).not.toBeInTheDocument();
    expect(efetivarOfertasContextuais).not.toHaveBeenCalled();
  });

  it('consulta o dashboard da própria empresa para o tenant admin', async () => {
    const dashboard = dashboardFixture();
    vi.mocked(dashboards.getAdminDashboard).mockResolvedValue(dashboard);
    vi.mocked(people.getPeopleCatalogs).mockResolvedValue({
      empresas: [{ id: 'COMP-1', nome: 'Empresa', empresaId: 'COMP-1' }],
      departamentos: [{ id: 'DEP-1', nome: 'Produto', empresaId: 'COMP-1' }], cargos: [],
    });
    vi.mocked(ranking.getCompanyAdminRanking).mockResolvedValue({
      formulaVersion: 'ranking-v2-zscore-1',
      periodo: { inicioInclusivo: '2026-08-01T00:00:00', fimExclusivo: '2026-10-01T00:00:00' },
      pesos: { met03: 3, met04: 3, met09: 3, configurado: false },
      metricas: [], quantidadePosicoes: 1, colaboradores: [],
    });
    useAuthStore.setState({
      token: 'token', initialized: true,
      user: { id: 'ADMIN-1', name: 'Admin Empresa', role: 'ADMIN', accessRole: 'TENANT_ADMIN', company: { id: 'COMP-1', name: 'Empresa' } },
    });

    render(<MemoryRouter><AdminDashboard /></MemoryRouter>);

    expect(await screen.findByText('75%')).toBeInTheDocument();
    expect(efetivarOfertasContextuais).toHaveBeenCalledWith({ tela: 'PAINEL_ADMIN' }, expect.any(AbortSignal));
    fireEvent.click(screen.getByRole('button', { name: 'Aprender com o Maestro' }));
    expect(screen.getByRole('link', { name: 'Ver catálogo e histórico' }))
      .toHaveAttribute('href', '/admin/aprendizado');
    expect(screen.getByText('Adoção de IA')).toBeInTheDocument();
    expect(screen.getByText(/· empresa inteira/)).toBeInTheDocument();
    expect(screen.queryByText('Custo sem modelo')).not.toBeInTheDocument();
    expect(dashboards.getAdminDashboard).toHaveBeenCalledWith({ period: 'SEMESTERLY', referenceMonth: useAnalysisFilters.getState().referenceMonth }, expect.any(AbortSignal));
    expect(await screen.findByRole('heading', { name: 'Colaboradores em destaque' })).toBeInTheDocument();
    expect(ranking.getCompanyAdminRanking).not.toHaveBeenCalled();
    useAnalysisFilters.getState().setReferenceMonth('2026-07');
    useAnalysisFilters.getState().setDepartmentId('DEP-1');
    await waitFor(() => expect(dashboards.getAdminDashboard).toHaveBeenCalledWith(
      { period: 'SEMESTERLY', referenceMonth: '2026-07', departmentId: 'DEP-1' }, expect.any(AbortSignal),
    ));
    await waitFor(() => expect(ranking.getCompanyAdminRanking).toHaveBeenCalledWith(
      'SEMESTERLY', 'DEP-1', expect.any(AbortSignal), '2026-07',
    ));
    expect(await screen.findByText(/· Produto/)).toBeInTheDocument();
    expect(screen.queryByText(/· empresa inteira/)).not.toBeInTheDocument();
  });
});
