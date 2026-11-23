import { fireEvent, render, screen } from '@testing-library/react';
import { beforeEach, expect, it, vi } from 'vitest';
import { ApiError } from '../../services/api';
import { getProcessDiagnostic, type ProcessDiagnostic } from '../../services/processOpportunities';

import { getRecurrenceDetail, getRecurrenceOpportunities, type RecurrenceDetail, type RecurrenceList } from '../../services/recurrenceOpportunities';
import { useAuthStore } from '../../store/authStore';
import { useAnalysisFilters } from '../../store/analysisFilters';
import { ProcessOpportunitiesPage } from './ProcessOpportunitiesPage';

vi.mock('../../components/layout/AppShell', () => ({ AppShell: ({ children }: { children: React.ReactNode }) => <>{children}</> }));
vi.mock('../../services/recurrenceOpportunities', () => ({ getRecurrenceOpportunities: vi.fn(), getRecurrenceDetail: vi.fn() }));
vi.mock('../../services/processOpportunities', () => ({ getProcessDiagnostic: vi.fn() }));

const contextId = 'a'.repeat(64);
const scope = { empresaId: 'C01', periodo: { inicioInclusivo: '2026-01-01T00:00:00Z', fimExclusivo: '2026-02-01T00:00:00Z' }, fonte: 'AI_USAGE_LOGS' as const, versaoRegra: 'recorrencia-contexto-v2', minimoChamadas: 10, origemLimiar: 'PADRAO' as const, cobertura: { chamadasElegiveis: 30, chamadasContextualizadas: 20 } };
const evidence = { registrosConsolidados: 4, ferramentaPredominante: 'ChatGPT', modeloPredominante: 'GPT-4o',
  departamentos: 'Operações', pessoas: { quantidade: 8, estado: 'DISPONIVEL' as const },
  tokensEntradaMediosPorChamada: 100, tokensSaidaMediosPorChamada: 50 };
const cost = { valorUsd: null, estadoEconomico: 'PRECOS_OU_TOKENS_INCOMPLETOS' as const };
const list: RecurrenceList = { ...scope, estado: 'OPORTUNIDADE_DISPONIVEL', oportunidades: [{ contextoId: contextId, titulo: 'Demonstração sintética · Revisão de pull requests', chamadas: 20, evidencias: evidence, custoEstimado: cost }] };
const nextStep = 'Se os pedidos forem diferentes, reúna exemplos e acompanhe o uso.';
const detail: RecurrenceDetail = { ...scope, oportunidade: { ...list.oportunidades[0], proposta: { tipo: 'SKILL_CORPORATIVA', acao: nextStep }, justificativa: 'O contexto reuniu 20 chamadas.', limitacoes: ['A atividade exige confirmação pela equipe.'] } };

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
  vi.mocked(getRecurrenceOpportunities).mockResolvedValue(list);
  useAnalysisFilters.getState().clear();
  useAuthStore.setState({ user: { id: 'QA', name: 'Admin', role: 'ADMIN', accessRole: 'TENANT_ADMIN', company: { id: 'C01', name: 'NexoCode' } } });
});

it('explica grupos em um bullet compacto e carrega evidências do item escolhido', async () => {
  vi.mocked(getRecurrenceOpportunities).mockResolvedValue(list);
  vi.mocked(getRecurrenceDetail).mockResolvedValue(detail);
  render(<ProcessOpportunitiesPage />);
  expect(screen.queryByText(/Demonstração com dados sintéticos · C01/)).not.toBeInTheDocument();
  const how = screen.getByText('Como o agente encontra uma repetição').closest('details');
  expect(how).not.toHaveAttribute('open');
  fireEvent.click(screen.getByText('Como o agente encontra uma repetição'));
  expect(how).toHaveAttribute('open');
  expect(screen.getByRole('img', { name: 'Maestro pronto para explicar como identifica grupos' })).toBeInTheDocument();
  expect(await screen.findByText('Oportunidades para avaliar')).toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: /Contexto 01/ }));
  expect(await screen.findByText(nextStep)).toBeInTheDocument();
  expect(screen.getByRole('heading', { name: 'Próximo passo e custo estimado' })).toBeInTheDocument();
  expect(screen.getByText(/a equipe precisa confirmar se os pedidos eram para a mesma tarefa/i)).toBeInTheDocument();
  expect(screen.getByText(/Regra: recorrencia-contexto-v2/)).toBeInTheDocument();
  expect(screen.queryByText(/skill corporativa/i)).not.toBeInTheDocument();
  expect(getRecurrenceDetail).toHaveBeenCalledWith(contextId, expect.any(String), expect.any(AbortSignal));
});

it('não mostra o aviso removido em empresas comuns', async () => {
  useAuthStore.setState({ user: { id: 'QA', name: 'Admin', role: 'ADMIN', accessRole: 'TENANT_ADMIN', company: { id: 'C05', name: 'Outra empresa' } } });
  vi.mocked(getRecurrenceOpportunities).mockResolvedValue(list);
  render(<ProcessOpportunitiesPage />);
  expect(await screen.findByText('Oportunidades para avaliar')).toBeInTheDocument();
  expect(screen.queryByRole('note')).not.toBeInTheDocument();
  expect(screen.getByText(/nomes reais permanecem ocultos/)).toBeInTheDocument();
});

