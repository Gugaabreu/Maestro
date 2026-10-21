import { fireEvent, render, screen } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { useAuthStore } from '../../store/authStore';
import { ApiError } from '../../services/api';
import type { DashboardData } from '../../services/dashboards';
import * as dashboardService from '../../services/dashboards';
import { dashboardFixture } from '../../test/fixtures/dashboard';
import { CollaboratorDashboard } from './CollaboratorDashboard';

vi.mock('../../components/layout/AppShell', () => ({ AppShell: ({ children }: { children: React.ReactNode }) => <>{children}</> }));
vi.mock('../../services/dashboards');

const dashboard: DashboardData = dashboardFixture({ metrics: dashboardFixture().metrics.map((metric) => {
  if (metric.metricId === 'MET-01') return { ...metric, atual: { ...metric.atual!, valor: 284 } };
  if (metric.metricId === 'MET-03') return { ...metric, atual: { ...metric.atual!, valor: 510 } };
  if (metric.metricId === 'MET-04') return { ...metric, atual: { ...metric.atual!, valor: 96.8 } };
  return metric;
}) });

describe('CollaboratorDashboard', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(dashboardService.getCollaboratorDashboard).mockResolvedValue(dashboard);
    useAuthStore.setState({ token: 'access-token', initialized: true,
      user: { id: 'USER-101', name: 'Ana Pessoa', role: 'COLLABORATOR', company: { id: 'COMP-1', name: 'Empresa' } } });
  });

  it('mostra indicadores da API, inclui os MET e compara os dois períodos', async () => {
    render(<CollaboratorDashboard />);
    expect(await screen.findByRole('heading', { name: 'Olá, Ana' })).toBeInTheDocument();
    expect(await screen.findByText('Chamadas de IA')).toBeInTheDocument();
    expect(screen.getByText(/284 chamadas/)).toBeInTheDocument();
    expect(screen.getByText(/510 tokens\/chamada/)).toBeInTheDocument();
    expect(screen.getByText('96,8%')).toBeInTheDocument();
    expect(screen.queryByText('Adoção de IA')).not.toBeInTheDocument();
    expect(screen.queryByText('Custo total')).not.toBeInTheDocument();
    expect(screen.queryByText('Custo por chamada')).not.toBeInTheDocument();
    expect(screen.queryByText('Orçamento consumido')).not.toBeInTheDocument();
    expect(screen.queryByText('Custo sem modelo')).not.toBeInTheDocument();
    expect(screen.queryByText('Uso fora da política')).not.toBeInTheDocument();
    expect(screen.queryByText('Eventos de segurança')).not.toBeInTheDocument();
    expect(screen.getByText(/comparação: 01\/06\/2026 a 31\/07\/2026/)).toBeInTheDocument();
    expect(screen.getByText('Visão privada do seu perfil')).toBeInTheDocument();
    expect(screen.queryByText('segredo')).not.toBeInTheDocument();
  });

  it('troca o período enviado e não inclui id de funcionário', async () => {
    render(<CollaboratorDashboard />);
    await screen.findByText('Chamadas de IA');
    fireEvent.change(screen.getByLabelText('Período'), { target: { value: 'QUARTERLY' } });
    expect(dashboardService.getCollaboratorDashboard).toHaveBeenLastCalledWith({ period: 'QUARTERLY' }, expect.any(AbortSignal));
    expect(JSON.stringify(vi.mocked(dashboardService.getCollaboratorDashboard).mock.calls)).not.toMatch(/USER-101|employeeId|companyId/i);
  });

  it('mostra fonte sem registros como indisponível sem fabricar zero', async () => {
    const noSource = dashboardFixture({ metrics: dashboard.metrics.map((metric) => metric.metricId === 'MET-04'
      ? { ...metric, atual: { ...metric.atual!, valor: null, status: 'INCONCLUSIVO' as const, cobertura: { ...metric.atual!.cobertura, total: 0, comDadosObrigatorios: 0, percentual: null } } }
      : metric) });
    vi.mocked(dashboardService.getCollaboratorDashboard).mockResolvedValue(noSource);
    render(<CollaboratorDashboard />);
    expect(await screen.findByText('Inconclusivo')).toBeInTheDocument();
    expect(screen.getByText(/Sem registros válidos suficientes neste período/)).toBeInTheDocument();
    expect(screen.queryByText('0%')).not.toBeInTheDocument();
  });

  it('mostra falha de carregamento e permite tentar novamente', async () => {
    vi.mocked(dashboardService.getCollaboratorDashboard).mockRejectedValueOnce(new Error('API indisponível')).mockResolvedValueOnce(dashboard);
    render(<CollaboratorDashboard />);
    expect(await screen.findByRole('alert')).toHaveTextContent('API indisponível');
    fireEvent.click(screen.getByRole('button', { name: /Tentar novamente/ }));
    expect(await screen.findByText(/284 chamadas/)).toBeInTheDocument();
  });

  it('não mantém dados nem oferece repetição quando o backend nega acesso', async () => {
    vi.mocked(dashboardService.getCollaboratorDashboard).mockRejectedValue(new ApiError('Negado', 403));
    render(<CollaboratorDashboard />);
    expect(await screen.findByRole('alert')).toHaveTextContent('Acesso negado');
    expect(screen.queryByRole('button', { name: /Tentar novamente/ })).not.toBeInTheDocument();
    expect(screen.queryByText(/284 chamadas/)).not.toBeInTheDocument();
  });
});
