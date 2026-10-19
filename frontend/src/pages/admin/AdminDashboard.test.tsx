import { render, screen } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import * as dashboards from '../../services/dashboards';
import { useAuthStore } from '../../store/authStore';
import { AdminDashboard } from './AdminDashboard';

vi.mock('../../components/layout/AppShell', () => ({
  AppShell: ({ children }: { children: React.ReactNode }) => <>{children}</>,
}));
vi.mock('../../services/dashboards');

describe('AdminDashboard', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('não reutiliza a rota da empresa para o administrador da plataforma', () => {
    useAuthStore.setState({
      token: 'token', initialized: true,
      user: { id: 'PLATFORM-1', name: 'Admin Plataforma', role: 'ADMIN', accessRole: 'PLATFORM_ADMIN', company: null },
    });

    render(<AdminDashboard />);

    expect(screen.getByText('Selecione uma empresa pelo fluxo privilegiado')).toBeInTheDocument();
    expect(dashboards.getAdminDashboard).not.toHaveBeenCalled();
  });

  it('consulta o dashboard da própria empresa para o tenant admin', async () => {
    vi.mocked(dashboards.getAdminDashboard).mockResolvedValue({
      period: 'BIMONTHLY',
      currentPeriod: { label: 'Atual', from: '2026-08-01', to: '2026-09-30' },
      previousPeriod: { label: 'Anterior', from: '2026-06-01', to: '2026-07-31' },
      metrics: {
        aiCalls: { value: 20, previousValue: 15, status: 'AVAILABLE', coveragePercent: 100 },
        tokensPerCall: { value: 400, previousValue: 420, status: 'AVAILABLE', coveragePercent: 100 },
        successRate: { value: 97, previousValue: 96, status: 'AVAILABLE', coveragePercent: 100 },
      },
    });
    useAuthStore.setState({
      token: 'token', initialized: true,
      user: { id: 'ADMIN-1', name: 'Admin Empresa', role: 'ADMIN', accessRole: 'TENANT_ADMIN', company: { id: 'COMP-1', name: 'Empresa' } },
    });

    render(<AdminDashboard />);

    expect(await screen.findByText('20')).toBeInTheDocument();
    expect(dashboards.getAdminDashboard).toHaveBeenCalledWith({ period: 'BIMONTHLY' }, expect.any(AbortSignal));
  });
});
