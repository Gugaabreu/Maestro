import { fireEvent, render, screen } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import * as dashboards from '../../services/dashboards';
import * as people from '../../services/people';
import { dashboardFixture } from '../../test/fixtures/dashboard';
import { useAuthStore } from '../../store/authStore';
import { AdminDashboard } from './AdminDashboard';

vi.mock('../../components/layout/AppShell', () => ({
  AppShell: ({ children }: { children: React.ReactNode }) => <>{children}</>,
}));
vi.mock('../../services/dashboards');
vi.mock('../../services/people');

describe('AdminDashboard', () => {
  beforeEach(() => {
    vi.clearAllMocks();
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

    render(<AdminDashboard />);

    const selector = await screen.findByLabelText('Empresa');
    fireEvent.change(selector, { target: { value: 'COMP-2' } });
    expect(await screen.findByRole('heading', { name: 'Empresa Dois' })).toBeInTheDocument();
    expect(dashboards.getPlatformAdminDashboard).toHaveBeenCalledWith(
      { period: 'BIMONTHLY', companyId: 'COMP-2' }, expect.any(AbortSignal),
    );
    expect(dashboards.getAdminDashboard).not.toHaveBeenCalled();
  });

  it('consulta o dashboard da própria empresa para o tenant admin', async () => {
    const dashboard = dashboardFixture({ metrics: dashboardFixture().metrics.map((metric) => metric.metricId === 'MET-01'
      ? { ...metric, atual: { ...metric.atual!, valor: 20 } } : metric) });
    vi.mocked(dashboards.getAdminDashboard).mockResolvedValue(dashboard);
    useAuthStore.setState({
      token: 'token', initialized: true,
      user: { id: 'ADMIN-1', name: 'Admin Empresa', role: 'ADMIN', accessRole: 'TENANT_ADMIN', company: { id: 'COMP-1', name: 'Empresa' } },
    });

    render(<AdminDashboard />);

    expect(await screen.findByText(/20 chamadas/)).toBeInTheDocument();
    expect(dashboards.getAdminDashboard).toHaveBeenCalledWith({ period: 'BIMONTHLY' }, expect.any(AbortSignal));
  });
});