it('distingue dados insuficientes de erro', async () => {
  vi.mocked(getRecurrenceOpportunities).mockResolvedValue({ ...list, estado: 'DADOS_INSUFICIENTES', oportunidades: [], cobertura: { chamadasElegiveis: 3, chamadasContextualizadas: 2 } });
  render(<ProcessOpportunitiesPage />);
  expect(await screen.findByText('Nesse mês não encontramos nada')).toBeInTheDocument();
  expect(screen.getByText(/2 de 3 pedidos concluídos dentro das regras/)).toBeInTheDocument();
});

it('usa o mês histórico selecionado nas análises', async () => {
  vi.mocked(getRecurrenceOpportunities).mockResolvedValue({ ...list, estado: 'NENHUMA_OPORTUNIDADE', oportunidades: [] });
  useAnalysisFilters.getState().setReferenceMonth('2026-01');
  render(<ProcessOpportunitiesPage />);
  expect(await screen.findByText('Nenhum grupo chegou ao limite neste mês')).toBeInTheDocument();
  expect(getRecurrenceOpportunities).toHaveBeenCalledWith('2026-01', expect.any(AbortSignal));
});

it('exibe uma falha de consulta com opção de tentar novamente', async () => {
  vi.mocked(getRecurrenceOpportunities).mockRejectedValue(new Error('indisponível'));
  render(<ProcessOpportunitiesPage />);
  expect(await screen.findByText('Não conseguimos carregar as oportunidades')).toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: 'Tentar novamente' }));
  expect(getRecurrenceOpportunities).toHaveBeenCalledTimes(2);
});


function openDiagnostic() {
  render(<ProcessOpportunitiesPage />);
  expect(getProcessDiagnostic).not.toHaveBeenCalled();
  fireEvent.click(screen.getByRole('button', { name: 'Ver diagnóstico de processos (demonstração)' }));
}

it.each([
  ['REPETICAO_PREDOMINANTE', 'Etapas repetidas na maioria dos casos'],
  ['REPETICAO_PARCIAL_COM_EXCECOES', 'Alguns casos repetiram etapas e houve encaminhamentos a um especialista'],
] as const)('exibe %s e permite avaliar ou rejeitar somente na sessão', async (estado, label) => {
  vi.mocked(getProcessDiagnostic).mockResolvedValue({ ...fixture, estado });
  openDiagnostic();
  expect(await screen.findByText(label)).toBeInTheDocument();
  expect(screen.getByText(/Encaminhar para análise especializada/)).toBeInTheDocument();
  expect(screen.getByText('O que aconteceu e o que testar')).toBeInTheDocument();
  expect(screen.getByText(/Proporção de encaminhamentos adequados/)).toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: 'Marcar para avaliação' }));
  expect(screen.getByRole('status')).toHaveTextContent('Marcada para avaliação nesta sessão');
  fireEvent.click(screen.getByRole('button', { name: 'Rejeitar proposta' }));
  expect(screen.getByRole('status')).toHaveTextContent('Proposta rejeitada nesta sessão');
  fireEvent.click(screen.getByRole('button', { name: 'Ocultar diagnóstico de processos' }));
  expect(screen.queryByRole('heading', { name: /^Diagnóstico de processos$/ })).not.toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: 'Ver diagnóstico de processos (demonstração)' }));
  expect(screen.getByText('Proposta rejeitada nesta sessão.')).toBeVisible();
  expect(getProcessDiagnostic).toHaveBeenCalledTimes(1);
});

it('exibe a abstenção sem substituir contagens indisponíveis por zero', async () => {
  vi.mocked(getProcessDiagnostic).mockResolvedValue({
    ...fixture, estado: 'AMOSTRA_INSUFICIENTE', proposta: null,
    evidencias: { ...fixture.evidencias!, casos: 3, casosComSequenciaValida: 3, casosComDuracaoValida: 3,
      casosComRepeticao: null, casosComRotaExcepcional: null, casosComDuplaConferencia: null,
      atividadeRecorrente: null, variantes: [] },
  });
  openDiagnostic();
  expect(await screen.findByText('Poucos casos para avaliar')).toBeInTheDocument();
  expect(screen.getByText(/pelo menos 10 casos completos/)).toBeInTheDocument();
  expect(screen.queryByRole('button', { name: 'Marcar para avaliação' })).not.toBeInTheDocument();
});

it.each([502, 503])('distingue erro HTTP %s de indisponibilidade do piloto', async (status) => {
  vi.mocked(getProcessDiagnostic).mockRejectedValue(new ApiError('Falha na consulta', status));
  openDiagnostic();
  expect(await screen.findByText('Não conseguimos carregar as recomendações')).toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'Tentar novamente' })).toBeInTheDocument();
  expect(screen.queryByRole('button', { name: 'Ação proposta' })).not.toBeInTheDocument();
});

it('mostra o piloto desabilitado sem apresentar erro de consulta', async () => {
  vi.mocked(getProcessDiagnostic).mockRejectedValue(new ApiError('Recurso não encontrado.', 404));
  openDiagnostic();
  expect(await screen.findByText('Diagnóstico indisponível para esta empresa.')).toBeInTheDocument();
  expect(screen.queryByRole('alert')).not.toBeInTheDocument();
});
