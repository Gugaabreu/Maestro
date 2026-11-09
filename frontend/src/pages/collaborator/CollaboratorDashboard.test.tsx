import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { useAuthStore } from '../../store/authStore';
import { ApiError } from '../../services/api';
import { getAiUsageProfile } from '../../services/aiProfiles';
import type { DashboardData } from '../../services/dashboards';
import * as dashboardService from '../../services/dashboards';
import { dashboardFixture } from '../../test/fixtures/dashboard';
import { CollaboratorDashboard } from './CollaboratorDashboard';

vi.mock('../../components/layout/AppShell', () => ({ AppShell: ({ children }: { children: React.ReactNode }) => <>{children}</> }));
vi.mock('../../services/dashboards');
vi.mock('../../services/aiProfiles', () => ({ getAiUsageProfile: vi.fn() }));

const indicadores = () => screen.findByRole('region', { name: 'Indicadores pessoais' }).then(within);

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
    vi.mocked(dashboardService.getCollaboratorDashboardFilterOptions).mockResolvedValue({ tools: [] });
    useAuthStore.setState({ token: 'access-token', initialized: true,
      user: { id: 'USER-101', name: 'Ana Pessoa', role: 'COLLABORATOR', company: { id: 'COMP-1', name: 'Empresa' } } });
  });

  it('monta o perfil somente com MET-01, MET-03 e MET-04 e sem avaliação pessoal', async () => {
    render(<CollaboratorDashboard />);
    expect(await screen.findByRole('heading', { name: 'Olá, Ana' })).toBeInTheDocument();
    const painel = await indicadores();
    expect(painel.getByText('Chamadas de IA')).toBeInTheDocument();
    expect(painel.getByText('284')).toBeInTheDocument();
    expect(painel.getByText('510 tokens/chamada')).toBeInTheDocument();
    expect(painel.getByText('96,8%')).toBeInTheDocument();
    expect(screen.queryByText('Adoção de IA')).not.toBeInTheDocument();
    expect(screen.queryByText('Custo total')).not.toBeInTheDocument();
    expect(screen.queryByText('Custo por chamada')).not.toBeInTheDocument();
    expect(screen.queryByText('Orçamento consumido')).not.toBeInTheDocument();
    expect(screen.queryByText('Custo sem modelo')).not.toBeInTheDocument();
    expect(screen.queryByText('Uso fora da política')).not.toBeInTheDocument();
    expect(screen.queryByText('Eventos de segurança')).not.toBeInTheDocument();
    expect(painel.getByText('+165 em relação ao anterior')).toBeInTheDocument();
    expect(painel.getByText('+11 em relação ao anterior')).toBeInTheDocument();
    expect(painel.getByText('−0,2 p.p. em relação ao anterior')).toBeInTheDocument();
    expect(screen.getByText(/a mudança descreve o uso e não é uma nota de desempenho/i)).toBeInTheDocument();
    expect(screen.queryByText(/AI Credits|missões|competente|produtivo/i)).not.toBeInTheDocument();
  });

  it('troca o período enviado e não inclui id de funcionário', async () => {
    render(<CollaboratorDashboard />);
    await indicadores();
    fireEvent.change(screen.getByLabelText('Período'), { target: { value: 'QUARTERLY' } });
    expect(dashboardService.getCollaboratorDashboard).toHaveBeenLastCalledWith({ period: 'QUARTERLY' }, expect.any(AbortSignal));
    expect(JSON.stringify(vi.mocked(dashboardService.getCollaboratorDashboard).mock.calls)).not.toMatch(/USER-101|employeeId|companyId/i);
  });

  it('mantém um estado de carregamento enquanto o BFF não responde', () => {
    vi.mocked(dashboardService.getCollaboratorDashboard).mockImplementation(() => new Promise(() => undefined));
    render(<CollaboratorDashboard />);
    expect(screen.getByRole('status')).toHaveTextContent('Carregando indicadores');
    expect(screen.queryByText('Chamadas de IA')).not.toBeInTheDocument();
  });

  it('recalcula a narrativa quando o período e os dados da API mudam', async () => {
    const quarterly = dashboardFixture({
      period: 'QUARTERLY',
      metrics: dashboard.metrics.map((metric) => metric.metricId === 'MET-01'
        ? { ...metric, atual: { ...metric.atual!, valor: 50 }, anterior: { ...metric.anterior!, valor: 80 } }
        : metric),
    });
    vi.mocked(dashboardService.getCollaboratorDashboard)
      .mockResolvedValueOnce(dashboard)
      .mockResolvedValueOnce(quarterly);

    render(<CollaboratorDashboard />);
    expect((await indicadores()).getByText('+165 em relação ao anterior')).toBeInTheDocument();
    fireEvent.change(screen.getByLabelText('Período'), { target: { value: 'QUARTERLY' } });
    expect(await screen.findByRole('img', { name: 'Chamadas de IA: anterior 80, atual 50' })).toBeInTheDocument();
    expect((await indicadores()).getByText('−30 em relação ao anterior')).toBeInTheDocument();
    await waitFor(() => expect(dashboardService.getCollaboratorDashboard).toHaveBeenLastCalledWith(
      { period: 'QUARTERLY' }, expect.any(AbortSignal),
    ));
  });

  it('diferencia zero válido, ausência de dados e resultado inconclusivo', async () => {
    const states = dashboardFixture({ metrics: dashboard.metrics.map((metric) => {
      if (metric.metricId === 'MET-01') {
        return { ...metric, atual: { ...metric.atual!, valor: 0 } };
      }
      if (metric.metricId === 'MET-03') {
        return { ...metric, atual: { ...metric.atual!, valor: null, status: 'INCONCLUSIVO' as const,
          cobertura: { ...metric.atual!.cobertura, total: 0, comDadosObrigatorios: 0, percentual: null } } };
      }
      if (metric.metricId === 'MET-04') {
        return { ...metric, atual: { ...metric.atual!, valor: null, status: 'INCONCLUSIVO' as const,
          cobertura: { ...metric.atual!.cobertura, total: 10, comDadosObrigatorios: 5, percentual: 50, observacao: 'Cobertura parcial.' } } };
      }
      return metric;
    }) });
    vi.mocked(dashboardService.getCollaboratorDashboard).mockResolvedValue(states);
    render(<CollaboratorDashboard />);
    const painel = await indicadores();
    expect(painel.getByText('0')).toBeInTheDocument();
    expect(painel.getByText('Sem dados no período')).toBeInTheDocument();
    expect(painel.getByText('Resultado inconclusivo')).toBeInTheDocument();
    expect(screen.queryByText('0%')).not.toBeInTheDocument();
  });

  it('identifica uma métrica atual ausente sem reutilizar o valor anterior', async () => {
    const missingCurrent = dashboardFixture({ metrics: dashboard.metrics.map((metric) => metric.metricId === 'MET-03'
      ? { ...metric, atual: null }
      : metric) });
    vi.mocked(dashboardService.getCollaboratorDashboard).mockResolvedValue(missingCurrent);
    render(<CollaboratorDashboard />);
    expect((await indicadores()).getByText('Dado ausente')).toBeInTheDocument();
    expect(screen.getByRole('img', { name: 'Tokens por chamada: anterior 499 tokens/chamada, atual —' })).toBeInTheDocument();
  });

  it('mostra falha de carregamento e permite tentar novamente', async () => {
    vi.mocked(dashboardService.getCollaboratorDashboard).mockRejectedValueOnce(new Error('API indisponível')).mockResolvedValueOnce(dashboard);
    render(<CollaboratorDashboard />);
    expect(await screen.findByRole('alert')).toHaveTextContent('O serviço está indisponível. Tente novamente.');
    fireEvent.click(screen.getByRole('button', { name: /Tentar novamente/ }));
    expect((await indicadores()).getByText('284')).toBeInTheDocument();
  });

  it('mantém os indicadores disponíveis quando a inferência falha', async () => {
    vi.mocked(getAiUsageProfile).mockRejectedValueOnce(new Error('Inferência indisponível'));
    const user = useAuthStore.getState().user!;
    useAuthStore.setState({ user: { ...user, company: { id: 'C01', name: 'Demonstração' } } });
    render(<CollaboratorDashboard />);
    expect(await screen.findByText('Perfil de uso indisponível para esta janela.')).toBeInTheDocument();
    expect((await indicadores()).getByText('284')).toBeInTheDocument();
  });

  it('não mantém dados nem oferece repetição quando o backend nega acesso', async () => {
    vi.mocked(dashboardService.getCollaboratorDashboard).mockRejectedValue(new ApiError('Negado', 403));
    render(<CollaboratorDashboard />);
    expect(await screen.findByRole('alert')).toHaveTextContent('Acesso negado');
    expect(screen.queryByRole('button', { name: /Tentar novamente/ })).not.toBeInTheDocument();
    expect(screen.queryByRole('region', { name: 'Indicadores pessoais' })).not.toBeInTheDocument();
  });
});
