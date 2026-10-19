import { fireEvent, render, screen } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import * as dashboards from '../../services/dashboards';
import { useAuthStore } from '../../store/authStore';
import { ManagerDashboard } from './ManagerDashboard';

vi.mock('../../components/layout/AppShell', () => ({
  AppShell: ({ children }: { children: React.ReactNode }) => <>{children}</>,
}));
vi.mock('../../services/dashboards');

describe('ManagerDashboard', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(dashboards.getManagerDashboard).mockResolvedValue({
      period: 'BIMONTHLY',
      currentPeriod: { label: 'Atual', from: '2026-08-01', to: '2026-09-30' },
      previousPeriod: { label: 'Anterior', from: '2026-06-01', to: '2026-07-31' },
      metrics: {
        aiCalls: { value: 45, previousValue: 40, status: 'AVAILABLE', coveragePercent: 100 },
        tokensPerCall: { value: 410, previousValue: 420, status: 'AVAILABLE', coveragePercent: 100 },
        successRate: { value: 96, previousValue: 95, status: 'AVAILABLE', coveragePercent: 100 },
      },
    });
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

    expect(await screen.findByText('45')).toBeInTheDocument();
    expect(dashboards.getManagerDashboard).toHaveBeenCalledWith(
      { period: 'BIMONTHLY' }, expect.any(AbortSignal),
    );

    fireEvent.click(screen.getByRole('button', { name: 'Semestre' }));
    expect(dashboards.getManagerDashboard).toHaveBeenLastCalledWith(
      { period: 'SEMESTERLY' }, expect.any(AbortSignal),
    );
    const pathArguments = vi.mocked(dashboards.getManagerDashboard).mock.calls;
    expect(JSON.stringify(pathArguments)).not.toMatch(/companyId|departmentId|employeeId|userId/i);
  });
});
