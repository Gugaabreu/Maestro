import { fireEvent, render, screen } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import * as dashboards from '../../services/dashboards';
import { dashboardFixture } from '../../test/fixtures/dashboard';
import { useAuthStore } from '../../store/authStore';
import { ManagerDashboard } from './ManagerDashboard';

vi.mock('../../components/layout/AppShell', () => ({
  AppShell: ({ children }: { children: React.ReactNode }) => <>{children}</>,
}));
vi.mock('../../services/dashboards');

describe('ManagerDashboard', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    const dashboard = dashboardFixture({ metrics: dashboardFixture().metrics.map((metric) => metric.metricId === 'MET-01'
      ? { ...metric, atual: { ...metric.atual!, valor: 45 } } : metric) });
    vi.mocked(dashboards.getManagerDashboard).mockResolvedValue(dashboard);
    useAuthStore.setState({
      token: 'token', initialized: true,
      user: {
        id: 'MANAGER-1', name: 'Gestor', role: 'MANAGER', accessRole: 'MANAGER',
        company: { id: 'COMP-1', name: 'Empresa' },
      },
    });
  });

  it('consulta somente a rota do gestor e propaga o período selecionado', async () => {
    render(<ManagerDashboard />);

    expect(await screen.findByText(/45 chamadas/)).toBeInTheDocument();
    expect(dashboards.getManagerDashboard).toHaveBeenCalledWith({ period: 'BIMONTHLY' }, expect.any(AbortSignal));
    expect(screen.queryByLabelText('Departamento (opcional)')).not.toBeInTheDocument();

    fireEvent.change(screen.getByLabelText('Período'), { target: { value: 'SEMESTERLY' } });
    expect(dashboards.getManagerDashboard).toHaveBeenLastCalledWith(
      { period: 'SEMESTERLY' }, expect.any(AbortSignal),
    );
    const pathArguments = vi.mocked(dashboards.getManagerDashboard).mock.calls;
    expect(JSON.stringify(pathArguments)).not.toMatch(/companyId|departmentId|employeeId|userId/i);
  });
});
