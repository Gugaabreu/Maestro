import { fireEvent, render, screen } from '@testing-library/react';
import { beforeEach, expect, it, vi } from 'vitest';
import * as dashboards from '../../services/dashboards';
import * as departments from '../../services/departments';
import { dashboardFixture } from '../../test/fixtures/dashboard';
import { useAuthStore } from '../../store/authStore';
import { AdminMetricsPage } from './AdminMetricsPage';

vi.mock('../../components/layout/AppShell', () => ({ AppShell: ({ children }: { children: React.ReactNode }) => <>{children}</> }));
vi.mock('../../services/dashboards');
vi.mock('../../services/departments');

beforeEach(() => {
  vi.clearAllMocks();
  useAuthStore.setState({ token: 'token', initialized: true, user: { id: 'ADMIN-1', name: 'Admin', role: 'ADMIN', accessRole: 'TENANT_ADMIN', company: { id: 'COMP-1', name: 'Empresa' } } });
  vi.mocked(dashboards.getAdminDashboard).mockResolvedValue(dashboardFixture());
  vi.mocked(departments.listDepartments).mockResolvedValue({ itens: [], total: 0, pagina: 0, tamanho: 100, totalPaginas: 0 });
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
  expect(screen.getAllByText('Eventos de segurança').length).toBeGreaterThan(0);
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

it('distingue uma taxa zero de um resultado inconclusivo', async () => {
  const fixture = dashboardFixture();
  const metrics = fixture.metrics.map((metric) => {
    if (metric.metricId === 'MET-09' && metric.atual) return { ...metric, atual: { ...metric.atual, valor: 0 } };
    if (metric.metricId === 'MET-10' && metric.atual) {
      return { ...metric, atual: { ...metric.atual, valor: null, status: 'INCONCLUSIVO' as const,
        cobertura: { ...metric.atual.cobertura, completa: false, observacao: 'Registros de eventos incompletos.' } } };
    }
    return metric;
  });
  vi.mocked(dashboards.getAdminDashboard).mockResolvedValue({ ...fixture, metrics });
  render(<AdminMetricsPage />);

  await screen.findByRole('button', { name: /Tokens por chamada/ });
  fireEvent.click(screen.getByRole('tab', { name: 'Política e segurança' }));
  expect(screen.getByRole('heading', { name: 'Manter o acompanhamento da política' })).toBeInTheDocument();

  fireEvent.click(screen.getByRole('button', { name: /Eventos de segurança/ }));
  expect(screen.getByRole('heading', { name: 'Conferir os dados antes de decidir' })).toBeInTheDocument();
  expect(screen.getByText('Registros de eventos incompletos.')).toBeInTheDocument();
  expect(screen.queryByRole('heading', { name: 'Revisar os eventos com a equipe de segurança' })).not.toBeInTheDocument();
});
