import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import * as alertsService from '../../services/alerts';
import { useAuthStore } from '../../store/authStore';
import { FinOpsAlertsPage } from './FinOpsAlertsPage';

vi.mock('../../components/layout/AppShell', () => ({ AppShell: ({ children }: { children: React.ReactNode }) => <>{children}</> }));
vi.mock('../../services/alerts', async () => {
  const actual = await vi.importActual<typeof import('../../services/alerts')>('../../services/alerts');
  return { ...actual, listAlerts: vi.fn(), getAlert: vi.fn(), resolveAlert: vi.fn() };
});

const base = {
  id: '76ce9f80-319a-4d55-8a42-5cb78a4adfd8', periodo: '2026-09', severidade: 'AVISO' as const,
  status: 'ATIVO' as const, causa: 'Condição financeira detectada.',
  evidencias: [{ chave: 'valor', rotulo: 'Valor observado', valor: '95.00', unidade: '%' }],
  acaoRecomendada: 'Revisar a situação.', referenciaOrigem: 'ref:1',
  criadoEm: '2026-09-15T15:00:00Z', atualizadoEm: '2026-09-15T15:00:00Z', resolvidoEm: null,
};
const alerts = [
  { ...base, id: '00000000-0000-4000-8000-000000000001', categoria: 'ORCAMENTO' as const, titulo: 'Limite do orçamento' },
  { ...base, id: '00000000-0000-4000-8000-000000000002', categoria: 'LICENCA' as const, severidade: 'CRITICO' as const, titulo: 'Licença expirada' },
  { ...base, id: '00000000-0000-4000-8000-000000000003', categoria: 'FATURA_AUSENTE' as const, titulo: 'Fatura não identificada' },
];
const page = { itens: alerts, pagina: 0, tamanho: 20, totalElementos: 3n, totalPaginas: 1, totaisPorStatus: { ativos: 3n, resolvidos: 2n } };

describe('FinOpsAlertsPage', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    useAuthStore.setState({ token: 'token', initialized: true, user: {
      id: 'ADMIN-1', name: 'Admin', role: 'ADMIN', accessRole: 'TENANT_ADMIN',
      company: { id: 'COMP-1', name: 'Empresa' },
    } });
    vi.mocked(alertsService.listAlerts).mockResolvedValue(page);
    vi.mocked(alertsService.getAlert).mockResolvedValue(alerts[0]);
  });

  it('exibe as três categorias, severidades e totais vindos da API', async () => {
    render(<FinOpsAlertsPage />);

    expect(await screen.findByText('Limite do orçamento')).toBeInTheDocument();
    expect(screen.getByText('Licença expirada')).toBeInTheDocument();
    expect(screen.getByText('Fatura não identificada')).toBeInTheDocument();
    expect(screen.getByRole('tab', { name: /Ativos 3/ })).toBeInTheDocument();
    expect(screen.getByRole('tab', { name: /Resolvidos 2/ })).toBeInTheDocument();
    expect(screen.getAllByText('Crítico')).toHaveLength(2);
  });

  it('envia aba e filtros à API sem informar tenant', async () => {
    render(<FinOpsAlertsPage />);
    await screen.findByText('Limite do orçamento');

    fireEvent.click(screen.getByRole('tab', { name: /Resolvidos/ }));
    fireEvent.change(screen.getByLabelText('Categoria'), { target: { value: 'LICENCA' } });
    fireEvent.change(screen.getByLabelText('Severidade'), { target: { value: 'CRITICO' } });

    await waitFor(() => expect(alertsService.listAlerts).toHaveBeenLastCalledWith(
      expect.objectContaining({ status: 'RESOLVIDO', categorias: ['LICENCA'], severidades: ['CRITICO'] }),
      expect.any(AbortSignal),
    ));
    expect(alertsService.listAlerts).not.toHaveBeenCalledWith(
      expect.objectContaining({ empresaId: expect.anything() }), expect.anything(),
    );
  });

  it('não consulta a API com período incompleto', async () => {
    render(<FinOpsAlertsPage />);
    await screen.findByText('Limite do orçamento');
    const callsBefore = vi.mocked(alertsService.listAlerts).mock.calls.length;

    fireEvent.change(screen.getByLabelText('Período inicial'), { target: { value: '2026-01' } });

    expect(await screen.findByRole('alert')).toHaveTextContent('Informe os períodos inicial e final.');
    expect(alertsService.listAlerts).toHaveBeenCalledTimes(callsBefore);
  });

  it('abre o detalhe com causa, evidência e ação recomendada', async () => {
    render(<FinOpsAlertsPage />);
    fireEvent.click(await screen.findByText('Limite do orçamento'));

    const dialog = await screen.findByRole('dialog', { name: 'Detalhe do alerta' });
    expect(within(dialog).getByText('Condição financeira detectada.')).toBeInTheDocument();
    expect(within(dialog).getByText('Valor observado')).toBeInTheDocument();
    expect(within(dialog).getByText('Revisar a situação.')).toBeInTheDocument();
  });

  it('resolve um alerta e atualiza a listagem', async () => {
    vi.mocked(alertsService.resolveAlert).mockResolvedValue({
      ...alerts[0], status: 'RESOLVIDO', resolvidoEm: '2026-09-16T10:00:00Z',
    });
    render(<FinOpsAlertsPage />);
    fireEvent.click(await screen.findByText('Limite do orçamento'));
    fireEvent.click(await screen.findByRole('button', { name: 'Marcar como resolvido' }));

    await waitFor(() => expect(alertsService.resolveAlert).toHaveBeenCalledWith(alerts[0].id));
    await waitFor(() => expect(alertsService.listAlerts).toHaveBeenCalledTimes(2));
  });

  it('trata erro com nova tentativa e o estado vazio', async () => {
    vi.mocked(alertsService.listAlerts)
      .mockRejectedValueOnce(new Error('Falha ao consultar alertas.'))
      .mockResolvedValueOnce({ ...page, itens: [], totalElementos: 0n });
    render(<FinOpsAlertsPage />);

    expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível carregar os alertas.');
    fireEvent.click(screen.getByRole('button', { name: 'Tentar novamente' }));
    expect(await screen.findByText('Nenhum alerta ativo encontrado')).toBeInTheDocument();
  });
});
