import { fireEvent, render, screen } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { useAuthStore } from '../../store/authStore';
import { ApiError } from '../../services/api';
import type { DashboardData } from '../../services/dashboards';
import * as dashboardService from '../../services/dashboards';
import { CollaboratorDashboard } from './CollaboratorDashboard';

vi.mock('../../components/layout/AppShell', () => ({
  AppShell: ({ children }: { children: React.ReactNode }) => <>{children}</>,
}));
vi.mock('../../services/dashboards');

const dashboard: DashboardData = {
  period: 'BIMONTHLY',
  currentPeriod: { label: '01 ago – 30 set 2026', from: '2026-08-01', to: '2026-09-30' },
  previousPeriod: { label: '01 jun – 31 jul 2026', from: '2026-06-01', to: '2026-07-31' },
  metrics: {
    aiCalls: { value: 284, previousValue: 241, status: 'AVAILABLE', coveragePercent: 100 },
    tokensPerCall: { value: 510, previousValue: 547, status: 'AVAILABLE', coveragePercent: 98 },
    successRate: { value: 96.8, previousValue: 94.9, status: 'AVAILABLE', coveragePercent: 100 },
  },
};

describe('CollaboratorDashboard', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(dashboardService.getCollaboratorDashboard).mockResolvedValue(dashboard);
    useAuthStore.setState({
      token: 'access-token', initialized: true,
      user: { id: 'USER-101', name: 'Ana Pessoa', role: 'COLLABORATOR', company: { id: 'COMP-1', name: 'Empresa' } },
    });
  });

  it('mostra os indicadores acordados e compara com o período anterior', async () => {
    render(<CollaboratorDashboard />);

    expect(await screen.findByRole('heading', { name: 'Olá, Ana' })).toBeInTheDocument();
    expect(await screen.findByText('Chamadas de IA')).toBeInTheDocument();
    expect(screen.getByText('284')).toBeInTheDocument();
    expect(screen.getByText('510')).toBeInTheDocument();
    expect(screen.getByText('96,8%')).toBeInTheDocument();
    expect(screen.getByText(/comparação: 01 jun – 31 jul 2026/)).toBeInTheDocument();
    expect(screen.getByText('Visão privada do seu perfil')).toBeInTheDocument();
    expect(screen.queryByText(/AI Credits|Maturity Score|recomendações|missões/i)).not.toBeInTheDocument();
  });

  it('troca o período da consulta sem enviar um id de funcionário', async () => {
    render(<CollaboratorDashboard />);

    await screen.findByText('Chamadas de IA');
    fireEvent.click(screen.getByRole('button', { name: /Trimestre/ }));

    expect(await screen.findByText('96,8%')).toBeInTheDocument();
    expect(dashboardService.getCollaboratorDashboard).toHaveBeenLastCalledWith(
      { period: 'QUARTERLY' }, expect.any(AbortSignal),
    );
    expect(dashboardService.getCollaboratorDashboard).not.toHaveBeenCalledWith(
      expect.anything(), expect.anything(), 'USER-101',
    );
  });

  it('mostra ausência de dados como indisponível, sem exibir zero fabricado', async () => {
    vi.mocked(dashboardService.getCollaboratorDashboard).mockResolvedValue({
      ...dashboard,
      metrics: {
        ...dashboard.metrics,
        successRate: { value: null, previousValue: null, status: 'NO_DATA', coveragePercent: 0 },
      },
    });

    render(<CollaboratorDashboard />);

    expect(await screen.findByText('Sem dados')).toBeInTheDocument();
    expect(screen.getByText('Sem dados suficientes para comparar')).toBeInTheDocument();
    expect(screen.queryByText('0,0%')).not.toBeInTheDocument();
  });

  it('mostra falha de carregamento e permite tentar novamente', async () => {
    vi.mocked(dashboardService.getCollaboratorDashboard)
      .mockRejectedValueOnce(new Error('API indisponível'))
      .mockResolvedValueOnce(dashboard);

    render(<CollaboratorDashboard />);

    expect(await screen.findByRole('alert')).toHaveTextContent('API indisponível');
    fireEvent.click(screen.getByRole('button', { name: /Tentar novamente/ }));
    expect(await screen.findByText('284')).toBeInTheDocument();
  });

  it('não mantém dados nem oferece repetição quando o backend nega acesso', async () => {
    vi.mocked(dashboardService.getCollaboratorDashboard).mockRejectedValue(new ApiError('Negado', 403));

    render(<CollaboratorDashboard />);

    expect(await screen.findByRole('alert')).toHaveTextContent('Acesso negado');
    expect(screen.queryByRole('button', { name: /Tentar novamente/ })).not.toBeInTheDocument();
    expect(screen.queryByText('284')).not.toBeInTheDocument();
  });
});
