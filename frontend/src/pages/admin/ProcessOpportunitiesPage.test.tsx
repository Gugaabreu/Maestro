import { fireEvent, render, screen } from '@testing-library/react';
import { beforeEach, expect, it, vi } from 'vitest';
import { ApiError } from '../../services/api';
import { getProcessDiagnostic, type ProcessDiagnostic } from '../../services/processOpportunities';
import { useAuthStore } from '../../store/authStore';
import { ProcessOpportunitiesPage } from './ProcessOpportunitiesPage';

vi.mock('../../components/layout/AppShell', () => ({
  AppShell: ({ children }: { children: React.ReactNode }) => <>{children}</>,
}));
vi.mock('../../services/processOpportunities', () => ({ getProcessDiagnostic: vi.fn() }));

const fixture: ProcessDiagnostic = {
  empresaId: 'C05', processoId: 'PROC-001', processo: 'Análise de solicitação administrativa',
  estado: 'REPETICAO_PARCIAL_COM_EXCECOES',
  fonte: { tipo: 'SYNTHETIC_DEMONSTRATION', versao: '1.1.0', sha256Eventos: 'a'.repeat(64),
    versaoRegras: 'sui379-diagnostico-1.0.0', minimoCasos: 10 },
  evidencias: { casos: 20, casosComSequenciaValida: 20, casosComDuracaoValida: 20, eventosIncompletos: 0,
    casosComRepeticao: 8, casosComRotaExcepcional: 4, casosComDuplaConferencia: 0, atividadeRecorrente: 'Analisar',
    variantes: [{ casos: 4, etapas: [{ atividade: 'Encaminhar para análise especializada', papel: 'ESPECIALISTA' }] }] },
  proposta: { acao: 'Revisar a triagem', hipotese: 'Premissa', experimento: 'Comparar critérios',
    metrica: 'Proporção de encaminhamentos adequados', restricao: 'Aprovação humana' },
};

beforeEach(() => {
  vi.resetAllMocks();
  useAuthStore.setState({ user: { id: 'QA', name: 'Admin', role: 'ADMIN', accessRole: 'TENANT_ADMIN',
    company: { id: 'C05', name: 'Empresa de teste' } } });
});

it.each([
  ['REPETICAO_PREDOMINANTE', 'Etapas repetidas na maioria dos casos'],
  ['REPETICAO_PARCIAL_COM_EXCECOES', 'Alguns casos repetiram etapas e houve encaminhamentos a um especialista'],
] as const)('exibe %s e permite avaliar ou rejeitar somente na sessão', async (estado, label) => {
  vi.mocked(getProcessDiagnostic).mockResolvedValue({ ...fixture, estado });
  render(<ProcessOpportunitiesPage />);
  expect(await screen.findByText(label)).toBeInTheDocument();
  expect(screen.getByText(/Encaminhar para análise especializada/)).toBeInTheDocument();
  expect(screen.getByText('O que aconteceu e o que testar')).toBeInTheDocument();
  expect(screen.getByText(/Proporção de encaminhamentos adequados/)).toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: 'Marcar para avaliação' }));
  expect(screen.getByRole('status')).toHaveTextContent('Marcada para avaliação nesta sessão');
  fireEvent.click(screen.getByRole('button', { name: 'Rejeitar proposta' }));
  expect(screen.getByRole('status')).toHaveTextContent('Proposta rejeitada nesta sessão');
  expect(getProcessDiagnostic).toHaveBeenCalledTimes(1);
});

it('exibe a abstenção sem substituir contagens indisponíveis por zero', async () => {
  vi.mocked(getProcessDiagnostic).mockResolvedValue({
    ...fixture, estado: 'AMOSTRA_INSUFICIENTE', proposta: null,
    evidencias: { ...fixture.evidencias!, casos: 3, casosComSequenciaValida: 3, casosComDuracaoValida: 3,
      casosComRepeticao: null, casosComRotaExcepcional: null, casosComDuplaConferencia: null,
      atividadeRecorrente: null, variantes: [] },
  });
  render(<ProcessOpportunitiesPage />);
  expect(await screen.findByText('Poucos casos para avaliar')).toBeInTheDocument();
  expect(screen.getByText(/pelo menos 10 casos completos/)).toBeInTheDocument();
  expect(screen.getByText('Poucos casos para avaliar')).toBeInTheDocument();
  expect(screen.queryByRole('button', { name: 'Marcar para avaliação' })).not.toBeInTheDocument();
});

it.each([502, 503])('distingue erro HTTP %s de indisponibilidade do piloto', async (status) => {
  vi.mocked(getProcessDiagnostic).mockRejectedValue(new ApiError('Falha na consulta', status));
  render(<ProcessOpportunitiesPage />);
  expect(await screen.findByText('Não conseguimos carregar as recomendações')).toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'Tentar novamente' })).toBeInTheDocument();
  expect(screen.queryByRole('button', { name: 'Ação proposta' })).not.toBeInTheDocument();
});

it('mostra o piloto desabilitado sem apresentar erro de consulta', async () => {
  vi.mocked(getProcessDiagnostic).mockRejectedValue(new ApiError('Recurso não encontrado.', 404));
  render(<ProcessOpportunitiesPage />);
  expect(await screen.findByText('Diagnóstico indisponível para esta empresa.')).toBeInTheDocument();
  expect(screen.queryByRole('alert')).not.toBeInTheDocument();
});
