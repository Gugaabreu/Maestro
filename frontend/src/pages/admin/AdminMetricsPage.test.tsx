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
  expect(screen.getAllByText('Alertas de segurança').length).toBeGreaterThan(0);
});
