import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { useAuthStore } from '../../store/authStore';
import { useCollaboratorFilters } from '../../store/collaboratorFilters';
import { ApiError } from '../../services/api';
import type { DashboardData } from '../../services/dashboards';
import { efetivarOfertasContextuais } from '../../services/aprendizado';
import * as dashboardService from '../../services/dashboards';
import { dashboardFixture } from '../../test/fixtures/dashboard';
import { CollaboratorDashboard } from './CollaboratorDashboard';

vi.mock('../../components/layout/AppShell', () => ({ AppShell: ({ children }: { children: React.ReactNode }) => <>{children}</> }));
vi.mock('../../services/dashboards');
vi.mock('../../services/aprendizado');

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
    vi.mocked(efetivarOfertasContextuais).mockResolvedValue({ ofertas: [], catalogo: [] });
    useCollaboratorFilters.setState({ scope: 'COMP-1:USER-101', referenceMonth: '2026-10', months: 2 });
    vi.mocked(dashboardService.getCollaboratorDashboard).mockResolvedValue(dashboard);
    vi.mocked(dashboardService.getCollaboratorDashboardFilterOptions).mockResolvedValue({ tools: [] });
    useAuthStore.setState({ token: 'access-token', initialized: true,
      user: { id: 'USER-101', name: 'Ana Pessoa', role: 'COLLABORATOR', company: { id: 'COMP-1', name: 'Empresa' } } });
  });

  it('monta o perfil somente com MET-01, MET-03 e MET-04 e sem avaliação pessoal', async () => {
    render(<CollaboratorDashboard />);
    expect(await screen.findByRole('heading', { name: 'Olá, Ana' })).toBeInTheDocument();
    const mascotes = screen.getAllByRole('button', { name: 'Aprender com o Maestro' });
    expect(mascotes).toHaveLength(1);
    expect(efetivarOfertasContextuais).toHaveBeenCalledWith({ tela: 'PAINEL_COLABORADOR' }, expect.any(AbortSignal));
    fireEvent.click(mascotes[0]);
    expect(screen.getByRole('link', { name: 'Ver catálogo e histórico' })).toHaveAttribute('href', '/colaborador/aprendizado');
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
    expect(screen.queryByText('Chamadas fora das regras de uso')).not.toBeInTheDocument();
    expect(screen.queryByText('Alertas de segurança')).not.toBeInTheDocument();
    expect(painel.getByText('+165 em relação ao anterior')).toBeInTheDocument();
    expect(painel.getByText('+11 em relação ao anterior')).toBeInTheDocument();
    expect(painel.getByText('−0,2 pontos percentuais em relação ao anterior')).toBeInTheDocument();
    expect(screen.queryByText('O que mudou ao longo do tempo?')).not.toBeInTheDocument();
    expect(screen.queryByText('Meu perfil de uso de IA')).not.toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Quer ver como você tem usado IA?' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Ver meu perfil de uso' })).toHaveAttribute('href', '/colaborador/perfil-de-uso');
    expect(screen.queryByText(/AI Credits|missões|competente|produtivo/i)).not.toBeInTheDocument();
  });

  it('troca o período enviado e não inclui id de funcionário', async () => {
    render(<CollaboratorDashboard />);
    await indicadores();
    useCollaboratorFilters.getState().setMonths(3);
    await waitFor(() => expect(dashboardService.getCollaboratorDashboard).toHaveBeenLastCalledWith({ period: 'QUARTERLY', referenceMonth: '2026-10' }, expect.any(AbortSignal)));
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
    useCollaboratorFilters.getState().setMonths(3);
    expect((await indicadores()).getByText('50')).toBeInTheDocument();
    expect((await indicadores()).getByText('−30 em relação ao anterior')).toBeInTheDocument();
    await waitFor(() => expect(dashboardService.getCollaboratorDashboard).toHaveBeenLastCalledWith(
      { period: 'QUARTERLY', referenceMonth: '2026-10' }, expect.any(AbortSignal),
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
    expect(screen.queryByText('O que mudou ao longo do tempo?')).not.toBeInTheDocument();
  });

  it('mostra falha de carregamento e permite tentar novamente', async () => {
    vi.mocked(dashboardService.getCollaboratorDashboard).mockRejectedValueOnce(new Error('API indisponível')).mockResolvedValueOnce(dashboard);
    render(<CollaboratorDashboard />);
    expect(await screen.findByRole('alert')).toHaveTextContent('O serviço está indisponível. Tente novamente.');
    fireEvent.click(screen.getByRole('button', { name: /Tentar novamente/ }));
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
