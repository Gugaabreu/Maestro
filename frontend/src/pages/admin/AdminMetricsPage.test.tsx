import { fireEvent, render, screen, within } from '@testing-library/react';
import { beforeEach, expect, it, vi } from 'vitest';
import * as dashboards from '../../services/dashboards';
import { dashboardFixture } from '../../test/fixtures/dashboard';
import { useAnalysisFilters } from '../../store/analysisFilters';
import { useAuthStore } from '../../store/authStore';
import { AdminMetricsPage } from './AdminMetricsPage';

vi.mock('../../components/layout/AppShell', () => ({ AppShell: ({ children }: { children: React.ReactNode }) => <>{children}</> }));
vi.mock('../../services/dashboards');

beforeEach(() => {
  vi.clearAllMocks();
  useAuthStore.setState({ token: 'token', initialized: true, user: { id: 'ADMIN-1', name: 'Admin', role: 'ADMIN', accessRole: 'TENANT_ADMIN', company: { id: 'COMP-1', name: 'Empresa' } } });
  vi.mocked(dashboards.getAdminDashboard).mockResolvedValue(dashboardFixture());
  useAnalysisFilters.setState({ companyId: 'COMP-1', referenceMonth: '2026-09', months: 2, departmentId: '' });
});

it('organiza indicadores reais por decisão e mantém MET-08 fora da nova tela', async () => {
  render(<AdminMetricsPage />);
  expect((await screen.findAllByText('75%')).length).toBeGreaterThan(0);
  expect(screen.getByText('Como a IA está sendo utilizada?')).toBeInTheDocument();
  expect(screen.queryByText('Custo sem modelo')).not.toBeInTheDocument();
  fireEvent.click(screen.getByRole('tab', { name: 'Custos e orçamento' }));
  expect(await screen.findByText('Como estão os recursos da empresa?')).toBeInTheDocument();
  expect(screen.getAllByText('Orçamento consumido').length).toBeGreaterThan(0);
  expect(screen.queryByLabelText('Departamento das métricas')).not.toBeInTheDocument();
  fireEvent.click(screen.getByRole('tab', { name: 'Política e segurança' }));
  expect(await screen.findByText('Onde precisamos de atenção?')).toBeInTheDocument();
  expect(screen.getAllByText('Alertas de segurança').length).toBeGreaterThan(0);
});

it('orienta decisões distintas para tokens, orçamento e ocorrências de política', async () => {
  const fixture = dashboardFixture();
  const metrics = fixture.metrics.map((metric) => metric.metricId === 'MET-07' && metric.atual
    ? { ...metric, atual: { ...metric.atual, valor: 92 } } : metric);
  vi.mocked(dashboards.getAdminDashboard).mockResolvedValue({ ...fixture, metrics });
  render(<AdminMetricsPage />);

  fireEvent.click(await screen.findByRole('button', { name: /Tokens por chamada/ }));
  expect(screen.getByText(/Compare alguns exemplos da mesma tarefa/)).toBeInTheDocument();

  fireEvent.click(screen.getByRole('tab', { name: 'Custos e orçamento' }));
  expect(screen.getByRole('heading', { name: 'Revisar o orçamento com a equipe financeira' })).toBeInTheDocument();

  fireEvent.click(screen.getByRole('tab', { name: 'Política e segurança' }));
  expect(screen.getByRole('heading', { name: 'Revisar as chamadas fora da política' })).toBeInTheDocument();
  expect(screen.queryByText(/Skill corporativa/i)).not.toBeInTheDocument();
});

it('distingue dados ausentes, uma taxa zero e um resultado inconclusivo', async () => {
  const fixture = dashboardFixture();
  const metrics = fixture.metrics.map((metric) => {
    if (metric.metricId === 'MET-02') return { ...metric, atual: null };
    if (metric.metricId === 'MET-09' && metric.atual) return { ...metric, atual: { ...metric.atual, valor: 0 } };
    if (metric.metricId === 'MET-10' && metric.atual) {
      return { ...metric, atual: { ...metric.atual, valor: null, status: 'INCONCLUSIVO' as const,
        cobertura: { ...metric.atual.cobertura, completa: false, observacao: 'Registros de eventos incompletos.' } } };
    }
    return metric;
  });
  vi.mocked(dashboards.getAdminDashboard).mockResolvedValue({ ...fixture, metrics });
  render(<AdminMetricsPage />);

  expect(within(await screen.findByRole('region', { name: 'Indicador Adoção de IA' })).getByText('Sem dados')).toBeInTheDocument();
  expect(screen.getByRole('heading', { name: 'Indicador indisponível no período' })).toBeInTheDocument();
  fireEvent.click(screen.getByRole('tab', { name: 'Política e segurança' }));
  expect(within(screen.getByRole('region', { name: 'Indicador Chamadas fora das regras de uso' })).getAllByText('0%').length).toBeGreaterThan(0);
  expect(screen.getByRole('heading', { name: 'Manter o acompanhamento da política' })).toBeInTheDocument();

  fireEvent.click(screen.getByRole('button', { name: /Alertas de segurança/ }));
  expect(within(screen.getByRole('region', { name: 'Indicador Alertas de segurança' })).getByText('Inconclusivo')).toBeInTheDocument();
  expect(screen.getByRole('heading', { name: 'Conferir os dados antes de decidir' })).toBeInTheDocument();
  expect(screen.getByText('Registros de eventos incompletos.')).toBeInTheDocument();
  expect(screen.queryByRole('heading', { name: 'Revisar os eventos com a equipe de segurança' })).not.toBeInTheDocument();
});

it('carrega o orçamento pelo escopo da empresa mesmo com filtro de departamento ativo', async () => {
  useAnalysisFilters.setState({ departmentId: 'DEP-1' });
  const companyDashboard = dashboardFixture();
  const departmentDashboard = dashboardFixture({
    metrics: companyDashboard.metrics.filter((metric) => metric.metricId !== 'MET-07'),
  });
  vi.mocked(dashboards.getAdminDashboard).mockImplementation(async ({ departmentId } = {}) =>
    departmentId ? departmentDashboard : companyDashboard,
  );
  render(<AdminMetricsPage />);

  await screen.findByRole('button', { name: /Tokens por chamada/ });
  expect(dashboards.getAdminDashboard).toHaveBeenLastCalledWith(
    { period: 'BIMONTHLY', referenceMonth: '2026-09', departmentId: 'DEP-1' }, expect.any(AbortSignal),
  );

  fireEvent.click(screen.getByRole('tab', { name: 'Custos e orçamento' }));
  expect(await screen.findByRole('heading', { name: 'Acompanhar o orçamento' })).toBeInTheDocument();
  expect(dashboards.getAdminDashboard).toHaveBeenLastCalledWith(
    { period: 'BIMONTHLY', referenceMonth: '2026-09' }, expect.any(AbortSignal),
  );
  expect(screen.getByText(/Custos exibidos para toda a empresa/)).toBeInTheDocument();
});
