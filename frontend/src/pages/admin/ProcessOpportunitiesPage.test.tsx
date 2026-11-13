import { fireEvent, render, screen } from '@testing-library/react';
import { beforeEach, expect, it, vi } from 'vitest';
import { getRecurrenceDetail, getRecurrenceOpportunities, type RecurrenceDetail, type RecurrenceList } from '../../services/recurrenceOpportunities';
import { useAuthStore } from '../../store/authStore';
import { useAnalysisFilters } from '../../store/analysisFilters';
import { ProcessOpportunitiesPage } from './ProcessOpportunitiesPage';

vi.mock('../../components/layout/AppShell', () => ({ AppShell: ({ children }: { children: React.ReactNode }) => <>{children}</> }));
vi.mock('../../services/recurrenceOpportunities', () => ({ getRecurrenceOpportunities: vi.fn(), getRecurrenceDetail: vi.fn() }));

const contextId = 'a'.repeat(64);
const scope = { empresaId: 'C01', periodo: { inicioInclusivo: '2026-01-01T00:00:00Z', fimExclusivo: '2026-02-01T00:00:00Z' }, fonte: 'AI_USAGE_LOGS' as const, versaoRegra: 'recorrencia-contexto-v1', minimoChamadas: 10, cobertura: { chamadasElegiveis: 30, chamadasContextualizadas: 20 } };
const list: RecurrenceList = { ...scope, estado: 'OPORTUNIDADE_DISPONIVEL', oportunidades: [{ contextoId: contextId, titulo: 'Contexto recorrente de uso de IA', chamadas: 20 }] };
const detail: RecurrenceDetail = { ...scope, oportunidade: { ...list.oportunidades[0], evidencias: { registrosConsolidados: 4 }, proposta: { tipo: 'SKILL_CORPORATIVA', acao: 'Avaliar com a equipe se uma Skill corporativa atende às necessidades desse contexto.' }, justificativa: 'O contexto reuniu 20 chamadas.', limitacoes: ['A atividade exige confirmação pela equipe.'] } };

beforeEach(() => {
  vi.resetAllMocks();
  useAnalysisFilters.getState().clear();
  useAuthStore.setState({ user: { id: 'QA', name: 'Admin', role: 'ADMIN', accessRole: 'TENANT_ADMIN', company: { id: 'C01', name: 'NexoCode' } } });
});

it('mostra contextos reais e carrega evidências do item escolhido', async () => {
  vi.mocked(getRecurrenceOpportunities).mockResolvedValue(list);
  vi.mocked(getRecurrenceDetail).mockResolvedValue(detail);
  render(<ProcessOpportunitiesPage />);
  expect(await screen.findByText('Oportunidades para avaliar')).toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: /Contexto 01/ }));
  expect(await screen.findByText('Da observação à decisão')).toBeInTheDocument();
  expect(screen.getByText(/não confirma que as chamadas executaram a mesma tarefa/)).toBeInTheDocument();
  expect(getRecurrenceDetail).toHaveBeenCalledWith(contextId, expect.any(String), expect.any(AbortSignal));
});

it('distingue dados insuficientes de erro', async () => {
  vi.mocked(getRecurrenceOpportunities).mockResolvedValue({ ...list, estado: 'DADOS_INSUFICIENTES', oportunidades: [], cobertura: { chamadasElegiveis: 3, chamadasContextualizadas: 2 } });
  render(<ProcessOpportunitiesPage />);
  expect(await screen.findByText('Dados insuficientes neste mês')).toBeInTheDocument();
  expect(screen.getByText(/2 chamadas elegíveis/)).toBeInTheDocument();
});

it('usa o mês histórico selecionado nas análises', async () => {
  vi.mocked(getRecurrenceOpportunities).mockResolvedValue({ ...list, estado: 'NENHUMA_OPORTUNIDADE', oportunidades: [] });
  useAnalysisFilters.getState().setReferenceMonth('2026-01');
  render(<ProcessOpportunitiesPage />);
  expect(await screen.findByText('Nenhuma oportunidade neste mês')).toBeInTheDocument();
  expect(getRecurrenceOpportunities).toHaveBeenCalledWith('2026-01', expect.any(AbortSignal));
});

it('exibe uma falha de consulta com opção de tentar novamente', async () => {
  vi.mocked(getRecurrenceOpportunities).mockRejectedValue(new Error('indisponível'));
  render(<ProcessOpportunitiesPage />);
  expect(await screen.findByText('Não conseguimos carregar as oportunidades')).toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: 'Tentar novamente' }));
  expect(getRecurrenceOpportunities).toHaveBeenCalledTimes(2);
});
